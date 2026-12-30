package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 프로젝트에 저장해 두고 늘 돌리는 입력("저장한 상황"). 위반을 찾은 입력이나 사람이 고른 입력을 넣어 두면
 * 화면, mergeguard check --saved, GitHub Action이 그 묶음을 한 번에 모두 돌린다.
 * 입력일 뿐이다. 무엇이 위반인지는 지금처럼 승인한 규칙이 정한다.
 *
 * <pre>
 * &lt;프로젝트 등록 폴더&gt;/inputs/&lt;이름&gt;.json      등록한 프로젝트
 * &lt;dataDir&gt;/saved-inputs/&lt;id&gt;/&lt;이름&gt;.json   설정에 적은 예제 프로젝트(등록 폴더가 없다)
 * </pre>
 * 저장소로 내보낼 때는 mergeguard/inputs/&lt;이름&gt;.json 이다.
 */
final class SavedInputs {
    static final int MAX = BatchService.MAX_INPUTS;
    static final String REPO_DIR = "mergeguard/inputs";
    static final Pattern NAME = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,79}$");
    private static final JsonMapper PRETTY = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    record Saved(String name, String caseId, String sha256, String savedAt, JsonNode input) {
    }

    private final Path fallback;

    SavedInputs(Path dataDir) {
        this.fallback = dataDir.toAbsolutePath().normalize().resolve("saved-inputs");
    }

    Path dir(ProjectRegistry.Project p) {
        return p.dir() != null ? p.dir().resolve("inputs") : fallback.resolve(p.id());
    }

    /** 이름순. 읽지 못하는 파일은 건너뛴다(점검을 접수할 때 서버가 입력을 다시 검사한다). */
    List<Saved> list(ProjectRegistry.Project p) {
        Path dir = dir(p);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<Saved> out = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path f : files.filter(x -> x.getFileName().toString().endsWith(".json")).sorted().toList()) {
                String name = f.getFileName().toString().replaceFirst("\\.json$", "");
                if (!NAME.matcher(name).matches() || !Files.isRegularFile(f, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                    continue;
                }
                try {
                    byte[] bytes = Files.readAllBytes(f);
                    JsonNode n = PRETTY.readTree(bytes);
                    out.add(new Saved(name, n.path("caseId").asString(name), RunService.sha256(PRETTY.writeValueAsBytes(n)),
                            Files.getLastModifiedTime(f).toInstant().toString(), n));
                } catch (RuntimeException e) {
                    // JSON이 아닌 파일
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    /** 내용이 같은 입력이 이미 있으면 그것을 돌려준다. 이름은 caseId에서 만들고, 같은 이름에 다른 내용이 있으면 번호를 붙인다. */
    Saved save(ProjectRegistry.Project p, JsonNode input) {
        String sha = RunService.sha256(PRETTY.writeValueAsBytes(input));
        List<Saved> now = list(p);
        for (Saved s : now) {
            if (s.sha256().equals(sha)) {
                return s;
            }
        }
        if (now.size() >= MAX) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_INPUTS", "저장한 상황은 " + MAX + "개까지입니다. 쓰지 않는 것을 지운 뒤 저장하세요");
        }
        String base = input.path("caseId").asString("input").replaceAll("[^A-Za-z0-9._-]", "-").replaceFirst("^[^A-Za-z0-9]+", "");
        base = base.isEmpty() ? "input" : base.substring(0, Math.min(base.length(), 70));
        String name = base;
        // list()는 링크와 JSON이 아닌 파일을 건너뛰므로 폴더에 실제로 있는 이름도 함께 본다
        for (int i = 2; exists(now, name) || Files.exists(file(p, name), java.nio.file.LinkOption.NOFOLLOW_LINKS); i++) {
            name = base + "-" + i;
        }
        try {
            if (Files.isSymbolicLink(dir(p))) {
                throw new ApiException(HttpStatus.CONFLICT, "INVALID_INPUT", "저장 폴더가 링크라 쓰지 않습니다: " + dir(p).getFileName());
            }
            Files.createDirectories(dir(p));
            // 새 파일만 만든다. 그 사이 같은 이름의 파일이나 링크가 생겼으면 따라가 쓰지 않고 실패한다
            Files.writeString(file(p, name), PRETTY.writeValueAsString(input) + "\n", StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        String saved = name;
        return list(p).stream().filter(s -> s.name().equals(saved)).findFirst().orElseThrow();
    }

    private static boolean exists(List<Saved> now, String name) {
        return now.stream().anyMatch(s -> s.name().equalsIgnoreCase(name));
    }

    /** 저장 폴더 바로 아래의 "<이름>.json". 이름이 정해진 꼴이 아니거나 붙인 경로가 폴더를 벗어나면 받지 않는다. */
    private Path file(ProjectRegistry.Project p, String name) {
        if (name == null || !NAME.matcher(name).matches()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INPUT_NOT_FOUND", "저장한 상황 없음: " + name);
        }
        return BatchService.under(dir(p), name + ".json");
    }

    void remove(ProjectRegistry.Project p, String name) {
        Path file = file(p, name);
        // 링크는 따라가지 않는다. 링크 자체는 저장한 상황이 아니다
        if (!Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(dir(p))) {
            throw new ApiException(HttpStatus.NOT_FOUND, "INPUT_NOT_FOUND", "저장한 상황 없음: " + name);
        }
        try {
            Files.delete(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Map<String, Object> view(Saved s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", s.name());
        m.put("caseId", s.caseId());
        m.put("sha256", s.sha256());
        m.put("savedAt", s.savedAt());
        m.put("input", s.input());
        return m;
    }

    static String text(Saved s) {
        return PRETTY.writeValueAsString(s.input()) + "\n";
    }
}
