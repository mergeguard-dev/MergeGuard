package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RunApiTest {
    static final Path TMP;
    static final Path REPO;
    static final Path EXAMPLES = Path.of(System.getProperty("mergeguard.examples", "../examples"));

    static {
        try {
            TMP = Files.createTempDirectory("mg-server-test");
            REPO = TestRepos.noticeLike(TMP.resolve("notice-lab"));
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.schema", () -> EXAMPLES.resolve("input.schema.json").toString());
        r.add("mergeguard.projects[0].id", () -> "notice-lab");
        r.add("mergeguard.projects[0].domain", () -> "notice");
        r.add("mergeguard.projects[0].title", () -> "공지 알림 실험 저장소");
        r.add("mergeguard.projects[0].repo", REPO::toString);
        r.add("mergeguard.projects[0].pair", () -> "feature/keyword,feature/department");
        r.add("mergeguard.projects[1].id", () -> "missing-lab");
        r.add("mergeguard.projects[1].domain", () -> "booking");
        r.add("mergeguard.projects[1].repo", () -> TMP.resolve("nope").toString());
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

    @BeforeEach
    void setUp() {
        fake.reset();
    }

    @AfterEach
    void tearDown() {
        fake.reset();
    }

    // ---------- 프로젝트 ----------

    @Test
    void 등록_프로젝트와_브랜치를_보여주고_저장소_경로는_숨긴다() throws Exception {
        Res r = get("/api/projects");
        assertEquals(200, r.status);
        JsonNode p = r.json.get(0);
        assertEquals("notice-lab", p.get("id").asString());
        assertEquals("notice", p.get("domain").asString());
        assertTrue(p.get("available").asBoolean());
        List<String> branches = new ArrayList<>();
        p.get("branches").forEach(b -> branches.add(b.asString()));
        assertEquals(List.of("feature/department", "feature/keyword", "fix/dedupe-recipients", "main"), branches);
        assertFalse(r.body.contains(REPO.toString()), "저장소 경로가 응답에 나오면 안 된다");
        assertEquals("feature/keyword", p.path("suggested").path("a").asString(), "설정에 적은 쌍을 그대로 권한다");
        assertEquals("feature/department", p.path("suggested").path("b").asString());
        assertFalse(r.json.get(1).get("available").asBoolean());
        assertTrue(r.json.get(1).get("suggested").isNull());
    }

    // ---------- 실행 접수와 완료 ----------

    @Test
    void 정상_입력은_202_queued로_접수되고_완료되면_기록_필드가_채워진다() throws Exception {
        Res r = post("/api/runs", runBody("feature/department", "feature/keyword", null, null));
        assertEquals(202, r.status, r.body);
        assertEquals("queued", r.json.get("status").asString());
        String id = r.json.get("runId").asString();
        assertTrue(id.matches("R\\d{8}-\\d{6}-[0-9a-f]{4}"), id);
        assertEquals("/api/runs/" + id, r.headers.firstValue("Location").orElseThrow());
        assertTrue(r.json.get("outcome").isNull());

        JsonNode d = awaitFinished(id);
        assertEquals("done", d.get("status").asString());
        assertEquals("run", d.get("kind").asString());
        assertEquals("notice-lab", d.get("projectId").asString());
        assertEquals("notice", d.get("domain").asString());
        assertEquals("notice-overlap", d.get("caseId").asString());
        assertEquals("example:notice-overlap", d.get("source").asString());
        assertEquals("feature/department", d.get("refs").get("a").asString());
        assertEquals("a".repeat(40), d.get("versions").get("A").asString());
        assertEquals("m".repeat(40), d.get("versions").get("MERGED").asString());
        assertTrue(d.get("versions").get("FIXED").isNull());
        assertEquals("notice@fake", d.get("ruleVersion").asString());
        assertTrue(d.has("seed"));
        assertEquals("VIOLATION", d.get("outcome").asString());
        assertEquals(1, d.get("violationCount").asInt());
        assertEquals("S23", d.get("violations").get(0).get("subjectId").asString());
        assertEquals("runs/" + id + "/runner.log", d.get("logPath").asString());
        assertTrue(d.get("runnerRunId").asString().startsWith("F"));
        assertTrue(d.get("error").isNull());
        assertTrue(d.get("record").isObject());
        assertTrue(d.get("durationMs").asLong() >= 0);
        assertNotNull(d.get("startedAt").asString());
        assertNotNull(d.get("finishedAt").asString());

        // 서버가 남긴 해시 = 실행기가 받은 입력의 해시 = 다운로드한 바이트의 해시
        Res in = get("/api/runs/" + id + "/input");
        assertEquals(200, in.status);
        assertTrue(in.headers.firstValue("Content-Disposition").orElse("").contains("notice-overlap"));
        assertEquals(FakeRunner.sha256(in.bytes), d.get("inputSha256").asString());
        assertEquals(d.get("inputSha256").asString(), d.get("record").get("inputSha256").asString());

        Res log = get("/api/runs/" + id + "/log");
        assertEquals(200, log.status);
        assertTrue(log.body.contains("fake runner run"));
    }

    @Test
    void 실행기에는_등록된_저장소_경로와_서버가_저장한_입력만_넘긴다() throws Exception {
        String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        awaitFinished(id);
        List<String> args = fake.calls.get(0);
        assertEquals("run", args.get(0));
        assertEquals(REPO.toAbsolutePath().normalize().toString(), args.get(args.indexOf("--repo") + 1));
        assertEquals("feature/department", args.get(args.indexOf("--a") + 1));
        assertEquals("feature/keyword", args.get(args.indexOf("--b") + 1));
        Path input = Path.of(args.get(args.indexOf("--input") + 1));
        assertTrue(input.startsWith(TMP.resolve("data").toAbsolutePath().normalize()), input.toString());
        assertEquals("docker", args.get(args.indexOf("--isolation") + 1));
        assertFalse(args.contains("--fixed"));
    }

    @Test
    void 수정본_재검증은_fixed와_parent를_넘기고_kind가_fixed_recheck다() throws Exception {
        String parent = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        awaitFinished(parent);
        Res r = post("/api/runs", runBody("feature/department", "feature/keyword", "fix/dedupe-recipients", parent));
        assertEquals(202, r.status, r.body);
        JsonNode d = awaitFinished(r.json.get("runId").asString());
        assertEquals("fixed-recheck", d.get("kind").asString());
        assertEquals(parent, d.get("parentRunId").asString());
        assertEquals("f".repeat(40), d.get("versions").get("FIXED").asString());
        List<String> args = fake.calls.get(1);
        assertEquals("fix/dedupe-recipients", args.get(args.indexOf("--fixed") + 1));
        assertTrue(args.contains("--parent"));
    }

    @Test
    void 없는_부모_실행을_지정하면_404() throws Exception {
        Res r = post("/api/runs", runBody("feature/department", "feature/keyword", "fix/dedupe-recipients", "R20990101-000000-0000"));
        assertError(r, 404, "RUN_NOT_FOUND");
    }

    // ---------- 거절 ----------

    @Test
    void 스키마에_맞지_않는_입력은_400_INVALID_INPUT과_이유를_돌려준다() throws Exception {
        ObjectNode body = runBody("feature/department", "feature/keyword", null, null);
        ((ObjectNode) body.get("input")).putArray("students").add("student-1");
        ((ObjectNode) body.get("input")).put("extra", 1);
        Res r = post("/api/runs", body);
        assertError(r, 400, "INVALID_INPUT");
        String details = r.json.get("details").toString();
        assertTrue(details.contains("students"), details);
        assertTrue(details.contains("extra"), details);
        assertTrue(fake.calls.isEmpty(), "거절된 입력으로 실행기를 부르면 안 된다");
    }

    @Test
    void 판정_모듈_파서가_거절하는_입력도_400이다() throws Exception {
        // 스키마는 통과하지만 학생 목록에 없는 학생이 학과 구독자에 있다
        ObjectNode body = runBody("feature/department", "feature/keyword", null, null);
        ObjectNode in = (ObjectNode) body.get("input");
        in.putArray("students").add("S01");
        in.putArray("department").add("S02");
        in.putArray("keyword");
        Res r = post("/api/runs", body);
        assertError(r, 400, "INVALID_INPUT");
    }

    @Test
    void 입력이_없거나_필드가_빠지면_400_INVALID_REQUEST() throws Exception {
        ObjectNode body = runBody("feature/department", "feature/keyword", null, null);
        body.remove("input");
        assertError(post("/api/runs", body), 400, "INVALID_REQUEST");
        ObjectNode noA = runBody("feature/department", "feature/keyword", null, null);
        noA.remove("a");
        assertError(post("/api/runs", noA), 400, "INVALID_REQUEST");
        assertError(postRaw("/api/runs", "{not json"), 400, "INVALID_REQUEST");
    }

    @Test
    void 등록되지_않은_프로젝트나_경로_URL은_받지_않는다() throws Exception {
        ObjectNode body = runBody("feature/department", "feature/keyword", null, null);
        body.put("projectId", "https://github.com/someone/repo.git");
        assertError(post("/api/runs", body), 400, "UNKNOWN_PROJECT");
        body.put("projectId", REPO.toString());
        assertError(post("/api/runs", body), 400, "UNKNOWN_PROJECT");
        assertTrue(fake.calls.isEmpty());
    }

    @Test
    void 저장소에_없는_브랜치는_400_UNKNOWN_BRANCH() throws Exception {
        assertError(post("/api/runs", runBody("feature/department", "feature/nope", null, null)), 400, "UNKNOWN_BRANCH");
        assertError(post("/api/runs", runBody("feature/department", "feature/keyword", "fix/nope", null)), 400, "UNKNOWN_BRANCH");
    }

    @Test
    void 옵션처럼_보이거나_형식이_이상한_브랜치_이름은_400_INVALID_REQUEST() throws Exception {
        for (String bad : List.of("--repo", "-x", "a..b", "a b", "feature/department;rm", "")) {
            assertError(post("/api/runs", runBody(bad, "feature/keyword", null, null)), 400, "INVALID_REQUEST");
        }
        assertTrue(fake.calls.isEmpty());
    }

    @Test
    void 입력_domain과_프로젝트_domain이_다르면_400_DOMAIN_MISMATCH() throws Exception {
        ObjectNode body = runBody("feature/department", "feature/keyword", null, null);
        body.set("input", json.readTree(EXAMPLES.resolve("booking-overlap.json").toFile()));
        assertError(post("/api/runs", body), 400, "DOMAIN_MISMATCH");
    }

    @Test
    void 저장소_폴더가_없는_프로젝트는_400_PROJECT_UNAVAILABLE() throws Exception {
        ObjectNode body = runBody("feature/department", "feature/keyword", null, null);
        body.put("projectId", "missing-lab");
        body.set("input", json.readTree(EXAMPLES.resolve("booking-overlap.json").toFile()));
        assertError(post("/api/runs", body), 400, "PROJECT_UNAVAILABLE");
    }

    @Test
    void 없는_실행은_404() throws Exception {
        assertError(get("/api/runs/R20990101-000000-0000"), 404, "RUN_NOT_FOUND");
        assertError(get("/api/runs/R1"), 404, "RUN_NOT_FOUND");
        assertError(post("/api/runs/R20990101-000000-0000/replay", null), 404, "RUN_NOT_FOUND");
    }

    // ---------- 재실행 ----------

    @Test
    void 재실행은_새_실행_ID를_만들고_원본_기록을_한_바이트도_바꾸지_않는다() throws Exception {
        String parent = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        JsonNode p = awaitFinished(parent);
        Path parentDir = TMP.resolve("data/runs").resolve(parent);
        Map<String, String> before = hashTree(parentDir);

        Res r = post("/api/runs/" + parent + "/replay", null);
        assertEquals(202, r.status, r.body);
        String child = r.json.get("runId").asString();
        assertNotEquals(parent, child);
        JsonNode c = awaitFinished(child);
        assertEquals("replay", c.get("kind").asString());
        assertEquals(parent, c.get("parentRunId").asString());
        assertEquals(p.get("inputSha256").asString(), c.get("inputSha256").asString());
        assertEquals(p.get("versions"), c.get("versions"));
        assertEquals(p.get("refs"), c.get("refs"));
        assertTrue(c.get("comparedToParent").get("sameVerdict").asBoolean());

        List<String> args = fake.calls.get(1);
        assertEquals("replay", args.get(0));
        assertEquals(p.get("runnerRunId").asString(), args.get(1));
        Path runs = Path.of(args.get(args.indexOf("--runs") + 1));
        assertFalse(runs.startsWith(parentDir), "재실행은 원본 폴더에 쓰면 안 된다");

        assertEquals(before, hashTree(parentDir));
        assertEquals("done", get("/api/runs/" + parent).json.get("status").asString());
    }

    @Test
    void 실패한_실행은_재실행할_수_없다_409() throws Exception {
        fake.mode = FakeRunner.Mode.NO_RECORD;
        String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        awaitFinished(id);
        assertError(post("/api/runs/" + id + "/replay", null), 409, "NOT_REPLAYABLE");
    }

    // ---------- 실패 ----------

    @Test
    void 실행기가_기록_없이_끝나면_failed와_RUNNER_EXIT() throws Exception {
        fake.mode = FakeRunner.Mode.NO_RECORD;
        String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        JsonNode d = awaitFinished(id);
        assertEquals("failed", d.get("status").asString());
        assertEquals("RUNNER_EXIT", d.get("error").get("code").asString());
        assertTrue(d.get("error").get("message").asString().contains("64"));
        assertTrue(d.get("outcome").isNull());
        assertTrue(d.get("violationCount").isNull());
    }

    @Test
    void 시간_초과는_failed와_RUNNER_TIMEOUT() throws Exception {
        fake.mode = FakeRunner.Mode.TIMEOUT;
        String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        JsonNode d = awaitFinished(id);
        assertEquals("failed", d.get("status").asString());
        assertEquals("RUNNER_TIMEOUT", d.get("error").get("code").asString());
    }

    // ---------- 대기열, 진행, 목록 ----------

    @Test
    void 한_번에_하나씩_돌고_나머지는_queued로_기다리며_진행_상황을_보여준다() throws Exception {
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        String first = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        String second = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        JsonNode f = awaitStatus(first, "running");
        assertEquals("queued", get("/api/runs/" + second).json.get("status").asString());
        assertTrue(f.get("record").isNull());
        // 가짜 실행기는 BASE 관측을 쓰고 나서 A 폴더를 만든다. BASE 관측만 보고 읽으면 A가 아직 pending인
        // 순간이 잡힐 수 있으므로, 실행기가 폴더를 다 만들고 멈춘 뒤에 한 번만 읽는다.
        assertTrue(fake.blocked.await(10, TimeUnit.SECONDS), "가짜 실행기가 멈춤 지점에 오지 않았다");
        JsonNode progress = get("/api/runs/" + first).json.get("progress");
        assertEquals("observed", progress.get("BASE").asString());
        assertEquals("running", progress.get("A").asString());
        // 돌고 있는 버전만 단계를 알린다. 앱 로그가 아직 없으면 빌드 단계다
        JsonNode stage = get("/api/runs/" + first).json.get("progressStage");
        assertEquals("build", stage.get("A").asString(), stage.toString());
        assertFalse(stage.has("BASE"), stage.toString());
        assertFalse(stage.has("B"), stage.toString());
        assertEquals("pending", progress.get("MERGED").asString());
        fake.release.countDown();
        assertEquals("done", awaitFinished(first).get("status").asString());
        assertEquals("done", awaitFinished(second).get("status").asString());
        assertTrue(get("/api/runs/" + first).json.get("progress").isNull());
    }

    @Test
    void 목록은_최신순이고_limit을_따른다() throws Exception {
        String a = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        awaitFinished(a);
        Thread.sleep(20);
        String b = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        awaitFinished(b);
        Res r = get("/api/runs?limit=2");
        assertEquals(200, r.status);
        assertEquals(2, r.json.size());
        assertEquals(b, r.json.get(0).get("runId").asString());
        assertEquals(a, r.json.get(1).get("runId").asString());
        assertFalse(r.json.get(0).has("record"), "목록에는 원문 기록을 넣지 않는다");
        assertTrue(r.json.get(0).has("outcome"));
    }

    // ---------- 버전별 관측·로그 ----------

    @Test
    void 버전별_관측_기록과_로그_끝부분을_내려준다() throws Exception {
        String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        awaitFinished(id);
        Res obs = get("/api/runs/" + id + "/versions/BASE/observation");
        assertEquals(200, obs.status);
        assertEquals("OK", obs.json.get("status").asString());
        assertError(get("/api/runs/" + id + "/versions/MERGED/observation"), 404, "OBSERVATION_NOT_FOUND");
        assertError(get("/api/runs/" + id + "/versions/HEAD/observation"), 400, "INVALID_REQUEST");

        Res log = get("/api/runs/" + id + "/versions/BASE/log?name=build");
        assertEquals(200, log.status);
        assertTrue(log.body.endsWith("END"));
        assertEquals(64 * 1024, log.bytes.length);
        assertError(get("/api/runs/" + id + "/versions/BASE/log?name=../../run"), 400, "INVALID_REQUEST");
        assertError(get("/api/runs/" + id + "/versions/BASE/log?name=app"), 404, "LOG_NOT_FOUND");
    }

    // ---------- 도우미 ----------

    ObjectNode runBody(String a, String b, String fixed, String parent) throws IOException {
        ObjectNode body = json.createObjectNode();
        body.put("projectId", "notice-lab");
        body.put("a", a);
        body.put("b", b);
        if (fixed != null) {
            body.put("fixed", fixed);
        }
        if (parent != null) {
            body.put("parentRunId", parent);
        }
        body.put("source", "example:notice-overlap");
        body.set("input", json.readTree(EXAMPLES.resolve("notice-overlap.json").toFile()));
        return body;
    }

    JsonNode awaitFinished(String id) throws Exception {
        for (int i = 0; i < 200; i++) {
            JsonNode d = get("/api/runs/" + id).json;
            String s = d.get("status").asString();
            if (s.equals("done") || s.equals("failed")) {
                return d;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("not finished: " + id);
    }

    JsonNode awaitStatus(String id, String status) throws Exception {
        for (int i = 0; i < 200; i++) {
            JsonNode d = get("/api/runs/" + id).json;
            if (d.get("status").asString().equals(status)) {
                return d;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("never " + status + ": " + id);
    }

    static Map<String, String> hashTree(Path dir) throws IOException {
        Map<String, String> m = new TreeMap<>();
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                m.put(dir.relativize(p).toString(), FakeRunner.sha256(Files.readAllBytes(p)));
            }
        }
        return m;
    }

    @Test
    void 약한_격리로_돌았던_실행은_Docker로_켠_서버에서_다시_실행하지_않는다() throws Exception {
        // 실행기는 원래 실행의 기록에 적힌 격리 방식으로 다시 띄운다. 기록이 process인데 지금 서버가
        // 약한 격리를 쓰지 않으면(이 테스트의 서버는 기본값 docker) 서버가 먼저 거절해야 한다.
        fake.recordIsolation = "process";
        String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        awaitFinished(id);
        int before = fake.calls.size();

        assertError(post("/api/runs/" + id + "/replay", null), 409, "WEAK_ISOLATION_NOT_CONFIRMED");
        Thread.sleep(200);
        assertEquals(before, fake.calls.size(), "거절한 다시 실행에 실행기가 불렸다");
    }

    void assertError(Res r, int status, String code) {
        assertEquals(status, r.status, r.body);
        assertEquals(code, r.json.get("error").asString(), r.body);
        assertTrue(r.json.has("message"));
        assertTrue(r.json.get("details").isArray());
    }

    // ---------- 점검 취소 ----------

    Res cancel(String id, boolean screen) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + "/api/runs/" + id + "/cancel"))
                .POST(HttpRequest.BodyPublishers.noBody());
        if (screen) {
            b.header("Origin", base());
        }
        return send(b.build());
    }

    @Test
    void 돌고_있는_점검을_취소하면_뒷정리를_하고_판정_없는_failed로_남기고_다음_점검은_이어서_돈다() throws Exception {
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        String first = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        String second = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        assertTrue(fake.blocked.await(10, TimeUnit.SECONDS));
        assertFalse(get("/api/runs/" + first).json.get("cancelling").asBoolean());

        assertError(cancel(first, false), 403, "FORBIDDEN_ORIGIN");
        assertEquals(202, cancel(first, true).status);
        JsonNode d = awaitFinished(first);
        assertEquals("failed", d.get("status").asString());
        assertEquals("RUN_CANCELLED", d.get("error").get("code").asString());
        assertTrue(d.get("cancelled").asBoolean());
        assertFalse(d.get("cancelling").asBoolean());
        assertTrue(d.get("outcome").isNull(), "취소한 점검에는 판정이 없다");
        String runner = d.get("runnerRunId").asString();
        assertTrue(fake.calls.stream().anyMatch(c -> c.equals(List.of("cleanup", runner, "--isolation", "docker"))), fake.calls.toString());

        fake.release.countDown();
        assertEquals("done", awaitFinished(second).get("status").asString());
        assertFalse(get("/api/runs/" + second).json.get("cancelled").asBoolean());
        assertError(cancel(second, true), 409, "RUN_NOT_CANCELLABLE");
        assertError(cancel(first, true), 409, "RUN_NOT_CANCELLABLE");
    }

    @Test
    void 기다리던_점검을_취소하면_실행기를_부르지_않는다() throws Exception {
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        String first = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        String second = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        assertTrue(fake.blocked.await(10, TimeUnit.SECONDS));
        Res r = cancel(second, true);
        assertEquals(202, r.status);
        assertEquals("failed", r.json.get("status").asString());
        assertEquals("RUN_CANCELLED", r.json.get("error").get("code").asString());
        // 차례가 오기 전에 기록까지 지워도 대기열이 멈추지 않는다
        assertEquals(204, delete("/api/runs/" + second, true).status);
        String third = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        fake.release.countDown();
        assertEquals("done", awaitFinished(first).get("status").asString());
        assertEquals("done", awaitFinished(third).get("status").asString());
        assertEquals(2, fake.calls.size(), fake.calls.toString());
    }

    @Test
    void 뒷정리를_확인하지_못하면_남았을_수_있다고_알린다() throws Exception {
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        fake.cleanupExit = 1;
        String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        assertTrue(fake.blocked.await(10, TimeUnit.SECONDS));
        cancel(id, true);
        assertTrue(awaitFinished(id).get("error").get("message").asString().contains("남아 있을 수 있습니다"));
    }

    @Test
    void 터미널의_check를_멈추면_승인용_값으로_점검을_취소하고_뒷정리를_기다린다() throws Exception {
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        assertTrue(fake.blocked.await(10, TimeUnit.SECONDS));
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        java.io.PrintStream print = new java.io.PrintStream(out, true, java.nio.charset.StandardCharsets.UTF_8);
        // 작업 폴더가 달라 승인용 값을 읽지 못하면 취소했다고 말하지 않는다
        new Cli(TMP.resolve("elsewhere/projects"), TMP, base(), print).cancelRun(id);
        assertTrue(out.toString(java.nio.charset.StandardCharsets.UTF_8).contains("아직 돌고 있을 수 있습니다"));
        assertEquals("running", get("/api/runs/" + id).json.get("status").asString());

        out.reset();
        Cli cli = new Cli(TMP.resolve("projects"), TMP, base(), print);
        cli.cancelRun(id);
        assertTrue(out.toString(java.nio.charset.StandardCharsets.UTF_8).contains("사용자가 점검을 취소했습니다"), out.toString(java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("RUN_CANCELLED", get("/api/runs/" + id).json.get("error").get("code").asString());
        out.reset();
        cli.cancelRun(id);
        assertTrue(out.toString(java.nio.charset.StandardCharsets.UTF_8).contains("이미 끝났습니다"));
    }

    // ---------- 기록 지우기 ----------

    /** 화면이 보내는 것처럼 Origin을 붙인 DELETE. screen이 false면 스크립트처럼 Origin 없이 보낸다 */
    Res delete(String path, boolean screen) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path)).DELETE();
        if (screen) {
            b.header("Origin", base());
        }
        return send(b.build());
    }

    @Test
    void 끝난_점검_기록은_화면에서_지울_수_있고_다시_돌린_기록이_있으면_그것부터_지운다() throws Exception {
        String parent = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
        awaitFinished(parent);
        String child = post("/api/runs/" + parent + "/replay", null).json.get("runId").asString();
        awaitFinished(child);
        Path dir = TMP.resolve("data").resolve("runs").resolve(parent);
        assertTrue(Files.isDirectory(dir), dir.toString());

        // 스크립트나 AI 도구는 지우지 못한다
        assertError(delete("/api/runs/" + parent, false), 403, "FORBIDDEN_ORIGIN");
        // 다시 돌린 기록이 원래 점검을 가리키는 동안에는 지우지 않는다
        Res inUse = delete("/api/runs/" + parent, true);
        assertError(inUse, 409, "RUN_IN_USE");
        assertTrue(inUse.body.contains(child), inUse.body);
        assertEquals(200, get("/api/runs/" + parent).status);

        assertEquals(204, delete("/api/runs/" + child, true).status);
        assertEquals(204, delete("/api/runs/" + parent, true).status);
        assertError(get("/api/runs/" + parent), 404, "RUN_NOT_FOUND");
        assertFalse(Files.exists(dir), "기록 폴더까지 지운다");
        assertFalse(get("/api/runs?limit=500").body.contains(parent));
        assertError(delete("/api/runs/" + parent, true), 404, "RUN_NOT_FOUND");
    }

    @Test
    void 아직_끝나지_않은_점검은_지우지_않는다() throws Exception {
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        try {
            String id = post("/api/runs", runBody("feature/department", "feature/keyword", null, null)).json.get("runId").asString();
            assertError(delete("/api/runs/" + id, true), 409, "RUN_NOT_FINISHED");
            fake.release.countDown();
            awaitFinished(id);
            assertEquals(204, delete("/api/runs/" + id, true).status);
        } finally {
            fake.release.countDown();
        }
    }

    record Res(int status, byte[] bytes, String body, JsonNode json, java.net.http.HttpHeaders headers) {
    }

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    Res get(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base() + path)).GET().build());
    }

    Res post(String path, JsonNode body) throws Exception {
        return postRaw(path, body == null ? "" : json.writeValueAsString(body));
    }

    Res postRaw(String path, String body) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    Res send(HttpRequest req) throws Exception {
        HttpResponse<byte[]> r = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        String body = FakeRunner.utf8(r.body());
        JsonNode node = null;
        try {
            node = body.isBlank() ? null : json.readTree(body);
        } catch (Exception ignored) {
            // 텍스트 응답
        }
        return new Res(r.statusCode(), r.body(), body, node, r.headers());
    }

    @Test
    void 터미널에서_예제를_입력_없이_점검하면_화면과_같은_공개_예시를_쓴다() throws Exception {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        // 예제는 터미널의 프로젝트 폴더에 없다. 서버에 물어 입력을 정한다.
        Cli cli = new Cli(Files.createDirectories(TMP.resolve("no-projects")), TMP, "http://127.0.0.1:" + env.getProperty("local.server.port"),
                new java.io.PrintStream(b, true, java.nio.charset.StandardCharsets.UTF_8));
        cli.pollMillis = 50;
        int code = cli.run(new String[] {"check", "notice-lab", "feature/keyword", "feature/department"}, null);
        String out = b.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(1, code, "가짜 실행기는 늘 위반을 낸다: " + out);
        assertTrue(out.contains("공개 예시 notice-overlap(으)로 점검합니다"), out);
        assertFalse(out.contains("쓸 예시 입력이 없습니다"), out);
        // 서버도 모르는 프로젝트는 전처럼 알린다
        b.reset();
        assertEquals(1, cli.run(new String[] {"check", "nope", "a", "b"}, null));
        assertTrue(b.toString(java.nio.charset.StandardCharsets.UTF_8).contains("등록되지 않은 프로젝트입니다: nope"));
    }
}
