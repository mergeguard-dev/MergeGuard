package mergeguard.notice;

import java.util.List;
import java.util.Map;
import java.util.Set;

import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/**
 * 한 버전의 발송 기록을 기대 수신자와 비교한 결과.
 *
 * @param version             검사한 버전
 * @param totalDeliveries     발송 기록 총건수
 * @param countsByStudent     학생별 수신 횟수 (받은 학생만)
 * @param duplicateRecipients 2회 이상 받은 학생과 횟수
 * @param excessDeliveries    대상자 기준 1회를 넘는 초과 건수 합
 * @param missing             받아야 하는데 받지 못한 학생
 * @param nonTarget           받으면 안 되는데 받은 학생과 횟수
 * @param violations          위 결과를 규칙·대상별로 펼친 목록
 */
public record NoticeCheckResult(
        Version version,
        int totalDeliveries,
        Map<String, Integer> countsByStudent,
        Map<String, Integer> duplicateRecipients,
        int excessDeliveries,
        Set<String> missing,
        Map<String, Integer> nonTarget,
        List<Violation> violations) {

    public boolean passed() {
        return violations.isEmpty();
    }
}
