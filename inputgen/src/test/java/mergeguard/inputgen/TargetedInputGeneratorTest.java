package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

class TargetedInputGeneratorTest {
    private static final JsonNode SCHEMA = Json.MAPPER.readTree(Path.of("../examples/input.schema.json").toFile());

    /** 주문 목록과, 주문 번호를 가리키는 두 목록이 있는 입력(직접 등록 프로젝트 꼴). */
    private static final String CUSTOM_SCHEMA = """
            {"type":"object","properties":{
              "stock":{"type":"integer","minimum":0,"maximum":1000},
              "orders":{"type":"array","items":{"type":"object","properties":{
                 "id":{"type":"string","pattern":"^O[0-9]{1,3}$"},"qty":{"type":"integer","minimum":1,"maximum":1000}}}},
              "cancels":{"type":"array","maxItems":20,"items":{"type":"string","pattern":"^O[0-9]{1,3}$"}},
              "confirms":{"type":"array","maxItems":20,"items":{"type":"string","pattern":"^O[0-9]{1,3}$"}}}}""";
    private static final String CUSTOM_BASE = """
            {"stock":10,"orders":[{"id":"O1","qty":6},{"id":"O2","qty":3}],"cancels":["O1"],"confirms":[]}""";

    @Test
    void 같은_시드면_같은_결과이고_모두_유효하며_서로_다르다() {
        for (Domain d : Domain.values()) {
            String one = TargetedInputGenerator.generate(d, SCHEMA, TargetedInputGenerator.Hints.NONE, 5, 42);
            assertEquals(one, TargetedInputGenerator.generate(d, SCHEMA, TargetedInputGenerator.Hints.NONE, 5, 42));
            ImportReport r = ProposalImporter.read(one.getBytes(java.nio.charset.StandardCharsets.UTF_8), d, 5);
            assertEquals(5, r.valid().size(), d + ": " + r.rejected());
        }
    }

    @Test
    void 공지는_두_대상_목록이_겹치는_입력을_먼저_만든다() {
        JsonNode arr = Json.MAPPER.readTree(TargetedInputGenerator.generate(Domain.NOTICE, SCHEMA,
                new TargetedInputGenerator.Hints(Set.of("department"), Set.of("keyword"), List.of()), 3, 7));
        for (JsonNode c : arr) {
            Set<String> dep = new java.util.TreeSet<>();
            c.get("department").forEach(n -> dep.add(n.asString()));
            boolean shared = false;
            for (JsonNode k : c.get("keyword")) {
                shared |= dep.contains(k.asString());
            }
            assertTrue(shared, "department와 keyword가 겹쳐야 한다: " + c);
            assertTrue(c.get("students").size() >= c.get("department").size());
        }
    }

    @Test
    void 예약은_맞닿는_경계와_연장_구간_안쪽을_만든다() {
        boolean adjacent = false;
        boolean insideExtension = false;
        for (long seed = 1; seed <= 5; seed++) {
            for (JsonNode c : Json.MAPPER.readTree(TargetedInputGenerator.generate(Domain.BOOKING, SCHEMA,
                    TargetedInputGenerator.Hints.NONE, 8, seed))) {
                long end = c.get("existing").get("end").asLong();
                long start = c.get("newBooking").get("start").asLong();
                adjacent |= start == end;
                insideExtension |= start > end && start < end + c.get("extendMinutes").asLong();
            }
        }
        assertTrue(adjacent, "새 예약이 기존 예약 끝에 맞닿는 입력");
        assertTrue(insideExtension, "새 예약이 연장될 구간 안에서 시작하는 입력");
    }

    @Test
    void 목록_두_개가_같은_주문을_함께_가리키게_하고_값을_서로_맞춘다() {
        List<TargetedInputGenerator.Candidate> list = TargetedInputGenerator.generate(Json.MAPPER.readTree(CUSTOM_SCHEMA),
                (ObjectNode) Json.MAPPER.readTree(CUSTOM_BASE),
                new TargetedInputGenerator.Hints(Set.of("cancels"), Set.of("confirms"), List.of()), 6, 1, v -> true);
        assertEquals(6, list.size());
        TargetedInputGenerator.Candidate first = list.get(0);
        assertEquals("overlap", first.strategy());
        assertEquals(first.values().get("cancels"), first.values().get("confirms"));
        assertEquals("O1", first.values().get("cancels").get(0).asString(), "주문 목록에 있는 번호를 쓴다");
        assertTrue(first.reason().contains("cancels") && first.reason().contains("confirms"), first.reason());
        assertTrue(list.stream().anyMatch(c -> c.strategy().equals("touch")), "정수를 서로 맞춘 후보도 섞인다");
        assertFalse(list.stream().anyMatch(c -> c.values().toString().equals(Json.MAPPER.readTree(CUSTOM_BASE).toString())),
                "출발 입력 그대로는 내지 않는다");
    }

