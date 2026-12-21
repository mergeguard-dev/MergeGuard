package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RunsCsvTest {

    static SummaryRow row(String runId, String caseId, Method method, Prediction p, String notes) {
        return new SummaryRow(runId, caseId, method, "base", "a", "b", "merged", "notice@1", "", "", 5, 5, 5, 0, 0, 0,
                null, 10L, 20L, p, "runs/x", notes);
    }

    static Path csvWithHeader(Path dir) throws Exception {
        Path csv = dir.resolve("runs.csv");
        Files.writeString(csv, String.join(",", RunsCsv.HEADER) + "\n");
        return csv;
    }

    @Test
    void 헤더_순서대로_한_줄을_붙이고_final_label은_비운다(@TempDir Path dir) throws Exception {
        Path csv = csvWithHeader(dir);
        RunsCsv.append(csv, List.of(row("B1-AI", "dry-01", Method.AI, Prediction.POSITIVE, "a, \"b\"\nc")));
        List<Map<String, String>> rows = RunsCsv.read(csv);
        assertEquals(1, rows.size());
        Map<String, String> r = rows.get(0);
        assertEquals("B1-AI", r.get("run_id"));
        assertEquals("AI", r.get("method"));
        assertEquals("POSITIVE", r.get("prediction"));
        assertEquals("", r.get("final_label"));
        assertEquals("", r.get("first_reproduction_ms"));
        assertEquals("a, \"b\" c", r.get("notes"));
    }

    @Test
    void 헤더가_다르면_붙이지_않는다(@TempDir Path dir) throws Exception {
        Path csv = dir.resolve("runs.csv");
        Files.writeString(csv, "run_id,case_id\n");
        assertThrows(IllegalStateException.class,
                () -> RunsCsv.append(csv, List.of(row("x", "c", Method.AI, Prediction.NEGATIVE, ""))));
        assertEquals("run_id,case_id\n", Files.readString(csv));
    }

    @Test
    void 이미_있는_run_id는_붙이지_않는다(@TempDir Path dir) throws Exception {
        Path csv = csvWithHeader(dir);
        RunsCsv.append(csv, List.of(row("x", "c", Method.AI, Prediction.NEGATIVE, "")));
        assertThrows(IllegalStateException.class,
                () -> RunsCsv.append(csv, List.of(row("x", "c2", Method.AI, Prediction.NEGATIVE, ""))));
        assertEquals(1, RunsCsv.read(csv).size());
    }

    @Test
    void 점검은_중복과_빠진_방식과_정답_열을_찾는다(@TempDir Path dir) throws Exception {
        Path csv = csvWithHeader(dir);
        RunsCsv.append(csv, List.of(
                row("1", "c1", Method.EXISTING, Prediction.NEGATIVE, ""),
                row("2", "c1", Method.RANDOM, Prediction.NEGATIVE, ""),
                row("3", "c1", Method.AI, Prediction.NEGATIVE, ""),
                row("4", "c2", Method.EXISTING, Prediction.NEGATIVE, ""),
                row("5", "c2", Method.EXISTING, Prediction.NEGATIVE, "")));
        assertTrue(RunsCsv.check(RunsCsv.read(csv), false).stream().noneMatch(p -> p.contains("c1")));
        List<String> problems = RunsCsv.check(RunsCsv.read(csv), false);
        assertTrue(problems.stream().anyMatch(p -> p.contains("c2") && p.contains("EXISTING") && p.contains("중복")),
                problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.contains("c2") && p.contains("RANDOM")), problems.toString());
        Files.writeString(csv, Files.readString(csv).replace("POSITIVE,,", "POSITIVE,CONFLICT,"));
        Files.writeString(csv, Files.readString(csv).replaceFirst("NEGATIVE,,", "NEGATIVE,NORMAL,"));
        assertTrue(RunsCsv.check(RunsCsv.read(csv), false).stream().anyMatch(p -> p.contains("final_label")));
        assertTrue(RunsCsv.check(RunsCsv.read(csv), true).stream().noneMatch(p -> p.contains("final_label")));
    }
}
