package mergeguard.inputgen;

public enum RejectReason {
    /** 형식·필수값·범위·추가 검사 위반. */
    INVALID,
    /** caseId를 뺀 내용이 앞선 유효 입력과 같음. */
    DUPLICATE
}
