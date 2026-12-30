package mergeguard.server;

import static org.junit.jupiter.api.Assertions.*;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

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

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 화면에서 연결한 AI에게 묻는 위반 원인 설명과 문장으로 쓰는 규칙 초안. AI 서비스는 이 테스트가 띄운 가짜 서버이고
 * 실행기도 가짜다. 실제 서비스나 유료 API는 부르지 않는다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AiHelpTest {
    static final Path TMP;
    static final HttpServer AI;
    static final String OUT;
    static final String KEY = "sk-test-not-a-real-key-0123456789";
    /** 가짜 AI가 받은 요청 본문 */
    static final List<String> SEEN = new CopyOnWriteArrayList<>();
    /** 가짜 AI가 차례로 돌려줄 답(글). 마지막 답은 남겨 두고 되풀이한다 */
    static final List<String> ANSWERS = new CopyOnWriteArrayList<>();

    static {
        try {
            TMP = Files.createTempDirectory("mg-aihelp-test");
            AI = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            AI.createContext("/", AiHelpTest::serve);
            AI.start();
            OUT = "http://127.0.0.1:" + AI.getAddress().getPort();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static void serve(HttpExchange x) throws java.io.IOException {
        SEEN.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        String answer = ANSWERS.size() > 1 ? ANSWERS.remove(0) : ANSWERS.isEmpty() ? "" : ANSWERS.get(0);
        byte[] out = JSON.writeValueAsBytes(Map.of("choices", List.of(Map.of("message", Map.of("role", "assistant", "content", answer)))));
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(200, out.length);
        x.getResponseBody().write(out);
        x.close();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
        r.add("mergeguard.schema", () -> RunApiTest.EXAMPLES.resolve("input.schema.json").toString());
        r.add("mergeguard.ollama-url", () -> OUT + "/ollama");
    }

    @TestConfiguration
    static class Fake {
        @Bean
        @Primary
        FakeRunner fakeRunner() {
            return new FakeRunner();
        }
    }

    static final JsonMapper JSON = JsonMapper.builder().build();
    static final String RULE = "{\"id\":\"PAYABLE_NOT_NEGATIVE\",\"title\":\"결제 금액은 0 이상\",\"type\":\"each\",\"table\":\"orders\",\"subject\":[\"id\"],\"field\":\"payable\",\"op\":\">=\",\"right\":0}";
    static final String INPUT = "{\"caseId\":\"hand-1\",\"domain\":\"custom\",\"values\":{\"orders\":[{\"id\":\"O1\",\"price\":10000,\"coupon\":7000,\"points\":4000}]}}";
    /** 저장소와 실행 기록에 실제로 있는 근거만 든 답 */
    static final String GOOD = "{\"cause\":\"쿠폰과 포인트가 각각 가격만 확인하고 결제 금액을 깎아, 둘을 함께 쓰면 음수가 됩니다.\",\"evidence\":["
            + "{\"kind\":\"code\",\"version\":\"A\",\"path\":\"src/main/java/Coupon.java\",\"line\":4,\"quote\":\"o.payable -= n;\"},"
            + "{\"kind\":\"code\",\"version\":\"MERGED\",\"path\":\"src/main/java/Point.java\",\"line\":3,\"quote\":\"if (n > o.price) return;\"},"
            + "{\"kind\":\"observation\",\"version\":\"MERGED\",\"match\":{\"id\":\"S23\"},\"count\":1}]}";
    static int seq;
    @Autowired
    FakeRunner fake;
    @Autowired
    Environment env;
    @Autowired
    AiSettings settings;
    final HttpClient http = HttpClient.newHttpClient();
    String project;
    Path repo;

    record Res(int status, String body, JsonNode json) {
    }

    @BeforeEach
    void setUp() throws Exception {
        fake.reset();
        SEEN.clear();
        ANSWERS.clear();
        settings.clear();
        project = "help-" + (++seq);
        repo = TestRepos.orders(TMP.resolve(project));
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        assertEquals(0, new Cli(TMP.resolve("projects"), TMP, "http://127.0.0.1:1", new java.io.PrintStream(b, true, StandardCharsets.UTF_8))
                .run(new String[] { "register", project, repo.toString(), "--adapter", AiFlowTest.ADAPTER.toString() }, null), b.toString(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------ 위반 원인 묻기

    @Test
    void 연결한_AI의_원인_설명을_근거를_확인해_제안으로_붙이고_판정은_그대로_둔다() throws Exception {
        approveRule();
        String run = generatedRun();
        JsonNode before = send("GET", "/api/runs/" + run, null).json;
        assertError(send("POST", "/api/runs/" + run + "/ai/explain", "{}"), 409, "AI_NOT_CONNECTED");
        connect();
        ANSWERS.add("설명입니다.\n```json\n" + GOOD + "\n```");

        Res r = send("POST", "/api/runs/" + run + "/ai/explain", "{}");
        assertEquals(200, r.status, r.body);
        assertEquals(before.path("analysisId").asString(), r.json.path("id").asString(), "이미 이어진 분석에 붙인다");
        JsonNode p = last(r.json);
        assertEquals("explanation", p.path("type").asString(), r.body);
        assertEquals("compatible", p.path("engine").path("tool").asString());
        assertEquals("test-model", p.path("engine").path("model").asString());
        assertEquals("pending", p.path("decision").path("status").asString(), "채택할지는 사람이 정한다");
        assertEquals("valid", p.path("check").path("status").asString(), p.toString());
        JsonNode x = p.path("explanation");
        assertEquals(run, x.path("runId").asString());
        // 어느 위반인지는 AI의 답이 아니라 실행 기록에서 정한다
        assertEquals("NOTICE_DUPLICATE", x.path("rule").asString());
        assertEquals("S23", x.path("subjectId").asString());
        assertTrue(x.path("cause").asString().contains("음수"));
        assertEquals(3, x.path("evidence").size());
        for (JsonNode e : x.path("evidence")) {
            assertTrue(e.path("verified").asBoolean(), e.toString());
        }
        assertEquals("4행", x.path("evidence").get(0).path("found").asString());

        JsonNode after = send("GET", "/api/runs/" + run, null).json;
        assertEquals(before.path("outcome"), after.path("outcome"), "판정은 실행 결과 그대로");
        assertEquals(before.path("violations"), after.path("violations"));

        String sent = SEEN.get(SEEN.size() - 1);
        assertTrue(sent.contains("Explain this violation") && sent.contains("NOTICE_DUPLICATE"), sent);
        assertTrue(sent.contains("diff branch=") && sent.contains("o.payable -= n;"), "두 브랜치의 변경을 보낸다");
        assertTrue(sent.contains("records version=") && sent.contains("S23"), "버전별 실행 기록을 보낸다");
        assertTrue(sent.contains("PAYABLE_NOT_NEGATIVE"), "승인한 규칙을 보낸다");
        assertFalse(r.body.contains(KEY));
    }

    @Test
    void 기록과_다른_근거는_확인_안_됨으로_남고_다시_물으면_앞의_설명을_대신한다() throws Exception {
        approveRule();
        String run = generatedRun();
        connect();
        ANSWERS.add("{\"cause\":\"추측입니다.\",\"evidence\":["
                + "{\"kind\":\"code\",\"version\":\"A\",\"path\":\"src/main/java/Coupon.java\",\"line\":1,\"quote\":\"o.payable = 0; // 없는 줄\"},"
                + "{\"kind\":\"observation\",\"version\":\"MERGED\",\"match\":{\"id\":\"S23\"},\"count\":7},"
                + "{\"kind\":\"rumour\",\"version\":\"A\"}]}");
        ANSWERS.add(GOOD);
        Res r = send("POST", "/api/runs/" + run + "/ai/explain", "{\"rule\":\"NOTICE_DUPLICATE\",\"subjectId\":\"S23\"}");
        assertEquals(200, r.status, r.body);
        JsonNode p = last(r.json);
        assertEquals("invalid", p.path("check").path("status").asString(), "틀린 근거를 든 설명은 걸러서 표시한다");
        assertEquals(2, p.path("explanation").path("evidence").size(), "모르는 종류의 근거는 버린다");
        assertFalse(p.path("explanation").path("evidence").get(0).path("verified").asBoolean());
        assertEquals("1건", p.path("explanation").path("evidence").get(1).path("found").asString(), "서버가 직접 센 값");
        assertTrue(p.path("check").path("reasons").toString().contains("근거가 기록과 다릅니다"), p.toString());

        Res again = send("POST", "/api/runs/" + run + "/ai/explain", "{}");
        JsonNode second = last(again.json);
        assertEquals("valid", second.path("check").path("status").asString(), again.body);
        assertEquals(p.path("id").asString(), second.path("revises").asString());
        JsonNode first = again.json.path("proposals").get(again.json.path("proposals").size() - 2);
        assertEquals(second.path("id").asString(), first.path("supersededBy").asString());

        assertError(send("POST", "/api/runs/" + run + "/ai/explain", "{\"rule\":\"NO_SUCH_RULE\"}"), 409, "NO_VIOLATION");
    }

    @Test
    void 원인_묻기는_화면에서_누른_것만_받고_형식이_아닌_답은_한_번만_다시_묻는다() throws Exception {
        approveRule();
        String run = generatedRun();
        connect();
        HttpResponse<String> script = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/runs/" + run + "/ai/explain"))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, script.statusCode(), "Origin 없는 요청(스크립트, MCP로 이어진 AI)은 바깥 AI를 부르지 못한다");
        assertTrue(SEEN.isEmpty());

        ANSWERS.add("죄송합니다, JSON이 아닙니다");
        ANSWERS.add(GOOD);
        Res r = send("POST", "/api/runs/" + run + "/ai/explain", "{}");
        assertEquals(200, r.status, r.body);
        assertEquals(2, SEEN.size());
        assertTrue(SEEN.get(1).contains("previous reply was not one complete JSON object"));

        ANSWERS.clear();
        ANSWERS.add("끝까지 JSON이 아닙니다");
        int proposals = r.json.path("proposals").size();
        assertError(send("POST", "/api/runs/" + run + "/ai/explain", "{}"), 502, "AI_FAILED");
        assertEquals(4, SEEN.size(), "두 번까지만 부른다");
        assertEquals(proposals, send("GET", "/api/runs/" + run + "/ai", null).json.path("proposals").size(), "실패하면 아무것도 붙이지 않는다");
        ANSWERS.clear();
        ANSWERS.add("{\"cause\":\"  \",\"evidence\":[]}");
        assertError(send("POST", "/api/runs/" + run + "/ai/explain", "{}"), 502, "AI_FAILED");
    }

    @Test
    void 원인을_물을_때_보내는_변경과_실행_기록에서_비밀_값을_가린다() throws Exception {
        TestRepos.git(repo, "switch", "-q", "feature/point");
        Files.writeString(repo.resolve("src/main/java/Key.java"), "class Key {\n    String apiKey = \"hunter2-do-not-send\";\n    int limit = 7300;\n}\n");
        Files.writeString(repo.resolve("app.yml"), "db:\n  password: abc123-do-not-send\n");
        TestRepos.git(repo, "add", ".");
        TestRepos.git(repo, "commit", "-q", "-m", "key");
        TestRepos.git(repo, "switch", "-q", "main");
        approveRule();
        String run = generatedRun();
        connect();
        // 가린 표시가 든 줄을 인용해도 이 PC에서 원래 값으로 바꿔 찾는다(app.yml이 먼저 나와 1번, Key.java가 2번)
        ANSWERS.add("{\"cause\":\"키를 읽는 줄이 더해졌습니다.\",\"evidence\":[{\"kind\":\"code\",\"version\":\"B\",\"path\":\"src/main/java/Key.java\",\"line\":2,\"quote\":\"String apiKey = \\\"[MASKED-2]\\\";\"}]}");
        Res r = send("POST", "/api/runs/" + run + "/ai/explain", "{}");
        assertEquals(200, r.status, r.body);
        String sent = SEEN.get(SEEN.size() - 1);
        assertFalse(sent.contains("do-not-send"), sent);
        assertTrue(sent.contains("[MASKED-1]") && sent.contains("[MASKED-2]") && sent.contains("int limit = 7300;"), sent);
        assertTrue(sent.contains("write the placeholder exactly as it is"), "표시를 어떻게 쓰는지 알린다");
        JsonNode e = last(r.json).path("explanation").path("evidence").get(0);
        assertTrue(e.path("verified").asBoolean(), e.toString());
        assertFalse(r.body.contains("do-not-send"), "기록에는 표시가 그대로 남는다");
    }

    @Test
    void 사람이_고른_입력으로_한_점검도_물을_수_있고_브랜치가_바뀌었으면_묻지_않는다() throws Exception {
        approveRule();
        connect();
        ANSWERS.add(GOOD);
        // 가짜 실행기의 기록에는 실제 커밋이 아닌 값이 적힌다: 점검 뒤에 브랜치가 바뀐 것과 같다
        String moved = handRun();
        assertError(send("POST", "/api/runs/" + moved + "/ai/explain", "{}"), 409, "BRANCH_MOVED");
        assertTrue(SEEN.isEmpty(), "아무것도 보내지 않는다");
        assertEquals(204, send("GET", "/api/runs/" + moved + "/ai", null).status, "기록도 만들지 않는다");

        fake.recordVersions = Map.of("A", head("feature/coupon"), "B", head("feature/point"));
        String run = handRun();
        Res r = send("POST", "/api/runs/" + run + "/ai/explain", "{}");
        assertEquals(200, r.status, r.body);
        assertEquals("explain", r.json.path("requestedBy").asString());
        assertEquals("done", r.json.path("status").asString());
        assertTrue(r.json.path("ai").path("summary").asString().contains("사람이 고른 입력"), r.body);
        JsonNode input = r.json.path("proposals").get(0);
        assertEquals("input", input.path("type").asString());
        assertEquals("screen", input.path("engine").path("tool").asString(), "입력은 AI가 만든 것이 아니라고 적는다");
        assertEquals("adopted", input.path("decision").path("status").asString());
        assertEquals(JSON.readTree(INPUT).path("values"), input.path("input").path("values"));
        assertEquals("valid", last(r.json).path("check").path("status").asString(), r.body);
        assertEquals(r.json.path("id").asString(), send("GET", "/api/runs/" + run, null).json.path("analysisId").asString());
        // 다시 물어도 같은 기록에 붙는다
        assertEquals(r.json.path("id").asString(), send("POST", "/api/runs/" + run + "/ai/explain", "{}").json.path("id").asString());
    }

    @Test
    void 위반이_없는_점검과_없는_점검은_묻지_않는다() throws Exception {
        connect();
        assertError(send("POST", "/api/runs/R20000101-000000-0000/ai/explain", "{}"), 404, "RUN_NOT_FOUND");
        assertTrue(SEEN.isEmpty());
    }

    // ------------------------------------------------------------ 수정안 받기

    /** 병합본의 Point.java 한 줄을 고치는 답 */
    static final String FIX = "{\"summary\":\"포인트를 쓸 때 남은 결제 금액을 넘지 않게 했습니다.\",\"files\":["
            + "{\"path\":\"src/main/java/Point.java\",\"find\":\"if (n > o.price) return;\",\"replace\":\"if (n > o.payable) return;\"}]}";

    @Test
    void 연결한_AI의_수정안은_제안으로만_붙고_채택해야_브랜치가_생겨_재검증할_수_있다() throws Exception {
        approveRule();
        String run = generatedRun();
        JsonNode before = send("GET", "/api/runs/" + run, null).json;
        assertError(send("POST", "/api/runs/" + run + "/ai/fix", "{}"), 409, "AI_NOT_CONNECTED");
        connect();
        ANSWERS.add(GOOD);
        assertEquals(200, send("POST", "/api/runs/" + run + "/ai/explain", "{}").status);
        ANSWERS.clear();
        ANSWERS.add("```json\n" + FIX + "\n```");

        Res r = send("POST", "/api/runs/" + run + "/ai/fix", "{}");
        assertEquals(200, r.status, r.body);
        JsonNode p = last(r.json);
        assertEquals("fix", p.path("type").asString(), r.body);
        assertEquals("compatible", p.path("engine").path("tool").asString());
        assertEquals("pending", p.path("decision").path("status").asString(), "채택할지는 사람이 정한다");
        assertEquals("valid", p.path("check").path("status").asString(), p.toString());
        JsonNode f = p.path("fix");
        assertEquals(run, f.path("runId").asString());
        assertTrue(f.path("summary").asString().contains("포인트"));
        assertEquals("[\"src/main/java/Point.java\"]", f.path("files").toString());
        assertTrue(f.path("diff").asString().contains("-") && f.path("diff").asString().contains("if (n > o.payable) return;"), f.toString());
        assertFalse(f.path("branchCreated").asBoolean(), "채택 전에는 저장소에 아무것도 만들지 않는다");
        String branch = f.path("branch").asString();
        assertNotEquals(f.path("commit").asString(), head(branch), "브랜치가 아직 없다");

        String sent = SEEN.get(SEEN.size() - 1);
        assertTrue(sent.contains("Propose a fix for this violation") && sent.contains("NOTICE_DUPLICATE"), sent);
        assertTrue(sent.contains("merged_file path=") && sent.contains("src/main/java/Point.java") && sent.contains("src/main/java/Coupon.java"), "두 브랜치가 바꾼 파일의 병합본을 보낸다");
        assertTrue(sent.contains("earlier_explanation") && sent.contains("음수"), "앞서 받은 원인 설명을 함께 보낸다");
        assertTrue(sent.contains("records version=") && sent.contains("diff branch="));

        // 채택 전에는 고친 코드를 실행하지 않는다
        String id = r.json.path("id").asString();
        String pid = p.path("id").asString();
        assertError(send("POST", "/api/analyses/" + id + "/proposals/" + pid + "/run", "{}"), 409, "REVIEW_REQUIRED");
        JsonNode after = send("GET", "/api/runs/" + run, null).json;
        assertEquals(before.path("outcome"), after.path("outcome"), "판정은 실행 결과 그대로");

        // 사람이 채택하면 브랜치가 생기고, 같은 입력으로 다시 점검할 수 있다
        assertEquals(200, send("POST", "/api/analyses/" + id + "/proposals/" + pid + "/decision", "{\"decision\":\"adopted\"}").status);
        assertEquals(f.path("commit").asString(), head(branch));
        Res again = send("POST", "/api/analyses/" + id + "/proposals/" + pid + "/run", "{}");
        assertEquals(202, again.status, again.body);
        JsonNode recheck = send("GET", "/api/runs/" + done(again.json.path("runId").asString()), null).json;
        assertEquals(run, recheck.path("parentRunId").asString());
        assertEquals(branch, recheck.path("refs").path("fixed").asString());
        assertEquals(before.path("input"), recheck.path("input"), "같은 입력으로 다시 점검한다");
    }

    @Test
    void 적용할_수_없는_수정안은_틀린_곳을_알려_한_번_다시_묻고_다시_받으면_앞의_것을_대신한다() throws Exception {
        approveRule();
        String run = generatedRun();
        connect();
        ANSWERS.add(FIX.replace("if (n > o.price) return;", "if (n > o.cost) return; // 병합본에 없는 줄"));
        ANSWERS.add(FIX);
        Res r = send("POST", "/api/runs/" + run + "/ai/fix", "{\"rule\":\"NOTICE_DUPLICATE\",\"subjectId\":\"S23\"}");
        assertEquals(200, r.status, r.body);
        assertEquals(2, SEEN.size());
        assertTrue(SEEN.get(1).contains("could not be applied to the MERGED code") && SEEN.get(1).contains("정확히 한 번"), SEEN.get(1));
        assertFalse(SEEN.get(0).contains("earlier_explanation"), "원인 설명이 없어도 물을 수 있다");
        JsonNode first = last(r.json);
        int proposals = r.json.path("proposals").size();

        // 빌드 파일은 고치지 못한다. 두 번 다 틀리면 아무것도 붙이지 않는다
        ANSWERS.clear();
        ANSWERS.add("{\"summary\":\"빌드 파일을 고칩니다.\",\"files\":[{\"path\":\"build.gradle\",\"content\":\"x\"}]}");
        Res bad = send("POST", "/api/runs/" + run + "/ai/fix", "{}");
        assertError(bad, 502, "AI_FAILED");
        assertTrue(bad.body.contains("src/main"), bad.body);
        assertEquals(4, SEEN.size(), "두 번까지만 부른다");
        assertEquals(proposals, send("GET", "/api/runs/" + run + "/ai", null).json.path("proposals").size());

        // 고칠 수 없다는 답은 다시 묻지 않고 이유를 보여 준다
        ANSWERS.clear();
        ANSWERS.add("{\"summary\":\"변경만으로는 어디를 고칠지 알 수 없습니다.\",\"files\":[]}");
        Res none = send("POST", "/api/runs/" + run + "/ai/fix", "{}");
        assertError(none, 502, "AI_FAILED");
        assertTrue(none.body.contains("알 수 없습니다"), none.body);
        assertEquals(5, SEEN.size());

        ANSWERS.clear();
        ANSWERS.add(FIX.replace("o.payable) return;", "o.payable || n < 0) return;"));
        Res second = send("POST", "/api/runs/" + run + "/ai/fix", "{}");
        assertEquals(200, second.status, second.body);
        assertEquals(first.path("id").asString(), last(second.json).path("revises").asString(), "결정하지 않은 앞의 수정안을 대신한다");

        assertError(send("POST", "/api/runs/" + run + "/ai/fix", "{\"rule\":\"NO_SUCH_RULE\"}"), 409, "NO_VIOLATION");
        HttpResponse<String> script = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/runs/" + run + "/ai/fix"))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, script.statusCode(), "화면에서 누른 것만 받는다");
    }

    @Test
    void 수정안을_물을_때_보내는_파일에서_비밀_값을_가리고_답의_표시는_원래_값으로_바꾼다() throws Exception {
        TestRepos.git(repo, "switch", "-q", "feature/point");
        Files.writeString(repo.resolve("src/main/java/Key.java"), "class Key {\n    String apiKey = \"hunter2-do-not-send\";\n    int limit = 7300;\n}\n");
        TestRepos.git(repo, "add", ".");
        TestRepos.git(repo, "commit", "-q", "-m", "key");
        TestRepos.git(repo, "switch", "-q", "main");
        approveRule();
        String run = generatedRun();
        connect();
        ANSWERS.add("{\"summary\":\"한도를 낮췄습니다.\",\"files\":[{\"path\":\"src/main/java/Key.java\","
                + "\"content\":\"class Key {\\n    String apiKey = \\\"[MASKED-1]\\\";\\n    int limit = 100;\\n}\\n\"}]}");
        Res r = send("POST", "/api/runs/" + run + "/ai/fix", "{}");
        assertEquals(200, r.status, r.body);
        String sent = SEEN.get(SEEN.size() - 1);
        assertFalse(sent.contains("do-not-send"), sent);
        assertTrue(sent.contains("merged_file path=") && sent.contains("class Key {") && sent.contains("[MASKED-1]"), sent);
        String diff = last(r.json).path("fix").path("diff").asString();
        assertTrue(diff.contains("int limit = 100;"), diff);
        assertFalse(diff.lines().anyMatch(l -> (l.startsWith("+") || l.startsWith("-")) && l.contains("apiKey")), "표시를 원래 값으로 바꿔 넣어 키 줄은 달라지지 않는다: " + diff);

        // 서버가 주지 않은 표시가 남은 수정안은 받지 않는다
        ANSWERS.clear();
        ANSWERS.add("{\"summary\":\"s\",\"files\":[{\"path\":\"src/main/java/Key.java\",\"find\":\"int limit = 7300;\",\"replace\":\"String other = \\\"[MASKED-9]\\\";\"}]}");
        assertError(send("POST", "/api/runs/" + run + "/ai/fix", "{}"), 502, "AI_FAILED");
    }

    // ------------------------------------------------------------ 문장으로 규칙 초안

    @Test
    void 문장으로_적은_요구사항을_연결한_AI가_규칙_초안으로_옮기고_승인은_사람이_한다() throws Exception {
        String path = "/api/projects/" + project + "/rules/from-sentence";
        String sentence = "결제 금액은 음수가 되면 안 된다";
        assertError(send("POST", path, "{\"requirement\":\"" + sentence + "\"}"), 409, "AI_NOT_CONNECTED");
        connect();
        ANSWERS.add("{\"rule\":" + RULE + ",\"note\":\"모든 주문의 payable이 0 이상인지 봅니다.\"}");
        Res r = send("POST", path, "{\"requirement\":\"" + sentence + "\"}");
        assertEquals(200, r.status, r.body);
        assertEquals("PAYABLE_NOT_NEGATIVE", r.json.path("drafted").path("id").asString());
        assertFalse(r.json.path("drafted").path("readable").asString().isBlank(), "사람이 읽고 승인할 문장은 서버가 만든다");
        assertTrue(r.json.path("note").asString().contains("payable"));
        JsonNode rule = r.json.path("rules").path("rules").get(0);
        assertEquals("pending", rule.path("decision").path("status").asString(), "AI는 승인하지 못한다");
        assertEquals(sentence, rule.path("requirement").asString(), "요구사항은 사람이 적은 문장 그대로");
        assertEquals("compatible", rule.path("draftedBy").path("tool").asString());
        assertEquals("test-model", rule.path("draftedBy").path("model").asString());
        assertFalse(rule.path("draftedBy").path("inferred").asBoolean(false), "사람이 말한 요구사항이다");

        String sent = SEEN.get(SEEN.size() - 1);
        assertTrue(sent.contains(sentence) && sent.contains("orders") && sent.contains("포인트 사용"), sent);
        assertFalse(sent.contains("class Coupon") || sent.contains("o.payable -= n"), "소스 코드는 보내지 않는다");
        assertFalse(sent.contains("exampleInput"), "예시 입력의 값은 보내지 않는다");

        // 승인 전에는 점검에 쓰이지 않는다
        Res run = send("POST", "/api/runs", "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"input\":" + INPUT + "}");
        assertError(run, 409, "NO_APPROVED_RULES");

        // 같은 id가 이미 있으면 그 규칙을 건드리지 않고 다른 id로 넣는다
        Res second = send("POST", path, "{\"requirement\":\"결제 금액은 0 이상\"}");
        assertEquals("PAYABLE_NOT_NEGATIVE_2", second.json.path("drafted").path("id").asString(), second.body);
        assertEquals(2, second.json.path("rules").path("rules").size());
    }

    @Test
    void 형식에_맞지_않는_규칙은_틀린_곳을_알려_한_번_다시_묻고_그래도_틀리면_넣지_않는다() throws Exception {
        String path = "/api/projects/" + project + "/rules/from-sentence";
        connect();
        String bad = RULE.replace("\"orders\"", "\"payments\"");
        ANSWERS.add("{\"rule\":" + bad + ",\"note\":\"n\"}");
        ANSWERS.add("{\"rule\":" + RULE + ",\"note\":\"고쳤습니다.\"}");
        Res r = send("POST", path, "{\"requirement\":\"결제 금액은 0 이상\"}");
        assertEquals(200, r.status, r.body);
        assertEquals(2, SEEN.size());
        assertTrue(SEEN.get(1).contains("rejected by the format check") && SEEN.get(1).contains("payments"), SEEN.get(1));
        assertEquals(1, r.json.path("rules").path("rules").size());

        ANSWERS.clear();
        ANSWERS.add("{\"rule\":" + bad.replace("PAYABLE_NOT_NEGATIVE", "OTHER") + ",\"note\":\"n\"}");
        Res failed = send("POST", path, "{\"requirement\":\"결제 금액은 0 이상\"}");
        assertError(failed, 502, "AI_FAILED");
        assertFalse(failed.json.path("details").isEmpty(), "틀린 곳을 알려 준다: " + failed.body);
        assertEquals(1, send("GET", "/api/projects/" + project + "/rules", null).json.path("rules").size(), "틀린 규칙은 넣지 않는다");
    }

    @Test
    void 규칙으로_적을_수_없다는_답과_가린_값을_쓴_규칙은_넣지_않는다() throws Exception {
        String path = "/api/projects/" + project + "/rules/from-sentence";
        connect();
        ANSWERS.add("{\"rule\":null,\"note\":\"응답 시간은 규칙으로 적을 수 없습니다.\"}");
        Res r = send("POST", path, "{\"requirement\":\"주문은 1초 안에 끝나야 한다\"}");
        assertEquals(200, r.status, r.body);
        assertTrue(r.json.path("drafted").isNull(), r.body);
        assertTrue(r.json.path("note").asString().contains("응답 시간"));
        assertEquals(0, r.json.path("rules").path("rules").size());

        ANSWERS.clear();
        ANSWERS.add("{\"rule\":" + RULE.replace("\"right\":0", "\"right\":\"[MASKED-1]\"") + ",\"note\":\"n\"}");
        assertError(send("POST", path, "{\"requirement\":\"결제 금액은 비밀 값 이상\"}"), 400, "INVALID_RULE");

        assertError(send("POST", path, "{\"requirement\":\" \"}"), 400, "INVALID_RULE");
        assertError(send("POST", path, "{\"requirement\":\"" + "가".repeat(501) + "\"}"), 400, "INVALID_RULE");
        assertError(send("POST", "/api/projects/none/rules/from-sentence", "{\"requirement\":\"x\"}"), 404, "UNKNOWN_PROJECT");
        HttpResponse<String> script = http.send(HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"requirement\":\"x\"}")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, script.statusCode(), "화면에서 누른 것만 받는다");
        assertEquals(0, send("GET", "/api/projects/" + project + "/rules", null).json.path("rules").size());
    }

    @Test
    void 규칙_요청에는_연결_시험에서_본_필드_이름만_보내고_없는_필드를_쓴_규칙은_알린다() throws Exception {
        JsonNode adapter = JSON.readTree(Files.readString(AiFlowTest.ADAPTER));
        JsonNode seen = JSON.readTree("[{\"table\":\"orders\",\"count\":1,\"fields\":[\"id\",\"payable\"],\"rows\":[{\"id\":\"O1\",\"payable\":98765}]}]");
        String prompt = AiRules.prompt("결제 금액은 0 이상", adapter, seen, new Masker());
        assertTrue(prompt.contains("fieldsSeen") && prompt.contains("payable"), prompt);
        assertFalse(prompt.contains("98765"), "행의 값은 보내지 않는다");
        assertTrue(prompt.contains("COUPON") && prompt.contains("inputSchema"));

        assertTrue(AiRules.unseenFields(JSON.readTree(RULE), seen).isEmpty());
        List<String> warn = AiRules.unseenFields(JSON.readTree(RULE.replace("\"payable\"", "\"paid\"")), seen);
        assertEquals(1, warn.size());
        assertTrue(warn.get(0).contains("paid") && warn.get(0).contains("있는 필드: id, payable"), warn.toString());
        assertTrue(AiRules.unseenFields(JSON.readTree(RULE), JSON.createArrayNode()).isEmpty(), "연결 시험을 한 적이 없으면 견줄 것이 없다");
        // 연결 시험 기록이 없으면 마지막 점검의 기록에서 필드 이름만 읽는다
        JsonNode fromRun = AiRules.fieldsOf(JSON.readTree("{\"orders\":[{\"id\":\"O1\",\"payable\":98765},{\"id\":\"O2\",\"memo\":\"x\"}],\"empty\":[]}"));
        assertEquals("[{\"table\":\"orders\",\"fields\":[\"id\",\"payable\",\"memo\"]},{\"table\":\"empty\",\"fields\":[]}]", fromRun.toString());
        assertTrue(AiRules.RULE_FORMAT.contains("- compare:") && AiRules.RULE_FORMAT.contains("\"where\""), "자동 준비와 같은 규칙 형식 설명");
        assertEquals("X_3", AiRules.freeId(JSON.readTree("{\"rules\":[{\"id\":\"X\"},{\"id\":\"X_2\"}]}"), "X"));
    }

    // ------------------------------------------------------------ 도움

    void connect() throws Exception {
        assertEquals(200, send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"test-model\",\"apiKey\":\"" + KEY + "\"}").status);
    }

    void approveRule() throws Exception {
        assertEquals(200, send("POST", "/api/projects/" + project + "/rules", "{\"requirement\":\"결제 금액은 0 이상\",\"rule\":" + RULE + "}").status);
        assertEquals(200, send("POST", "/api/projects/" + project + "/rules/PAYABLE_NOT_NEGATIVE/decision", "{\"decision\":\"adopted\"}").status);
    }

    /** AI 없이 만든 시험 상황으로 점검을 돌린다. 분석과 이어진 점검이다 */
    String generatedRun() throws Exception {
        Res a = send("POST", "/api/analyses", "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"engine\":\"builtin\",\"k\":1}");
        assertEquals(202, a.status, a.body);
        Res r = send("POST", "/api/analyses/" + a.json.path("id").asString() + "/proposals/P1/run", "{}");
        assertEquals(202, r.status, r.body);
        return done(r.json.path("runId").asString());
    }

    /** 사람이 고른 입력으로 점검을 돌린다. 분석과 이어지지 않은 점검이다 */
    String handRun() throws Exception {
        Res r = send("POST", "/api/runs", "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"input\":" + INPUT + "}");
        assertEquals(202, r.status, r.body);
        return done(r.json.path("runId").asString());
    }

    String done(String run) throws Exception {
        for (int i = 0; i < 400; i++) {
            if ("done".equals(send("GET", "/api/runs/" + run, null).json.path("status").asString())) {
                return run;
            }
            Thread.sleep(25);
        }
        return fail("점검이 끝나지 않았습니다: " + run);
    }

    String head(String branch) throws Exception {
        Process p = new ProcessBuilder("git", "rev-parse", "refs/heads/" + branch).directory(repo.toFile()).start();
        return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
    }

    static JsonNode last(JsonNode analysis) {
        return analysis.path("proposals").get(analysis.path("proposals").size() - 1);
    }

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    Res send(String method, String path, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json");
        if (!"GET".equals(method)) {
            b.header("Origin", base()); // 화면이 보낸 요청처럼
        }
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        JsonNode json;
        try {
            json = r.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(r.body());
        } catch (RuntimeException e) {
            json = JSON.createObjectNode();
        }
        return new Res(r.statusCode(), r.body(), json);
    }

    static void assertError(Res r, int status, String code) {
        assertEquals(status, r.status, r.body);
        assertEquals(code, r.json.path("error").asString(), r.body);
    }
}
