package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class RandomInputGeneratorTest {

    @Test
    void 같은_시드는_같은_입력을_다른_시드는_다른_입력을_만든다() {
        for (Domain d : Domain.values()) {
            assertEquals(RandomInputGenerator.generate(d, 5, 20261218L), RandomInputGenerator.generate(d, 5, 20261218L));
            assertNotEquals(RandomInputGenerator.generate(d, 5, 1L), RandomInputGenerator.generate(d, 5, 2L));
        }
    }

    @Test
    void 만든_입력은_가져오기_검사를_통과하고_K개다() {
        for (Domain d : Domain.values()) {
            for (long seed = 0; seed < 200; seed++) {
                String json = RandomInputGenerator.generate(d, 5, seed);
                ImportReport r = ProposalImporter.read(json.getBytes(StandardCharsets.UTF_8), d, 5);
                assertEquals(5, r.attempted(), d + " seed " + seed);
                assertEquals(0, r.invalidCount(), d + " seed " + seed + " " + r.rejected());
                assertEquals(5, r.valid().size() + r.duplicateCount(), d + " seed " + seed);
            }
        }
    }

    @Test
    void caseId는_순서_번호만_가지고_허용된_필드만_쓴다() {
        JsonNode arr = JsonMapper.builder().build().readTree(RandomInputGenerator.generate(Domain.NOTICE, 3, 7L));
        assertEquals("random-01", arr.get(0).get("caseId").asString());
        assertEquals("random-03", arr.get(2).get("caseId").asString());
        Set<String> fields = new HashSet<>();
        arr.get(0).properties().forEach(e -> fields.add(e.getKey()));
        assertEquals(Set.of("caseId", "domain", "noticeId", "students", "department", "keyword"), fields);
    }

    @Test
    void 공지_입력은_스키마_범위를_넓게_쓴다() {
        int maxRoster = 0;
        int minRoster = Integer.MAX_VALUE;
        boolean emptyGroup = false;
        JsonMapper m = JsonMapper.builder().build();
        for (long seed = 0; seed < 100; seed++) {
            for (JsonNode n : m.readTree(RandomInputGenerator.generate(Domain.NOTICE, 5, seed))) {
                int size = n.get("students").size();
                maxRoster = Math.max(maxRoster, size);
                minRoster = Math.min(minRoster, size);
                emptyGroup |= n.get("department").isEmpty() || n.get("keyword").isEmpty();
            }
        }
        assertTrue(minRoster <= 5 && maxRoster >= 90, minRoster + ".." + maxRoster);
        assertTrue(emptyGroup);
    }

    @Test
    void 예약_입력은_두_순서를_모두_쓴다() {
        Set<String> orders = new HashSet<>();
        JsonMapper m = JsonMapper.builder().build();
        for (long seed = 0; seed < 20; seed++) {
            for (JsonNode n : m.readTree(RandomInputGenerator.generate(Domain.BOOKING, 5, seed))) {
                orders.add(n.get("order").toString());
            }
        }
        assertEquals(2, orders.size(), orders.toString());
    }
}
