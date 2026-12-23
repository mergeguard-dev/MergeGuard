package mergeguard.inputgen;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 사례 목록(csv) 전체를 일괄 실행한다. 한 건은 batch 한 번과 같고, 결과는 같은 runs.csv에 붙는다.
 * <ul>
 * <li>이어 하기: runs.csv에 방식별 줄이 이미 있는 사례는 건너뛴다. 도중에 끊긴 사례는 줄이 없으므로 처음부터 다시 돈다.</li>
 * <li>동시에 돌리기: jobs만큼의 사례를 함께 돈다. 한 사례 안의 실행은 차례대로다.</li>
 * <li>AI 제안 파일이 아직 없는 사례는 돌리지 않고 "제안 대기"로 알린다(나머지 방식만 먼저 돌리지 않는다).</li>
 * </ul>
 * 결과를 보고 다시 돌리지 않는다. 미판정으로 기록된 사례도 이어 하기에서는 끝난 것으로 본다.
 */
public final class Suite {
    /** 연달아 이만큼의 사례에서 실행이 하나도 끝나지 않으면 환경 문제로 보고 새 사례를 시작하지 않는다. */
    static final int STOP_AFTER_DEAD_CASES = 3;
    private static final List<String> NEEDED = List.of("case_id", "repo", "a", "b");

    /**
     * 목록 한 줄. 경로는 목록 파일이 있는 폴더 기준으로 이미 풀어 둔 것이다.
     *
     * @param domain  notice, booking. 연결 파일을 쓰는 사례는 null
     * @param adapter 연결 파일. 공지·예약 사례는 null
     */
    public record Case(int line, String caseId, Path repo, String a, String b, String domain, Path adapter, Path rules,
            Long seed, Path proposal, Long aiGenerationMs, String model, Path prompt, Path smoke) {
    }

    /**
     * @param seedBase 목록에 seed가 없는 사례의 시드는 seedBase + 줄 번호(첫 사례가 1). null이면 seed 열이 꼭 있어야 한다
     * @param limit    이번에 새로 돌릴 사례 수의 한도. 0이면 한도 없음
     */
    public record Options(Path cases, int k, Long seedBase, List<Method> methods, Path runner, String isolation,
            long timeoutSeconds, Path out, Path csv, Path prompt, String model, Path smokeDir, int jobs, int limit) {
    }

    /** 실행기를 만드는 자리. 테스트에서는 가짜를 넣는다. */
    public interface Runners {
        RunnerClient forCase(Case c);
    }

    public record Result(int total, List<String> done, List<String> skipped, List<String> waiting,
            Map<String, String> failed, List<String> notStarted) {
        public boolean complete() {
            return waiting.isEmpty() && failed.isEmpty() && notStarted.isEmpty();
        }
    }

    private Suite() {
    }

    /** 목록을 읽는다. 문제를 모두 모아 한 번에 알린다(몇 시간 돌린 뒤에 목록 오류를 만나지 않게). */
    public static List<Case> read(Path file, List<String> problems) throws IOException {
        List<List<String>> rows = RunsCsv.parse(Files.readString(file, StandardCharsets.UTF_8).replace("\uFEFF", ""));
        if (rows.isEmpty()) {
            problems.add("빈 목록: " + file);
            return List.of();
        }
        List<String> header = rows.get(0).stream().map(String::trim).toList();
        for (String n : NEEDED) {
            if (!header.contains(n)) {
                problems.add("목록에 " + n + " 열이 없다 (있는 열: " + header + ")");
            }
        }
        if (!header.contains("domain") && !header.contains("adapter")) {
            problems.add("목록에 domain 열이나 adapter 열이 있어야 한다");
        }
        if (!problems.isEmpty()) {
            return List.of();
        }
        Path dir = file.toAbsolutePath().getParent();
        List<Case> out = new ArrayList<>();
        Map<String, Integer> seen = new LinkedHashMap<>();
        for (int i = 1; i < rows.size(); i++) {
            Map<String, String> r = new LinkedHashMap<>();
            for (int c = 0; c < header.size(); c++) {
                r.put(header.get(c), c < rows.get(i).size() ? rows.get(i).get(c).trim() : "");
            }
            String at = (i + 1) + "번째 줄";
            String id = r.get("case_id");
            if (id.isEmpty()) {
                problems.add(at + ": case_id가 비었다");
                continue;
            }
            Integer first = seen.putIfAbsent(id, i + 1);
            if (first != null) {
                problems.add(at + ": case_id " + id + "가 " + first + "번째 줄과 같다");
                continue;
            }
            for (String n : List.of("repo", "a", "b")) {
                if (r.get(n).isEmpty()) {
                    problems.add(at + " " + id + ": " + n + "가 비었다");
                }
            }
            String domain = text(r, "domain");
            Path adapter = path(dir, r, "adapter");
            Path rules = path(dir, r, "rules");
            if ("custom".equals(domain)) {
                domain = null;
            }
            if ((domain == null) == (adapter == null)) {
                problems.add(at + " " + id + ": domain(notice, booking)이나 adapter 가운데 하나만 적는다");
            }
            if ((adapter == null) != (rules == null)) {
                problems.add(at + " " + id + ": adapter와 rules는 함께 적는다");
            }
            Long seed = number(r, "seed", at + " " + id, problems);
            Long aiMs = number(r, "ai_generation_ms", at + " " + id, problems);
            out.add(new Case(i + 1, id, path(dir, r, "repo"), r.get("a"), r.get("b"), domain, adapter, rules, seed,
                    path(dir, r, "proposal"), aiMs, text(r, "model"), path(dir, r, "prompt"), path(dir, r, "smoke")));
        }
        return out;
    }

