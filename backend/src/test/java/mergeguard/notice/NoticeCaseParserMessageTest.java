package mergeguard.notice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import mergeguard.verdict.ParseResult;

/** 공지 입력을 거절할 때 어느 필드가 왜 틀렸는지 정확히 알리는지. */
class NoticeCaseParserMessageTest {
    static final String OK = """
            {"caseId":"x","domain":"notice","noticeId":"N01","students":["S01","S02","S03"],"department":["S01","S02"],"keyword":["S02","S03"]}""";

    static List<String> errs(String json) {
        ParseResult<NoticeCase> r = NoticeCaseParser.parse(json);
        assertFalse(r.ok());
        assertNull(r.value());
        return r.errors();
    }

    static String ids(int n) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add("\"S" + String.format("%03d", i) + "\"");
        }
        return "[" + String.join(",", out) + "]";
    }

    @Test
    void 최상위_값은_객체여야_한다() {
        assertEquals(List.of("최상위 값은 객체여야 한다"), errs("[]"));
        assertEquals(List.of("최상위 값은 객체여야 한다"), errs("\"notice\""));
    }

    @Test
    void 학생_목록은_배열이고_100개까지다() {
        assertEquals(List.of("department: 배열이어야 한다"), errs(OK.replace("\"department\":[\"S01\",\"S02\"]", "\"department\":\"S01\"")));
        // 배열이 아닌 그룹은 명단 대조를 건너뛰고, 다른 그룹의 오류는 그대로 알린다
        assertEquals(List.of("department: 배열이어야 한다", "keyword: 명단(students)에 없는 ID S09"),
                errs(OK.replace("\"department\":[\"S01\",\"S02\"]", "\"department\":7").replace("\"S02\",\"S03\"]}", "\"S09\"]}")));
        assertEquals(List.of("students: 배열이어야 한다"), errs(OK.replace("[\"S01\",\"S02\",\"S03\"]", "{}")));
        assertEquals(List.of("students: 최대 100개"),
                errs(OK.replace("[\"S01\",\"S02\",\"S03\"]", ids(101)).replace("[\"S01\",\"S02\"]", "[]").replace("[\"S02\",\"S03\"]", "[]")));
        ParseResult<NoticeCase> full = NoticeCaseParser
                .parse(OK.replace("[\"S01\",\"S02\",\"S03\"]", ids(100)).replace("[\"S01\",\"S02\"]", "[]").replace("[\"S02\",\"S03\"]", "[]"));
        assertEquals(100, full.value().students().size());
    }

    @Test
    void 필드마다_틀린_이유를_알린다() {
        assertEquals(List.of("domain: notice여야 한다"), errs(OK.replace("\"notice\"", "\"booking\"")));
        assertEquals(List.of("noticeId: 형식 ^N[0-9]{2,3}$에 맞지 않음"), errs(OK.replace("N01", "N1")));
        assertEquals(List.of("students: 최소 1개"), errs(OK.replace("[\"S01\",\"S02\",\"S03\"]", "[]").replace("[\"S01\",\"S02\"]", "[]").replace("[\"S02\",\"S03\"]", "[]")));
        assertEquals(List.of("department: 학생 ID 형식 오류 7"), errs(OK.replace("[\"S01\",\"S02\"]", "[7]")));
        assertEquals(List.of("department: 같은 그룹 안 중복 ID S01"), errs(OK.replace("[\"S01\",\"S02\"]", "[\"S01\",\"S01\"]")));
        assertEquals(List.of("keyword: 명단(students)에 없는 ID S09"), errs(OK.replace("\"S02\",\"S03\"]}", "\"S09\"]}")));
        assertEquals(List.of("expected: 허용하지 않은 필드"), errs(OK.replace("\"caseId\":\"x\"", "\"caseId\":\"X\",\"expected\":1")));
    }
}
