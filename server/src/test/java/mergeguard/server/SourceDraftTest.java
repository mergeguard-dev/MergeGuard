package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import mergeguard.custom.Adapter;
import mergeguard.verdict.ParseResult;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** AI 없이 소스에서 읽은 주소와 필드로 만드는 연결 파일 초안. */
class SourceDraftTest {
    static final JsonMapper JSON = JsonMapper.builder().build();
    static final List<String> BOTH = List.of("a", "b");

    static AdapterScaffold.Field f(String name, String kind) {
        return new AdapterScaffold.Field(name, kind);
    }

    static AdapterScan.Found shared(String method, String path, AdapterScaffold.Field... body) {
        return new AdapterScan.Found(method, path, "src/main/java/x/C.java", BOTH, List.of(body), null, null);
    }

    static AdapterScan.Found only(String branch, String method, String path, AdapterScaffold.Field... body) {
        return new AdapterScan.Found(method, path, "src/main/java/x/" + branch + ".java", List.of(branch), List.of(body),
                new AdapterScan.Feature("src/main/java/x/" + branch + ".java", null), null);
    }

    static JsonNode ok(SourceDraft.Result r) {
        assertNotNull(r.adapter(), r.note());
        ParseResult<Adapter> a = Adapter.parse(r.adapter().toString());
        assertTrue(a.ok(), a.errors() + "\n" + r.adapter().toPrettyString());
        InputValidator.Checked c = CustomProjects.check(a.value(), r.adapter().path("exampleInput"));
        assertTrue(c.errors().isEmpty(), "예시 입력이 입력 형식에 맞는다: " + c.errors());
        return r.adapter();
    }

    @Test
    void 가리키는_자료를_먼저_만들고_두_브랜치의_요청을_같은_자료에_보낸다() {
        // 찾은 순서는 주문이 먼저다. 주문의 productId가 상품을 가리키므로 상품을 먼저 만들어야 한다
        JsonNode d = ok(SourceDraft.make(List.of(
                shared("POST", "/api/orders", f("id", "string"), f("productId", "string"), f("qty", "integer")), shared("GET", "/api/orders"),
                shared("POST", "/api/products", f("id", "string"), f("stock", "integer")), shared("GET", "/api/products"),
                only("a", "POST", "/api/orders/{id}/cancel"), only("b", "POST", "/api/orders/{id}/confirm")), "a", "b", null, true));
        assertEquals("/api/products", d.path("steps").path(0).path("path").asString());
        assertEquals("$productId", d.path("steps").path(1).path("body").path("productId").asString());
        assertEquals("/api/orders/{item}/cancel", d.path("steps").path(2).path("path").asString());
        assertEquals("CANCEL", d.path("steps").path(2).path("feature").asString());
        assertEquals("[409]", d.path("steps").path(3).path("accept").toString());
        JsonNode v = d.path("exampleInput").path("values");
        assertEquals("{\"productId\":\"P1\",\"stock\":10,\"orders\":[{\"id\":\"O1\",\"qty\":2},{\"id\":\"O2\",\"qty\":3}],\"cancels\":[\"O1\"],\"confirms\":[\"O1\",\"O2\"]}", v.toString());
        assertEquals("products", d.path("observe").path(0).path("name").asString());
    }

    @Test
    void 앱이_붙이는_id는_응답에서_꺼내_쓰고_본문이_있는_요청에는_값을_함께_보낸다() {
        JsonNode d = ok(SourceDraft.make(List.of(
                shared("POST", "/api/orders", f("price", "integer")), shared("GET", "/api/orders"),
                only("a", "POST", "/api/orders/{orderId}/coupon", f("amount", "integer")),
                only("b", "POST", "/api/points", f("orderId", "integer"), f("amount", "integer"))), "a", "b", null, false));
        JsonNode create = d.path("steps").path(0);
        assertEquals("$item.ref", create.path("saveKey").asString());
        assertFalse(create.path("body").has("ref"), "우리끼리 부르는 이름은 앱에 보내지 않는다");
        assertEquals("/api/orders/{saved.orderId[item.order]}/coupon", d.path("steps").path(1).path("path").asString());
        assertEquals("$saved.orderId[item.order]", d.path("steps").path(2).path("body").path("orderId").asString());
        assertFalse(d.toString().contains("409"), "앱이 409를 쓰지 않으면 정상적인 거절이라고 하지 않는다");
    }

