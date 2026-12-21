package mergeguard.booking;

/** 요청 하나에 대한 API 응답 분류. */
public enum Response {
    ACCEPTED,
    REJECTED,
    /** 그 버전에 기능이 없어 명시적으로 건너뜀. */
    SKIPPED,
    /** 서버 오류·예기치 않은 API 누락. 기능 미지원으로 해석하지 않는다. */
    ERROR
}
