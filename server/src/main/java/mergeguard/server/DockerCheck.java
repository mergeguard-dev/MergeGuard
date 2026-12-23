package mergeguard.server;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/** 지금 리눅스 컨테이너를 띄울 수 있는 Docker에 닿는지. 시작 스크립트와 같은 기준이다. */
final class DockerCheck {
    /** 창을 여러 개 열어도 docker 명령이 쌓이지 않게 잠깐 기억한다 */
    private static final long KEEP = Duration.ofSeconds(3).toNanos();
    private final String command;
    private boolean last;
    private long checkedAt;
    private boolean checked;

    DockerCheck(String command) {
        this.command = command;
    }

    synchronized boolean available() {
        if (!checked || System.nanoTime() - checkedAt > KEEP) {
            last = probe();
            checked = true;
            checkedAt = System.nanoTime();
        }
        return last;
    }

    private boolean probe() {
        try {
            Process p = new ProcessBuilder(command, "info", "--format", "{{.OSType}}").redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(10, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            try (InputStream in = p.getInputStream()) {
                // 윈도우 컨테이너만 되는 Docker는 실행 이미지를 띄우지 못한다
                return p.exitValue() == 0 && !new String(in.readAllBytes(), StandardCharsets.UTF_8).strip().equals("windows");
            }
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
