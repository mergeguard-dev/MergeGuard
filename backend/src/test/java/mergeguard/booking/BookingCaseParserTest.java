package mergeguard.booking;

import static mergeguard.booking.BookingFixtures.example;
import static mergeguard.booking.BookingFixtures.iv;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import mergeguard.verdict.ParseResult;

class BookingCaseParserTest {

    @Test
    @DisplayName("공개 연습 입력 두 개는 유효하다")
    void examplesParse() {
        ParseResult<BookingCase> overlap = example("booking-overlap.json");
        ParseResult<BookingCase> boundary = example("booking-boundary.json");

        assertTrue(overlap.ok(), overlap.errors().toString());
        assertTrue(boundary.ok(), boundary.errors().toString());
        assertEquals(iv(540, 600), overlap.value().existing());
        assertEquals(iv(540, 610), overlap.value().extended());
        assertEquals(List.of(RequestType.EXTEND, RequestType.BOOK), overlap.value().order());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            기존 예약 시작≥끝          | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":600,"end":600},"extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            신규 예약 시작≥끝          | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600},"extendMinutes":10,"newBooking":{"start":700,"end":660},"order":["EXTEND","BOOK"]}
            연장 후 24시 초과          | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":1380,"end":1430},"extendMinutes":20,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            최초 두 구간이 겹침         | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600},"extendMinutes":10,"newBooking":{"start":590,"end":660},"order":["EXTEND","BOOK"]}
            연장 0분                   | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600},"extendMinutes":0,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            연장 121분                 | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600},"extendMinutes":121,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            순서 중복                  | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600},"extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["BOOK","BOOK"]}
            허용하지 않은 필드          | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600},"extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"],"expected":"reject"}
            구간 안의 허용하지 않은 필드 | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600,"id":1},"extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            필수 필드 누락              | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":540,"end":600},"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            잘못된 방 ID               | {"caseId":"x","domain":"booking","room":"room1","existing":{"start":540,"end":600},"extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            시각이 정수가 아님           | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":"09:00","end":600},"extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            시각 범위 밖               | {"caseId":"x","domain":"booking","room":"R01","existing":{"start":-10,"end":600},"extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            공지 도메인                 | {"caseId":"x","domain":"notice","room":"R01","existing":{"start":540,"end":600},"extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}
            JSON 문법 오류             | {"caseId":
            """)
    @DisplayName("잘못된 입력은 사유와 함께 거부")
    void rejectsInvalid(String label, String json) {
        ParseResult<BookingCase> r = BookingCaseParser.parse(json);

        assertFalse(r.ok(), label + " 입력은 거부돼야 한다");
        assertFalse(r.errors().isEmpty(), label + ": 사유가 있어야 한다");
    }

    @Test
    @DisplayName("연장 후 종료가 정확히 24:00(1440)이면 허용")
    void endOfDayAllowed() {
        ParseResult<BookingCase> r = BookingCaseParser.parse("""
                {"caseId":"x","domain":"booking","room":"R01","existing":{"start":1380,"end":1420},
                 "extendMinutes":20,"newBooking":{"start":600,"end":660},"order":["BOOK","EXTEND"]}""");

        assertTrue(r.ok(), r.errors().toString());
    }
}
