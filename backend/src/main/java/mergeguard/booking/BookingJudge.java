package mergeguard.booking;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.VerdictClassifier;
import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/**
 * 입력 검증 → 관측 유효성 → 버전별 검사 → 버전 간 분류 순으로 판정한다.
 * 응답 ERROR는 기능 미지원으로 해석하지 않고 SERVER_ERROR로 판정을 보류한다.
 */
public final class BookingJudge {
    private static final Set<String> KNOWN_IDS = Set.of(BookingIds.EXISTING, BookingIds.NEW);

    private BookingJudge() {
    }

    public static BookingJudgement judge(ParseResult<BookingCase> input, Map<Version, BookingObservation> observations) {
        if (!input.ok()) {
            return new BookingJudgement(new Verdict(Outcome.INVALID_INPUT, List.of(), input.errors(), List.of()), Map.of());
        }
        BookingCase c = input.value();

        List<Version> toCheck = new ArrayList<>(Version.REQUIRED);
        if (observations.containsKey(Version.FIXED)) {
            toCheck.add(Version.FIXED);
        }

        List<String> reasons = new ArrayList<>();
        Map<Version, BookingCheckResult> results = new EnumMap<>(Version.class);
        for (Version v : toCheck) {
            BookingObservation o = observations.get(v);
            String problem = problem(o);
            if (problem != null) {
                reasons.add(v + ":" + problem);
            } else {
                results.put(v, BookingChecker.check(c, v, o));
            }
        }

        if (!reasons.isEmpty()) {
            return new BookingJudgement(new Verdict(Outcome.INCONCLUSIVE, List.of(), List.copyOf(reasons), List.of()),
                    Collections.unmodifiableMap(results));
        }
        Map<Version, List<Violation>> violations = new EnumMap<>(Version.class);
        results.forEach((v, r) -> violations.put(v, r.violations()));
        return new BookingJudgement(VerdictClassifier.classify(violations), Collections.unmodifiableMap(results));
    }

    /** 판정에 쓸 수 없는 관측이면 원인 코드, 쓸 수 있으면 null. */
    private static String problem(BookingObservation o) {
        if (o == null) {
            return "MISSING_OBSERVATION";
        }
        if (o.status() != ObservationStatus.OK) {
            return o.status().name();
        }
        for (RequestType t : RequestType.values()) {
            if (o.responses().get(t) == null) {
                return "OBSERVATION_INVALID";
            }
        }
        Set<String> seen = new HashSet<>();
        for (BookingRecord r : o.finalState()) {
            if (r == null || r.interval() == null || !KNOWN_IDS.contains(r.id()) || !seen.add(r.id())
                    || r.room() == null || r.room().isBlank()
                    || r.interval().start() < 0 || r.interval().end() > 1440
                    || r.interval().start() >= r.interval().end()) {
                return "OBSERVATION_INVALID";
            }
        }
        if (o.responses().containsValue(Response.ERROR)) {
            return "SERVER_ERROR";
        }
        return null;
    }
}
