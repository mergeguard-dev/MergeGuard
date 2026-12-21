package mergeguard.inputgen;

/**
 * 입력 하나(또는 기존 테스트 한 번)를 실행기에 넘긴 결과.
 *
 * @param ordinal     유효 입력 중 순서(1부터)
 * @param exitCode    실행기 종료 코드, 실행기가 끝나지 않았으면 -1
 * @param record      run.json, 읽지 못했으면 null
 * @param endOffsetMs 이 방식의 실행 시작부터 이 실행이 끝나 기록이 저장될 때까지
 * @param failure     실행기 밖에서 실패한 사유(시간 초과 등)
 */
public record InputRun(int ordinal, String label, int exitCode, RunRecord record, long endOffsetMs, String failure) {
}
