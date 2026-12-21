package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** Anthropic을 SDK 없이 부르는 경로. 진짜 API는 부르지 않는다(가짜 서버). */
class AiClientAnthropicTest {
    static final String KEY = "test-key-not-real";
    static final String OK = "{\"type\":\"message\",\"content\":[{\"type\":\"text\",\"text\":\"안녕\"},{\"type\":\"text\",\"text\":\"하세요\"}],"
            + "\"stop_reason\":\"end_turn\"}";

    record Seen(String key, String version, String beta, String body) {
    }

    record Reply(int status, String body) {
    }

    HttpServer server;
    final List<Seen> seen = new CopyOnWriteArrayList<>();
    volatile Function<Seen, Reply> answer = s -> new Reply(200, OK);

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", x -> {
            Seen s = new Seen(x.getRequestHeaders().getFirst("x-api-key"), x.getRequestHeaders().getFirst("anthropic-version"),
                    x.getRequestHeaders().getFirst("anthropic-beta"), new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            seen.add(s);
            Reply r = answer.apply(s);
            byte[] out = r.body().getBytes(StandardCharsets.UTF_8);
            x.getResponseHeaders().add("Content-Type", "application/json");
            x.sendResponseHeaders(r.status(), out.length);
            x.getResponseBody().write(out);
            x.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    AiClient client() {
        return new AiClient("http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(5), Duration.ofMillis(5));
    }

    static AiSettings.Config config(String model) {
        return new AiSettings.Config("anthropic", null, model, KEY);
    }

    @Test
    void 글_블록을_이어_붙여_돌려주고_키와_판을_헤더로_보낸다() {
        assertEquals("안녕하세요", client().complete(config("claude-haiku-5-5"), "시스템", "질문"));
        Seen s = seen.get(0);
        assertEquals(KEY, s.key());
        assertEquals("2023-06-01", s.version());
        assertNull(s.beta(), "대체 응답을 받지 않는 모델에는 베타 헤더를 보내지 않는다");
        assertTrue(s.body().contains("\"system\":\"시스템\"") && s.body().contains("질문") && s.body().contains("\"max_tokens\":16000"), s.body());
        assertFalse(s.body().contains("fallbacks"), s.body());
    }

    @Test
    void 대체_응답을_받는_모델에는_그_설정을_켜서_보낸다() {
        client().complete(config("claude-opus-5-5"), "s", "u");
        assertEquals(1, seen.size());
        assertEquals("server-side-fallback-2026-07-01", seen.get(0).beta());
        assertTrue(seen.get(0).body().contains("\"fallbacks\":\"default\""), seen.get(0).body());
    }

    @Test
    void 대체_응답_설정을_거절하면_그_설정_없이_한_번_더_보낸다() {
        answer = s -> s.beta() != null ? new Reply(400, "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"no\"}}")
                : new Reply(200, OK);
        assertEquals("안녕하세요", client().complete(config("claude-opus-5-5"), "s", "u"));
        assertEquals(2, seen.size());
        assertNull(seen.get(1).beta());
        assertFalse(seen.get(1).body().contains("fallbacks"), seen.get(1).body());
    }

    @Test
    void 거절한_답은_거절이라고_알린다() {
        answer = s -> new Reply(200, "{\"type\":\"message\",\"content\":[],\"stop_reason\":\"refusal\"}");
        ApiException e = assertThrows(ApiException.class, () -> client().complete(config("claude-haiku-5-5"), "s", "u"));
        assertTrue(e.getMessage().contains("거절"), e.getMessage());
    }

    @Test
    void 키가_틀리면_다시_보내지_않고_키를_다시_넣으라고_알린다() {
        answer = s -> new Reply(401, "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\",\"message\":\"invalid x-api-key\"}}");
        ApiException e = assertThrows(ApiException.class, () -> client().complete(config("claude-haiku-5-5"), "s", "u"));
        assertEquals("AI_FAILED", e.code());
        assertTrue(e.getMessage().contains("401"), e.getMessage());
        assertEquals(1, seen.size());
    }

    @Test
    void 한도와_서버_오류는_두_번까지_다시_보낸다() {
        answer = s -> seen.size() < 3 ? new Reply(529, "{\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"busy\"}}")
                : new Reply(200, OK);
        assertEquals("안녕하세요", client().complete(config("claude-haiku-5-5"), "s", "u"));
        assertEquals(3, seen.size());

        seen.clear();
        answer = s -> new Reply(429, "{\"type\":\"error\",\"error\":{\"type\":\"rate_limit_error\",\"message\":\"slow down\"}}");
        ApiException e = assertThrows(ApiException.class, () -> client().complete(config("claude-haiku-5-5"), "s", "u"));
        assertTrue(e.getMessage().contains("429"), e.getMessage());
        assertEquals(3, seen.size());
    }

    @Test
    void 오류_글에_키가_되돌아와도_싣지_않는다() {
        answer = s -> new Reply(403, "{\"type\":\"error\",\"error\":{\"type\":\"permission_error\",\"message\":\"key " + KEY + " not allowed\"}}");
        ApiException e = assertThrows(ApiException.class, () -> client().complete(config("claude-haiku-5-5"), "s", "u"));
        assertTrue(e.getMessage().contains("403") && e.getMessage().contains("not allowed"), e.getMessage());
        assertFalse(e.getMessage().contains(KEY), e.getMessage());
    }
}
