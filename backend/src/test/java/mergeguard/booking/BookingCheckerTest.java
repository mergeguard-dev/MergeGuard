package mergeguard.booking;

import static mergeguard.booking.BookingFixtures.exampleCase;
import static mergeguard.booking.BookingFixtures.iv;
import static mergeguard.booking.BookingFixtures.obs;
import static mergeguard.booking.BookingFixtures.rec;
import static mergeguard.booking.BookingIds.EXISTING;
import static mergeguard.booking.BookingIds.NEW;
import static mergeguard.booking.Response.ACCEPTED;
import static mergeguard.booking.Response.REJECTED;
import static mergeguard.booking.Response.SKIPPED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/** 한 버전의 예약 관측만 보는 검사. */
class BookingCheckerTest {

    private static Set<Violation.Key> keys(List<Violation> vs) {
        Set<Violation.Key> out = new TreeSet<>();
        vs.forEach(v -> out.add(v.key()));
        return out;
    }

    private static Violation.Key k(String rule, String subject) {
        return new Violation.Key(rule, subject);
    }

    @Test
    @DisplayName("버전별 기대: BASE 둘 다 건너뜀, A 연장만, B 접수만(맞닿으므로 승인), MERGED 연장 승인·후속 접수 거절")
    void expectationsForOverlapInput() {
        BookingCase c = exampleCase("booking-overlap.json");

        assertEquals(new BookingExpectation(
                Map.of(RequestType.EXTEND, SKIPPED, RequestType.BOOK, SKIPPED),
                Map.of(EXISTING, iv(540, 600))), c.expected(Version.BASE));
        assertEquals(new BookingExpectation(
                Map.of(RequestType.EXTEND, ACCEPTED, RequestType.BOOK, SKIPPED),
                Map.of(EXISTING, iv(540, 610))), c.expected(Version.A));
        assertEquals(new BookingExpectation(
                Map.of(RequestType.EXTEND, SKIPPED, RequestType.BOOK, ACCEPTED),
                Map.of(EXISTING, iv(540, 600), NEW, iv(600, 660))), c.expected(Version.B),
                "B에는 연장이 없으므로 10:00 시작은 기존 예약과 맞닿을 뿐이다");
        BookingExpectation merged = new BookingExpectation(
                Map.of(RequestType.EXTEND, ACCEPTED, RequestType.BOOK, REJECTED),
                Map.of(EXISTING, iv(540, 610)));
        assertEquals(merged, c.expected(Version.MERGED), "먼저 확정된 연장을 유지하고 겹치는 후속 예약을 거절");
        assertEquals(merged, c.expected(Version.FIXED));
    }

    @Test
    @DisplayName("[결함] 병합본이 연장 전 종료를 참조해 10:00 예약도 승인 → 겹침·응답·상태 위반을 모두 남긴다")
    void staleEndOverlap() {
        BookingCase c = exampleCase("booking-overlap.json");

        BookingCheckResult r = BookingChecker.check(c, Version.MERGED,
                obs(ACCEPTED, ACCEPTED, rec(EXISTING, "R01", 540, 610), rec(NEW, "R01", 600, 660)));

        assertEquals(Set.of(
                k(BookingRules.OVERLAP, "EXISTING+NEW"),
                k(BookingRules.RESPONSE, "BOOK"),
                k(BookingRules.STATE, NEW)), keys(r.violations()), "실제 위반: " + r.violations());
        Violation overlap = r.violations().stream().filter(v -> v.rule().equals(BookingRules.OVERLAP)).findFirst().orElseThrow();
        assertTrue(overlap.actual().contains("10분"), "겹친 시간을 근거로 남긴다: " + overlap.actual());
    }

    @Test
    @DisplayName("[경계] 연장 종료 10:10에 신규 예약 시작 → 두 요청 모두 승인하면 통과")
    void boundaryPasses() {
        BookingCase c = exampleCase("booking-boundary.json");

        BookingCheckResult r = BookingChecker.check(c, Version.MERGED,
                obs(ACCEPTED, ACCEPTED, rec(EXISTING, "R01", 540, 610), rec(NEW, "R01", 610, 660)));

        assertTrue(r.passed(), "맞닿는 예약은 허용: " + r.violations());
    }

