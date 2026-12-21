package mergeguard.inputgen;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * mergeguard-inputs 명령.
 * <pre>
 * import    --domain notice|booking --k 5 --proposal ai.json --out dir
 * generate  --domain notice|booking --k 5 --seed 20261218 [--out random.json]
 *           [--method targeted --repo 저장소 --a 브랜치 --b 브랜치 [--schema ../examples/input.schema.json]]
 *           targeted는 AI 없이 두 브랜치의 변경을 읽어 겹침과 경계를 겨냥한다. --repo를 빼면 변경 단서 없이 만든다
 * batch     --case ID --repo 실험저장소 --a 브랜치 --b 브랜치 --domain notice --k 5 --seed N
 *           [--proposal ai.json --prompt ../prompts/generate.md --model 이름 --ai-generation-ms N]
 *           [--methods EXISTING,RANDOM,AI] [--runner ../runner/build/install/mergeguard-run/bin/mergeguard-run]
 *           [--isolation docker|process] [--smoke smoke/notice-smoke.json] [--out batches] [--csv ../records/runs.csv]
 *           [--timeout-s 900]
 * check-csv --csv ../records/runs.csv [--labeled]
 * score     --csv 평가담당자_사본.csv
 * </pre>
 * 종료 코드: 0 정상, 1 점검 문제 있음, 64 사용법 오류.
 */
