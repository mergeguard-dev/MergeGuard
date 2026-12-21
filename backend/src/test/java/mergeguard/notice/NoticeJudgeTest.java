package mergeguard.notice;

import mergeguard.verdict.ParseResult;
import static mergeguard.notice.Fixtures.DEPT;
import static mergeguard.notice.Fixtures.KEYWORD;
import static mergeguard.notice.Fixtures.concat;
import static mergeguard.notice.Fixtures.example;
import static mergeguard.notice.Fixtures.exampleCase;
import static mergeguard.notice.Fixtures.ids;
import static mergeguard.notice.Fixtures.send;
import static mergeguard.notice.Fixtures.twoSendersWithoutDedup;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mergeguard.verdict.Classification;
import mergeguard.verdict.Finding;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/**
 * 네 버전 관측값을 묶어 판정한다.
 * 관측값은 사람이 만든 테스트 데이터다. 실제 Git 네 버전 실행은 M2에서 한다.
 */
class NoticeJudgeTest {

    @Test
    @DisplayName("[1] BASE·A·B 정상, MERGED에서만 S23~S30이 2회 수신 → 8건 모두 MERGE_ONLY")
    void mergeOnlyDuplicates() {
        ParseResult<NoticeCase> input = example("notice-overlap.json");

        Verdict v = NoticeJudge.judge(input, twoSendersWithoutDedup(input.value())).verdict();

        assertEquals(Outcome.VIOLATION, v.outcome(), "MERGED의 중복은 위반이다. reasons=" + v.reasons());
        assertEquals(dupKeys(ids(23, 30)), findingKeys(v), "교집합 8명만 위반 대상이어야 한다");
        for (Finding f : v.findings()) {
            assertEquals(Classification.MERGE_ONLY, f.classification(), f.key() + "는 BASE·A·B에서 없던 위반");
            assertEquals(Version.MERGED, f.firstSeen(), f.key() + " 최초 위반 버전");
            assertTrue(f.presentInMerged());
            assertNull(f.resolvedInFixed(), "FIXED를 실행하지 않았으면 해결 여부는 미정(null)");
        }
    }

