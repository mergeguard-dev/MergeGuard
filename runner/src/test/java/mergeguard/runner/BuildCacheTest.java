package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BuildCacheTest {
    @TempDir
    Path tmp;

    @Test
    void 넣어_둔_빌드는_같은_열쇠로만_다시_쓴다() throws Exception {
        Path jar = Files.writeString(tmp.resolve("app.jar"), "jar-bytes");
        Path log = Files.writeString(tmp.resolve("build.log"), "BUILD SUCCESSFUL");
        Path cache = tmp.resolve("cache");
        String key = BuildCache.key("c1", null, "", List.of("sh", "gradlew"));
        assertNull(BuildCache.find(cache, key), "없는 폴더에서는 찾지 못한다");

        BuildCache.store(cache, key, jar, Map.of("status", "PASSED", "tests", 3, "failed", 0), 1234, "R1", log);
        BuildCache.Hit hit = BuildCache.find(cache, key);
        assertNotNull(hit);
        assertEquals("jar-bytes", Files.readString(hit.jar()));
        assertEquals(Map.of("status", "PASSED", "tests", 3, "failed", 0), hit.teamTests());
        assertEquals(1234, hit.buildMs());
        assertEquals("R1", hit.builtBy());
        assertEquals("BUILD SUCCESSFUL", Files.readString(hit.log()));

        // 먼저 넣은 것을 덮어쓰지 않는다
        BuildCache.store(cache, key, Files.writeString(tmp.resolve("other.jar"), "other"), Map.of("status", "NOT_RUN"), 1, "R2", null);
        assertEquals("R1", BuildCache.find(cache, key).builtBy());
        assertEquals(Map.of("status", "NOT_RUN"), stored(cache, "c2").teamTests(), "테스트가 없던 빌드는 건수를 지어내지 않는다");
    }

    private BuildCache.Hit stored(Path cache, String commit) throws Exception {
        String key = BuildCache.key(commit, null, "", List.of("sh", "gradlew"));
        BuildCache.store(cache, key, Files.writeString(tmp.resolve(commit + ".jar"), commit), Map.of("status", "NOT_RUN"), 1, "R9", null);
        return BuildCache.find(cache, key);
    }

    @Test
    void 커밋이나_연결_파일이나_폴더나_명령이_다르면_다른_빌드다() {
        String base = BuildCache.key("c1", "a1", "", List.of("sh", "gradlew", "bootJar"));
        assertEquals(base, BuildCache.key("c1", "a1", "", List.of("sh", "gradlew", "bootJar")));
        assertNotEquals(base, BuildCache.key("c2", "a1", "", List.of("sh", "gradlew", "bootJar")));
        assertNotEquals(base, BuildCache.key("c1", "a2", "", List.of("sh", "gradlew", "bootJar")));
        assertNotEquals(base, BuildCache.key("c1", "a1", "app", List.of("sh", "gradlew", "bootJar")));
        assertNotEquals(base, BuildCache.key("c1", "a1", "", List.of("sh", "gradlew", "boot", "Jar")));
    }

    @Test
    void 쓰다가_끊긴_기록은_없는_것으로_본다() throws Exception {
        Path cache = tmp.resolve("cache");
        String key = BuildCache.key("c1", null, "", List.of("x"));
        Path entry = Files.createDirectories(cache.resolve(key));
        Files.writeString(entry.resolve("app.jar"), "jar");
        assertNull(BuildCache.find(cache, key), "build.json이 없다");
        Files.writeString(entry.resolve("build.json"), "{not json");
        assertNull(BuildCache.find(cache, key));
    }
}