public final class Main {
    private static final PrintStream OUT = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
    private static final PrintStream ERR = new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8);

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            usage();
        }
        Map<String, String> o = new HashMap<>();
        for (int i = 1; i < args.length; i++) {
            if (!args[i].startsWith("--")) {
                usage();
            }
            String key = args[i].substring(2);
            if (key.equals("labeled")) {
                o.put(key, "true");
            } else if (i + 1 < args.length) {
                o.put(key, args[++i]);
            } else {
                usage();
            }
        }
        switch (args[0]) {
            case "import" -> doImport(o);
            case "generate" -> doGenerate(o);
            case "batch" -> doBatch(o);
            case "check-csv" -> doCheck(o);
            case "score" -> doScore(o);
            default -> usage();
        }
    }

    private static String req(Map<String, String> o, String k) {
        String v = o.get(k);
        if (v == null) {
            ERR.println("--" + k + " 필요");
            usage();
        }
        return v;
    }

    private static void doImport(Map<String, String> o) throws IOException {
        Domain d = Domain.of(req(o, "domain"));
        int k = Integer.parseInt(req(o, "k"));
        byte[] raw = Files.readAllBytes(Path.of(req(o, "proposal")));
        ImportReport r = ProposalImporter.read(raw, d, k);
        Path out = Path.of(req(o, "out"));
        List<Path> files = ProposalImporter.write(out, raw, r);
        OUT.printf("예산 K=%d  시도 %d  유효 %d  형식 오류 %d  중복 %d  예산 초과 %d  부족 %d%n", k, r.attempted(),
                r.valid().size(), r.invalidCount(), r.duplicateCount(), r.overBudget(), r.shortfall());
        if (r.topLevelError() != null) {
            OUT.println("제안 전체 오류: " + r.topLevelError());
        }
        for (Rejected x : r.rejected()) {
            OUT.printf("  %d번째 %s %s%n", x.index(), x.reason(), x.errors());
        }
        files.forEach(f -> OUT.println("  실행할 입력 " + f));
        OUT.println("기록 " + out.resolve("import.json"));
    }

    private static void doGenerate(Map<String, String> o) throws IOException {
        Domain domain = Domain.of(req(o, "domain"));
        int k = Integer.parseInt(req(o, "k"));
        long seed = Long.parseLong(req(o, "seed"));
        String json;
        if ("targeted".equals(o.get("method"))) {
            var schema = Json.MAPPER.readTree(Path.of(o.getOrDefault("schema", "../examples/input.schema.json")).toFile());
            var base = Json.MAPPER.readTree(RandomInputGenerator.generate(domain, 1, seed)).get(0);
            TargetedInputGenerator.Hints hints = !o.containsKey("repo") ? TargetedInputGenerator.Hints.NONE
                    : DiffHints.from(gitDiff(o.get("repo"), req(o, "b"), req(o, "a")), gitDiff(o.get("repo"), req(o, "a"), req(o, "b")), base);
            json = TargetedInputGenerator.generate(domain, schema, hints, k, seed);
        } else {
            json = RandomInputGenerator.generate(domain, k, seed);
        }
        if (o.containsKey("out")) {
            Files.writeString(Path.of(o.get("out")), json, StandardCharsets.UTF_8);
        } else {
            OUT.print(json);
        }
    }

    /** 공통 조상에서 to까지의 변경(git diff from...to). */
    private static String gitDiff(String repo, String from, String to) throws IOException {
        Process p = new ProcessBuilder("git", "-C", repo, "diff", "-U0", "--no-color", "--no-ext-diff", from + "..." + to, "--")
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (p.waitFor() != 0) {
                throw new IOException("git diff 실패: " + from + "..." + to);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
        return out;
    }

    private static void doBatch(Map<String, String> o) throws IOException {
        Domain d = Domain.of(req(o, "domain"));
        List<Method> methods = new ArrayList<>();
        for (String m : o.getOrDefault("methods", "EXISTING,RANDOM,AI").split(",")) {
            methods.add(Method.valueOf(m.trim()));
        }
        Path smoke = Path.of(o.getOrDefault("smoke", "smoke/" + d.id() + "-smoke.json"));
        BatchDriver.Config cfg = new BatchDriver.Config(req(o, "case"), d, Integer.parseInt(req(o, "k")),
                Long.parseLong(req(o, "seed")), o.containsKey("proposal") ? Path.of(o.get("proposal")) : null,
                Path.of(o.getOrDefault("prompt", "../prompts/generate.md")),
                o.containsKey("ai-generation-ms") ? Long.valueOf(o.get("ai-generation-ms")) : null, o.get("model"),
                smoke, Path.of(o.getOrDefault("out", "batches")), Path.of(o.getOrDefault("csv", "../records/runs.csv")),
                methods);
        RunnerClient client = new ProcessRunnerClient(
                Path.of(o.getOrDefault("runner", "../runner/build/install/mergeguard-run/bin/mergeguard-run")),
                Path.of(req(o, "repo")), req(o, "a"), req(o, "b"), o.getOrDefault("isolation", "docker"),
                Long.parseLong(o.getOrDefault("timeout-s", "900")));
        BatchDriver.Result res = new BatchDriver(cfg, client).run();
        OUT.println("묶음 " + res.batchDir());
        OUT.printf("%-9s %-13s %5s %5s %5s %5s %5s %10s  %s%n", "방식", "판정", "시도", "실행", "오류", "중복", "실패",
                "최초재현ms", "비고");
        for (SummaryRow r : res.rows()) {
            OUT.printf("%-9s %-13s %5d %5d %5d %5d %5d %10s  %s%n", r.method(), r.prediction(), r.attempted(),
                    r.executed(), r.invalid(), r.duplicate(), r.runFailed(),
                    r.firstReproductionMs() == null ? "-" : r.firstReproductionMs(), r.notes());
        }
        OUT.println("runs.csv에 " + res.rows().size() + "줄 추가: " + cfg.csv());
    }

    private static void doCheck(Map<String, String> o) throws IOException {
        List<String> problems = RunsCsv.check(RunsCsv.read(Path.of(req(o, "csv"))), o.containsKey("labeled"));
        problems.forEach(p -> OUT.println("문제 " + p));
        OUT.println(problems.isEmpty() ? "점검 통과" : "문제 " + problems.size() + "건");
        System.exit(problems.isEmpty() ? 0 : 1);
    }

    private static void doScore(Map<String, String> o) throws IOException {
        List<Map<String, String>> rows = RunsCsv.read(Path.of(req(o, "csv")));
        Score.Report rep = Score.compute(rows);
        rep.problems().forEach(p -> OUT.println("문제 " + p));
        print("전체 결과", rep.methods());
        rep.byDomain().forEach((d, ms) -> print("도메인 " + d, ms));
        if (!rep.equalValid().isEmpty()) {
            print("보조: 같은 유효 입력 수만 비교", rep.equalValid());
        }
        OUT.printf("충돌 사례 차이: AI만 %d, 무작위만 %d, 둘 다 %d, 둘 다 실패 %d, 기존 테스트가 놓치고 다른 방식이 찾음 %d%n",
                rep.onlyAi(), rep.onlyRandom(), rep.both(), rep.neither(), rep.existingMissedOtherFound());
        System.exit(rep.problems().isEmpty() ? 0 : 1);
    }

    private static void print(String title, Map<Method, Score.MethodScore> scores) {
        OUT.println(title);
        OUT.printf("  %-9s %-22s %-22s %-10s %s%n", "방식", "충돌: 발견/미탐/미판정", "정상: 정상/오탐/미판정", "실행불가율",
                "최초재현 중앙값ms");
        scores.forEach((m, s) -> OUT.printf("  %-9s %2d/%-2d: %d/%d/%-12d %2d/%-2d: %d/%d/%-12d %-10s %s%s%n", m,
                s.found(), s.conflictCases(), s.found(), s.missed(), s.conflictInconclusive(), s.normalCorrect(),
                s.normalCases(), s.normalCorrect(), s.falsePositives(), s.normalInconclusive(),
                s.unexecutableRate() == null ? "해당 없음" : String.format("%.3f", s.unexecutableRate()),
                s.medianFirstReproductionMs() == null ? "-" : String.format("%.0f (발견 %d건)", s.medianFirstReproductionMs(), s.found()),
                s.provisional() ? "  [잠정치: 미판정 있음]" : ""));
    }

    private static void usage() {
        ERR.println("""
                mergeguard-inputs import    --domain notice|booking --k 5 --proposal ai.json --out dir
                mergeguard-inputs generate  --domain notice|booking --k 5 --seed N [--out file]
                mergeguard-inputs batch     --case ID --repo 실험저장소 --a 브랜치 --b 브랜치 --domain notice --k 5 --seed N
                                            [--proposal ai.json] [--prompt ../prompts/generate.md] [--model 이름]
                                            [--ai-generation-ms N] [--methods EXISTING,RANDOM,AI] [--runner 경로]
                                            [--isolation docker|process] [--smoke 파일] [--out batches]
                                            [--csv ../records/runs.csv] [--timeout-s 900]
                mergeguard-inputs check-csv --csv runs.csv [--labeled]
                mergeguard-inputs score     --csv 평가담당자_사본.csv""");
        System.exit(64);
    }
}
