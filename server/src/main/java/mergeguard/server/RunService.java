package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import jakarta.annotation.PreDestroy;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실행 접수·대기열·상태 관리. 실제 실행과 판정은 runner/ 실행기가 하고, 서버는 그 기록(run.json)을 읽어 보여 준다.
 */
@Service
public class RunService {
    static final String CANCELLED = "RUN_CANCELLED";
    static final String STOPPED = "SERVER_STOPPED";
    /** 서버가 꺼질 때 돌던 점검의 뒷정리를 기다리는 시간. mergeguard stop은 30초를 기다린다 */
    static final Duration CLOSE_LIMIT = Duration.ofSeconds(20);
    private static final String LEFT = ". 띄운 컨테이너나 임시 폴더가 남아 있을 수 있습니다(runner.log 끝부분 참고). MergeGuard를 다시 켜면 한 번 더 치웁니다";
    static final Duration CLEANUP_LIMIT = Duration.ofMinutes(2);
    static final List<String> VERSIONS = List.of("BASE", "A", "B", "MERGED", "FIXED");
    private static final Logger LOG = LoggerFactory.getLogger(RunService.class);
    private static final int SOURCE_MAX = 200;
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final DateTimeFormatter ID_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneOffset.UTC);

    private static final String PENDING_RULES = "pending-rules.json";

    public record CreateRun(String projectId, String a, String b, String fixed, String parentRunId, String source,
            JsonNode input, String analysisId, String proposalId) {
    }

    /**
     * 입력 여러 개를 한 번에 점검할 때 그 묶음의 모든 실행이 함께 쓰는 것. 실행 하나하나는 입력 하나짜리 점검과 똑같이 접수되고 판정된다.
     *
     * @param buildCache 같은 커밋을 이미 빌드해 둔 것을 다시 쓰는 폴더
     * @param pinA,pinB,pinFixed 묶음을 접수한 순간의 커밋. 도중에 브랜치가 움직여도 모든 입력이 같은 버전에서 돈다
     */
    record Shared(Path buildCache, String pinA, String pinB, String pinFixed) {
    }

    /** 실행이 어느 묶음에 들었는지 알려 주는 것. 묶음 쪽(BatchService)이 넣는다. 없으면 null을 돌려준다 */
    private volatile java.util.function.Function<String, Map<String, Object>> batchOf = id -> null;
    /** 실행 하나가 끝났거나 시작하지 못하고 끝났을 때 부른다 */
    private volatile java.util.function.Consumer<String> finished = id -> { };

    void batches(java.util.function.Function<String, Map<String, Object>> batchOf, java.util.function.Consumer<String> finished) {
        this.batchOf = batchOf;
        this.finished = finished;
    }

    private final ProjectRegistry projects;
    private final InputValidator validator;
    private final RunStore store;
    private final RunnerLauncher launcher;
    private final ExecutorService executor;
    private final MergeGuardProperties props;
    private final AnalysisStore analyses;
    private final CustomProjects custom;
    private final WeakIsolation weak;
    /** 아직 끝나지 않은 점검의 취소 요청. 접수할 때 넣고 끝나면 뺀다 */
    private final Map<String, CompletableFuture<Void>> stops = new ConcurrentHashMap<>();
    /** 서버가 꺼지기 시작하면 완료된다 */
    private final CompletableFuture<Void> closing = new CompletableFuture<>();
    /** 사용자가 취소한 것이 아니라 서버가 꺼져서 멈춘 점검 */
    private final Set<String> closed = ConcurrentHashMap.newKeySet();

    RunService(ProjectRegistry projects, InputValidator validator, RunStore store, RunnerLauncher launcher,
            ExecutorService runExecutor, MergeGuardProperties props, AnalysisStore analyses, CustomProjects custom, WeakIsolation weak) {
        this.weak = weak;
        this.projects = projects;
        this.validator = validator;
        this.store = store;
        this.launcher = launcher;
        this.executor = runExecutor;
        this.props = props;
        this.analyses = analyses;
        this.custom = custom;
    }

    // ---------------------------------------------------------------- 접수

    public RunJob submit(CreateRun req) {
        return submit(req, null);
    }

    RunJob submit(CreateRun req, Shared shared) {
        // 약한 격리를 확인받기 전에는 무엇도 접수하지 않는다. 접수하지 않으면 점검하는 앱도 뜨지 않는다
        String isolation = weak.forRun();
        if (req == null || blank(req.projectId()) || req.a() == null || req.b() == null) {
            throw ApiException.badRequest("INVALID_REQUEST", "projectId, a, b가 필요합니다");
        }
        if (req.input() == null || req.input().isNull()) {
            throw ApiException.badRequest("INVALID_REQUEST", "input이 필요합니다");
        }
        for (String ref : new String[] {req.a(), req.b(), req.fixed()}) {
            if (ref != null && !ProjectRegistry.BRANCH.matcher(ref).matches()) {
                throw ApiException.badRequest("INVALID_REQUEST", "브랜치 이름 형식이 아닙니다: " + ref);
            }
        }
        String source = req.source() == null ? "manual" : req.source();
        if (source.length() > SOURCE_MAX || source.chars().anyMatch(Character::isISOControl)) {
            throw ApiException.badRequest("INVALID_REQUEST", "source는 제어 문자 없이 " + SOURCE_MAX + "자 이하");
        }
        ProjectRegistry.Project project = projects.find(req.projectId())
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다"));

        InputValidator.Checked checked = check(project, req.input());
        if (!checked.errors().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "입력이 스키마 또는 판정 규칙의 입력 조건과 맞지 않습니다",
                    checked.errors());
        }
        if (!project.domain().equals(checked.domain())) {
            throw ApiException.badRequest("DOMAIN_MISMATCH",
                    "입력 domain(" + checked.domain() + ")과 프로젝트 domain(" + project.domain() + ")이 다릅니다");
        }
        List<String> branches = projects.branches(project);
        if (branches.isEmpty()) {
            throw ApiException.badRequest("PROJECT_UNAVAILABLE", "실험 저장소를 찾을 수 없습니다. lab/ 생성 스크립트를 먼저 실행하세요");
        }
        for (String ref : new String[] {req.a(), req.b(), req.fixed()}) {
            if (ref != null && !branches.contains(ref)) {
                throw ApiException.badRequest("UNKNOWN_BRANCH", "프로젝트에 없는 브랜치입니다: " + ref);
            }
        }
        String rules = null;
        JsonNode pending = null;
        if (project.custom()) {
            String blocked = custom.adapterBlock(project);
            if (blocked != null) {
                throw new ApiException(HttpStatus.CONFLICT, "ADAPTER_NOT_READY", blocked);
            }
            rules = custom.approved(project);
            pending = custom.pending(project);
            if (!CustomProjects.judging(rules)) {
                throw new ApiException(HttpStatus.CONFLICT, "NO_APPROVED_RULES",
                        "승인된 규칙이 없어 판정할 수 없습니다. Claude Code에서 /mergeguard:rules로, 또는 직접 쓴 규칙을 'mergeguard draft-rule'로 초안을 넣고 승인하세요");
            }
        }
        RunJob parent = null;
        if (req.parentRunId() != null) {
            parent = store.find(req.parentRunId()).orElseThrow(() -> ApiException.runNotFound(req.parentRunId()));
        }

        byte[] input = JSON.writeValueAsBytes(req.input());
        String kind = req.fixed() != null ? "fixed-recheck" : "run";
        RunJob job = create(parent == null ? null : parent.runId(), kind, project.id(), project.domain(),
                checked.caseId(), source, input, new RunJob.Refs(req.a(), req.b(), req.fixed()), null);

        List<String> args = new ArrayList<>(List.of("run", "--repo", project.repo().toString(), "--a", req.a(),
                "--b", req.b(), "--input", store.inputFile(job.runId()).toString()));
        if (req.fixed() != null) {
            args.addAll(List.of("--fixed", req.fixed()));
        }
        if (parent != null) {
            args.addAll(List.of("--parent", parent.runId()));
        }
        args.addAll(List.of("--isolation", isolation, "--runs", store.runnerRuns(job.runId()).toString()));
        if (shared != null) {
            args.addAll(List.of("--build-cache", shared.buildCache().toString(), "--pin-a", shared.pinA(), "--pin-b", shared.pinB()));
            if (req.fixed() != null) {
                args.addAll(List.of("--pin-fixed", shared.pinFixed()));
            }
        }
        if (rules != null) {
            // 접수한 순간의 연결 파일과 승인된 규칙을 고정한다. 기다리는 동안 바뀌어도 이 실행에는 영향이 없다.
            try {
                Path adapter = store.dir(job.runId()).resolve("adapter.json");
                Path rulesFile = store.dir(job.runId()).resolve("rules.json");
                Files.copy(project.dir().resolve("adapter.json"), adapter);
                Files.writeString(rulesFile, rules);
                Files.writeString(store.dir(job.runId()).resolve(PENDING_RULES), JSON.writeValueAsString(pending));
                args.addAll(List.of("--adapter", adapter.toString(), "--rules", rulesFile.toString()));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        enqueue(job, args, null, isolation);
        return job;
    }

    /**
     * 같은 입력 바이트와 같은 커밋 ID로 다시 실행한다. 원본 실행 폴더는 읽기만 하고, 실행기가 필요한 두 파일
     * (run.json, input.json)을 새 실행 폴더로 복사해 그곳에서 replay를 돌린다.
     */
    public RunJob replay(String parentRunId) {
        // 다시 실행도 점검하는 앱을 띄운다. 약한 격리를 확인받기 전이면 여기서 거절한다
        String now = weak.forRun();
        RunJob parent = store.find(parentRunId).orElseThrow(() -> ApiException.runNotFound(parentRunId));
        Optional<JsonNode> rec = store.record(parent);
        // 실행기는 원래 실행의 기록에 적힌 격리 방식으로 다시 띄운다. 그 방식이 약한 격리(process)면
        // 지금도 약한 격리가 허용돼 있을 때만 한다. 확인을 취소했거나 Docker로 켠 서버에서는 하지 않는다.
        if (rec.isPresent() && "process".equals(rec.get().path("environment").path("isolation").asString(""))
                && !"process".equals(now)) {
            throw new ApiException(HttpStatus.CONFLICT, WeakIsolation.CODE,
                    "이 실행은 Docker 없이 약한 격리로 돌았습니다. 지금은 약한 격리로 점검하도록 확인돼 있지 않아 같은 방식으로 다시 실행하지 않습니다. 두 브랜치를 새로 점검하세요");
        }
        if (parent.status() != RunStatus.DONE || rec.isEmpty() || !rec.get().path("versions").has("A")
                || !rec.get().path("versions").has("B")) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_REPLAYABLE",
                    "완료되어 커밋 ID가 기록된 실행만 재실행할 수 있습니다(현재 " + parent.status().api() + ")");
        }
        try {
            byte[] input = Files.readAllBytes(store.inputFile(parent.runId()));
            String parentRunner = parent.runnerRunId();
            RunJob job = create(parent.runId(), "replay", parent.projectId(), parent.domain(), parent.caseId(),
                    parent.source(), input, parent.refs(), parentRunner);
            Path src = store.runnerRuns(parent.runId()).resolve(parentRunner);
            Path dst = Files.createDirectories(store.runnerRuns(job.runId()).resolve(parentRunner));
            Files.copy(src.resolve("run.json"), dst.resolve("run.json"));
            Files.copy(src.resolve("input.json"), dst.resolve("input.json"));
            for (String f : List.of("adapter.json", "rules.json")) {
                if (Files.isRegularFile(src.resolve(f))) {
                    Files.copy(src.resolve(f), dst.resolve(f));
                }
            }
            // 같은 규칙으로 다시 돌리므로 그때 남아 있던 후보도 그대로 알린다
            Path pending = store.dir(parent.runId()).resolve(PENDING_RULES);
            if (Files.isRegularFile(pending)) {
                Files.copy(pending, store.dir(job.runId()).resolve(PENDING_RULES));
            }
            enqueue(job, List.of("replay", parentRunner, "--runs", store.runnerRuns(job.runId()).toString()),
                    parentRunner, rec.get().path("environment").path("isolation").asString("docker"));
            return job;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private RunJob create(String parentRunId, String kind, String projectId, String domain, String caseId,
            String source, byte[] input, RunJob.Refs refs, String replayOf) {
        synchronized (store) {
            String id;
            do {
                id = "R" + ID_TIME.format(Instant.now()) + "-"
                        + String.format("%04x", ThreadLocalRandom.current().nextInt(0x10000));
            } while (store.exists(id));
            RunJob job = new RunJob(id, parentRunId, kind, RunStatus.QUEUED, projectId, domain, caseId, source,
                    sha256(input), refs, Instant.now(), null, null, null, null);
            try {
                store.create(job, input);
                if (replayOf != null) {
                    Files.writeString(store.dir(id).resolve("replay-of"), replayOf);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return job;
        }
    }

    private void enqueue(RunJob job, List<String> args, String exclude, String isolation) {
        stops.put(job.runId(), new CompletableFuture<>());
        executor.execute(() -> execute(job.runId(), args, exclude, isolation));
    }

    /**
     * 기다리거나 돌고 있는 점검을 취소한다. 기다리던 것은 바로 끝나고, 돌던 것은 실행기를 끝내고 뒷정리를 마친 뒤에 끝난다.
     * 취소한 점검은 판정이 없는 failed(RUN_CANCELLED)로 남는다. 통과로 기록하지 않는다.
     */
    public RunJob cancel(String runId) {
        synchronized (store) {
            RunJob job = get(runId);
            CompletableFuture<Void> stop = stops.get(runId);
            if (job.status() == RunStatus.QUEUED) {
                stops.remove(runId);
                job = job.failed(Instant.now(), null, CANCELLED, "시작하기 전에 취소했습니다");
                store.update(job);
                return job;
            }
            if (job.status() != RunStatus.RUNNING || stop == null) {
                throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_CANCELLABLE", "이미 끝난 점검이라 취소할 것이 없습니다: " + runId);
            }
            stop.complete(null);
            return job;
        }
    }

    private boolean cancelling(RunJob j) {
        CompletableFuture<Void> stop = stops.get(j.runId());
        return j.status() == RunStatus.RUNNING && stop != null && stop.isDone();
    }

    // ---------------------------------------------------------------- 끄기와 다시 켜기

    /** 서버가 꺼지기 시작했다. 기다리던 점검은 바로 끝내고, 돌던 점검에는 멈추라고 알린다. */
    @EventListener(ContextClosedEvent.class)
    void close() {
        synchronized (store) {
            closing.complete(null);
            stops.forEach((id, stop) -> {
                RunJob job = store.find(id).orElse(null);
                if (job != null && job.status() == RunStatus.QUEUED) {
                    stops.remove(id);
                    store.update(job.failed(Instant.now(), null, STOPPED, "차례가 오기 전에 MergeGuard 서버를 껐습니다"));
                } else if (stop.complete(null)) {
                    closed.add(id);
                }
            });
        }
    }

    /** 돌던 점검이 뒷정리를 마칠 때까지 잠시 기다린다. 넘기면 leftover.json이 남아 다음에 켤 때 치운다. */
    @PreDestroy
    void awaitClosed() throws InterruptedException {
        long until = System.nanoTime() + CLOSE_LIMIT.toNanos();
        while (!stops.isEmpty() && System.nanoTime() < until) {
            Thread.sleep(50);
        }
    }

    /** 지난번에 서버가 갑자기 꺼져 치우지 못한 것을 치운다. 새 점검은 이것이 끝난 뒤에 시작한다. */
    @EventListener(ApplicationReadyEvent.class)
    void sweepOnStart() {
        Map<String, Leftover> found = store.leftovers();
        if (!found.isEmpty()) {
            executor.execute(() -> found.forEach(this::sweep));
        }
    }

    private void sweep(String runId, Leftover l) {
        // 같은 작업 폴더로 켠 다른 서버가 지금 돌리고 있는 점검일 수 있다
        if (closing.isDone() || l.server().alive().isPresent()) {
            return;
        }
        RunJob job = store.find(runId).orElse(null);
        if (job == null) {
            return;
        }
        // 서버만 죽고 실행기가 살아 있으면 계속 새 컨테이너를 띄우므로 먼저 끝낸다
        if (l.runner() != null) {
            l.runner().alive().ifPresent(p -> {
                ProcessRunnerLauncher.kill(p);
                p.onExit().completeOnTimeout(p, 10, TimeUnit.SECONDS).join();
            });
        }
        String runnerId = store.runnerDir(job).map(p -> p.getFileName().toString()).orElse(null);
        if (!cleanup(runId, runnerId, l.isolation())) {
            LOG.warn("지난 점검 {}이(가) 남긴 것을 다 치우지 못했습니다. 다음에 켤 때 다시 치웁니다. 자세한 내용: {}", runId, store.logFile(runId));
            return;
        }
        store.clearLeftover(runId);
        LOG.info("지난 점검 {}이(가) 남긴 것을 치웠습니다", runId);
        if (job.error() != null) {
            store.update(job.failed(job.finishedAt(), job.runnerRunId(), job.error().code(),
                    job.error().message().replace(LEFT, "") + ". 그 점검이 띄운 것은 서버를 다시 켤 때 치웠습니다"));
        }
    }

    // ---------------------------------------------------------------- 실행

    void execute(String runId, List<String> args, String exclude, String isolation) {
        RunJob job;
        CompletableFuture<Void> stop;
        synchronized (store) {
            // 기다리는 동안 취소했거나 취소한 뒤 기록까지 지웠으면 시작하지 않는다
            job = store.find(runId).filter(j -> j.status() == RunStatus.QUEUED).orElse(null);
            stop = stops.get(runId);
            if (job == null || stop == null || closing.isDone()) {
                stops.remove(runId);
                finished.accept(runId);
                return;
            }
            job = job.running(Instant.now());
            store.update(job);
        }
        Path runs = store.runnerRuns(runId);
        try {
            Leftover mark = Leftover.of(isolation);
            store.markLeftover(runId, mark);
            RunnerLauncher.Result r = launcher.launch(args, store.logFile(runId), props.runTimeout(), stop,
                    p -> store.markLeftover(runId, mark.runner(p)));
            Optional<Path> out = RunStore.newestRunnerDir(runs, exclude);
            String runnerId = out.map(p -> p.getFileName().toString()).orElse(null);
            boolean recorded = out.isPresent() && Files.isRegularFile(out.get().resolve("run.json"));
            boolean serverStopped = closed.contains(runId) || !recorded && signalled(r) && closingSoon();
            // 실행기가 끝까지 가지 못하면 컨테이너와 임시 폴더가 남는다. 치운 뒤에 끝났다고 알린다
            boolean clean = recorded && !r.timedOut() && !r.stopped() || cleanup(runId, runnerId, isolation);
            if (Thread.currentThread().isInterrupted()) {
                return; // 기다릴 시간을 넘겨 서버가 꺼지는 중이다. 다음에 켤 때 leftover.json을 보고 마저 치운다
            }
            if (clean) {
                store.clearLeftover(runId);
            }
            String left = clean ? "" : LEFT;
            if (serverStopped && !recorded) {
                store.update(job.failed(Instant.now(), runnerId, STOPPED, "점검하는 동안 MergeGuard 서버를 꺼서 멈췄습니다" + left));
            } else if (r.stopped()) {
                store.update(job.failed(Instant.now(), runnerId, CANCELLED, "사용자가 점검을 취소했습니다" + left));
            } else if (r.timedOut()) {
                store.update(job.failed(Instant.now(), runnerId, "RUNNER_TIMEOUT",
                        "실행 제한 시간(" + props.runTimeout() + ")을 넘겨 중단했습니다" + left));
            } else if (!recorded) {
                store.update(job.failed(Instant.now(), runnerId, "RUNNER_EXIT",
                        "실행기가 기록(run.json) 없이 끝났습니다(종료 코드 " + r.exitCode() + "). runner.log 참고" + left));
            } else {
                store.update(job.done(Instant.now(), runnerId));
            }
        } catch (IOException | RuntimeException e) {
            if (store.runnerDir(job).isEmpty()) {
                store.clearLeftover(runId); // 실행기가 아무것도 띄우기 전이다
            }
            store.update(job.failed(Instant.now(), null, "LAUNCH_FAILED", String.valueOf(e.getMessage())));
        } finally {
            stops.remove(runId);
            finished.accept(runId);
        }
    }

    /** 신호를 받아 끝났는가. 터미널에서 서버를 Ctrl+C로 끄면 실행기도 같은 신호를 받아 서버보다 먼저 끝날 수 있다 */
    private static boolean signalled(RunnerLauncher.Result r) {
        return !r.timedOut() && (r.exitCode() < 0 || r.exitCode() >= 128);
    }

    /** 서버도 꺼지는 중인지 잠깐 기다려 본다 */
    private boolean closingSoon() {
        try {
            closing.get(2, TimeUnit.SECONDS);
            return true;
        } catch (TimeoutException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return true;
        } catch (java.util.concurrent.ExecutionException e) {
            return false;
        }
    }

    /** @return 남은 것이 없음을 실행기가 확인했으면 true */
    private boolean cleanup(String runId, String runnerId, String isolation) {
        if (runnerId == null) {
            return true; // 실행기가 기록 폴더를 만들기 전이라 띄운 것이 없다
        }
        try {
            return launcher.launch(List.of("cleanup", runnerId, "--isolation", isolation), store.logFile(runId), CLEANUP_LIMIT,
                    new CompletableFuture<>()).exitCode() == 0;
        } catch (IOException e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- 조회

    public List<Map<String, Object>> list(int limit) {
        return store.list().stream().limit(Math.max(1, Math.min(limit, 500))).map(this::summary).toList();
    }

    /**
     * 끝난 점검 기록을 지운다. 되돌릴 수 없다.
     * 대기 중이거나 실행 중이면 거절하고, 다른 기록(다시 돌린 점검, AI 작업)이 이 기록을 가리키면 그것부터 지우게 한다.
     */
    public void delete(String runId) {
        synchronized (store) {
            RunJob job = get(runId);
            if (job.status() == RunStatus.QUEUED || job.status() == RunStatus.RUNNING) {
                throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_FINISHED", "아직 끝나지 않은 점검은 지울 수 없습니다: " + runId);
            }
            Map<String, Object> batch = batchOf.apply(runId);
            if (batch != null) {
                throw new ApiException(HttpStatus.CONFLICT, "RUN_IN_USE",
                        "입력 여러 개를 한 번에 돌린 점검 " + batch.get("batchId") + "의 한 건이라 따로 지우지 않았습니다. 그 점검을 통째로 지우세요");
            }
            List<String> children = store.list().stream().filter(j -> runId.equals(j.parentRunId())).map(RunJob::runId).toList();
            if (!children.isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT, "RUN_IN_USE",
                        "이 점검을 다시 돌린 기록이 있어 지우지 않았습니다. 먼저 지울 기록: " + String.join(", ", children));
            }
            Optional<String> analysis = analyses.mentions(runId);
            if (analysis.isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "RUN_IN_USE", "변경 분석 " + analysis.get() + "이(가) 이 점검을 근거로 쓰고 있어 지우지 않았습니다");
            }
            try {
                store.delete(runId);
            } catch (IOException e) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "RUN_DELETE_FAILED", "기록 폴더를 지우지 못했습니다: " + e.getMessage());
            }
        }
    }

    public RunJob get(String runId) {
        return store.find(runId).orElseThrow(() -> ApiException.runNotFound(runId));
    }

    /** 이 실행을 만든 AI 제안. 재실행과 사람이 쓴 수정본은 부모 실행을 따라간다. */
    public Optional<AnalysisStore.Link> link(RunJob j) {
        for (int i = 0; j != null && i < 50; i++) {
            Optional<AnalysisStore.Link> l = analyses.link(j.runId());
            if (l.isPresent()) {
                return l;
            }
            j = j.parentRunId() == null ? null : store.find(j.parentRunId()).orElse(null);
        }
        return Optional.empty();
    }

    /** 프로젝트에 맞는 입력 검사. 공지·예약은 기존 스키마와 파서, 직접 등록한 프로젝트는 연결 파일의 스키마. */
    public InputValidator.Checked check(ProjectRegistry.Project p, JsonNode input) {
        return p.custom() ? custom.check(p, input) : validator.check(input);
    }

    public InputValidator validator() {
        return validator;
    }

    public CustomProjects custom() {
        return custom;
    }

    /** caseId를 뺀 내용 비교용 키. 공지·예약은 평가용 가져오기와 같은 기준이다. */
    public String contentKey(ProjectRegistry.Project p, JsonNode input) {
        if (!p.custom()) {
            return mergeguard.inputgen.Domain.of(p.domain()).check(input, JSON.writeValueAsString(input)).key();
        }
        return input.get("values").toString();
    }

    public JsonNode findings(RunJob j) {
        return store.record(j).map(r -> r.path("verdict").path("findings")).orElseGet(JSON::createArrayNode);
    }

    public Optional<JsonNode> observation(RunJob j, String version) {
        return !VERSIONS.contains(version) ? Optional.empty()
                : runnerFile(j, version, "observation.json").map(f -> JSON.readTree(f.toFile()));
    }

    /**
     * 이 프로젝트에서 끝까지 판정한 점검의 입력들(최근 것부터 limit개까지). 시험 상황을 다시 만들 때 이미 돌려 본 입력과
     * 모든 버전이 거절한 입력을 피하는 데 쓴다. 판정 보류나 실패로 끝난 점검은 무엇이 거절됐는지 알 수 없어 넣지 않는다.
     */
    public List<mergeguard.inputgen.TargetedInputGenerator.Tried> tried(String projectId, int limit) {
        List<mergeguard.inputgen.TargetedInputGenerator.Tried> out = new ArrayList<>();
        for (RunJob j : store.list()) {
            if (out.size() >= limit) {
                break;
            }
            JsonNode rec = projectId.equals(j.projectId()) ? store.record(j).orElse(null) : null;
            String outcome = rec == null ? "" : rec.path("verdict").path("outcome").asString("");
            if (!outcome.equals("PASS") && !outcome.equals("VIOLATION")) {
                continue;
            }
            try {
                JsonNode values = JSON.readTree(inputFile(j).toFile()).path("values");
                if (values.isObject()) {
                    out.add(new mergeguard.inputgen.TargetedInputGenerator.Tried(values, Untested.is(rec)));
                }
            } catch (RuntimeException e) {
                // 입력 파일이 지워졌거나 읽을 수 없는 지난 점검은 건너뛴다
            }
        }
        return out;
    }

    public Map<String, Object> summary(RunJob j) {
        JsonNode rec = store.record(j).orElse(null);
        JsonNode verdict = rec == null ? null : rec.path("verdict");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("runId", j.runId());
        m.put("parentRunId", j.parentRunId());
        m.put("kind", j.kind());
        m.put("status", j.status().api());
        m.put("cancelled", j.error() != null && CANCELLED.equals(j.error().code()));
        m.put("projectId", j.projectId());
        m.put("domain", j.domain());
        m.put("caseId", j.caseId());
        m.put("source", j.source());
        m.put("inputSha256", j.inputSha256());
        Map<String, Object> refs = new LinkedHashMap<>();
        refs.put("a", j.refs().a());
        refs.put("b", j.refs().b());
        refs.put("fixed", j.refs().fixed());
        m.put("refs", refs);
        m.put("createdAt", j.createdAt());
        m.put("startedAt", j.startedAt());
        m.put("finishedAt", j.finishedAt());
        m.put("durationMs", j.startedAt() != null && j.finishedAt() != null
                ? Duration.between(j.startedAt(), j.finishedAt()).toMillis() : null);
        m.put("outcome", verdict == null || !verdict.path("outcome").isString() ? null : verdict.get("outcome").asString());
        m.put("violationCount", verdict == null ? null : verdict.path("findings").size());
        // 판정은 통과지만 목록에서 초록색 "문제 없음"으로 보이면 안 되는 두 경우. 표시에만 쓰고 판정(outcome)은 그대로다.
        m.put("needsReview", needsReview(rec));
        m.put("untested", Untested.is(rec));
        Optional<AnalysisStore.Link> link = link(j);
        m.put("analysisId", link.map(AnalysisStore.Link::analysisId).orElse(null));
        m.put("proposalId", link.map(AnalysisStore.Link::proposalId).orElse(null));
        // 입력 여러 개를 한 번에 돌린 점검의 한 건이면 그 묶음과 몇 번째 입력인지
        m.put("batch", batchOf.apply(j.runId()));
        return m;
    }

    /** 통과했지만 합친 결과에서만 팀 테스트가 실패했거나, 브랜치에서 되던 요청이 합친 결과에서만 성공하지 못했는가(사람이 정상으로 확인해 둔 거절은 뺀다) */
    private static boolean needsReview(JsonNode rec) {
        if (rec == null || !"PASS".equals(rec.path("verdict").path("outcome").asString(""))) {
            return false;
        }
        for (JsonNode m : rec.path("failedAfterMerge")) {
            if (m.path("expectedBy").isEmpty()) {
                return true;
            }
        }
        return Cli.mergedOnlyTestFailure(rec);
    }

    /** 점검을 접수할 때 승인하지 않은 규칙 후보. 예제와 이 기록이 없던 때의 점검은 null이다. */
    private JsonNode pendingRules(RunJob j) {
        Path f = store.dir(j.runId()).resolve(PENDING_RULES);
        return Files.isRegularFile(f) ? JSON.readTree(f.toFile()) : null;
    }

    public Map<String, Object> detail(RunJob j) {
        JsonNode rec = store.record(j).orElse(null);
        Map<String, Object> m = summary(j);
        Map<String, Object> versions = new LinkedHashMap<>();
        for (String v : VERSIONS) {
            JsonNode id = rec == null ? null : rec.path("versions").get(v);
            versions.put(v, id == null || !id.isString() ? null : id.asString());
        }
        m.put("versions", versions);
        m.put("ruleVersion", rec == null ? null : textOrNull(rec.get("ruleVersion")));
        m.put("seed", rec == null ? null : rec.path("environment").get("seed"));
        m.put("logPath", store.root().getFileName() + "/" + j.runId() + "/runner.log");
        m.put("runnerRunId", j.runnerRunId());
        m.put("untestedSteps", Untested.steps(rec));
        m.put("error", j.error());
        m.put("cancelling", cancelling(j));
        Map<String, String> progress = j.status() == RunStatus.RUNNING ? progress(j) : null;
        m.put("progress", progress);
        m.put("progressStage", progress == null ? null : stages(j, progress));
        m.put("violations", rec == null ? null : rec.path("verdict").path("findings"));
        m.put("reasons", rec == null ? null : rec.path("verdict").path("reasons"));
        m.put("pendingRules", pendingRules(j));
        m.put("comparedToParent", rec == null ? null : rec.get("comparedToParent"));
        m.put("record", rec);
        return m;
    }

    /**
     * 실행 중 버전별 진행(추정). 실행기는 버전을 BASE→A→B→MERGED(→FIXED) 순서로 하나씩 돌며 시작할 때
     * 버전 폴더를 만들고, 관측에 성공하면 observation.json을 남긴다.
     * 직접 등록한 프로젝트는 빌드를 미리 함께 돌려 폴더가 일찍 생기므로, 폴더가 있다는 것만으로는 앞 버전이 끝났다고 보지 않는다.
     * pending = 아직 시작 전, running = 빌드나 실행 중, observed = 관측 기록 있음,
     * finished = 관측 없이 끝남(빌드 실패 등. 뒤 버전에 관측 기록이 생겨야 그렇게 본다).
     */
    Map<String, String> progress(RunJob j) {
        List<String> order = new ArrayList<>(VERSIONS.subList(0, 4));
        if (j.refs().fixed() != null) {
            order.add("FIXED");
        }
        Map<String, String> p = new LinkedHashMap<>();
        Optional<Path> dir = store.runnerDir(j);
        for (int i = 0; i < order.size(); i++) {
            String v = order.get(i);
            if (dir.isEmpty() || !Files.isDirectory(dir.get().resolve(v))) {
                p.put(v, "pending");
            } else if (Files.isRegularFile(dir.get().resolve(v).resolve("observation.json"))) {
                p.put(v, "observed");
            } else {
                boolean later = false;
                for (String w : order.subList(i + 1, order.size())) {
                    later |= Files.isRegularFile(dir.get().resolve(w).resolve("observation.json"));
                }
                p.put(v, later ? "finished" : "running");
            }
        }
        return p;
    }

    /**
     * 지금 돌고 있는(running) 버전이 어느 단계인지(추정). build = 빌드와 팀 테스트, run = 앱을 띄워 요청을 보내고 관측.
     * 실행기는 앱을 띄울 때 그 버전 폴더에 app.log나 container.log를 만들기 시작한다. 그 전이면 빌드 단계로 본다.
     */
    Map<String, String> stages(RunJob j, Map<String, String> progress) {
        Map<String, String> s = new LinkedHashMap<>();
        Optional<Path> dir = store.runnerDir(j);
        progress.forEach((v, p) -> {
            if ("running".equals(p)) {
                boolean started = dir.isPresent() && (Files.isRegularFile(dir.get().resolve(v).resolve("app.log"))
                        || Files.isRegularFile(dir.get().resolve(v).resolve("container.log")));
                s.put(v, started ? "run" : "build");
            }
        });
        return s;
    }

    /** 실행기 기록 폴더 안의 파일. 없으면 빈 값. */
    public Optional<Path> runnerFile(RunJob j, String version, String file) {
        return store.runnerDir(j).map(d -> d.resolve(version).resolve(file)).filter(Files::isRegularFile);
    }

    public Path inputFile(RunJob j) {
        return store.inputFile(j.runId());
    }

    public Path logFile(RunJob j) {
        return store.logFile(j.runId());
    }

    private static String textOrNull(JsonNode n) {
        return n == null || !n.isString() ? null : n.asString();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
