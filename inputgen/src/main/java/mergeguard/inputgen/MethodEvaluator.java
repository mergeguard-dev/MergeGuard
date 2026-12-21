package mergeguard.inputgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 실행 결과로 방식별 판정(POSITIVE·NEGATIVE·INCONCLUSIVE)을 정한다. docs/03-evaluation.md 규칙:
 * 시도한 입력 중 병합 후 신규 위반(MERGE_ONLY)이 하나라도 있으면 양성, 필요한 실행을 모두 마치고 없으면 음성,
 * 실행이 빠지면 미판정. 양성 근거가 있는 불완전 실행도 실패 수는 남긴다.
 */
public final class MethodEvaluator {
    private static final List<String> VERSIONS = List.of("BASE", "A", "B", "MERGED");
    private static final Set<String> CONCLUSIVE = Set.of("PASS", "VIOLATION");

    private MethodEvaluator() {
    }

    /**
     * 기존 테스트 신호. 네 버전 모두 팀 테스트 결과가 있어야 한다. BASE·A·B는 통과하고 MERGED에서만 실패하면 양성,
     * 모두 통과하면 음성. BASE·A·B에 실패가 있으면 테스트 이름 단위 비교 없이는 신규 실패인지 알 수 없어 미판정.
     */
    public static Prediction existingSignal(RunRecord r) {
        if (r == null) {
            return Prediction.INCONCLUSIVE;
        }
        for (String v : VERSIONS) {
            RunRecord.TeamTests t = r.teamTests().get(v);
            if (t == null || !("PASSED".equals(t.status()) || "FAILED".equals(t.status()))) {
                return Prediction.INCONCLUSIVE;
            }
        }
        for (String v : VERSIONS.subList(0, 3)) {
            if (r.teamTests().get(v).failed() > 0) {
                return Prediction.INCONCLUSIVE;
            }
        }
        return r.teamTests().get("MERGED").failed() > 0 ? Prediction.POSITIVE : Prediction.NEGATIVE;
    }

    public static MethodOutcome existing(InputRun run) {
        Prediction p = existingSignal(run.record());
        boolean ok = p != Prediction.INCONCLUSIVE;
        String notes = "existing_tests=" + p + reason(run);
        return new MethodOutcome(p, ok ? 1 : 0, ok ? 0 : 1, p == Prediction.POSITIVE ? run.endOffsetMs() : null,
                null, notes, List.of(run));
    }

    public static MethodOutcome inputs(long generationMs, List<InputRun> runs) {
        int executed = 0;
        int failed = 0;
        InputRun firstPositive = null;
        Prediction existing = null;
        List<String> failures = new ArrayList<>();
        for (InputRun run : runs) {
            if (conclusive(run)) {
                executed++;
            } else {
                failed++;
                failures.add(run.label() + ":" + reason(run).replace("; ", ""));
            }
            Prediction s = existingSignal(run.record());
            if (s == Prediction.POSITIVE) {
                existing = Prediction.POSITIVE;
            } else if (s == Prediction.NEGATIVE && existing == null) {
                existing = Prediction.NEGATIVE;
            }
            if (firstPositive == null && positive(run)) {
                firstPositive = run;
            }
        }
        Prediction p;
        if (firstPositive != null) {
            p = Prediction.POSITIVE;
        } else if (failed > 0) {
            p = Prediction.INCONCLUSIVE;
        } else {
            p = Prediction.NEGATIVE;
        }
        StringBuilder notes = new StringBuilder("existing_tests=" + (existing == null ? "NOT_RUN" : existing));
        if (runs.isEmpty()) {
            notes.append("; no_valid_input");
        }
        if (!failures.isEmpty()) {
            notes.append("; failures=").append(String.join(" ", failures));
        }
        return new MethodOutcome(p, executed, failed,
                firstPositive == null ? null : generationMs + firstPositive.endOffsetMs(),
                firstPositive == null ? null : firstPositive.ordinal(), notes.toString(), List.copyOf(runs));
    }

    /** 유효 입력 앞의 m개만 썼다면의 판정(유효 개수가 다른 두 방식을 같은 개수로 비교하는 보조 결과). */
    public static Prediction atValidCount(MethodOutcome o, int m) {
        boolean anyFailed = false;
        for (InputRun run : o.runs()) {
            if (run.ordinal() > m) {
                continue;
            }
            if (positive(run)) {
                return Prediction.POSITIVE;
            }
            anyFailed |= !conclusive(run);
        }
        return anyFailed ? Prediction.INCONCLUSIVE : Prediction.NEGATIVE;
    }

    static boolean conclusive(InputRun run) {
        return run.record() != null && CONCLUSIVE.contains(run.record().outcome());
    }

    static boolean positive(InputRun run) {
        return conclusive(run) && (run.record().mergeOnly() || existingSignal(run.record()) == Prediction.POSITIVE);
    }

    private static String reason(InputRun run) {
        if (run.failure() != null) {
            return "; " + run.failure();
        }
        if (run.record() != null && !CONCLUSIVE.contains(run.record().outcome())) {
            return "; outcome=" + run.record().outcome();
        }
        return "";
    }
}
