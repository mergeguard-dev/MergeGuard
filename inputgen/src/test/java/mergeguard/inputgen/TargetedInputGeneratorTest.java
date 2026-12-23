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
