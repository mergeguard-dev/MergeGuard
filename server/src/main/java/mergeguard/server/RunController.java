package mergeguard.server;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
class RunController {
    static final int VERSION_LOG_TAIL = 64 * 1024;
    static final int RUNNER_LOG_TAIL = 256 * 1024;
    private static final Set<String> LOG_NAMES = Set.of("build", "app", "container");
    private static final MediaType TEXT = new MediaType("text", "plain", java.nio.charset.StandardCharsets.UTF_8);

    private final RunService runs;
    private final ProjectRegistry projects;
    private final AnalysisService analyses;
    private final WeakIsolation weak;
    private final SameOrigin origin;
    private final ApprovalToken approval;

    RunController(RunService runs, ProjectRegistry projects, AnalysisService analyses, WeakIsolation weak, SameOrigin origin,
            ApprovalToken approval) {
        this.approval = approval;
        this.weak = weak;
        this.origin = origin;
        this.runs = runs;
        this.projects = projects;
        this.analyses = analyses;
    }

    /** 화면이 그대로 붙여 넣을 명령을 보여 줄 수 있게 이 서버의 터미널 명령과 플러그인 위치를 알려 준다. */
    @GetMapping("/system")
    Map<String, Object> system() {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("api", "1.17");
        m.put("import", true);
        java.nio.file.Path app = Install.app();
        m.put("version", Install.version(app));
        // mergeguard stop이 끄려는 프로세스가 이 서버인지 확인할 때 쓴다
        m.put("pid", ProcessHandle.current().pid());
        m.put("cli", Install.cli(app).toString());
        m.put("plugin", Install.plugin(app).toString());
        // 각 버전을 어떻게 띄우는지. process면 화면이 격리가 약하다고 알리고, unconfirmed면 약한 격리로 점검해도 되는지 묻는다.
        m.put("isolation", weak.state());
        // 확인을 물어 정한 것인지. 그렇다면 화면에서 확인을 취소할 수 있다
        m.put("isolationAsked", weak.asks());
        // Git이 없으면 화면이 "Git이 필요합니다"를 띄운다. 불러오기와 점검은 GIT_MISSING으로 거절된다
        m.put("git", GitCheck.available());
        return m;
    }

    record WeakIsolationRequest(Boolean confirm) {
    }

    /**
     * Docker 없이 약한 격리로 점검해도 된다는 확인을 적거나 취소한다. 사람이 화면에서 누른 것만 받는다.
     * 스크립트나 AI 도구가 대신 확인하지 못하도록 Origin이 없는 요청은 거절한다.
     */
    @PostMapping("/system/weak-isolation")
    Map<String, Object> weakIsolation(@RequestBody(required = false) WeakIsolationRequest body, HttpServletRequest req) {
        origin.screenOnly(req);
        if (body == null || body.confirm() == null) {
            throw ApiException.badRequest("INVALID_REQUEST", "confirm(true 또는 false)이 필요합니다");
        }
        if (!weak.asks()) {
            throw ApiException.badRequest("INVALID_REQUEST", "이 서버는 격리 방식을 시작할 때 정했습니다. 바꾸려면 MergeGuard를 다시 시작하세요");
        }
        if (body.confirm()) {
            weak.confirm("screen");
        } else {
            weak.withdraw();
        }
        return system();
    }

