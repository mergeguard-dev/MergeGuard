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

    static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).startsWith("windows");

    /**
     * 윈도우에서는 빌드 도구를 윈도우용 스크립트로 부른다. 기록에 남는 명령(sh gradlew ...)은 그대로 두고 실제로 띄울 때만 바꾼다.
     * sh gradlew는 gradlew.bat으로, sh mvnw는 mvnw.cmd로, mvn은 cmd를 거쳐 부른다. 윈도우용 스크립트가 저장소에 없으면 바꾸지 않는다
     * (Git Bash의 sh가 PATH에 있으면 그대로 돈다).
     */
    static List<String> forHost(List<String> cmd, Path cwd, boolean windows) {
        if (!windows || cmd.isEmpty()) {
            return cmd;
        }
        List<String> out = new java.util.ArrayList<>();
        if (cmd.size() >= 2 && cmd.get(0).equals("sh") && (cmd.get(1).equals("gradlew") || cmd.get(1).equals("mvnw"))) {
            String script = cmd.get(1).equals("gradlew") ? "gradlew.bat" : "mvnw.cmd";
            if (cwd == null || !Files.isRegularFile(cwd.resolve(script))) {
                return cmd;
            }
            out.addAll(List.of("cmd", "/c", script));
            out.addAll(cmd.subList(2, cmd.size()));
            return out;
        }
        if (cmd.get(0).equals("mvn")) {
            out.addAll(List.of("cmd", "/c", "mvn"));
            out.addAll(cmd.subList(1, cmd.size()));
            return out;
        }
        return cmd;
    }

    static Result run(List<String> cmd, Path cwd, Map<String, String> env, Duration timeout, Path logFile) {
        Path log = logFile;
        try {
            if (log == null) {
                log = Files.createTempFile("mergeguard-exec-", ".log");
            } else {
                Files.createDirectories(log.getParent());
            }
            ProcessBuilder pb = new ProcessBuilder(forHost(cmd, cwd, WINDOWS)).redirectErrorStream(true).redirectOutput(log.toFile());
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
