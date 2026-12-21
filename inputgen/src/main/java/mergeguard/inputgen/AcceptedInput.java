package mergeguard.inputgen;

/** 검사를 통과하고 중복도 아닌 입력. index는 제안 배열 안의 1부터 센 위치, json은 그 원소 하나. */
public record AcceptedInput(int index, String caseId, String json, String key) {
}
