package mergeguard.notice;

import static mergeguard.notice.Fixtures.DEPT;
import static mergeguard.notice.Fixtures.KEYWORD;
import static mergeguard.notice.Fixtures.concat;
import static mergeguard.notice.Fixtures.exampleCase;
import static mergeguard.notice.Fixtures.ids;
import static mergeguard.notice.Fixtures.send;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/** 한 버전의 발송 기록만 보는 검사. 버전 간 분류는 NoticeJudgeTest에서 본다. */
class NoticeCheckerTest {

    private static Map<String, Integer> twice(List<String> students) {
        Map<String, Integer> m = new HashMap<>();
        students.forEach(s -> m.put(s, 2));
        return m;
    }

    @Test
    @DisplayName("[1] 겹치는 구독 + 중복 제거 없는 병합: 50건 발송, 42명 수신, S23~S30 8명이 2회씩, 초과 8건")
    void mergedOverlapDuplicates() {
        NoticeCase c = exampleCase("notice-overlap.json");
        List<Delivery> merged = concat(send("N01", ids(1, 30), DEPT), send("N01", ids(23, 42), KEYWORD));

        NoticeCheckResult r = NoticeChecker.check(c, Version.MERGED, merged);

        assertEquals(50, r.totalDeliveries(), "발송 기록 총건수");
        assertEquals(42, r.countsByStudent().size(), "실제 수신자 수(한 번 이상 받은 학생)");
        assertEquals(twice(ids(23, 30)), r.duplicateRecipients(), "중복 수신자는 두 구독 집합의 교집합 S23~S30, 각 2회");
        assertEquals(8, r.excessDeliveries(), "초과 발송 건수 = 중복 수신자별 (횟수-1)의 합");
        assertEquals(Set.of(), r.missing(), "모든 대상자가 한 번 이상 받았으므로 미수신자 없음");
        assertEquals(Map.of(), r.nonTarget(), "S43은 받지 않았으므로 비대상 수신 없음");
        assertFalse(r.passed(), "중복이 있으면 통과가 아니다");
        assertEquals(8, r.violations().size(), "중복 수신자 1명당 위반 1건");
        assertTrue(r.violations().stream().allMatch(v -> v.rule().equals(NoticeRules.DUPLICATE)),
                "위반은 모두 중복 규칙이어야 한다: " + r.violations());
    }

    @Test
    @DisplayName("[2] 수정한 병합본: 대상 42명이 정확히 한 번씩 받으면 통과")
    void fixedMergeOncePerStudent() {
        NoticeCase c = exampleCase("notice-overlap.json");
        List<Delivery> fixed = concat(send("N01", ids(1, 30), DEPT), send("N01", ids(31, 42), KEYWORD));

        NoticeCheckResult r = NoticeChecker.check(c, Version.FIXED, fixed);

        assertEquals(42, r.totalDeliveries());
        assertEquals(Map.of(), r.duplicateRecipients(), "중복 수신자 없음");
        assertEquals(0, r.excessDeliveries());
        assertEquals(Set.of(), r.missing(), "미수신자 없음");
        assertEquals(Map.of(), r.nonTarget(), "비대상 수신 없음");
        assertTrue(r.passed(), "위반이 없어야 한다: " + r.violations());
    }

    @Test
    @DisplayName("[3] 총건수 42건이 맞아도 S01 2회·S02 0회면 중복 1명(초과 1건)과 누락 1명으로 실패")
    void sameTotalButDuplicateAndMissing() {
        NoticeCase c = exampleCase("notice-overlap.json");
        List<String> recipients = new ArrayList<>(ids(1, 42));
        recipients.remove("S02");
        recipients.add("S01");
        List<Delivery> merged = send("N01", recipients, DEPT);

        NoticeCheckResult r = NoticeChecker.check(c, Version.MERGED, merged);

        assertEquals(42, r.totalDeliveries(), "총건수는 기대 수신자 수와 같다 — 총건수만 보면 놓치는 사례");
        assertEquals(Map.of("S01", 2), r.duplicateRecipients(), "S01만 2회");
        assertEquals(1, r.excessDeliveries());
        assertEquals(Set.of("S02"), r.missing(), "S02는 대상인데 받지 못했다");
        assertEquals(Map.of(), r.nonTarget());
        assertEquals(Set.of(new Violation.Key(NoticeRules.DUPLICATE, "S01"), new Violation.Key(NoticeRules.MISSING, "S02")),
                keys(r.violations()), "중복과 누락을 각각 대상별로 남겨야 한다");
    }

