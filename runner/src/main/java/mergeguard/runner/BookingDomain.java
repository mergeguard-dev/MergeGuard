package mergeguard.runner;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import mergeguard.booking.BookingCase;
import mergeguard.booking.BookingCaseParser;
import mergeguard.booking.BookingCheckResult;
import mergeguard.booking.BookingJudge;
import mergeguard.booking.BookingJudgement;
import mergeguard.booking.BookingObservation;
import mergeguard.booking.BookingRecord;
import mergeguard.booking.BookingRules;
import mergeguard.booking.Interval;
import mergeguard.booking.RequestType;
import mergeguard.booking.Response;
import mergeguard.runner.probe.BookingProbe;
import mergeguard.runner.probe.ProbeCall;
import mergeguard.runner.probe.ProbeResult;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/**
 * 실습실 예약: 등록 프로젝트 booking-lab.
 * 요청별 HTTP 응답과, 기능 코드를 거치지 않고 DB에서 읽은 최종 예약을 함께 판정 모듈에 넘긴다.
 * 그래서 API가 수락을 돌려줬는데 DB가 다르면 BOOKING_STATE 위반으로 드러난다.
 */
final class BookingDomain extends Domain {
    private ParseResult<BookingCase> parsed;
    private final Map<Version, BookingObservation> observations = new EnumMap<>(Version.class);

    BookingDomain(String inputJson) {
        super(inputJson);
    }

    @Override
    String name() {
        return "booking";
    }

    @Override
    String ruleVersion() {
        return "booking@mergeguard-backend-0.1.0-SNAPSHOT";
    }

    @Override
    boolean parse() {
        parsed = BookingCaseParser.parse(inputJson);
        return parsed.ok();
    }

    @Override
    String caseId() {
        return parsed != null && parsed.ok() ? parsed.value().caseId() : null;
    }

    /** 판정 모듈의 BookingCase.enabled와 같은 규격을 기능 이름(정렬)으로 표현한다. */
    @Override
    List<String> expectedFeatures(Version v) {
        List<String> names = new ArrayList<>();
        for (RequestType t : RequestType.values()) {
            if (BookingCase.enabled(v, t)) {
                names.add(t.name());
            }
        }
        names.sort(null);
        return List.copyOf(names);
    }

    @Override
    ProbeCall probeCall(int readySeconds) {
        BookingCase c = parsed.value();
        BookingProbe.Input in = new BookingProbe.Input(c.room(),
                new BookingProbe.Span(c.existing().start(), c.existing().end()), c.extendMinutes(),
                new BookingProbe.Span(c.newBooking().start(), c.newBooking().end()),
                c.order().stream().map(Enum::name).toList(), readySeconds);
        return new ProbeCall(BookingProbe.class.getName(), in, BookingProbe.Result.class,
                url -> BookingProbe.run(url, in));
    }

    @Override
    Observed accept(Version v, ProbeResult result) {
        BookingProbe.Result probe = (BookingProbe.Result) result;
        Map<RequestType, Response> responses = new EnumMap<>(RequestType.class);
        List<String> lines = new ArrayList<>();
        for (BookingProbe.Call call : probe.calls()) {
            RequestType type = parseEnum(RequestType.class, call.request());
            Response response = parseEnum(Response.class, call.outcome());
            if (type != null && response != null) {
                responses.put(type, response);
            }
            lines.add("response\t" + call.request() + "\t" + call.outcome() + "\t" + call.httpStatus());
        }
        List<BookingRecord> state = new ArrayList<>();
        for (BookingProbe.Row row : probe.bookings()) {
            Interval interval = row.start() == null || row.end() == null ? null : new Interval(row.start(), row.end());
            state.add(new BookingRecord(row.id(), row.room(), interval));
            lines.add("db\t" + row.id() + "\t" + row.room() + "\t" + row.start() + "\t" + row.end());
        }
        // 응답이 빠진 요청은 판정 모듈이 OBSERVATION_INVALID로 보류한다.
        observations.put(v, new BookingObservation(ObservationStatus.OK, Map.copyOf(responses), List.copyOf(state)));
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("responses", responseMap(probe));
        summary.put("bookingCount", state.size());
        return new Observed(sha256Lines(lines), summary);
    }

    @Override
    void fail(Version v, ObservationStatus status) {
        observations.put(v, BookingObservation.failed(status));
    }

    @Override
    Judged judge() {
        BookingJudgement j = BookingJudge.judge(parsed, observations);
        Map<String, Object> checks = new LinkedHashMap<>();
        for (Version v : Version.values()) {
            BookingCheckResult r = j.results().get(v);
            BookingObservation o = observations.get(v);
            if (r == null || o == null) {
                continue;
            }
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("passed", r.passed());
            Map<String, String> responses = new LinkedHashMap<>();
            Map<String, String> expectedResponses = new LinkedHashMap<>();
            for (RequestType t : parsed.value().order()) {
                responses.put(t.name(), String.valueOf(o.responses().get(t)));
                expectedResponses.put(t.name(), r.expectation().responses().get(t).name());
            }
            c.put("order", parsed.value().order().stream().map(Enum::name).toList());
            c.put("responses", responses);
            c.put("expectedResponses", expectedResponses);
            Map<String, String> db = new TreeMap<>();
            for (BookingRecord b : o.finalState()) {
                db.put(b.id(), (b.room().equals(parsed.value().room()) ? "" : b.room() + " ") + b.interval());
            }
            Map<String, String> expectedDb = new TreeMap<>();
            r.expectation().finalState().forEach((id, iv) -> expectedDb.put(id, iv.toString()));
            c.put("dbState", db);
            c.put("expectedDbState", expectedDb);
            c.put("overlaps", r.violations().stream().filter(x -> x.rule().equals(BookingRules.OVERLAP))
                    .map(Violation::actual).toList());
            c.put("violations", r.violations().stream()
                    .map(x -> x.rule() + " " + x.subjectId() + ": 기대 " + x.expected() + ", 실제 " + x.actual()).toList());
            checks.put(v.name(), c);
        }
        return new Judged(j.verdict(), checks);
    }

    private static Map<String, String> responseMap(BookingProbe.Result probe) {
        Map<String, String> m = new LinkedHashMap<>();
        probe.calls().forEach(c -> m.put(c.request(), c.outcome() + (c.httpStatus() == 0 ? "" : " " + c.httpStatus())));
        return m;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String name) {
        if (name == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
