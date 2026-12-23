package mergeguard.server;

import static org.junit.jupiter.api.Assertions.*;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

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
 * AI 연결과 GitHub 로그인. 바깥 서비스(OpenRouter, Anthropic, OpenAI 호환, GitHub)는 모두 이 테스트가 띄운 가짜 서버다.
 * 실제 서비스나 유료 API는 부르지 않는다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConnectTest {
    static final Path TMP;
    static final HttpServer OUTSIDE;
    static final String OUT;
    static final String KEY = "sk-test-not-a-real-key-0123456789";
    /** 가짜 서버가 받은 요청: 경로, 헤더 몇 개, 본문. */
    record Seen(String path, String auth, String apiKey, String body) {
    }

    static final List<Seen> SEEN = new CopyOnWriteArrayList<>();
    /** 경로 끝 → {상태, 본문}. 테스트마다 채운다. */
    static final Map<String, Object[]> REPLY = new ConcurrentHashMap<>();
    /** 경로 끝 → 한 번만 돌려줄 답. 쓰고 나면 REPLY의 답으로 돌아간다. */
    static final Map<String, Object[]> ONCE = new ConcurrentHashMap<>();
    /** 있으면 모델 받기 요청의 답을 이것이 풀릴 때까지 붙잡는다. */
    static volatile java.util.concurrent.CountDownLatch holdPull;
    /** 있으면 GitHub 계정 이름 요청(/user)의 답을 이것이 풀릴 때까지 붙잡는다. */
    static volatile java.util.concurrent.CountDownLatch holdUser;
    static final AtomicInteger TOKEN_CALLS = new AtomicInteger();
    static volatile boolean DENY;

    static {
        try {
            TMP = Files.createTempDirectory("mg-connect-test");
            OUTSIDE = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            OUTSIDE.createContext("/", ConnectTest::serve);
            OUTSIDE.start();
            OUT = "http://127.0.0.1:" + OUTSIDE.getAddress().getPort();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    static void serve(HttpExchange x) throws java.io.IOException {
        String path = x.getRequestURI().getPath();
        String body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        SEEN.add(new Seen(path, x.getRequestHeaders().getFirst("Authorization"), x.getRequestHeaders().getFirst("X-Api-Key"), body));
        Object[] r = null;
        if (path.equals("/login/oauth/access_token")) {
            // 첫 번째는 아직 허락 전, 그다음은 토큰. refresh 요청에는 새 토큰.
            int n = TOKEN_CALLS.incrementAndGet();
            r = DENY ? new Object[] { 200, "{\"error\":\"access_denied\"}" } : body.contains("grant_type=refresh_token")
                    ? new Object[] { 200, "{\"access_token\":\"ghu_second\",\"refresh_token\":\"ghr_second\",\"expires_in\":28800}" }
                    : n == 1 ? new Object[] { 200, "{\"error\":\"authorization_pending\"}" }
                            : new Object[] { 200, "{\"access_token\":\"ghu_first\",\"refresh_token\":\"ghr_first\",\"expires_in\":1}" };
        }
        java.util.concurrent.CountDownLatch hold = holdPull;
        if (hold != null && path.endsWith("/api/pull")) {
            try {
                hold.await(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        java.util.concurrent.CountDownLatch user = holdUser;
        if (user != null && path.equals("/user")) {
            try {
                user.await(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        for (String k : ONCE.keySet()) {
            if (r == null && path.endsWith(k)) {
                r = ONCE.remove(k);
            }
        }
        for (Map.Entry<String, Object[]> e : REPLY.entrySet()) {
            if (r == null && path.endsWith(e.getKey())) {
                r = e.getValue();
            }
        }
        if (r == null) {
            r = new Object[] { 404, "{}" };
        }
        byte[] out = ((String) r[1]).getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders((Integer) r[0], out.length);
        x.getResponseBody().write(out);
        x.close();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
        r.add("mergeguard.schema", () -> RunApiTest.EXAMPLES.resolve("input.schema.json").toString());
        r.add("mergeguard.openrouter-url", () -> OUT);
        r.add("mergeguard.ollama-url", () -> OUT + "/ollama");
        r.add("mergeguard.anthropic-base-url", () -> OUT);
        r.add("mergeguard.github-web", () -> OUT);
        r.add("mergeguard.github-api", () -> OUT);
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
    static int seq;
    @Autowired
    Environment env;
    @Autowired
    GitHubLogin github;
    @Autowired
    AiSettings settings;
    @Autowired
    LocalModel localModel;
    final HttpClient http = HttpClient.newHttpClient();

    record Res(int status, String body, JsonNode json, String location) {
    }

    @BeforeEach
    void clean() {
        SEEN.clear();
        REPLY.clear();
        ONCE.clear();
        holdPull = null;
        holdUser = null;
        TOKEN_CALLS.set(0);
        DENY = false;
        settings.clear();
        // 이 테스트는 모델을 실제로 받지 않는다. 테스트를 돌리는 PC의 남은 공간에 따라 결과가 바뀌지 않게 넉넉하다고 둔다
        localModel.freeSpace = dir -> Long.MAX_VALUE;
        github.logout();
        github.intervalScaleMs = 20;
    }

    // ------------------------------------------------------------ AI 연결

    @Test
    void 키를_붙여_넣어_연결하면_키는_이_PC의_파일에만_남고_응답에는_나오지_않는다() throws Exception {
        assertFalse(send("GET", "/api/ai", null).json.path("connected").asBoolean());
        assertTrue(send("GET", "/api/ai", null).json.path("providers").size() >= 5, "고를 수 있는 서비스 목록");
        assertError(send("POST", "/api/ai/test", ""), 409, "AI_NOT_CONNECTED");

        Res r = send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1/\",\"model\":\"test-model\",\"apiKey\":\"" + KEY + "\"}");
        assertEquals(200, r.status, r.body);
        assertTrue(r.json.path("connected").asBoolean());
        assertTrue(r.json.path("keySet").asBoolean());
        assertEquals(OUT + "/v1", r.json.path("baseUrl").asString());
        assertFalse(r.body.contains(KEY), "응답에 키가 없어야 한다");
        assertFalse(send("GET", "/api/ai", null).body.contains(KEY));

        Path file = TMP.resolve("data/ai.json");
        assertTrue(Files.readString(file).contains(KEY));
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)), "소유자만 읽고 쓴다");

        REPLY.put("/chat/completions", new Object[] { 200, "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"ok\"}}]}" });
        Res t = send("POST", "/api/ai/test", "");
        assertEquals(200, t.status, t.body);
        Seen s = SEEN.get(SEEN.size() - 1);
        assertEquals("/v1/chat/completions", s.path());
        assertEquals("Bearer " + KEY, s.auth());
        assertTrue(s.body().contains("\"model\":\"test-model\""), s.body());

        // 모델만 바꾸면 있던 키를 그대로 쓴다.
        Res m = send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"other\"}");
        assertEquals("other", m.json.path("model").asString(), m.body);
        assertTrue(m.json.path("keySet").asBoolean());

        // 주소를 바꾸면서 키를 비우면 저장된 키를 새 주소로 보내지 않는다.
        Res moved = send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/elsewhere/v1\",\"model\":\"other\"}");
        assertEquals(200, moved.status, moved.body);
        assertFalse(moved.json.path("keySet").asBoolean(), "주소가 바뀌면 키를 다시 받아야 한다");
        assertFalse(Files.readString(file).contains(KEY));
        send("POST", "/api/ai/test", "");
        Seen other = SEEN.get(SEEN.size() - 1);
        assertEquals("/elsewhere/v1/chat/completions", other.path());
        assertTrue(other.auth() == null || !other.auth().contains(KEY), "저장돼 있던 키가 새 주소로 나가면 안 된다");
        // 서비스를 바꿀 때도 마찬가지다.
        send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"m\",\"apiKey\":\"" + KEY + "\"}");
        Res local = send("PUT", "/api/ai", "{\"provider\":\"local\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"m\"}");
        assertEquals(200, local.status, local.body);
        assertFalse(local.json.path("keySet").asBoolean());
        // "이 PC의 모델"은 이 PC 안의 주소만 받는다.
        assertError(send("PUT", "/api/ai", "{\"provider\":\"local\",\"baseUrl\":\"https://example.com/v1\",\"model\":\"m\"}"), 400, "INVALID_REQUEST");

        assertFalse(send("DELETE", "/api/ai", null).json.path("connected").asBoolean());
        assertFalse(Files.exists(file));
    }

    @Test
    void 바깥_이름으로_연_요청과_화면이_아닌_곳의_연결_요청은_받지_않는다() throws Exception {
        // Host가 이 PC의 이름이 아니면 읽기도 받지 않는다(DNS 리바인딩).
        assertTrue(raw("GET /api/ai HTTP/1.1\r\nHost: evil.example:" + port() + "\r\nConnection: close\r\n\r\n").startsWith("HTTP/1.1 403"));
        assertTrue(raw("GET /api/ai HTTP/1.1\r\nHost: localhost:" + port() + "\r\nConnection: close\r\n\r\n").startsWith("HTTP/1.1 200"));
        // Origin 없이(스크립트, 다른 프로그램) 키와 토큰을 다루는 요청은 거절한다.
        for (String[] c : new String[][] { { "PUT", "/api/ai" }, { "DELETE", "/api/ai" }, { "POST", "/api/ai/test" }, { "POST", "/api/ai/openrouter/login" },
                { "POST", "/api/github/login" }, { "DELETE", "/api/github" } }) {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + c[1])).header("Content-Type", "application/json");
            b.method(c[0], HttpRequest.BodyPublishers.ofString("{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"m\"}"));
            HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(403, r.statusCode(), c[0] + " " + c[1] + " " + r.body());
        }
        HttpResponse<String> a = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/analyses")).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"projectId\":\"x\",\"a\":\"a\",\"b\":\"b\",\"engine\":\"connected\"}")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, a.statusCode(), a.body());
        assertFalse(send("GET", "/api/ai", null).json.path("connected").asBoolean());
    }

    int port() {
        return Integer.parseInt(env.getProperty("local.server.port"));
    }

    String raw(String request) throws Exception {
        try (java.net.Socket so = new java.net.Socket("127.0.0.1", port())) {
            so.getOutputStream().write(request.getBytes(StandardCharsets.UTF_8));
            so.getOutputStream().flush();
            return new String(so.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void 연결_설정은_이_서버의_화면에서_온_요청만_받고_키를_평문_주소로_보내지_않는다() throws Exception {
        String body = "{\"provider\":\"openai\",\"model\":\"m\",\"apiKey\":\"" + KEY + "\"}";
        HttpResponse<String> evil = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/ai")).header("Content-Type", "application/json")
                .header("Origin", "https://evil.example").PUT(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, evil.statusCode(), evil.body());
        assertFalse(send("GET", "/api/ai", null).json.path("connected").asBoolean());

        assertError(send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"http://example.com/v1\",\"model\":\"m\",\"apiKey\":\"" + KEY + "\"}"), 400, "INVALID_REQUEST");
        assertError(send("PUT", "/api/ai", "{\"provider\":\"openai\",\"model\":\"m\"}"), 400, "INVALID_REQUEST");
        assertError(send("PUT", "/api/ai", "{\"provider\":\"nope\",\"model\":\"m\",\"apiKey\":\"k\"}"), 400, "INVALID_REQUEST");
        assertError(send("PUT", "/api/ai", "{\"provider\":\"gemini\",\"apiKey\":\"" + KEY + "\"}"), 400, "INVALID_REQUEST");
        // OpenAI는 모델을 비우면 가장 싼 기본 모델을 쓴다
        assertEquals("gpt-5-nano", send("PUT", "/api/ai", "{\"provider\":\"openai\",\"apiKey\":\"" + KEY + "\"}").json.path("model").asString());
        // 정해진 서비스는 주소를 바꿔 보내도 그 서비스의 주소로만 간다.
        Res r = send("PUT", "/api/ai", "{\"provider\":\"openai\",\"baseUrl\":\"https://evil.example/v1\",\"model\":\"m\",\"apiKey\":\"" + KEY + "\"}");
        assertEquals("https://api.openai.com/v1", r.json.path("baseUrl").asString(), r.body);
    }

    @Test
    void Anthropic_키로_연결하면_Messages_API로_부른다() throws Exception {
        Res r = send("PUT", "/api/ai", "{\"provider\":\"anthropic\",\"apiKey\":\"" + KEY + "\"}");
        assertEquals(200, r.status, r.body);
        assertEquals("claude-opus-5-5", r.json.path("model").asString(), "모델을 안 적으면 기본 모델");
        REPLY.put("/v1/messages", new Object[] { 200, "{\"id\":\"msg_1\",\"type\":\"message\",\"role\":\"assistant\",\"model\":\"claude-opus-5-5\","
                + "\"content\":[{\"type\":\"text\",\"text\":\"ok\"}],\"stop_reason\":\"end_turn\",\"stop_sequence\":null,"
                + "\"usage\":{\"input_tokens\":3,\"output_tokens\":1}}" });
        Res t = send("POST", "/api/ai/test", "");
        assertEquals(200, t.status, t.body);
        Seen s = SEEN.get(SEEN.size() - 1);
        assertEquals("/v1/messages", s.path());
        assertEquals(KEY, s.apiKey(), "사용자의 키를 x-api-key로 보낸다");
        assertTrue(s.body().contains("claude-opus-5-5"), s.body());
    }

    @Test
    void OpenRouter_로그인은_PKCE로_코드를_키와_바꿔_저장한다() throws Exception {
        Res start = send("POST", "/api/ai/openrouter/login", "");
        assertEquals(200, start.status, start.body);
        String url = start.json.path("url").asString();
        assertTrue(url.startsWith(OUT + "/auth?"), url);
        Map<String, String> q = query(url);
        assertEquals("S256", q.get("code_challenge_method"));
        assertEquals("http://localhost:" + env.getProperty("local.server.port") + "/api/ai/openrouter/callback", q.get("callback_url"));

        // state가 다르면 받지 않는다(다른 사람의 코드를 끼워 넣는 것을 막는다). 한 번 쓴 로그인은 다시 못 쓴다.
        assertEquals("/#/settings?ai=failed", send("GET", "/api/ai/openrouter/callback?code=abc&state=wrong", null).location);
        assertEquals("/#/settings?ai=failed", send("GET", "/api/ai/openrouter/callback?code=abc&state=" + q.get("state"), null).location);

        q = query(send("POST", "/api/ai/openrouter/login", "").json.path("url").asString());
        REPLY.put("/api/v1/auth/keys", new Object[] { 200, "{\"key\":\"" + KEY + "\"}" });
        Res back = send("GET", "/api/ai/openrouter/callback?code=abc&state=" + q.get("state"), null);
        assertEquals(302, back.status);
        assertEquals("/#/settings?ai=connected", back.location);
        JsonNode sent = JSON.readTree(SEEN.get(SEEN.size() - 1).body());
        assertEquals("abc", sent.path("code").asString());
        String challenge = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(sent.path("code_verifier").asString().getBytes(StandardCharsets.US_ASCII)));
        assertEquals(q.get("code_challenge"), challenge, "보낸 verifier가 처음 보낸 challenge와 맞아야 한다");

        Res ai = send("GET", "/api/ai", null);
        assertEquals("openrouter", ai.json.path("provider").asString(), ai.body);
        assertTrue(ai.json.path("keySet").asBoolean());
        assertFalse(ai.body.contains(KEY));
    }

    // ------------------------------------------------------------ 연결한 AI로 시험 입력 만들기

    @Test
    void 연결한_AI가_만든_입력을_검사해_제안으로_붙인다() throws Exception {
        String project = register();
        String body = "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"engine\":\"connected\",\"k\":3}";
        assertError(send("POST", "/api/analyses", body), 409, "AI_NOT_CONNECTED");

        send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"test-model\",\"apiKey\":\"" + KEY + "\"}");
        String answer = "여기 있습니다.\n```json\n{\"summary\":\"쿠폰과 포인트를 한 주문에 함께 쓰면 결제 금액이 음수가 될 수 있습니다.\",\"inputs\":["
                + "{\"title\":\"쿠폰과 포인트 합이 가격을 넘는 주문\",\"reason\":\"각각은 가격 이하지만 합치면 넘습니다.\",\"values\":{\"orders\":[{\"id\":\"O1\",\"price\":5000,\"coupon\":3000,\"points\":3000}]}},"
                + "{\"title\":\"형식이 틀린 입력\",\"reason\":\"필드가 빠졌습니다.\",\"values\":{\"orders\":[{\"id\":\"O1\",\"price\":5000}]}}]}\n```";
        REPLY.put("/chat/completions", new Object[] { 200, JSON.writeValueAsString(Map.of("choices", List.of(Map.of("message", Map.of("role", "assistant", "content", answer))))) });
        Res r = send("POST", "/api/analyses", body);
        assertEquals(202, r.status, r.body);
        assertEquals("compatible", r.json.path("engine").path("tool").asString());
        JsonNode a = waitDone(r.json.path("id").asString());
        assertEquals("done", a.path("status").asString(), a.toString());
        assertTrue(a.path("ai").path("summary").asString().contains("쿠폰"));
        assertEquals(2, a.path("proposals").size(), a.toString());
        JsonNode good = a.path("proposals").get(0);
        assertEquals("valid", good.path("check").path("status").asString(), good.toString());
        assertEquals("pending", good.path("decision").path("status").asString(), "실행할지는 사람이 정한다");
        assertEquals("test-model", good.path("engine").path("model").asString());
        assertEquals(3000, good.path("input").path("values").path("orders").get(0).path("points").asInt());
        assertEquals("invalid", a.path("proposals").get(1).path("check").path("status").asString(), "틀린 입력은 이유와 함께 남고 실행되지 않는다");

        Seen s = SEEN.get(SEEN.size() - 1);
        assertTrue(s.body().contains("Propose 3 test inputs"), s.body());
        assertTrue(s.body().contains("input_schema") && s.body().contains("coupon"), "입력 형식을 보낸다");
        assertTrue(s.body().contains("diff branch="), "두 브랜치의 변경을 보낸다");
        assertFalse(a.toString().contains(KEY));
    }

    @Test
    void 시험_입력을_만들_때_보내는_변경에서_비밀_값을_가린다() throws Exception {
        String project = register();
        Path repo = TMP.resolve(project);
        TestRepos.git(repo, "switch", "-q", "feature/point");
        java.nio.file.Files.writeString(repo.resolve("src/main/java/Key.java"), "class Key {\n    String apiKey = \"hunter2-do-not-send\";\n    int limit = 7300;\n}\n");
        java.nio.file.Files.writeString(repo.resolve("app.yml"), "db:\n  password: abc123-do-not-send\n");
        TestRepos.git(repo, "add", ".");
        TestRepos.git(repo, "commit", "-q", "-m", "key");
        TestRepos.git(repo, "switch", "-q", "main");
        send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"test-model\",\"apiKey\":\"" + KEY + "\"}");
        REPLY.put("/chat/completions", new Object[] { 200, JSON.writeValueAsString(Map.of("choices", List.of(Map.of("message", Map.of("role", "assistant", "content",
                "{\"summary\":\"s\",\"inputs\":[{\"title\":\"t\",\"reason\":\"r\",\"values\":{\"orders\":[{\"id\":\"O1\",\"price\":5000,\"coupon\":3000,\"points\":3000}]}}]}"))))) });
        Res r = send("POST", "/api/analyses", "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"engine\":\"connected\",\"k\":1}");
        assertEquals("done", waitDone(r.json.path("id").asString()).path("status").asString(), r.body);
        String sent = SEEN.get(SEEN.size() - 1).body();
        assertFalse(sent.contains("do-not-send"), sent);
        assertTrue(sent.contains("[MASKED-1]") && sent.contains("[MASKED-2]") && sent.contains("int limit = 7300;"), sent);
    }

    // ------------------------------------------------------------ 이 PC의 무료 모델

    @Test
    void 이_PC의_모델은_켜져_있을_때만_받고_받은_뒤_연결된다() throws Exception {
        // Ollama가 없으면(닿지 않으면) 받지 않고 알려 준다.
        assertEquals("not_running", send("GET", "/api/ai/local", null).json.path("state").asString());
        assertError(send("POST", "/api/ai/local/setup", ""), 409, "LOCAL_MODEL_NOT_RUNNING");
        assertFalse(send("GET", "/api/ai", null).json.path("connected").asBoolean());

        // 켜져 있지만 모델이 없다. 화면에서 누르면 받는다.
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[{\"name\":\"other:latest\",\"model\":\"other:latest\"}]}" });
        Res before = send("GET", "/api/ai/local", null);
        assertEquals("no_model", before.json.path("state").asString(), before.body);
        assertEquals("qwen2.5-coder:1.5b", before.json.path("model").asString());
        HttpResponse<String> script = http.send(HttpRequest.newBuilder(URI.create(base() + "/api/ai/local/setup")).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, script.statusCode(), "화면이 아닌 곳에서는 내려받기를 시작하지 못한다");
        assertTrue(SEEN.stream().noneMatch(x -> x.path().endsWith("/api/pull")));

        REPLY.put("/ollama/api/pull", new Object[] { 200, "{\"status\":\"pulling manifest\"}\n{\"status\":\"pulling abc\",\"total\":1000,\"completed\":400}\n"
                + "{\"status\":\"verifying sha256 digest\"}\n{\"status\":\"success\"}\n" });
        assertEquals(200, send("POST", "/api/ai/local/setup", "").status);
        JsonNode ai = null;
        for (int i = 0; i < 100; i++) {
            ai = send("GET", "/api/ai", null).json;
            if (ai.path("connected").asBoolean()) {
                break;
            }
            Thread.sleep(50);
        }
        assertTrue(ai.path("connected").asBoolean(), ai.toString());
        assertEquals("local", ai.path("provider").asString());
        assertEquals("qwen2.5-coder:1.5b", ai.path("model").asString());
        assertEquals(OUT + "/ollama/v1", ai.path("baseUrl").asString());
        assertFalse(ai.path("keySet").asBoolean());
        Seen pull = SEEN.stream().filter(x -> x.path().equals("/ollama/api/pull")).findFirst().orElseThrow();
        assertTrue(pull.body().contains("\"model\":\"qwen2.5-coder:1.5b\""), pull.body());

        // 시험 상황을 맡길 때는 답을 JSON으로 달라고 적어 보낸다(작은 모델이 형식을 지키게).
        String project = register();
        REPLY.put("/chat/completions", new Object[] { 200, JSON.writeValueAsString(Map.of("choices", List.of(Map.of("message", Map.of("role", "assistant", "content",
                "{\"summary\":\"요약\",\"inputs\":[]}"))))) });
        Res r = send("POST", "/api/analyses", "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"engine\":\"connected\"}");
        assertEquals(202, r.status, r.body);
        waitDone(r.json.path("id").asString());
        Seen chat = SEEN.stream().filter(x -> x.path().equals("/ollama/v1/chat/completions")).findFirst().orElseThrow();
        assertTrue(chat.body().contains("\"response_format\":{\"type\":\"json_object\"}"), chat.body());
        assertTrue(chat.auth() == null, "이 PC의 모델에는 키를 보내지 않는다");
    }

    @Test
    void 더_큰_무료_모델을_골라_받을_수_있고_목록에_없는_모델은_받지_않는다() throws Exception {
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[]}" });
        JsonNode before = send("GET", "/api/ai/local", null).json;
        assertEquals("qwen2.5-coder:1.5b", before.path("model").asString());
        JsonNode choices = before.path("choices");
        assertEquals(2, choices.size(), before.toString());
        assertTrue(choices.get(0).path("standard").asBoolean());
        assertFalse(choices.get(0).path("slow").asBoolean());
        assertEquals("qwen2.5-coder:7b", choices.get(1).path("model").asString());
        assertTrue(choices.get(1).path("slow").asBoolean());
        assertTrue(choices.get(1).path("bytes").asLong() > 4_000_000_000L, "크기를 보여 준다");
        assertEquals("Apache 2.0", choices.get(1).path("license").asString(), "라이선스를 보여 준다");

        assertError(send("POST", "/api/ai/local/setup", "{\"model\":\"llama3:70b\"}"), 400, "INVALID_REQUEST");
        assertError(send("POST", "/api/ai/local/setup", "{\"model\":7}"), 400, "INVALID_REQUEST");
        assertTrue(SEEN.stream().noneMatch(x -> x.path().endsWith("/api/pull")), "목록에 없는 모델은 받지 않는다");

        REPLY.put("/ollama/api/pull", new Object[] { 200, "{\"status\":\"success\"}\n" });
        assertEquals(200, send("POST", "/api/ai/local/setup", "{\"model\":\"qwen2.5-coder:7b\"}").status);
        JsonNode ai = null;
        for (int i = 0; i < 100; i++) {
            ai = send("GET", "/api/ai", null).json;
            if (ai.path("connected").asBoolean()) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals("qwen2.5-coder:7b", ai.path("model").asString(), ai.toString());
        Seen pull = SEEN.stream().filter(x -> x.path().equals("/ollama/api/pull")).findFirst().orElseThrow();
        assertTrue(pull.body().contains("\"model\":\"qwen2.5-coder:7b\""), pull.body());

        // 이미 켜진 Ollama에 없는 모델은 받기 전에 모델 폴더의 공간을 본다. 모자라면 받지 않는다
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[{\"name\":\"qwen2.5-coder:1.5b\",\"model\":\"qwen2.5-coder:1.5b\"}]}" });
        settings.clear();
        SEEN.clear();
        localModel.freeSpace = dir -> 2_000_000_000L;
        Res full = send("POST", "/api/ai/local/setup", "{\"model\":\"qwen2.5-coder:7b\"}");
        assertError(full, 409, "LOCAL_MODEL_NO_SPACE");
        assertTrue(full.body.contains("GB쯤 필요한데") && full.body.contains("2.0GB가 남아"), full.body);
        assertTrue(SEEN.stream().noneMatch(x -> x.path().endsWith("/api/pull")), "공간이 모자라면 받지 않는다");
        localModel.freeSpace = dir -> Long.MAX_VALUE;
        assertEquals(200, send("POST", "/api/ai/local/setup", "{\"model\":\"qwen2.5-coder:7b\"}").status);
        for (int i = 0; i < 100 && !send("GET", "/api/ai", null).json.path("connected").asBoolean(); i++) {
            Thread.sleep(50);
        }

        // 이 PC의 다른 무료 모델로 바꾸는 것은 지워지는 키가 없어 묻지 않는다
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[{\"name\":\"qwen2.5-coder:1.5b\",\"model\":\"qwen2.5-coder:1.5b\"},{\"name\":\"qwen2.5-coder:7b\",\"model\":\"qwen2.5-coder:7b\"}]}" });
        assertEquals("qwen2.5-coder:7b", send("GET", "/api/ai/local", null).json.path("model").asString(), "연결한 모델을 보여 준다");
        Res back = send("POST", "/api/ai/local/setup", "{\"model\":\"qwen2.5-coder:1.5b\"}");
        assertEquals(200, back.status, back.body);
        assertEquals("qwen2.5-coder:1.5b", send("GET", "/api/ai", null).json.path("model").asString());
    }

    @Test
    void 이_PC의_모델을_받다_실패하면_이유를_보여_주고_연결하지_않는다() throws Exception {
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[]}" });
        REPLY.put("/ollama/api/pull", new Object[] { 200, "{\"status\":\"pulling manifest\"}\n{\"error\":\"pull model manifest: file does not exist\"}\n" });
        assertEquals(200, send("POST", "/api/ai/local/setup", "").status);
        JsonNode v = null;
        for (int i = 0; i < 100; i++) {
            v = send("GET", "/api/ai/local", null).json;
            if (v.hasNonNull("error")) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals("no_model", v.path("state").asString(), v.toString());
        assertTrue(v.path("error").asString().contains("file does not exist"), v.toString());
        assertFalse(send("GET", "/api/ai", null).json.path("connected").asBoolean());

        // 이미 받아 둔 모델이 있으면 내려받지 않고 바로 연결한다.
        SEEN.clear();
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[{\"name\":\"qwen2.5-coder:1.5b\",\"model\":\"qwen2.5-coder:1.5b\"}]}" });
        Res ready = send("POST", "/api/ai/local/setup", "");
        assertEquals("ready", ready.json.path("state").asString(), ready.body);
        assertTrue(send("GET", "/api/ai", null).json.path("connected").asBoolean());
        assertTrue(SEEN.stream().noneMatch(x -> x.path().endsWith("/api/pull")));
        // 이미 그 모델로 연결돼 있으면 다시 눌러도 묻지 않는다.
        assertEquals(200, send("POST", "/api/ai/local/setup", "").status);
    }

    @Test
    void 모델을_받는_동안_다른_AI가_연결되면_끝났을_때_덮어쓰지_않는다() throws Exception {
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[]}" });
        REPLY.put("/ollama/api/pull", new Object[] { 200, "{\"status\":\"pulling manifest\"}\n{\"status\":\"success\"}\n" });
        holdPull = new java.util.concurrent.CountDownLatch(1);
        assertEquals("pulling", send("POST", "/api/ai/local/setup", "").json.path("state").asString());
        for (int i = 0; i < 100 && SEEN.stream().noneMatch(x -> x.path().endsWith("/api/pull")); i++) {
            Thread.sleep(20);
        }

        // 받는 동안 사용자가 다른 AI를 연결한다.
        assertEquals(200, send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"test-model\",\"apiKey\":\"" + KEY + "\"}").status);
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[{\"name\":\"qwen2.5-coder:1.5b\",\"model\":\"qwen2.5-coder:1.5b\"}]}" });
        holdPull.countDown();
        JsonNode v = null;
        for (int i = 0; i < 100; i++) {
            v = send("GET", "/api/ai/local", null).json;
            if (!"pulling".equals(v.path("state").asString())) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals("ready", v.path("state").asString(), v.toString());
        assertTrue(v.path("error").asString("").contains("바꾸지 않았습니다"), v.toString());
        assertFalse(v.toString().contains(KEY));
        JsonNode kept = send("GET", "/api/ai", null).json;
        assertEquals("compatible", kept.path("provider").asString(), "받기가 끝나도 새로 연결한 AI와 키가 그대로다");
        assertTrue(kept.path("keySet").asBoolean());

        // 다시 누르면 묻고, 바꾸겠다고 해야 바뀐다.
        assertError(send("POST", "/api/ai/local/setup", ""), 409, "AI_ALREADY_CONNECTED");
        assertEquals(200, send("POST", "/api/ai/local/setup", "{\"replace\":true}").status);
        assertEquals("local", send("GET", "/api/ai", null).json.path("provider").asString());
        assertFalse(send("GET", "/api/ai/local", null).json.hasNonNull("error"));
    }

    @Test
    void 이_PC의_작은_모델이_한_번_실패하면_다시_물어본다() throws Exception {
        String ok = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"ok\"}}]}";
        REPLY.put("/chat/completions", new Object[] { 200, ok });

        // 이 PC의 모델: 첫 답이 500이면 한 번 더 묻는다.
        send("PUT", "/api/ai", "{\"provider\":\"local\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"m\"}");
        ONCE.put("/chat/completions", new Object[] { 500, "{\"error\":{\"message\":\"prediction aborted, token repeat limit reached\"}}" });
        SEEN.clear();
        assertTrue(send("POST", "/api/ai/test", "").json.path("ok").asBoolean());
        assertEquals(2, SEEN.stream().filter(x -> x.path().endsWith("/chat/completions")).count());

        // 바깥 서비스는 다시 묻지 않는다(호출마다 비용이 든다).
        send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"test-model\",\"apiKey\":\"" + KEY + "\"}");
        ONCE.put("/chat/completions", new Object[] { 500, "{\"error\":\"busy\"}" });
        SEEN.clear();
        Res failed = send("POST", "/api/ai/test", "");
        assertEquals(1, SEEN.stream().filter(x -> x.path().endsWith("/chat/completions")).count(), failed.body);
        assertFalse(failed.json.path("ok").asBoolean(false), failed.body);
    }

    @Test
    void 다른_AI가_연결돼_있으면_무료_모델로_바꾸기_전에_묻는다() throws Exception {
        send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"test-model\",\"apiKey\":\"" + KEY + "\"}");
        REPLY.put("/ollama/api/tags", new Object[] { 200, "{\"models\":[{\"name\":\"qwen2.5-coder:1.5b\",\"model\":\"qwen2.5-coder:1.5b\"}]}" });

        // 확인 없이는 바꾸지 않는다. 있던 연결과 키가 그대로다.
        Res asked = send("POST", "/api/ai/local/setup", "{\"replace\":false}");
        assertError(asked, 409, "AI_ALREADY_CONNECTED");
        assertFalse(asked.body.contains(KEY));
        assertError(send("POST", "/api/ai/local/setup", ""), 409, "AI_ALREADY_CONNECTED");
        JsonNode kept = send("GET", "/api/ai", null).json;
        assertEquals("compatible", kept.path("provider").asString());
        assertTrue(kept.path("keySet").asBoolean());

        // 바꾸겠다고 하면 바꾼다. 예전 키는 남지 않는다.
        assertEquals(200, send("POST", "/api/ai/local/setup", "{\"replace\":true}").status);
        JsonNode now = send("GET", "/api/ai", null).json;
        assertEquals("local", now.path("provider").asString());
        assertFalse(now.path("keySet").asBoolean());
    }

    @Test
    void AI가_실패하면_분석이_실패로_남고_키는_드러나지_않는다() throws Exception {
        String project = register();
        send("PUT", "/api/ai", "{\"provider\":\"compatible\",\"baseUrl\":\"" + OUT + "/v1\",\"model\":\"test-model\",\"apiKey\":\"" + KEY + "\"}");
        String body = "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"engine\":\"connected\"}";

        REPLY.put("/chat/completions", new Object[] { 500, "{\"error\":\"bad key " + KEY + "\"}" });
        JsonNode a = waitDone(send("POST", "/api/analyses", body).json.path("id").asString());
        assertEquals("failed", a.path("status").asString(), a.toString());
        assertEquals("AI_FAILED", a.path("error").path("code").asString());
        assertFalse(a.toString().contains(KEY), "바깥 서비스가 키를 되돌려도 기록에 남기지 않는다");

        REPLY.put("/chat/completions", new Object[] { 200, "{\"choices\":[{\"message\":{\"content\":\"죄송하지만 잘 모르겠습니다.\"}}]}" });
        a = waitDone(send("POST", "/api/analyses", body).json.path("id").asString());
        assertEquals("failed", a.path("status").asString(), a.toString());
        assertTrue(a.path("error").path("message").asString().contains("JSON"), a.toString());

        REPLY.put("/chat/completions", new Object[] { 401, "{}" });
        a = waitDone(send("POST", "/api/analyses", body).json.path("id").asString());
        assertTrue(a.path("error").path("message").asString().contains("401"), a.toString());
        assertError(send("POST", "/api/analyses", body.replace("connected", "other")), 400, "INVALID_REQUEST");
    }

    // ------------------------------------------------------------ GitHub 로그인

    @Test
    void GitHub_로그인은_코드를_보여_주고_허락을_기다려_토큰을_이_PC에만_둔다() throws Exception {
        assertFalse(send("GET", "/api/github", null).json.path("connected").asBoolean());
        REPLY.put("/login/device/code", new Object[] { 200, "{\"device_code\":\"dev-1\",\"user_code\":\"WDJB-MJHT\","
                + "\"verification_uri\":\"https://github.com/login/device\",\"expires_in\":900,\"interval\":1}" });
        REPLY.put("/user", new Object[] { 200, "{\"login\":\"octo\"}" });
        Res start = send("POST", "/api/github/login", "");
        assertEquals(200, start.status, start.body);
        assertEquals("WDJB-MJHT", start.json.path("pending").path("userCode").asString(), start.body);
        Seen first = SEEN.get(0);
        assertTrue(first.body().contains("client_id=Ov23lij3tNloe2SLhgIM"), first.body());
        assertFalse(first.body().contains("client_secret"), "앱 비밀 값을 쓰지 않는다");

        Res done = null;
        for (int i = 0; i < 200; i++) {
            done = send("GET", "/api/github", null);
            if (done.json.path("connected").asBoolean()) {
                break;
            }
            Thread.sleep(25);
        }
        assertTrue(done.json.path("connected").asBoolean(), done.body);
        assertEquals("octo", done.json.path("login").asString());
        assertFalse(done.json.has("pending"));
        assertFalse(done.body.contains("ghu_") || done.body.contains("ghr_"), "응답에 토큰이 없어야 한다");
        Path file = TMP.resolve("data/github.json");
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));

        // 받은 토큰이 곧 만료되므로(1초) 쓸 때 새로 받는다.
        assertEquals("ghu_second", github.token().orElseThrow());
        assertTrue(SEEN.stream().anyMatch(s -> s.body().contains("grant_type=refresh_token") && s.body().contains("refresh_token=ghr_first")));
        assertEquals("ghu_second", github.token().orElseThrow(), "새 토큰은 만료 전이라 다시 받지 않는다");
        assertEquals("octo", send("GET", "/api/github", null).json.path("login").asString());

        assertFalse(send("DELETE", "/api/github", null).json.path("connected").asBoolean());
        assertFalse(Files.exists(file));
        assertTrue(github.token().isEmpty());
    }

    @Test
    void 허락을_기다리는_사이에_로그아웃하면_뒤늦게_온_토큰을_저장하지_않는다() throws Exception {
        REPLY.put("/login/device/code", new Object[] { 200, "{\"device_code\":\"dev-3\",\"user_code\":\"CCCC-DDDD\",\"expires_in\":900,\"interval\":1}" });
        REPLY.put("/user", new Object[] { 200, "{\"login\":\"octo\"}" });
        holdUser = new java.util.concurrent.CountDownLatch(1);
        assertEquals(200, send("POST", "/api/github/login", "").status);
        // 토큰은 이미 받았고, 계정 이름을 묻는 중이다.
        for (int i = 0; i < 200 && SEEN.stream().noneMatch(x -> x.path().equals("/user")); i++) {
            Thread.sleep(25);
        }
        assertTrue(SEEN.stream().anyMatch(x -> x.path().equals("/user")));

        assertFalse(send("DELETE", "/api/github", null).json.path("connected").asBoolean());
        holdUser.countDown();
        Thread.sleep(300);

        Res after = send("GET", "/api/github", null);
        assertFalse(after.json.path("connected").asBoolean(), after.body);
        assertFalse(after.json.has("pending"), after.body);
        assertFalse(Files.exists(TMP.resolve("data/github.json")));
        assertTrue(github.token().isEmpty());
    }

    @Test
    void GitHub에서_거절하거나_앱이_기기_인증을_받지_않으면_이유를_알려_준다() throws Exception {
        REPLY.put("/login/device/code", new Object[] { 200, "{\"device_code\":\"dev-2\",\"user_code\":\"AAAA-BBBB\",\"expires_in\":900,\"interval\":1}" });
        DENY = true;
        send("POST", "/api/github/login", "");
        Res r = null;
        for (int i = 0; i < 200; i++) {
            r = send("GET", "/api/github", null);
            if (r.json.has("error")) {
                break;
            }
            Thread.sleep(25);
        }
        assertTrue(r.json.path("error").asString().contains("허락하지"), r.body);
        assertFalse(r.json.path("connected").asBoolean());
        assertFalse(r.json.has("pending"), r.body);

        REPLY.put("/login/device/code", new Object[] { 400, "{}" });
        assertError(send("POST", "/api/github/login", ""), 502, "GITHUB_LOGIN");
    }

    // ------------------------------------------------------------ 도움

    String register() throws Exception {
        String project = "conn-" + (++seq);
        Path repo = TestRepos.orders(TMP.resolve(project));
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
        assertEquals(0, new Cli(TMP.resolve("projects"), TMP, "http://127.0.0.1:1", new java.io.PrintStream(b, true, StandardCharsets.UTF_8))
                .run(new String[] { "register", project, repo.toString(), "--adapter", AiFlowTest.ADAPTER.toString() }, null), b.toString(StandardCharsets.UTF_8));
        return project;
    }

    JsonNode waitDone(String id) throws Exception {
        JsonNode a = null;
        for (int i = 0; i < 200; i++) {
            a = send("GET", "/api/analyses/" + id, null).json;
            if (!"in_progress".equals(a.path("status").asString())) {
                return a;
            }
            Thread.sleep(25);
        }
        return a;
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
        JsonNode json = null;
        try {
            json = r.body().isBlank() ? JSON.createObjectNode() : JSON.readTree(r.body());
        } catch (RuntimeException e) {
            json = JSON.createObjectNode();
        }
        return new Res(r.statusCode(), r.body(), json, r.headers().firstValue("Location").orElse(null));
    }

    static void assertError(Res r, int status, String code) {
        assertEquals(status, r.status, r.body);
        assertEquals(code, r.json.path("error").asString(), r.body);
    }

    static Map<String, String> query(String url) {
        Map<String, String> m = new java.util.HashMap<>();
        for (String kv : URI.create(url).getRawQuery().split("&")) {
            String[] p = kv.split("=", 2);
            m.put(p[0], URLDecoder.decode(p[1], StandardCharsets.UTF_8));
        }
        return m;
    }
}
