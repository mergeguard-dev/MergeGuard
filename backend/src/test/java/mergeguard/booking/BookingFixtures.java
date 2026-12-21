package mergeguard.booking;

import static mergeguard.booking.Response.ACCEPTED;
import static mergeguard.booking.Response.SKIPPED;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Version;

/**
 * 테스트용 수작업 예약 관측값. M1에서는 실제 Spring Boot 예제를 실행하지 않는다.
 * 기대값은 각 테스트에 사람이 직접 적는다.
 */
final class BookingFixtures {
    private BookingFixtures() {
    }

    static ParseResult<BookingCase> example(String fileName) {
        String dir = System.getProperty("mergeguard.examples");
        if (dir == null) {
            throw new IllegalStateException("mergeguard.examples 시스템 속성이 없다. Gradle test로 실행해야 한다");
        }
        try {
            return BookingCaseParser.parse(Files.readString(Path.of(dir, fileName)));
        } catch (IOException e) {
            throw new IllegalStateException("연습 입력을 읽지 못했다: " + fileName, e);
        }
    }

    static BookingCase exampleCase(String fileName) {
        ParseResult<BookingCase> r = example(fileName);
        if (!r.ok()) {
            throw new IllegalStateException(fileName + " 파싱 실패: " + r.errors());
        }
        return r.value();
    }

    static Interval iv(int start, int end) {
        return new Interval(start, end);
    }

    static BookingRecord rec(String id, String room, int start, int end) {
        return new BookingRecord(id, room, iv(start, end));
    }

    static Map<RequestType, Response> resp(Response extend, Response book) {
        Map<RequestType, Response> m = new EnumMap<>(RequestType.class);
        m.put(RequestType.EXTEND, extend);
        m.put(RequestType.BOOK, book);
        return m;
    }

    static BookingObservation obs(Response extend, Response book, BookingRecord... state) {
        return BookingObservation.ok(resp(extend, book), List.of(state));
    }

    /**
     * 브랜치 A·B는 각자 정상이고, MERGED는 "다음 예약 로직이 연장 전 종료 시각을 참조하는" 결함으로
     * 두 요청을 모두 승인한 상황. 응답과 DB 상태를 사람이 정해 넣는다.
     */
    static Map<Version, BookingObservation> staleEndBug(BookingCase c) {
        String r = c.room();
        Interval ext = c.extended();
        Map<Version, BookingObservation> m = new EnumMap<>(Version.class);
        m.put(Version.BASE, obs(SKIPPED, SKIPPED, rec(BookingIds.EXISTING, r, c.existing().start(), c.existing().end())));
        m.put(Version.A, obs(ACCEPTED, SKIPPED, rec(BookingIds.EXISTING, r, ext.start(), ext.end())));
        m.put(Version.B, obs(SKIPPED, ACCEPTED,
                rec(BookingIds.EXISTING, r, c.existing().start(), c.existing().end()),
                rec(BookingIds.NEW, r, c.newBooking().start(), c.newBooking().end())));
        m.put(Version.MERGED, obs(ACCEPTED, ACCEPTED,
                rec(BookingIds.EXISTING, r, ext.start(), ext.end()),
                rec(BookingIds.NEW, r, c.newBooking().start(), c.newBooking().end())));
        return m;
    }

}
