package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BatchDriverTest {

    /** 입력 파일 내용에 S02가 department와 keyword 양쪽에 있으면 MERGE_ONLY를 돌려주는 가짜 실행기. */
    static final class FakeRunner implements RunnerClient {
        final List<Path> seen = new ArrayList<>();
        boolean failAll;

        @Override
        public RunnerResult run(Path input, Path runsDir) throws java.io.IOException {
            seen.add(input);
            String id = "R" + seen.size();
            if (failAll) {
                return new RunnerResult(-1, null, "timeout");
            }
            String s = Files.readString(input);
            boolean overlap = s.matches("(?s).*\"department\"\\s*:\\s*\\[[^]]*\"S02\".*\"keyword\"\\s*:\\s*\\[[^]]*\"S02\".*");
            return new RunnerResult(overlap ? 1 : 0,
                    RunRecord.of(overlap ? RunJson.mergeOnly(id) : RunJson.pass(id)), null);
        }
    }

    static final String S3 = ProposalImporterTest.S3;

    static BatchDriver.Config config(Path dir, Path proposal) throws Exception {
        Path csv = dir.resolve("runs.csv");
        Files.writeString(csv, String.join(",", RunsCsv.HEADER) + "\n");
        Path prompt = dir.resolve("generate.md");
        Files.writeString(prompt, "prompt v1");
        Path smoke = dir.resolve("smoke.json");
        Files.writeString(smoke, ProposalImporterTest.notice("smoke", "N01", "\"S01\"", "", ""));
        return new BatchDriver.Config("dry-01", Domain.NOTICE, 3, 99L, proposal, prompt, null, "claude-test",
                smoke, dir.resolve("batches"), csv, List.of(Method.EXISTING, Method.RANDOM, Method.AI));
    }

    @Test
    void 세_방식을_실행하고_요약_세_줄을_붙인다(@TempDir Path dir) throws Exception {
        Path proposal = dir.resolve("ai.json");
        byte[] raw = ProposalImporterTest.array(
                ProposalImporterTest.notice("c1", "N01", S3, "\"S01\"", "\"S03\""),
                ProposalImporterTest.notice("c2", "N01", S3, "\"S01\",\"S02\"", "\"S02\""),
                "{\"caseId\":\"bad\"}");
        Files.write(proposal, raw);
        FakeRunner fake = new FakeRunner();
        BatchDriver.Config cfg = config(dir, proposal);
        BatchDriver.Result res = new BatchDriver(cfg, fake).run();

        assertArrayEquals(raw, Files.readAllBytes(proposal));
        List<Map<String, String>> rows = RunsCsv.read(cfg.csv());
        assertEquals(3, rows.size());
        assertTrue(RunsCsv.check(rows, false).isEmpty(), RunsCsv.check(rows, false).toString());
        Map<String, String> ai = rows.stream().filter(r -> r.get("method").equals("AI")).findFirst().orElseThrow();
        assertEquals("3", ai.get("attempted"));
        assertEquals("1", ai.get("invalid"));
        assertEquals("2", ai.get("executed"));
        assertEquals("POSITIVE", ai.get("prediction"));
        assertEquals("", ai.get("final_label"));
        assertTrue(ai.get("prompt_version").startsWith("generate.md@"), ai.get("prompt_version"));
        Map<String, String> ex = rows.stream().filter(r -> r.get("method").equals("EXISTING")).findFirst().orElseThrow();
        assertEquals("NEGATIVE", ex.get("prediction"));
        assertEquals("0", ex.get("attempted"));
        Map<String, String> rnd = rows.stream().filter(r -> r.get("method").equals("RANDOM")).findFirst().orElseThrow();
        assertEquals("99", rnd.get("seed"));
        assertEquals("3", rnd.get("input_budget"));
        // 실행기는 EXISTING 1번 + RANDOM 유효 입력 + AI 유효 입력 2개만 받는다.
        int randomValid = Integer.parseInt(rnd.get("attempted")) - Integer.parseInt(rnd.get("invalid"))
                - Integer.parseInt(rnd.get("duplicate"));
        assertEquals(1 + randomValid + 2, fake.seen.size());
        assertTrue(Files.isRegularFile(res.batchDir().resolve("summary.json")));
        assertTrue(Files.isRegularFile(res.batchDir().resolve("AI/proposal.original.json")));
        assertTrue(Files.isRegularFile(res.batchDir().resolve("RANDOM/proposal.original.json")));
        assertTrue(ai.get("notes").contains("equal_valid_m="), ai.get("notes"));
    }

    @Test
    void 실행기가_응답하지_않으면_실행_실패로_세고_미판정이다(@TempDir Path dir) throws Exception {
        Path proposal = dir.resolve("ai.json");
        Files.write(proposal, ProposalImporterTest.array(ProposalImporterTest.notice("c1", "N01", S3, "\"S01\"", "")));
        FakeRunner fake = new FakeRunner();
        fake.failAll = true;
        BatchDriver.Config cfg = config(dir, proposal);
        new BatchDriver(cfg, fake).run();
        for (Map<String, String> r : RunsCsv.read(cfg.csv())) {
            assertEquals("INCONCLUSIVE", r.get("prediction"), r.toString());
        }
        Map<String, String> ai = RunsCsv.read(cfg.csv()).stream().filter(r -> r.get("method").equals("AI"))
                .findFirst().orElseThrow();
        assertEquals("1", ai.get("run_failed"));
        assertEquals("0", ai.get("executed"));
    }

    @Test
    void AI_제안이_없으면_AI_줄을_만들지_않는다(@TempDir Path dir) throws Exception {
        BatchDriver.Config base = config(dir, null);
        BatchDriver.Config cfg = new BatchDriver.Config(base.caseId(), base.domain(), base.k(), base.seed(), null,
                base.prompt(), null, null, base.smokeInput(), base.out(), base.csv(), List.of(Method.EXISTING, Method.RANDOM));
        new BatchDriver(cfg, new FakeRunner()).run();
        assertEquals(List.of("EXISTING", "RANDOM"),
                RunsCsv.read(cfg.csv()).stream().map(r -> r.get("method")).toList());
        assertTrue(new String(Files.readAllBytes(cfg.csv()), StandardCharsets.UTF_8).endsWith("\n"));
    }
}
