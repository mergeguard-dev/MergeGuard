package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RunStoreTest {
    @TempDir
    Path data;

    RunJob job(String id, RunStatus status) {
        return new RunJob(id, null, "run", status, "notice-lab", "notice", "c", "manual", "abc",
                new RunJob.Refs("a", "b", null), Instant.parse("2026-12-18T00:00:00Z"), null, null, null, null);
    }

    @Test
    void 저장한_실행은_새로_연_저장소에서도_읽힌다() throws Exception {
        RunStore s = new RunStore(data);
        s.create(job("R20261218-000000-0001", RunStatus.DONE), new byte[] {'{', '}'});
        RunStore again = new RunStore(data);
        assertEquals(RunStatus.DONE, again.find("R20261218-000000-0001").orElseThrow().status());
    }

    @Test
    void 서버가_꺼질_때_돌던_실행은_다시_열면_failed_SERVER_RESTARTED가_된다() throws Exception {
        RunStore s = new RunStore(data);
        s.create(job("R20261218-000000-0002", RunStatus.RUNNING), new byte[] {'{', '}'});
        s.create(job("R20261218-000000-0003", RunStatus.QUEUED), new byte[] {'{', '}'});
        RunStore again = new RunStore(data);
        for (String id : new String[] {"R20261218-000000-0002", "R20261218-000000-0003"}) {
            RunJob j = again.find(id).orElseThrow();
            assertEquals(RunStatus.FAILED, j.status());
            assertEquals("SERVER_RESTARTED", j.error().code());
            assertTrue(j.finishedAt() != null);
        }
    }

    @Test
    void 이상한_ID로는_폴더를_찾지_않는다() throws Exception {
        RunStore s = new RunStore(data);
        assertTrue(s.find("../x").isEmpty());
        assertTrue(s.find("R1").isEmpty());
    }
}
