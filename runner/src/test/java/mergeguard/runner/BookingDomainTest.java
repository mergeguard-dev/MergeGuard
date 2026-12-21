package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import mergeguard.runner.probe.BookingProbe;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.Version;

/**
 * 관측 프로그램이 돌려준 모양의 결과를 예약 판정 모듈로 넘기는 연결부만 확인한다.
 * 여기의 관측값은 사람이 만든 것이고, 실제 실행 결과는 runner/evidence의 로그가 근거다.
 */
class BookingDomainTest {
    private static String example(String name) throws IOException {
        return Files.readString(Path.of("../examples").resolve(name));
    }

    private static BookingProbe.Call call(String req, String outcome, int status) {
        return new BookingProbe.Call(req, outcome, status, "");
    }

    private static BookingProbe.Row row(String id, int start, int end) {
        return new BookingProbe.Row(id, "R01", start, end);
    }

    private static BookingProbe.Result ok(List<String> features, List<BookingProbe.Call> calls,
            List<BookingProbe.Row> rows) {
        return new BookingProbe.Result("OK", "", features, calls, rows, List.of());
    }

    @Test
    void 입력의_domain으로_도메인을_고른다() throws IOException {
        assertInstanceOf(BookingDomain.class, Domain.forInput(example("booking-overlap.json")));
        assertInstanceOf(NoticeDomain.class, Domain.forInput(example("notice-overlap.json")));
    }

    @Test
    void 버전별_기대_기능() throws IOException {
        Domain d = Domain.forInput(example("booking-overlap.json"));
        assertEquals(List.of(), d.expectedFeatures(Version.BASE));
        assertEquals(List.of("EXTEND"), d.expectedFeatures(Version.A));
        assertEquals(List.of("BOOK"), d.expectedFeatures(Version.B));
        assertEquals(List.of("BOOK", "EXTEND"), d.expectedFeatures(Version.MERGED));
        assertEquals(List.of("BOOK", "EXTEND"), d.expectedFeatures(Version.FIXED));
    }

    @Test
    void 연장_전_종료_시각으로_접수한_병합본은_MERGE_ONLY이고_API와_DB_차이를_남긴다() throws IOException {
        Domain d = Domain.forInput(example("booking-overlap.json"));
        assertTrue(d.parse());
        d.accept(Version.BASE, ok(List.of(), List.of(call("EXTEND", "SKIPPED", 0), call("BOOK", "SKIPPED", 0)),
                List.of(row("EXISTING", 540, 600))));
        d.accept(Version.A, ok(List.of("EXTEND"), List.of(call("EXTEND", "ACCEPTED", 200), call("BOOK", "SKIPPED", 0)),
                List.of(row("EXISTING", 540, 610))));
        d.accept(Version.B, ok(List.of("BOOK"), List.of(call("EXTEND", "SKIPPED", 0), call("BOOK", "ACCEPTED", 201)),
                List.of(row("EXISTING", 540, 600), row("NEW", 600, 660))));
        d.accept(Version.MERGED, ok(List.of("BOOK", "EXTEND"),
                List.of(call("EXTEND", "ACCEPTED", 200), call("BOOK", "ACCEPTED", 201)),
                List.of(row("EXISTING", 540, 610), row("NEW", 600, 660))));

        Domain.Judged j = d.judge();

        assertEquals(Outcome.VIOLATION, j.verdict().outcome());
        assertTrue(j.verdict().findings().stream().allMatch(f -> f.classification().name().equals("MERGE_ONLY")));
        assertTrue(j.verdict().findings().stream().anyMatch(f -> f.key().rule().equals("BOOKING_OVERLAP")
                && f.key().subjectId().equals("EXISTING+NEW")));
        assertTrue(j.verdict().findings().stream().anyMatch(f -> f.key().rule().equals("BOOKING_RESPONSE")
                && f.key().subjectId().equals("BOOK")));
        @SuppressWarnings("unchecked")
        Map<String, Object> merged = (Map<String, Object>) j.checks().get("MERGED");
        assertEquals(false, merged.get("passed"));
        assertEquals(Map.of("EXTEND", "ACCEPTED", "BOOK", "ACCEPTED"), merged.get("responses"));
        assertEquals(Map.of("EXTEND", "ACCEPTED", "BOOK", "REJECTED"), merged.get("expectedResponses"));
        assertEquals(Map.of("EXISTING", "09:00~10:10", "NEW", "10:00~11:00"),
                merged.get("dbState"));
        assertEquals(Map.of("EXISTING", "09:00~10:10"), merged.get("expectedDbState"));
    }

