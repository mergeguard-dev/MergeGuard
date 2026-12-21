package mergeguard.booking;

import java.util.List;
import java.util.Map;

import mergeguard.verdict.ObservationStatus;

/**
 * 한 버전을 실행해 얻은 관측값. M1에서는 테스트가 직접 만든다(실제 Git 실행 아님).
 *
 * @param status     실행 상태
 * @param responses  요청별 응답
 * @param finalState 실행 후 DB의 확정 예약
 */
public record BookingObservation(ObservationStatus status, Map<RequestType, Response> responses, List<BookingRecord> finalState) {
    public static BookingObservation ok(Map<RequestType, Response> responses, List<BookingRecord> finalState) {
        return new BookingObservation(ObservationStatus.OK, Map.copyOf(responses), List.copyOf(finalState));
    }

    public static BookingObservation failed(ObservationStatus status) {
        if (status == ObservationStatus.OK) {
            throw new IllegalArgumentException("failed()에는 OK가 아닌 상태를 넘긴다");
        }
        return new BookingObservation(status, Map.of(), List.of());
    }
}
