package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

class SchemaRandomGeneratorTest {
    static final Path STOCKROOM = Path.of(System.getProperty("mergeguard.lab"), "stockroom-src", "mergeguard", "adapter.json");

    @Test
    void 같은_시드면_같은_결과이고_다른_시드면_다르다() throws Exception {
        AdapterKind kind = AdapterKind.load(STOCKROOM);
        assertEquals(kind.random(5, 42L), kind.random(5, 42L));
        assertNotEquals(kind.random(5, 42L), kind.random(5, 43L));
        assertEquals("random-schema-v1", kind.randomVersion());
    }

    @Test
    void 만든_입력은_연결_파일의_입력_검사를_모두_통과한다() throws Exception {
        AdapterKind kind = AdapterKind.load(STOCKROOM);
        for (long seed = 1; seed <= 200; seed++) {
            byte[] raw = kind.random(5, seed).getBytes(StandardCharsets.UTF_8);
            ImportReport r = ProposalImporter.read(raw, kind, 5);
            assertEquals(0, r.invalidCount(), "seed " + seed + " " + r.rejected());
            assertEquals(5, r.attempted());
        }
    }

    @Test
    void 같은_패턴의_번호는_같은_후보에서_골라_서로_가리킬_수_있다() throws Exception {
        AdapterKind kind = AdapterKind.load(STOCKROOM);
        int inputs = 0;
        int withHit = 0;
        for (long seed = 1; seed <= 100; seed++) {
            for (JsonNode in : Json.MAPPER.readTree(kind.random(5, seed))) {
                Set<String> orders = new HashSet<>();
                in.path("values").path("orders").forEach(o -> orders.add(o.path("id").asString()));
                boolean hit = false;
                for (JsonNode c : in.path("values").path("cancels")) {
                    hit |= orders.contains(c.asString());
                }
                inputs++;
                withHit += hit ? 1 : 0;
            }
        }
        // 전부도 아니고 전무도 아니어야 한다: 있는 주문을 취소하는 입력과 없는 주문을 취소하는 입력이 섞인다.
        assertTrue(withHit > inputs / 10 && withHit < inputs, withHit + "/" + inputs);
    }

    @Test
    void 서로_달라야_하는_목록은_후보가_모자라서_짧아지지_않는다() {
        JsonNode schema = Json.MAPPER.readTree("""
                {"type":"object","required":["ids","refs","few"],"properties":{
                  "ids":{"type":"array","minItems":5,"maxItems":8,"uniqueItems":true,"items":{"type":"string","pattern":"^U[0-9]{1,3}$"}},
                  "refs":{"type":"array","minItems":21,"maxItems":25,"uniqueItems":true,"items":{"$ref":"#/$defs/id"}},
                  "few":{"type":"array","minItems":3,"maxItems":3,"uniqueItems":true,"items":{"type":"string","pattern":"^[ab]$"}}},
                 "$defs":{"id":{"type":"string","pattern":"^R[0-9]{2}$"}}}""");
        for (long seed = 1; seed <= 40; seed++) {
            for (JsonNode in : Json.MAPPER.readTree(SchemaRandomGenerator.generate(schema, 5, seed))) {
                for (String name : new String[] {"ids", "refs"}) {
                    JsonNode arr = in.path("values").path(name);
                    Set<String> distinct = new HashSet<>();
                    arr.forEach(x -> distinct.add(x.asString()));
                    assertEquals(arr.size(), distinct.size(), "seed " + seed + " " + name);
                    int min = schema.path("properties").path(name).path("minItems").asInt();
                    int max = schema.path("properties").path(name).path("maxItems").asInt();
                    assertTrue(arr.size() >= min && arr.size() <= max, "seed " + seed + " " + name + " " + arr.size());
                }
                // 패턴이 만들 수 있는 값이 둘뿐이면 셋을 채우지 못한다. 범위를 벗어나 채우지 않고 끝난다.
                assertEquals(2, in.path("values").path("few").size());
            }
        }
    }

    @Test
    void 범위와_선택지와_참조를_읽는다() {
        JsonNode schema = Json.MAPPER.readTree("""
                {"type":"object","required":["n","grade","flag","pair","m"],"properties":{
                  "n":{"type":"integer","minimum":-3,"maximum":3},
                  "m":{"type":"integer","exclusiveMinimum":10,"exclusiveMaximum":13,"multipleOf":2},
                  "grade":{"enum":["A","B"]},
                  "flag":{"type":"boolean"},
                  "pair":{"type":"array","minItems":2,"maxItems":2,"uniqueItems":true,"items":{"$ref":"#/$defs/id"}},
                  "opt":{"const":"x"}},
                 "$defs":{"id":{"type":"string","pattern":"^[A-C]$"}}}""");
        Set<Long> ns = new HashSet<>();
        boolean optSeen = false;
        boolean optMissing = false;
        for (long seed = 0; seed < 60; seed++) {
            for (JsonNode in : Json.MAPPER.readTree(SchemaRandomGenerator.generate(schema, 3, seed))) {
                JsonNode v = in.get("values");
                ns.add(v.get("n").asLong());
                assertEquals(12, v.get("m").asLong());
                assertTrue(Set.of("A", "B").contains(v.get("grade").asString()));
                assertTrue(v.get("flag").isBoolean());
                assertTrue(v.get("pair").size() <= 2);
                if (v.get("pair").size() == 2) {
                    assertNotEquals(v.get("pair").get(0), v.get("pair").get(1));
                }
                optSeen |= v.has("opt");
                optMissing |= !v.has("opt");
            }
        }
        assertEquals(Set.of(-3L, -2L, -1L, 0L, 1L, 2L, 3L), ns);
        assertTrue(optSeen && optMissing);
    }

    @Test
    void 패턴에_맞는_글자를_만든다() {
        SplittableRandom rng = new SplittableRandom(7);
        for (String p : new String[] {"^P[0-9]{1,3}$", "^(user|admin)-\\d{2}$", "[a-z]+@[a-z]{2,}\\.com", "^R(0[1-9]|[1-9][0-9])$",
                "^[A-Za-z_][\\w-]*$", "^a?b*c+$", "^(?:x|y){3}$", "^\\$\\d+\\.\\d{2}$"}) {
            Pattern re = Pattern.compile(p);
            for (int i = 0; i < 200; i++) {
                String s = PatternSampler.sample(p, rng);
                assertTrue(re.matcher(s).matches(), p + " -> " + s);
            }
        }
    }

    @Test
    void 읽을_수_없는_패턴은_조용히_넘어가지_않는다() {
        SplittableRandom rng = new SplittableRandom(7);
        for (String p : new String[] {"^(?=a)b$", "[^a]", "(a)\\1", "\\p{L}+", "a{2", "(ab"}) {
            assertThrows(IllegalArgumentException.class, () -> PatternSampler.sample(p, rng), p);
        }
        JsonNode schema = Json.MAPPER.readTree("{\"type\":\"object\",\"required\":[\"x\"],\"properties\":{\"x\":{\"type\":\"string\",\"pattern\":\"[^a]\"}}}");
        assertThrows(IllegalArgumentException.class, () -> SchemaRandomGenerator.generate(schema, 1, 1L));
    }
}