    @Test
    void 한_묶음_안의_금액끼리도_맞춘다() {
        String schema = """
                {"type":"object","properties":{"orders":{"type":"array","items":{"type":"object","properties":{
                  "id":{"type":"string","pattern":"^O[0-9]{1,3}$"},
                  "price":{"type":"integer","minimum":1,"maximum":1000000},
                  "coupon":{"type":"integer","minimum":0,"maximum":1000000},
                  "points":{"type":"integer","minimum":0,"maximum":1000000}}}}}}""";
        String base = "{\"orders\":[{\"id\":\"O1\",\"price\":10000,\"coupon\":3000,\"points\":2000}]}";
        List<TargetedInputGenerator.Candidate> list = TargetedInputGenerator.generate(Json.MAPPER.readTree(schema),
                (ObjectNode) Json.MAPPER.readTree(base),
                new TargetedInputGenerator.Hints(Set.of("coupon", "price"), Set.of("points", "price"), List.of(409L)), 6, 3, v -> true);
        boolean together = false;
        for (TargetedInputGenerator.Candidate c : list) {
            JsonNode o = c.values().get("orders").get(0);
            assertEquals("touch", c.strategy(), "변경에 적힌 숫자보다 값을 서로 맞춘 것이 먼저다: " + c.reason());
            together |= o.get("coupon").asLong() + o.get("points").asLong() >= o.get("price").asLong();
        }
        assertTrue(together, "쿠폰과 포인트를 합치면 가격에 닿는 입력이 있어야 한다: " + list);
    }

    @Test
    void 상황_이름은_서로_다르고_무엇을_맞췄는지_말한다() {
        var hints = new TargetedInputGenerator.Hints(Set.of("cancels", "stock"), Set.of("confirms", "orders"), List.of(10L, 11L));
        List<String> titles = TargetedInputGenerator.generate(Json.MAPPER.readTree(CUSTOM_SCHEMA),
                (ObjectNode) Json.MAPPER.readTree(CUSTOM_BASE), hints, 20, 1, v -> true).stream().map(TargetedInputGenerator.Candidate::title).toList();
        assertEquals(20, titles.size());
        assertEquals(20, Set.copyOf(titles).size(), titles.toString());
        assertEquals("cancels, confirms 모두 O1", titles.get(0));
        assertTrue(titles.stream().anyMatch(t -> t.matches("(stock = orders\\[\\d]\\.qty|orders\\[\\d]\\.qty = stock)( [+-] 1)? \\(\\d+\\)")), titles.toString());
        for (Domain d : Domain.values()) {
            List<String> t = TargetedInputGenerator.candidates(d, SCHEMA, TargetedInputGenerator.Hints.NONE, 20, 7).stream()
                    .map(TargetedInputGenerator.Candidate::title).toList();
            assertEquals(t.size(), Set.copyOf(t).size(), t.toString());
        }
    }

    private static final String FLAT_SCHEMA = """
            {"type":"object","properties":{"productId":{"type":"string"},"orderId":{"type":"string"},
              "qty":{"type":"integer"},"stock":{"type":"integer"}}}""";
    private static final String FLAT_BASE = "{\"productId\":\"1\",\"orderId\":\"1\",\"qty\":1,\"stock\":1}";
    private static final TargetedInputGenerator.Hints FLAT_HINTS =
            new TargetedInputGenerator.Hints(Set.of("qty", "stock"), Set.of("qty", "stock"), List.of(10L));

    private static TargetedInputGenerator.Outcome flat(int k, List<TargetedInputGenerator.Tried> tried) {
        return TargetedInputGenerator.generate(Json.MAPPER.readTree(FLAT_SCHEMA), (ObjectNode) Json.MAPPER.readTree(FLAT_BASE),
                FLAT_HINTS, k, 1, v -> true, tried);
    }