    @GetMapping("/projects")
    List<Map<String, Object>> projects() {
        return projects.all().stream().map(p -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.id());
            m.put("domain", p.domain());
            m.put("title", p.title());
            List<String> branches = projects.branches(p);
            m.put("branches", branches);
            m.put("available", !branches.isEmpty());
            // 직접 등록한 프로젝트는 연결 파일을 쓸 수 있고 판정에 쓸 승인된 규칙이 있어야 점검할 수 있다. 첫 화면이 "점검 시작" 대신 남은 준비로 보낸다.
            m.put("ready", !p.custom() || runs.custom().adapterBlock(p) == null && CustomProjects.judging(runs.custom().approved(p)));
            m.put("suggested", projects.suggested(p, branches));
            m.put("example", p.example());
            m.put("origin", p.origin());
            return m;
        }).toList();
    }

    @PostMapping("/runs")
    ResponseEntity<Map<String, Object>> create(@RequestBody(required = false) RunService.CreateRun body) {
        GitCheck.require();
        RunJob job = body != null && body.analysisId() != null ? analyses.runEdited(body) : runs.submit(body);
        return ResponseEntity.accepted().location(URI.create("/api/runs/" + job.runId())).body(runs.detail(job));
    }

    @GetMapping("/runs")
    List<Map<String, Object>> list(@RequestParam(defaultValue = "50") int limit) {
        return runs.list(limit);
    }

    @GetMapping("/runs/{runId}")
    Map<String, Object> get(@PathVariable String runId) {
        return runs.detail(runs.get(runId));
    }

    /** 끝난 점검 기록을 지운다. 되돌릴 수 없으므로 사람이 화면에서 누른 것만 받는다(스크립트나 AI 도구는 지우지 못한다). */
    @DeleteMapping("/runs/{runId}")
    ResponseEntity<Void> delete(@PathVariable String runId, HttpServletRequest req) {
        origin.screenOnly(req);
        runs.delete(runId);
        return ResponseEntity.noContent().build();
    }

    /** 기다리거나 돌고 있는 점검을 취소한다. 돌던 점검은 뒷정리가 끝나야 status가 failed로 바뀐다. 화면에서 누른 것과 터미널의 check를 Ctrl+C로 멈춘 것만 받는다. */
    @PostMapping("/runs/{runId}/cancel")
    ResponseEntity<Map<String, Object>> cancel(@PathVariable String runId, HttpServletRequest req) {
        if (!approval.matches(req)) {
            origin.screenOnly(req);
        }
        return ResponseEntity.accepted().body(runs.detail(runs.cancel(runId)));
    }

    @PostMapping("/runs/{runId}/replay")
    ResponseEntity<Map<String, Object>> replay(@PathVariable String runId) {
        RunJob job = runs.replay(runId);
        return ResponseEntity.accepted().location(URI.create("/api/runs/" + job.runId())).body(runs.detail(job));
    }

    @GetMapping("/runs/{runId}/input")
    ResponseEntity<byte[]> input(@PathVariable String runId) throws IOException {
        RunJob job = runs.get(runId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + job.runId() + "-" + job.caseId() + ".json\"")
                .body(Files.readAllBytes(runs.inputFile(job)));
    }

    @GetMapping("/runs/{runId}/log")
    ResponseEntity<byte[]> log(@PathVariable String runId) throws IOException {
        Path f = runs.logFile(runs.get(runId));
        byte[] body = Files.isRegularFile(f) ? tail(f, RUNNER_LOG_TAIL) : new byte[0];
        return ResponseEntity.ok().contentType(TEXT).body(body);
    }

    @GetMapping("/runs/{runId}/versions/{version}/observation")
    ResponseEntity<byte[]> observation(@PathVariable String runId, @PathVariable String version) throws IOException {
        RunJob job = runs.get(runId);
        checkVersion(version);
        Path f = runs.runnerFile(job, version, "observation.json").orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "OBSERVATION_NOT_FOUND", version + " 버전의 관측 기록이 없습니다"));
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(Files.readAllBytes(f));
    }

    @GetMapping("/runs/{runId}/versions/{version}/log")
    ResponseEntity<byte[]> versionLog(@PathVariable String runId, @PathVariable String version,
            @RequestParam String name) throws IOException {
        RunJob job = runs.get(runId);
        checkVersion(version);
        if (!LOG_NAMES.contains(name)) {
            throw ApiException.badRequest("INVALID_REQUEST", "name은 build, app, container 중 하나");
        }
        Path f = runs.runnerFile(job, version, name + ".log").orElseThrow(() -> new ApiException(
                HttpStatus.NOT_FOUND, "LOG_NOT_FOUND", version + " 버전의 " + name + " 로그가 없습니다"));
        return ResponseEntity.ok().contentType(TEXT).body(tail(f, VERSION_LOG_TAIL));
    }

    private static void checkVersion(String version) {
        if (!RunService.VERSIONS.contains(version)) {
            throw ApiException.badRequest("INVALID_REQUEST", "버전은 BASE, A, B, MERGED, FIXED 중 하나");
        }
    }

    /** 파일 끝 max 바이트. 잘린 UTF-8 글자의 앞부분은 버린다. */
    static byte[] tail(Path f, int max) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(f.toFile(), "r")) {
            long len = raf.length();
            int n = (int) Math.min(len, max);
            byte[] b = new byte[n];
            raf.seek(len - n);
            raf.readFully(b);
            int skip = 0;
            if (len > n) {
                while (skip < b.length && (b[skip] & 0xC0) == 0x80) {
                    skip++;
                }
            }
            return skip == 0 ? b : java.util.Arrays.copyOfRange(b, skip, b.length);
        }
    }
}
