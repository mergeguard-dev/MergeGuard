package mergeguard.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 실제 실행기 대신 쓰는 가짜. 실행기의 명령줄 규약(run/replay, --runs)만 흉내 내고
 * run.json 모양은 runs/ 아래 실제 기록에서 쓰는 필드만 채운다. 판정 값은 고정된 가짜 값이다.
 */
final class FakeRunner implements RunnerLauncher {
    enum Mode { NORMAL, NO_RECORD, TIMEOUT, BLOCK }

    static final JsonMapper JSON = JsonMapper.builder().build();
    final List<List<String>> calls = new CopyOnWriteArrayList<>();
    volatile Mode mode = Mode.NORMAL;
    /** 기록에 적을 격리 방식을 정해 둔다(예전에 약한 격리로 돌았던 실행을 흉내 낼 때). null이면 받은 대로 적는다 */
    volatile String recordIsolation;
    /** 기록에 적을 A와 B의 커밋. 실제 저장소의 커밋과 같아야 하는 테스트에서만 채운다. null이면 고정된 가짜 값 */
    volatile java.util.Map<String, String> recordVersions;
    /** 기록을 쓰기 직전에 고친다(판정과 요청별 응답을 정해 둘 때). null이면 고정된 가짜 값 그대로 */
    volatile java.util.function.Consumer<ObjectNode> recordEdit;
    volatile CountDownLatch release = new CountDownLatch(0);
    /** BLOCK 모드에서 버전 폴더를 다 만들고 release를 기다리기 시작하면 열린다. 테스트가 그 시점의 진행 상황을 읽을 때 쓴다. */
    volatile CountDownLatch blocked = new CountDownLatch(1);
    volatile int cleanupExit;
    /** 입력의 caseId마다 낼 판정(PASS, INCONCLUSIVE 등). 없는 caseId는 고정된 가짜 위반이다. 묶음 점검 테스트에서 채운다 */
    final java.util.Map<String, String> outcomes = new java.util.concurrent.ConcurrentHashMap<>();
    private final AtomicInteger seq = new AtomicInteger();

    void reset() {
        calls.clear();
        outcomes.clear();
        recordIsolation = null;
        recordVersions = null;
        recordEdit = null;
        cleanupExit = 0;
        mode = Mode.NORMAL;
        release.countDown();
        release = new CountDownLatch(0);
        blocked = new CountDownLatch(1);
    }

    @Override
    public Result launch(List<String> args, Path logFile, Duration timeout, CompletableFuture<Void> stop) throws IOException {
        calls.add(List.copyOf(args));
        if (args.get(0).equals("cleanup")) {
            return new Result(cleanupExit, false);
        }
        Files.writeString(logFile, "fake runner " + String.join(" ", args) + "\n");
        Path runs = Path.of(args.get(args.indexOf("--runs") + 1));
        String runnerId = "F" + String.format("%05d", seq.incrementAndGet());
        Path dir = Files.createDirectories(runs.resolve(runnerId));
        Files.createDirectories(dir.resolve("BASE"));
        Files.writeString(dir.resolve("BASE/observation.json"), "{\"status\":\"OK\",\"deliveries\":[]}");
        Files.writeString(dir.resolve("BASE/build.log"), "x".repeat(70_000) + "END");
        Files.createDirectories(dir.resolve("A"));
        if (args.contains("--rules")) {
            Files.createDirectories(dir.resolve("MERGED"));
            Files.writeString(dir.resolve("MERGED/observation.json"),
                    "{\"status\":\"OK\",\"rows\":{\"orders\":[{\"id\":\"S23\",\"payable\":-1000},{\"id\":\"O2\",\"payable\":5000}]}}");
        }
        switch (mode) {
            case NO_RECORD -> {
                return new Result(64, false);
            }
            case TIMEOUT -> {
                return new Result(-1, true);
            }
            case BLOCK -> {
                blocked.countDown();
                try {
                    for (int i = 0; i < 400 && !release.await(50, TimeUnit.MILLISECONDS); i++) {
                        if (stop.isDone()) {
                            return new Result(-1, false, true);
                        }
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            default -> {
            }
        }
        ObjectNode rec = JSON.createObjectNode();
        rec.put("runId", runnerId);
        byte[] input;
        if (args.get(0).equals("replay")) {
            Path parentDir = runs.resolve(args.get(1));
            JsonNode parent = JSON.readTree(parentDir.resolve("run.json").toFile());
            input = Files.readAllBytes(parentDir.resolve("input.json"));
            rec.put("parentRunId", args.get(1));
            rec.put("kind", "replay");
            rec.set("versions", parent.get("versions"));
            ObjectNode cmp = rec.putObject("comparedToParent");
            cmp.put("sameInput", true).put("sameVersions", true).put("sameObservations", true).put("sameVerdict", true);
        } else {
            input = Files.readAllBytes(Path.of(args.get(args.indexOf("--input") + 1)));
            rec.put("parentRunId", args.contains("--parent") ? args.get(args.indexOf("--parent") + 1) : null);
            rec.put("kind", args.contains("--fixed") ? "fixed-recheck" : "run");
            ObjectNode v = rec.putObject("versions");
            v.put("A", "a".repeat(40)).put("B", "b".repeat(40)).put("BASE", "0".repeat(40)).put("MERGED", "m".repeat(40));
            java.util.Map<String, String> real = recordVersions;
            if (real != null) {
                real.forEach(v::put);
            }
            if (args.contains("--fixed")) {
                v.put("FIXED", "f".repeat(40));
            }
        }
        Files.write(dir.resolve("input.json"), input);
        rec.put("caseId", JSON.readTree(input).path("caseId").asString());
        rec.put("inputSha256", sha256(input));
        rec.put("ruleVersion", "notice@fake");
        // 진짜 실행기처럼: 새 실행은 받은 격리 방식을, 다시 실행은 원래 실행의 기록에 있는 방식을 적는다
        String isolation = recordIsolation != null ? recordIsolation : args.contains("--isolation") ? args.get(args.indexOf("--isolation") + 1)
                : JSON.readTree(runs.resolve(args.get(1)).resolve("run.json").toFile()).path("environment").path("isolation").asString();
        rec.putObject("environment").put("isolation", isolation).putNull("seed");
        rec.putObject("executions").putObject("BASE").put("status", "OK");
        ObjectNode verdict = rec.putObject("verdict");
        String outcome = outcomes.get(rec.path("caseId").asString());
        if (outcome != null) {
            verdict.put("outcome", outcome);
            verdict.putArray("reasons");
            verdict.putArray("findings");
            rec.put("durationMs", 5);
            JSON.writeValue(dir.resolve("run.json").toFile(), rec);
            return new Result(outcome.equals("PASS") ? 0 : 3, false);
        }
        verdict.put("outcome", "VIOLATION");
        verdict.putArray("reasons");
        verdict.putArray("findings").addObject().put("rule", "NOTICE_DUPLICATE").put("subjectId", "S23")
                .put("classification", "MERGE_ONLY").put("expected", "1회").put("actual", "2회");
        rec.put("durationMs", 5);
        java.util.function.Consumer<ObjectNode> edit = recordEdit;
        if (edit != null) {
            edit.accept(rec);
        }
        JSON.writeValue(dir.resolve("run.json").toFile(), rec);
        return new Result(1, false);
    }

    static String sha256(byte[] b) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String utf8(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }
}
