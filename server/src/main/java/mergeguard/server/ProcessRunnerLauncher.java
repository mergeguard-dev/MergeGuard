package mergeguard.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/** runner/의 설치본(mergeguard-run)을 별도 프로세스로 실행한다. 셸을 거치지 않는다. */
public final class ProcessRunnerLauncher implements RunnerLauncher {
    private final Path command;

    public ProcessRunnerLauncher(Path command) {
        this.command = command;
    }

    @Override
    public Result launch(List<String> args, Path logFile, Duration timeout, CompletableFuture<Void> stop) throws IOException {
        return launch(args, logFile, timeout, stop, p -> { });
    }

    @Override
    public Result launch(List<String> args, Path logFile, Duration timeout, CompletableFuture<Void> stop, Consumer<ProcessHandle> started)
            throws IOException {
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
            try {
                started.accept(p.toHandle());
            } catch (RuntimeException e) {
                kill(p.toHandle()); // 부른 쪽이 실패로 적을 것이므로 혼자 돌게 두지 않는다
                throw e;
            }
            boolean timedOut = false;
            try {
                CompletableFuture.anyOf(p.onExit(), stop).get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                timedOut = true;
            } catch (ExecutionException e) {
                throw new IOException(e.getCause());
            }
            if (!p.isAlive()) {
                return new Result(p.exitValue(), false);
            }
            kill(p.toHandle());
            p.waitFor(10, TimeUnit.SECONDS);
            return new Result(-1, timedOut, !timedOut);
        } catch (InterruptedException e) {
            // 제한 시간이 아니라 서버가 꺼지면서 이 줄을 멈춘 것이다
            kill(p.toHandle());
            Thread.currentThread().interrupt();
            return new Result(-1, false, true);
        }
    }

    /** 실행기를 먼저 끝내 새 빌드나 앱을 띄우지 못하게 한 뒤, 그때까지 띄운 것을 모두 끝낸다. */
    static void kill(ProcessHandle p) {
        List<ProcessHandle> children = p.descendants().toList();
        p.destroyForcibly();
        for (ProcessHandle c : children) {
            c.descendants().forEach(ProcessHandle::destroyForcibly);
            c.destroyForcibly();
        }
    }
}
