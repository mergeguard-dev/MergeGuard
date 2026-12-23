package mergeguard.inputgen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 브랜치 쌍 하나(평가 한 건)에 EXISTING·RANDOM·AI 방식을 실행기로 돌리고 records/runs.csv에 방식별 요약 한 줄씩 붙인다.
 * final_label은 채우지 않는다. 형식 오류·중복·실행 실패를 숨기거나 성공할 때까지 다시 만들지 않는다.
 */
public final class BatchDriver {

    /**
     * @param caseId         브랜치 쌍(평가 한 건)의 ID. 입력의 caseId와 다르다.
     * @param proposal       AI 제안 파일(Claude Code가 낸 JSON 배열). AI 방식이 없으면 null.
     * @param prompt         AI 제안에 쓴 요청문(prompt_version에 해시를 남긴다)
     * @param aiGenerationMs 사람이 잰 Claude Code 생성 시간. 모르면 null(가져오기 시간만 남고 notes에 표시).
     * @param smokeInput     EXISTING 방식에서 실행기를 돌릴 때 넘기는 고정 입력. 판정에는 팀 테스트 결과만 쓴다.
     * @param extraNote      모든 방식의 notes 끝에 붙일 말(연결 파일 해시, 동시에 돌린 수 등). 없으면 null.
     */
    public record Config(String caseId, InputKind domain, int k, long seed, Path proposal, Path prompt,
            Long aiGenerationMs, String model, Path smokeInput, Path out, Path csv, List<Method> methods,
            String extraNote) {

        public Config(String caseId, InputKind domain, int k, long seed, Path proposal, Path prompt,
                Long aiGenerationMs, String model, Path smokeInput, Path out, Path csv, List<Method> methods) {
            this(caseId, domain, k, seed, proposal, prompt, aiGenerationMs, model, smokeInput, out, csv, methods, null);
        }
    }

    public record Result(Path batchDir, List<SummaryRow> rows) {
    }

    private final Config cfg;
    private final RunnerClient runner;

    public BatchDriver(Config cfg, RunnerClient runner) {
        this.cfg = cfg;
        this.runner = runner;
    }

