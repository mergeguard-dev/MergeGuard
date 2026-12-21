package mergeguard.booking;

/** 네 버전에 같은 순서로 보내는 두 요청. */
public enum RequestType {
    /** 기존 예약 종료 연장 (브랜치 A 기능). */
    EXTEND,
    /** 다음 예약 접수 (브랜치 B 기능). */
    BOOK
}
