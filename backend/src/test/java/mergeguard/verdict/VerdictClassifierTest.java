package mergeguard.verdict;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** 분류기만 따로 본다. 위반 목록은 모두 손으로 쓴 값이고, 기대값은 분류 규칙(처음 나타난 버전)에서 정했다. */
class VerdictClassifierTest {
    static final Violation X = new Violation("R", "x", "기대", "관측");
    static final Violation Y = new Violation("R", "y", "기대", "관측");

    static Map<Version, List<Violation>> four(List<Violation> base, List<Violation> a, List<Violation> b, List<Violation> merged) {
        Map<Version, List<Violation>> m = new EnumMap<>(Version.class);
        m.put(Version.BASE, base);
        m.put(Version.A, a);
        m.put(Version.B, b);
        m.put(Version.MERGED, merged);
        return m;
    }

    @Test
    void 네_버전_가운데_하나라도_없으면_판정하지_않고_예외를_던진다() {
        for (Version missing : Version.REQUIRED) {
            Map<Version, List<Violation>> m = four(List.of(), List.of(), List.of(), List.of());
            m.remove(missing);
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> VerdictClassifier.classify(m));
            assertTrue(e.getMessage().startsWith(missing.name()), e.getMessage());
        }
    }

    @Test
    void 위반이_없으면_PASS이고_목록은_모두_비어_있다() {
        Verdict v = VerdictClassifier.classify(four(List.of(), List.of(), List.of(), List.of()));
        assertEquals(Outcome.PASS, v.outcome());
        assertEquals(List.of(), v.findings());
        assertEquals(List.of(), v.reasons());
        assertEquals(List.of(), v.fixedOnlyViolations());
    }

    @Test
    void 처음_나타난_버전으로_분류하고_나타난_버전을_모두_남긴다() {
        Finding base = only(four(List.of(X), List.of(), List.of(), List.of(X)));
        assertEquals(Classification.PRE_EXISTING, base.classification());
        assertEquals(Version.BASE, base.firstSeen());
        assertEquals(Set.of(Version.BASE, Version.MERGED), base.violatedIn());
        assertTrue(base.presentInMerged());

        Finding a = only(four(List.of(), List.of(X), List.of(), List.of(X)));
        assertEquals(Classification.BRANCH_FAILURE, a.classification());
        assertEquals(Version.A, a.firstSeen());

        Finding b = only(four(List.of(), List.of(), List.of(X), List.of()));
        assertEquals(Classification.BRANCH_FAILURE, b.classification());
        assertEquals(Version.B, b.firstSeen());
        assertEquals(Set.of(Version.B), b.violatedIn());
        assertFalse(b.presentInMerged());

        Finding both = only(four(List.of(), List.of(X), List.of(X), List.of(X)));
        assertEquals(Version.A, both.firstSeen());

        Finding merged = only(four(List.of(), List.of(), List.of(), List.of(X)));
        assertEquals(Classification.MERGE_ONLY, merged.classification());
        assertEquals(Version.MERGED, merged.firstSeen());
        assertEquals(Set.of(Version.MERGED), merged.violatedIn());
        assertTrue(merged.presentInMerged());
        assertEquals(Map.of(Version.MERGED, X), merged.evidence());
    }

    @Test
    void 수정본을_돌리지_않았으면_해결_여부는_비워_둔다() {
        assertNull(only(four(List.of(), List.of(), List.of(), List.of(X))).resolvedInFixed());
    }

    @Test
    void 수정본에서_사라지면_해결이고_남아_있으면_미해결과_그_근거를_남긴다() {
        Map<Version, List<Violation>> gone = four(List.of(), List.of(), List.of(), List.of(X));
        gone.put(Version.FIXED, List.of());
        Finding resolved = only(gone);
        assertEquals(Boolean.TRUE, resolved.resolvedInFixed());
        assertFalse(resolved.evidence().containsKey(Version.FIXED));

        Violation still = new Violation("R", "x", "기대", "수정본 관측");
        Map<Version, List<Violation>> kept = four(List.of(), List.of(), List.of(), List.of(X));
        kept.put(Version.FIXED, List.of(still));
        Verdict v = VerdictClassifier.classify(kept);
        Finding unresolved = v.findings().get(0);
        assertEquals(Boolean.FALSE, unresolved.resolvedInFixed());
        assertEquals(still, unresolved.evidence().get(Version.FIXED));
        assertEquals(Set.of(Version.MERGED), unresolved.violatedIn());
        // 이미 있던 위반이 남은 것이므로 수정본에서 새로 생긴 위반은 아니다
        assertEquals(List.of(), v.fixedOnlyViolations());
    }

    @Test
    void 수정본에서만_생긴_위반은_따로_남기고_PASS라고_하지_않는다() {
        Map<Version, List<Violation>> m = four(List.of(), List.of(), List.of(), List.of());
        m.put(Version.FIXED, List.of(Y));
        Verdict v = VerdictClassifier.classify(m);
        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals(List.of(), v.findings());
        assertEquals(List.of(Y), v.fixedOnlyViolations());

        Map<Version, List<Violation>> mixed = four(List.of(), List.of(), List.of(), List.of(X));
        mixed.put(Version.FIXED, List.of(Y));
        Verdict w = VerdictClassifier.classify(mixed);
        assertEquals(Boolean.TRUE, w.findings().get(0).resolvedInFixed());
        assertEquals(List.of(Y), w.fixedOnlyViolations());
    }

    @Test
    void 대상이_다르면_따로_분류하고_규칙과_대상_순서로_늘어놓는다() {
        Violation other = new Violation("A_RULE", "z", "기대", "관측");
        Verdict v = VerdictClassifier.classify(four(List.of(Y), List.of(), List.of(), List.of(Y, X, other)));
        assertEquals(List.of("A_RULE/z:MERGE_ONLY", "R/x:MERGE_ONLY", "R/y:PRE_EXISTING"),
                v.findings().stream().map(f -> f.key() + ":" + f.classification()).toList());
    }

    @Test
    void 같은_버전에_같은_대상이_두_번_나오면_첫_근거를_쓴다() {
        Violation second = new Violation("R", "x", "기대", "둘째");
        Finding f = only(four(List.of(), List.of(), List.of(), List.of(X, second)));
        assertEquals(X, f.evidence().get(Version.MERGED));
    }

    static Finding only(Map<Version, List<Violation>> m) {
        Verdict v = VerdictClassifier.classify(m);
        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals(1, v.findings().size(), v.findings().toString());
        return v.findings().get(0);
    }
}