    @Test
    void 값_하나만_옮길_때는_크기_순서가_뒤집히는_값도_함께_옮긴다() {
        // 양식이 만든 입력(정수가 모두 1)에서 qty만 10으로 올리면 재고보다 많은 주문이라 모든 버전이 거절한다(4차 점검에서 5개 중 4개가 그랬다).
        List<TargetedInputGenerator.Candidate> list = flat(5, List.of()).list();
        assertEquals(5, list.size());
        long crossed = list.stream().filter(c -> c.values().get("qty").asLong() > c.values().get("stock").asLong()).count();
        assertEquals(1, crossed, "수량이 재고를 넘는 것은 일부러 맞닿게 한 하나뿐이다: " + list);
        TargetedInputGenerator.Candidate ten = list.stream().filter(c -> c.strategy().equals("constant")).findFirst().orElseThrow();
        assertEquals(ten.values().get("qty"), ten.values().get("stock"), "같던 두 값은 함께 옮긴다");
        assertTrue(ten.title().contains("도 함께") && ten.reason().contains("크기 순서"), ten.title() + " / " + ten.reason());
        assertEquals(5, list.stream().map(TargetedInputGenerator.Candidate::title).distinct().count());
    }

    @Test
    void 지난_점검에서_모든_버전이_거절한_순서는_다시_만들지_않는다() {
        List<TargetedInputGenerator.Candidate> first = flat(5, List.of()).list();
        List<TargetedInputGenerator.Tried> tried = first.stream()
                .map(c -> new TargetedInputGenerator.Tried(c.values(), c.values().get("qty").asLong() > c.values().get("stock").asLong())).toList();
        TargetedInputGenerator.Outcome next = flat(5, tried);
        assertFalse(next.list().isEmpty());
        assertEquals(List.of("qty > stock"), next.learned());
        assertTrue(next.avoided() > 0);
        for (TargetedInputGenerator.Candidate c : next.list()) {
            assertTrue(c.values().get("qty").asLong() <= c.values().get("stock").asLong(), c.title());
            assertTrue(first.stream().noneMatch(f -> f.values().equals(c.values())), "이미 돌려 본 입력은 다시 내지 않는다: " + c.title());
        }
        // 키 순서만 다른 같은 입력도 이미 돌려 본 것으로 본다.
        var reordered = new TargetedInputGenerator.Tried(Json.MAPPER.readTree("{\"stock\":2,\"qty\":1,\"orderId\":\"1\",\"productId\":\"1\"}"), false);
        assertTrue(flat(5, List.of(reordered)).list().stream().noneMatch(c -> c.values().get("stock").asLong() == 2 && c.values().get("qty").asLong() == 1));
        // 같은 순서로 거절되지 않은 입력이 하나라도 있으면 그 순서는 다시 쓴다. 모양이 다른 지난 입력은 건너뛴다.
        List<TargetedInputGenerator.Tried> mixed = new java.util.ArrayList<>(tried);
        mixed.add(new TargetedInputGenerator.Tried(Json.MAPPER.readTree("{\"productId\":\"1\",\"orderId\":\"1\",\"qty\":7,\"stock\":3}"), false));
        mixed.add(new TargetedInputGenerator.Tried(Json.MAPPER.readTree("{\"other\":[1,2]}"), true));
        assertEquals(List.of(), flat(5, mixed).learned());
        assertEquals(flat(5, tried).list(), flat(5, tried).list(), "같은 지난 결과면 같은 목록");
    }

    @Test
    void 유효하지_않은_후보는_버리고_다음_후보를_쓴다() {
        List<TargetedInputGenerator.Candidate> list = TargetedInputGenerator.generate(Json.MAPPER.readTree(CUSTOM_SCHEMA),
                (ObjectNode) Json.MAPPER.readTree(CUSTOM_BASE), TargetedInputGenerator.Hints.NONE, 4, 1,
                v -> v.get("confirms").isEmpty());
        assertEquals(4, list.size());
        assertTrue(list.stream().allMatch(c -> c.values().get("confirms").isEmpty()));
    }

    @Test
    void 변경에서_닿는_항목과_숫자를_뽑는다() {
        String a = "--- a/X.java\n+++ b/X.java\n@@ -10,2 +10,3 @@\n+    if (extendMinutes > 90) { cancelIt(id); }\n context 777\n";
        String b = "+++ b/Y.java\n-    confirm(order);\n+    confirmAll(orders, 30);\n";
        TargetedInputGenerator.Hints h = DiffHints.from(a, b,
                Json.MAPPER.readTree("{\"extendMinutes\":5,\"cancels\":[],\"confirms\":[],\"orders\":[{\"qty\":1}]}"));
        assertEquals(Set.of("extendMinutes", "cancels"), h.sideA());
        assertEquals(Set.of("confirms", "orders"), h.sideB());
        assertEquals(List.of(90L, 30L), h.constants(), "바뀐 줄의 숫자만. 위치 줄과 문맥 줄은 뺀다");
    }
}
