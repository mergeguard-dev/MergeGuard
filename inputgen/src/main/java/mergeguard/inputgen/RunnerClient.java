package mergeguard.inputgen;

import java.io.IOException;
import java.nio.file.Path;

/** 네 버전 실행기 호출. 실제 구현은 ProcessRunnerClient, 테스트는 가짜를 쓴다. */
public interface RunnerClient {

    /** @param failure 실행기 기록을 얻지 못한 사유. 기록이 있으면 null. */
    record RunnerResult(int exitCode, RunRecord record, String failure) {
    }

    RunnerResult run(Path input, Path runsDir) throws IOException;
}
