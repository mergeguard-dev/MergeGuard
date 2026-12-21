package mergeguard.notice;

import mergeguard.verdict.ParseResult;
import static mergeguard.notice.Fixtures.twoSendersWithoutDedup;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mergeguard.verdict.Classification;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/** 공개 예시(42명·50건)와 학생 수·교집합이 다른 작은 입력. 예시 숫자를 코드에 박아 넣으면 여기서 실패한다. */
class SmallInputTest {

    private static ParseResult<NoticeCase> parse(String json) {
        ParseResult<NoticeCase> r = NoticeCaseParser.parse(json);
        assertTrue(r.ok(), "테스트 입력이 유효해야 한다: " + r.errors());
        return r;
    }

    @Test
    @DisplayName("5명, D={S01,S02,S03}, K={S03,S04}: 중복은 S03 1명, 4건이 아닌 5건 발송")
    void fiveStudentsOneOverlap() {
        ParseResult<NoticeCase> in = parse("""
                {"caseId":"small-one","domain":"notice","noticeId":"N07",
                 "students":["S01","S02","S03","S04","S05"],
                 "department":["S01","S02","S03"],"keyword":["S03","S04"]}""");

        NoticeJudgement j = NoticeJudge.judge(in, twoSendersWithoutDedup(in.value()));
        NoticeCheckResult merged = j.results().get(Version.MERGED);

        assertEquals(5, merged.totalDeliveries());
        assertEquals(Map.of("S03", 2), merged.duplicateRecipients());
        assertEquals(1, merged.excessDeliveries());
        assertEquals(Set.of(new Violation.Key(NoticeRules.DUPLICATE, "S03")), NoticeJudgeTest.findingKeys(j.verdict()));
        assertEquals(Classification.MERGE_ONLY, j.verdict().findings().get(0).classification());
    }

    @Test
    @DisplayName("두 그룹이 완전히 같으면 모든 대상자가 중복 (3자리 ID 포함)")
    void identicalGroups() {
        ParseResult<NoticeCase> in = parse("""
                {"caseId":"small-same","domain":"notice","noticeId":"N123",
                 "students":["S10","S11","S100"],
                 "department":["S10","S11","S100"],"keyword":["S100","S11","S10"]}""");

        NoticeCheckResult merged = NoticeJudge.judge(in, twoSendersWithoutDedup(in.value())).results().get(Version.MERGED);

        assertEquals(Map.of("S10", 2, "S11", 2, "S100", 2), merged.duplicateRecipients());
        assertEquals(3, merged.excessDeliveries());
        assertEquals(Set.of(), merged.missing());
    }

    @Test
    @DisplayName("키워드 그룹이 비어 있으면 B는 아무도 받지 않아야 하고, 병합도 PASS")
    void emptyKeywordGroup() {
        ParseResult<NoticeCase> in = parse("""
                {"caseId":"small-empty","domain":"notice","noticeId":"N02",
                 "students":["S01","S02"],"department":["S01"],"keyword":[]}""");

        Verdict v = NoticeJudge.judge(in, twoSendersWithoutDedup(in.value())).verdict();

        assertEquals(Outcome.PASS, v.outcome(), "위반이 없어야 한다: " + v.findings());
    }

    @Test
    @DisplayName("공지 ID는 입력값을 따른다: N07 입력에 N01 기록이 오면 관측 오류")
    void noticeIdComesFromInput() {
        ParseResult<NoticeCase> in = parse("""
                {"caseId":"small-id","domain":"notice","noticeId":"N07",
                 "students":["S01"],"department":["S01"],"keyword":[]}""");
        var obs = new java.util.EnumMap<>(twoSendersWithoutDedup(in.value()));
        obs.put(Version.A, NoticeObservation.ok(List.of(new Delivery("N01", "S01", Fixtures.DEPT))));

        Verdict v = NoticeJudge.judge(in, obs).verdict();

        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
    }
}
