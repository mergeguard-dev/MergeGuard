package mergeguard.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import mergeguard.verdict.ParseResult;
import tools.jackson.databind.json.JsonMapper;

/** 로그인이 필요한 API와 DB가 필요한 앱을 위한 연결 파일 필드. */
class AdapterAuthTest {
    private static String adapter(String top, String loginExtra, String orderExtra) {
        return """
                {"schemaVersion":1,%s
                 "features":[],
                 "steps":[{"name":"login","method":"POST","path":"/login","body":{"user":"tester"}%s},
                          {"name":"order","method":"POST","path":"/api/orders","body":{"id":"$id"}%s}],
                 "observe":[{"name":"orders","path":"/api/orders"}],
                 "inputSchema":{"type":"object","properties":{"id":{"type":"string"}}}}""".formatted(top, loginExtra, orderExtra);
    }

    private static final String SAVE = ",\"save\":{\"token\":\"data.accessToken\"}";
    private static final String AUTH = "\"headers\":{\"Authorization\":\"Bearer {saved.token}\"},";

    @Test
    void 로그인_응답의_값을_저장해_공통_헤더에_쓴다() {
        ParseResult<Adapter> a = Adapter.parse(adapter(AUTH, SAVE, ""));
        assertTrue(a.ok(), a.errors().toString());
        assertEquals(Map.of("Authorization", "Bearer {saved.token}"), a.value().headers());
        assertEquals(Map.of("token", "data.accessToken"), a.value().steps().get(0).save());
        List<Adapter.Call> calls = a.value().calls(JsonMapper.builder().build().readTree("{\"id\":\"O1\"}")).value();
        assertEquals(Map.of("token", "data.accessToken"), calls.get(0).save(), "저장할 값은 요청과 함께 관측 프로그램으로 간다");
    }

    @Test
    void 저장한_값은_뒤_단계의_경로와_본문에서도_쓰고_입력값으로_풀지_않는다() {
        String json = adapter("", ",\"save\":{\"cartId\":\"id\"}", "").replace("\"path\":\"/api/orders\",\"body\":{\"id\":\"$id\"}",
                "\"path\":\"/api/carts/{saved.cartId}/orders\",\"body\":{\"id\":\"$id\",\"cart\":\"$saved.cartId\"}");
        ParseResult<Adapter> a = Adapter.parse(json);
        assertTrue(a.ok(), a.errors().toString());
        ParseResult<List<Adapter.Call>> calls = a.value().calls(JsonMapper.builder().build().readTree("{\"id\":\"O1\"}"));
        assertTrue(calls.ok(), calls.errors().toString());
        assertEquals("/api/carts/{saved.cartId}/orders", calls.value().get(1).path());
        assertEquals("$saved.cartId", calls.value().get(1).body().get("cart").asString());
        assertEquals("O1", calls.value().get(1).body().get("id").asString());
    }

    @Test
    void 저장한_적_없는_값을_쓰면_어디에_save를_적을지_알려_준다() {
        ParseResult<Adapter> noSave = Adapter.parse(adapter(AUTH, "", ""));
        assertFalse(noSave.ok());
        assertTrue(noSave.errors().toString().contains("saved.token"), noSave.errors().toString());
        // 저장하는 단계보다 앞에서 쓰는 것도 안 된다.
        ParseResult<Adapter> early = Adapter.parse(adapter("", ",\"headers\":{\"X-Token\":\"{saved.token}\"}" + SAVE, ""));
        assertFalse(early.ok());
        assertTrue(early.errors().toString().contains("앞 단계에서 저장한 적이 없다"), early.errors().toString());
        assertFalse(Adapter.parse(adapter("", ",\"save\":{\"token\":\"data..x\"}", "")).ok());
    }

    private static final String PER_ITEM = """
            {"schemaVersion":1,
             "steps":[{"name":"order","method":"POST","path":"/api/orders","forEach":"$orders","body":{"qty":"$item.qty"},
                       "save":{"orderId":"id"},"saveKey":"$item.ref"},
                      {"name":"cancel","method":"POST","path":"/api/orders/{saved.orderId[item]}/cancel","forEach":"$cancels",
                       "body":{"order":"$saved.orderId[item]"},"headers":{"X-Order":"{saved.orderId[item]}"}}],
             "observe":[{"name":"orders","path":"/api/orders"}],"inputSchema":{"type":"object"}}""";

