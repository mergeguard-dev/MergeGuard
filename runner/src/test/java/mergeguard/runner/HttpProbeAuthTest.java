package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    private static final String ACCOUNTS = """
            {"schemaVersion":1,"readyPath":"/api/ping",
             "steps":[{"name":"open","method":"POST","path":"/api/accounts","forEach":"$accounts","body":{"owner":"$item"},
                       "accept":[409],"save":{"no":"id"},"saveKey":"$item"}],
             "observe":[{"name":"accounts","path":"/api/accounts/{saved.no[item]}","forEach":"$accounts","single":true},
                        {"name":"wrapped","path":"/api/accounts/{first}/detail","rowsAt":"data","single":true}],
             "inputSchema":{"type":"object"}}""";

    /** 계좌를 하나씩만 돌려주는 앱. lee의 계좌는 만들기를 거절하고, 목록 주소는 없다. */
    private HttpProbe.Input accounts(String adapterJson, String values, Boolean compare) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        java.util.concurrent.atomic.AtomicInteger next = new java.util.concurrent.atomic.AtomicInteger(100);
        Map<String, String> owners = new java.util.concurrent.ConcurrentHashMap<>();
        server.createContext("/api/ping", x -> reply(x, 200, "{}"));
        server.createContext("/api/accounts", x -> {
            String path = x.getRequestURI().getPath();
            seen.add(x.getRequestMethod() + " " + path);
            if (x.getRequestMethod().equals("POST")) {
                String owner = new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8).replaceAll(".*\\\"owner\\\":\\\"(\\w+)\\\".*", "$1");
                if (owner.equals("lee")) {
                    reply(x, 409, "{\"error\":\"blocked\"}");
                    return;
                }
                String id = String.valueOf(next.incrementAndGet());
                owners.put(id, owner);
                reply(x, 200, "{\"id\":" + id + "}");
                return;
            }
            String[] parts = path.split("/");
            String owner = parts.length > 3 ? owners.get(parts[3]) : null;
            String row = "{\"id\":" + (parts.length > 3 ? parts[3] : "0") + ",\"owner\":\"" + owner + "\",\"balance\":0}";
            if (owner == null) {
                reply(x, 404, "{\"error\":\"no such account\"}");
            } else {
                reply(x, 200, path.endsWith("/detail") ? "{\"data\":" + row + "}" : row);
            }
        });
        server.start();
        Adapter a = Adapter.parse(adapterJson).value();
        tools.jackson.databind.JsonNode v = JsonMapper.builder().build().readTree(values);
        return new HttpProbe.Input(5, null, null, null, a.calls(v).value(), a.observe(), List.of(), a.readyProbePath(), a.headers(),
                List.of(), List.of(), compare, a.reads(v).value());
    }

    @Test
    void 입력값과_저장한_값으로_채운_주소에서_객체_하나씩을_읽어_한_표에_모은다() throws IOException {
        HttpProbe.Input in = accounts(ACCOUNTS, "{\"accounts\":[\"kim\",\"lee\",\"park\"],\"first\":\"101\"}", true);
        HttpProbe.Result r = HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), in);
        assertEquals("OK", r.status(), r.detail());
        assertEquals(List.of("kim", "park"), r.tables().get("accounts").stream().map(row -> row.path("owner").asString()).toList(),
                "만들기가 거절된 lee는 읽을 대상이 없어 행이 없다");
        assertEquals(101, r.tables().get("wrapped").get(0).path("id").asInt(), "rowsAt 안의 객체 하나도 한 행이다");
        assertTrue(r.steps().contains("GET /api/accounts/{saved.no[kim]} -> 200") && seen.contains("GET /api/accounts/101"), r.steps() + " " + seen);
        assertTrue(r.steps().stream().anyMatch(s -> s.contains("{saved.no[lee]}") && s.contains("읽지 않음")), r.steps().toString());
    }

    @Test
    void 채운_주소의_404는_행_없음으로_읽고_연결_시험에서_하나도_못_읽으면_알린다() throws IOException {
        HttpProbe.Input in = accounts(ACCOUNTS, "{\"accounts\":[\"kim\"],\"first\":\"999\"}", true);
        HttpProbe.Result r = HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), in);
        assertEquals("OK", r.status(), r.detail());
        assertEquals(List.of(), r.tables().get("wrapped"), "네 버전을 견줄 때는 대상이 없는 버전도 표가 빈 채로 판정까지 간다");
        assertTrue(r.steps().contains("GET /api/accounts/999/detail -> 404 (대상이 없어 행 없음)"), r.steps().toString());

        stop();
        in = accounts(ACCOUNTS, "{\"accounts\":[\"kim\"],\"first\":\"999\"}", false);
        r = HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), in);
        assertEquals("PROBE_FAILED", r.status());
        assertTrue(r.detail().contains("wrapped") && r.detail().contains("모두 대상이 없음"), r.detail());
    }

    @Test
    void 객체_하나를_주는_주소에_single이_없으면_적으라고_알리고_고정_주소의_404는_전처럼_실패다() throws IOException {
        HttpProbe.Input in = accounts(ACCOUNTS.replace(",\"forEach\":\"$accounts\",\"single\":true}", ",\"forEach\":\"$accounts\"}"),
                "{\"accounts\":[\"kim\"],\"first\":\"101\"}", true);
        HttpProbe.Result r = HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), in);
        assertEquals("PROBE_FAILED", r.status());
        assertTrue(r.detail().contains("\"single\": true") && r.detail().contains("owner"), r.detail());

        stop();
        in = accounts(ACCOUNTS.replace("/api/accounts/{first}/detail", "/api/accounts/0/detail"), "{\"accounts\":[\"kim\"],\"first\":\"101\"}", true);
        r = HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), in);
        assertEquals("PROBE_FAILED", r.status());
        assertTrue(r.detail().contains("응답 404"), r.detail());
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

    private HttpProbe.Result refused(String contentBody, String headers) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/login", x -> reply(x, 200, "{\"data\":{\"accessToken\":\"s3cr3t-A\",\"cartId\":\"cart-9\"}}"));
        server.createContext("/api", x -> reply(x, 400, contentBody));
        server.start();
        return HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), input(headers, SAVE, "/api/orders"));
    }

    @Test
    void 거절된_요청의_본문을_보여_주되_비밀_값은_가린다() throws IOException {
        HttpProbe.Result r = refused("{\"message\":\"상품 P1이 없습니다. token=abc123\",\"nested\":{\"password\":\"pw1234\",\"sent\":\"s3cr3t-A / key-77\"},\"code\":12}",
                "\"headers\":{\"X-Api-Key\":\"key-77\"},");
        assertEquals("{\"message\":\"상품 P1이 없습니다. token=***\",\"nested\":{\"password\":\"***\",\"sent\":\"*** / ***\"},\"code\":12}", r.answer());
        assertFalse(r.detail().contains("P1"), "본문은 실행 기록의 설명과 CI 요약에 섞지 않는다: " + r.detail());
        assertEquals(new HttpProbe.Unexpected("order", 400), r.unexpected());
    }

    @Test
    void 본문이_JSON이_아니거나_길거나_비어도_한_줄로_줄인다() throws IOException {
        assertEquals("상품 없음 Authorization: ***", refused("<html><style>x{}</style>상품\n\u001b 없음 Authorization: Bearer abc.def</html>", "").answer().replaceAll(" +", " "));
        stop();
        String longBody = "{\"password\":\"pw\\\"1234\",\"x\":\"" + "가".repeat(30_000) + "\"}";
        String cut = refused(longBody, "").answer();
        assertEquals(301, cut.length());
        assertFalse(cut.contains("1234"), cut);
        stop();
        assertEquals("", refused("", "").answer());
    }

    /** 앱이 어떤 글을 돌려줘도 점검이 죽거나 오래 멈추면 안 된다. */
    private String answerInTime(String body) throws IOException {
        String answer = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> refused(body, "").answer(), () -> body.substring(0, 40));
        stop();
        return answer;
    }

    @Test
    void 본문이_아주_길어도_죽거나_멈추지_않고_비밀_값을_가린다() throws IOException {
        String secret = "Zq9".repeat(1_400);
        assertEquals("{\"accessToken\":***", answerInTime("{\"accessToken\":\"" + secret + "\""));
        assertEquals("password: *** 다음", answerInTime("password: \"" + "\\\"Zq9".repeat(3_000) + "\" 다음"));
        assertEquals("{\"m\":\"token=*** 끝\"}", answerInTime(JsonMapper.builder().build().createObjectNode()
                .put("m", "token=\"" + secret + "\" 끝").toString()));
        String longName = "a".repeat(5_000) + "-token-" + "b".repeat(5_000);
        assertFalse(answerInTime("x " + longName + "=Zq9").contains("Zq9"));
        assertEquals("{\"" + "a".repeat(100) + "_token\":\"***\"}", answerInTime("{\"" + "a".repeat(100) + "_token\":\"Zq9\"}"));
        for (String word : List.of("a", "token.", "token", "eyJ-", "Bearer", "token ", "token=", "\"", "\\", "<", "<script>", " ", "[")) {
            String text = word.repeat(20_000 / word.length());
            assertTrue(answerInTime(text).length() <= 301, word);
            assertTrue(answerInTime(JsonMapper.builder().build().createObjectNode().put("m", text).put(text + "가", 1).toString()).length() <= 301, word);
        }
    }

    @Test
    void 거절된_요청의_값이_없어_멈추면_어느_요청이_원인인지_남긴다() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/login", x -> reply(x, x.getRequestMethod().equals("GET") ? 200 : 403, "{}"));
        server.start();
        HttpProbe.Input in = input("", ",\"save\":{\"cartId\":\"data.cartId\"}", "/api/orders");
        HttpProbe.Result r = HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), new HttpProbe.Input(in.readySeconds(),
                null, null, null, in.calls(), in.observe(), List.of(), in.readyPath(), in.headers(), List.of(), List.of("login")));
        assertEquals("PROBE_FAILED", r.status());
        assertEquals(new HttpProbe.Unexpected("login", 403), r.unexpected());
        assertTrue(r.detail().contains("\"login\"이(가) 거절됐다(응답 403)"), r.detail());
    }

    @Test
    void 응답에_저장할_값이_없으면_응답의_필드를_알려_준다() throws IOException {
        String base = start(false);
        HttpProbe.Result r = HttpProbe.run(base, input("", ",\"save\":{\"cartId\":\"token\"}", "/api/orders"));
        assertEquals("PROBE_FAILED", r.status());
        assertTrue(r.detail().contains("token 값이 없음") && r.detail().contains("data"), r.detail());
    }
}
