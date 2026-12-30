package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 묶음 점검: 두 브랜치를 입력 여러 개로 한 번에 점검한다.
 * 입력마다 입력 하나짜리 점검과 똑같은 실행(RunService)을 하나씩 접수하므로 입력별 판정은 따로 점검했을 때와 같은 코드가 낸다.
 * 묶음이 더하는 것은 셋이다. 접수한 순간의 커밋으로 모든 입력을 돌리고, 같은 커밋의 빌드를 한 번만 하고, 입력별 결과를 모아 전체 결과를 낸다.
 * 전체 결과는 입력별 판정을 세어 정할 뿐 새로 판정하지 않는다.
 *
 * <pre>
 * &lt;dataDir&gt;/batches/&lt;batchId&gt;.json   묶음에 든 실행 ID와 접수한 순간의 커밋
 * </pre>
 */
@Service
public class BatchService {
    /** 한 번에 받을 입력 수. 실행은 한 번에 하나씩 돌므로 너무 많으면 뒤의 점검이 오래 기다린다 */
    static final int MAX_INPUTS = 20;
    static final Pattern BATCH_ID = Pattern.compile("^B\\d{8}-\\d{6}-[0-9a-f]{4}$");
    private static final String CACHE_PREFIX = "mergeguard-builds-";
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    private static final DateTimeFormatter ID_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    /** @param source 입력의 출처 표시. 없으면 묶음의 것을 쓴다 */
    public record Item(JsonNode input, String source) {
    }

    /** @param saved true면 inputs 대신 프로젝트에 저장한 상황을 모두 돌린다 */
    public record CreateBatch(String projectId, String a, String b, String fixed, String source, List<Item> inputs, Boolean saved) {
    }

    /** 파일에 남기는 것. 결과는 여기 복사하지 않고 실행 기록에서 읽는다 */
    public record Batch(String batchId, String projectId, String domain, RunJob.Refs refs, Map<String, String> commits,
            Instant createdAt, List<String> runIds) {
    }

    private final RunService runs;
    private final ProjectRegistry projects;
    private final Path root;
    private final Path tmp;
    private final SavedInputs saved;
    private final Map<String, Batch> batches = new ConcurrentHashMap<>();
    /** 실행 ID에서 묶음 ID로 */
    private final Map<String, String> byRun = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    BatchService(RunService runs, ProjectRegistry projects, MergeGuardProperties props) throws IOException {
        this(runs, projects, Path.of(props.dataDir() == null ? "data" : props.dataDir()), Path.of(System.getProperty("java.io.tmpdir")));
    }

    BatchService(RunService runs, ProjectRegistry projects, Path dataDir, Path tmp) throws IOException {
        this.runs = runs;
        this.projects = projects;
        this.tmp = tmp;
        this.saved = new SavedInputs(dataDir);
        this.root = Files.createDirectories(dataDir.toAbsolutePath().normalize().resolve("batches"));
        try (Stream<Path> files = Files.list(root)) {
            for (Path f : files.filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
                try {
                    Batch b = JSON.readValue(f.toFile(), Batch.class);
                    if (BATCH_ID.matcher(String.valueOf(b.batchId())).matches() && b.runIds() != null) {
                        remember(b);
                        // 서버가 꺼질 때 끝나지 않은 실행은 실패로 남으므로 지난 묶음이 쓰던 빌드는 더 쓸 일이 없다
                        deleteTree(cache(b.batchId()));
                    }
                } catch (RuntimeException e) {
                    // 쓰다가 끊긴 파일. 실행 기록은 그대로 남아 있으므로 건드리지 않는다
                }
            }
        }
        runs.batches(this::membership, this::runFinished);
    }

    // ---------------------------------------------------------------- 접수

    SavedInputs saved() {
        return saved;
    }

