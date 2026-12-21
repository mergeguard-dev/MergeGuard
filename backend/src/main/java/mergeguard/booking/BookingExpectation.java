package mergeguard.booking;

import java.util.Map;

/**
 * 한 버전에서 기대하는 응답과 최종 예약 상태.
 *
 * @param responses  요청별 기대 응답
 * @param finalState 예약 ID별 기대 구간 (없어야 하는 예약은 키가 없다)
 */
public record BookingExpectation(Map<RequestType, Response> responses, Map<String, Interval> finalState) {
}
