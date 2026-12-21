package mergeguard.runner.probe;

import java.util.List;

/** 도메인과 무관하게 실행기가 읽는 관측 결과의 공통 부분. */
public interface ProbeResult {
    /** OK, NOT_READY(제한 시간 안에 응답 없음), PROBE_FAILED(예기치 않은 응답·오류). */
    String status();

    String detail();

    /** 앱이 보고한 켜진 기능. 응답을 받기 전에 실패했으면 null. */
    List<String> features();
}
