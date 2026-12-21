package mergeguard.verdict;

import java.util.List;

/**
 * 실행 한 건의 판정.
 *
 * @param outcome  최종 상태
 * @param findings 규칙·대상별 판정 (VIOLATION일 때만 비어 있지 않다)
 * @param reasons  INVALID_INPUT·INCONCLUSIVE의 세부 원인 코드
 * @param fixedOnlyViolations FIXED에서 새로 생긴 위반 (FIXED 미실행이면 빈 목록)
 */
public record Verdict(
        Outcome outcome,
        List<Finding> findings,
        List<String> reasons,
        List<Violation> fixedOnlyViolations) {
}
