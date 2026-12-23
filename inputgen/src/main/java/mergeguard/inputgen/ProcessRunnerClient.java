package mergeguard.inputgen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * runner/의 mergeguard-run 명령을 하위 프로세스로 부른다. 실행기 코드를 가져다 쓰지 않아
 * 다른 담당자가 실행기를 고쳐도(예약 도메인 추가 등) 명령줄 규격만 같으면 그대로 동작한다.
 */
public final class ProcessRunnerClient implements RunnerClient {
    private static final Pattern RUN_ID = Pattern.compile("실행 ID\\s+(R[0-9A-Za-z-]+)");

    private final Path runnerBin;
    private final Path repo;
    private final String a;
    private final String b;
    private final String isolation;
    private final long timeoutSeconds;
    private final Path adapter;
    private final Path rules;

    /** 끝나지 않은 실행기. 일괄 실행을 멈추면(Ctrl+C, kill) 함께 멈추게 해, 실행기가 자기 컨테이너를 치우고 끝나게 한다. */
    private static final Set<Process> LIVE = ConcurrentHashMap.newKeySet();

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            LIVE.forEach(Process::destroy);
            for (Process p : LIVE) {
                try {
                    p.waitFor(20, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "stop-runners"));
    }

    public ProcessRunnerClient(Path runnerBin, Path repo, String a, String b, String isolation, long timeoutSeconds) {
        this(runnerBin, repo, a, b, isolation, timeoutSeconds, null, null);
    }

    /** @param adapter 연결 파일. 공지·예약이면 null. 있으면 rules(승인된 규칙)도 있어야 한다. */
    public ProcessRunnerClient(Path runnerBin, Path repo, String a, String b, String isolation, long timeoutSeconds,
            Path adapter, Path rules) {
        if ((adapter == null) != (rules == null)) {
            throw new IllegalArgumentException("연결 파일과 규칙 파일은 함께 준다");
        }
        this.adapter = adapter;
        this.rules = rules;
        this.runnerBin = runnerBin;
        this.repo = repo;
        this.a = a;
        this.b = b;
        this.isolation = isolation;
        this.timeoutSeconds = timeoutSeconds;
    }

    @Override
    public RunnerResult run(Path input, Path runsDir) throws IOException {
        List<String> cmd = new ArrayList<>(List.of(runnerBin.toString(), "run", "--repo", repo.toString(), "--a", a,
                "--b", b, "--input", input.toString(), "--isolation", isolation, "--runs", runsDir.toString()));
        if (adapter != null) {
            cmd.addAll(List.of("--adapter", adapter.toString(), "--rules", rules.toString()));
        }
        Path log = Files.createTempFile(runsDir, "runner-", ".out");
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        LIVE.add(p);
        boolean done;
        try {
            done = p.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            p.destroyForcibly();
            return new RunnerResult(-1, null, "interrupted");
        } finally {
            LIVE.remove(p);
        }
        if (!done) {
            // 먼저 멈춰 달라고 해서 실행기가 자기 컨테이너를 치울 틈을 준다. 그래도 남으면 강제로 끝낸다.
            p.destroy();
            try {
                p.waitFor(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            p.destroyForcibly();
            return new RunnerResult(-1, null, "timeout " + timeoutSeconds + "s");
        }
        String out = Files.readString(log, StandardCharsets.UTF_8);
        Matcher m = RUN_ID.matcher(out);
        if (!m.find()) {
            return new RunnerResult(p.exitValue(), null, "no_run_id exit " + p.exitValue() + " (" + log.getFileName() + ")");
        }
        String runId = m.group(1);
        Files.move(log, runsDir.resolve(runId + ".out"));
        Path runJson = runsDir.resolve(runId).resolve("run.json");
        if (!Files.isRegularFile(runJson)) {
            return new RunnerResult(p.exitValue(), null, "no_run_json " + runId);
        }
        return new RunnerResult(p.exitValue(), RunRecord.of(Json.MAPPER.readTree(runJson.toFile())), null);
    }
}
