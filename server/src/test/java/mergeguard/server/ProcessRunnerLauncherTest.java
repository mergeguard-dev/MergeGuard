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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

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
                Duration.ofSeconds(10), new CompletableFuture<>());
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
                Duration.ofMillis(500), new CompletableFuture<>());
        assertTrue(r.timedOut());
        assertTrue(System.nanoTime() - t0 < 10_000_000_000L);
    }

    @Test
    void 실행_파일이_없으면_IOException() {
        ProcessRunnerLauncher l = new ProcessRunnerLauncher(tmp.resolve("missing"));
        assertThrows(IOException.class, () -> l.launch(List.of(), tmp.resolve("l.log"), Duration.ofSeconds(1), new CompletableFuture<>()));
    }

    @Test
    void 취소하면_실행기와_그가_띄운_프로세스까지_끝낸다() throws Exception {
        Path pid = tmp.resolve("child.pid");
        Path cmd = script("sleep 60 & echo $! > '" + pid + "'; wait");
        CompletableFuture<Void> stop = new CompletableFuture<>();
        CompletableFuture<RunnerLauncher.Result> running = CompletableFuture.supplyAsync(() -> {
            try {
                return new ProcessRunnerLauncher(cmd).launch(List.of(), tmp.resolve("l.log"), Duration.ofSeconds(50), stop);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        for (int i = 0; i < 200 && (!Files.exists(pid) || Files.readString(pid).isBlank()); i++) {
            Thread.sleep(50);
        }
        ProcessHandle child = ProcessHandle.of(Long.parseLong(Files.readString(pid).strip())).orElseThrow();
        assertTrue(child.isAlive());
        stop.complete(null);
        RunnerLauncher.Result r = running.get(10, TimeUnit.SECONDS);
        assertTrue(r.stopped());
        assertFalse(r.timedOut());
        child.onExit().get(10, TimeUnit.SECONDS);
    }

    @Test
    void 기다리던_줄이_끊기면_시간_초과가_아니라_멈춘_것으로_알린다() throws Exception {
        Path cmd = script("sleep 60");
        CompletableFuture<ProcessHandle> started = new CompletableFuture<>();
        CompletableFuture<RunnerLauncher.Result> result = new CompletableFuture<>();
        Thread t = new Thread(() -> {
            try {
                result.complete(new ProcessRunnerLauncher(cmd).launch(List.of(), tmp.resolve("l.log"), Duration.ofSeconds(50),
                        new CompletableFuture<>(), started::complete));
            } catch (IOException e) {
                result.completeExceptionally(e);
            }
        });
        t.start();
        ProcessHandle p = started.get(10, TimeUnit.SECONDS);
        t.interrupt();
        RunnerLauncher.Result r = result.get(10, TimeUnit.SECONDS);
        assertTrue(r.stopped());
        assertFalse(r.timedOut());
        p.onExit().get(10, TimeUnit.SECONDS);
    }
}
