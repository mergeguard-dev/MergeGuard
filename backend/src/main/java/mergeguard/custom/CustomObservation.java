package mergeguard.custom;

import java.util.List;
import java.util.Map;

import mergeguard.verdict.ObservationStatus;
import tools.jackson.databind.JsonNode;

/**
 * 직접 등록한 프로젝트의 한 버전 관측값.
 *
 * @param features  그 버전이 켜졌다고 보고한 기능
 * @param responses 단계 이름 → HTTP 상태 코드 또는 SKIPPED
 * @param statuses  단계 이름 → 보낸 순서대로의 상태 코드. succeeds 규칙이 보는 단계와 거절이 있었던 단계만 있다
 * @param tables    관측 표 이름 → 행(JSON 객체) 목록
 */
public record CustomObservation(ObservationStatus status, List<String> features, Map<String, String> responses,
        Map<String, List<JsonNode>> tables, Map<String, List<Integer>> statuses) {
    public static final String SKIPPED = "SKIPPED";

    public CustomObservation(ObservationStatus status, List<String> features, Map<String, String> responses,
            Map<String, List<JsonNode>> tables) {
        this(status, features, responses, tables, Map.of());
    }

    public static CustomObservation failed(ObservationStatus status) {
        return new CustomObservation(status, List.of(), Map.of(), Map.of());
    }
}
