package mergeguard.runner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import mergeguard.runner.probe.ProbeCall;
import mergeguard.runner.probe.ProbeResult;
import mergeguard.verdict.Finding;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 사례 한 건(공지 또는 예약)을 BASE·A·B·MERGED(+FIXED)에서 실제로 실행하고, 관측값을 기존 판정 모듈에 넘긴다.
 * 판정 규칙은 여기 없다. 이 클래스는 버전 준비, 빌드, 실행, 기록만 하고, 도메인별 부분은 Domain이 맡는다.
 */
final class FourVersionRunner {
    /**
     * @param refA,refB    브랜치 이름(기록용)과 해석에 쓸 참조. 재실행 때는 pin*에 커밋 ID를 넣는다.
     * @param fixedRef     수정본 참조. 없으면 null
     * @param isolation    docker 또는 process
     * @param parentRunId  재실행·수정 재검증일 때 원래 실행 ID
     * @param adapterFile,rulesFile 직접 등록한 프로젝트의 연결 파일과 승인된 규칙. 공지·예약은 null
     * @param buildCache   같은 커밋의 빌드 결과를 다시 쓸 폴더(입력 여러 개를 한 번에 점검할 때). 보통은 null이고 그러면 언제나 새로 빌드한다
     */
    record Request(Path repo, String refA, String refB, String fixedRef, String pinA, String pinB, String pinFixed,
            Path inputFile, String isolation, String image, Path runsDir, String parentRunId, String kind,
            Path adapterFile, Path rulesFile, Path buildCache) {
        Request(Path repo, String refA, String refB, String fixedRef, String pinA, String pinB, String pinFixed,
                Path inputFile, String isolation, String image, Path runsDir, String parentRunId, String kind,
                Path adapterFile, Path rulesFile) {
            this(repo, refA, refB, fixedRef, pinA, pinB, pinFixed, inputFile, isolation, image, runsDir, parentRunId, kind,
                    adapterFile, rulesFile, null);
        }
    }

    /** 등록된 실험 프로젝트(notice-lab, booking-lab)의 공통 고정 실행 규격. */
    static final String BUILD_ARTIFACT = "build/libs/app.jar";
    static final List<String> BUILD_COMMAND = List.of("sh", "gradlew", "--no-daemon", "--quiet", "--console=plain",
            "bootJar", "test", "--continue");
    static final Duration BUILD_LIMIT = Duration.ofSeconds(300);
    static final int READY_SECONDS = 60;
    /** 내려받기가 잠깐 거절됐을 때 빌드를 다시 하기 전에 기다리는 시간. 테스트에서 줄인다. */
    static java.time.Duration RETRY_WAIT = java.time.Duration.ofSeconds(20);

    private static final ObjectMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    private static final Pattern SUITE = Pattern.compile("<testsuite [^>]*>");

    private final Request req;
    private final String runId;
    private final Path runDir;
    private final Map<String, Object> record = new LinkedHashMap<>();
    private final Map<String, Object> executions = new LinkedHashMap<>();
    private final Map<String, String> observationHashes = new TreeMap<>();
    private Domain domain;

