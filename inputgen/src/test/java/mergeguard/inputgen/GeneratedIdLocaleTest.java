package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/** 만들어 내는 입력의 caseId가 PC의 언어 설정을 타지 않는지. 아랍어 설정에서 %02d는 ٠١을 쓰고, 그런 caseId는 입력 검사에서 거절된다. */
class GeneratedIdLocaleTest {
    @Test
    void 무작위_입력의_caseId는_어느_언어_설정에서도_같다() {
        Locale before = Locale.getDefault();
        try {
            for (String tag : new String[] {"ar-SA", "fa-IR", "ko-KR"}) {
                Locale.setDefault(Locale.forLanguageTag(tag));
                List<String> ids = new ArrayList<>();
                for (JsonNode n : Json.MAPPER.readTree(RandomInputGenerator.generate(Domain.BOOKING, 3, 1L))) {
                    ids.add(n.path("caseId").asString());
                }
                assertEquals(List.of("random-01", "random-02", "random-03"), ids, tag);
            }
        } finally {
            Locale.setDefault(before);
        }
    }
}
