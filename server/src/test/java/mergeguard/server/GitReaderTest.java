package mergeguard.server;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GitReaderTest {
    private static final List<GitReader.Change> FIX = List.of(
            new GitReader.Change("src/main/java/Point.java", null, "n > o.price", "n > o.payable"));
    @TempDir
    Path tmp;
    Path repo;

    @BeforeEach
    void setUp() throws Exception {
        repo = TestRepos.orders(tmp.resolve("orders"));
    }

    @Test
    void 병합과_수정안을_만들어도_원본_저장소에는_아무것도_남지_않는다() throws Exception {
        Map<String, String> before = RunApiTest.hashTree(repo);
        try (GitReader g = new GitReader(repo)) {
            String a = g.commit("refs/heads/feature/coupon").orElseThrow();
            String b = g.commit("refs/heads/feature/point").orElseThrow();
            GitReader.Merge m = g.merge(a, b);
            assertTrue(m.clean());
            assertTrue(g.file(m.tree(), "src/main/java/Coupon.java").isPresent());
            GitReader.Fix f = g.fix(a, b, FIX, "fix");
            assertEquals(List.of("src/main/java/Point.java"), f.files());
            assertTrue(f.diff().contains("+        if (n > o.payable) return;"), f.diff());
        }
        assertEquals(before, RunApiTest.hashTree(repo));
    }

    @Test
    void 채택하면_검토한_커밋_그대로_새_브랜치만_생긴다() throws Exception {
        try (GitReader g = new GitReader(repo); GitReader again = new GitReader(repo)) {
            String a = g.commit("refs/heads/feature/coupon").orElseThrow();
            String b = g.commit("refs/heads/feature/point").orElseThrow();
            String main = g.commit("refs/heads/main").orElseThrow();
            String reviewed = g.fix(a, b, FIX, "fix").commit();
            assertEquals(reviewed, again.fix(a, b, FIX, "fix").commit());
            again.publish(a, b, FIX, "fix", reviewed, "mergeguard/fix-1");
            assertEquals(Optional.of(reviewed), g.commit("refs/heads/mergeguard/fix-1"));
            assertEquals(Optional.of(a), g.commit("refs/heads/feature/coupon"));
            assertEquals(Optional.of(b), g.commit("refs/heads/feature/point"));
            assertEquals(Optional.of(main), g.commit("refs/heads/main"));
            assertEquals("BRANCH_MOVED", assertThrows(ApiException.class,
                    () -> g.publish(a, b, FIX, "fix", reviewed, "feature/coupon")).code());
            assertEquals(Optional.of(a), g.commit("refs/heads/feature/coupon"));
        }
    }

    @Test
    void 소스와_테스트_밖의_파일이나_모호한_수정은_거절한다() throws Exception {
        try (GitReader g = new GitReader(repo)) {
            String a = g.commit("refs/heads/feature/coupon").orElseThrow();
            String b = g.commit("refs/heads/feature/point").orElseThrow();
            for (String path : List.of("build.gradle", "gradlew", "../src/main/java/X.java", "src/main/../../build.gradle",
                    "src/main/java/../../../gradlew", "/src/main/X.java", ".git/hooks/x", "src/main/.hidden/X", "src/main/java/X.java\n")) {
                ApiException e = assertThrows(ApiException.class,
                        () -> g.fix(a, b, List.of(new GitReader.Change(path, "x", null, null)), "fix"), path);
                assertEquals("INVALID_FIX", e.code(), path);
            }
            for (GitReader.Change c : List.of(
                    new GitReader.Change("src/main/java/Point.java", null, "없는 코드", "x"),
                    new GitReader.Change("src/main/java/Point.java", null, "o", "x"),
                    new GitReader.Change("src/main/java/None.java", null, "a", "x"),
                    new GitReader.Change("src/main/java/Point.java", null, "n > o.price", "n > o.price"))) {
                assertEquals("INVALID_FIX", assertThrows(ApiException.class, () -> g.fix(a, b, List.of(c), "fix")).code());
            }
        }
    }

    @Test
    void 텍스트_충돌은_충돌_파일과_함께_알린다() {
        try (GitReader g = new GitReader(repo)) {
            GitReader.Merge m = g.merge(g.commit("refs/heads/feature/coupon").orElseThrow(), g.commit("refs/heads/feature/conflict").orElseThrow());
            assertFalse(m.clean());
            assertEquals(List.of("src/main/java/Coupon.java"), m.conflictFiles());
        }
        assertTrue(Files.exists(repo.resolve("gradlew")));
    }
}
