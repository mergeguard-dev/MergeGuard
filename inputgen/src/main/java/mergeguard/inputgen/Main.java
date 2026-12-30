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
 * suite     --cases 사례목록.csv --k 5 --csv runs.csv [--seed-base N] [--jobs 2] [--limit N] (batch의 나머지 옵션과 같다)
 *           목록의 사례를 모두 돌린다. runs.csv에 이미 있는 사례는 건너뛰므로 끊긴 뒤 같은 명령으로 이어 한다
 * 등록한 프로젝트: import, generate, batch에 --domain 대신 --adapter 연결파일 (batch는 --rules 승인된_규칙도)
 * check-csv --csv ../records/runs.csv [--labeled]
 * score     --csv 평가담당자_사본.csv
 * </pre>
 * 종료 코드: 0 정상, 1 점검 문제 있음, 2 suite에 남은 사례 있음, 64 사용법 오류.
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
            case "suite" -> doSuite(o);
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

    /** --adapter가 있으면 연결 파일로 등록한 프로젝트, 없으면 --domain의 공지·예약. */
    private static InputKind kind(Map<String, String> o) throws IOException {
        if (!o.containsKey("adapter")) {
            return Domain.of(req(o, "domain"));
        }
        if (o.containsKey("domain") && !"custom".equals(o.get("domain"))) {
            ERR.println("--adapter를 주면 --domain은 빼거나 custom으로 둔다");
            usage();
        }
        try {
            return AdapterKind.load(Path.of(o.get("adapter")));
        } catch (IllegalArgumentException e) {
            ERR.println(e.getMessage());
            System.exit(64);
            return null;
        }
    }

    private static void doImport(Map<String, String> o) throws IOException {
        InputKind d = kind(o);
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
        InputKind kind = kind(o);
        int k = Integer.parseInt(req(o, "k"));
        long seed = Long.parseLong(req(o, "seed"));
        String json;
        if ("targeted".equals(o.get("method"))) {
            if (kind instanceof AdapterKind ak) {
                // 화면의 "시험 상황 자동으로 만들기"와 같은 방법: 연결 파일의 예시 입력에서 출발하고, 지난 점검 결과는 쓰지 않는다.
                if (ak.exampleInput() == null || !ak.exampleInput().path("values").isObject()) {
                    ERR.println("연결 파일에 exampleInput이 없다. 겨냥 입력은 예시 입력에서 출발한다");
                    System.exit(64);
                    return;
                }
                var base = (tools.jackson.databind.node.ObjectNode) ak.exampleInput().get("values");
                TargetedInputGenerator.Hints hints = !o.containsKey("repo") ? TargetedInputGenerator.Hints.NONE
                        : DiffHints.from(gitDiff(o.get("repo"), req(o, "b"), req(o, "a")), gitDiff(o.get("repo"), req(o, "a"), req(o, "b")), base);
                var arr = Json.MAPPER.createArrayNode();
                for (var c : TargetedInputGenerator.generate(ak.schemaNode(), base, hints, k, seed, v -> ak.check(null, envelope(v, "check")).ok())) {
                    arr.add(Json.MAPPER.readTree(envelope(c.values(), String.format(java.util.Locale.ROOT, "targeted-%02d", arr.size() + 1))));
                }
                write(o, Json.PRETTY.writeValueAsString(arr) + "\n");
                return;
            }
            if (!(kind instanceof Domain domain)) {
                ERR.println("--method targeted는 공지, 예약, 연결 파일(--adapter)에 쓴다");
                System.exit(64);
                return;
            }
            var schema = Json.MAPPER.readTree(Path.of(o.getOrDefault("schema", "../examples/input.schema.json")).toFile());
            var base = Json.MAPPER.readTree(RandomInputGenerator.generate(domain, 1, seed)).get(0);
            TargetedInputGenerator.Hints hints = !o.containsKey("repo") ? TargetedInputGenerator.Hints.NONE
                    : DiffHints.from(gitDiff(o.get("repo"), req(o, "b"), req(o, "a")), gitDiff(o.get("repo"), req(o, "a"), req(o, "b")), base);
            json = TargetedInputGenerator.generate(domain, schema, hints, k, seed);
        } else {
            json = kind.random(k, seed);
        }
        write(o, json);
    }

    private static void write(Map<String, String> o, String json) throws IOException {
        if (o.containsKey("out")) {
            Files.writeString(Path.of(o.get("out")), json, StandardCharsets.UTF_8);
        } else {
            OUT.print(json);
        }
    }

    private static String envelope(tools.jackson.databind.JsonNode values, String caseId) {
        var e = Json.MAPPER.createObjectNode().put("caseId", caseId).put("domain", "custom");
        e.set("values", values);
        return Json.MAPPER.writeValueAsString(e);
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
        InputKind d = kind(o);
        List<Method> methods = methods(o);
        Path out = Path.of(o.getOrDefault("out", "batches"));
        Path smoke;
        String note = null;
        Path rules = null;
        if (d instanceof AdapterKind ak) {
            try {
                rules = ak.runnerRules(Path.of(req(o, "rules")), out.resolve("_suite"));
            } catch (IllegalArgumentException e) {
                ERR.println(e.getMessage());
                System.exit(64);
                return;
            }
            note = "adapter_sha256=" + ak.sha256().substring(0, 12);
            if (o.containsKey("smoke")) {
                smoke = Path.of(o.get("smoke"));
            } else if (ak.exampleInput() == null) {
                ERR.println("연결 파일에 exampleInput이 없다. 기존 테스트 방식에 넘길 입력을 --smoke로 준다");
                System.exit(64);
                return;
            } else {
                // 기존 테스트 방식에는 연결 파일에 적어 둔 예시 입력을 넘긴다. 판정에는 저장소의 테스트 결과만 쓴다.
                Files.createDirectories(out.resolve("_suite"));
                smoke = out.resolve("_suite").resolve(ak.sha256().substring(0, 12) + "-example.json");
                Files.writeString(smoke, Json.PRETTY.writeValueAsString(ak.exampleInput()) + "\n", StandardCharsets.UTF_8);
            }
        } else {
            smoke = Path.of(o.getOrDefault("smoke", "smoke/" + d.id() + "-smoke.json"));
        }
        BatchDriver.Config cfg = new BatchDriver.Config(req(o, "case"), d, Integer.parseInt(req(o, "k")),
                Long.parseLong(req(o, "seed")), o.containsKey("proposal") ? Path.of(o.get("proposal")) : null,
                Path.of(o.getOrDefault("prompt", "../prompts/generate.md")),
                o.containsKey("ai-generation-ms") ? Long.valueOf(o.get("ai-generation-ms")) : null, o.get("model"),
                smoke, out, Path.of(o.getOrDefault("csv", "../records/runs.csv")), methods, note);
        RunnerClient client = new ProcessRunnerClient(
                Path.of(o.getOrDefault("runner", "../runner/build/install/mergeguard-run/bin/mergeguard-run")),
                Path.of(req(o, "repo")), req(o, "a"), req(o, "b"), o.getOrDefault("isolation", "docker"),
                Long.parseLong(o.getOrDefault("timeout-s", "900")),
                rules == null ? null : Path.of(o.get("adapter")), rules);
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

    private static List<Method> methods(Map<String, String> o) {
        List<Method> methods = new ArrayList<>();
        for (String m : o.getOrDefault("methods", "EXISTING,RANDOM,AI").split(",")) {
            methods.add(Method.valueOf(m.trim()));
        }
        return methods;
    }

    private static void doSuite(Map<String, String> o) throws IOException {
        Path runner = Path.of(o.getOrDefault("runner", "../runner/build/install/mergeguard-run/bin/mergeguard-run"));
        String isolation = o.getOrDefault("isolation", "docker");
        long timeout = Long.parseLong(o.getOrDefault("timeout-s", "900"));
        Suite.Options opt = new Suite.Options(Path.of(req(o, "cases")), Integer.parseInt(req(o, "k")),
                o.containsKey("seed-base") ? Long.valueOf(o.get("seed-base")) : null, methods(o), runner, isolation,
                timeout, Path.of(o.getOrDefault("out", "batches")), Path.of(req(o, "csv")),
                Path.of(o.getOrDefault("prompt", "../prompts/generate.md")), o.get("model"),
                Path.of(o.getOrDefault("smoke-dir", "smoke")), Integer.parseInt(o.getOrDefault("jobs", "1")),
                Integer.parseInt(o.getOrDefault("limit", "0")));
        Suite.Result res;
        try {
            res = Suite.run(opt, c -> new ProcessRunnerClient(runner, c.repo(), c.a(), c.b(), isolation, timeout,
                    c.adapter(), c.rules()), OUT);
        } catch (IllegalArgumentException e) {
            ERR.println(e.getMessage());
            System.exit(64);
            return;
        }
        OUT.printf("전체 %d건: 이번에 실행 %d, 이미 기록됨 %d, 제안 대기 %d, 시작 안 함 %d, 기록하지 못함 %d%n", res.total(),
                res.done().size(), res.skipped().size(), res.waiting().size(), res.notStarted().size(), res.failed().size());
        if (!res.waiting().isEmpty()) {
            OUT.println("제안 대기(proposal 파일이 아직 없음): " + String.join(" ", res.waiting()));
        }
        if (!res.notStarted().isEmpty()) {
            OUT.println("시작 안 함: " + String.join(" ", res.notStarted()));
        }
        res.failed().forEach((id, why) -> OUT.println("기록하지 못함 " + id + ": " + why));
        OUT.println(res.complete() ? "목록의 모든 사례가 " + opt.csv() + "에 있다" : "남은 사례가 있다. 같은 명령을 다시 돌리면 남은 것만 돈다");
        System.exit(res.complete() ? 0 : 2);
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
                s.unexecutableRate() == null ? "해당 없음" : String.format(java.util.Locale.ROOT, "%.3f", s.unexecutableRate()),
                s.medianFirstReproductionMs() == null ? "-" : String.format(java.util.Locale.ROOT, "%.0f (발견 %d건)", s.medianFirstReproductionMs(), s.found()),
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
                mergeguard-inputs suite     --cases 사례목록.csv --k 5 --csv runs.csv [--seed-base N] [--jobs 2] [--limit N]
                                            [--methods EXISTING,RANDOM,AI] [--runner 경로] [--isolation docker|process]
                                            [--out batches] [--prompt 파일] [--model 이름] [--smoke-dir smoke] [--timeout-s 900]
                                            목록 열: case_id,repo,a,b 와 domain 또는 adapter,rules. 선택: seed,proposal,ai_generation_ms,model,prompt,smoke
                등록한 프로젝트는 import, generate, batch에서 --domain 대신 --adapter 연결파일 (batch는 --rules 규칙파일도)
                mergeguard-inputs check-csv --csv runs.csv [--labeled]
                mergeguard-inputs score     --csv 평가담당자_사본.csv""");
        System.exit(64);
    }
}
