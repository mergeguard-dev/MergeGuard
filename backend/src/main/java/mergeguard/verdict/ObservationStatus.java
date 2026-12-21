package mergeguard.verdict;

/** 한 버전을 실행해 관측값을 얻었는지 여부. OK가 아니면 그 버전의 관측값을 판정에 쓰지 않는다. */
public enum ObservationStatus {
    OK, BUILD_FAILED, TIMEOUT, ENVIRONMENT_ERROR
}
