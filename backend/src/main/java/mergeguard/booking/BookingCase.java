package mergeguard.booking;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mergeguard.verdict.Version;

/**
 * 검증된 예약 입력. 생성은 BookingCaseParser를 거친다.
 *
 * @param caseId        입력 ID (판정에는 쓰지 않는다)
 * @param room          실습실 ID
 * @param existing      기존 예약
 * @param extendMinutes 연장할 분
 * @param newBooking    새 예약 요청 구간
 * @param order         요청을 보내는 순서
 */
public record BookingCase(
        String caseId,
        String room,
        Interval existing,
        int extendMinutes,
        Interval newBooking,
        List<RequestType> order) {

    /** 연장을 승인했을 때 기존 예약의 구간. */
    public Interval extended() {
        return new Interval(existing.start(), existing.end() + extendMinutes);
    }

    /** 버전별로 켜진 기능과 "먼저 확정된 예약 우선" 규칙에 따른 기대 결과. */
    public BookingExpectation expected(Version version) {
        Map<String, Interval> state = new LinkedHashMap<>();
        state.put(BookingIds.EXISTING, existing);
        Map<RequestType, Response> responses = new EnumMap<>(RequestType.class);
        for (RequestType type : order) {
            if (!enabled(version, type)) {
                responses.put(type, Response.SKIPPED);
                continue;
            }
            String id = type == RequestType.EXTEND ? BookingIds.EXISTING : BookingIds.NEW;
            Interval candidate = type == RequestType.EXTEND
                    ? new Interval(state.get(BookingIds.EXISTING).start(), state.get(BookingIds.EXISTING).end() + extendMinutes)
                    : newBooking;
            boolean conflict = state.entrySet().stream()
                    .anyMatch(e -> !e.getKey().equals(id) && e.getValue().overlaps(candidate));
            if (conflict) {
                responses.put(type, Response.REJECTED);
            } else {
                responses.put(type, Response.ACCEPTED);
                state.put(id, candidate);
            }
        }
        return new BookingExpectation(Map.copyOf(responses), Map.copyOf(state));
    }

    /** BASE는 둘 다 없음, A는 연장, B는 접수, MERGED·FIXED는 둘 다. */
    public static boolean enabled(Version version, RequestType type) {
        return switch (version) {
            case BASE -> false;
            case A -> type == RequestType.EXTEND;
            case B -> type == RequestType.BOOK;
            case MERGED, FIXED -> true;
        };
    }
}
