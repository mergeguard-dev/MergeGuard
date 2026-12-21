package mergeguard.verdict;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 버전별 위반 목록을 받아 규칙·대상별로 PRE_EXISTING / BRANCH_FAILURE / MERGE_ONLY를 정한다. 도메인과 무관하다.
 * 호출 전에 입력과 관측의 유효성은 이미 확인돼 있어야 한다.
 */
public final class VerdictClassifier {
    private static final List<Version> ORDER = Version.REQUIRED;

    private VerdictClassifier() {
    }

    /**
     * @param violations BASE·A·B·MERGED의 위반 목록은 필수. FIXED가 있으면 해결 여부를 함께 계산한다.
     */
    public static Verdict classify(Map<Version, List<Violation>> violations) {
        for (Version v : ORDER) {
            if (!violations.containsKey(v)) {
                throw new IllegalArgumentException(v + " 위반 목록이 없다. 관측 누락은 INCONCLUSIVE로 먼저 처리해야 한다");
            }
        }

        Map<Violation.Key, Map<Version, Violation>> byKey = new TreeMap<>();
        for (Version v : ORDER) {
            for (Violation x : violations.get(v)) {
                byKey.computeIfAbsent(x.key(), k -> new EnumMap<>(Version.class)).putIfAbsent(v, x);
            }
        }

        boolean fixedRan = violations.containsKey(Version.FIXED);
        Map<Violation.Key, Violation> fixed = new TreeMap<>();
        if (fixedRan) {
            violations.get(Version.FIXED).forEach(x -> fixed.putIfAbsent(x.key(), x));
        }

        List<Finding> findings = new ArrayList<>();
        for (Map.Entry<Violation.Key, Map<Version, Violation>> e : byKey.entrySet()) {
            Map<Version, Violation> evidence = e.getValue();
            Set<Version> in = EnumSet.copyOf(evidence.keySet());
            Classification c;
            Version first;
            if (in.contains(Version.BASE)) {
                c = Classification.PRE_EXISTING;
                first = Version.BASE;
            } else if (in.contains(Version.A) || in.contains(Version.B)) {
                c = Classification.BRANCH_FAILURE;
                first = in.contains(Version.A) ? Version.A : Version.B;
            } else {
                c = Classification.MERGE_ONLY;
                first = Version.MERGED;
            }
            Boolean resolved = fixedRan ? !fixed.containsKey(e.getKey()) : null;
            if (fixedRan && fixed.containsKey(e.getKey())) {
                evidence = new EnumMap<>(evidence);
                evidence.put(Version.FIXED, fixed.get(e.getKey()));
            }
            findings.add(new Finding(e.getKey(), c, first, Set.copyOf(in), in.contains(Version.MERGED),
                    resolved, Map.copyOf(evidence)));
        }

        List<Violation> fixedOnly = new ArrayList<>();
        for (Map.Entry<Violation.Key, Violation> e : fixed.entrySet()) {
            if (!byKey.containsKey(e.getKey())) {
                fixedOnly.add(e.getValue());
            }
        }

        boolean clean = findings.isEmpty() && fixedOnly.isEmpty();
        return new Verdict(clean ? Outcome.PASS : Outcome.VIOLATION, List.copyOf(findings), List.of(), List.copyOf(fixedOnly));
    }
}