    public Batch submit(CreateBatch req) {
        if (req != null && Boolean.TRUE.equals(req.saved())) {
            if (req.inputs() != null && !req.inputs().isEmpty()) {
                throw ApiException.badRequest("INVALID_REQUEST", "saved와 inputs는 함께 쓰지 않습니다");
            }
            ProjectRegistry.Project p = projects.find(String.valueOf(req.projectId()))
                    .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다"));
            List<Item> items = saved.list(p).stream().map(s -> new Item(s.input(), "saved:" + s.name())).toList();
            if (items.isEmpty()) {
                throw new ApiException(HttpStatus.CONFLICT, "NO_SAVED_INPUTS", "이 프로젝트에 저장한 상황이 없습니다. 화면의 점검 결과에서 \"늘 돌릴 상황으로 저장\"을 누르거나 --inputs로 입력 폴더를 주세요");
            }
            req = new CreateBatch(req.projectId(), req.a(), req.b(), req.fixed(), req.source(), items, null);
        }
        if (req == null || req.inputs() == null || req.inputs().isEmpty()) {
            throw ApiException.badRequest("INVALID_REQUEST", "inputs(입력 목록)가 필요합니다");
        }
        if (req.inputs().size() > MAX_INPUTS) {
            throw ApiException.badRequest("TOO_MANY_INPUTS", "한 번에 점검할 수 있는 입력은 " + MAX_INPUTS + "개까지입니다(받은 것 " + req.inputs().size() + "개)");
        }
        if (req.projectId() == null || req.a() == null || req.b() == null) {
            throw ApiException.badRequest("INVALID_REQUEST", "projectId, a, b가 필요합니다");
        }
        ProjectRegistry.Project project = projects.find(req.projectId())
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다"));
        // 하나라도 틀린 입력이 있으면 아무것도 시작하지 않는다. 몇 번째 입력의 무엇이 틀렸는지 모두 알린다
        List<String> problems = new ArrayList<>();
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (int i = 0; i < req.inputs().size(); i++) {
            Item item = req.inputs().get(i);
            String at = (i + 1) + "번째 입력";
            if (item == null || item.input() == null || item.input().isNull()) {
                problems.add(at + ": input이 없습니다");
                continue;
            }
            InputValidator.Checked checked = runs.check(project, item.input());
            checked.errors().forEach(e -> problems.add(at + ": " + e));
            if (checked.errors().isEmpty() && !project.domain().equals(checked.domain())) {
                problems.add(at + ": 입력 domain(" + checked.domain() + ")과 프로젝트 domain(" + project.domain() + ")이 다릅니다");
            }
            Integer first = seen.putIfAbsent(RunService.sha256(JSON.writeValueAsBytes(item.input())), i + 1);
            if (first != null) {
                problems.add(at + ": " + first + "번째 입력과 내용이 같습니다");
            }
        }
        if (!problems.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "입력 " + req.inputs().size() + "개 가운데 고칠 것이 있어 점검을 시작하지 않았습니다", problems);
        }
        // 접수한 순간의 커밋. 뒤의 입력을 돌릴 때 브랜치가 움직였어도 모든 입력이 같은 버전에서 돈다
        Map<String, String> commits = new LinkedHashMap<>();
        if (GitCheck.available() && Files.isDirectory(project.repo())) {
            try (GitReader git = new GitReader(project.repo())) {
                for (String[] side : new String[][] {{"A", req.a()}, {"B", req.b()}, {"FIXED", req.fixed()}}) {
                    if (side[1] != null && ProjectRegistry.BRANCH.matcher(side[1]).matches()) {
                        git.commit("refs/heads/" + side[1]).ifPresent(c -> commits.put(side[0], c));
                    }
                }
            }
        }
        String id = newId();
        RunService.Shared shared = commits.containsKey("A") && commits.containsKey("B") && (req.fixed() == null || commits.containsKey("FIXED"))
                ? new RunService.Shared(cache(id), commits.get("A"), commits.get("B"), commits.get("FIXED")) : null;
        List<String> runIds = new ArrayList<>();
        try {
            for (Item item : req.inputs()) {
                String source = item.source() != null ? item.source() : req.source();
                // 브랜치, 규칙, 격리 확인 같은 나머지 검사는 입력 하나짜리 점검과 같은 곳에서 한다
                runIds.add(runs.submit(new RunService.CreateRun(req.projectId(), req.a(), req.b(), req.fixed(), null, source,
                        item.input(), null, null), shared).runId());
            }
        } catch (RuntimeException e) {
            // 첫 입력에서 거절되면 아무것도 접수되지 않은 것이다. 도중에 거절됐다면 앞에 접수한 것을 거둔다
            for (String r : runIds) {
                try {
                    runs.cancel(r);
                } catch (ApiException ignored) {
                    // 이미 끝남
                }
            }
            throw e;
        }
        Batch b = new Batch(id, project.id(), project.domain(), new RunJob.Refs(req.a(), req.b(), req.fixed()), commits, Instant.now(), List.copyOf(runIds));
        write(b);
        remember(b);
        return b;
    }

    private synchronized String newId() {
        String id;
        do {
            id = "B" + ID_TIME.format(Instant.now()) + "-" + String.format("%04x", ThreadLocalRandom.current().nextInt(0x10000));
        } while (batches.containsKey(id) || Files.exists(file(id)));
        return id;
    }

    // ---------------------------------------------------------------- 조회

    public Batch get(String id) {
        Batch b = id == null || !BATCH_ID.matcher(id).matches() ? null : batches.get(id);
        if (b == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BATCH_NOT_FOUND", "묶음 점검 기록 없음: " + id);
        }
        return b;
    }

    public List<Map<String, Object>> list(int limit) {
        return batches.values().stream().sorted(Comparator.comparing(Batch::createdAt).thenComparing(Batch::batchId).reversed())
                .limit(Math.max(1, Math.min(limit, 500))).map(b -> view(b, false)).toList();
    }

    public Map<String, Object> detail(Batch b) {
        return view(b, true);
    }

    /**
     * 입력별 결과를 세어 전체 결과를 낸다. 전체 결과는 모든 입력이 끝난 뒤에만 있다.
     * 하나라도 위반이면 VIOLATION, 아니고 Git 충돌이면 TEXT_CONFLICT, 아니고 판정하지 못한 입력(보류, 입력 오류, 실패, 취소)이 하나라도 있으면 INCONCLUSIVE,
     * 모든 입력이 PASS일 때만 PASS다. 판정하지 못한 입력을 통과로 세지 않는다.
     */
    private Map<String, Object> view(Batch b, boolean withRuns) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String k : List.of("PASS", "VIOLATION", "TEXT_CONFLICT", "INCONCLUSIVE", "INVALID_INPUT", "failed", "cancelled", "unfinished")) {
            counts.put(k, 0);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        int violations = 0;
        int reused = 0;
        Instant started = null;
        Instant finished = null;
        boolean running = false;
        for (String id : b.runIds()) {
            RunJob job = runs.get(id);
            Map<String, Object> s = runs.summary(job);
            String status = String.valueOf(s.get("status"));
            String key;
            if (status.equals("queued") || status.equals("running")) {
                key = "unfinished";
                running |= status.equals("running");
            } else if (status.equals("failed")) {
                key = Boolean.TRUE.equals(s.get("cancelled")) ? "cancelled" : "failed";
            } else {
                key = counts.containsKey(String.valueOf(s.get("outcome"))) ? String.valueOf(s.get("outcome")) : "INCONCLUSIVE";
            }
            counts.merge(key, 1, Integer::sum);
            violations += s.get("violationCount") instanceof Integer n ? n : 0;
            if (job.startedAt() != null && (started == null || job.startedAt().isBefore(started))) {
                started = job.startedAt();
            }
            if (job.finishedAt() != null && (finished == null || job.finishedAt().isAfter(finished))) {
                finished = job.finishedAt();
            }
            if (withRuns) {
                Map<String, Object> detail = runs.detail(job);
                s.put("reasons", detail.get("reasons"));
                s.put("error", detail.get("error"));
                s.put("progress", detail.get("progress"));
                // 이 입력에서 앞선 입력의 빌드를 다시 쓴 버전
                List<String> from = new ArrayList<>();
                if (detail.get("record") instanceof JsonNode rec) {
                    rec.path("executions").forEachEntry((v, e) -> {
                        if (e.has("buildReused")) {
                            from.add(v);
                        }
                    });
                }
                s.put("buildsReused", from);
                reused += from.size();
                rows.add(s);
            }
        }
        int unfinished = counts.get("unfinished");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("batchId", b.batchId());
        m.put("projectId", b.projectId());
        m.put("domain", b.domain());
        Map<String, Object> refs = new LinkedHashMap<>();
        refs.put("a", b.refs().a());
        refs.put("b", b.refs().b());
        refs.put("fixed", b.refs().fixed());
        m.put("refs", refs);
        m.put("commits", b.commits());
        m.put("createdAt", b.createdAt());
        m.put("startedAt", started);
        m.put("finishedAt", unfinished == 0 ? finished : null);
        m.put("durationMs", unfinished == 0 && started != null && finished != null ? Duration.between(started, finished).toMillis() : null);
        m.put("status", unfinished == 0 ? "done" : running || unfinished < b.runIds().size() ? "running" : "queued");
        m.put("total", b.runIds().size());
        m.put("finished", b.runIds().size() - unfinished);
        m.put("outcome", unfinished > 0 ? null
                : counts.get("VIOLATION") > 0 ? "VIOLATION"
                : counts.get("TEXT_CONFLICT") > 0 ? "TEXT_CONFLICT"
                : counts.get("PASS") == b.runIds().size() ? "PASS" : "INCONCLUSIVE");
        m.put("counts", counts);
        m.put("violationCount", violations);
        if (withRuns) {
            m.put("buildsReused", reused);
            m.put("runs", rows);
        } else {
            m.put("runIds", b.runIds());
        }
        return m;
    }

    /** 실행 요약에 붙일 것: 어느 묶음의 몇 번째 입력인지. 묶음에 들지 않았으면 null */
    private Map<String, Object> membership(String runId) {
        String id = byRun.get(runId);
        Batch b = id == null ? null : batches.get(id);
        if (b == null) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("batchId", b.batchId());
        m.put("index", b.runIds().indexOf(runId) + 1);
        m.put("total", b.runIds().size());
        return m;
    }

    // ---------------------------------------------------------------- 취소, 지우기, 뒷정리

    /** 아직 끝나지 않은 입력을 모두 취소한다. 끝난 입력의 결과는 그대로 둔다. */
    public Batch cancel(String id) {
        Batch b = get(id);
        int cancelled = 0;
        for (String r : b.runIds()) {
            try {
                runs.cancel(r);
                cancelled++;
            } catch (ApiException e) {
                // 이미 끝난 입력
            }
        }
        if (cancelled == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_CANCELLABLE", "이미 끝난 점검이라 취소할 것이 없습니다: " + id);
        }
        return b;
    }

    /** 묶음과 그 안의 실행 기록을 모두 지운다. 되돌릴 수 없다. 하나라도 지울 수 없으면(끝나지 않음, 다른 기록이 가리킴) 아무것도 지우지 않는다. */
    public synchronized void delete(String id) {
        Batch b = get(id);
        for (String r : b.runIds()) {
            RunJob j = runs.get(r);
            if (j.status() == RunStatus.QUEUED || j.status() == RunStatus.RUNNING) {
                throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_FINISHED", "아직 끝나지 않은 점검은 지울 수 없습니다: " + id);
            }
        }
        // 실행 쪽이 "묶음에 든 실행"이라고 거절하지 않게 먼저 묶음에서 뺀다. 지우다 막히면 남은 것으로 묶음을 다시 적는다
        b.runIds().forEach(byRun::remove);
        List<String> left = new ArrayList<>(b.runIds());
        try {
            for (String r : b.runIds()) {
                runs.delete(r);
                left.remove(r);
            }
        } catch (RuntimeException e) {
            if (left.size() == b.runIds().size()) {
                remember(b);
            } else {
                Batch rest = new Batch(b.batchId(), b.projectId(), b.domain(), b.refs(), b.commits(), b.createdAt(), List.copyOf(left));
                write(rest);
                remember(rest);
            }
            throw e;
        }
        batches.remove(id);
        try {
            Files.deleteIfExists(file(id));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "RUN_DELETE_FAILED", "묶음 기록을 지우지 못했습니다: " + e.getMessage());
        }
        deleteTree(cache(id));
    }

    /** 묶음의 마지막 입력까지 끝나면 함께 쓰던 빌드를 지운다. 판정 근거는 실행 기록에 남아 있다. */
    private void runFinished(String runId) {
        String id = byRun.get(runId);
        Batch b = id == null ? null : batches.get(id);
        if (b == null) {
            return;
        }
        for (String r : b.runIds()) {
            if (r.equals(runId)) {
                continue;
            }
            Optional<RunStatus> s;
            try {
                s = Optional.of(runs.get(r).status());
            } catch (ApiException e) {
                s = Optional.empty();
            }
            if (s.isPresent() && (s.get() == RunStatus.QUEUED || s.get() == RunStatus.RUNNING)) {
                return;
            }
        }
        deleteTree(cache(id));
    }

    Path cache(String id) {
        return under(tmp, CACHE_PREFIX + checked(id));
    }

    private Path file(String id) {
        return under(root, checked(id) + ".json");
    }

    /** 묶음 ID 꼴이 아니면 경로를 만들지 않는다. */
    private static String checked(String id) {
        if (id == null || !BATCH_ID.matcher(id).matches()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BATCH_NOT_FOUND", "묶음 점검 기록 없음: " + id);
        }
        return id;
    }

    /** 기준 폴더 바로 아래의 이름 하나만 받는다. 붙인 뒤에도 기준 폴더 아래인지 다시 본다. */
    static Path under(Path base, String name) {
        Path b = base.toAbsolutePath().normalize();
        Path out = b.resolve(name).normalize();
        if (!out.startsWith(b) || !b.equals(out.getParent())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "받을 수 없는 이름입니다: " + name);
        }
        return out;
    }

    private void remember(Batch b) {
        batches.put(b.batchId(), b);
        b.runIds().forEach(r -> byRun.put(r, b.batchId()));
    }

    private void write(Batch b) {
        try {
            Path t = root.resolve(b.batchId() + ".json.tmp");
            JSON.writeValue(t.toFile(), b);
            Files.move(t, file(b.batchId()), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 이 서버가 만든 빌드 보관 폴더만 지운다. 임시 폴더 바로 아래의 정해진 이름이 아니거나 링크면 건드리지 않는다. */
    private void deleteTree(Path given) {
        Path base = tmp.toAbsolutePath().normalize();
        Path dir = given.toAbsolutePath().normalize();
        String name = dir.getFileName() == null ? "" : dir.getFileName().toString();
        if (!dir.startsWith(base) || !base.equals(dir.getParent()) || !name.startsWith(CACHE_PREFIX)
                || !BATCH_ID.matcher(name.substring(CACHE_PREFIX.length())).matches()
                || !Files.isDirectory(dir, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                p.toFile().setWritable(true);
                p.toFile().delete();
            });
        } catch (IOException | UncheckedIOException e) {
            // 임시 폴더라 남아도 다음에 켤 때 다시 치운다
        }
    }
}
