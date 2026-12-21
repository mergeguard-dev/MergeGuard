package mergeguard.runner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** 외부 명령 실행. 출력은 파일로 받아 파이프가 막히지 않게 한다. */
final class Exec {
    record Result(int exit, String output, boolean timedOut) {
        boolean ok() {
            return !timedOut && exit == 0;
        }
    }

    private Exec() {
    }

    static Result run(List<String> cmd, Path cwd, Map<String, String> env, Duration timeout, Path logFile) {
        Path log = logFile;
        try {
            if (log == null) {
                log = Files.createTempFile("mergeguard-exec-", ".log");
            } else {
                Files.createDirectories(log.getParent());
            }
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log.toFile());
            if (cwd != null) {
                pb.directory(cwd.toFile());
            }
            pb.environment().putAll(env);
            Process p = pb.start();
            boolean done = p.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!done) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
            }
            String out = Files.readString(log, StandardCharsets.UTF_8);
            return new Result(done ? p.exitValue() : -1, out, !done);
        } catch (IOException e) {
            return new Result(-1, "명령을 시작하지 못함: " + e.getMessage(), false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Result(-1, "중단됨", false);
        } finally {
            if (logFile == null && log != null) {
                try {
                    Files.deleteIfExists(log);
                } catch (IOException ignored) {
                    // 임시 로그 삭제 실패는 결과에 영향이 없다.
                }
            }
        }
    }

    static Result run(List<String> cmd, Path cwd, Duration timeout) {
        return run(cmd, cwd, Map.of(), timeout, null);
    }
}
