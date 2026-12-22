package mergeguard.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** runner/의 설치본(mergeguard-run)을 별도 프로세스로 실행한다. 셸을 거치지 않는다. */
public final class ProcessRunnerLauncher implements RunnerLauncher {
    private final Path command;

    public ProcessRunnerLauncher(Path command) {
        this.command = command;
    }

    @Override
    public Result launch(List<String> args, Path logFile, Duration timeout) throws IOException {
        if (!Files.isExecutable(command)) {
            throw new IOException("실행기 없음 또는 실행 권한 없음: " + command
                    + " (runner에서 ./gradlew installDist를 먼저 실행)");
        }
        List<String> cmd = new ArrayList<>();
        cmd.add(command.toString());
        cmd.addAll(args);
        try {
            Install.batSafe(cmd);
        } catch (IllegalArgumentException e) {
            throw new IOException(e.getMessage(), e);
        }
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(logFile.toFile()));
        ChildEnv.scrub(pb);
        pb.environment().put("LC_ALL", "C.UTF-8");
        Process p = pb.start();
        try {
            if (p.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                return new Result(p.exitValue(), false);
            }
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
            p.waitFor(10, TimeUnit.SECONDS);
            return new Result(-1, true);
        } catch (InterruptedException e) {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            return new Result(-1, true);
        }
    }
}
