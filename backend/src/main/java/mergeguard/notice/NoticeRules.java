package mergeguard.notice;

/** 공지 알림 규칙 코드. */
public final class NoticeRules {
    /** 대상자가 2회 이상 받음. */
    public static final String DUPLICATE = "NOTICE_DUPLICATE";
    /** 대상자가 받지 못함. */
    public static final String MISSING = "NOTICE_MISSING";
    /** 대상이 아닌 학생이 받음. */
    public static final String NON_TARGET = "NOTICE_NON_TARGET";

    private NoticeRules() {
    }
}
