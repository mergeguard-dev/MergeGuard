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
    void 주석이_붙은_설정_값은_전처럼_값만_가린다() {
        String out = new Masker().file("application.yml", "password: hunter2!  \t # 운영 값\n");
        assertFalse(out.contains("hunter2"), out);
        assertEquals(1, out.lines().count());
    }
}
