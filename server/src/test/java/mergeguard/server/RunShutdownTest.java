package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.json.JsonMapper;

/** 점검이 도는 동안 서버를 끄거나 서버가 갑자기 꺼졌을 때. 서버를 띄우지 않고 RunService만 만든다. */
class RunShutdownTest {
    @TempDir
    Path tmp;
    final FakeRunner fake = new FakeRunner();
    final ExecutorService executor = Executors.newSingleThreadExecutor();
    RunStore store;
    RunService runs;

    @BeforeEach
    void setUp() throws Exception {
        MergeGuardProperties props = new MergeGuardProperties(null, "docker", tmp.resolve("data").toString(), null, null, null,
                List.of(new MergeGuardProperties.Project("notice-lab", "notice", "t", TestRepos.noticeLike(tmp.resolve("repo")).toString(), null)),
                null, null);
        open(props);
        this.props = props;
    }

    MergeGuardProperties props;

    void open(MergeGuardProperties props) throws Exception {
        store = new RunStore(tmp.resolve("data"));
        runs = new RunService(new ProjectRegistry(props.projects(), tmp.resolve("projects")),
                new InputValidator(Path.of(System.getProperty("mergeguard.examples", "../examples")).resolve("input.schema.json")), store, fake, executor, props,
                new AnalysisStore(tmp.resolve("data")), new CustomProjects(), new WeakIsolation("docker", tmp.resolve("data")));
    }

    @AfterEach
    void tearDown() {
        fake.reset();
        executor.shutdownNow();
    }

    String submit() throws Exception {
        Path example = Path.of(System.getProperty("mergeguard.examples", "../examples")).resolve("notice-overlap.json");
        return runs.submit(new RunService.CreateRun("notice-lab", "feature/department", "feature/keyword", null, null, null,
                JsonMapper.builder().build().readTree(example.toFile()), null, null)).runId();
    }

    void drain() throws Exception {
        executor.submit(() -> { }).get(20, TimeUnit.SECONDS);
    }

    List<List<String>> cleanups() {
        return fake.calls.stream().filter(c -> c.get(0).equals("cleanup")).toList();
    }

    @Test
    void 서버를_끄면_돌던_점검을_멈추고_치운_뒤_서버를_꺼서_멈췄다고_적는다() throws Exception {
        fake.mode = FakeRunner.Mode.BLOCK;
        fake.release = new CountDownLatch(1);
        String first = submit();
        String second = submit();
        assertTrue(fake.blocked.await(10, TimeUnit.SECONDS));
        assertTrue(Files.exists(store.dir(first).resolve(Leftover.FILE)));
        runs.close();
        runs.awaitClosed();
        for (String id : List.of(first, second)) {
            assertEquals("SERVER_STOPPED", store.find(id).orElseThrow().error().code());
        }
        assertFalse(store.find(first).orElseThrow().error().message().contains("제한 시간"));
        drain();
        assertEquals(1, cleanups().size(), fake.calls.toString());
        assertEquals(2, fake.calls.size(), "기다리던 점검은 시작하지 않는다: " + fake.calls);
        assertFalse(Files.exists(store.dir(first).resolve(Leftover.FILE)));
    }

    @Test
    void 끝까지_돈_점검은_치울_것이_없다() throws Exception {
        String id = submit();
        drain();
        assertEquals(RunStatus.DONE, store.find(id).orElseThrow().status());
        assertFalse(Files.exists(store.dir(id).resolve(Leftover.FILE)));
        assertEquals(List.of(), cleanups());
    }

    /** 실행기까지 뜬 채로 서버가 갑자기 꺼진 기록 */
    void crashed(String id, Leftover l) throws Exception {
        RunJob j = new RunJob(id, null, "run", RunStatus.RUNNING, "notice-lab", "notice", "c", "s", "0", new RunJob.Refs("a", "b", null),
                Instant.now(), Instant.now(), null, null, null);
        store.create(j, new byte[] {'{', '}'});
        Files.createDirectories(store.runnerRuns(id).resolve("R20260101-000000-abcd"));
        store.markLeftover(id, l);
    }

    @Test
    void 갑자기_꺼졌으면_다시_켤_때_남은_실행기를_끝내고_그_실행의_것만_치운다() throws Exception {
        Process gone = new ProcessBuilder("true").start();
        Leftover.Proc oldServer = Leftover.Proc.of(gone.toHandle());
        gone.waitFor();
        Process runner = new ProcessBuilder("sleep", "60").start();
        crashed("R20260101-000000-0001", new Leftover("docker", oldServer, null).runner(runner.toHandle()));
        // 번호는 같아도 시작한 시각이 다르면 다른 프로그램이다
        Process other = new ProcessBuilder("sleep", "60").start();
        crashed("R20260101-000000-0002", new Leftover("docker", oldServer, new Leftover.Proc(other.pid(), Instant.EPOCH)));
        // 다른 MergeGuard 서버가 지금 돌리고 있는 점검
        crashed("R20260101-000000-0003", Leftover.of("docker"));
        try {
            open(props);
            runs.sweepOnStart();
            drain();
            assertTrue(runner.waitFor(5, TimeUnit.SECONDS));
            assertTrue(other.isAlive());
            assertEquals(2, cleanups().size(), cleanups().toString());
            assertEquals(List.of("cleanup", "R20260101-000000-abcd", "--isolation", "docker"), cleanups().get(0));
            RunJob j = store.find("R20260101-000000-0001").orElseThrow();
            assertEquals("SERVER_RESTARTED", j.error().code());
            assertTrue(j.error().message().contains("다시 켤 때 치웠습니다"), j.error().message());
            assertEquals(java.util.Set.of("R20260101-000000-0003"), store.leftovers().keySet());
        } finally {
            runner.destroyForcibly();
            other.destroyForcibly();
        }
    }

    @Test
    void 다시_켤_때도_치우지_못하면_다음을_위해_남겨_둔다() throws Exception {
        Process gone = new ProcessBuilder("true").start();
        Leftover.Proc oldServer = Leftover.Proc.of(gone.toHandle());
        gone.waitFor();
        crashed("R20260101-000000-0001", new Leftover("docker", oldServer, null));
        open(props);
        fake.cleanupExit = 1;
        runs.sweepOnStart();
        drain();
        assertEquals(1, store.leftovers().size());
        assertFalse(store.find("R20260101-000000-0001").orElseThrow().error().message().contains("치웠습니다"));
    }
}
