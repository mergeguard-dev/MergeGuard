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

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
    private final MergeGuardProperties props;

    RunController(RunService runs, ProjectRegistry projects, AnalysisService analyses, MergeGuardProperties props) {
        this.props = props;
        this.runs = runs;
        this.projects = projects;
        this.analyses = analyses;
    }

    /** 화면이 그대로 붙여 넣을 명령을 보여 줄 수 있게 이 서버의 터미널 명령과 플러그인 위치를 알려 준다. */
    @GetMapping("/system")
    Map<String, Object> system() {
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("api", "1.7");
        m.put("import", true);
        java.nio.file.Path app = Install.app();
        m.put("version", Install.version(app));
        m.put("cli", Install.cli(app).toString());
        m.put("plugin", Install.plugin(app).toString());
        // 각 버전을 어떻게 띄우는지. process면 화면이 격리가 약하다고 알린다.
        m.put("isolation", props.isolation());
        return m;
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
            m.put("suggested", projects.suggested(p, branches));
            m.put("example", p.example());
            m.put("origin", p.origin());
            return m;
        }).toList();
    }

    @PostMapping("/runs")
    ResponseEntity<Map<String, Object>> create(@RequestBody(required = false) RunService.CreateRun body) {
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
