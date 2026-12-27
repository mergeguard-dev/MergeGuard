package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * 실행 환경을 준비하지 못한 이유를 나눠 알리는지 본다.
 * 진짜 Docker 대신 정해진 답만 하는 가짜 docker 명령을 쓴다(셸 스크립트라 윈도우에서는 건너뛴다).
 */
@DisabledOnOs(OS.WINDOWS)
class DockerPrepareTest {
    @TempDir
    Path tmp;

    private String fakeDocker(String body) throws IOException {
        Path f = tmp.resolve("docker-" + System.nanoTime());
        Files.writeString(f, "#!/bin/sh\n" + body + "\n");
        assertTrue(f.toFile().setExecutable(true));
        return f.toString();
    }

    @Test
    void Docker가_꺼져_있으면_격리_실행_불가로_알린다() throws IOException {
        String docker = fakeDocker("echo 'Cannot connect to the Docker daemon at unix:///var/run/docker.sock.' >&2; exit 1");
        Isolation.Docker.PrepareFailed e = assertThrows(Isolation.Docker.PrepareFailed.class,
                () -> Isolation.Docker.prepare("eclipse-temurin:21-jre", tmp, docker));
        assertEquals("ISOLATION_UNAVAILABLE", e.code());
        assertTrue(e.getMessage().contains("Cannot connect to the Docker daemon"), e.getMessage());
    }

    @Test
    void Docker는_켜져_있는데_이미지를_못_받으면_꺼졌다고_하지_않는다() throws IOException {
        // info는 되고, 이미지는 없고, 받기는 Docker Hub 한도(429)로 실패하는 상황
        String docker = fakeDocker("""
                case "$1" in
                  info) echo 27.0.0; exit 0 ;;
                  image) echo 'Error response from daemon: No such image' >&2; exit 1 ;;
                  pull) echo 'Error response from daemon: toomanyrequests: You have reached your unauthenticated pull rate limit.' >&2; exit 1 ;;
                esac
                exit 9""");
        Isolation.Docker.PrepareFailed e = assertThrows(Isolation.Docker.PrepareFailed.class,
                () -> Isolation.Docker.prepare("eclipse-temurin:21-jre", tmp, docker));
        assertEquals("IMAGE_UNAVAILABLE", e.code());
        assertTrue(e.getMessage().contains("eclipse-temurin:21-jre"), e.getMessage());
        assertTrue(e.getMessage().contains("toomanyrequests"), "원인 원문 한 줄을 그대로 전한다: " + e.getMessage());
        assertFalse(e.getMessage().contains("데몬"), e.getMessage());
    }

    @Test
    void 기본_실행_이미지는_다이제스트로_고정한다() {
        assertTrue(Main.DEFAULT_IMAGE.matches("eclipse-temurin:21-jre@sha256:[0-9a-f]{64}"), Main.DEFAULT_IMAGE);
    }

    @Test
    void 원인은_마지막_줄_하나만_전한다() {
        assertEquals("denied: requested access to the resource is denied",
                Isolation.Docker.lastLine("Trying to pull…\n\ndenied: requested access to the resource is denied\n"));
        assertEquals("원인을 알 수 없음", Isolation.Docker.lastLine("  \n"));
    }
}
