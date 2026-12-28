package mergeguard.booking;

import static mergeguard.booking.BookingFixtures.example;
import static mergeguard.booking.BookingFixtures.obs;
import static mergeguard.booking.BookingFixtures.rec;
import static mergeguard.booking.BookingFixtures.staleEndBug;
import static mergeguard.booking.BookingIds.EXISTING;
import static mergeguard.booking.Response.ACCEPTED;
import static mergeguard.booking.Response.SKIPPED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;

/** 예약 관측의 경계값. 하루는 0분부터 1440분까지이고 구간의 길이는 0보다 커야 한다. 관측값은 모두 손으로 쓴 값이다. */
class BookingObservationEdgeTest {
    static Verdict withA(BookingObservation a) {
        ParseResult<BookingCase> in = example("booking-overlap.json");
        Map<Version, BookingObservation> o = new EnumMap<>(staleEndBug(in.value()));
        o.put(Version.A, a);
        return BookingJudge.judge(in, o).verdict();
    }

    @Test
    void 하루의_처음과_끝에_닿는_구간은_쓸_수_있는_관측이다() {
        // 기대와 달라 위반은 나오지만 관측 자체는 유효하므로 보류가 아니다
        assertNotEquals(Outcome.INCONCLUSIVE, withA(obs(ACCEPTED, SKIPPED, rec(EXISTING, "R01", 0, 610))).outcome());
        assertNotEquals(Outcome.INCONCLUSIVE, withA(obs(ACCEPTED, SKIPPED, rec(EXISTING, "R01", 540, 1440))).outcome());
    }

    @Test
    void 하루를_벗어나거나_길이가_없는_구간은_OBSERVATION_INVALID() {
        List<BookingObservation> bad = List.of(
                obs(ACCEPTED, SKIPPED, rec(EXISTING, "R01", -1, 610)),
                obs(ACCEPTED, SKIPPED, rec(EXISTING, "R01", 540, 1441)),
                obs(ACCEPTED, SKIPPED, rec(EXISTING, "R01", 540, 540)),
                obs(ACCEPTED, SKIPPED, rec(EXISTING, " ", 540, 610)),
                obs(ACCEPTED, SKIPPED, rec(EXISTING, null, 540, 610)),
                obs(ACCEPTED, SKIPPED, new BookingRecord(EXISTING, "R01", null)));
        for (BookingObservation b : bad) {
            assertEquals(List.of("A:OBSERVATION_INVALID"), withA(b).reasons(), "관측 " + b);
        }
    }

    @Test
    void 실패한_관측에는_OK를_넣을_수_없다() {
        assertThrows(IllegalArgumentException.class, () -> BookingObservation.failed(ObservationStatus.OK));
        assertEquals(ObservationStatus.TIMEOUT, BookingObservation.failed(ObservationStatus.TIMEOUT).status());
    }

    @Test
    void 검사_결과는_위반이_없을_때만_통과다() {
        BookingCase c = example("booking-overlap.json").value();
        Map<Version, BookingObservation> o = staleEndBug(c);
        assertTrue(BookingChecker.check(c, Version.A, o.get(Version.A)).passed());
        assertFalse(BookingChecker.check(c, Version.MERGED, o.get(Version.MERGED)).passed());
    }
}
