package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** 받아 온 저장소의 연결 파일 자리에 링크가 있으면 따라가지 않는다. RepoRules가 규칙 파일에 하는 것과 같다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImportLinkedAdapterTest {
    static final Path TMP;
    static final Path OUTSIDE;

    static {
        try {
            TMP = Files.createTempDirectory("mg-import-link-test");
            OUTSIDE = Files.writeString(TMP.resolve("outside.txt"), "저장소 밖의 파일 내용");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
    }

    @Autowired
    RepoImporter importer;
    @Autowired
    ProjectRegistry registry;
    @Autowired
    CustomProjects custom;

    private String importWith(String name, Path link, Path target) throws Exception {
        Path upstream = TestRepos.orders(TMP.resolve(name));
        Files.createDirectories(link.getParent() == null ? upstream : upstream.resolve(link).getParent());
        Files.createSymbolicLink(upstream.resolve(link), target);
        TestRepos.git(upstream, "add", ".");
        TestRepos.git(upstream, "commit", "-q", "-m", "link");
        importer.remote = url -> upstream.toString();
        Map<String, Object> out = importer.importRepo("https://github.com/acme/" + name);
        assertNotEquals("repo", out.get("adapter"));
        assertNotEquals("repo-invalid", out.get("adapter"));
        String text = custom.adapterText(registry.find(name).orElseThrow());
        return text == null ? "" : text;
    }

    @Test
    void 연결_파일이_링크면_가져오지_않는다() throws Exception {
        assertFalse(importWith("linked-file", Path.of("mergeguard/adapter.json"), OUTSIDE).contains("저장소 밖의 파일 내용"));
    }

    @Test
    void 연결_파일의_폴더가_링크여도_가져오지_않는다() throws Exception {
        Path dir = Files.createDirectories(TMP.resolve("outside-dir"));
        Files.writeString(dir.resolve("adapter.json"), "저장소 밖의 폴더 내용");
        assertFalse(importWith("linked-dir", Path.of("mergeguard"), dir).contains("저장소 밖의 폴더 내용"));
    }

    @Test
    void 보통_파일인_연결_파일은_전처럼_가져온다() throws Exception {
        Path upstream = TestRepos.orders(TMP.resolve("plain-file"));
        Files.createDirectories(upstream.resolve("mergeguard"));
        Files.writeString(upstream.resolve("mergeguard/adapter.json"), "{\"schemaVersion\":1}");
        TestRepos.git(upstream, "add", ".");
        TestRepos.git(upstream, "commit", "-q", "-m", "adapter");
        importer.remote = url -> upstream.toString();
        Map<String, Object> out = importer.importRepo("https://github.com/acme/plain-file");
        assertEquals("repo-invalid", out.get("adapter"));
        assertEquals("{\"schemaVersion\":1}", custom.adapterText(registry.find("plain-file").orElseThrow()));
    }
}
