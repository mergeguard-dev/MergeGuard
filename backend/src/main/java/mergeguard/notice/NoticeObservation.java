package mergeguard.notice;

import java.util.List;

import mergeguard.verdict.ObservationStatus;

/**
 * 한 버전을 실행해 얻은 관측값. M1에서는 테스트가 직접 만든다(실제 Git 실행 아님).
 *
 * @param status     실행 상태
 * @param deliveries 발송 기록. status가 OK가 아니면 비어 있다.
 */
public record NoticeObservation(ObservationStatus status, List<Delivery> deliveries) {
    public static NoticeObservation ok(List<Delivery> deliveries) {
        return new NoticeObservation(ObservationStatus.OK, List.copyOf(deliveries));
    }

    public static NoticeObservation failed(ObservationStatus status) {
        if (status == ObservationStatus.OK) {
            throw new IllegalArgumentException("failed()에는 OK가 아닌 상태를 넘긴다");
        }
        return new NoticeObservation(status, List.of());
    }
}