    public Result run() throws IOException {
        // 붙이기 전에 헤더부터 확인해, 몇십 분 실행한 뒤에 기록을 못 남기는 일을 막는다.
        RunsCsv.read(cfg.csv());
        Files.createDirectories(cfg.out());
        String batchId;
        Path batchDir;
        // 여러 건을 동시에 돌릴 때 같은 초에 같은 이름이 나오면 다시 뽑는다(폴더 만들기가 이름을 차지한다).
        while (true) {
            batchId = "B" + ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
                    + "-" + HexFormat.of().toHexDigits((short) ThreadLocalRandom.current().nextInt(1 << 16));
            batchDir = cfg.out().resolve(batchId);
            try {
                Files.createDirectory(batchDir);
                break;
            } catch (java.nio.file.FileAlreadyExistsException e) {
                // 다시 뽑는다
            }
        }
        Path runsDir = batchDir.resolve("runs");
        Files.createDirectories(runsDir);

        Map<Method, MethodOutcome> outcomes = new EnumMap<>(Method.class);
        Map<Method, ImportReport> imports = new EnumMap<>(Method.class);
        Map<Method, Long> generation = new EnumMap<>(Method.class);
        Map<Method, Long> execution = new EnumMap<>(Method.class);
        Map<Method, String> extraNotes = new EnumMap<>(Method.class);

        for (Method m : cfg.methods()) {
            Path dir = batchDir.resolve(m.name());
            Files.createDirectories(dir);
            switch (m) {
                case EXISTING -> {
                    long t0 = System.nanoTime();
                    Path smoke = dir.resolve("smoke-input.json");
                    Files.copy(cfg.smokeInput(), smoke);
                    InputRun run = execute(1, "existing", smoke, runsDir, t0);
                    execution.put(m, ms(t0));
                    outcomes.put(m, MethodEvaluator.existing(run));
                    extraNotes.put(m, "team_tests_only; smoke_input_sha256=" + Json.sha256(Files.readAllBytes(smoke)).substring(0, 12));
                }
                case RANDOM -> {
                    long t0 = System.nanoTime();
                    byte[] raw = cfg.domain().random(cfg.k(), cfg.seed()).getBytes(StandardCharsets.UTF_8);
                    ImportReport rep = ProposalImporter.read(raw, cfg.domain(), cfg.k());
                    List<Path> files = ProposalImporter.write(dir, raw, rep);
                    long gen = ms(t0);
                    runInputs(m, rep, files, runsDir, gen, outcomes, execution);
                    imports.put(m, rep);
                    generation.put(m, gen);
                    extraNotes.put(m, "generator=" + cfg.domain().randomVersion() + "; proposal_sha256="
                            + Json.sha256(raw).substring(0, 12));
                }
                case AI -> {
                    if (cfg.proposal() == null) {
                        throw new IllegalArgumentException("AI 방식에는 --proposal이 필요하다");
                    }
                    long t0 = System.nanoTime();
                    byte[] raw = Files.readAllBytes(cfg.proposal());
                    ImportReport rep = ProposalImporter.read(raw, cfg.domain(), cfg.k());
                    List<Path> files = ProposalImporter.write(dir, raw, rep);
                    long importMs = ms(t0);
                    long gen = (cfg.aiGenerationMs() == null ? 0 : cfg.aiGenerationMs()) + importMs;
                    runInputs(m, rep, files, runsDir, gen, outcomes, execution);
                    imports.put(m, rep);
                    generation.put(m, gen);
                    extraNotes.put(m, "model=" + (cfg.model() == null ? "unrecorded" : cfg.model())
                            + "; ai_generation_ms=" + (cfg.aiGenerationMs() == null ? "unrecorded" : cfg.aiGenerationMs())
                            + "; import_ms=" + importMs + "; proposal_sha256=" + Json.sha256(raw).substring(0, 12)
                            + importNotes(rep));
                }
            }
        }

        // 유효 개수가 다르면 같은 개수만 쓴 보조 판정을 남긴다.
        if (outcomes.containsKey(Method.RANDOM) && outcomes.containsKey(Method.AI)) {
            int mValid = Math.min(imports.get(Method.RANDOM).valid().size(), imports.get(Method.AI).valid().size());
            for (Method m : List.of(Method.RANDOM, Method.AI)) {
                MethodOutcome o = outcomes.get(m);
                extraNotes.merge(m, "equal_valid_m=" + mValid + "; equal_valid_prediction="
                        + MethodEvaluator.atValidCount(o, mValid) + "; valid=" + imports.get(m).valid().size()
                        + "; first_positive_valid=" + (o.firstPositiveValidOrdinal() == null ? "none"
                                : o.firstPositiveValidOrdinal()), (a, b) -> a + "; " + b);
            }
        }

        RunRecord ref = firstRecord(outcomes);
        String id = batchId;
        Path dirOfBatch = batchDir;
        List<SummaryRow> rows = new ArrayList<>();
        for (Method m : cfg.methods()) {
            MethodOutcome o = outcomes.get(m);
            ImportReport rep = imports.get(m);
            String notes = o.notes() + (extraNotes.containsKey(m) ? "; " + extraNotes.get(m) : "")
                    + (cfg.extraNote() == null ? "" : "; " + cfg.extraNote());
            rows.add(new SummaryRow(id + "-" + m.name(), cfg.caseId(), m,
                    ref == null ? null : ref.versions().get("BASE"), ref == null ? null : ref.versions().get("A"),
                    ref == null ? null : ref.versions().get("B"), ref == null ? null : ref.versions().get("MERGED"),
                    ref == null ? null : ref.ruleVersion(),
                    m == Method.AI ? promptVersion() : m == Method.RANDOM ? cfg.domain().randomVersion() : null,
                    m == Method.RANDOM ? String.valueOf(cfg.seed()) : null,
                    m == Method.EXISTING ? 0 : cfg.k(), rep == null ? 0 : rep.attempted(), o.executed(),
                    rep == null ? 0 : rep.invalidCount(), rep == null ? 0 : rep.duplicateCount(), o.runFailed(),
                    o.firstReproductionMs(), generation.get(m), execution.get(m), o.prediction(),
                    dirOfBatch.toString(), notes));
        }
        writeSummary(batchDir, rows, outcomes, imports);
        RunsCsv.append(cfg.csv(), rows);
        return new Result(batchDir, rows);
    }

