package mergeguard.notice;

/**
 * 모의 발송기가 남긴 발송 기록 한 건.
 *
 * @param noticeId  공지 ID
 * @param studentId 받은 학생 ID
 * @param channel   발송 경로 (예: DEPARTMENT, KEYWORD)
 */
public record Delivery(String noticeId, String studentId, String channel) {
}
