package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;

import org.junit.jupiter.api.Test;

/** Host 이름을 소문자로 바꿀 때 PC의 언어 설정을 타지 않는지. 터키어 설정에서는 I가 점 없는 ı로 바뀐다. */
class SameOriginLocaleTest {
    @Test
    void 호스트_이름은_어느_언어_설정에서도_같은_소문자가_된다() {
        Locale before = Locale.getDefault();
        try {
            for (String tag : new String[] {"tr-TR", "az-AZ", "ko-KR"}) {
                Locale.setDefault(Locale.forLanguageTag(tag));
                assertEquals("mini.internal", SameOrigin.hostName("MINI.INTERNAL:8080"), tag);
            }
        } finally {
            Locale.setDefault(before);
        }
    }
}
