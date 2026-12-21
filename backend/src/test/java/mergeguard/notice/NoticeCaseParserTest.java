package mergeguard.notice;

import mergeguard.verdict.ParseResult;
import static mergeguard.notice.Fixtures.example;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NoticeCaseParserTest {

    @Test
    @DisplayName("공개 연습 입력 두 개는 유효하다")
    void examplesParse() {
        ParseResult<NoticeCase> overlap = example("notice-overlap.json");
        ParseResult<NoticeCase> disjoint = example("notice-disjoint.json");

        assertTrue(overlap.ok(), "notice-overlap.json: " + overlap.errors());
        assertTrue(disjoint.ok(), "notice-disjoint.json: " + disjoint.errors());
        assertEquals(43, overlap.value().students().size());
        assertEquals(30, overlap.value().department().size());
        assertEquals(20, overlap.value().keyword().size());
    }

    @Test
    @DisplayName("버전별 기대 수신자: BASE 공집합, A=D, B=K, MERGED·FIXED=D∪K")
    void expectedRecipients() {
        NoticeCase c = example("notice-overlap.json").value();

        assertEquals(Set.of(), c.expectedRecipients(mergeguard.verdict.Version.BASE));
        assertEquals(c.department(), c.expectedRecipients(mergeguard.verdict.Version.A));
        assertEquals(c.keyword(), c.expectedRecipients(mergeguard.verdict.Version.B));
        assertEquals(42, c.expectedRecipients(mergeguard.verdict.Version.MERGED).size());
        assertEquals(42, c.expectedRecipients(mergeguard.verdict.Version.FIXED).size());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            같은 그룹 안 중복 ID        | {"caseId":"x","domain":"notice","noticeId":"N01","students":["S01"],"department":["S01","S01"],"keyword":[]}
            명단에 없는 학과 구독자      | {"caseId":"x","domain":"notice","noticeId":"N01","students":["S01"],"department":["S02"],"keyword":[]}
            명단에 없는 키워드 구독자    | {"caseId":"x","domain":"notice","noticeId":"N01","students":["S01"],"department":[],"keyword":["S09"]}
            허용하지 않은 필드          | {"caseId":"x","domain":"notice","noticeId":"N01","students":["S01"],"department":[],"keyword":[],"expected":42}
            필수 필드 누락              | {"caseId":"x","domain":"notice","noticeId":"N01","students":["S01"],"department":[]}
            예약 도메인                 | {"caseId":"x","domain":"booking","noticeId":"N01","students":["S01"],"department":[],"keyword":[]}
            잘못된 학생 ID 형식         | {"caseId":"x","domain":"notice","noticeId":"N01","students":["s1"],"department":[],"keyword":[]}
            잘못된 공지 ID 형식         | {"caseId":"x","domain":"notice","noticeId":"notice-1","students":["S01"],"department":[],"keyword":[]}
            잘못된 caseId 형식          | {"caseId":"X Y","domain":"notice","noticeId":"N01","students":["S01"],"department":[],"keyword":[]}
            빈 명단                     | {"caseId":"x","domain":"notice","noticeId":"N01","students":[],"department":[],"keyword":[]}
            배열 대신 문자열             | {"caseId":"x","domain":"notice","noticeId":"N01","students":"S01","department":[],"keyword":[]}
            JSON 문법 오류              | {"caseId":"x",
            """)
    @DisplayName("잘못된 입력은 사유와 함께 거부")
    void rejectsInvalid(String label, String json) {
        ParseResult<NoticeCase> r = NoticeCaseParser.parse(json);

        assertFalse(r.ok(), label + " 입력은 거부돼야 한다");
        assertFalse(r.errors().isEmpty(), label + ": 사유가 있어야 한다");
    }

    @Test
    @DisplayName("명단이 100명을 넘으면 거부")
    void rejectsTooManyStudents() {
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= 101; i++) {
            sb.append(i > 1 ? "," : "").append('"').append(String.format("S%03d", i)).append('"');
        }
        ParseResult<NoticeCase> r = NoticeCaseParser.parse(
                "{\"caseId\":\"x\",\"domain\":\"notice\",\"noticeId\":\"N01\",\"students\":[" + sb
                        + "],\"department\":[],\"keyword\":[]}");

        assertFalse(r.ok());
        assertEquals(List.of("students: 최대 100개"), r.errors());
    }
}