    @Test
    @DisplayName("[4a] 겹치지 않는 구독 그룹의 정상 병합: 50명 한 번씩, S51 미수신이면 통과")
    void disjointMergePasses() {
        NoticeCase c = exampleCase("notice-disjoint.json");
        List<Delivery> merged = concat(send("N01", ids(1, 30), DEPT), send("N01", ids(31, 50), KEYWORD));

        NoticeCheckResult r = NoticeChecker.check(c, Version.MERGED, merged);

        assertEquals(50, r.totalDeliveries());
        assertTrue(r.passed(), "교집합이 없으면 두 발송기를 더해도 위반이 없어야 한다: " + r.violations());
    }

    @Test
    @DisplayName("[4b] 비대상 S43이 받으면 비대상 수신 위반 (중복·누락과 별도)")
    void nonTargetRecipient() {
        NoticeCase c = exampleCase("notice-overlap.json");
        List<Delivery> merged = concat(send("N01", ids(1, 42), DEPT), send("N01", List.of("S43"), KEYWORD));

        NoticeCheckResult r = NoticeChecker.check(c, Version.MERGED, merged);

        assertEquals(Map.of("S43", 1), r.nonTarget(), "S43은 어느 구독 집합에도 없다");
        assertEquals(Map.of(), r.duplicateRecipients(), "비대상 1회 수신은 중복이 아니다");
        assertEquals(0, r.excessDeliveries(), "초과 건수는 대상자 기준이다. 비대상 수신은 따로 센다");
        assertEquals(Set.of(new Violation.Key(NoticeRules.NON_TARGET, "S43")), keys(r.violations()));
    }

    @Test
    @DisplayName("한 명이 3회 받으면 중복 수신자 1명, 초과 2건")
    void tripleDeliveryCountsTwoExcess() {
        NoticeCase c = exampleCase("notice-overlap.json");
        List<Delivery> merged = concat(send("N01", ids(1, 42), DEPT), send("N01", List.of("S05", "S05"), KEYWORD));

        NoticeCheckResult r = NoticeChecker.check(c, Version.MERGED, merged);

        assertEquals(Map.of("S05", 3), r.duplicateRecipients());
        assertEquals(2, r.excessDeliveries(), "3회 수신 → 초과 2건");
        assertEquals(1, r.violations().size(), "같은 학생의 중복은 위반 1건으로 묶는다");
    }

    @Test
    @DisplayName("버전별 대상: BASE는 공집합, A는 학과, B는 키워드만 받아야 한다")
    void expectationsFollowEnabledFeatures() {
        NoticeCase c = exampleCase("notice-overlap.json");

        assertTrue(NoticeChecker.check(c, Version.BASE, List.of()).passed(), "BASE는 아무도 받지 않아야 한다");
        assertTrue(NoticeChecker.check(c, Version.A, send("N01", ids(1, 30), DEPT)).passed(), "A는 D만");
        assertTrue(NoticeChecker.check(c, Version.B, send("N01", ids(23, 42), KEYWORD)).passed(), "B는 K만");

        NoticeCheckResult baseSent = NoticeChecker.check(c, Version.BASE, send("N01", List.of("S01"), DEPT));
        assertEquals(Map.of("S01", 1), baseSent.nonTarget(), "BASE에는 기능이 없으므로 누구에게 보내도 비대상");

        NoticeCheckResult aSentKeyword = NoticeChecker.check(c, Version.A, send("N01", ids(1, 31), DEPT));
        assertEquals(Map.of("S31", 1), aSentKeyword.nonTarget(), "A에서 S31은 학과 대상이 아니다");
    }

    @Test
    @DisplayName("A에서 학과 대상자가 아무도 받지 못하면 30명 모두 누락")
    void branchMissingAll() {
        NoticeCase c = exampleCase("notice-overlap.json");

        NoticeCheckResult r = NoticeChecker.check(c, Version.A, List.of());

        assertEquals(new TreeSet<>(ids(1, 30)), new TreeSet<>(r.missing()));
        assertEquals(30, r.violations().size());
    }

    static Set<Violation.Key> keys(List<Violation> vs) {
        Set<Violation.Key> out = new TreeSet<>();
        vs.forEach(v -> out.add(v.key()));
        return out;
    }
}
