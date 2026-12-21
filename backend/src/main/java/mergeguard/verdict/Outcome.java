package mergeguard.verdict;

/** 실행 한 건의 최종 상태. 규칙별 분류(Classification)는 VIOLATION일 때 Finding에 붙는다. */
public enum Outcome {
    INVALID_INPUT,
    TEXT_CONFLICT,
    INCONCLUSIVE,
    VIOLATION,
    PASS
}
