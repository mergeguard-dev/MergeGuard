package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.networknt.schema.Error;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 이 PC의 모델에 답의 모양(JSON Schema)을 묶어 보내는지 본다. 진짜 AI는 부르지 않는다(가짜 서버). */
class AiClientSchemaTest {
    static final JsonMapper JSON = JsonMapper.builder().build();
    HttpServer fake;
    final List<String> bodies = new CopyOnWriteArrayList<>();
    /** 차례로 돌려줄 상태 코드. 비면 200 */
    final ConcurrentLinkedQueue<Integer> statuses = new ConcurrentLinkedQueue<>();

    @BeforeEach
    void start() throws Exception {
        fake = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        fake.createContext("/v1/chat/completions", x -> {
            bodies.add(new String(x.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Integer status = statuses.poll();
            byte[] out = (status == null
                    ? "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"ok\\\":true}\"}}]}"
                    : status == 500 ? "{\"error\":{\"message\":\"prediction aborted, token repeat limit reached\"}}"
                    : "{\"error\":\"unsupported\"}").getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(status == null ? 200 : status, out.length);
            x.getResponseBody().write(out);
            x.close();
        });
        fake.start();
    }

    @AfterEach
    void stop() {
        fake.stop(0);
    }

    AiSettings.Config config(String provider) {
        return new AiSettings.Config(provider, "http://127.0.0.1:" + fake.getAddress().getPort() + "/v1", "some-model",
                provider.equals("local") ? null : "sk-test-not-a-real-key");
    }

    @Test
    void 이_PC의_모델에는_자동_준비_답의_모양을_묶어_보낸다() {
        String text = new AiClient(null, Duration.ofSeconds(5)).complete(config("local"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertEquals("{\"ok\":true}", text);
        JsonNode format = JSON.readTree(bodies.get(0)).path("response_format");
        assertEquals("json_schema", format.path("type").asString());
        assertTrue(format.path("json_schema").path("strict").asBoolean());
        assertEquals(AutoSetup.ANSWER_SCHEMA, format.path("json_schema").path("schema"));
    }

    @Test
    void 스키마를_받지_못하는_옛_Ollama면_JSON으로만_한_번_더_묻는다() {
        statuses.add(400);
        String text = new AiClient(null, Duration.ofSeconds(5)).complete(config("local"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertEquals("{\"ok\":true}", text);
        assertEquals(2, bodies.size());
        assertEquals("json_schema", JSON.readTree(bodies.get(0)).path("response_format").path("type").asString());
        assertEquals("json_object", JSON.readTree(bodies.get(1)).path("response_format").path("type").asString());
    }

    @Test
    void 다른_서비스에는_모양을_보내지_않는다() {
        new AiClient(null, Duration.ofSeconds(5)).complete(config("openrouter"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertFalse(JSON.readTree(bodies.get(0)).has("response_format"), bodies.get(0));
    }

    @Test
    void OpenAI에는_모양을_엄격하지_않게_보내고_받지_않으면_JSON으로만_묻는다() {
        new AiClient(null, Duration.ofSeconds(5)).complete(config("openai"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        JsonNode format = JSON.readTree(bodies.get(0)).path("response_format");
        assertEquals("json_schema", format.path("type").asString());
        assertFalse(format.path("json_schema").path("strict").asBoolean(), "strict는 모든 필드가 required여야 해서 이 스키마를 받지 않는다");
        assertEquals(AutoSetup.ANSWER_SCHEMA, format.path("json_schema").path("schema"));
        statuses.add(400);
        new AiClient(null, Duration.ofSeconds(5)).complete(config("openai"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertEquals("json_object", JSON.readTree(bodies.get(2)).path("response_format").path("type").asString());
    }

    @Test
    void 어느_단계도_저장하지_않는_값을_쓰는_머리글만_뺀다() {
        JsonNode bad = JSON.readTree("{\"steps\":[{\"name\":\"a\",\"method\":\"POST\",\"path\":\"/x\"}],"
                + "\"headers\":{\"Authorization\":\"Bearer {saved.token}\",\"X-Tenant\":\"t1\"}}");
        List<String> said = new java.util.ArrayList<>();
        JsonNode fixed = AutoSetup.repair(bad, said);
        assertEquals(List.of("머리글 Authorization 뺌(어느 단계도 저장하지 않는 saved.token을(를) 씀)"), said);
        assertFalse(fixed.path("headers").has("Authorization"), fixed.toString());
        assertEquals("t1", fixed.path("headers").path("X-Tenant").asString(), "저장 값을 쓰지 않는 머리글은 그대로 둔다");
        assertTrue(bad.path("headers").has("Authorization"), "받은 답은 바꾸지 않는다");

        JsonNode only = AutoSetup.repair(JSON.readTree("{\"steps\":[],\"headers\":{\"Authorization\":\"Bearer {saved.token}\"}}"));
        assertFalse(only.has("headers"), "남는 머리글이 없으면 headers를 뺀다");

        List<String> none = new java.util.ArrayList<>();
        JsonNode login = JSON.readTree("{\"steps\":[{\"name\":\"login\",\"method\":\"POST\",\"path\":\"/login\",\"save\":{\"token\":\"token\"}}],"
                + "\"headers\":{\"Authorization\":\"Bearer {saved.token}\"}}");
        assertEquals(login, AutoSetup.repair(login, none), "로그인 단계가 저장하는 값이면 그대로 둔다");
        assertTrue(none.isEmpty(), "고친 것이 없으면 목록이 비어 있다: " + none);
    }

    @Test
    void 고칠_방법이_하나뿐인_실수는_사람_대신_고친다() {
        JsonNode bad = JSON.readTree("{\"readyPath\":\"http://localhost:8080/actuator\",\"headers\":{\"Content-Type\":\"application/json\"},"
                + "\"steps\":[{\"name\":\"a\",\"method\":\"POST\",\"path\":\"/x\",\"accept\":[404,409,500]},{\"name\":\"b\",\"method\":\"POST\",\"path\":\"/y\",\"accept\":[404]}],"
                + "\"observe\":[{\"name\":\"orders\",\"path\":\"/api/orders\",\"rowsAt\":\"$.content[*]\"},{\"name\":\"items\",\"path\":\"/api/items\",\"rowsAt\":\"page.content\"},"
                + "{\"name\":\"odd\",\"path\":\"/api/odd\",\"rowsAt\":\"a b\"}]}");
        List<String> said = new java.util.ArrayList<>();
        JsonNode fixed = AutoSetup.repair(bad, said);
        assertEquals(List.of(
                "단계 \"a\"의 accept에서 404 뺌(404와 4xx가 아닌 코드는 받지 않음)",
                "단계 \"a\"의 accept에서 500 뺌(404와 4xx가 아닌 코드는 받지 않음)",
                "단계 \"b\"의 accept에서 404 뺌(404와 4xx가 아닌 코드는 받지 않음)",
                "머리글 Content-Type 뺌(실행기가 정하는 머리글)",
                "readyPath \"http://localhost:8080/actuator\" 뺌(앱 안의 경로가 아님. 첫 observe 주소를 씀)",
                "표 orders의 rowsAt \"$.content[*]\"을(를) \"content\"(으)로 고침(필드 이름 꼴로 씀)",
                "표 odd의 rowsAt \"a b\" 뺌(필드 이름 꼴이 아님)"), said);
        assertFalse(fixed.has("readyPath"), "앱 밖 주소의 readyPath는 뺀다");
        assertFalse(fixed.has("headers"), "실행기가 정하는 머리글은 뺀다");
        assertEquals("[409]", fixed.path("steps").get(0).path("accept").toString(), "404와 4xx가 아닌 코드는 뺀다");
        assertFalse(fixed.path("steps").get(1).has("accept"), "남는 코드가 없으면 accept를 뺀다");
        assertEquals("content", fixed.path("observe").get(0).path("rowsAt").asString(), "JSONPath처럼 쓴 rowsAt은 필드 이름 꼴로 고친다");
        assertFalse(fixed.path("observe").get(2).has("rowsAt"), "고쳐도 꼴이 아닌 rowsAt은 뺀다");
        assertEquals("page.content", fixed.path("observe").get(1).path("rowsAt").asString(), "맞는 rowsAt은 그대로 둔다");
        List<String> again = new java.util.ArrayList<>();
        assertEquals(AutoSetup.repair(fixed, again), fixed, "고친 것을 다시 고쳐도 같다");
        assertTrue(again.isEmpty(), again.toString());

        // 무료 모델이 실제로 쓴 실수(2026-12-22 auto-setup-live): 자리표시가 있는 관측·준비 주소, JSONPath 꼴 save, 지어낸 feature
        List<String> seen = new java.util.ArrayList<>();
        JsonNode live = AutoSetup.repair(JSON.readTree("{\"readyPath\":\"/api/orders/{id}/cancel\",\"features\":[{\"name\":\"CANCEL\",\"whenFile\":\"a/C.java\"}],"
                + "\"steps\":[{\"name\":\"order\",\"method\":\"POST\",\"path\":\"/api/orders\",\"save\":{\"orderId\":\"$.id\",\"ok\":\"data.id\"}},"
                + "{\"name\":\"look\",\"method\":\"GET\",\"path\":\"/api/orders\",\"feature\":\"GET\"},{\"name\":\"cancel\",\"method\":\"POST\",\"path\":\"/api/orders/{saved.orderId}/cancel\",\"feature\":\"CANCEL\"}],"
                + "\"observe\":[{\"name\":\"Canceling\",\"path\":\"/api/orders/{id}/cancel\"},{\"name\":\"orders\",\"path\":\"/api/orders\"}]}"), seen);
        assertEquals(List.of(
                "단계 \"order\"의 save.orderId \"$.id\"을(를) \"id\"(으)로 고침(필드 이름 꼴로 씀)",
                "단계 \"look\"의 feature GET 뺌(features에 없는 기능. 모든 버전에서 보냄)",
                "readyPath \"/api/orders/{id}/cancel\" 뺌(자리표시는 채우지 않고 보내 주소가 깨짐. 첫 observe 주소를 씀)",
                "관측 Canceling \"/api/orders/{id}/cancel\" 뺌(자리표시는 채우지 않고 보내 주소가 깨짐. 다른 관측 주소가 남음)"), seen);
        assertEquals("id", live.path("steps").get(0).path("save").path("orderId").asString());
        assertEquals("data.id", live.path("steps").get(0).path("save").path("ok").asString(), "맞는 save는 그대로 둔다");
        assertEquals("CANCEL", live.path("steps").get(2).path("feature").asString(), "features에 있는 기능은 그대로 둔다");
        assertEquals("[{\"name\":\"orders\",\"path\":\"/api/orders\"}]", live.path("observe").toString());
        List<String> slashes = new java.util.ArrayList<>();
        JsonNode rel = AutoSetup.repair(JSON.readTree("{\"readyPath\":\"api/orders/{id}\",\"steps\":[{\"name\":\"a\",\"method\":\"POST\",\"path\":\"api/orders\"}],"
                + "\"observe\":[{\"name\":\"o\",\"path\":\"api/orders\"}]}"), slashes);
        assertEquals(List.of(
                "단계 \"a\"의 주소 \"api/orders\" 앞에 / 붙임(앱 안의 경로)",
                "관측 o의 주소 \"api/orders\" 앞에 / 붙임(앱 안의 경로)",
                "readyPath \"api/orders/{id}\" 앞에 / 붙임(앱 안의 경로)",
                "readyPath \"/api/orders/{id}\" 뺌(자리표시는 채우지 않고 보내 주소가 깨짐. 첫 observe 주소를 씀)"), slashes);
        assertEquals("/api/orders", rel.path("steps").get(0).path("path").asString());
        assertEquals("/api/orders", rel.path("observe").get(0).path("path").asString());
        assertFalse(rel.has("readyPath"));

        List<String> only = new java.util.ArrayList<>();
        JsonNode one = AutoSetup.repair(JSON.readTree("{\"steps\":[],\"observe\":[{\"name\":\"o\",\"path\":\"/api/orders/{id}\"}]}"), only);
        assertEquals(1, one.path("observe").size(), "관측 주소가 그것 하나뿐이면 빼지 않고 형식 검사가 알리게 둔다");
        assertTrue(only.isEmpty(), only.toString());

        // 기능에만 있는 주소인데 feature를 빠뜨린 단계(무료 모델이 실제로 쓴 연결 파일)
        List<String> attached = new java.util.ArrayList<>();
        JsonNode forgot = AutoSetup.repair(JSON.readTree("{\"features\":[{\"name\":\"CANCEL\",\"whenFile\":\"src/main/java/a/CancelController.java\",\"whenText\":\"/api/orders/{id}/cancel\"},{\"name\":\"CONFIRM\",\"whenFile\":\"src/main/java/a/ConfirmController.java\"}],"
                + "\"steps\":[{\"name\":\"order\",\"method\":\"POST\",\"path\":\"/api/orders\"},{\"name\":\"cancel\",\"method\":\"POST\",\"path\":\"/api/orders/O1/cancel\"},"
                + "{\"name\":\"cancel each\",\"method\":\"POST\",\"path\":\"/api/orders/{item}/cancel\"},{\"name\":\"other\",\"method\":\"POST\",\"path\":\"/api/orders/O1/confirm\",\"feature\":\"CONFIRM\"}]}"), attached);
        assertEquals(List.of(
                "단계 \"cancel\"에 feature CANCEL 붙임(주소가 그 기능의 /api/orders/{id}/cancel와 맞음. 이 단계는 그 기능이 있는 버전에서만 보냄)",
                "단계 \"cancel each\"에 feature CANCEL 붙임(주소가 그 기능의 /api/orders/{id}/cancel와 맞음. 이 단계는 그 기능이 있는 버전에서만 보냄)"), attached);
        assertFalse(forgot.path("steps").get(0).has("feature"), "모든 버전에 있는 주소에는 붙이지 않는다");
        assertEquals("CANCEL", forgot.path("steps").get(1).path("feature").asString());
        assertEquals("CANCEL", forgot.path("steps").get(2).path("feature").asString());
        assertEquals("CONFIRM", forgot.path("steps").get(3).path("feature").asString(), "이미 적은 feature는 그대로 둔다");
    }

    @Test
    void 이_PC의_모델에는_답_길이의_끝을_정해_보낸다() {
        new AiClient(null, Duration.ofSeconds(5)).complete(config("local"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertEquals(AiClient.LOCAL_MAX_TOKENS, JSON.readTree(bodies.get(0)).path("max_tokens").asInt());
        new AiClient(null, Duration.ofSeconds(5)).complete(config("openrouter"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertFalse(JSON.readTree(bodies.get(1)).has("max_tokens"), "다른 서비스의 길이는 건드리지 않는다");
        new AiClient(null, Duration.ofSeconds(5)).maxTokens(8000).complete(config("openai"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertEquals(8000, JSON.readTree(bodies.get(2)).path("max_completion_tokens").asInt(), "OpenAI는 정한 상한을 이 이름으로 받는다");
    }

    @Test
    void 프롬프트에_든_보기_답은_묶는_모양을_지킨다() {
        // 모양이 보기와 어긋나면 모델은 보기를 따라 쓸 수 없다
        List<Error> errors = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(AutoSetup.ANSWER_SCHEMA).validate(JSON.readTree(AutoSetup.EXAMPLE));
        assertTrue(errors.isEmpty(), errors.toString());
    }

    @Test
    void 규칙_후보는_종류마다_필요한_필드를_다_갖춰야_답의_모양에_맞는다() {
        // 무료 모델이 type과 table만 쓰고 필드를 빠뜨려 후보가 모두 거절되던 것(2026-12-22 측정)을 답의 모양에서 막는다
        var schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(AutoSetup.ANSWER_SCHEMA);
        JsonNode example = JSON.readTree(AutoSetup.EXAMPLE);
        for (String rule : new String[] {
                "{\"id\":\"C001\",\"title\":\"t\",\"type\":\"each\",\"table\":\"orders\"}",
                "{\"id\":\"C002\",\"title\":\"t\",\"type\":\"noOverlap\",\"table\":\"orders\",\"by\":[\"id\"]}",
                "{\"id\":\"C003\",\"title\":\"t\",\"type\":\"unique\",\"table\":\"orders\",\"by\":[\"id\"],\"op\":\"<=\"}",
                "{\"id\":\"C004\",\"title\":\"t\",\"type\":\"succeeds\",\"table\":\"orders\"}",
                "{\"id\":\"C005\",\"title\":\"t\",\"type\":\"compare\",\"table\":\"items\",\"by\":[\"productId\"],\"aggregate\":\"sum\",\"field\":\"qty\",\"op\":\"<=\"}",
                "{\"id\":\"C007\",\"title\":\"t\",\"type\":\"group\",\"table\":\"orders\",\"by\":[\"id\"],\"aggregate\":\"max\",\"field\":\"qty\",\"op\":\"<=\",\"right\":1}",
                "{\"id\":\"C006\",\"title\":\"t\",\"type\":\"unique\",\"table\":\"orders\",\"by\":[\"id\"],\"where\":[{\"field\":\"status\",\"op\":\"==\"}]}" }) {
            ((tools.jackson.databind.node.ObjectNode) example.get("rules").get(0)).set("rule", JSON.readTree(rule));
            assertFalse(schema.validate(example).isEmpty(), rule);
        }
        for (String rule : new String[] {
                "{\"id\":\"STOCK_SUM\",\"title\":\"t\",\"type\":\"group\",\"table\":\"orders\",\"by\":[\"productId\"],\"aggregate\":\"sum\",\"field\":\"qty\",\"op\":\"<=\",\"right\":\"$stock\"}",
                "{\"id\":\"MUST_WORK\",\"title\":\"t\",\"type\":\"succeeds\",\"step\":\"주문\"}",
                "{\"id\":\"ONE_EACH\",\"title\":\"t\",\"type\":\"unique\",\"table\":\"orders\",\"by\":[\"id\"]}",
                "{\"id\":\"PAID_ONCE\",\"title\":\"t\",\"type\":\"unique\",\"table\":\"orders\",\"by\":[\"id\"],\"where\":[{\"field\":\"status\",\"op\":\"==\",\"value\":\"PAID\"},{\"field\":\"cancelledAt\",\"op\":\"==\",\"value\":null}]}",
                "{\"id\":\"ADDS_UP\",\"title\":\"t\",\"type\":\"compare\",\"table\":\"orders\",\"by\":[\"productId\"],\"aggregate\":\"sum\",\"field\":\"qty\",\"plus\":{\"table\":\"products\",\"by\":[\"id\"],\"aggregate\":\"sum\",\"field\":\"stock\"},\"op\":\"==\",\"right\":\"$stock\"}",
                "{\"id\":\"TOP_BID\",\"title\":\"t\",\"type\":\"compare\",\"table\":\"bids\",\"by\":[\"itemId\"],\"aggregate\":\"max\",\"field\":\"amount\",\"where\":[{\"field\":\"amount\",\"op\":\">=\",\"value\":{\"field\":\"floor\"}}],\"op\":\"==\",\"other\":{\"table\":\"items\",\"by\":[\"id\"],\"aggregate\":\"min\",\"field\":\"price\"}}",
                "{\"id\":\"STOCK_KEPT\",\"title\":\"t\",\"type\":\"compare\",\"table\":\"items\",\"by\":[\"productId\"],\"aggregate\":\"sum\",\"field\":\"qty\",\"where\":[{\"field\":\"status\",\"op\":\"!=\",\"value\":\"CANCELLED\"}],\"op\":\"==\",\"plus\":{\"table\":\"products\",\"by\":[\"id\"],\"aggregate\":\"sum\",\"field\":\"stock\"},\"other\":{\"table\":\"products\",\"by\":[\"id\"],\"aggregate\":\"sum\",\"field\":\"received\"}}",
                "{\"id\":\"SAME_ROW\",\"title\":\"t\",\"type\":\"each\",\"table\":\"orders\",\"subject\":[\"id\"],\"field\":\"a\",\"op\":\"<=\",\"right\":{\"field\":\"b\"}}" }) {
            ((tools.jackson.databind.node.ObjectNode) example.get("rules").get(0)).set("rule", JSON.readTree(rule));
            assertTrue(schema.validate(example).isEmpty(), rule + " " + schema.validate(example));
        }
    }

    @Test
    void 연결_시험_출력은_요약과_앱_로그의_오류_줄만_돌려준다() {
        String out = """
                연결 시험: feature/cancel-order (16d78fe)
                  빌드   sh gradlew bootJar  7.6초  정상
                결과: 실패. IllegalArgumentException: Illegal character in path at index 33: http://127.0.0.1:8080/api/orders/{id}/cancel
                --- 앱 로그 끝부분 ---
                  .   ____          _
                 :: Spring Boot ::                (v4.2.1)
                2026-12-21T22:29:24.829Z  INFO 7 --- [main] c.e.stockroom.StockroomApplication : Starting
                2026-12-21T22:29:25.000Z ERROR 7 --- [main] o.s.web : Request failed
                """;
        String fed = AutoSetup.trialFeedback(out);
        assertTrue(fed.startsWith("연결 시험: feature/cancel-order") && fed.contains("결과: 실패. IllegalArgumentException"), fed);
        assertTrue(fed.contains("ERROR 7 --- [main] o.s.web : Request failed"), fed);
        assertFalse(fed.contains("Spring Boot") || fed.contains("INFO"), fed);
        assertEquals("요약만", AutoSetup.trialFeedback("요약만"), "앱 로그가 없으면 그대로");
        // 앱이 돌려준 본문에는 앱의 데이터가 섞일 수 있어 바깥 AI로 보내지 않는다
        assertEquals("  요청   POST /orders -> 400\n결과: 실패. 응답 400\n",
                AutoSetup.trialFeedback("  요청   POST /orders -> 400\n  앱의 답  {\"error\":\"홍길동\"}\n결과: 실패. 응답 400\n"));
    }

    @Test
    void 같은_글자를_되풀이해_끊긴_답은_다시_물을_만한_실패로_가른다() {
        // 같은 요청으로 한 번 더 물어도(5xx면 한 번 더 묻는다) 되풀이로 끊기면
        statuses.add(500);
        statuses.add(500);
        AiClient client = new AiClient(null, Duration.ofSeconds(5));
        org.junit.jupiter.api.Assertions.assertThrows(AiClient.Repeated.class, () -> client.complete(config("local"), "s", "u", AutoSetup.ANSWER_SCHEMA));
        statuses.add(502);
        statuses.add(502);
        ApiException other = org.junit.jupiter.api.Assertions.assertThrows(ApiException.class, () -> client.complete(config("local"), "s", "u", AutoSetup.ANSWER_SCHEMA));
        assertFalse(other instanceof AiClient.Repeated, "다른 서버 오류는 그대로 실패다");
        assertTrue(AiAssist.isUnreadable(org.junit.jupiter.api.Assertions.assertThrows(ApiException.class, () -> AiAssist.parse("{\"adapter\": {"))));
        assertFalse(AiAssist.isUnreadable(other));
    }
}
