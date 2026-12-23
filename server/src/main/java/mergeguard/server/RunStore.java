package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 파일 기반 실행 기록. 한 실행은 한 폴더이고 다른 실행의 폴더는 읽기만 한다.
 *
 * <pre>
 * &lt;dataDir&gt;/runs/&lt;runId&gt;/
 *   job.json      서버 상태(접수·진행·완료·실패)
 *   input.json    실행에 쓴 입력 바이트(해시 대상)
 *   runner.log    실행기 출력
 *   leftover.json 실행기를 띄우기 전에 적고 뒷정리까지 끝나면 지운다. 남아 있으면 치울 것이 있을 수 있다(Leftover)
 *   runner/       실행기의 --runs 폴더. 실행기가 &lt;runnerRunId&gt;/run.json 등을 남긴다
 * </pre>
 */
public final class RunStore {
    static final Pattern RUN_ID = Pattern.compile("^R\\d{8}-\\d{6}-[0-9a-f]{4}$");
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private final Path root;
    private final Map<String, RunJob> jobs = new ConcurrentHashMap<>();
    private final Map<String, JsonNode> records = new ConcurrentHashMap<>();

    public RunStore(Path dataDir) throws IOException {
        this.root = Files.createDirectories(dataDir.toAbsolutePath().normalize().resolve("runs"));
        try (Stream<Path> dirs = Files.list(root)) {
            for (Path d : dirs.filter(Files::isDirectory).toList()) {
                Path f = d.resolve("job.json");
                if (!RUN_ID.matcher(d.getFileName().toString()).matches() || !Files.isRegularFile(f)) {
                    continue;
                }
                RunJob j = JSON.readValue(f.toFile(), RunJob.class);
                if (j.status() == RunStatus.QUEUED || j.status() == RunStatus.RUNNING) {
                    // 서버가 꺼질 때 끝나지 않은 실행. 결과를 지어내지 않고 실패로 남긴다.
                    j = j.failed(Instant.now(), j.runnerRunId(), "SERVER_RESTARTED",
                            "서버가 다시 시작되어 이 실행을 끝내지 못했습니다");
                    write(j);
                }
                jobs.put(j.runId(), j);
            }
        }
    }

    public Path root() {
        return root;
    }

    public synchronized void create(RunJob job, byte[] input) throws IOException {
        Path dir = dir(job.runId());
        if (Files.exists(dir)) {
            throw new IOException("이미 있는 실행 ID: " + job.runId());
        }
        Files.createDirectories(dir.resolve("runner"));
        Files.write(dir.resolve("input.json"), input);
        write(job);
        jobs.put(job.runId(), job);
    }

    public void update(RunJob job) {
        write(job);
        jobs.put(job.runId(), job);
    }

    /** 끝난 실행의 기록 폴더를 통째로 지운다. 진행 중인지, 다른 기록이 가리키는지는 부르는 쪽이 먼저 본다. */
    public synchronized void delete(String runId) throws IOException {
        Path dir = dir(runId);
        if (Files.isDirectory(dir)) {
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
        jobs.remove(runId);
        records.remove(runId);
    }

    public boolean exists(String runId) {
        return jobs.containsKey(runId) || Files.exists(root.resolve(runId));
    }

    public Optional<RunJob> find(String runId) {
        if (runId == null || !RUN_ID.matcher(runId).matches()) {
            return Optional.empty();
        }
        return Optional.ofNullable(jobs.get(runId));
    }

    /** 최신 접수 순 */
    public List<RunJob> list() {
        return jobs.values().stream()
                .sorted(Comparator.comparing(RunJob::createdAt).thenComparing(RunJob::runId).reversed()).toList();
    }

    public Path dir(String runId) {
        if (!RUN_ID.matcher(runId).matches()) {
            throw new IllegalArgumentException(runId);
        }
        return root.resolve(runId);
    }

    public Path inputFile(String runId) {
        return dir(runId).resolve("input.json");
    }

    public Path logFile(String runId) {
        return dir(runId).resolve("runner.log");
    }

    public Path runnerRuns(String runId) {
        return dir(runId).resolve("runner");
    }

    /** 실행기가 이 실행을 위해 만든 기록 폴더. 끝나기 전에는 폴더 이름을 찾아서 돌려준다. */
    public Optional<Path> runnerDir(RunJob job) {
        Path runs = runnerRuns(job.runId());
        if (job.runnerRunId() != null) {
            return Optional.of(runs.resolve(job.runnerRunId()));
        }
        return newestRunnerDir(runs, copiedParent(job));
    }

    /** 재실행 때 원본에서 복사해 온 폴더 이름(실행기 결과가 아니므로 제외). */
    String copiedParent(RunJob job) {
        Path marker = dir(job.runId()).resolve("replay-of");
        try {
            return Files.isRegularFile(marker) ? Files.readString(marker).strip() : null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Optional<Path> newestRunnerDir(Path runs, String exclude) {
        if (!Files.isDirectory(runs)) {
            return Optional.empty();
        }
        try (Stream<Path> s = Files.list(runs)) {
            return s.filter(Files::isDirectory).filter(p -> !p.getFileName().toString().equals(exclude))
                    .max(Comparator.comparing(p -> p.getFileName().toString()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void markLeftover(String runId, Leftover l) {
        JSON.writeValue(dir(runId).resolve(Leftover.FILE).toFile(), l);
    }

    void clearLeftover(String runId) {
        try {
            Files.deleteIfExists(dir(runId).resolve(Leftover.FILE));
        } catch (IOException e) {
            // 남아도 다음에 켤 때 한 번 더 치워 볼 뿐이다
        }
    }

    /** 뒷정리를 끝냈다는 확인이 없는 실행. 실행 ID와 그때 적어 둔 것 */
    Map<String, Leftover> leftovers() {
        Map<String, Leftover> found = new java.util.TreeMap<>();
        for (String id : jobs.keySet()) {
            Path f = dir(id).resolve(Leftover.FILE);
            if (Files.isRegularFile(f)) {
                try {
                    found.put(id, JSON.readValue(f.toFile(), Leftover.class));
                } catch (tools.jackson.core.JacksonException e) {
                    // 쓰다가 끊긴 파일. 누가 띄웠는지 알 수 없으므로 건드리지 않는다
                }
            }
        }
        return found;
    }

    /** 완료된 실행의 run.json. 완료 뒤에는 바뀌지 않으므로 한 번 읽고 기억한다. */
    public Optional<JsonNode> record(RunJob job) {
        if (job.status() != RunStatus.DONE || job.runnerRunId() == null) {
            return Optional.empty();
        }
        JsonNode cached = records.get(job.runId());
        if (cached != null) {
            return Optional.of(cached);
        }
        Path f = runnerRuns(job.runId()).resolve(job.runnerRunId()).resolve("run.json");
        if (!Files.isRegularFile(f)) {
            return Optional.empty();
        }
        JsonNode n = JSON.readTree(f.toFile());
        records.put(job.runId(), n);
        return Optional.of(n);
    }

    private void write(RunJob job) {
        try {
            Path dir = dir(job.runId());
            Path tmp = dir.resolve("job.json.tmp");
            JSON.writeValue(tmp.toFile(), job);
            Files.move(tmp, dir.resolve("job.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
