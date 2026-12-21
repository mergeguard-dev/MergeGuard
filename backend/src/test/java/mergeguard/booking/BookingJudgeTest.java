package mergeguard.booking;

import static mergeguard.booking.BookingFixtures.example;
import static mergeguard.booking.BookingFixtures.obs;
import static mergeguard.booking.BookingFixtures.rec;
import static mergeguard.booking.BookingFixtures.resp;
import static mergeguard.booking.BookingFixtures.staleEndBug;
import static mergeguard.booking.BookingIds.EXISTING;
import static mergeguard.booking.BookingIds.NEW;
import static mergeguard.booking.Response.ACCEPTED;
import static mergeguard.booking.Response.ERROR;
import static mergeguard.booking.Response.REJECTED;
import static mergeguard.booking.Response.SKIPPED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/** 네 버전 예약 관측값을 묶어 판정한다. 관측값은 사람이 만든 테스트 데이터다. */
class BookingJudgeTest {

    private static Set<Violation.Key> findingKeys(Verdict v) {
        Set<Violation.Key> out = new TreeSet<>();
        v.findings().forEach(f -> out.add(f.key()));
        return out;
    }

    @Test
    @DisplayName("BASE·A·B 정상, MERGED에서만 10분 겹침 → 겹침·응답·상태 위반 모두 MERGE_ONLY")
    void mergeOnlyOverlap() {
        ParseResult<BookingCase> in = example("booking-overlap.json");

        BookingJudgement j = BookingJudge.judge(in, staleEndBug(in.value()));

        assertTrue(j.results().get(Version.A).passed(), "A 단독은 정상: " + j.results().get(Version.A).violations());
        assertTrue(j.results().get(Version.B).passed(), "B 단독은 정상: " + j.results().get(Version.B).violations());
        Verdict v = j.verdict();
        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals(Set.of(
                new Violation.Key(BookingRules.OVERLAP, "EXISTING+NEW"),
                new Violation.Key(BookingRules.RESPONSE, "BOOK"),
                new Violation.Key(BookingRules.STATE, NEW)), findingKeys(v));
        for (Finding f : v.findings()) {
            assertEquals(Classification.MERGE_ONLY, f.classification(), f.key().toString());
        }
    }

    @Test
    @DisplayName("FIXED가 연장 승인·후속 거절이면 MERGED의 위반이 모두 해결로 표시")
    void fixedResolves() {
        ParseResult<BookingCase> in = example("booking-overlap.json");
        Map<Version, BookingObservation> o = new EnumMap<>(staleEndBug(in.value()));
        o.put(Version.FIXED, obs(ACCEPTED, REJECTED, rec(EXISTING, "R01", 540, 610)));

        BookingJudgement j = BookingJudge.judge(in, o);

        assertTrue(j.results().get(Version.FIXED).passed());
        assertTrue(j.verdict().findings().stream().allMatch(f -> Boolean.TRUE.equals(f.resolvedInFixed())),
                j.verdict().findings().toString());
    }

    @Test
    @DisplayName("경계 입력에서 같은 결함 구조여도 겹치지 않으므로 PASS")
    void boundaryPasses() {
        ParseResult<BookingCase> in = example("booking-boundary.json");

        Verdict v = BookingJudge.judge(in, staleEndBug(in.value())).verdict();

        assertEquals(Outcome.PASS, v.outcome(), v.findings().toString());
    }

    @Test
    @DisplayName("A가 이미 접수 요청을 처리(건너뛰지 않음)했고 MERGED도 같으면 그 응답 위반은 BRANCH_FAILURE")
    void branchFailure() {
        ParseResult<BookingCase> in = example("booking-boundary.json");
        Map<Version, BookingObservation> o = new EnumMap<>(staleEndBug(in.value()));
        // A가 BOOK을 건너뛰지 않고 거절. MERGED는 겹침 판단을 잘못해 맞닿는 예약을 거절.
        o.put(Version.A, obs(ACCEPTED, REJECTED, rec(EXISTING, "R01", 540, 610)));
        o.put(Version.MERGED, obs(ACCEPTED, REJECTED, rec(EXISTING, "R01", 540, 610)));

        Verdict v = BookingJudge.judge(in, o).verdict();

        Finding resp = v.findings().stream()
                .filter(f -> f.key().equals(new Violation.Key(BookingRules.RESPONSE, "BOOK"))).findFirst().orElseThrow();
        assertEquals(Classification.BRANCH_FAILURE, resp.classification());
        assertEquals(Version.A, resp.firstSeen());
        Finding state = v.findings().stream()
                .filter(f -> f.key().equals(new Violation.Key(BookingRules.STATE, NEW))).findFirst().orElseThrow();
        assertEquals(Classification.MERGE_ONLY, state.classification(), "NEW 미반영은 MERGED에서 처음 생겼다");
    }

