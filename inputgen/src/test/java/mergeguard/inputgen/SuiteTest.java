package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SuiteTest {
    static final String S3 = ProposalImporterTest.S3;

    /** 실행 횟수를 세는 가짜 실행기. 같은 주문을 취소도 확정도 하면(또는 공지에서 S02가 양쪽에 있으면) MERGE_ONLY. */
    static final class Counting implements RunnerClient {
        final AtomicInteger calls = new AtomicInteger();
        final AtomicInteger running = new AtomicInteger();
        final AtomicInteger maxRunning = new AtomicInteger();
        volatile boolean failAll;

        @Override
        public RunnerResult run(Path input, Path runsDir) throws java.io.IOException {
            int now = running.incrementAndGet();
            maxRunning.accumulateAndGet(now, Math::max);
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            running.decrementAndGet();
            String id = "R" + calls.incrementAndGet();
            if (failAll) {
                return new RunnerResult(-1, null, "timeout");
            }
            boolean hit = Files.readString(input).contains("\"confirms\" : [ \"O1\"");
            return new RunnerResult(hit ? 1 : 0, RunRecord.of(hit ? RunJson.mergeOnly(id) : RunJson.pass(id)), null);
        }
    }

    private static Suite.Options options(Path dir, int jobs, int limit, Long seedBase) {
        return new Suite.Options(dir.resolve("cases.csv"), 3, seedBase, List.of(Method.EXISTING, Method.RANDOM, Method.AI),
                Path.of("unused"), "process", 5, dir.resolve("batches"), dir.resolve("runs.csv"), dir.resolve("generate.md"),
                "claude-test", dir.resolve("smoke"), jobs, limit);
    }

    /** 사례 n건짜리 목록. 홀수 번째는 등록한 프로젝트(stockroom 연결 파일), 짝수 번째는 공지. missing에 든 번호는 제안 파일을 만들지 않는다. */
    private static void write(Path dir, int n, List<Integer> missing) throws Exception {
        Files.createDirectories(dir.resolve("repo"));
        Files.createDirectories(dir.resolve("smoke"));
        Files.writeString(dir.resolve("generate.md"), "prompt v1");
        Files.writeString(dir.resolve("smoke/notice-smoke.json"), ProposalImporterTest.notice("smoke", "N01", "\"S01\"", "", ""));
        Files.copy(SchemaRandomGeneratorTest.STOCKROOM, dir.resolve("adapter.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        // 저장소에 두는 모양의 규칙 파일. 실행기에는 rule만 꺼낸 배열이 넘어가야 한다.
        Files.copy(SchemaRandomGeneratorTest.STOCKROOM.resolveSibling("rules.json"), dir.resolve("rules.json"),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        // CRLF와 모르는 열(app)이 있어도 읽는다.
        StringBuilder sb = new StringBuilder("case_id,app,repo,a,b,domain,adapter,rules,seed,proposal\r\n");
        for (int i = 1; i <= n; i++) {
            String id = String.format("case-%02d", i);
            Path proposal = dir.resolve(id + ".json");
            if (i % 2 == 1) {
                if (!missing.contains(i)) {
                    Files.writeString(proposal, "[" + AdapterKindTest.stock("ai-1", AdapterKindTest.OK) + ","
                            + AdapterKindTest.stock("ai-2", AdapterKindTest.OK.replace("\"confirms\":[]", "\"confirms\":[\"O1\"]")) + "]");
                }
                sb.append(id).append(",stock,repo,feature/a,feature/b,,adapter.json,rules.json,,").append(id).append(".json\r\n");
            } else {
                if (!missing.contains(i)) {
                    Files.write(proposal, ProposalImporterTest.array(ProposalImporterTest.notice("c1", "N01", S3, "\"S01\"", "\"S03\"")));
                }
                sb.append(id).append(",notice,repo,feature/a,feature/b,notice,,,").append(100 + i).append(',').append(id).append(".json\r\n");
            }
        }
        Files.writeString(dir.resolve("cases.csv"), sb.toString());
    }

    private static PrintStream quiet() {
        return new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
    }

    @Test
    void 여러_건을_동시에_돌려도_사례마다_세_줄이_온전히_붙는다(@TempDir Path dir) throws Exception {
        write(dir, 12, List.of());
        Counting fake = new Counting();
        List<Suite.Case> given = java.util.Collections.synchronizedList(new ArrayList<>());
        Suite.Result res = Suite.run(options(dir, 4, 0, 1000L), c -> {
            given.add(c);
            return fake;
        }, quiet());
        assertTrue(res.complete(), res.toString());
        Suite.Case stock = given.stream().filter(c -> c.caseId().equals("case-01")).findFirst().orElseThrow();
        tools.jackson.databind.JsonNode passed = Json.MAPPER.readTree(stock.rules().toFile());
        assertEquals("STOCK_NOT_ABOVE_INITIAL", passed.get(0).path("id").asString());
        assertTrue(given.stream().filter(c -> c.caseId().equals("case-02")).findFirst().orElseThrow().rules() == null);
        assertEquals(12, res.done().size());
        List<Map<String, String>> rows = RunsCsv.read(dir.resolve("runs.csv"));
        assertEquals(36, rows.size());
        assertTrue(RunsCsv.check(rows, false).isEmpty(), RunsCsv.check(rows, false).toString());
        assertTrue(fake.maxRunning.get() > 1 && fake.maxRunning.get() <= 4, "동시 실행 " + fake.maxRunning.get());
        Map<String, String> ai = row(rows, "case-01", "AI");
        assertEquals("POSITIVE", ai.get("prediction"));
        assertEquals("2", ai.get("executed"));
        Map<String, String> rnd = row(rows, "case-03", "RANDOM");
        assertEquals("random-schema-v1", rnd.get("prompt_version"));
        assertEquals("1003", rnd.get("seed"));                       // seed 열이 비면 seed-base + 사례 순번
        assertTrue(rnd.get("notes").contains("suite_jobs=4") && rnd.get("notes").contains("adapter_sha256="), rnd.get("notes"));
        assertEquals("102", row(rows, "case-02", "RANDOM").get("seed"));
        assertEquals("random-v1", row(rows, "case-02", "RANDOM").get("prompt_version"));
    }

    @Test
    void 끊긴_뒤_다시_돌리면_기록된_사례는_건너뛰고_남은_것만_돈다(@TempDir Path dir) throws Exception {
        write(dir, 5, List.of());
        Counting first = new Counting();
        Suite.Result part = Suite.run(options(dir, 1, 2, 1000L), c -> first, quiet());
        assertEquals(List.of("case-01", "case-02"), part.done());
        assertEquals(3, part.notStarted().size());
        assertFalse(part.complete());
        // 도중에 끊겨 줄을 붙이지 못한 묶음 폴더가 남아 있어도 상관없다.
        Files.createDirectories(dir.resolve("batches/B20270101-000000-dead/runs"));
        Counting second = new Counting();
        Suite.Result rest = Suite.run(options(dir, 2, 0, 1000L), c -> second, quiet());
        assertEquals(List.of("case-01", "case-02"), rest.skipped());
        assertEquals(3, rest.done().size());
        assertTrue(rest.complete());
        List<Map<String, String>> rows = RunsCsv.read(dir.resolve("runs.csv"));
        assertEquals(15, rows.size());
        assertTrue(RunsCsv.check(rows, false).isEmpty());
        Counting third = new Counting();
        assertTrue(Suite.run(options(dir, 2, 0, 1000L), c -> third, quiet()).complete());
        assertEquals(0, third.calls.get());
    }

    @Test
    void 제안이_아직_없는_사례는_돌리지_않고_알린다(@TempDir Path dir) throws Exception {
        write(dir, 4, List.of(2, 3));
        Counting fake = new Counting();
        Suite.Result res = Suite.run(options(dir, 2, 0, 1000L), c -> fake, quiet());
        assertEquals(List.of("case-02", "case-03"), res.waiting());
        assertEquals(2, res.done().size());
        assertFalse(res.complete());
        assertEquals(6, RunsCsv.read(dir.resolve("runs.csv")).size());
    }

    @Test
    void 목록에_문제가_있으면_아무것도_실행하지_않는다(@TempDir Path dir) throws Exception {
        write(dir, 3, List.of());
        Files.writeString(dir.resolve("cases.csv"), Files.readString(dir.resolve("cases.csv"))
                + "case-01,stock,repo,x,y,notice,,,1,p.json\r\n"                 // 같은 case_id
                + "case-08,stock,nowhere,x,y,notice,,,1,p.json\r\n"              // 없는 저장소
                + "case-09,stock,repo,x,y,notice,adapter.json,rules.json,1,p.json\r\n"   // 둘 다 적음
                + "case-10,stock,repo,x,y,,adapter.json,,1,p.json\r\n"          // 규칙 없음
                + "case-11,stock,repo,x,y,,adapter.json,bad-rules.json,1,p.json\r\n");   // 읽을 수 없는 규칙
        Files.writeString(dir.resolve("bad-rules.json"), "[{\"id\":\"X\",\"type\":\"nope\"}]");
        Counting fake = new Counting();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThrows(IllegalArgumentException.class,
                () -> Suite.run(options(dir, 2, 0, 1000L), c -> fake, new PrintStream(out, true, StandardCharsets.UTF_8)));
        String log = out.toString(StandardCharsets.UTF_8);
        for (String want : List.of("case-01가 2번째 줄과 같다", "저장소가 없다", "하나만 적는다", "함께 적는다", "규칙 파일 오류")) {
            assertTrue(log.contains(want), want + "\n" + log);
        }
        assertEquals(0, fake.calls.get());
        assertFalse(Files.exists(dir.resolve("runs.csv")));
        // seed 열도 seed-base도 없으면 실행 전에 알린다.
        write(dir, 3, List.of());
        assertThrows(IllegalArgumentException.class, () -> Suite.run(options(dir, 1, 0, null), c -> fake, quiet()));
    }

    @Test
    void 실행이_하나도_끝나지_않는_사례가_이어지면_새_사례를_시작하지_않는다(@TempDir Path dir) throws Exception {
        write(dir, 8, List.of());
        Counting fake = new Counting();
        fake.failAll = true;
        Suite.Result res = Suite.run(options(dir, 1, 0, 1000L), c -> fake, quiet());
        assertEquals(Suite.STOP_AFTER_DEAD_CASES, res.done().size());
        assertEquals(8 - Suite.STOP_AFTER_DEAD_CASES, res.notStarted().size());
        // 돌린 사례는 숨기지 않고 미판정으로 남는다.
        List<Map<String, String>> rows = RunsCsv.read(dir.resolve("runs.csv"));
        assertEquals(3 * Suite.STOP_AFTER_DEAD_CASES, rows.size());
        rows.forEach(r -> assertEquals("INCONCLUSIVE", r.get("prediction")));
    }

    private static Map<String, String> row(List<Map<String, String>> rows, String caseId, String method) {
        List<Map<String, String>> hit = new ArrayList<>();
        rows.forEach(r -> {
            if (r.get("case_id").equals(caseId) && r.get("method").equals(method)) {
                hit.add(r);
            }
        });
        assertEquals(1, hit.size(), caseId + " " + method);
        return hit.get(0);
    }
}
