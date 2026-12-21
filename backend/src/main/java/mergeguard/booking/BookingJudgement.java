package mergeguard.booking;

import java.util.Map;

import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;

/** 예약 사례 한 건의 판정과 버전별 검사 결과. */
public record BookingJudgement(Verdict verdict, Map<Version, BookingCheckResult> results) {
}
