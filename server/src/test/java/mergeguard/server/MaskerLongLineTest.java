package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;

/** 받아 온 저장소의 설정 파일에 빈칸이 아주 길게 이어진 줄이 있어도 가리는 데 걸리는 시간이 줄 길이에 비례해야 한다. */
class MaskerLongLineTest {
    @Test
    void 빈칸이_길게_이어진_설정_값도_곧_끝난다() {
        String line = "password: x" + "\t".repeat(200_000) + "y\n";
        String out = assertTimeoutPreemptively(Duration.ofSeconds(20), () -> new Masker().file("application.yml", line));
        assertTrue(out.contains("[MASKED-1]"), "값은 전처럼 가린다");
    }

    @Test
    void 주석이_시작하는_자리는_전의_정규식과_같다() {
        java.util.regex.Pattern old = java.util.regex.Pattern.compile("\\s+#.*$");
        String[] parts = {"a", " ", "\t", "#", "\n", "\r", "\r\n", "x#", "\u000B", "\f", "\u2028", "\u0085", "b c"};
        java.util.Random r = new java.util.Random(20261228);
        for (int n = 0; n < 20_000; n++) {
            StringBuilder sb = new StringBuilder();
            int len = r.nextInt(7);
            for (int k = 0; k < len; k++) {
                sb.append(parts[r.nextInt(parts.length)]);
            }
            String v = sb.toString();
            java.util.regex.Matcher m = old.matcher(v);
            assertEquals(m.find() ? m.start() : -1, Masker.commentTail(v), () -> "값: " + java.util.Arrays.toString(v.toCharArray()));
        }
    }

    @Test
    void 주석이_붙은_설정_값은_전처럼_값만_가린다() {
        String out = new Masker().file("application.yml", "password: hunter2!  \t # 운영 값\n");
        assertFalse(out.contains("hunter2"), out);
        assertEquals(1, out.lines().count());
    }
}
