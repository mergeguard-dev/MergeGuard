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
        new AiClient(null, Duration.ofSeconds(5)).complete(config("openai"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertFalse(JSON.readTree(bodies.get(0)).has("response_format"), bodies.get(0));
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
                + "\"observe\":[{\"name\":\"orders\",\"path\":\"/api/orders\",\"rowsAt\":\"$.content[*]\"},{\"name\":\"items\",\"path\":\"/api/items\",\"rowsAt\":\"page.content\"}]}");
        List<String> said = new java.util.ArrayList<>();
        JsonNode fixed = AutoSetup.repair(bad, said);
        assertEquals(List.of(
                "단계 \"a\"의 accept에서 404 뺌(404와 4xx가 아닌 코드는 받지 않음)",
                "단계 \"a\"의 accept에서 500 뺌(404와 4xx가 아닌 코드는 받지 않음)",
                "단계 \"b\"의 accept에서 404 뺌(404와 4xx가 아닌 코드는 받지 않음)",
                "머리글 Content-Type 뺌(실행기가 정하는 머리글)",
                "readyPath \"http://localhost:8080/actuator\" 뺌(앱 안의 경로가 아님. 첫 observe 주소를 씀)",
                "표 orders의 rowsAt \"$.content[*]\" 뺌(필드 이름 꼴이 아님)"), said);
        assertFalse(fixed.has("readyPath"), "앱 밖 주소의 readyPath는 뺀다");
        assertFalse(fixed.has("headers"), "실행기가 정하는 머리글은 뺀다");
        assertEquals("[409]", fixed.path("steps").get(0).path("accept").toString(), "404와 4xx가 아닌 코드는 뺀다");
        assertFalse(fixed.path("steps").get(1).has("accept"), "남는 코드가 없으면 accept를 뺀다");
        assertFalse(fixed.path("observe").get(0).has("rowsAt"), "필드 이름 꼴이 아닌 rowsAt은 뺀다");
        assertEquals("page.content", fixed.path("observe").get(1).path("rowsAt").asString(), "맞는 rowsAt은 그대로 둔다");
        List<String> again = new java.util.ArrayList<>();
        assertEquals(AutoSetup.repair(fixed, again), fixed, "고친 것을 다시 고쳐도 같다");
        assertTrue(again.isEmpty(), again.toString());

        // 기능에만 있는 주소인데 feature를 빠뜨린 단계(무료 모델이 실제로 쓴 연결 파일)
        List<String> attached = new java.util.ArrayList<>();
        JsonNode forgot = AutoSetup.repair(JSON.readTree("{\"features\":[{\"name\":\"CANCEL\",\"whenFile\":\"src/main/java/a/CancelController.java\",\"whenText\":\"/api/orders/{id}/cancel\"}],"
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
        new AiClient(null, Duration.ofSeconds(5)).complete(config("openai"), "s", "u", AutoSetup.ANSWER_SCHEMA);
        assertFalse(JSON.readTree(bodies.get(1)).has("max_tokens"), "다른 서비스의 길이는 건드리지 않는다");
    }

    @Test
    void 프롬프트에_든_보기_답은_묶는_모양을_지킨다() {
        // 모양이 보기와 어긋나면 모델은 보기를 따라 쓸 수 없다
        List<Error> errors = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(AutoSetup.ANSWER_SCHEMA).validate(JSON.readTree(AutoSetup.EXAMPLE));
        assertTrue(errors.isEmpty(), errors.toString());
    }
}