    @Test
    void API가_수락했어도_DB에_없으면_상태_위반이다() throws IOException {
        Domain d = Domain.forInput(example("booking-boundary.json"));
        assertTrue(d.parse());
        d.accept(Version.BASE, ok(List.of(), List.of(call("EXTEND", "SKIPPED", 0), call("BOOK", "SKIPPED", 0)),
                List.of(row("EXISTING", 540, 600))));
        d.accept(Version.A, ok(List.of("EXTEND"), List.of(call("EXTEND", "ACCEPTED", 200), call("BOOK", "SKIPPED", 0)),
                List.of(row("EXISTING", 540, 610))));
        d.accept(Version.B, ok(List.of("BOOK"), List.of(call("EXTEND", "SKIPPED", 0), call("BOOK", "ACCEPTED", 201)),
                List.of(row("EXISTING", 540, 600), row("NEW", 610, 660))));
        // 응답은 둘 다 수락인데 DB에는 NEW가 없다.
        d.accept(Version.MERGED, ok(List.of("BOOK", "EXTEND"),
                List.of(call("EXTEND", "ACCEPTED", 200), call("BOOK", "ACCEPTED", 201)),
                List.of(row("EXISTING", 540, 610))));

        Domain.Judged j = d.judge();

        assertEquals(Outcome.VIOLATION, j.verdict().outcome());
        assertEquals(1, j.verdict().findings().size());
        assertEquals("BOOKING_STATE", j.verdict().findings().get(0).key().rule());
        assertEquals("NEW", j.verdict().findings().get(0).key().subjectId());
    }

    @Test
    void 알_수_없는_예약_ID가_DB에_있으면_판정을_보류한다() throws IOException {
        Domain d = Domain.forInput(example("booking-boundary.json"));
        assertTrue(d.parse());
        for (Version v : Version.REQUIRED) {
            d.accept(v, ok(List.of(), List.of(call("EXTEND", "SKIPPED", 0), call("BOOK", "SKIPPED", 0)),
                    List.of(row("EXISTING", 540, 600), row("GHOST", 700, 720))));
        }
        Domain.Judged j = d.judge();
        assertEquals(Outcome.INCONCLUSIVE, j.verdict().outcome());
        assertTrue(j.verdict().reasons().contains("BASE:OBSERVATION_INVALID"), j.verdict().reasons().toString());
    }

    @Test
    void 관측_실패한_버전이_있으면_판정을_보류한다() throws IOException {
        Domain d = Domain.forInput(example("booking-boundary.json"));
        assertTrue(d.parse());
        for (Version v : Version.REQUIRED) {
            d.fail(v, ObservationStatus.BUILD_FAILED);
        }
        assertEquals(Outcome.INCONCLUSIVE, d.judge().verdict().outcome());
    }

    @Test
    void 잘못된_입력은_INVALID_INPUT이다() {
        Domain d = Domain.forInput("{\"caseId\":\"x\",\"domain\":\"booking\"}");
        assertFalse(d.parse());
        assertEquals(Outcome.INVALID_INPUT, d.judge().verdict().outcome());
    }

    @Test
    void 같은_관측은_같은_해시_다른_관측은_다른_해시다() throws IOException {
        Domain d = Domain.forInput(example("booking-boundary.json"));
        assertTrue(d.parse());
        String h1 = d.accept(Version.A, ok(List.of("EXTEND"),
                List.of(call("EXTEND", "ACCEPTED", 200), call("BOOK", "SKIPPED", 0)),
                List.of(row("EXISTING", 540, 610)))).sha256();
        String h2 = d.accept(Version.A, ok(List.of("EXTEND"),
                List.of(call("EXTEND", "ACCEPTED", 200), call("BOOK", "SKIPPED", 0)),
                List.of(row("EXISTING", 540, 610)))).sha256();
        String h3 = d.accept(Version.A, ok(List.of("EXTEND"),
                List.of(call("EXTEND", "REJECTED", 409), call("BOOK", "SKIPPED", 0)),
                List.of(row("EXISTING", 540, 600)))).sha256();
        assertEquals(h1, h2);
        assertFalse(h1.equals(h3));
    }
}
