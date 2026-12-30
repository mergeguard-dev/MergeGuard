package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 저장한 상황 폴더에 놓인 링크를 따라가 쓰거나 지우지 않는다. */
class SavedInputsLinkTest {
    static final JsonMapper JSON = JsonMapper.builder().build();
    @TempDir
    Path tmp;

    ProjectRegistry.Project project() throws Exception {
        Path dir = Files.createDirectories(tmp.resolve("projects/shop"));
        return new ProjectRegistry.Project("shop", "custom", "shop", tmp.resolve("repo"), dir, List.of(), null, false);
    }

    static JsonNode input(String caseId) {
        return JSON.readTree("{\"caseId\":\"" + caseId + "\",\"steps\":[]}");
    }

    @Test
    void 같은_이름의_링크가_있으면_따라가_쓰지_않고_다른_이름으로_저장한다() throws Exception {
        ProjectRegistry.Project p = project();
        SavedInputs saved = new SavedInputs(tmp.resolve("data"));
        Path outside = Files.writeString(tmp.resolve("outside.txt"), "그대로");
        Path inputs = Files.createDirectories(p.dir().resolve("inputs"));
        Files.createSymbolicLink(inputs.resolve("coupon.json"), outside);

        SavedInputs.Saved s = saved.save(p, input("coupon"));

        assertEquals("coupon-2", s.name());
        assertEquals("그대로", Files.readString(outside), "링크가 가리키는 파일은 바뀌지 않는다");
        assertTrue(Files.isSymbolicLink(inputs.resolve("coupon.json")));
        assertEquals(List.of("coupon-2"), saved.list(p).stream().map(SavedInputs.Saved::name).toList());
    }

    @Test
    void 링크는_저장한_상황으로_지우지_않는다() throws Exception {
        ProjectRegistry.Project p = project();
        SavedInputs saved = new SavedInputs(tmp.resolve("data"));
        Path outside = Files.writeString(tmp.resolve("outside.json"), "{\"caseId\":\"x\"}");
        Path inputs = Files.createDirectories(p.dir().resolve("inputs"));
        Path link = Files.createSymbolicLink(inputs.resolve("x.json"), outside);

        assertEquals("INPUT_NOT_FOUND", assertThrows(ApiException.class, () -> saved.remove(p, "x")).code());
        assertTrue(Files.exists(link, LinkOption.NOFOLLOW_LINKS));
        assertTrue(Files.exists(outside));
    }

    @Test
    void 폴더를_벗어나는_이름은_받지_않는다() throws Exception {
        ProjectRegistry.Project p = project();
        SavedInputs saved = new SavedInputs(tmp.resolve("data"));
        Path outside = Files.writeString(p.dir().resolve("project.json"), "{}");
        for (String name : new String[] {"../project", "..", "a/b", ""}) {
            assertEquals("INPUT_NOT_FOUND", assertThrows(ApiException.class, () -> saved.remove(p, name)).code(), name);
        }
        assertTrue(Files.exists(outside));
        assertFalse(Files.exists(p.dir().resolve("inputs")));
    }

    @Test
    void 저장_폴더가_링크면_쓰지_않는다() throws Exception {
        ProjectRegistry.Project p = project();
        SavedInputs saved = new SavedInputs(tmp.resolve("data"));
        Path elsewhere = Files.createDirectories(tmp.resolve("elsewhere"));
        Files.createSymbolicLink(p.dir().resolve("inputs"), elsewhere);

        assertThrows(ApiException.class, () -> saved.save(p, input("coupon")));
        try (var files = Files.list(elsewhere)) {
            assertEquals(0, files.count());
        }
    }
}
