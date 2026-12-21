package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProcessRunnerLauncherTest {
    @TempDir
    Path tmp;

    Path script(String body) throws IOException {
        Path s = tmp.resolve("fake-run");
        Files.writeString(s, "#!/bin/sh\n" + body + "\n");
        Files.setPosixFilePermissions(s, PosixFilePermissions.fromString("rwxr-xr-x"));
        return s;
    }

    @Test
    void 인자를_그대로_넘기고_출력과_종료_코드를_남긴다() throws Exception {
        Path cmd = script("echo \"args: $*\"; echo oops >&2; exit 3");
        Path log = tmp.resolve("runner.log");
        RunnerLauncher.Result r = new ProcessRunnerLauncher(cmd).launch(List.of("run", "--a", "x y"), log,
                Duration.ofSeconds(10));
        assertEquals(3, r.exitCode());
        assertFalse(r.timedOut());
        String out = Files.readString(log);
        assertTrue(out.contains("args: run --a x y"), out);
        assertTrue(out.contains("oops"), out);
    }

    @Test
    void 제한_시간을_넘기면_프로세스를_끝내고_timedOut을_알린다() throws Exception {
        Path cmd = script("sleep 30");
        long t0 = System.nanoTime();
        RunnerLauncher.Result r = new ProcessRunnerLauncher(cmd).launch(List.of(), tmp.resolve("l.log"),
                Duration.ofMillis(500));
        assertTrue(r.timedOut());
        assertTrue(System.nanoTime() - t0 < 10_000_000_000L);
    }

    @Test
    void 실행_파일이_없으면_IOException() {
        ProcessRunnerLauncher l = new ProcessRunnerLauncher(tmp.resolve("missing"));
        assertThrows(IOException.class, () -> l.launch(List.of(), tmp.resolve("l.log"), Duration.ofSeconds(1)));
    }
}
