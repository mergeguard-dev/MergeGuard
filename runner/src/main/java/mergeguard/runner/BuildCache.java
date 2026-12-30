package mergeguard.runner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 같은 커밋을 같은 명령으로 빌드한 결과(실행 jar, 팀 테스트 결과, 빌드 로그)를 폴더에 두었다가 다시 쓴다.
 * 입력 여러 개를 한 번에 점검할 때 입력마다 네 버전을 다시 빌드하지 않으려고 쓴다(--build-cache).
 * 빌드는 입력을 읽지 않으므로 다시 써도 관측과 판정에 쓰이는 것은 같다. 앱을 띄우고 요청을 보내는 일은 입력마다 새로 한다.
 * 실행 jar가 나온 빌드만 넣는다. 실패한 빌드는 넣지 않으므로 다음 입력에서 다시 빌드한다.
 * --build-cache를 주지 않으면 이 클래스는 쓰이지 않는다.
 */
final class BuildCache {
    /** @param log 그때의 build.log. 없으면 null */
    record Hit(Path jar, Map<String, Object> teamTests, long buildMs, String builtBy, Path log) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private BuildCache() {
    }

    /** 커밋, 연결 파일, 프로젝트 폴더, 빌드 명령이 모두 같아야 같은 빌드로 본다. */
    static String key(String commit, String adapterSha256, String projectDir, List<String> command) {
        return FourVersionRunner.sha256(String.join("\n", String.valueOf(commit), String.valueOf(adapterSha256), projectDir,
                String.join("\u0000", command)).getBytes(StandardCharsets.UTF_8));
    }

    static Hit find(Path dir, String key) {
        Path entry = dir.resolve(key);
        Path meta = entry.resolve("build.json");
        Path jar = entry.resolve("app.jar");
        if (!Files.isRegularFile(meta) || !Files.isRegularFile(jar)) {
            return null;
        }
        try {
            JsonNode m = JSON.readTree(meta.toFile());
            Map<String, Object> tests = new LinkedHashMap<>();
            JsonNode t = m.path("teamTests");
            tests.put("status", t.path("status").asString());
            if (t.has("tests")) {
                tests.put("tests", t.path("tests").asInt());
                tests.put("failed", t.path("failed").asInt());
            }
            Path log = entry.resolve("build.log");
            return new Hit(jar, tests, m.path("buildMs").asLong(), m.path("builtBy").asString(),
                    Files.isRegularFile(log) ? log : null);
        } catch (RuntimeException e) {
            return null; // 쓰다가 끊긴 기록. 없는 것으로 보고 다시 빌드한다
        }
    }

    /** 넣지 못해도 점검은 그대로 간다. 다음 입력에서 다시 빌드할 뿐이다. */
    static void store(Path dir, String key, Path jar, Map<String, Object> teamTests, long buildMs, String runId, Path log) {
        try {
            Path entry = dir.resolve(key);
            if (Files.isRegularFile(entry.resolve("build.json"))) {
                return;
            }
            Path tmp = Files.createTempDirectory(Files.createDirectories(dir), "tmp-");
            Files.copy(jar, tmp.resolve("app.jar"));
            if (log != null && Files.isRegularFile(log)) {
                Files.copy(log, tmp.resolve("build.log"));
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("builtBy", runId);
            m.put("buildMs", buildMs);
            m.put("teamTests", teamTests);
            JSON.writeValue(tmp.resolve("build.json").toFile(), m);
            try {
                Files.move(tmp, entry, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                deleteQuietly(tmp); // 다른 실행이 먼저 넣었다
            }
        } catch (IOException | RuntimeException e) {
            // 넣지 못함
        }
    }

    private static void deleteQuietly(Path dir) {
        try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException e) {
            // 남아도 tmp- 폴더일 뿐이다
        }
    }
}
