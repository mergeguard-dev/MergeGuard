package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class IsolationOptionTest {
    @Test
    void 격리_방식은_docker와_process만_받는다() {
        assertTrue(Main.knownIsolation(null), "값이 없으면 기본값 docker");
        assertTrue(Main.knownIsolation("docker"));
        assertTrue(Main.knownIsolation("process"));
        // 모르는 값을 받아들이면 docker가 아니라는 이유로 약한 격리(process)로 실행된다
        assertFalse(Main.knownIsolation("confirm"));
        assertFalse(Main.knownIsolation("Docker"));
        assertFalse(Main.knownIsolation(""));
    }
}
