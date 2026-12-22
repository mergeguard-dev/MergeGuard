package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ReadyLineTest {
    @Test
    void 켜진_주소를_한_줄로_알린다() {
        assertEquals("MergeGuard가 켜졌습니다: http://127.0.0.1:8090   (끄려면 이 창에서 Ctrl+C)", ReadyLine.line("8090"));
    }
}
