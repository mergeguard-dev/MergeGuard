package mergeguard.inputgen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * records/runs.csv 읽기·덧붙이기·점검. 헤더는 저장소의 기존 파일과 같아야 하고, 개발 폴더 사본에는 final_label을 채우지 않는다.
 */
public final class RunsCsv {
    public static final List<String> HEADER = List.of("run_id", "case_id", "method", "base_sha", "a_sha", "b_sha",
            "merged_tree", "rule_version", "prompt_version", "seed", "input_budget", "attempted", "executed",
            "invalid", "duplicate", "run_failed", "first_reproduction_ms", "generation_ms", "execution_ms",
            "prediction", "final_label", "evidence_path", "notes");

    private RunsCsv() {
    }

    /** 파일이 없으면 헤더 한 줄만 있는 새 파일을 만든다. 있으면 건드리지 않는다. */
    public static synchronized void createIfMissing(Path csv) throws IOException {
        if (Files.exists(csv)) {
            return;
        }
        if (csv.toAbsolutePath().getParent() != null) {
            Files.createDirectories(csv.toAbsolutePath().getParent());
        }
        Files.writeString(csv, String.join(",", HEADER) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
    }

    /** 헤더가 다르거나 이미 있는 run_id면 아무것도 쓰지 않고 IllegalStateException. */
    public static synchronized void append(Path csv, List<SummaryRow> rows) throws IOException {
        List<Map<String, String>> existing = read(csv);
        Set<String> ids = new HashSet<>();
        existing.forEach(r -> ids.add(r.get("run_id")));
        for (SummaryRow r : rows) {
            if (!ids.add(r.runId())) {
                throw new IllegalStateException("이미 있는 run_id: " + r.runId());
            }
        }
        StringBuilder sb = new StringBuilder();
        String before = Files.readString(csv, StandardCharsets.UTF_8);
        if (!before.isEmpty() && !before.endsWith("\n")) {
            sb.append('\n');
        }
        for (SummaryRow r : rows) {
            List<String> cells = List.of(r.runId(), r.caseId(), r.method().name(), n(r.baseSha()), n(r.aSha()),
                    n(r.bSha()), n(r.mergedTree()), n(r.ruleVersion()), n(r.promptVersion()), n(r.seed()),
                    String.valueOf(r.inputBudget()), String.valueOf(r.attempted()), String.valueOf(r.executed()),
                    String.valueOf(r.invalid()), String.valueOf(r.duplicate()), String.valueOf(r.runFailed()),
                    n(r.firstReproductionMs()), n(r.generationMs()), n(r.executionMs()), r.prediction().name(),
                    "", n(r.evidencePath()), n(r.notes()));
            List<String> quoted = new ArrayList<>();
            cells.forEach(c -> quoted.add(quote(c)));
            sb.append(String.join(",", quoted)).append('\n');
        }
        Files.writeString(csv, sb.toString(), StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }

    private static String n(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static String quote(String s) {
        String flat = s.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ');
        if (flat.contains(",") || flat.contains("\"")) {
            return "\"" + flat.replace("\"", "\"\"") + "\"";
        }
        return flat;
    }

    /** 헤더를 확인하고 줄마다 열 이름→값을 돌려준다. */
    public static List<Map<String, String>> read(Path csv) throws IOException {
        List<List<String>> records = parse(Files.readString(csv, StandardCharsets.UTF_8));
        if (records.isEmpty() || !records.get(0).equals(HEADER)) {
            throw new IllegalStateException("runs.csv 헤더가 예상과 다르다: "
                    + (records.isEmpty() ? "(빈 파일)" : records.get(0)));
        }
        List<Map<String, String>> out = new ArrayList<>();
        for (int i = 1; i < records.size(); i++) {
            List<String> rec = records.get(i);
            if (rec.size() != HEADER.size()) {
                throw new IllegalStateException((i + 1) + "번째 줄 열 수 " + rec.size() + " (기대 " + HEADER.size() + ")");
            }
            Map<String, String> m = new LinkedHashMap<>();
            for (int c = 0; c < HEADER.size(); c++) {
                m.put(HEADER.get(c), rec.get(c));
            }
            out.add(m);
        }
        return out;
    }

    static List<List<String>> parse(String text) {
        List<List<String>> out = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        boolean any = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    cell.append(ch);
                }
                continue;
            }
            switch (ch) {
                case '"' -> {
                    inQuotes = true;
                    any = true;
                }
                case ',' -> {
                    row.add(cell.toString());
                    cell.setLength(0);
                    any = true;
                }
                case '\r' -> {
                }
                case '\n' -> {
                    if (any || cell.length() > 0) {
                        row.add(cell.toString());
                        out.add(row);
                    }
                    row = new ArrayList<>();
                    cell.setLength(0);
                    any = false;
                }
                default -> {
                    cell.append(ch);
                    any = true;
                }
            }
        }
        if (any || cell.length() > 0) {
            row.add(cell.toString());
            out.add(row);
        }
        return out;
    }

    /**
     * 누락·중복 점검. labeledCopy가 false면(개발 폴더 사본) final_label이 채워진 줄도 문제로 본다.
     */
    public static List<String> check(List<Map<String, String>> rows, boolean labeledCopy) {
        List<String> problems = new ArrayList<>();
        Map<String, Integer> runIds = new HashMap<>();
        Map<String, EnumSet<Method>> byCase = new LinkedHashMap<>();
        for (Map<String, String> r : rows) {
            String id = r.get("run_id");
            if (runIds.merge(id, 1, Integer::sum) == 2) {
                problems.add("run_id 중복: " + id);
            }
            Method m;
            try {
                m = Method.valueOf(r.get("method"));
            } catch (IllegalArgumentException e) {
                problems.add(id + ": method 값 오류 " + r.get("method"));
                continue;
            }
            try {
                Prediction.valueOf(r.get("prediction"));
            } catch (IllegalArgumentException e) {
                problems.add(id + ": prediction 값 오류 " + r.get("prediction"));
            }
            EnumSet<Method> seen = byCase.computeIfAbsent(r.get("case_id"), k -> EnumSet.noneOf(Method.class));
            if (!seen.add(m)) {
                problems.add(r.get("case_id") + ": " + m + " 줄 중복");
            }
            if (!labeledCopy && !r.get("final_label").isEmpty()) {
                problems.add(id + ": 개발 사본에 final_label이 채워져 있음");
            }
        }
        byCase.forEach((c, seen) -> {
            for (Method m : Method.values()) {
                if (!seen.contains(m)) {
                    problems.add(c + ": " + m + " 줄 없음");
                }
            }
        });
        return problems;
    }
}
