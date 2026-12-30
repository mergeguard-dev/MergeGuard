package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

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
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** 묶음 점검(입력 여러 개를 한 번에) API. 실행기는 가짜이고, 여기서 보는 것은 접수, 입력별 결과 모으기, 전체 결과다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BatchApiTest {
    static final Path TMP;
    static final Path REPO;
    static final Path EXAMPLES = Path.of(System.getProperty("mergeguard.examples", "../examples"));

    static {
        try {
            TMP = Files.createTempDirectory("mg-batch-test");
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
    @Autowired
    BatchService batches;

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

    @Test
    void 입력_세_개를_한_번에_접수하면_입력마다_실행이_하나씩_생기고_전체_결과는_끝난_뒤에만_나온다() throws Exception {
        fake.outcomes.put("case-1", "PASS");
        fake.outcomes.put("case-3", "PASS");
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        Res r = post("/api/batches", body("case-1", "case-2", "case-3"));
        assertEquals(202, r.status, r.body);
        String id = r.json.get("batchId").asString();
        assertTrue(id.matches("B\\d{8}-\\d{6}-[0-9a-f]{4}"), id);
        assertEquals("/api/batches/" + id, r.headers.firstValue("Location").orElseThrow());
        assertEquals(3, r.json.get("total").asInt());
        assertTrue(r.json.get("outcome").isNull(), "끝나기 전에는 전체 결과가 없다");
        assertTrue(fake.blocked.await(5, TimeUnit.SECONDS));
        JsonNode mid = get("/api/batches/" + id).json;
        assertEquals("running", mid.get("status").asString());
        assertTrue(mid.get("outcome").isNull());
        assertEquals(3, mid.get("counts").get("unfinished").asInt());
        fake.mode = FakeRunner.Mode.NORMAL;
        fake.release.countDown();

        JsonNode d = awaitDone(id);
        assertEquals("VIOLATION", d.get("outcome").asString(), "하나라도 위반이면 전체가 위반이다");
        assertEquals(2, d.get("counts").get("PASS").asInt());
        assertEquals(1, d.get("counts").get("VIOLATION").asInt());
        assertEquals(1, d.get("violationCount").asInt());
        assertEquals(3, d.get("finished").asInt());
        List<String> cases = new ArrayList<>();
        d.get("runs").forEach(x -> cases.add(x.get("caseId").asString() + "=" + x.get("outcome").asString()));
        assertEquals(List.of("case-1=PASS", "case-2=VIOLATION", "case-3=PASS"), cases, "입력별 결과는 넣은 순서대로다");

        // 입력별 실행은 /api/runs의 보통 실행이고, 어느 묶음의 몇 번째인지 안다
        String second = d.get("runs").get(1).get("runId").asString();
        JsonNode run = get("/api/runs/" + second).json;
        assertEquals("run", run.get("kind").asString());
        assertEquals(id, run.get("batch").get("batchId").asString());
        assertEquals(2, run.get("batch").get("index").asInt());
        assertEquals(3, run.get("batch").get("total").asInt());
        assertEquals("terminal:case-2.json", run.get("source").asString());
        assertTrue(get("/api/batches").json.get(0).get("batchId").asString().equals(id));
    }

    @Test
    void 모든_입력을_접수한_순간의_커밋으로_돌리고_같은_빌드_폴더를_함께_쓰며_끝나면_그_폴더를_지운다() throws Exception {
        Res r = post("/api/batches", body("case-1", "case-2"));
        assertEquals(202, r.status, r.body);
        String id = r.json.get("batchId").asString();
        awaitDone(id);
        List<List<String>> runs = fake.calls.stream().filter(c -> c.get(0).equals("run")).toList();
        assertEquals(2, runs.size());
        String a = revParse("feature/department");
        String b = revParse("feature/keyword");
        for (List<String> c : runs) {
            assertEquals(a, c.get(c.indexOf("--pin-a") + 1));
            assertEquals(b, c.get(c.indexOf("--pin-b") + 1));
            assertEquals(batches.cache(id).toString(), c.get(c.indexOf("--build-cache") + 1));
            assertFalse(c.contains("--pin-fixed"));
        }
        assertEquals(a, get("/api/batches/" + id).json.get("commits").get("A").asString());
        for (int i = 0; i < 100 && Files.exists(batches.cache(id)); i++) {
            Thread.sleep(20);
        }
        assertFalse(Files.exists(batches.cache(id)), "마지막 입력까지 끝나면 함께 쓰던 빌드를 지운다");
    }

    @Test
    void 입력_하나짜리_점검에는_묶음용_인자를_넘기지_않는다() throws Exception {
        ObjectNode one = json.createObjectNode().put("projectId", "notice-lab").put("a", "feature/department").put("b", "feature/keyword");
        one.set("input", input("solo"));
        Res r = post("/api/runs", one);
        assertEquals(202, r.status, r.body);
        JsonNode d = awaitRun(r.json.get("runId").asString());
        assertTrue(d.get("batch").isNull());
        List<String> c = fake.calls.stream().filter(x -> x.get(0).equals("run")).findFirst().orElseThrow();
        assertFalse(c.contains("--build-cache"), c.toString());
        assertFalse(c.contains("--pin-a"), c.toString());
    }

    @Test
    void 판정하지_못한_입력이_하나라도_있으면_전체는_문제_없음이_아니다() throws Exception {
        fake.outcomes.put("case-1", "PASS");
        fake.outcomes.put("case-2", "INCONCLUSIVE");
        JsonNode d = awaitDone(post("/api/batches", body("case-1", "case-2")).json.get("batchId").asString());
        assertEquals("INCONCLUSIVE", d.get("outcome").asString());
        assertEquals(1, d.get("counts").get("PASS").asInt());
        assertEquals(1, d.get("counts").get("INCONCLUSIVE").asInt());

        fake.outcomes.put("case-3", "PASS");
        fake.outcomes.put("case-4", "PASS");
        assertEquals("PASS", awaitDone(post("/api/batches", body("case-3", "case-4")).json.get("batchId").asString()).get("outcome").asString());

        // 실행기가 기록 없이 끝난 입력은 실패로 세고, 전체는 보류다
        fake.outcomes.put("case-5", "PASS");
        fake.outcomes.put("case-6", "PASS");
        fake.mode = FakeRunner.Mode.NO_RECORD;
        JsonNode failed = awaitDone(post("/api/batches", body("case-5", "case-6")).json.get("batchId").asString());
        assertEquals(2, failed.get("counts").get("failed").asInt());
        assertEquals("INCONCLUSIVE", failed.get("outcome").asString());
    }

    @Test
    void 틀린_입력이_하나라도_있으면_몇_번째인지_알리고_아무것도_시작하지_않는다() throws Exception {
        int before = get("/api/runs?limit=500").json.size();
        ObjectNode b = body("case-1", "case-2", "case-3");
        ((ObjectNode) b.get("inputs").get(1).get("input")).remove("students");
        Res r = post("/api/batches", b);
        assertEquals(400, r.status, r.body);
        assertEquals("INVALID_INPUT", r.json.get("error").asString());
        assertTrue(r.json.get("details").get(0).asString().startsWith("2번째 입력"), r.body);
        assertEquals(before, get("/api/runs?limit=500").json.size());
        assertTrue(fake.calls.isEmpty());

        ObjectNode same = body("case-1", "case-2");
        ((ArrayNode) same.get("inputs")).addObject().set("input", same.get("inputs").get(0).get("input"));
        Res dup = post("/api/batches", same);
        assertEquals(400, dup.status, dup.body);
        assertTrue(dup.json.get("details").get(0).asString().contains("1번째 입력과 내용이 같습니다"), dup.body);

        String[] many = new String[BatchService.MAX_INPUTS + 1];
        for (int i = 0; i < many.length; i++) {
            many[i] = "c" + i;
        }
        Res tooMany = post("/api/batches", body(many));
        assertEquals(400, tooMany.status);
        assertEquals("TOO_MANY_INPUTS", tooMany.json.get("error").asString());

        ObjectNode empty = body();
        assertEquals("INVALID_REQUEST", post("/api/batches", empty).json.get("error").asString());
        ObjectNode branch = body("case-1", "case-2");
        branch.put("b", "feature/none");
        Res unknown = post("/api/batches", branch);
        assertEquals("UNKNOWN_BRANCH", unknown.json.get("error").asString(), unknown.body);
        assertEquals(before, get("/api/runs?limit=500").json.size(), "없는 브랜치면 아무것도 접수하지 않는다");
        assertEquals(404, get("/api/batches/B20260101-000000-0000").status);
    }

    @Test
    void 묶음에_든_실행은_따로_지우지_못하고_묶음을_지우면_함께_지워진다() throws Exception {
        JsonNode d = awaitDone(post("/api/batches", body("case-1", "case-2")).json.get("batchId").asString());
        String id = d.get("batchId").asString();
        String run = d.get("runs").get(0).get("runId").asString();
        Res one = delete("/api/runs/" + run, true);
        assertEquals(409, one.status, one.body);
        assertEquals("RUN_IN_USE", one.json.get("error").asString());
        assertEquals(403, delete("/api/batches/" + id, false).status, "화면에서 누른 것만 받는다");
        assertEquals(204, delete("/api/batches/" + id, true).status);
        assertEquals(404, get("/api/batches/" + id).status);
        assertEquals(404, get("/api/runs/" + run).status);
        assertFalse(Files.exists(TMP.resolve("data/batches/" + id + ".json")));
    }

    @Test
    void 묶음을_취소하면_돌던_입력과_기다리던_입력이_모두_취소되고_전체는_보류다() throws Exception {
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        String id = post("/api/batches", body("case-1", "case-2", "case-3")).json.get("batchId").asString();
        assertTrue(fake.blocked.await(5, TimeUnit.SECONDS));
        Res noOrigin = send(HttpRequest.newBuilder(URI.create(base() + "/api/batches/" + id + "/cancel"))
                .POST(HttpRequest.BodyPublishers.noBody()).build());
        assertEquals(403, noOrigin.status);
        Res c = send(HttpRequest.newBuilder(URI.create(base() + "/api/batches/" + id + "/cancel")).header("Origin", base())
                .POST(HttpRequest.BodyPublishers.noBody()).build());
        assertEquals(202, c.status, c.body);
        JsonNode d = awaitDone(id);
        assertEquals(3, d.get("counts").get("cancelled").asInt());
        assertEquals("INCONCLUSIVE", d.get("outcome").asString());
        assertEquals(1, fake.calls.stream().filter(x -> x.get(0).equals("run")).count(), "기다리던 입력은 시작하지 않는다");
    }

    @Test
    void 상황을_저장해_두면_저장한_것을_모두_한_번에_돌린다() throws Exception {
        Res none = post("/api/batches", body().put("saved", true));
        assertEquals(409, none.status, none.body);
        assertEquals("NO_SAVED_INPUTS", none.json.get("error").asString());

        fake.outcomes.put("keep-1", "PASS");
        Res first = post("/api/projects/notice-lab/inputs", json.createObjectNode().set("input", input("keep-1")));
        assertEquals(200, first.status, first.body);
        assertEquals("keep-1", first.json.get("name").asString());
        // 점검에 쓴 입력을 그 점검 ID로 저장한다
        ObjectNode one = json.createObjectNode().put("projectId", "notice-lab").put("a", "feature/department").put("b", "feature/keyword");
        one.set("input", input("found-2"));
        String run = post("/api/runs", one).json.get("runId").asString();
        awaitRun(run);
        Res second = post("/api/projects/notice-lab/inputs", json.createObjectNode().put("runId", run));
        assertEquals(200, second.status, second.body);
        assertEquals("found-2", second.json.get("name").asString());
        // 같은 내용을 다시 저장해도 하나다. 틀린 입력은 저장하지 않는다
        post("/api/projects/notice-lab/inputs", json.createObjectNode().set("input", input("keep-1")));
        ObjectNode bad = (ObjectNode) input("bad");
        bad.remove("students");
        assertEquals("INVALID_INPUT", post("/api/projects/notice-lab/inputs", json.createObjectNode().set("input", bad)).json.get("error").asString());
        JsonNode list = get("/api/projects/notice-lab/inputs").json;
        assertEquals(2, list.size(), list.toString());
        assertEquals("found-2", list.get(0).get("caseId").asString());

        JsonNode d = awaitDone(post("/api/batches", body().put("saved", true)).json.get("batchId").asString());
        assertEquals(2, d.get("total").asInt());
        assertEquals("VIOLATION", d.get("outcome").asString());
        assertEquals("saved:found-2", d.get("runs").get(0).get("source").asString());
        assertEquals("saved:keep-1", d.get("runs").get(1).get("source").asString());

        assertEquals(403, delete("/api/projects/notice-lab/inputs/keep-1", false).status, "지우기는 화면에서 누른 것만 받는다");
        assertEquals(204, delete("/api/projects/notice-lab/inputs/keep-1", true).status);
        assertEquals(404, delete("/api/projects/notice-lab/inputs/keep-1", true).status);
        assertEquals(204, delete("/api/projects/notice-lab/inputs/found-2", true).status);
        assertEquals(0, get("/api/projects/notice-lab/inputs").json.size());
    }

    // ---------- 도우미 ----------

    static String revParse(String ref) throws Exception {
        Process p = new ProcessBuilder("git", "-C", REPO.toString(), "rev-parse", ref).start();
        String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).strip();
        assertEquals(0, p.waitFor());
        return out;
    }

    JsonNode input(String caseId) throws IOException {
        ObjectNode in = (ObjectNode) json.readTree(EXAMPLES.resolve("notice-overlap.json").toFile());
        in.put("caseId", caseId);
        return in;
    }

    ObjectNode body(String... caseIds) throws IOException {
        ObjectNode body = json.createObjectNode().put("projectId", "notice-lab").put("a", "feature/department").put("b", "feature/keyword");
        ArrayNode inputs = body.putArray("inputs");
        for (String c : caseIds) {
            inputs.addObject().put("source", "terminal:" + c + ".json").set("input", input(c));
        }
        return body;
    }

    JsonNode awaitDone(String id) throws Exception {
        for (int i = 0; i < 400; i++) {
            JsonNode d = get("/api/batches/" + id).json;
            if (d.get("status").asString().equals("done")) {
                return d;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("not finished: " + id);
    }

    JsonNode awaitRun(String id) throws Exception {
        for (int i = 0; i < 200; i++) {
            JsonNode d = get("/api/runs/" + id).json;
            if (List.of("done", "failed").contains(d.get("status").asString())) {
                return d;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("not finished: " + id);
    }

    record Res(int status, String body, JsonNode json, java.net.http.HttpHeaders headers) {
    }

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    Res get(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base() + path)).GET().build());
    }

    Res post(String path, JsonNode body) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build());
    }

    Res delete(String path, boolean screen) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path)).DELETE();
        if (screen) {
            b.header("Origin", base());
        }
        return send(b.build());
    }

    Res send(HttpRequest req) throws Exception {
        HttpResponse<byte[]> r = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        String body = FakeRunner.utf8(r.body());
        JsonNode node = null;
        try {
            node = body.isBlank() ? null : json.readTree(body);
        } catch (Exception ignored) {
            // 본문 없음
        }
        return new Res(r.statusCode(), body, node, r.headers());
    }
}
