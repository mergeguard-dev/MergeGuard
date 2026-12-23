package mergeguard.inputgen;

import java.util.List;

/**
 * 제안 하나를 가져온 결과.
 *
 * @param attempted     입력 예산 안에서 시도한 원소 수. 배열 자체가 깨지면 예산 K 전체를 시도한 것으로 센다.
 * @param overBudget    K를 넘어 시도하지 않은 원소 수
 * @param shortfall     K보다 모자란 원소 수 (채우지 않는다)
 * @param topLevelError 배열로 읽을 수 없을 때의 사유
 */
public record ImportReport(InputKind domain, int budget, int attempted, int overBudget, int shortfall,
        String topLevelError, List<AcceptedInput> valid, List<Rejected> rejected) {

    public int invalidCount() {
        if (topLevelError != null) {
            return attempted;
        }
        return (int) rejected.stream().filter(r -> r.reason() == RejectReason.INVALID).count();
    }

    public int duplicateCount() {
        return (int) rejected.stream().filter(r -> r.reason() == RejectReason.DUPLICATE).count();
    }
}