    @Test
    @DisplayName("[경계] 맞닿는 신규 예약을 겹친다고 거절하면 응답·상태 위반")
    void boundaryWronglyRejected() {
        BookingCase c = exampleCase("booking-boundary.json");

        BookingCheckResult r = BookingChecker.check(c, Version.MERGED,
                obs(ACCEPTED, REJECTED, rec(EXISTING, "R01", 540, 610)));

        assertEquals(Set.of(k(BookingRules.RESPONSE, "BOOK"), k(BookingRules.STATE, NEW)), keys(r.violations()));
    }

    @Test
    @DisplayName("[무시] 두 요청을 모두 거절해 겹침이 없어 보여도, 허용 가능한 연장의 거절과 예약 미반영을 잡는다")
    void ignoringBothRequestsIsNotPass() {
        BookingCase c = exampleCase("booking-overlap.json");

        BookingCheckResult r = BookingChecker.check(c, Version.MERGED,
                obs(REJECTED, REJECTED, rec(EXISTING, "R01", 540, 600)));

        assertEquals(Set.of(k(BookingRules.RESPONSE, "EXTEND"), k(BookingRules.STATE, EXISTING)), keys(r.violations()));
    }

    @Test
    @DisplayName("[응답·DB 불일치] 연장 승인 응답인데 DB에는 연장 전 구간이 남아 있으면 상태 위반")
    void responseSaysOkButDbDiffers() {
        BookingCase c = exampleCase("booking-overlap.json");

        BookingCheckResult r = BookingChecker.check(c, Version.MERGED,
                obs(ACCEPTED, REJECTED, rec(EXISTING, "R01", 540, 600)));

        assertEquals(Set.of(k(BookingRules.STATE, EXISTING)), keys(r.violations()));
        Violation v = r.violations().get(0);
        assertEquals("09:00~10:10", v.expected());
        assertEquals("09:00~10:00", v.actual());
    }

    @Test
    @DisplayName("[순서 반대] 접수가 먼저면 10:00 예약을 유지하고 연장을 거절해야 한다")
    void reversedOrderKeepsNewBooking() {
        BookingCase c = new BookingCase("rev", "R01", iv(540, 600), 10, iv(600, 660),
                List.of(RequestType.BOOK, RequestType.EXTEND));

        assertEquals(new BookingExpectation(
                Map.of(RequestType.EXTEND, REJECTED, RequestType.BOOK, ACCEPTED),
                Map.of(EXISTING, iv(540, 600), NEW, iv(600, 660))), c.expected(Version.MERGED));

        BookingCheckResult buggy = BookingChecker.check(c, Version.MERGED,
                obs(ACCEPTED, ACCEPTED, rec(EXISTING, "R01", 540, 610), rec(NEW, "R01", 600, 660)));
        assertEquals(Set.of(
                k(BookingRules.OVERLAP, "EXISTING+NEW"),
                k(BookingRules.RESPONSE, "EXTEND"),
                k(BookingRules.STATE, EXISTING)), keys(buggy.violations()));
    }

    @Test
    @DisplayName("기능이 꺼진 버전에서 요청을 처리하면 건너뜀 위반 (A가 BOOK을 승인)")
    void disabledFeatureMustSkip() {
        BookingCase c = exampleCase("booking-overlap.json");

        BookingCheckResult r = BookingChecker.check(c, Version.A,
                obs(ACCEPTED, ACCEPTED, rec(EXISTING, "R01", 540, 610), rec(NEW, "R01", 600, 660)));

        assertTrue(keys(r.violations()).contains(k(BookingRules.RESPONSE, "BOOK")), "A에는 접수 기능이 없다: " + r.violations());
        Violation v = r.violations().stream().filter(x -> x.subjectId().equals("BOOK")).findFirst().orElseThrow();
        assertEquals("SKIPPED", v.expected());
    }

    @Test
    @DisplayName("다른 방의 예약은 겹쳐도 겹침 위반이 아니다 (상태 위반으로만 남는다)")
    void otherRoomDoesNotOverlap() {
        BookingCase c = exampleCase("booking-overlap.json");

        BookingCheckResult r = BookingChecker.check(c, Version.MERGED,
                obs(ACCEPTED, ACCEPTED, rec(EXISTING, "R01", 540, 610), rec(NEW, "R02", 600, 660)));

        assertEquals(Set.of(k(BookingRules.RESPONSE, "BOOK"), k(BookingRules.STATE, NEW)), keys(r.violations()));
    }
}
