package mergeguard.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import mergeguard.verdict.ParseResult;

/** 예약 입력을 거절할 때 어느 필드가 왜 틀렸는지 정확히 알리는지. 기존 테스트는 "거절한다"까지만 본다. */
class BookingCaseParserMessageTest {
    static final String OK = """
            {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600},
             "extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}""";

    static List<String> errs(String json) {
        ParseResult<BookingCase> r = BookingCaseParser.parse(json);
        assertFalse(r.ok());
        assertNull(r.value());
        return r.errors();
    }

    @Test
    void 최상위_값은_객체여야_한다() {
        assertEquals(List.of("최상위 값은 객체여야 한다"), errs("[]"));
        assertEquals(List.of("최상위 값은 객체여야 한다"), errs("7"));
    }

    @Test
    void 필드가_틀리면_다른_검사_전에_그것만_알린다() {
        assertEquals(List.of("expected: 허용하지 않은 필드"), errs(OK.replace("\"room\":\"R01\"", "\"room\":\"zz\",\"expected\":1")));
        assertEquals(List.of("extendMinutes: 필수 필드 누락"), errs(OK.replace("\"extendMinutes\":10,", "").replace("R01", "zz")));
    }

    @Test
    void 필드마다_틀린_이유를_알린다() {
        assertEquals(List.of("domain: booking이어야 한다"), errs(OK.replace("\"booking\"", "\"notice\"")));
        assertEquals(List.of("caseId: 형식 ^[a-z][a-z0-9-]{0,47}$에 맞지 않음"), errs(OK.replace("\"caseId\":\"x\"", "\"caseId\":\"X\"")));
        assertEquals(List.of("caseId: 형식 ^[a-z][a-z0-9-]{0,47}$에 맞지 않음"), errs(OK.replace("\"caseId\":\"x\"", "\"caseId\":7")));
        assertEquals(List.of("room: 형식 ^R[0-9]{2,3}$에 맞지 않음"), errs(OK.replace("R01", "room1")));
        assertEquals(List.of("existing: 객체여야 한다"), errs(OK.replace("{\"start\":540,\"end\":600}", "[540,600]")));
        assertEquals(List.of("existing.id: 허용하지 않은 필드"), errs(OK.replace("\"end\":600}", "\"end\":600,\"id\":1}")));
        assertEquals(List.of("existing.end: 필수 필드 누락"), errs(OK.replace("{\"start\":540,\"end\":600}", "{\"start\":540}")));
        assertEquals(List.of("existing.start: 정수여야 한다"), errs(OK.replace("\"start\":540", "\"start\":\"09:00\"")));
        assertEquals(List.of("existing.start: 정수여야 한다"), errs(OK.replace("\"start\":540", "\"start\":540.5")));
        assertEquals(List.of("existing.start: 정수여야 한다"), errs(OK.replace("\"start\":540", "\"start\":99999999999")));
        assertEquals(List.of("existing: 시작이 끝보다 빨라야 한다"), errs(OK.replace("\"start\":540", "\"start\":600")));
        assertEquals(List.of("order: [\"EXTEND\",\"BOOK\"] 또는 [\"BOOK\",\"EXTEND\"]여야 한다"), errs(OK.replace("[\"EXTEND\",\"BOOK\"]", "[\"BOOK\",\"BOOK\"]")));
        assertEquals(List.of("extendMinutes: 연장 후 종료가 24:00(1440)을 넘는다"),
                errs(OK.replace("{\"start\":540,\"end\":600}", "{\"start\":1380,\"end\":1431}")));
        assertEquals(List.of("existing/newBooking: 최초 두 구간이 겹친다"), errs(OK.replace("\"start\":600,\"end\":660", "\"start\":599,\"end\":660")));
    }

    @Test
    void 범위의_양_끝은_허용하고_한_칸_밖은_범위와_값을_알린다() {
        assertEquals(List.of("extendMinutes: 1~120 범위 밖 0"), errs(OK.replace("\"extendMinutes\":10", "\"extendMinutes\":0")));
        assertEquals(List.of("extendMinutes: 1~120 범위 밖 121"), errs(OK.replace("\"extendMinutes\":10", "\"extendMinutes\":121")));
        assertEquals(1, BookingCaseParser.parse(OK.replace("\"extendMinutes\":10", "\"extendMinutes\":1")).value().extendMinutes());
        assertEquals(120, BookingCaseParser.parse(OK.replace("\"extendMinutes\":10", "\"extendMinutes\":120")).value().extendMinutes());
        assertEquals(List.of("existing.start: 0~1439 범위 밖 -1"), errs(OK.replace("\"start\":540", "\"start\":-1")));
        assertEquals(List.of("newBooking.end: 1~1440 범위 밖 1441"), errs(OK.replace("\"end\":660", "\"end\":1441")));
        assertEquals(new Interval(0, 600), BookingCaseParser.parse(OK.replace("\"start\":540", "\"start\":0")).value().existing());
        assertEquals(new Interval(600, 1440), BookingCaseParser.parse(OK.replace("\"end\":660", "\"end\":1440")).value().newBooking());
    }

    @Test
    void 오류가_여럿이면_모두_알린다() {
        assertEquals(List.of("domain: booking이어야 한다", "room: 형식 ^R[0-9]{2,3}$에 맞지 않음", "extendMinutes: 1~120 범위 밖 0"),
                errs(OK.replace("\"booking\"", "\"x\"").replace("R01", "1").replace("\"extendMinutes\":10", "\"extendMinutes\":0")));
        // 구간이 틀렸으면 그 구간을 쓰는 뒤의 검사(24시 초과, 겹침)는 하지 않는다
        assertEquals(List.of("existing.end: 1~1440 범위 밖 1500"), errs(OK.replace("\"end\":600", "\"end\":1500")));
        assertTrue(BookingCaseParser.parse(OK).ok());
        assertEquals(List.of(RequestType.BOOK, RequestType.EXTEND),
                BookingCaseParser.parse(OK.replace("[\"EXTEND\",\"BOOK\"]", "[\"BOOK\",\"EXTEND\"]")).value().order());
    }
}
