package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** AI 작업 기록(data/analyses/&lt;id&gt;/analysis.json). 저장 모양이 곧 API.md의 Analysis다. */
public final class AnalysisStore {
    static final Pattern ID = Pattern.compile("^A\\d{8}-\\d{6}-[0-9a-f]{4}$");
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    /** 실행과 제안의 연결. */
    public record Link(String analysisId, String proposalId) {
    }

    private final Path root;
    private final Map<String, ObjectNode> all = new ConcurrentHashMap<>();
    private final Map<String, Link> links = new ConcurrentHashMap<>();

    public AnalysisStore(Path dataDir) throws IOException {
        this.root = Files.createDirectories(dataDir.toAbsolutePath().normalize().resolve("analyses"));
        try (Stream<Path> dirs = Files.list(root)) {
            for (Path d : dirs.toList()) {
                Path f = d.resolve("analysis.json");
                if (ID.matcher(d.getFileName().toString()).matches() && Files.isRegularFile(f)) {
                    ObjectNode a = (ObjectNode) JSON.readTree(f.toFile());
                    all.put(a.get("id").asString(), a);
                    index(a);
                }
            }
        }
    }

    static ObjectNode pending() {
        return JSON.createObjectNode().put("status", "pending").putNull("by").putNull("via").putNull("note").putNull("at");
    }

    public synchronized void create(ObjectNode a) {
        save(a);
    }

    /** 사본을 고쳐 저장한다. 저장에 실패하거나 change가 예외를 던지면 원래 값이 남는다. */
    public synchronized ObjectNode update(String id, Consumer<ObjectNode> change) {
        ObjectNode copy = get(id);
        change.accept(copy);
        save(copy);
        return copy.deepCopy();
    }

    /** @return 사본 */
    public ObjectNode get(String id) {
        ObjectNode a = id == null ? null : all.get(id);
        if (a == null) {
            throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "ANALYSIS_NOT_FOUND", "분석 기록 없음: " + id);
        }
        return a.deepCopy();
    }

    /** 분석 기록 폴더를 지운다. 지워도 되는 상태인지는 부르는 쪽이 본다. */
    public synchronized void delete(String id) {
        Path dir = dir(id);
        try {
            if (Files.isDirectory(dir)) {
                try (Stream<Path> walk = Files.walk(dir)) {
                    for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                        Files.delete(p);
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        all.remove(id);
        links.values().removeIf(l -> l.analysisId().equals(id));
    }

    public boolean exists(String id) {
        return all.containsKey(id);
    }

    public List<ObjectNode> list(int limit) {
        return all.values().stream()
                .sorted(Comparator.comparing((ObjectNode a) -> a.path("createdAt").asString()).reversed())
                .limit(Math.max(1, Math.min(limit, 500))).map(ObjectNode::deepCopy).toList();
    }

    public Optional<Link> link(String runId) {
        return Optional.ofNullable(links.get(runId));
    }

    /** 이 실행을 가리키는 분석이 있는가(제안으로 돌린 실행이거나, 수정안이 고치려는 실행). 있으면 그 분석의 id */
    public Optional<String> mentions(String runId) {
        Link l = links.get(runId);
        if (l != null) {
            return Optional.of(l.analysisId());
        }
        String quoted = "\"" + runId + "\"";
        return all.values().stream().filter(a -> a.toString().contains(quoted)).map(a -> a.get("id").asString()).findFirst();
    }

    Path dir(String id) {
        if (!ID.matcher(id).matches()) {
            throw new IllegalArgumentException(id);
        }
        return root.resolve(id);
    }

    private void index(ObjectNode a) {
        for (JsonNode p : a.path("proposals")) {
            for (JsonNode r : p.path("runIds")) {
                links.put(r.asString(), new Link(a.get("id").asString(), p.get("id").asString()));
            }
        }
    }

    private void save(ObjectNode a) {
        String id = a.get("id").asString();
        try {
            Path dir = Files.createDirectories(dir(id));
            Path tmp = dir.resolve("analysis.json.tmp");
            JSON.writeValue(tmp.toFile(), a);
            Files.move(tmp, dir.resolve("analysis.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        all.put(id, a);
        index(a);
    }
}
