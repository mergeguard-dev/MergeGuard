package mergeguard.notice;

import java.util.Map;

import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;

/**
 * 공지 사례 한 건의 판정과 버전별 검사 결과.
 *
 * @param verdict 최종 판정
 * @param results 관측을 얻은 버전별 검사 결과 (판정 불가 버전은 없음)
 */
public record NoticeJudgement(Verdict verdict, Map<Version, NoticeCheckResult> results) {
}
