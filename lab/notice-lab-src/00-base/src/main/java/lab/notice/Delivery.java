package lab.notice;

/** 모의 발송 기록 한 건. */
public record Delivery(String noticeId, String studentId, String channel) {
}
