package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class InputValidatorTest {
    static final Path EXAMPLES = Path.of(System.getProperty("mergeguard.examples", "../examples"));
    final InputValidator validator = new InputValidator(EXAMPLES.resolve("input.schema.json"));
    final JsonMapper json = JsonMapper.builder().build();

    @Test
    void 공개_예시_네_개는_모두_통과하고_domain과_caseId를_알려준다() throws Exception {
        for (String name : List.of("notice-overlap", "notice-disjoint", "booking-overlap", "booking-boundary")) {
            InputValidator.Checked c = validator.check(json.readTree(EXAMPLES.resolve(name + ".json").toFile()));
            assertTrue(c.errors().isEmpty(), name + " " + c.errors());
            assertEquals(name, c.caseId());
            assertEquals(name.startsWith("notice") ? "notice" : "booking", c.domain());
        }
    }

    @Test
    void 스키마_위반은_위치가_담긴_이유로_돌려준다() throws Exception {
        ObjectNode in = (ObjectNode) json.readTree(EXAMPLES.resolve("notice-overlap.json").toFile());
        in.put("noticeId", "notice-1");
        InputValidator.Checked c = validator.check(in);
        assertFalse(c.errors().isEmpty());
        assertTrue(c.errors().stream().anyMatch(e -> e.contains("noticeId")), c.errors().toString());
        // domain이 notice인 입력에 예약 쪽 필드 오류를 섞지 않는다(화면에 보여 줄 이유만)
        assertTrue(c.errors().stream().noneMatch(e -> e.contains("room") || e.contains("one and only one")),
                c.errors().toString());
    }

    @Test
    void 모르는_domain은_허용값을_알려준다() throws Exception {
        ObjectNode in = (ObjectNode) json.readTree(EXAMPLES.resolve("notice-overlap.json").toFile());
        in.put("domain", "payment");
        InputValidator.Checked c = validator.check(in);
        assertEquals(1, c.errors().size(), c.errors().toString());
        assertTrue(c.errors().get(0).contains("booking") && c.errors().get(0).contains("notice"), c.errors().toString());
    }

    @Test
    void 예약_입력의_스키마_밖_값도_막는다() throws Exception {
        ObjectNode in = (ObjectNode) json.readTree(EXAMPLES.resolve("booking-overlap.json").toFile());
        in.put("extendMinutes", 500);
        assertFalse(validator.check(in).errors().isEmpty());
    }

    @Test
    void 객체가_아니면_거절한다() {
        assertFalse(validator.check(json.readTree("[1,2]")).errors().isEmpty());
    }

    @Test
    void 스키마는_통과해도_판정_모듈_파서가_거절하면_거절한다() throws Exception {
        ObjectNode in = (ObjectNode) json.readTree(EXAMPLES.resolve("notice-overlap.json").toFile());
        in.putArray("department").add("S99");
        InputValidator.Checked c = validator.check(in);
        assertTrue(c.errors().stream().anyMatch(e -> e.contains("S99")), c.errors().toString());
    }

    @Test
    void 스키마_파일이_없으면_시작할_때_실패한다() {
        Path missing = Path.of("no-such-schema.json");
        assertFalse(Files.exists(missing));
        try {
            new InputValidator(missing);
            throw new AssertionError("예외가 나야 한다");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("no-such-schema.json"));
        }
    }
}
