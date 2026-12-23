package mergeguard.verdict;

/** 한 버전을 실행해 관측값을 얻었는지 여부. OK가 아니면 그 버전의 관측값을 판정에 쓰지 않는다. */
public enum ObservationStatus {
    OK, BUILD_FAILED, TIMEOUT, ENVIRONMENT_ERROR,
    /** 합치기 전 브랜치에서 되던 요청이 거절돼(404를 뺀 4xx) 끝까지 관측하지 못했다. 점검 환경의 문제가 아니라 합쳐서 생긴 문제일 수 있다. */
    REFUSED_AFTER_MERGE
}