    FourVersionRunner(Request req) throws IOException {
        this.req = req;
        this.runId = "R" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC).format(Instant.now())
                + "-" + String.format("%04x", ThreadLocalRandom.current().nextInt(0x10000));
        this.runDir = Files.createDirectories(req.runsDir().resolve(runId));
    }

    String runId() {
        return runId;
    }

    /** @return 기록한 run.json 내용 */
    Map<String, Object> run() throws IOException {
        Instant started = Instant.now();
        record.put("runId", runId);
        record.put("parentRunId", req.parentRunId());
        record.put("kind", req.kind());
        record.put("startedAt", started.toString());

        // 1. 입력: 사본을 실행 기록에 고정하고 해시를 남긴다. 도메인은 입력의 domain 값으로 고른다.
        byte[] inputBytes = Files.readAllBytes(req.inputFile());
        Files.write(runDir.resolve("input.json"), inputBytes);
        domain = Domain.forInput(inputBytes, pin(req.adapterFile(), "adapter.json"), pin(req.rulesFile(), "rules.json"));
        record.put("domain", domain.name());
        record.put("source", req.inputFile().toString());
        record.put("inputFile", "input.json");
        record.put("inputSha256", sha256(inputBytes));
        boolean inputOk = domain.parse();
        record.put("caseId", domain.caseId());

        Map<String, Object> project = new LinkedHashMap<>();
        project.put("repo", req.repo().toAbsolutePath().normalize().toString());
        project.put("refA", req.refA());
        project.put("refB", req.refB());
        project.put("refFixed", req.fixedRef());
        record.put("project", project);
        record.put("ruleVersion", domain.ruleVersion());

        if (!inputOk) {
            return finish(started, domain.judge());
        }

        // 2. 버전 해석. 원본 저장소는 읽기만 한다.
        Path repo = req.repo();
        if (!GitWorkspace.isRepository(repo)) {
            return finish(started, inconclusive("NOT_A_GIT_REPOSITORY"));
        }
        String before = GitWorkspace.snapshot(repo);
        Optional<String> commitA = GitWorkspace.resolveCommit(repo, req.pinA() != null ? req.pinA() : req.refA());
        Optional<String> commitB = GitWorkspace.resolveCommit(repo, req.pinB() != null ? req.pinB() : req.refB());
        Optional<String> commitFixed = req.fixedRef() == null ? Optional.empty()
                : GitWorkspace.resolveCommit(repo, req.pinFixed() != null ? req.pinFixed() : req.fixedRef());
        if (commitA.isEmpty() || commitB.isEmpty() || (req.fixedRef() != null && commitFixed.isEmpty())) {
            return finish(started, inconclusive("UNKNOWN_REF"));
        }
        List<String> bases = GitWorkspace.mergeBases(repo, commitA.get(), commitB.get());
        Map<String, Object> versions = new LinkedHashMap<>();
        record.put("versions", versions);
        versions.put("A", commitA.get());
        versions.put("B", commitB.get());
        domain.branches(req.refA(), commitA.get(), req.refB(), commitB.get(),
                (then, now) -> GitWorkspace.sameCode(repo, then, now));
        if (commitFixed.isPresent()) {
            versions.put("FIXED", commitFixed.get());
        }
        if (bases.size() != 1) {
            record.put("mergeBaseCandidates", bases);
            return finish(started, inconclusive("NO_UNIQUE_MERGE_BASE"));
        }
        versions.put("BASE", bases.get(0));

        Path work = Files.createTempDirectory("mergeguard-" + runId + "-");
        try {
            // 3. 임시 병합을 먼저 한다. 충돌이면 아무것도 실행하지 않는다.
            Map<Version, Path> sources = new EnumMap<>(Version.class);
            Path mergedSrc = work.resolve("MERGED").resolve("src");
            Files.createDirectories(mergedSrc.getParent());
            Exec.Result cloned = GitWorkspace.cloneAt(repo, commitA.get(), mergedSrc);
            if (!cloned.ok()) {
                record.put("cloneError", cloned.output().strip());
                return finish(started, inconclusive("CLONE_FAILED"));
            }
            GitWorkspace.MergeResult merge = GitWorkspace.mergeInto(mergedSrc, commitB.get());
            Map<String, Object> mergeRec = new LinkedHashMap<>();
            mergeRec.put("clean", merge.merged());
            mergeRec.put("conflictFiles", merge.conflictFiles());
            mergeRec.put("gitOutput", merge.output().strip());
            record.put("merge", mergeRec);
            if (!merge.merged()) {
                if (merge.conflictFiles().isEmpty()) {
                    return finish(started, inconclusive("MERGE_ERROR"));
                }
                return finish(started, new Verdict(Outcome.TEXT_CONFLICT, List.of(), merge.conflictFiles(), List.of()),
                        Map.of());
            }
            versions.put("MERGED", merge.mergedCommit());
            sources.put(Version.MERGED, mergedSrc);

            // 4. 실행 환경 준비
            Isolation isolation;
            try {
                isolation = "docker".equals(req.isolation()) ? Isolation.Docker.prepare(req.image(), work)
                        : new Isolation.LocalProcess();
            } catch (Isolation.Docker.PrepareFailed e) {
                // Docker가 꺼진 것과 이미지를 받지 못한 것을 다른 이유로 알린다(둘 다 판정 보류다)
                record.put("environmentError", e.getMessage());
                return finish(started, inconclusive(e.code()));
            } catch (IOException e) {
                record.put("environmentError", e.getMessage());
                return finish(started, inconclusive("ISOLATION_UNAVAILABLE"));
            }
            Map<String, Object> env = new LinkedHashMap<>();
            env.put("isolation", isolation.name());
            env.put("id", isolation.environmentId());
            env.put("timezone", "UTC");
            env.put("seed", null);
            env.put("seedNote", "실험 앱에 난수 사용 없음");
            env.put("buildCommand", String.join(" ", BUILD_COMMAND));
            env.put("limits", Map.of("buildSeconds", BUILD_LIMIT.toSeconds(), "readySeconds", READY_SECONDS,
                    "runSeconds", 120));
            record.put("environment", env);

            // 5. 버전마다 새 복제본 → 빌드 → 새 환경에서 같은 입력 실행 (순차)
            List<Version> order = new ArrayList<>(Version.REQUIRED);
            if (commitFixed.isPresent()) {
                order.add(Version.FIXED);
            }
            //    빌드만 미리 함께 돌릴 수 있다(직접 등록한 프로젝트). 실행과 관측은 언제나 순서대로 한 번에 하나다.
            int parallel = Math.min(domain.buildParallelism(), order.size());
            Map<Version, java.util.concurrent.Future<Prebuilt>> prebuilt = new EnumMap<>(Version.class);
            java.util.concurrent.ExecutorService pool = parallel > 1 ? java.util.concurrent.Executors.newFixedThreadPool(parallel) : null;
            try {
                if (pool != null) {
                    env.put("buildParallelism", parallel);
                    for (Version v : order) {
                        Path ready = sources.get(v);
                        prebuilt.put(v, pool.submit(() -> prebuild(v, ready, repo, (String) versions.get(v.name()), work)));
                    }
                }
                for (Version v : order) {
                    Path src = sources.get(v);
                    Prebuilt built = null;
                    if (pool != null) {
                        try {
                            built = prebuilt.get(v).get();
                        } catch (java.util.concurrent.ExecutionException e) {
                            throw new IOException("빌드 준비 실패: " + e.getCause(), e.getCause());
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                            throw new IOException("중단됨", e);
                        }
                        src = built.src();
                    }
                    if (src == null) {
                        src = work.resolve(v.name()).resolve("src");
                        Files.createDirectories(src.getParent());
                        Exec.Result c = built != null ? built.cloned() : GitWorkspace.cloneAt(repo, (String) versions.get(v.name()), src);
                        if (!c.ok()) {
                            domain.fail(v, ObservationStatus.ENVIRONMENT_ERROR);
                            executions.put(v.name(), Map.of("status", "ENVIRONMENT_ERROR", "detail",
                                    "복제 실패: " + c.output().strip()));
                            continue;
                        }
                    }
                    executeVersion(v, src, work.resolve(v.name()), isolation, built, (String) versions.get(v.name()));
                }
            } finally {
                if (pool != null) {
                    pool.shutdownNow();
                }
            }
            // 거절된 요청은 네 버전을 다 본 뒤에야 가릴 수 있다. 버전마다 답이 달랐던 거절은 여기서 그 버전의 관측 실패가 된다.
            domain.settle().forEach((v, detail) -> {
                @SuppressWarnings("unchecked")
                Map<String, Object> rec = (Map<String, Object>) executions.get(v.name());
                rec.remove("observationSha256");
                observationHashes.remove(v.name());
                fail(v, rec, ObservationStatus.ENVIRONMENT_ERROR, "PROBE_FAILED: " + detail);
            });
            record.put("executions", executions);

            // 6. 판정은 기존 모듈이 한다.
            record.putAll(domain.notes());
            return finish(started, domain.judge());
        } finally {
            record.put("sourceRepoUnchanged", before.equals(GitWorkspace.snapshot(repo)));
            deleteTree(work);
            record.put("workspaceRemoved", !Files.exists(work));
        }
    }

    /** 실행에 쓴 파일의 사본을 기록 폴더에 고정한다. 재실행은 이 사본을 쓴다. */
    private String pin(Path file, String name) throws IOException {
        if (file == null) {
            return null;
        }
        byte[] b = Files.readAllBytes(file);
        Files.write(runDir.resolve(name), b);
        record.put(name.replace(".json", "Sha256"), sha256(b));
        return new String(b, StandardCharsets.UTF_8);
    }

    /** 미리 해 둔 복제와 빌드. src가 null이면 복제에 실패한 것이고 cloned에 이유가 있다. build가 null이면 빌드 도구가 없다. */
    private record Prebuilt(Path src, Exec.Result cloned, List<String> command, Exec.Result build, long buildMs, BuildCache.Hit reused) {
    }

    /** 이 버전을 이미 빌드해 둔 것이 있으면 그것. --build-cache를 주지 않았으면 언제나 null이다. */
    private BuildCache.Hit reusable(String commit, Path src, Path root, List<String> command) {
        return req.buildCache() == null ? null : BuildCache.find(req.buildCache(), buildKey(commit, src, root, command));
    }

    private String buildKey(String commit, Path src, Path root, List<String> command) {
        return BuildCache.key(commit, (String) record.get("adapterSha256"), src.relativize(root).toString(), command);
    }

    /** 다른 버전과 함께 돌려도 되는 부분: 복제와 빌드. 버전마다 폴더와 로그가 따로다. */
    private Prebuilt prebuild(Version v, Path ready, Path repo, String commit, Path work) throws IOException {
        Path src = ready;
        if (src == null) {
            src = work.resolve(v.name()).resolve("src");
            Files.createDirectories(src.getParent());
            Exec.Result c = GitWorkspace.cloneAt(repo, commit, src);
            if (!c.ok()) {
                return new Prebuilt(null, c, null, null, 0, null);
            }
        }
        Path evidence = Files.createDirectories(runDir.resolve(v.name()));
        Path root = domain.projectRoot(src);
        List<String> command = domain.buildCommand(root);
        if (command == null) {
            return new Prebuilt(src, null, null, null, 0, null);
        }
        BuildCache.Hit reused = reusable(commit, src, root, command);
        if (reused != null) {
            return new Prebuilt(src, null, command, null, 0, reused);
        }
        long t0 = System.nanoTime();
        Exec.Result build = buildRetrying(command, root, domain.buildLimit(), evidence.resolve("build.log"));
        return new Prebuilt(src, null, command, build, (System.nanoTime() - t0) / 1_000_000, null);
    }

    /** 빌드한다. 내려받기 거절(429)처럼 잠깐의 일로 실패했으면 조금 기다렸다 한 번만 다시 한다. 처음 로그는 build-first.log로 남긴다. */
    static Exec.Result buildRetrying(List<String> command, Path root, java.time.Duration limit, Path log) {
        Exec.Result first = MavenWrapper.build(command, root, limit, log);
        if (first.ok() || first.timedOut() || !BuildHints.transientDownload(first.output())) {
            return first;
        }
        try {
            if (Files.isRegularFile(log)) {
                Files.copy(log, log.resolveSibling("build-first.log"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            Thread.sleep(RETRY_WAIT.toMillis());
        } catch (IOException e) {
            // 처음 로그를 남기지 못해도 다시 해 본다
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return first;
        }
        return MavenWrapper.build(command, root, limit, log);
    }

    private void executeVersion(Version v, Path src, Path versionWork, Isolation isolation, Prebuilt built, String commit) throws IOException {
        Path evidence = Files.createDirectories(runDir.resolve(v.name()));
        Map<String, Object> rec = new LinkedHashMap<>();
        executions.put(v.name(), rec);
        rec.put("expectedFeatures", domain.expectedFeatures(v));

        domain.source(v, src);
        ProbeCall probeCall = domain.probeCall(READY_SECONDS, v);
        // 빌드, 실행 jar 찾기, 팀 테스트 결과 읽기는 프로젝트 폴더에서 한다(보통 저장소 맨 위, 연결 파일에 projectDir이 있으면 그 하위 폴더)
        Path root = domain.projectRoot(src);
        List<String> buildCommand = built != null ? built.command() : domain.buildCommand(root);
        if (buildCommand == null) {
            fail(v, rec, ObservationStatus.BUILD_FAILED, root.equals(src)
                    ? "빌드 도구를 찾지 못함: 저장소 최상위에 gradlew(Gradle Wrapper) 또는 pom.xml(Maven)이 있어야 한다. "
                            + "프로젝트가 하위 폴더에 있으면 연결 파일에 projectDir을 적는다"
                    : "빌드 도구를 찾지 못함: 이 버전의 " + src.relativize(root) + " 폴더(연결 파일의 projectDir)에 gradlew(Gradle Wrapper)나 pom.xml(Maven)이 없다");
            return;
        }
        if (!buildCommand.equals(BUILD_COMMAND)) {
            rec.put("buildCommand", String.join(" ", buildCommand));
        }
        BuildCache.Hit reused = built != null ? built.reused() : reusable(commit, src, root, buildCommand);
        Path jar;
        if (reused != null) {
            // 같은 묶음의 앞선 입력이 이 커밋을 이미 빌드했다. 빌드와 팀 테스트는 입력을 읽지 않으므로 그 결과를 쓴다
            if (reused.log() != null) {
                Files.copy(reused.log(), evidence.resolve("build.log"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            rec.put("buildMs", 0L);
            rec.put("buildReused", Map.of("builtBy", reused.builtBy(), "buildMs", reused.buildMs()));
            rec.put("teamTests", reused.teamTests());
            jar = reused.jar();
        } else {
            long t0 = System.nanoTime();
            Exec.Result build = built != null ? built.build()
                    : buildRetrying(buildCommand, root, domain.buildLimit(), evidence.resolve("build.log"));
            rec.put("buildMs", built != null ? built.buildMs() : (System.nanoTime() - t0) / 1_000_000);
            rec.put("teamTests", teamTests(root));
            jar = domain.artifact(root);
            if (build.timedOut()) {
                fail(v, rec, ObservationStatus.TIMEOUT, "빌드 제한 시간 초과");
                return;
            }
            if (jar == null && !build.ok() && BuildHints.transientDownload(build.output())) {
                // 코드가 아니라 내려받기가 실패한 것이다. 합친 버전에서만 나도 합쳐서 생긴 문제로 보이지 않게 빌드 실패와 가른다
                fail(v, rec, ObservationStatus.ENVIRONMENT_ERROR, "DOWNLOAD_FAILED: 의존성을 내려받다 거절되거나 연결이 끊겼다(한 번 다시 해 봄). "
                        + "코드 때문이 아닐 수 있으니 잠시 뒤 다시 점검한다, build.log 참고");
                return;
            }
            if (jar == null && !build.ok()) {
                List<String> hints = BuildHints.build(build.output());
                fail(v, rec, ObservationStatus.BUILD_FAILED, "빌드 실패(종료 코드 " + build.exit() + ")"
                        + (hints.isEmpty() ? "" : ". 할 일: " + String.join(" / ", hints)) + ", build.log 참고");
                return;
            }
            if (jar == null) {
                fail(v, rec, ObservationStatus.BUILD_FAILED, buildCommand.contains("gradlew")
                        ? "실행할 jar를 build/libs에서 하나로 정하지 못함(기본 " + BUILD_ARTIFACT + "), build.log 참고"
                        : "빌드 뒤 target에서 실행할 jar를 하나로 정하지 못함, build.log 참고");
                return;
            }
            if (req.buildCache() != null) {
                BuildCache.store(req.buildCache(), buildKey(commit, src, root, buildCommand), jar,
                        teamTests(root), (Long) rec.get("buildMs"), runId, evidence.resolve("build.log"));
            }
        }

        long t1 = System.nanoTime();
        Isolation.Outcome out = isolation.execute(runId + "-" + v.name(), jar, probeCall,
                versionWork.resolve("run"), evidence);
        rec.put("runMs", (System.nanoTime() - t1) / 1_000_000);
        if (out.timedOut()) {
            fail(v, rec, ObservationStatus.TIMEOUT, "실행 제한 시간 초과");
            return;
        }
        if (out.probe() == null) {
            fail(v, rec, ObservationStatus.ENVIRONMENT_ERROR, out.environmentError());
            return;
        }
        ProbeResult probe = out.probe();
        JSON.writeValue(evidence.resolve("observation.json").toFile(), probe);
        rec.put("observationFile", v.name() + "/observation.json");
        rec.put("features", probe.features());
        if ("NOT_READY".equals(probe.status())) {
            // 한 브랜치가 새 설정을 요구하기 시작하면 그 버전만 켜지지 않는다. 앱 로그에서 알아본 까닭을 함께 적는다
            Path appLog = evidence.resolve("app.log");
            List<String> hints = BuildHints.app(Files.isRegularFile(appLog) ? Files.readString(appLog) : null);
            fail(v, rec, ObservationStatus.TIMEOUT, probe.detail() + (hints.isEmpty() ? "" : ". 할 일: " + String.join(" / ", hints)));
            return;
        }
        if (!"OK".equals(probe.status())) {
            // 예기치 않은 API 누락·서버 오류는 기능 미지원으로 보지 않는다.
            ObservationStatus why = domain.incomplete(v, probe);
            fail(v, rec, why, (why == ObservationStatus.ENVIRONMENT_ERROR ? "PROBE_FAILED: " : "") + probe.detail());
            return;
        }
        String problem = domain.featureProblem(v, probe.features());
        if (problem != null) {
            fail(v, rec, ObservationStatus.ENVIRONMENT_ERROR, "FEATURE_MISMATCH: " + problem);
            return;
        }
        Domain.Observed observed = domain.accept(v, probe);
        observationHashes.put(v.name(), observed.sha256());
        rec.put("status", "OK");
        rec.putAll(observed.summary());
        rec.put("observationSha256", observed.sha256());
    }

    private void fail(Version v, Map<String, Object> rec, ObservationStatus status, String detail) {
        rec.put("status", status.name());
        rec.put("detail", detail);
        domain.fail(v, status);
    }

    /** 테스트 보고서를 찾지 않는 폴더. 모듈이 아니거나 남의 결과가 들어 있을 수 있다. */
    private static final java.util.Set<String> NOT_MODULES = java.util.Set.of(".git", ".gradle", ".mvn", ".idea", "node_modules", "buildSrc",
            "build", "target", "src");
    /** 모듈 폴더를 찾아 내려가는 깊이. services/api/ 같은 두 단계 모듈까지 본다(실행 jar를 찾는 깊이와 같다). */
    private static final int MODULE_DEPTH = 2;

    /**
     * 저장소가 원래 가진 테스트 결과. 판정에는 쓰지 않고 기록만 한다.
     * 여러 모듈 프로젝트는 보고서가 모듈 폴더(app/target/surefire-reports 같은)에 생기므로 맨 위와 모듈 폴더의 것을 모두 더한다.
     */
    static Map<String, Object> teamTests(Path src) {
        int tests = 0;
        int failed = 0;
        try {
            for (Path dir : reportDirs(src)) {
                try (Stream<Path> files = Files.list(dir)) {
                    for (Path f : (Iterable<Path>) files.filter(p -> p.getFileName().toString().endsWith(".xml"))::iterator) {
                        // 속성 순서가 도구마다 달라 이름으로 읽는다.
                        Matcher m = SUITE.matcher(Files.readString(f));
                        if (m.find()) {
                            tests += attr(m.group(), "tests");
                            failed += attr(m.group(), "failures") + attr(m.group(), "errors");
                        }
                    }
                }
            }
        } catch (IOException | java.io.UncheckedIOException e) {
            return Map.of("status", "UNREADABLE");
        }
        if (tests == 0) {
            return Map.of("status", "NOT_RUN");
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", failed == 0 ? "PASSED" : "FAILED");
        m.put("tests", tests);
        m.put("failed", failed);
        return m;
    }

    /** Gradle(build/test-results/test)과 Maven(target/surefire-reports)의 결과 폴더. 프로젝트 맨 위와 그 아래 모듈 폴더에서 찾는다. */
    private static List<Path> reportDirs(Path src) throws IOException {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(src, MODULE_DEPTH)) {
            for (Path module : walk.filter(Files::isDirectory).sorted().toList()) {
                boolean skip = false;
                for (Path part : src.relativize(module)) {
                    skip |= NOT_MODULES.contains(part.toString());
                }
                if (skip) {
                    continue;
                }
                for (String where : List.of("build/test-results/test", "target/surefire-reports")) {
                    Path dir = module.resolve(where);
                    if (Files.isDirectory(dir)) {
                        out.add(dir);
                    }
                }
            }
        }
        return out;
    }

    private static int attr(String tag, String name) {
        Matcher m = Pattern.compile(" " + name + "=\"(\\d+)\"").matcher(tag);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    private Map<String, Object> finish(Instant started, Domain.Judged judged) {
        return finish(started, judged.verdict(), judged.checks());
    }

    private Map<String, Object> finish(Instant started, Verdict verdict) {
        return finish(started, verdict, Map.of());
    }

    private Map<String, Object> finish(Instant started, Verdict verdict, Map<String, Object> checks) {
        record.put("checks", checks);

        List<Map<String, Object>> findings = new ArrayList<>();
        List<String> signature = new ArrayList<>();
        signature.add(verdict.outcome().name());
        signature.addAll(verdict.reasons());
        for (Finding f : verdict.findings()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("rule", f.key().rule());
            m.put("subjectId", f.key().subjectId());
            m.put("classification", f.classification().name());
            m.put("firstSeen", f.firstSeen().name());
            m.put("violatedIn", f.violatedIn().stream().sorted().map(Enum::name).toList());
            m.put("presentInMerged", f.presentInMerged());
            m.put("resolvedInFixed", f.resolvedInFixed());
            Violation ev = f.evidence().get(f.firstSeen());
            m.put("expected", ev == null ? null : ev.expected());
            m.put("actual", ev == null ? null : ev.actual());
            findings.add(m);
            signature.add(f.key() + ":" + f.classification() + ":" + m.get("violatedIn") + ":" + f.resolvedInFixed());
        }
        List<Map<String, Object>> fixedOnly = new ArrayList<>();
        for (Violation x : verdict.fixedOnlyViolations()) {
            fixedOnly.add(Map.of("rule", x.rule(), "subjectId", x.subjectId(), "expected", String.valueOf(x.expected()),
                    "actual", String.valueOf(x.actual())));
            signature.add("FIXED_ONLY:" + x.key());
        }
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("outcome", verdict.outcome().name());
        v.put("reasons", verdict.reasons());
        v.put("findings", findings);
        v.put("fixedOnlyViolations", fixedOnly);
        record.put("verdict", v);
        record.put("verdictSha256", sha256(String.join("\n", signature).getBytes(StandardCharsets.UTF_8)));
        record.put("observationSha256", observationHashes);
        record.put("durationMs", Duration.between(started, Instant.now()).toMillis());
        return record;
    }

    void write() throws IOException {
        JSON.writeValue(runDir.resolve("run.json").toFile(), record);
    }

    Map<String, Object> record() {
        return record;
    }

    private static Verdict inconclusive(String reason) {
        return new Verdict(Outcome.INCONCLUSIVE, List.of(), List.of(reason), List.of());
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void deleteTree(Path root) {
        if (!Files.exists(root)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                p.toFile().setWritable(true);
                p.toFile().delete();
            });
        } catch (IOException ignored) {
            // 남은 경우 workspaceRemoved=false로 기록된다.
        }
    }
}
