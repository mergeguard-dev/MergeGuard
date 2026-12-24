package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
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

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 앱 안의 자동 준비. AI는 이 테스트가 띄운 가짜 서버이고, 연결 시험도 가짜다. 실제 서비스나 유료 API, 실제 빌드는 쓰지 않는다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AutoSetupTest {
    static final Path TMP;
    static final Path UPSTREAM;
    static final HttpServer AI;
    static final String OUT;
    static final String KEY = "sk-test-not-a-real-key-9876543210";
    static final JsonMapper JSON = JsonMapper.builder().build();
    /** AI가 차례로 돌려줄 답(본문 글). 비면 마지막 답을 되풀이한다. */
    static final ConcurrentLinkedQueue<String> ANSWERS = new ConcurrentLinkedQueue<>();
    static volatile String lastAnswer = "{}";
    static final List<String> ASKED = new CopyOnWriteArrayList<>();
    /** 연결 시험이 차례로 돌려줄 결과. 비면 통과. */
    static final ConcurrentLinkedQueue<AutoSetup.Trial.Result> TRIALS = new ConcurrentLinkedQueue<>();
    static final List<String> TRIED = new CopyOnWriteArrayList<>();

    static {
        try {
            TMP = Files.createTempDirectory("mg-setup-test");
            UPSTREAM = TMP.resolve("upstream");
            Path api = Files.createDirectories(UPSTREAM.resolve("src/main/java/api"));
            Files.createDirectories(UPSTREAM.resolve("src/main/resources"));
            TestRepos.git(UPSTREAM, "init", "-q", "-b", "main");
            Files.writeString(UPSTREAM.resolve("gradlew"), "#!/bin/sh\n");
            Files.writeString(UPSTREAM.resolve("build.gradle"), "plugins { id 'java' }\n");
            Files.writeString(api.resolve("Order.java"), "package api;\nclass Order {\n    String id;\n    int price;\n    int payable;\n}\n");
            Files.writeString(api.resolve("Unrelated.java"), "package api;\nclass Unrelated {\n    int nothingToSeeHere;\n}\n");
            Files.writeString(api.resolve("OrderController.java"), """
                    package api;
                    @RestController
                    @RequestMapping("/api/orders")
                    class OrderController {
                        @PostMapping
                        Order create(@RequestBody Order o) { return o; }
                        @GetMapping
                        List<Order> list() { return null; }
                    }
                    """);
            Files.writeString(UPSTREAM.resolve("src/main/resources/application.yml"),
                    "spring:\n  datasource:\n    url: jdbc:h2:mem:shop\n    password: hunter2-do-not-send\napp:\n  api-key: abc123-do-not-send\n");
            TestRepos.git(UPSTREAM, "add", ".");
            TestRepos.git(UPSTREAM, "commit", "-q", "-m", "base");
            for (String[] f : new String[][] { { "feature/coupon", "Coupon", "coupon" }, { "feature/point", "Point", "point" } }) {
                TestRepos.git(UPSTREAM, "switch", "-q", "-c", f[0], "main");
                Files.writeString(api.resolve(f[1] + "Controller.java"), "package api;\n@RestController\nclass " + f[1] + "Controller {\n    @PostMapping(\"/api/orders/{id}/"
                        + f[2] + "\")\n    Order use(@PathVariable String id, @RequestBody Amount a) { return null; }\n}\n");
                TestRepos.git(UPSTREAM, "add", ".");
                TestRepos.git(UPSTREAM, "commit", "-q", "-m", f[1]);
            }
            TestRepos.git(UPSTREAM, "switch", "-q", "main");
            // 윈도우의 .bat에 넘기면 cmd.exe가 &를 명령 구분으로 읽는 이름. git은 이 이름을 허락한다.
            TestRepos.git(UPSTREAM, "branch", "a&calc", "feature/coupon");

            AI = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            AI.createContext("/", x -> {
                String body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                ASKED.add(body);
                String next = ANSWERS.poll();
                if (next != null) {
                    lastAnswer = next;
                }
                ObjectNode reply = JSON.createObjectNode();
                reply.putArray("choices").addObject().putObject("message").put("content", lastAnswer);
                byte[] out = JSON.writeValueAsBytes(reply);
                x.getResponseHeaders().add("Content-Type", "application/json");
                x.sendResponseHeaders(200, out.length);
                x.getResponseBody().write(out);
                x.close();
            });
            AI.start();
            OUT = "http://127.0.0.1:" + AI.getAddress().getPort();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
    }

    @TestConfiguration
    static class Fake {
        @Bean
        @Primary
        FakeRunner fakeRunner() {
            return new FakeRunner();
        }

        @Bean
        @Primary
        AutoSetup.Trial fakeTrial() {
            return (p, branch) -> {
                TRIED.add(branch);
                AutoSetup.Trial.Result r = TRIALS.poll();
                return r != null ? r : new AutoSetup.Trial.Result(true, "결과: 연결이 동작합니다.");
            };
        }
    }

    @Autowired
    Environment env;
    @Autowired
    RepoImporter importer;
    @Autowired
    AiSettings settings;
    final HttpClient http = HttpClient.newHttpClient();
    static int seq;

    static final String ADAPTER = """
            {"schemaVersion": 1,
             "features": [{"name": "COUPON", "whenFile": "src/main/java/api/CouponController.java"},
                          {"name": "POINT", "whenFile": "src/main/java/api/PointController.java"}],
             "steps": [{"name": "order", "method": "POST", "path": "/api/orders", "forEach": "$orders",
                        "body": {"id": "$item.id", "price": "$item.price"}},
                       {"name": "coupon", "method": "POST", "path": "/api/orders/{item.id}/coupon", "forEach": "$orders",
                        "body": {"amount": "$item.coupon"}, "feature": "COUPON"},
                       {"name": "point", "method": "POST", "path": "/api/orders/{item.id}/point", "forEach": "$orders",
                        "body": {"amount": "$item.points"}, "feature": "POINT"}],
             "observe": [{"name": "orders", "path": "/api/orders"}],
             "inputSchema": {"type": "object", "required": ["orders"], "additionalProperties": false, "properties": {
               "orders": {"type": "array", "minItems": 1, "maxItems": 5, "items": {"type": "object",
                 "required": ["id", "price", "coupon", "points"], "additionalProperties": false, "properties": {
                   "id": {"type": "string", "pattern": "^O[0-9]{1,3}$"},
                   "price": {"type": "integer", "minimum": 0, "maximum": 1000000},
                   "coupon": {"type": "integer", "minimum": 0, "maximum": 1000000},
                   "points": {"type": "integer", "minimum": 0, "maximum": 1000000}}}}}},
             "exampleInput": {"caseId": "example", "domain": "custom",
               "values": {"orders": [{"id": "O1", "price": 10000, "coupon": 3000, "points": 2000}]}}}""";
    static final String RULE = """
            {"requirement": "결제 금액은 0원보다 작아질 수 없다", "basis": "쿠폰과 포인트가 같은 주문의 결제 금액을 줄인다",
             "rule": {"id": "PAYABLE_NOT_NEGATIVE", "title": "결제 금액은 음수가 될 수 없다", "type": "each",
                      "table": "orders", "subject": ["id"], "field": "payable", "op": ">=", "right": 0}}""";
    static final String BAD_RULE = """
            {"requirement": "없는 표를 보는 규칙", "rule": {"id": "NO_SUCH_TABLE", "title": "없는 표", "type": "unique",
                      "table": "payments", "by": ["id"]}}""";

    @BeforeEach
    void clean() {
        ANSWERS.clear();
        ASKED.clear();
        TRIALS.clear();
        TRIED.clear();
        settings.clear();
        importer.remote = url -> UPSTREAM.toString();
    }

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    JsonNode call(String method, String path, String body, boolean fromScreen, int expect) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path));
        if (body != null) {
            b.header("Content-Type", "application/json");
        }
        if (fromScreen) {
            b.header("Origin", base());
        }
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(expect, r.statusCode(), r.body());
        return r.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(r.body());
    }

    String imported() throws Exception {
        String name = "Shop-" + (++seq);
        JsonNode out = call("POST", "/api/projects/import", "{\"url\":\"https://github.com/acme/" + name + "\"}", true, 200);
        assertEquals("skeleton", out.path("adapter").asString(), out.toString());
        return out.path("id").asString();
    }

    void connect() {
        settings.save("compatible", OUT + "/v1", "test-model", KEY);
    }

    JsonNode waitEnd(String id) throws Exception {
        JsonNode s = null;
        for (int i = 0; i < 400; i++) {
            s = call("GET", "/api/projects/" + id + "/setup", null, false, 200);
            if (!"running".equals(s.path("status").asString())) {
                return s;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("끝나지 않음: " + s);
    }

    static String answer(String adapter, String... rules) {
        return "{\"adapter\": " + adapter + ", \"note\": \"쿠폰과 포인트를 같은 주문에 쓰는 상황을 골랐습니다\", \"rules\": [" + String.join(",", rules) + "]}";
    }

    JsonNode waitTrial(String id) throws Exception {
        JsonNode s = null;
        for (int i = 0; i < 400; i++) {
            s = call("GET", "/api/projects/" + id + "/trial", null, false, 200);
            if (!"running".equals(s.path("status").asString())) {
                return s;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("끝나지 않음: " + s);
    }

    @Test
    void AI_없이도_화면에서_쓴_연결_파일로_한_브랜치를_시험한다() throws Exception {
        String id = imported();
        assertEquals("idle", call("GET", "/api/projects/" + id + "/trial", null, false, 200).path("status").asString());
        // 뼈대 그대로면 시험하지 않는다
        assertEquals("ADAPTER_NOT_READY", call("POST", "/api/projects/" + id + "/trial", "{\"branch\":\"feature/coupon\"}", true, 409).path("error").asString());
        call("POST", "/api/projects/" + id + "/adapter", "{\"adapter\":" + ADAPTER + "}", true, 200);
        // 화면이 아닌 곳에서는 시험을 띄울 수 없고, 없는 브랜치는 받지 않는다
        call("POST", "/api/projects/" + id + "/trial", "{\"branch\":\"feature/coupon\"}", false, 403);
        assertEquals("UNKNOWN_BRANCH", call("POST", "/api/projects/" + id + "/trial", "{\"branch\":\"nope\"}", true, 400).path("error").asString());
        // 저장소에 있는 브랜치여도 이름에 명령으로 읽힐 글자가 있으면 실행기에 넘기지 않는다
        assertEquals("INVALID_BRANCH", call("POST", "/api/projects/" + id + "/trial", "{\"branch\":\"a&calc\"}", true, 400).path("error").asString());
        assertTrue(TRIED.isEmpty(), TRIED.toString());

        TRIALS.add(new AutoSetup.Trial.Result(false, "create: 500 Internal Server Error"));
        call("POST", "/api/projects/" + id + "/trial", "{\"branch\":\"feature/coupon\"}", true, 200);
        JsonNode failed = waitTrial(id);
        assertEquals("failed", failed.path("status").asString(), failed.toString());
        assertTrue(failed.path("output").asString().contains("500"), failed.toString());
        assertEquals("feature/coupon", failed.path("branch").asString());

        call("POST", "/api/projects/" + id + "/trial", "{\"branch\":\"feature/point\"}", true, 200);
        assertEquals("passed", waitTrial(id).path("status").asString());
        assertEquals(List.of("feature/coupon", "feature/point"), List.copyOf(TRIED));
        // AI는 한 번도 부르지 않았다
        assertTrue(ASKED.isEmpty());
    }

    @Test
    void 안내문에_넣은_예시는_형식_검사를_통과한다() throws Exception {
        JsonNode example = JSON.readTree(AutoSetup.EXAMPLE);
        var parsed = mergeguard.custom.Adapter.parse(example.path("adapter").toString());
        assertTrue(parsed.ok(), String.join(" / ", parsed.errors()));
        assertTrue(AutoSetup.SYSTEM.endsWith(AutoSetup.EXAMPLE));
        assertEquals("each", example.path("rules").path(0).path("rule").path("type").asString());
    }

    @Test
    void 연결한_AI로_초안을_쓰고_시험하고_실패하면_고치게_한_뒤_사람의_승인을_기다린다() throws Exception {
        String id = imported();
        assertEquals("idle", call("GET", "/api/projects/" + id + "/setup", null, false, 200).path("status").asString());
        // 화면이 누르기 전에 알려 주도록, AI를 부르는 최대 횟수가 상태에 들어 있다
        assertEquals(AutoSetup.MAX_CALLS, call("GET", "/api/projects/" + id + "/setup", null, false, 200).path("maxAiCalls").asInt());
        String ask = "{\"a\":\"feature/coupon\",\"b\":\"feature/point\"}";

        // AI를 연결하지 않았으면 시작하지 않는다. 화면이 아닌 곳에서 온 요청도 받지 않는다.
        assertEquals("AI_NOT_CONNECTED", call("POST", "/api/projects/" + id + "/setup", ask, true, 409).path("error").asString());
        connect();
        call("POST", "/api/projects/" + id + "/setup", ask, false, 403);
        call("POST", "/api/projects/" + id + "/setup", "{\"a\":\"feature/coupon\",\"b\":\"feature/coupon\"}", true, 400);
        assertEquals("INVALID_BRANCH", call("POST", "/api/projects/" + id + "/setup", "{\"a\":\"a&calc\",\"b\":\"feature/point\"}", true, 400).path("error").asString());
        assertTrue(ASKED.isEmpty(), "거절한 요청으로는 AI를 부르지 않는다");

        // 첫 답은 형식이 틀리고(예시 입력 없음), 둘째 답은 한 브랜치의 연결 시험에서 실패하고, 셋째 답이 통과한다.
        ANSWERS.add(answer(ADAPTER.replace("\"exampleInput\"", "\"x\""), RULE));
        ANSWERS.add(answer(ADAPTER, RULE));
        ANSWERS.add("설명을 조금 붙입니다.\n```json\n" + answer(ADAPTER, RULE, BAD_RULE) + "\n```");
        TRIALS.add(new AutoSetup.Trial.Result(true, "결과: 연결이 동작합니다."));
        TRIALS.add(new AutoSetup.Trial.Result(false, "요청   point POST /api/orders/O1/point → 404\n결과: 실패. 요청이 실패했습니다"));

        JsonNode started = call("POST", "/api/projects/" + id + "/setup", ask, true, 200);
        assertEquals("running", started.path("status").asString(), started.toString());
        JsonNode s = waitEnd(id);
        assertEquals("done", s.path("status").asString(), s.toString());
        assertTrue(s.path("trialPassed").asBoolean(), s.toString());
        assertEquals(3, s.path("aiCalls").asInt());
        assertEquals(List.of("feature/coupon", "feature/point", "feature/coupon", "feature/point"), TRIED);
        assertEquals(2, s.path("trials").size(), "마지막 시험 결과만 남긴다");
        assertFalse(s.toString().contains(KEY));

        // AI에게 보낸 것: 두 브랜치가 더한 파일, 컨트롤러와 그것이 부르는 클래스. 이어지지 않는 파일과 설정의 비밀 값은 보내지 않는다.
        assertEquals(3, ASKED.size());
        String first = ASKED.get(0);
        assertTrue(first.contains("CouponController") && first.contains("PointController") && first.contains("OrderController"), first);
        assertTrue(first.contains("int payable"), "컨트롤러가 부르는 Order를 함께 보낸다");
        assertTrue(first.contains("new in A") && first.contains("src/main/java/api/CouponController.java"));
        assertFalse(first.contains("nothingToSeeHere"), "이어지지 않는 파일은 보내지 않는다");
        assertTrue(first.contains("jdbc:h2:mem:shop"), "설정은 보내되");
        assertFalse(first.contains("hunter2-do-not-send") || first.contains("abc123-do-not-send"), "비밀 값은 가린다");
        assertTrue(ASKED.get(1).contains("format check rejected") && ASKED.get(1).contains("exampleInput"), ASKED.get(1));
        assertTrue(ASKED.get(2).contains("connection trial failed") && ASKED.get(2).contains("/api/orders/O1/point"), ASKED.get(2));

        // 초안은 AI 초안으로 남고, 사람이 승인하기 전에는 점검에 쓰이지 않는다.
        JsonNode detail = call("GET", "/api/projects/" + id, null, false, 200);
        assertEquals("ai-draft", detail.path("adapterState").path("source").asString(), detail.toString());
        assertEquals("compatible", detail.path("adapterState").path("draftedBy").path("tool").asString());
        assertEquals("test-model", detail.path("adapterState").path("draftedBy").path("model").asString());
        boolean adapterOk = true;
        for (JsonNode c : detail.path("checks")) {
            if (c.path("name").asString().equals("adapter")) {
                adapterOk = c.path("ok").asBoolean();
            }
        }
        assertFalse(adapterOk, "승인 전에는 준비가 끝난 것으로 보지 않는다");

        // 규칙은 후보로만 들어간다. 연결 파일과 맞지 않는 규칙은 이유와 함께 거절된다.
        JsonNode rules = call("GET", "/api/projects/" + id + "/rules", null, false, 200).path("rules");
        assertEquals(1, rules.size(), rules.toString());
        assertEquals("pending", rules.get(0).path("decision").path("status").asString());
        assertTrue(rules.get(0).path("draftedBy").path("inferred").asBoolean(), "AI가 코드를 읽고 낸 후보라고 표시한다");
        assertEquals("pending", s.path("rules").get(0).path("status").asString());
        assertEquals("refused", s.path("rules").get(1).path("status").asString(), s.toString());

        // 사람이 승인한 뒤에는 다시 맡겨도 덮어쓰지 않는다.
        call("POST", "/api/projects/" + id + "/adapter/decision", "{\"decision\":\"adopted\"}", true, 200);
        assertEquals("ADAPTER_EXISTS", call("POST", "/api/projects/" + id + "/setup", ask, true, 409).path("error").asString());
    }

    @Test
    void 가린_값은_요청_본문에서만_되돌리고_다시_보낼_때도_가린다() throws Exception {
        // 소스에 시험용 계정이 적힌 저장소. 값은 일부러 짧고 흔한 낱말이다
        Path seed = UPSTREAM.resolve("src/main/java/api/SeedController.java");
        TestRepos.git(UPSTREAM, "switch", "-q", "-c", "feature/seed", "feature/coupon");
        Files.writeString(seed, "package api;\n@RestController\nclass SeedController {\n    String password = \"changeme\";\n}\n");
        TestRepos.git(UPSTREAM, "add", ".");
        TestRepos.git(UPSTREAM, "commit", "-q", "-m", "seed");
        TestRepos.git(UPSTREAM, "switch", "-q", "main");
        try {
            String id = imported();
            connect();
            String withPin = ADAPTER.replace("\"id\": \"$item.id\", \"price\"", "\"id\": \"$item.id\", \"pin\": \"[MASKED-1]\", \"price\"");
            String prose = RULE.replace("\"basis\": \"", "\"basis\": \"[MASKED-1] ").replace("\"requirement\": \"", "\"requirement\": \"[MASKED-1] ").replace("\"title\": \"", "\"title\": \"[MASKED-1] ");
            String secretRule = RULE.replace("PAYABLE_NOT_NEGATIVE", "SAME_AS_SECRET").replace("\"right\": 0", "\"right\": \"[MASKED-1]\"");
            // 첫 답은 설정 파일에만 있는 값([MASKED-2])을 쓴다. 되돌리지 않고 돌려보낸다
            ANSWERS.add(answer(withPin.replace("[MASKED-1]", "[MASKED-2]"), RULE));
            ANSWERS.add(answer(withPin, prose, secretRule).replaceFirst("\"note\": ?\"", "\"note\":\"uses [MASKED-1] "));
            TRIALS.add(new AutoSetup.Trial.Result(false, "결과: 실패\npassword=log-secret-77\npin changeme 거절 hunter2-do-not-send"));
            call("POST", "/api/projects/" + id + "/setup", "{\"a\":\"feature/seed\",\"b\":\"feature/point\"}", true, 200);
            JsonNode s = waitEnd(id);
            assertEquals("done", s.path("status").asString(), s.toString());
            assertEquals(3, ASKED.size());
            assertTrue(ASKED.get(0).contains("[MASKED-1]") && ASKED.get(0).contains("Values that look like passwords"), ASKED.get(0));
            assertTrue(ASKED.get(1).contains("cannot be put back"), ASKED.get(1));
            assertTrue(ASKED.get(2).contains("connection trial failed") && ASKED.get(2).contains("previous_adapter") && ASKED.get(2).contains("pin [MASKED-1]"), ASKED.get(2));
            for (String sent : ASKED) {
                assertFalse(sent.contains("changeme") || sent.contains("hunter2-do-not-send") || sent.contains("log-secret-77") || sent.contains("abc123-do-not-send"), sent);
            }
            String adapter = call("GET", "/api/projects/" + id + "/adapter", null, false, 200).path("text").asString();
            assertTrue(adapter.contains("changeme") && !adapter.contains("MASKED") && !adapter.contains("hunter2"), adapter);
            // 메모, 요구사항, 제목, 근거에는 표시가 남는다. 저장한 파일 어디에도 설정의 비밀 값이 없다
            int kept = 0;
            try (var w = Files.walk(TMP.resolve("projects").resolve(id))) {
                for (Path f : w.filter(Files::isRegularFile).filter(f -> f.getFileName().toString().matches("(project|rules|adapter)\\.json")).toList()) {
                    String x = Files.readString(f);
                    assertFalse(x.contains("hunter2") || !f.endsWith("adapter.json") && x.contains("changeme"), f + "\n" + x);
                    kept += x.contains("[MASKED-1]") ? 1 : 0;
                }
            }
            assertEquals(2, kept, "project.json의 메모와 rules.json의 글");
            assertEquals("refused", s.path("rules").get(1).path("status").asString(), s.toString());
        } finally {
            TestRepos.git(UPSTREAM, "branch", "-q", "-D", "feature/seed");
        }
    }

    @Test
    void 사용자가_적은_요구사항은_그대로_첫_규칙이_되고_AI가_끝내_못_쓰면_실패로_남는다() throws Exception {
        String id = imported();
        connect();
        ANSWERS.add(answer(ADAPTER, RULE));
        String ask = "{\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"requirement\":\"쿠폰과 포인트를 함께 써도 결제 금액은 음수가 되면 안 된다\"}";
        call("POST", "/api/projects/" + id + "/setup", ask, true, 200);
        JsonNode s = waitEnd(id);
        assertEquals("done", s.path("status").asString(), s.toString());
        assertEquals(1, s.path("aiCalls").asInt());
        assertTrue(ASKED.get(0).contains("쿠폰과 포인트를 함께 써도 결제 금액은 음수가 되면 안 된다"));
        JsonNode rule = call("GET", "/api/projects/" + id + "/rules", null, false, 200).path("rules").get(0);
        assertEquals("쿠폰과 포인트를 함께 써도 결제 금액은 음수가 되면 안 된다", rule.path("requirement").asString());
        assertFalse(rule.path("draftedBy").path("inferred").asBoolean(false), "사람이 말한 요구사항은 AI의 추측으로 표시하지 않는다");

        // 연결 시험이 끝까지 실패하면 초안은 남기되 통과하지 못했다고 알린다.
        String other = imported();
        ANSWERS.add(answer(ADAPTER));
        for (int i = 0; i < 2 * AutoSetup.MAX_CALLS; i++) {
            TRIALS.add(new AutoSetup.Trial.Result(false, "결과: 실패. 앱이 켜지지 못했습니다"));
        }
        ASKED.clear();
        call("POST", "/api/projects/" + other + "/setup", ask, true, 200);
        s = waitEnd(other);
        assertEquals("done", s.path("status").asString(), s.toString());
        assertFalse(s.path("trialPassed").asBoolean(), s.toString());
        assertEquals(AutoSetup.MAX_CALLS, ASKED.size(), "정한 횟수까지만 AI를 부른다");

        // 형식에 맞는 초안을 끝내 못 받으면 실패로 남고 뼈대는 그대로다.
        // 첫 답은 길이 끝에서 끊긴 JSON이다. 거기서 끝내지 않고 온전한 답을 다시 달라고 한다.
        String third = imported();
        ANSWERS.add("{\"adapter\": {\"schemaVersion\"");
        ANSWERS.add("{\"adapter\": {\"schemaVersion\": 1}}");
        ASKED.clear();
        call("POST", "/api/projects/" + third + "/setup", ask, true, 200);
        s = waitEnd(third);
        assertEquals("failed", s.path("status").asString(), s.toString());
        assertEquals("AI_FAILED", s.path("error").path("code").asString());
        assertTrue(s.path("error").path("message").asString().contains("형식에 맞는 연결 파일을 쓰지 못했습니다"), s.toString());
        assertEquals(AutoSetup.MAX_CALLS, ASKED.size(), "끊긴 답 뒤에도 정한 횟수까지 다시 묻는다");
        assertTrue(ASKED.get(1).contains("not one complete JSON object"), ASKED.get(1));
        assertEquals("skeleton", call("GET", "/api/projects/" + third, null, false, 200).path("adapterState").path("source").asString());
    }

    @Test
    void 이_PC의_모델이면_서버가_소스에서_초안과_규칙_후보를_만들고_안_되면_모델에게_맡긴다() throws Exception {
        String id = imported();
        settings.save("local", OUT + "/v1", "small-model", null);
        String ask = "{\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"requirement\":\"결제 금액은 음수가 되면 안 된다\"}";
        String seen = "  관측   orders 1행\n         {\"id\":\"O1\",\"price\":10000,\"payable\":4000}\n결과: 연결이 동작합니다.";
        TRIALS.add(new AutoSetup.Trial.Result(true, seen));
        TRIALS.add(new AutoSetup.Trial.Result(true, seen));
        call("POST", "/api/projects/" + id + "/setup", ask, true, 200);
        JsonNode s = waitEnd(id);
        assertEquals("done", s.path("status").asString(), s.toString());
        assertTrue(s.path("trialPassed").asBoolean(), s.toString());
        assertEquals(List.of("feature/coupon", "feature/point"), TRIED);
        assertTrue(ASKED.isEmpty(), "모델을 부르지 않는다");
        assertFalse(s.has("filesSent"), "보내지 않은 소스를 보냈다고 하지 않는다");
        JsonNode rules = call("GET", "/api/projects/" + id + "/rules", null, false, 200).path("rules");
        assertEquals(3, rules.size(), rules.toString());
        for (JsonNode r : rules) {
            assertEquals("pending", r.path("decision").path("status").asString(), "승인은 사람이 한다");
            assertEquals("source", r.path("draftedBy").path("tool").asString());
            assertFalse(r.path("requirement").asString().equals("결제 금액은 음수가 되면 안 된다"), "뜻이 같은지 모르는 규칙에 사람의 문장을 붙이지 않는다");
        }
        assertTrue(s.path("log").toString().contains("결제 금액은 음수가 되면 안 된다"), "적어 준 문장으로 고르라고 알린다");
        JsonNode state = call("GET", "/api/projects/" + id, null, false, 200).path("adapterState");
        assertEquals("ai-draft", state.path("source").asString(), "사람이 승인하기 전에는 점검에 쓰이지 않는다");
        assertEquals("source", state.path("draftedBy").path("tool").asString(), "AI가 썼다고 표시하지 않는다");

        // 만든 초안이 시험에서 떨어지면 그 초안과 출력을 모델에게 넘겨 고치게 한다
        String third = imported();
        ASKED.clear();
        TRIALS.add(new AutoSetup.Trial.Result(false, "요청   create order POST /api/orders → 401\n결과: 실패"));
        TRIALS.add(new AutoSetup.Trial.Result(false, "결과: 실패"));
        ANSWERS.add(answer(ADAPTER, RULE));
        call("POST", "/api/projects/" + third + "/setup", ask, true, 200);
        s = waitEnd(third);
        assertEquals("done", s.path("status").asString(), s.toString());
        assertTrue(ASKED.get(0).contains("previous_adapter") && ASKED.get(0).contains("401"), ASKED.get(0));
        assertEquals("local", call("GET", "/api/projects/" + third, null, false, 200).path("adapterState").path("draftedBy").path("tool").asString());
    }
}
