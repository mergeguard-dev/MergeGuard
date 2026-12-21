package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import mergeguard.custom.Adapter;
import mergeguard.runner.probe.HttpProbe;
import tools.jackson.databind.json.JsonMapper;

/** 로그인이 필요한 앱. 가짜 서버가 토큰이나 세션 쿠키 없는 /api 요청을 401로 거절한다. */
class HttpProbeAuthTest {
    private HttpServer server;
    private final List<String> seen = new ArrayList<>();

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String start(boolean cookie) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/login", x -> {
            if (cookie) {
                x.getResponseHeaders().add("Set-Cookie", "SESSION=s-1; Path=/");
            }
            reply(x, 200, "{\"data\":{\"accessToken\":\"t 1/+\",\"cartId\":42}}");
        });
        server.createContext("/api", x -> {
            String auth = x.getRequestHeaders().getFirst("Authorization");
            String session = x.getRequestHeaders().getFirst("Cookie");
            String body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            seen.add(x.getRequestMethod() + " " + x.getRequestURI() + " key=" + x.getRequestHeaders().getFirst("X-Api-Key") + " " + body);
            boolean ok = cookie ? "SESSION=s-1".equals(session) : "Bearer t 1/+".equals(auth);
            reply(x, ok ? 200 : 401, ok ? "[{\"id\":\"O1\"}]" : "{}");
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static void reply(HttpExchange x, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(status, b.length);
        x.getResponseBody().write(b);
        x.close();
    }

    private static HttpProbe.Input input(String top, String loginExtra, String orderPath) {
        Adapter a = Adapter.parse("""
                {"schemaVersion":1,%s"readyPath":"/login",
                 "steps":[{"name":"login","method":"POST","path":"/login","body":{"user":"tester"}%s},
                          {"name":"order","method":"POST","path":"%s","body":{"cart":"$saved.cartId","id":"$id"}}],
                 "observe":[{"name":"orders","path":"/api/orders"}],"inputSchema":{"type":"object"}}"""
                .formatted(top, loginExtra, orderPath)).value();
        return new HttpProbe.Input(5, null, null, null,
                a.calls(JsonMapper.builder().build().readTree("{\"id\":\"O1\"}")).value(), a.observe(), List.of(),
                a.readyProbePath(), a.headers());
    }

    private static final String SAVE = ",\"save\":{\"token\":\"data.accessToken\",\"cartId\":\"data.cartId\"}";

    @Test
    void 로그인_응답의_토큰을_뒤_요청과_관측에_붙이고_경로와_본문에도_쓴다() throws IOException {
        String base = start(false);
        HttpProbe.Result r = HttpProbe.run(base, input(
                "\"headers\":{\"Authorization\":\"Bearer {saved.token}\",\"X-Api-Key\":\"test-key\"},", SAVE,
                "/api/carts/{saved.cartId}/orders"));
        assertEquals("OK", r.status(), r.detail());
        assertEquals(List.of("POST /api/carts/42/orders key=test-key {\"cart\":\"42\",\"id\":\"O1\"}", "GET /api/orders key=test-key "), seen);
        assertEquals(1, r.tables().get("orders").size());
        assertFalse(r.steps().toString().contains("t 1"), "토큰은 기록에 남기지 않는다: " + r.steps());
        assertTrue(r.steps().contains("POST /api/carts/{saved.cartId}/orders -> 200"), r.steps().toString());
    }

    @Test
    void 서버가_만든_ID를_항목마다_저장해_뒤_요청의_경로에_쓴다() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger(100);
        server.createContext("/api/orders", x -> {
            seen.add(x.getRequestMethod() + " " + x.getRequestURI());
            reply(x, 200, x.getRequestMethod().equals("POST") && x.getRequestURI().getPath().equals("/api/orders")
                    ? "{\"id\":" + next.incrementAndGet() + "}" : "[]");
        });
        server.start();
        Adapter a = Adapter.parse("""
                {"schemaVersion":1,
                 "steps":[{"name":"order","method":"POST","path":"/api/orders","forEach":"$orders","body":{"qty":"$item.qty"},
                           "save":{"orderId":"id"},"saveKey":"$item.ref"},
                          {"name":"cancel","method":"POST","path":"/api/orders/{saved.orderId[item]}/cancel","forEach":"$cancels"}],
                 "observe":[{"name":"orders","path":"/api/orders"}],"inputSchema":{"type":"object"}}""").value();
        HttpProbe.Result r = HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), new HttpProbe.Input(5, null, null, null,
                a.calls(JsonMapper.builder().build().readTree(
                        "{\"orders\":[{\"ref\":\"A\",\"qty\":1},{\"ref\":\"B\",\"qty\":2}],\"cancels\":[\"B\",\"A\"]}")).value(),
                a.observe(), List.of(), a.readyProbePath(), a.headers()));
        assertEquals("OK", r.status(), r.detail());
        assertTrue(seen.contains("POST /api/orders/102/cancel") && seen.contains("POST /api/orders/101/cancel"), seen.toString());
        assertTrue(seen.indexOf("POST /api/orders/102/cancel") < seen.indexOf("POST /api/orders/101/cancel"), "입력 순서대로");
    }

    @Test
    void 세션_쿠키로_로그인하는_앱은_쿠키를_이어_보낸다() throws IOException {
        String base = start(true);
        HttpProbe.Result r = HttpProbe.run(base, input("", ",\"save\":{\"cartId\":\"data.cartId\"}", "/api/orders"));
        assertEquals("OK", r.status(), r.detail());
    }

    @Test
    void 헤더가_없어_거절되면_무엇을_볼지_알려_준다() throws IOException {
        String base = start(false);
        HttpProbe.Result r = HttpProbe.run(base, input("", ",\"save\":{\"cartId\":\"data.cartId\"}", "/api/orders"));
        assertEquals("PROBE_FAILED", r.status());
        assertTrue(r.detail().contains("응답 401"), r.detail());
    }

    @Test
    void 응답에_저장할_값이_없으면_응답의_필드를_알려_준다() throws IOException {
        String base = start(false);
        HttpProbe.Result r = HttpProbe.run(base, input("", ",\"save\":{\"cartId\":\"token\"}", "/api/orders"));
        assertEquals("PROBE_FAILED", r.status());
        assertTrue(r.detail().contains("token 값이 없음") && r.detail().contains("data"), r.detail());
    }
}
