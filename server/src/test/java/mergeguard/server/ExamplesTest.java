package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 설치본의 예제 준비. 테스트는 임시 저장소를 Git 묶음 파일로 만들어 그것을 푼다. */
class ExamplesTest {
    @TempDir
    Path tmp;

    private Path bundles(String manifest) throws IOException, InterruptedException {
        Path src = TestRepos.noticeLike(tmp.resolve("src"));
        Path dir = Files.createDirectories(tmp.resolve("bundles"));
        TestRepos.git(src, "bundle", "create", dir.resolve("notice-lab.bundle").toString(), "--all");
        Files.writeString(dir.resolve("examples.json"), manifest);
        return dir;
    }

    private static final String NOTICE = "[{\"id\":\"notice-lab\",\"domain\":\"notice\",\"title\":\"공지 알림 예제\",\"pair\":[\"feature/keyword\",\"feature/department\"]}]";

    @Test
    void 묶음을_풀어_모든_브랜치를_가진_예제로_등록한다() throws Exception {
        Path projects = tmp.resolve("projects");
        List<String> out = Examples.install(bundles(NOTICE), tmp.resolve("data/examples"), projects);

        assertEquals(1, out.size(), out.toString());
        assertTrue(out.get(0).startsWith("예제를 준비했습니다: notice-lab"), out.toString());
        ProjectRegistry registry = new ProjectRegistry(List.of(), projects);
        ProjectRegistry.Project p = registry.find("notice-lab").orElseThrow();
        assertTrue(p.example());
        assertEquals("notice", p.domain());
        assertEquals("공지 알림 예제", p.title());
        assertEquals(tmp.resolve("data/examples/notice-lab"), p.repo());
        assertTrue(registry.available(p));
        // 목록에 적은 쌍이 화면이 처음 골라 둘 두 브랜치가 된다(이름순으로 고른 것과 다르게 적어 본다).
        assertEquals(new ProjectRegistry.Pair("feature/keyword", "feature/department"), registry.suggested(p, registry.branches(p)));
        assertEquals(List.of("feature/department", "feature/keyword", "fix/dedupe-recipients", "main"), registry.branches(p));
        // 묶음 파일의 경로가 저장소 설정에 남지 않는다.
        assertFalse(Files.readString(p.repo().resolve(".git/config")).contains("bundle"));
    }

    @Test
    void 다시_불러도_이미_있는_예제는_건드리지_않는다() throws Exception {
        Path bundles = bundles(NOTICE);
        Path projects = tmp.resolve("projects");
        Examples.install(bundles, tmp.resolve("data/examples"), projects);
        Path marker = tmp.resolve("data/examples/notice-lab/mine.txt");
        Files.writeString(marker, "사용자가 둔 파일");

        assertEquals(List.of(), Examples.install(bundles, tmp.resolve("data/examples"), projects));
        assertTrue(Files.exists(marker));
    }

    @Test
    void 같은_이름의_프로젝트가_있으면_덮어쓰지_않는다() throws Exception {
        Path projects = tmp.resolve("projects");
        Path mine = Files.createDirectories(projects.resolve("notice-lab"));
        Files.writeString(mine.resolve("project.json"), "{\"id\":\"notice-lab\",\"domain\":\"custom\",\"title\":\"내 것\",\"repo\":\"/nowhere\"}");

        assertEquals(List.of(), Examples.install(bundles(NOTICE), tmp.resolve("data/examples"), projects));
        assertEquals("내 것", new ProjectRegistry(List.of(), projects).find("notice-lab").orElseThrow().title());
        assertFalse(Files.exists(tmp.resolve("data/examples/notice-lab")));
    }

    @Test
    void 목록이_없거나_이름과_묶음이_이상하면_아무것도_만들지_않는다() throws Exception {
        Path projects = tmp.resolve("projects");
        assertEquals(List.of(), Examples.install(tmp.resolve("no-such-folder"), tmp.resolve("data/examples"), projects));

        Path bundles = bundles("[{\"id\":\"../evil\",\"domain\":\"notice\"},{\"id\":\"missing-lab\",\"domain\":\"notice\"},{\"id\":\"notice-lab\",\"domain\":\"nope\"}]");
        assertEquals(List.of(), Examples.install(bundles, tmp.resolve("data/examples"), projects));
        assertFalse(Files.exists(projects));
    }

    @Test
    void 깨진_묶음은_이유를_알리고_찌꺼기를_남기지_않는다() throws Exception {
        Path bundles = bundles(NOTICE);
        Files.writeString(bundles.resolve("notice-lab.bundle"), "묶음이 아님");
        Path projects = tmp.resolve("projects");

        List<String> out = Examples.install(bundles, tmp.resolve("data/examples"), projects);

        assertEquals(1, out.size());
        assertTrue(out.get(0).startsWith("예제 notice-lab을(를) 준비하지 못했습니다"), out.toString());
        assertFalse(Files.exists(projects.resolve("notice-lab")));
        try (var s = Files.list(tmp.resolve("data/examples"))) {
            assertEquals(0, s.count());
        }
    }

    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void git이_멈춰도_정한_시간만_기다리고_남은_예제는_미룬다() throws Exception {
        Path bundles = bundles("[{\"id\":\"notice-lab\",\"domain\":\"notice\"},{\"id\":\"second-lab\",\"domain\":\"notice\"}]");
        Files.copy(bundles.resolve("notice-lab.bundle"), bundles.resolve("second-lab.bundle"));
        Path fake = tmp.resolve("slow-git");
        Files.writeString(fake, "#!/bin/sh\nsleep 30\n");
        fake.toFile().setExecutable(true);
        Path projects = tmp.resolve("projects");
        String real = Examples.GIT;
        Examples.GIT = fake.toString();
        long start = System.nanoTime();
        List<String> out;
        try {
            out = Examples.install(bundles, tmp.resolve("data/examples"), projects, 2);
        } finally {
            Examples.GIT = real;
        }
        long seconds = java.util.concurrent.TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - start);

        assertTrue(seconds < 10, "기다린 시간(초): " + seconds);
        // 첫 예제에서 멈추고 둘째는 시도하지 않는다.
        assertEquals(1, out.size(), out.toString());
        assertTrue(out.get(0).contains("제한 시간"), out.toString());
        assertFalse(Files.exists(projects.resolve("notice-lab")));
        assertFalse(Files.exists(projects.resolve("second-lab")));
    }
}
