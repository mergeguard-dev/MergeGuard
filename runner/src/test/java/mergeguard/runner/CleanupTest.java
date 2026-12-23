package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** 도중에 멈춘 실행의 뒷정리. 진짜 Docker 대신 부른 인자를 적어 두는 가짜 docker 명령을 쓴다. */
class CleanupTest {
    static final String ID = "R20261222-010203-ab12";

    @TempDir
    Path tmp;
    final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private boolean run(String docker) {
        return Cleanup.run(ID, docker, tmp, Duration.ZERO, new PrintStream(out, true, StandardCharsets.UTF_8));
    }

    private String fakeDocker(String body) throws IOException {
        Path f = tmp.resolve("docker");
        Files.writeString(f, "#!/bin/sh\necho \"$*\" >> '" + tmp.resolve("calls") + "'\n" + body + "\n");
        assertTrue(f.toFile().setExecutable(true));
        return f.toString();
    }

    @Test
    void 그_실행의_임시_폴더만_지운다() throws IOException {
        Path mine = Files.createDirectories(tmp.resolve("mergeguard-" + ID + "-123/A/src"));
        Files.writeString(mine.resolve("x"), "x");
        Path other = Files.createDirectories(tmp.resolve("mergeguard-R20261222-010203-ab13-9"));
        assertTrue(run(null));
        assertFalse(Files.exists(tmp.resolve("mergeguard-" + ID + "-123")));
        assertTrue(Files.exists(other));
    }

    @Test
    void 실행_ID가_아니면_거절한다() {
        assertThrows(IllegalArgumentException.class, () -> Cleanup.run("R2026", null, tmp, Duration.ZERO, System.out));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 그_실행_이름의_컨테이너와_네트워크를_지우고_다시_확인한다() throws IOException {
        String docker = fakeDocker("""
                d="$(dirname "$0")"
                case "$1 $2" in
                  "ps -aq") [ -e "$d/c" ] || echo c1 ;;
                  "rm -f") touch "$d/c" ;;
                  "network ls") [ -e "$d/n" ] || echo n1 ;;
                  "network rm") touch "$d/n" ;;
                esac""");
        assertTrue(run(docker), out.toString(StandardCharsets.UTF_8));
        String calls = Files.readString(tmp.resolve("calls"));
        assertTrue(calls.contains("ps -aq --filter name=mergeguard-r20261222-010203-ab12-"), calls);
        assertTrue(calls.contains("rm -f -v c1"), calls);
        assertTrue(calls.contains("network rm n1"), calls);
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 지우지_못했거나_Docker에_닿지_못하면_다_치웠다고_하지_않는다() throws IOException {
        assertFalse(run(fakeDocker("[ \"$1\" = ps ] && echo c1; exit 0")));
        assertFalse(run(fakeDocker("exit 1")));
        assertEquals(1, out.toString(StandardCharsets.UTF_8).lines().filter(l -> l.contains("Docker에 연결하지 못해")).count());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 약한_격리로_남은_그_실행의_앱만_끝낸다() throws Exception {
        Path src = tmp.resolve("Sleep.java");
        Files.writeString(src, "public class Sleep { public static void main(String[] a) throws Exception { Thread.sleep(60000); } }");
        assertEquals(0, javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", tmp.toString(), src.toString()));
        Path mine = jar(Files.createDirectories(tmp.resolve("mergeguard-" + ID + "-123/A")).resolve("app.jar"));
        Path other = jar(Files.createDirectories(tmp.resolve("mergeguard-R20261222-010203-ab13-9/A")).resolve("app.jar"));
        String command = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process a = new ProcessBuilder(command, "-Duser.timezone=UTC", "-jar", mine.toString()).start();
        Process b = new ProcessBuilder(command, "-Duser.timezone=UTC", "-jar", other.toString()).start();
        try {
            assertTrue(run(null));
            assertTrue(a.waitFor(10, java.util.concurrent.TimeUnit.SECONDS));
            assertTrue(b.isAlive());
            assertTrue(out.toString(StandardCharsets.UTF_8).contains("앱 프로세스 1개 끝냄"));
        } finally {
            a.destroyForcibly();
            b.destroyForcibly();
        }
    }

    private Path jar(Path at) throws IOException {
        java.util.jar.Manifest m = new java.util.jar.Manifest();
        m.getMainAttributes().putValue("Manifest-Version", "1.0");
        m.getMainAttributes().putValue("Main-Class", "Sleep");
        try (java.util.jar.JarOutputStream j = new java.util.jar.JarOutputStream(Files.newOutputStream(at), m)) {
            j.putNextEntry(new java.util.zip.ZipEntry("Sleep.class"));
            j.write(Files.readAllBytes(tmp.resolve("Sleep.class")));
        }
        return at;
    }
}