    @Test
    @DisplayName("[2] 같은 입력으로 FIXED를 재실행해 42명이 한 번씩 받으면 MERGED의 8건이 모두 해결로 표시")
    void fixedResolvesMergeOnly() {
        ParseResult<NoticeCase> input = example("notice-overlap.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(twoSendersWithoutDedup(input.value()));
        obs.put(Version.FIXED, NoticeObservation.ok(concat(send("N01", ids(1, 30), DEPT), send("N01", ids(31, 42), KEYWORD))));

        NoticeJudgement j = NoticeJudge.judge(input, obs);

        assertTrue(j.results().get(Version.FIXED).passed(), "FIXED 자체는 위반이 없어야 한다");
        assertEquals(Outcome.VIOLATION, j.verdict().outcome(), "원래 MERGED의 위반 기록은 지우지 않는다");
        assertEquals(8, j.verdict().findings().size());
        assertTrue(j.verdict().findings().stream().allMatch(f -> Boolean.TRUE.equals(f.resolvedInFixed())),
                "8건 모두 FIXED에서 해결돼야 한다: " + j.verdict().findings());
        assertEquals(List.of(), j.verdict().fixedOnlyViolations(), "FIXED에서 새로 생긴 위반 없음");
    }

    @Test
    @DisplayName("[3] MERGED가 총 42건이지만 S01 2회·S02 0회 → 중복과 누락을 각각 MERGE_ONLY로 판정")
    void sameTotalDuplicateAndMissing() {
        ParseResult<NoticeCase> input = example("notice-overlap.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(twoSendersWithoutDedup(input.value()));
        List<String> r = new ArrayList<>(ids(1, 42));
        r.remove("S02");
        r.add("S01");
        obs.put(Version.MERGED, NoticeObservation.ok(send("N01", r, DEPT)));

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals(Set.of(new Violation.Key(NoticeRules.DUPLICATE, "S01"), new Violation.Key(NoticeRules.MISSING, "S02")),
                findingKeys(v));
        assertTrue(v.findings().stream().allMatch(f -> f.classification() == Classification.MERGE_ONLY));
    }

    @Test
    @DisplayName("[4a] 겹치지 않는 구독 그룹: 같은 결함 구조여도 MERGED가 정상이므로 PASS")
    void disjointPasses() {
        ParseResult<NoticeCase> input = example("notice-disjoint.json");

        Verdict v = NoticeJudge.judge(input, twoSendersWithoutDedup(input.value())).verdict();

        assertEquals(Outcome.PASS, v.outcome(), "위반이 없어야 한다: " + v.findings());
        assertEquals(List.of(), v.findings());
    }

    @Test
    @DisplayName("[4b] MERGED가 비대상 S43에게 발송 → NOTICE_NON_TARGET/S43 MERGE_ONLY")
    void nonTargetInMerged() {
        ParseResult<NoticeCase> input = example("notice-overlap.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(twoSendersWithoutDedup(input.value()));
        obs.put(Version.MERGED, NoticeObservation.ok(send("N01", ids(1, 43), DEPT)));

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Set.of(new Violation.Key(NoticeRules.NON_TARGET, "S43")), findingKeys(v));
        assertEquals(Classification.MERGE_ONLY, v.findings().get(0).classification());
    }

    @Test
    @DisplayName("[5] A에서 이미 S05가 2회 받았고 MERGED에서도 같다 → MERGE_ONLY가 아니라 BRANCH_FAILURE")
    void branchFailureCarriedIntoMerge() {
        ParseResult<NoticeCase> input = example("notice-overlap.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(Version.class);
        List<Delivery> aBuggy = concat(send("N01", ids(1, 30), DEPT), send("N01", List.of("S05"), DEPT));
        List<Delivery> b = send("N01", ids(23, 42), KEYWORD);
        obs.put(Version.BASE, NoticeObservation.ok(List.of()));
        obs.put(Version.A, NoticeObservation.ok(aBuggy));
        obs.put(Version.B, NoticeObservation.ok(b));
        // 병합본은 교집합 중복은 고쳤지만 A의 S05 중복은 그대로다.
        obs.put(Version.MERGED, NoticeObservation.ok(concat(aBuggy, send("N01", ids(31, 42), KEYWORD))));

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Set.of(new Violation.Key(NoticeRules.DUPLICATE, "S05")), findingKeys(v));
        Finding f = v.findings().get(0);
        assertEquals(Classification.BRANCH_FAILURE, f.classification(), "A에서 먼저 위반했으므로 병합 탓이 아니다");
        assertEquals(Version.A, f.firstSeen());
        assertEquals(Set.of(Version.A, Version.MERGED), f.violatedIn());
        assertTrue(f.presentInMerged());
    }

    @Test
    @DisplayName("B에서만 위반하고 MERGED에서 사라진 경우도 BRANCH_FAILURE로 남기되 presentInMerged=false")
    void branchFailureResolvedByMerge() {
        ParseResult<NoticeCase> input = example("notice-overlap.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(Version.class);
        obs.put(Version.BASE, NoticeObservation.ok(List.of()));
        obs.put(Version.A, NoticeObservation.ok(send("N01", ids(1, 30), DEPT)));
        obs.put(Version.B, NoticeObservation.ok(send("N01", ids(24, 42), KEYWORD))); // S23 누락
        obs.put(Version.MERGED, NoticeObservation.ok(send("N01", ids(1, 42), DEPT)));

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Outcome.VIOLATION, v.outcome(), "B의 위반을 숨기지 않는다");
        Finding f = v.findings().get(0);
        assertEquals(new Violation.Key(NoticeRules.MISSING, "S23"), f.key());
        assertEquals(Classification.BRANCH_FAILURE, f.classification());
        assertEquals(false, f.presentInMerged(), "MERGED에서는 S23이 받았다");
    }

    @Test
    @DisplayName("같은 비대상 수신이 BASE부터 있으면 PRE_EXISTING")
    void preExisting() {
        ParseResult<NoticeCase> input = example("notice-overlap.json");
        List<Delivery> leak = send("N01", List.of("S43"), "LEGACY");
        Map<Version, NoticeObservation> obs = new EnumMap<>(Version.class);
        obs.put(Version.BASE, NoticeObservation.ok(leak));
        obs.put(Version.A, NoticeObservation.ok(concat(leak, send("N01", ids(1, 30), DEPT))));
        obs.put(Version.B, NoticeObservation.ok(concat(leak, send("N01", ids(23, 42), KEYWORD))));
        obs.put(Version.MERGED, NoticeObservation.ok(concat(leak, send("N01", ids(1, 42), DEPT))));

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Set.of(new Violation.Key(NoticeRules.NON_TARGET, "S43")), findingKeys(v));
        assertEquals(Classification.PRE_EXISTING, v.findings().get(0).classification());
        assertEquals(Version.BASE, v.findings().get(0).firstSeen());
    }

    @Test
    @DisplayName("[6a] MERGED 빌드 실패는 PASS가 아니라 INCONCLUSIVE(원인 BUILD_FAILED)")
    void buildFailureIsInconclusive() {
        ParseResult<NoticeCase> input = example("notice-disjoint.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(twoSendersWithoutDedup(input.value()));
        obs.put(Version.MERGED, NoticeObservation.failed(ObservationStatus.BUILD_FAILED));

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Outcome.INCONCLUSIVE, v.outcome(), "빌드가 실패하면 비교할 수 없다");
        assertTrue(v.reasons().contains("MERGED:BUILD_FAILED"), "원인 코드가 남아야 한다: " + v.reasons());
        assertEquals(List.of(), v.findings(), "판정 불가 상태에서 위반 분류를 만들지 않는다");
    }

    @Test
    @DisplayName("[6b] B 관측이 아예 없으면 INCONCLUSIVE(원인 B:MISSING_OBSERVATION)")
    void missingObservationIsInconclusive() {
        ParseResult<NoticeCase> input = example("notice-disjoint.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(twoSendersWithoutDedup(input.value()));
        obs.remove(Version.B);

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("B:MISSING_OBSERVATION"), v.reasons());
    }

    @Test
    @DisplayName("[6c] 발송 기록이 다른 공지 ID를 가리키면 관측 오류로 INCONCLUSIVE")
    void malformedObservationIsInconclusive() {
        ParseResult<NoticeCase> input = example("notice-disjoint.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(twoSendersWithoutDedup(input.value()));
        obs.put(Version.A, NoticeObservation.ok(send("N99", ids(1, 30), DEPT)));

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("A:OBSERVATION_INVALID"), v.reasons());
    }

    @Test
    @DisplayName("[6d] 여러 버전이 실패하면 원인을 모두 남긴다 (TIMEOUT, ENVIRONMENT_ERROR)")
    void allFailureReasonsKept() {
        ParseResult<NoticeCase> input = example("notice-disjoint.json");
        Map<Version, NoticeObservation> obs = new EnumMap<>(twoSendersWithoutDedup(input.value()));
        obs.put(Version.BASE, NoticeObservation.failed(ObservationStatus.ENVIRONMENT_ERROR));
        obs.put(Version.MERGED, NoticeObservation.failed(ObservationStatus.TIMEOUT));

        Verdict v = NoticeJudge.judge(input, obs).verdict();

        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("BASE:ENVIRONMENT_ERROR", "MERGED:TIMEOUT"), v.reasons());
    }

    @Test
    @DisplayName("입력 오류는 관측값과 무관하게 INVALID_INPUT")
    void invalidInput() {
        ParseResult<NoticeCase> bad = NoticeCaseParser.parse("""
                {"caseId":"bad","domain":"notice","noticeId":"N01","students":["S01"],
                 "department":["S01","S02"],"keyword":[]}""");
        NoticeCase ok = exampleCase("notice-overlap.json");

        Verdict v = NoticeJudge.judge(bad, twoSendersWithoutDedup(ok)).verdict();

        assertEquals(Outcome.INVALID_INPUT, v.outcome());
        assertNotEquals(List.of(), v.reasons(), "입력 오류 사유가 있어야 한다");
    }

    static Set<Violation.Key> findingKeys(Verdict v) {
        Set<Violation.Key> out = new TreeSet<>();
        v.findings().forEach(f -> out.add(f.key()));
        return out;
    }

    static Set<Violation.Key> dupKeys(List<String> students) {
        Set<Violation.Key> out = new TreeSet<>();
        students.forEach(s -> out.add(new Violation.Key(NoticeRules.DUPLICATE, s)));
        return out;
    }
}
