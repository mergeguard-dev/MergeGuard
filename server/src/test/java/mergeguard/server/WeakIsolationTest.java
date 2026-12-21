package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Docker 없이 약한 격리로 점검하는 것은 사람이 한 번 확인한 뒤에만 한다.
 * 서버를 "확인을 묻는" 설정(confirm)으로 켜고, 확인 전에는 실행기가 한 번도 불리지 않는지 본다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WeakIsolationTest {
    static final Path TMP;
    static final Path REPO;
    static final Path EXAMPLES = Path.of(System.getProperty("mergeguard.examples", "../examples"));

    static {
        try {
            TMP = Files.createTempDirectory("mg-weak-test");
            REPO = TestRepos.noticeLike(TMP.resolve("notice-lab"));
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.isolation", () -> "confirm");
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.schema", () -> EXAMPLES.resolve("input.schema.json").toString());
        r.add("mergeguard.projects[0].id", () -> "notice-lab");
        r.add("mergeguard.projects[0].domain", () -> "notice");
        r.add("mergeguard.projects[0].title", () -> "공지 알림 실험 저장소");
        r.add("mergeguard.projects[0].repo", REPO::toString);
    }

    @TestConfiguration
    static class Fake {
        @Bean
        @Primary
        FakeRunner fakeRunner() {
            return new FakeRunner();
        }
    }

    @Autowired
    FakeRunner fake;
    @Autowired
    Environment env;

    final HttpClient http = HttpClient.newHttpClient();
    final JsonMapper json = JsonMapper.builder().build();
    final Path consent = TMP.resolve("data").resolve(WeakIsolation.FILE);

    @BeforeEach
    void setUp() throws Exception {
        fake.reset();
        Files.deleteIfExists(consent);
    }

    @Test
    void 확인_전에는_점검을_접수하지_않고_실행기를_부르지_않는다() throws Exception {
        assertEquals("unconfirmed", get("/api/system").path("isolation").asString());
        assertTrue(get("/api/system").path("isolationAsked").asBoolean());

        HttpResponse<String> r = post("/api/runs", runBody(), null);
        assertEquals(409, r.statusCode(), r.body());
        assertEquals(WeakIsolation.CODE, json.readTree(r.body()).path("error").asString(), r.body());
        Thread.sleep(300);
        assertEquals(List.of(), new ArrayList<>(fake.calls), "확인 전에는 점검하는 앱을 띄우는 실행기가 불리면 안 된다");
        assertEquals(0, json.readTree(http.send(HttpRequest.newBuilder(URI.create(base() + "/api/runs")).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body()).size(), "접수된 실행도 없어야 한다");
    }

    @Test
    void 확인은_화면에서_누른_것만_받고_스크립트의_요청은_거절한다() throws Exception {
        // Origin이 없는 요청: 스크립트, 터미널, AI 도구
        HttpResponse<String> script = post("/api/system/weak-isolation", "{\"confirm\":true}", null);
        assertEquals(403, script.statusCode(), script.body());
        assertEquals("FORBIDDEN_ORIGIN", json.readTree(script.body()).path("error").asString());
        // 다른 사이트에서 온 요청
        HttpResponse<String> other = post("/api/system/weak-isolation", "{\"confirm\":true}", "https://evil.example");
        assertEquals(403, other.statusCode(), other.body());
        assertFalse(Files.exists(consent));
        assertEquals("unconfirmed", get("/api/system").path("isolation").asString());
        // confirm 값이 없으면 아무것도 바꾸지 않는다
        assertEquals(400, post("/api/system/weak-isolation", "{}", base()).statusCode());
        assertFalse(Files.exists(consent));
    }

    @Test
    void 화면에서_확인하면_이_PC에_기억하고_그때부터_약한_격리로_점검한다() throws Exception {
        HttpResponse<String> ok = post("/api/system/weak-isolation", "{\"confirm\":true}", base());
        assertEquals(200, ok.statusCode(), ok.body());
        assertEquals("process", json.readTree(ok.body()).path("isolation").asString());
        assertTrue(Files.readString(consent).contains("\"via\":\"screen\""), Files.readString(consent));

        HttpResponse<String> r = post("/api/runs", runBody(), null);
        assertEquals(202, r.statusCode(), r.body());
        for (int i = 0; i < 100 && fake.calls.isEmpty(); i++) {
            Thread.sleep(50);
        }
        List<String> args = fake.calls.get(0);
        assertEquals("process", args.get(args.indexOf("--isolation") + 1), args.toString());

        // 약한 격리로 끝난 실행은, 확인이 있는 동안에는 다시 실행할 수 있다
        String runId = json.readTree(r.body()).path("runId").asString();
        for (int i = 0; i < 200 && !"done".equals(get("/api/runs/" + runId).path("status").asString()); i++) {
            Thread.sleep(50);
        }
        assertEquals("process", json.readTree(Files.readString(recordOf(runId))).path("environment").path("isolation").asString());
        assertEquals(202, post("/api/runs/" + runId + "/replay", "", null).statusCode());
        for (int i = 0; i < 100 && fake.calls.size() < 2; i++) {
            Thread.sleep(50);
        }
        assertEquals("replay", fake.calls.get(1).get(0));

        // 확인을 취소하면 다시 막힌다
        HttpResponse<String> off = post("/api/system/weak-isolation", "{\"confirm\":false}", base());
        assertEquals("unconfirmed", json.readTree(off.body()).path("isolation").asString());
        assertFalse(Files.exists(consent));
        assertEquals(409, post("/api/runs", runBody(), null).statusCode());
        // 약한 격리로 돌았던 실행의 "다시 실행"도 막힌다. 실행기는 더 불리지 않는다
        int before = fake.calls.size();
        HttpResponse<String> again = post("/api/runs/" + runId + "/replay", "", null);
        assertEquals(409, again.statusCode(), again.body());
        assertEquals(WeakIsolation.CODE, json.readTree(again.body()).path("error").asString(), again.body());
        Thread.sleep(300);
        assertEquals(before, fake.calls.size(), "확인을 취소한 뒤에 실행기가 불렸다");
    }

    @Test
    void 자동_준비도_확인_전에는_맡지_않아_연결_시험으로_앱을_띄우지_않는다(@TempDir Path dir) throws Exception {
        // 화면에서 누른 요청이어도 확인 전이면 AI를 부르기 전에 거절한다
        HttpResponse<String> r = post("/api/projects/notice-lab/setup", "{\"a\":\"feature/department\",\"b\":\"feature/keyword\"}", base());
        assertEquals(409, r.statusCode(), r.body());
        assertEquals(WeakIsolation.CODE, json.readTree(r.body()).path("error").asString(), r.body());

        // 연결 시험 자체도 띄우기 직전에 다시 본다: 확인이 없으면 실행기를 실행하지 않는다
        Path marker = dir.resolve("launched");
        Path runner = dir.resolve("fake-runner");
        Files.writeString(runner, "#!/bin/sh\ntouch '" + marker + "'\n");
        runner.toFile().setExecutable(true);
        WeakIsolation weak = new WeakIsolation("confirm", dir.resolve("data"));
        AutoSetup.RunnerTrial trial = new AutoSetup.RunnerTrial(runner, new CustomProjects(), weak::forRun);
        assertEquals(WeakIsolation.CODE, assertThrows(ApiException.class, trial::ready).code());
        AutoSetup.Trial.Result res = trial.run(null, "main");
        assertFalse(res.ok());
        assertTrue(res.output().contains("아직 확인하지 않았습니다"), res.output());
        assertFalse(Files.exists(marker), "확인 전에 실행기가 실행됐다");
        // 확인한 뒤에는 준비 상태가 된다
        weak.confirm("screen");
        trial.ready();
    }

    @Test
    void 격리_방식을_명시해_켠_서버는_확인을_묻지도_받지도_않는다(@TempDir Path dir) {
        WeakIsolation docker = new WeakIsolation("docker", dir);
        assertEquals("docker", docker.state());
        assertEquals("docker", docker.forRun());
        assertFalse(docker.asks());
        // 명시적으로 고른 약한 격리(CI처럼 물을 사람이 없는 곳)는 확인 파일 없이도 그대로 쓴다
        WeakIsolation process = new WeakIsolation("process", dir);
        assertEquals("process", process.forRun());
        assertFalse(process.asks());
        // 확인 파일이 남아 있어도 docker로 켠 서버는 약한 격리로 바뀌지 않는다
        new WeakIsolation("confirm", dir).confirm("terminal");
        assertEquals("docker", new WeakIsolation("docker", dir).forRun());
        // 확인을 묻는 설정에서 확인이 없으면 거절한다
        new WeakIsolation("confirm", dir).withdraw();
        ApiException e = assertThrows(ApiException.class, () -> new WeakIsolation("confirm", dir).forRun());
        assertEquals(WeakIsolation.CODE, e.code());
    }

    @Test
    void 연결_시험_명령은_터미널이_아니면_묻지_않고_띄우지도_않는다(@TempDir Path dir) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buf, true, StandardCharsets.UTF_8);
        WeakIsolation weak = new WeakIsolation("confirm", dir);

        // 터미널이 아닌 실행(스크립트, CI): 물을 수 없으므로 띄우지 않는다
        assertEquals(3, Cli.weakGate(weak, null, out));
        assertFalse(weak.confirmed());
        assertTrue(buf.toString(StandardCharsets.UTF_8).contains("확인받지 않아 시험하지 않았습니다"), buf.toString(StandardCharsets.UTF_8));

        // 터미널에서 yes가 아닌 답: 띄우지 않고 기억하지도 않는다
        List<String> asked = new ArrayList<>();
        assertEquals(3, Cli.weakGate(weak, q -> { asked.add(q); return "y"; }, out));
        assertEquals(3, Cli.weakGate(weak, q -> null, out));
        assertFalse(weak.confirmed());
        assertEquals(1, asked.size());

        // yes: 진행하고 이 PC에 기억한다. 경고에는 믿을 수 있는 저장소에만 쓰라는 말이 있다
        buf.reset();
        assertEquals(0, Cli.weakGate(weak, q -> " YES ", out));
        assertTrue(weak.confirmed());
        assertTrue(buf.toString(StandardCharsets.UTF_8).contains("믿을 수 있는 저장소에만 쓰세요"), buf.toString(StandardCharsets.UTF_8));

        // 기억한 뒤에는 터미널이 아니어도 다시 묻지 않는다. 경고는 매번 적는다
        buf.reset();
        assertEquals(0, Cli.weakGate(weak, q -> { throw new AssertionError("다시 물으면 안 된다"); }, out));
        assertTrue(buf.toString(StandardCharsets.UTF_8).contains("믿을 수 있는 저장소에만 쓰세요"));
    }

    /** 실행기가 쓴 실행 기록(run.json)의 자리 */
    Path recordOf(String runId) throws Exception {
        try (var walk = Files.walk(TMP.resolve("data"))) {
            return walk.filter(f -> f.getFileName().toString().equals("run.json") && f.toString().contains(runId)).findFirst().orElseThrow();
        }
    }

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    JsonNode get(String path) throws Exception {
        return json.readTree(http.send(HttpRequest.newBuilder(URI.create(base() + path)).GET().build(), HttpResponse.BodyHandlers.ofString()).body());
    }

    HttpResponse<String> post(String path, String body, String origin) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (origin != null) {
            b.header("Origin", origin);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    String runBody() throws Exception {
        ObjectNode body = json.createObjectNode();
        body.put("projectId", "notice-lab").put("a", "feature/department").put("b", "feature/keyword").put("source", "example:notice-overlap");
        body.set("input", json.readTree(EXAMPLES.resolve("notice-overlap.json").toFile()));
        return json.writeValueAsString(body);
    }
}
