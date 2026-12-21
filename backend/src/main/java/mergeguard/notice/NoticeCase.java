package mergeguard.notice;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import mergeguard.verdict.Version;

/**
 * 검증된 공지 입력. 생성은 NoticeCaseParser를 거친다.
 *
 * @param caseId     입력 ID (판정에는 쓰지 않는다)
 * @param noticeId   공지 ID
 * @param students   테스트 대상 전체 명단
 * @param department 학과 구독 집합 D
 * @param keyword    키워드 구독 집합 K
 */
public record NoticeCase(
        String caseId,
        String noticeId,
        List<String> students,
        Set<String> department,
        Set<String> keyword) {

    /** 버전별로 켜진 기능에 맞춘 수신 대상. */
    public Set<String> expectedRecipients(Version version) {
        return switch (version) {
            case BASE -> Set.of();
            case A -> department;
            case B -> keyword;
            case MERGED, FIXED -> {
                Set<String> union = new LinkedHashSet<>(department);
                union.addAll(keyword);
                yield Collections.unmodifiableSet(union);
            }
        };
    }
}
