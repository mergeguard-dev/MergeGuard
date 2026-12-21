package mergeguard.server;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/** 네 버전 실행기(runner/)를 한 번 부른다. 서버는 실행기의 명령줄 규약만 안다. */
public interface RunnerLauncher {
    /**
     * @param args    실행기 인자(run ... 또는 replay ...). 명령 이름은 포함하지 않는다
     * @param logFile 실행기의 표준 출력·오류를 남길 파일
     */
    Result launch(List<String> args, Path logFile, Duration timeout) throws IOException;

    record Result(int exitCode, boolean timedOut) {
    }
}
