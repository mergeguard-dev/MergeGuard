package mergeguard.booking;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/**
 * 한 버전의 응답과 최종 DB 상태를 검사한다. 관측 형식 검사는 BookingJudge가 먼저 한다.
 * API 응답만 믿지 않고 DB 상태를 따로 비교한다.
 */
public final class BookingChecker {
    private static final String ABSENT = "없음";

    private BookingChecker() {
    }

    public static BookingCheckResult check(BookingCase input, Version version, BookingObservation observation) {
        BookingExpectation exp = input.expected(version);
        List<Violation> violations = new ArrayList<>();

        // 1. 같은 방 확정 예약끼리의 겹침
        List<BookingRecord> state = observation.finalState();
        for (int i = 0; i < state.size(); i++) {
            for (int j = i + 1; j < state.size(); j++) {
                BookingRecord a = state.get(i);
                BookingRecord b = state.get(j);
                if (a.room().equals(b.room()) && a.interval().overlaps(b.interval())) {
                    TreeSet<String> ids = new TreeSet<>(List.of(a.id(), b.id()));
                    violations.add(new Violation(BookingRules.OVERLAP, String.join("+", ids), "겹침 없음",
                            a.id() + " " + a.interval() + ", " + b.id() + " " + b.interval() + ", "
                                    + a.interval().overlapMinutes(b.interval()) + "분 겹침"));
                }
            }
        }

        // 2. 요청별 응답
        for (RequestType type : input.order()) {
            Response want = exp.responses().get(type);
            Response got = observation.responses().get(type);
            if (want != got) {
                violations.add(new Violation(BookingRules.RESPONSE, type.name(), want.name(), String.valueOf(got)));
            }
        }

        // 3. 최종 DB 상태
        Map<String, String> actual = new TreeMap<>();
        for (BookingRecord r : state) {
            actual.put(r.id(), describe(input.room(), r));
        }
        Map<String, String> expected = new TreeMap<>();
        exp.finalState().forEach((id, iv) -> expected.put(id, iv.toString()));
        TreeSet<String> ids = new TreeSet<>(actual.keySet());
        ids.addAll(expected.keySet());
        for (String id : ids) {
            String want = expected.getOrDefault(id, ABSENT);
            String got = actual.getOrDefault(id, ABSENT);
            if (!want.equals(got)) {
                violations.add(new Violation(BookingRules.STATE, id, want, got));
            }
        }

        return new BookingCheckResult(version, exp, List.copyOf(violations));
    }

    /** 입력과 같은 방이면 구간만, 다른 방이면 방 ID를 붙인다. */
    private static String describe(String room, BookingRecord r) {
        return room.equals(r.room()) ? r.interval().toString() : r.room() + " " + r.interval();
    }
}
