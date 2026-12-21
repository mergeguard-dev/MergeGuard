package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ScoreTest {

    static Map<String, String> r(String caseId, String method, String prediction, String label, String first,
            int attempted, int invalid, int duplicate, int failed, String notes) {
        Map<String, String> m = new LinkedHashMap<>();
        for (String h : RunsCsv.HEADER) {
            m.put(h, "");
        }
        m.put("run_id", caseId + "-" + method);
        m.put("case_id", caseId);
        m.put("method", method);
        m.put("prediction", prediction);
        m.put("final_label", label);
        m.put("first_reproduction_ms", first);
        m.put("attempted", String.valueOf(attempted));
        m.put("invalid", String.valueOf(invalid));
        m.put("duplicate", String.valueOf(duplicate));
        m.put("run_failed", String.valueOf(failed));
        m.put("notes", notes);
        m.put("rule_version", "notice@test");
        return m;
    }

    @Test
    void 방식별_발견율_오탐_미판정과_실행_불가율을_센다() {
        List<Map<String, String>> rows = new ArrayList<>();
        rows.add(r("c1", "AI", "POSITIVE", "CONFLICT", "3000", 5, 1, 0, 0, ""));
        rows.add(r("c2", "AI", "NEGATIVE", "CONFLICT", "", 5, 0, 1, 0, ""));
        rows.add(r("c3", "AI", "POSITIVE", "CONFLICT", "1000", 5, 0, 0, 1, ""));
        rows.add(r("n1", "AI", "POSITIVE", "NORMAL", "500", 5, 0, 0, 0, ""));
        rows.add(r("n2", "AI", "INCONCLUSIVE", "NORMAL", "", 5, 0, 0, 2, ""));
        rows.add(r("c1", "EXISTING", "NEGATIVE", "CONFLICT", "", 0, 0, 0, 0, ""));
        Score.Report rep = Score.compute(rows);
        Score.MethodScore ai = rep.methods().get(Method.AI);
        assertEquals(3, ai.conflictCases());
        assertEquals(2, ai.found());
        assertEquals(1, ai.missed());
        assertEquals(0, ai.conflictInconclusive());
        assertEquals(2, ai.normalCases());
        assertEquals(0, ai.normalCorrect());
        assertEquals(1, ai.falsePositives());
        assertEquals(1, ai.normalInconclusive());
        assertTrue(ai.provisional());
        assertEquals(25, ai.attempted());
        assertEquals(1, ai.invalid());
        assertEquals(1, ai.duplicate());
        assertEquals(3, ai.runFailed());
        assertEquals(5.0 / 25, ai.unexecutableRate(), 1e-9);
        assertEquals(2000.0, ai.medianFirstReproductionMs(), 1e-9); // 발견한 충돌 2건(3000, 1000)만
        Score.MethodScore ex = rep.methods().get(Method.EXISTING);
        assertNull(ex.unexecutableRate()); // 추가 입력 없음 = 해당 없음
        assertNull(ex.medianFirstReproductionMs());
        assertFalse(ex.provisional());
    }

    @Test
    void 라벨이_비었거나_이상하면_오류로_보고한다() {
        Score.Report rep = Score.compute(List.of(r("c1", "AI", "POSITIVE", "", "1", 5, 0, 0, 0, ""),
                r("c2", "AI", "POSITIVE", "MAYBE", "1", 5, 0, 0, 0, "")));
        assertEquals(2, rep.problems().size());
    }

    @Test
    void 같은_유효_개수_보조_결과는_notes에서_읽는다() {
        Score.Report rep = Score.compute(List.of(
                r("c1", "AI", "POSITIVE", "CONFLICT", "1", 5, 0, 0, 0, "equal_valid_prediction=NEGATIVE; equal_valid_m=3"),
                r("c1", "RANDOM", "NEGATIVE", "CONFLICT", "", 5, 0, 0, 0, "equal_valid_prediction=NEGATIVE; equal_valid_m=3")));
        assertEquals(0, rep.equalValid().get(Method.AI).found());
        assertEquals(1, rep.methods().get(Method.AI).found());
    }

    @Test
    void 사례별_차이를_센다() {
        Score.Report rep = Score.compute(List.of(
                r("c1", "EXISTING", "NEGATIVE", "CONFLICT", "", 0, 0, 0, 0, ""),
                r("c1", "RANDOM", "NEGATIVE", "CONFLICT", "", 5, 0, 0, 0, ""),
                r("c1", "AI", "POSITIVE", "CONFLICT", "1", 5, 0, 0, 0, ""),
                r("c2", "EXISTING", "NEGATIVE", "CONFLICT", "", 0, 0, 0, 0, ""),
                r("c2", "RANDOM", "POSITIVE", "CONFLICT", "1", 5, 0, 0, 0, ""),
                r("c2", "AI", "POSITIVE", "CONFLICT", "1", 5, 0, 0, 0, "")));
        assertEquals(1, rep.onlyAi());
        assertEquals(0, rep.onlyRandom());
        assertEquals(1, rep.both());
        assertEquals(0, rep.neither());
        assertEquals(2, rep.existingMissedOtherFound());
    }

    @Test
    void 결과를_도메인별로_나눠_센다() {
        Map<String, String> booking = r("b1", "AI", "NEGATIVE", "CONFLICT", "", 5, 0, 0, 0, "");
        booking.put("rule_version", "booking@test");
        Score.Report rep = Score.compute(List.of(r("c1", "AI", "POSITIVE", "CONFLICT", "1", 5, 0, 0, 0, ""), booking));
        assertEquals(1, rep.byDomain().get("notice").get(Method.AI).found());
        assertEquals(0, rep.byDomain().get("booking").get(Method.AI).found());
        assertEquals(1, rep.byDomain().get("booking").get(Method.AI).missed());
        assertEquals(2, rep.methods().get(Method.AI).conflictCases());
    }
}