    @Test
    void 쓰는_주소가_어떤_프로필에서만_켜지면_그_프로필로_띄운다() {
        AdapterScan.Found probe = new AdapterScan.Found("GET", "/mergeguard/orders", "src/main/java/x/Probe.java", BOTH, List.of(), null, null);
        AdapterScan.Found reset = new AdapterScan.Found("POST", "/mergeguard/reset", "src/main/java/x/Dev.java", BOTH, List.of(), null, null);
        List<AdapterScan.Found> found = List.of(shared("POST", "/api/orders", f("id", "string")), probe, reset, only("a", "POST", "/api/orders/{id}/cancel"));
        java.util.function.Supplier<SourceDraft.Result> made = () -> SourceDraft.make(found, "a", "b", null, false);
        JsonNode d = ok(SourceDraft.withProfile(made.get(), found, java.util.Map.of("src/main/java/x/Probe.java", "mergeguard", "src/main/java/x/Dev.java", "dev")));
        assertEquals("mergeguard", d.path("profile").asString(), "쓰지 않는 주소의 프로필은 보지 않는다");
        assertFalse(SourceDraft.withProfile(made.get(), found, java.util.Map.of()).adapter().has("profile"));
        assertNull(SourceDraft.withProfile(made.get(), found, java.util.Map.of("src/main/java/x/Probe.java", "mergeguard", "src/main/java/x/C.java", "web")).adapter());
    }

    @Test
    void 맞지_않는_저장소면_억지로_만들지_않고_이유를_말한다() {
        AdapterScan.Found create = shared("POST", "/api/orders", f("id", "string"));
        AdapterScan.Found list = shared("GET", "/api/orders");
        AdapterScan.Found cancel = only("a", "POST", "/api/orders/{id}/cancel");
        for (List<AdapterScan.Found> x : List.of(
                List.of(create, list), // 더한 요청이 없음
                List.of(list, cancel), // 자료를 만들 길이 없음
                List.of(create, cancel), // 읽을 목록이 없음
                List.of(create, list, only("a", "POST", "/api/orders/{id}/items/{itemId}")),
                List.of(shared("POST", "/api/orders", f("lines", "array")), list, cancel))) {
            SourceDraft.Result r = SourceDraft.make(x, "a", "b", null, false);
            assertNull(r.adapter());
            assertFalse(r.note().isBlank());
        }
    }

    @Test
    void 규칙은_두_브랜치의_시험에서_지켜진_것만_늘어놓고_모델은_번호로_고른다() {
        List<JsonNode> seen = List.of(
                JSON.readTree("[{\"table\":\"products\",\"rows\":[{\"id\":\"P1\",\"stock\":7}]},{\"table\":\"orders\",\"rows\":[{\"id\":\"O1\",\"productId\":\"P1\",\"qty\":2},{\"id\":\"O2\",\"productId\":\"P1\",\"qty\":30}]}]"),
                JSON.readTree("[{\"table\":\"products\",\"rows\":[{\"id\":\"P1\",\"stock\":5}]},{\"table\":\"empty\",\"rows\":[]}]"));
        JsonNode adapter = JSON.readTree("{\"exampleInput\":{\"values\":{\"productId\":\"P1\",\"stock\":10,\"orders\":[]}}}");
        List<RuleAsk.Option> options = RuleAsk.options(seen, adapter);
        assertEquals(List.of("PRODUCTS_STOCK_NOT_NEGATIVE", "PRODUCTS_STOCK_MAX_STOCK", "PRODUCTS_ID_UNIQUE", "ORDERS_QTY_NOT_NEGATIVE", "ORDERS_ID_UNIQUE"),
                options.stream().map(o -> o.rule().path("id").asString()).toList(), "주문 수량 30은 재고 10을 넘고 상품은 겹치므로 그 규칙은 없다");
        options.forEach(o -> assertTrue(mergeguard.custom.Rule.parse(o.rule()).ok(), o.toString()));

        JsonNode a = RuleAsk.answer(JSON.readTree("{\"picks\":[{\"number\":2,\"why\":\"취소\"},{\"number\":2},{\"number\":99}]}"), options, "재고는 늘 수 없다");
        assertEquals(1, a.path("rules").size(), "겹친 번호와 없는 번호는 버린다");
        assertEquals("재고는 늘 수 없다", a.path("rules").path(0).path("requirement").asString());
        a = RuleAsk.answer(JSON.readTree("{\"picks\":[{\"number\":0},{\"number\":1}]}"), options, "재고는 늘 수 없다");
        assertFalse(a.path("rules").path(0).path("asked").asBoolean(), "맞는 것이 없다고 했으면 사람의 문장을 다른 규칙에 붙이지 않는다");
        assertTrue(RuleAsk.options(List.of(JSON.readTree("[]")), adapter).isEmpty());
    }
}
