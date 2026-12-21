package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 윈도우에서 빌드 도구를 부르는 명령만 바뀌고, 다른 OS와 다른 명령은 그대로인지 확인한다. */
class ExecHostTest {
    @TempDir
    Path src;

    @Test
    void 윈도우에서는_gradlew를_bat으로_부른다() throws Exception {
        Files.writeString(src.resolve("gradlew.bat"), "");
        assertEquals(List.of("cmd", "/c", "gradlew.bat", "--no-daemon", "bootJar"),
                Exec.forHost(List.of("sh", "gradlew", "--no-daemon", "bootJar"), src, true));
    }

    @Test
    void 윈도우에서는_mvnw와_mvn도_cmd로_부른다() throws Exception {
        Files.writeString(src.resolve("mvnw.cmd"), "");
        assertEquals(List.of("cmd", "/c", "mvnw.cmd", "-q", "package"), Exec.forHost(List.of("sh", "mvnw", "-q", "package"), src, true));
        assertEquals(List.of("cmd", "/c", "mvn", "-q", "package"), Exec.forHost(List.of("mvn", "-q", "package"), src, true));
    }

    @Test
    void 윈도우용_스크립트가_저장소에_없으면_바꾸지_않는다() {
        List<String> cmd = List.of("sh", "gradlew", "bootJar");
        assertEquals(cmd, Exec.forHost(cmd, src, true));
    }

    @Test
    void 다른_OS와_다른_명령은_그대로다() throws Exception {
        Files.writeString(src.resolve("gradlew.bat"), "");
        List<String> build = List.of("sh", "gradlew", "bootJar");
        assertEquals(build, Exec.forHost(build, src, false));
        List<String> git = List.of("git", "-C", "x", "status");
        assertEquals(git, Exec.forHost(git, src, true));
        List<String> docker = List.of("docker", "run", "img", "sh", "-c", "gradlew");
        assertEquals(docker, Exec.forHost(docker, src, true));
    }
}
