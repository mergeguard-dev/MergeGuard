package mergeguard.runner.probe;

import java.util.List;
import java.util.function.Function;

/**
 * 격리 환경에서 관측 프로그램 하나를 부르는 방법.
 *
 * @param mainClass  컨테이너 안에서 실행할 main 클래스 (인자: 기준 URL, 입력 JSON 경로, 결과 JSON 경로)
 * @param input      관측 프로그램 입력 (JSON으로 직렬화된다)
 * @param resultType 결과 JSON을 읽을 형식
 * @param inProcess  프로세스 격리에서 같은 JVM으로 부를 때 쓰는 함수 (기준 URL → 결과)
 * @param appArgs    앱에 더 넘길 인자. 검증된 값만 넣는다(컨테이너에서는 셸 문자열에 들어간다)
 * @param env        앱에 줄 환경변수. 검증된 이름과 값만 넣는다
 * @param services   앱과 같은 격리 네트워크에 함께 띄울 컨테이너(DB 등)
 */
public record ProbeCall(String mainClass, Object input, Class<? extends ProbeResult> resultType,
        Function<String, ProbeResult> inProcess, List<String> appArgs, java.util.Map<String, String> env,
        List<mergeguard.custom.Adapter.Service> services) {

    public ProbeCall(String mainClass, Object input, Class<? extends ProbeResult> resultType,
            Function<String, ProbeResult> inProcess, List<String> appArgs) {
        this(mainClass, input, resultType, inProcess, appArgs, java.util.Map.of(), List.of());
    }

    public ProbeCall(String mainClass, Object input, Class<? extends ProbeResult> resultType,
            Function<String, ProbeResult> inProcess) {
        this(mainClass, input, resultType, inProcess, List.of());
    }
}