    @Test
    @DisplayName("요청 응답이 ERROR면 기능 미지원으로 보지 않고 INCONCLUSIVE(SERVER_ERROR)")
    void serverErrorIsInconclusive() {
        ParseResult<BookingCase> in = example("booking-overlap.json");
        Map<Version, BookingObservation> o = new EnumMap<>(staleEndBug(in.value()));
        o.put(Version.B, obs(SKIPPED, ERROR, rec(EXISTING, "R01", 540, 600)));

        Verdict v = BookingJudge.judge(in, o).verdict();

        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("B:SERVER_ERROR"), v.reasons());
    }

    @Test
    @DisplayName("빌드 실패·관측 누락은 PASS가 아니라 INCONCLUSIVE")
    void failuresAreInconclusive() {
        ParseResult<BookingCase> in = example("booking-boundary.json");
        Map<Version, BookingObservation> o = new EnumMap<>(staleEndBug(in.value()));
        o.put(Version.MERGED, BookingObservation.failed(ObservationStatus.BUILD_FAILED));
        o.remove(Version.BASE);

        Verdict v = BookingJudge.judge(in, o).verdict();

        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("BASE:MISSING_OBSERVATION", "MERGED:BUILD_FAILED"), v.reasons());
    }

    @Test
    @DisplayName("관측 형식 오류(응답 누락, 모르는 예약 ID, 같은 ID 두 건, 잘못된 구간)는 OBSERVATION_INVALID")
    void malformedObservations() {
        ParseResult<BookingCase> in = example("booking-overlap.json");
        List<BookingObservation> bad = List.of(
                BookingObservation.ok(Map.of(RequestType.EXTEND, ACCEPTED), List.of(rec(EXISTING, "R01", 540, 610))),
                obs(ACCEPTED, SKIPPED, rec("OTHER", "R01", 540, 610)),
                obs(ACCEPTED, SKIPPED, rec(EXISTING, "R01", 540, 610), rec(EXISTING, "R01", 540, 610)),
                obs(ACCEPTED, SKIPPED, rec(EXISTING, "R01", 610, 540)));
        for (BookingObservation b : bad) {
            Map<Version, BookingObservation> o = new EnumMap<>(staleEndBug(in.value()));
            o.put(Version.A, b);

            Verdict v = BookingJudge.judge(in, o).verdict();

            assertEquals(List.of("A:OBSERVATION_INVALID"), v.reasons(), "관측 " + b);
        }
    }

    @Test
    @DisplayName("입력 오류는 INVALID_INPUT")
    void invalidInput() {
        ParseResult<BookingCase> bad = BookingCaseParser.parse("""
                {"caseId":"x","domain":"booking","room":"R01","existing":{"start":600,"end":540},
                 "extendMinutes":10,"newBooking":{"start":600,"end":660},"order":["EXTEND","BOOK"]}""");

        Verdict v = BookingJudge.judge(bad, Map.of()).verdict();

        assertEquals(Outcome.INVALID_INPUT, v.outcome());
        assertFalse(v.reasons().isEmpty());
    }

    @Test
    @DisplayName("예시와 다른 숫자: R07, 01:00~02:00을 30분 연장, 02:10 시작 신규 → 20분 겹침")
    void differentNumbers() {
        ParseResult<BookingCase> in = BookingCaseParser.parse("""
                {"caseId":"small-r07","domain":"booking","room":"R07","existing":{"start":60,"end":120},
                 "extendMinutes":30,"newBooking":{"start":130,"end":200},"order":["EXTEND","BOOK"]}""");
        assertTrue(in.ok(), in.errors().toString());

        BookingJudgement j = BookingJudge.judge(in, staleEndBug(in.value()));

        assertEquals(Outcome.VIOLATION, j.verdict().outcome());
        Violation overlap = j.results().get(Version.MERGED).violations().stream()
                .filter(x -> x.rule().equals(BookingRules.OVERLAP)).findFirst().orElseThrow();
        assertTrue(overlap.actual().contains("20분"), overlap.actual());
        assertEquals(resp(ACCEPTED, REJECTED), in.value().expected(Version.MERGED).responses());
    }

    @Test
    @DisplayName("예시와 다른 숫자: 신규 예약이 기존 예약보다 앞이면 연장과 무관하게 둘 다 승인")
    void newBookingBeforeExisting() {
        ParseResult<BookingCase> in = BookingCaseParser.parse("""
                {"caseId":"small-before","domain":"booking","room":"R100","existing":{"start":720,"end":780},
                 "extendMinutes":120,"newBooking":{"start":600,"end":720},"order":["BOOK","EXTEND"]}""");
        assertTrue(in.ok(), in.errors().toString());

        Verdict v = BookingJudge.judge(in, staleEndBug(in.value())).verdict();

        assertEquals(Outcome.PASS, v.outcome(), v.findings().toString());
    }
}
