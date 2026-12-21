package mergeguard.booking;

import java.util.List;

import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/**
 * 한 버전의 예약 관측을 기대와 비교한 결과.
 *
 * @param version     검사한 버전
 * @param expectation 그 버전의 기대값
 * @param violations  규칙·대상별 위반
 */
public record BookingCheckResult(Version version, BookingExpectation expectation, List<Violation> violations) {
    public boolean passed() {
        return violations.isEmpty();
    }
}