    private static String text(Map<String, String> r, String name) {
        String v = r.get(name);
        return v == null || v.isEmpty() ? null : v;
    }

    private static Path path(Path dir, Map<String, String> r, String name) {
        String v = text(r, name);
        return v == null ? null : dir.resolve(v).normalize();
    }

    private static Long number(Map<String, String> r, String name, String at, List<String> problems) {
        String v = text(r, name);
        if (v == null) {
            return null;
        }
        try {
            return Long.valueOf(v);
        } catch (NumberFormatException e) {
            problems.add(at + ": " + name + "는 정수여야 한다 (" + v + ")");
            return null;
        }
    }

    /** @param c 규칙 파일이 실행기가 받는 모양으로 준비된 사례 */
    private record Prepared(Case c, InputKind kind, long seed, Path smoke, String note) {
    }

    public static Result run(Options opt, Runners runners, PrintStream log) throws IOException {
        List<String> problems = new ArrayList<>();
        List<Case> cases = read(opt.cases(), problems);
        if (opt.jobs() < 1) {
            problems.add("--jobs는 1 이상");
        }
        List<Prepared> prepared = new ArrayList<>();
        Path made = opt.out().resolve("_suite");
        int n = 0;
        for (Case c : cases) {
            n++;
            String at = c.line() + "번째 줄 " + c.caseId();
            int before = problems.size();
            if (c.repo() != null && !Files.isDirectory(c.repo())) {
                problems.add(at + ": 저장소가 없다 " + c.repo());
            }
            Long seed = c.seed() != null ? c.seed() : opt.seedBase() == null ? null : opt.seedBase() + n;
            if (seed == null && opt.methods().contains(Method.RANDOM)) {
                problems.add(at + ": seed 열이 비었고 --seed-base도 없다");
            }
            InputKind kind = null;
            Case ready = c;
            Path smoke = c.smoke();
            String note = "suite_jobs=" + opt.jobs();
            try {
                if (c.adapter() != null && c.rules() != null) {
                    AdapterKind ak = AdapterKind.load(c.adapter());
                    kind = ak;
                    note += "; adapter_sha256=" + ak.sha256().substring(0, 12);
                    if (!Files.isRegularFile(c.rules())) {
                        problems.add(at + ": 규칙 파일이 없다 " + c.rules());
                    } else {
                        Path rules = ak.runnerRules(c.rules(), made);
                        ready = new Case(c.line(), c.caseId(), c.repo(), c.a(), c.b(), null, c.adapter(), rules, c.seed(),
                                c.proposal(), c.aiGenerationMs(), c.model(), c.prompt(), c.smoke());
                    }
                    if (smoke == null && opt.methods().contains(Method.EXISTING)) {
                        if (ak.exampleInput() == null) {
                            problems.add(at + ": 연결 파일에 exampleInput이 없다(기존 테스트 방식에서 넘길 입력). smoke 열로 줄 수도 있다");
                        } else {
                            Files.createDirectories(made);
                            smoke = made.resolve(ak.sha256().substring(0, 12) + "-example.json");
                            Files.writeString(smoke, Json.PRETTY.writeValueAsString(ak.exampleInput()) + "\n", StandardCharsets.UTF_8);
                        }
                    }
                } else if (c.domain() != null) {
                    kind = Domain.of(c.domain());
                    if (smoke == null) {
                        smoke = opt.smokeDir().resolve(kind.id() + "-smoke.json");
                    }
                }
                if (kind != null && seed != null && opt.methods().contains(Method.RANDOM)) {
                    kind.random(1, seed);   // 읽을 수 없는 pattern 같은 문제를 실행 전에 알린다
                }
            } catch (IOException | IllegalArgumentException e) {
                problems.add(at + ": " + e.getMessage());
            }
            if (smoke != null && opt.methods().contains(Method.EXISTING) && !Files.isRegularFile(smoke)) {
                problems.add(at + ": 기존 테스트 방식에 넘길 입력이 없다 " + smoke);
            }
            if (problems.size() == before && kind != null) {
                prepared.add(new Prepared(ready, kind, seed == null ? 0 : seed, smoke, note));
            }
        }
        if (!problems.isEmpty()) {
            problems.forEach(p -> log.println("문제 " + p));
            throw new IllegalArgumentException("사례 목록에 문제 " + problems.size() + "건. 아무것도 실행하지 않았다");
        }

        RunsCsv.createIfMissing(opt.csv());
        Map<String, EnumSet<Method>> recorded = new LinkedHashMap<>();
        for (Map<String, String> r : RunsCsv.read(opt.csv())) {
            try {
                recorded.computeIfAbsent(r.get("case_id"), x -> EnumSet.noneOf(Method.class)).add(Method.valueOf(r.get("method")));
            } catch (IllegalArgumentException e) {
                // check-csv가 알린다
            }
        }
        List<String> skipped = new ArrayList<>();
        List<String> waiting = new ArrayList<>();
        Map<String, String> failed = java.util.Collections.synchronizedMap(new LinkedHashMap<>());
        List<String> done = java.util.Collections.synchronizedList(new ArrayList<>());
        List<String> notStarted = java.util.Collections.synchronizedList(new ArrayList<>());
        List<Prepared> todo = new ArrayList<>();
        for (Prepared p : prepared) {
            EnumSet<Method> have = recorded.getOrDefault(p.c().caseId(), EnumSet.noneOf(Method.class));
            if (have.containsAll(opt.methods())) {
                skipped.add(p.c().caseId());
            } else if (!have.isEmpty() && opt.methods().stream().anyMatch(have::contains)) {
                failed.put(p.c().caseId(), "runs.csv에 일부 방식 줄만 있다 " + have + " (같은 방식을 다시 붙이지 않는다. 방식을 나눠 돌렸다면 --methods로 남은 방식만 준다)");
            } else if (opt.methods().contains(Method.AI) && (p.c().proposal() == null || !Files.isRegularFile(p.c().proposal()))) {
                waiting.add(p.c().caseId());
            } else if (opt.limit() > 0 && todo.size() >= opt.limit()) {
                notStarted.add(p.c().caseId());
            } else {
                todo.add(p);
            }
        }
        log.printf("사례 %d건: 이미 기록됨 %d, 제안 대기 %d, 이번에 실행 %d (동시에 %d건)%n", prepared.size(), skipped.size(),
                waiting.size(), todo.size(), opt.jobs());

        AtomicInteger dead = new AtomicInteger();
        AtomicInteger finished = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(opt.jobs());
        for (Prepared p : todo) {
            pool.submit(() -> {
                String id = p.c().caseId();
                if (dead.get() >= STOP_AFTER_DEAD_CASES) {
                    notStarted.add(id);
                    return;
                }
                long t0 = System.nanoTime();
                try {
                    Case c = p.c();
                    BatchDriver.Config cfg = new BatchDriver.Config(id, p.kind(), opt.k(), p.seed(), c.proposal(),
                            c.prompt() != null ? c.prompt() : opt.prompt(), c.aiGenerationMs(),
                            c.model() != null ? c.model() : opt.model(), p.smoke(), opt.out(), opt.csv(),
                            opt.methods(), p.note());
                    BatchDriver.Result res = new BatchDriver(cfg, runners.forCase(c)).run();
                    boolean anyExecuted = res.rows().stream().anyMatch(r -> r.executed() > 0);
                    boolean anyTried = res.rows().stream().anyMatch(r -> r.executed() + r.runFailed() > 0);
                    if (anyTried && !anyExecuted) {
                        dead.incrementAndGet();
                    } else {
                        dead.set(0);
                    }
                    done.add(id);
                    StringBuilder sb = new StringBuilder();
                    res.rows().forEach(r -> sb.append(' ').append(r.method()).append('=').append(r.prediction()));
                    log.printf("[%d/%d] %s %ds%s  %s%n", finished.incrementAndGet(), todo.size(), id,
                            (System.nanoTime() - t0) / 1_000_000_000L, sb, res.batchDir().getFileName());
                } catch (IOException | RuntimeException e) {
                    failed.put(id, String.valueOf(e.getMessage()));
                    log.printf("[%d/%d] %s 기록하지 못함: %s%n", finished.incrementAndGet(), todo.size(), id, e.getMessage());
                }
            });
        }
        pool.shutdown();
        try {
            pool.awaitTermination(Long.MAX_VALUE, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            pool.shutdownNow();
        }
        if (dead.get() >= STOP_AFTER_DEAD_CASES) {
            log.println("연달아 " + STOP_AFTER_DEAD_CASES + "건에서 실행이 하나도 끝나지 않아 새 사례를 시작하지 않았다. Docker와 디스크를 확인한다. "
                    + "이미 붙은 줄은 그대로 남는다(지우거나 다시 돌리면 평가 조건 기록에 적는다)");
        }
        return new Result(prepared.size(), List.copyOf(done), skipped, waiting, new LinkedHashMap<>(failed), List.copyOf(notStarted));
    }
}
