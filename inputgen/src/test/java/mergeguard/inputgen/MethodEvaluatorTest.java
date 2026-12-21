package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class MethodEvaluatorTest {

    static InputRun ok(int ordinal, long endMs, tools.jackson.databind.JsonNode run) {
        return new InputRun(ordinal, "in-" + ordinal, 0, RunRecord.of(run), endMs, null);
    }

    static InputRun failed(int ordinal, long endMs, String why) {
        return new InputRun(ordinal, "in-" + ordinal, 3, null, endMs, why);
    }

    @Test
    void 기존_테스트_신호는_버전별_실패로_정한다() {
        assertEquals(Prediction.NEGATIVE, MethodEvaluator.existingSignal(RunRecord.of(RunJson.pass("r"))));
        assertEquals(Prediction.POSITIVE, MethodEvaluator.existingSignal(
                RunRecord.of(RunJson.run("r", "PASS", List.of(), 0, 0, 0, 1))));
        assertEquals(Prediction.INCONCLUSIVE, MethodEvaluator.existingSignal(
                RunRecord.of(RunJson.run("r", "PASS", List.of(), 0, 1, 0, 1))));
        assertEquals(Prediction.INCONCLUSIVE, MethodEvaluator.existingSignal(
                RunRecord.of(RunJson.run("r", "INCONCLUSIVE", List.of(), 0, 0, null, null))));
        assertEquals(Prediction.INCONCLUSIVE, MethodEvaluator.existingSignal(
                RunRecord.of(RunJson.run("r", "TEXT_CONFLICT", List.of()))));
        assertEquals(Prediction.INCONCLUSIVE, MethodEvaluator.existingSignal(null));
    }

    @Test
    void 기존_방식은_한_번의_실행으로_판정한다() {
        MethodOutcome o = MethodEvaluator.existing(ok(1, 900, RunJson.run("r", "PASS", List.of(), 0, 0, 0, 2)));
        assertEquals(Prediction.POSITIVE, o.prediction());
        assertEquals(900L, o.firstReproductionMs());
        MethodOutcome n = MethodEvaluator.existing(ok(1, 900, RunJson.pass("r")));
        assertEquals(Prediction.NEGATIVE, n.prediction());
        assertNull(n.firstReproductionMs());
        assertEquals(Prediction.INCONCLUSIVE, MethodEvaluator.existing(failed(1, 10, "timeout")).prediction());
    }

    @Test
    void 입력_하나라도_MERGE_ONLY면_양성이고_최초_재현_시간은_생성_시간부터_잰다() {
        MethodOutcome o = MethodEvaluator.inputs(1500,
                List.of(ok(1, 1000, RunJson.pass("r1")), ok(2, 2500, RunJson.mergeOnly("r2")),
                        ok(3, 4000, RunJson.mergeOnly("r3"))));
        assertEquals(Prediction.POSITIVE, o.prediction());
        assertEquals(1500L + 2500L, o.firstReproductionMs());
        assertEquals(2, o.firstPositiveValidOrdinal());
        assertEquals(3, o.executed());
        assertEquals(0, o.runFailed());
    }

    @Test
    void 모두_결론이_나고_신규_위반이_없으면_음성() {
        MethodOutcome o = MethodEvaluator.inputs(10, List.of(ok(1, 1, RunJson.pass("a")),
                ok(2, 2, RunJson.run("b", "VIOLATION", List.of("BRANCH_FAILURE", "PRE_EXISTING")))));
        assertEquals(Prediction.NEGATIVE, o.prediction());
        assertNull(o.firstReproductionMs());
        assertNull(o.firstPositiveValidOrdinal());
    }

    @Test
    void 실행이_하나_빠지면_미판정이고_실패_수를_센다() {
        MethodOutcome o = MethodEvaluator.inputs(10, List.of(ok(1, 1, RunJson.pass("a")), failed(2, 2, "exit 3")));
        assertEquals(Prediction.INCONCLUSIVE, o.prediction());
        assertEquals(1, o.runFailed());
        assertEquals(1, o.executed());
    }

    @Test
    void 실행기가_INCONCLUSIVE를_돌려주면_실행_실패다() {
        MethodOutcome o = MethodEvaluator.inputs(10, List.of(new InputRun(1, "x", 3,
                RunRecord.of(RunJson.run("a", "INCONCLUSIVE", List.of(), 0, 0, null, null)), 5, null)));
        assertEquals(Prediction.INCONCLUSIVE, o.prediction());
        assertEquals(1, o.runFailed());
    }

    @Test
    void 실패가_있어도_양성_근거가_있으면_양성이고_실패는_남긴다() {
        MethodOutcome o = MethodEvaluator.inputs(10, List.of(failed(1, 1, "exit 3"), ok(2, 5, RunJson.mergeOnly("b"))));
        assertEquals(Prediction.POSITIVE, o.prediction());
        assertEquals(1, o.runFailed());
        assertEquals(2, o.firstPositiveValidOrdinal());
    }

    @Test
    void 기존_테스트가_병합본에서만_깨지면_입력_방식도_양성이다() {
        MethodOutcome o = MethodEvaluator.inputs(10,
                List.of(ok(1, 7, RunJson.run("a", "PASS", List.of(), 0, 0, 0, 1))));
        assertEquals(Prediction.POSITIVE, o.prediction());
        assertTrue(o.notes().contains("existing_tests=POSITIVE"), o.notes());
    }

    @Test
    void 유효_입력이_없으면_발견하지_못한_것으로_음성이다() {
        MethodOutcome o = MethodEvaluator.inputs(10, List.of());
        assertEquals(Prediction.NEGATIVE, o.prediction());
        assertEquals(0, o.executed());
        assertTrue(o.notes().contains("no_valid_input"), o.notes());
    }

    @Test
    void 같은_유효_개수_보조_판정() {
        MethodOutcome o = MethodEvaluator.inputs(10, List.of(ok(1, 1, RunJson.pass("a")), ok(2, 2, RunJson.pass("b")),
                ok(3, 3, RunJson.mergeOnly("c"))));
        assertEquals(Prediction.NEGATIVE, MethodEvaluator.atValidCount(o, 2));
        assertEquals(Prediction.POSITIVE, MethodEvaluator.atValidCount(o, 3));
        MethodOutcome withFail = MethodEvaluator.inputs(10, List.of(ok(1, 1, RunJson.pass("a")), failed(2, 2, "x")));
        assertEquals(Prediction.NEGATIVE, MethodEvaluator.atValidCount(withFail, 1));
        assertEquals(Prediction.INCONCLUSIVE, MethodEvaluator.atValidCount(withFail, 2));
    }
}