    @Test
    void 반복_항목마다_서버가_만든_값을_따로_저장하고_뒤에서_골라_쓴다() {
        ParseResult<Adapter> a = Adapter.parse(PER_ITEM);
        assertTrue(a.ok(), a.errors().toString());
        List<Adapter.Call> calls = a.value().calls(JsonMapper.builder().build().readTree(
                "{\"orders\":[{\"ref\":\"A\",\"qty\":1},{\"ref\":\"B\",\"qty\":2}],\"cancels\":[\"B\"]}")).value();
        assertEquals(Map.of("orderId[A]", "id"), calls.get(0).save());
        assertEquals(Map.of("orderId[B]", "id"), calls.get(1).save());
        assertEquals("/api/orders/{saved.orderId[B]}/cancel", calls.get(2).path());
        assertEquals("$saved.orderId[B]", calls.get(2).body().get("order").asString());
        assertEquals("{saved.orderId[B]}", calls.get(2).headers().get("X-Order"));
    }

    @Test
    void 열쇠를_붙여_저장한_값과_그냥_저장한_값을_섞어_쓰면_알려_준다() {
        ParseResult<Adapter> noKey = Adapter.parse(PER_ITEM.replace(",\"saveKey\":\"$item.ref\"", ""));
        assertFalse(noKey.ok());
        assertTrue(noKey.errors().toString().contains("saveKey"), noKey.errors().toString());
        ParseResult<Adapter> plainUse = Adapter.parse(PER_ITEM.replace("{saved.orderId[item]}/cancel", "{saved.orderId}/cancel"));
        assertFalse(plainUse.ok());
        assertTrue(plainUse.errors().toString().contains("열쇠를 붙여"), plainUse.errors().toString());
        assertFalse(Adapter.parse(PER_ITEM.replace("\"saveKey\":\"$item.ref\"", "\"saveKey\":\"ref\"")).ok());
        // 열쇠 값은 입력에서 오고 형식이 좁다.
        assertFalse(Adapter.parse(PER_ITEM).value().calls(JsonMapper.builder().build().readTree(
                "{\"orders\":[{\"ref\":\"a b\",\"qty\":1}],\"cancels\":[]}")).ok());
    }

    @Test
    void 요청을_깨뜨리거나_줄을_바꾸는_헤더는_받지_않는다() {
        assertTrue(Adapter.parse(adapter("\"headers\":{\"X-Api-Key\":\"test-key\"},", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"headers\":{\"Host\":\"other\"},", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"headers\":{\"Content-Length\":\"3\"},", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"headers\":{\"X-A\":\"a\\r\\nX-B: b\"},", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"headers\":{\"X A\":\"a\"},", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"headers\":[\"X-A\"],", "", "")).ok());
        assertFalse(Adapter.parse(adapter("", "", ",\"headers\":{\"X-A\":5}")).ok());
    }

    @Test
    void 입력_이름으로_saved는_쓸_수_없다() {
        assertFalse(Adapter.parse(adapter("", "", "").replace("\"id\":{\"type\":\"string\"}", "\"saved\":{\"type\":\"object\"}")).ok());
    }

    @Test
    void 앱_환경변수와_함께_띄울_서비스를_적는다() {
        ParseResult<Adapter> a = Adapter.parse(adapter("""
                "env":{"DB_URL":"jdbc:postgresql://db:5432/app"},
                "services":[{"name":"db","image":"postgres:16-alpine","port":5432,"env":{"POSTGRES_PASSWORD":"test-only"}}],""", "", ""));
        assertTrue(a.ok(), a.errors().toString());
        assertEquals("jdbc:postgresql://db:5432/app", a.value().env().get("DB_URL"));
        Adapter.Service db = a.value().services().get(0);
        assertEquals("db", db.name());
        assertEquals("postgres:16-alpine", db.image());
        assertEquals(5432, db.port());
        assertEquals(Map.of("POSTGRES_PASSWORD", "test-only"), db.env());
        assertTrue(Adapter.parse(adapter("", "", "")).value().services().isEmpty(), "적지 않으면 아무것도 띄우지 않는다");
    }

    @Test
    void JVM을_바꾸는_환경변수와_이상한_서비스_이름은_거절한다() {
        assertFalse(Adapter.parse(adapter("\"env\":{\"JAVA_TOOL_OPTIONS\":\"-javaagent:/x.jar\"},", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"env\":{\"lower\":\"x\"},", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"env\":{\"A\":\"line1\\nline2\"},", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"services\":[{\"name\":\"DB\",\"image\":\"postgres:16\"}],", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"services\":[{\"name\":\"db\",\"image\":\"--privileged\"}],", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"services\":[{\"name\":\"db\",\"image\":\"pg\",\"port\":0}],", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"services\":[{\"name\":\"db\",\"image\":\"pg\"},{\"name\":\"db\",\"image\":\"pg\"}],", "", "")).ok());
        assertFalse(Adapter.parse(adapter("\"services\":[{\"name\":\"db\",\"image\":\"pg\",\"volumes\":[\"/:/host\"]}],", "", "")).ok());
    }
}
