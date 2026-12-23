package mergeguard.server;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** 네 버전 실행기(runner/)를 한 번 부른다. 서버는 실행기의 명령줄 규약만 안다. */
public interface RunnerLauncher {
    /**
     * @param args    실행기 인자(run ... 또는 replay ...). 명령 이름은 포함하지 않는다
     * @param logFile 실행기의 표준 출력·오류를 남길 파일
     * @param stop    완료되면 실행기를 도중에 끝낸다
     */
    Result launch(List<String> args, Path logFile, Duration timeout, CompletableFuture<Void> stop) throws IOException;

    /**
     * @param started 실행기 프로세스가 뜨면 한 번 부른다. 서버가 갑자기 꺼졌을 때 남은 실행기를 찾는 데 쓴다.
     *                프로세스를 띄우지 않는 구현은 부르지 않는다
     */
    default Result launch(List<String> args, Path logFile, Duration timeout, CompletableFuture<Void> stop, Consumer<ProcessHandle> started)
            throws IOException {
        return launch(args, logFile, timeout, stop);
    }

    /**
     * @param timedOut 제한 시간을 넘겨 끝냈다
     * @param stopped  stop 요청으로 끝냈다. 요청이 왔어도 실행기가 먼저 스스로 끝났으면 false
     */
    record Result(int exitCode, boolean timedOut, boolean stopped) {
        Result(int exitCode, boolean timedOut) {
            this(exitCode, timedOut, false);
        }
    }
}
