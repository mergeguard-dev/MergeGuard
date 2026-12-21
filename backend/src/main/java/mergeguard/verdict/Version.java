package mergeguard.verdict;

/** 비교하는 코드 버전. FIXED는 최초 네 버전과 별도로 재검증할 때만 쓴다. */
public enum Version {
    BASE, A, B, MERGED, FIXED;

    /** 판정에 반드시 필요한 최초 네 버전. */
    public static final java.util.List<Version> REQUIRED = java.util.List.of(BASE, A, B, MERGED);
}
