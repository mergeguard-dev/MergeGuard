package mergeguard.verdict;

/** 같은 규칙·같은 대상의 위반이 처음 나타난 시점에 따른 분류. */
public enum Classification {
    /** BASE부터 실패. */
    PRE_EXISTING,
    /** BASE는 통과, A 또는 B에서 처음 실패. */
    BRANCH_FAILURE,
    /** BASE·A·B는 통과, MERGED에서 처음 실패. */
    MERGE_ONLY
}