    private void runInputs(Method m, ImportReport rep, List<Path> files, Path runsDir, long gen,
            Map<Method, MethodOutcome> outcomes, Map<Method, Long> execution) {
        long t1 = System.nanoTime();
        List<InputRun> runs = new ArrayList<>();
        for (int i = 0; i < files.size(); i++) {
            runs.add(execute(i + 1, rep.valid().get(i).caseId(), files.get(i), runsDir, t1));
        }
        execution.put(m, ms(t1));
        outcomes.put(m, MethodEvaluator.inputs(gen, runs));
    }

    private InputRun execute(int ordinal, String label, Path input, Path runsDir, long t0) {
        try {
            RunnerClient.RunnerResult r = runner.run(input, runsDir);
            return new InputRun(ordinal, label, r.exitCode(), r.record(), ms(t0), r.failure());
        } catch (IOException | RuntimeException e) {
            return new InputRun(ordinal, label, -1, null, ms(t0), "runner_error " + e.getMessage());
        }
    }

    private static long ms(long t0) {
        return (System.nanoTime() - t0) / 1_000_000;
    }

    private String promptVersion() throws IOException {
        if (cfg.prompt() == null || !Files.isRegularFile(cfg.prompt())) {
            return "unrecorded";
        }
        return cfg.prompt().getFileName() + "@" + Json.sha256(Files.readAllBytes(cfg.prompt())).substring(0, 12);
    }

    private static String importNotes(ImportReport r) {
        StringBuilder sb = new StringBuilder();
        if (r.topLevelError() != null) {
            sb.append("; proposal_error=").append(r.topLevelError());
        }
        if (r.overBudget() > 0) {
            sb.append("; over_budget=").append(r.overBudget());
        }
        if (r.shortfall() > 0) {
            sb.append("; shortfall=").append(r.shortfall());
        }
        return sb.toString();
    }

    private static RunRecord firstRecord(Map<Method, MethodOutcome> outcomes) {
        for (MethodOutcome o : outcomes.values()) {
            for (InputRun r : o.runs()) {
                if (r.record() != null && !r.record().versions().isEmpty()) {
                    return r.record();
                }
            }
        }
        return null;
    }

    private void writeSummary(Path batchDir, List<SummaryRow> rows, Map<Method, MethodOutcome> outcomes,
            Map<Method, ImportReport> imports) throws IOException {
        Map<String, Object> s = new LinkedHashMap<>();
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("caseId", cfg.caseId());
        c.put("domain", cfg.domain().id());
        c.put("k", cfg.k());
        c.put("seed", cfg.seed());
        c.put("proposal", cfg.proposal() == null ? null : cfg.proposal().toString());
        c.put("prompt", cfg.prompt() == null ? null : cfg.prompt().toString());
        c.put("model", cfg.model());
        c.put("aiGenerationMs", cfg.aiGenerationMs());
        c.put("methods", cfg.methods());
        s.put("config", c);
        Map<String, Object> methods = new LinkedHashMap<>();
        for (SummaryRow row : rows) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("row", row);
            List<Map<String, Object>> runs = new ArrayList<>();
            for (InputRun r : outcomes.get(row.method()).runs()) {
                Map<String, Object> x = new LinkedHashMap<>();
                x.put("ordinal", r.ordinal());
                x.put("input", r.label());
                x.put("exitCode", r.exitCode());
                x.put("runId", r.record() == null ? null : r.record().runId());
                x.put("outcome", r.record() == null ? null : r.record().outcome());
                x.put("mergeOnly", r.record() != null && r.record().mergeOnly());
                x.put("existingTests", MethodEvaluator.existingSignal(r.record()));
                x.put("endOffsetMs", r.endOffsetMs());
                x.put("failure", r.failure());
                runs.add(x);
            }
            m.put("runs", runs);
            ImportReport rep = imports.get(row.method());
            if (rep != null) {
                m.put("import", row.method().name() + "/import.json");
            }
            methods.put(row.method().name(), m);
        }
        s.put("methods", methods);
        Files.writeString(batchDir.resolve("summary.json"), Json.PRETTY.writeValueAsString(s) + "\n",
                StandardCharsets.UTF_8);
    }
}
