package mergeguard.verdict;

import java.util.Map;
import java.util.Set;

/**
 * 규칙·대상 하나에 대한 버전 간 판정.
 *
 * @param key            규칙과 대상
 * @param classification 처음 나타난 시점에 따른 분류
 * @param firstSeen      위반이 처음 관측된 버전 (BASE → A/B → MERGED 순)
 * @param violatedIn     위반이 관측된 버전 전체 (FIXED 제외)
 * @param presentInMerged MERGED에도 남아 있는지
 * @param resolvedInFixed FIXED를 실행하지 않았으면 null, 실행했으면 FIXED에서 사라졌는지
 * @param evidence       버전별 위반 상세
 */
public record Finding(
        Violation.Key key,
        Classification classification,
        Version firstSeen,
        Set<Version> violatedIn,
        boolean presentInMerged,
        Boolean resolvedInFixed,
        Map<Version, Violation> evidence) {
}
