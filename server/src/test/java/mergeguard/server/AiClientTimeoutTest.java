package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** 답이 늦는 것과 닿지 못하는 것을 다른 말로 알리는지 본다. 진짜 AI는 부르지 않는다(가짜 서버). */
class AiClientTimeoutTest {
    HttpServer slow;
    final CountDownLatch release = new CountDownLatch(1);

    @BeforeEach
    void start() throws Exception {
        slow = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slow.setExecutor(Executors.newCachedThreadPool());
        // 요청은 받지만 테스트가 끝날 때까지 답하지 않는다
        slow.createContext("/v1/chat/completions", x -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            x.close();
        });
        slow.start();
    }

    @AfterEach
    void stop() {
        release.countDown();
        slow.stop(0);
    }

    AiSettings.Config config(String provider, int port) {
        return new AiSettings.Config(provider, "http://127.0.0.1:" + port + "/v1", "some-model", provider.equals("local") ? null : "sk-test-not-a-real-key");
    }

    @Test
    void 답이_늦으면_연결_문제가_아니라_기다리다_그만두었다고_알린다() {
        AiClient ai = new AiClient(null, Duration.ofMillis(400));
        ApiException local = assertThrows(ApiException.class, () -> ai.complete(config("local", slow.getAddress().getPort()), "s", "u"));
        assertEquals("AI_FAILED", local.code());
        assertTrue(local.getMessage().contains("연결은 됐지만"), local.getMessage());
        assertTrue(local.getMessage().contains("이 PC의 모델"), local.getMessage());
        assertTrue(local.getMessage().contains("MERGEGUARD_AI_TIMEOUT"), "더 기다리는 방법을 알려야 한다: " + local.getMessage());
        assertFalse(local.getMessage().contains("닿지 못했습니다"), local.getMessage());
        assertFalse(local.getMessage().contains("네트워크"), local.getMessage());

        ApiException other = assertThrows(ApiException.class, () -> ai.complete(config("openai", slow.getAddress().getPort()), "s", "u"));
        assertTrue(other.getMessage().contains("연결은 됐지만"), other.getMessage());
        assertFalse(other.getMessage().contains("이 PC의 모델"), other.getMessage());
        assertFalse(other.getMessage().contains("sk-test"), "오류 글에 키가 실렸다");
    }

    @Test
    void 대기_시간_설정은_기본_5분이고_단위를_붙인_값을_쓴다() {
        assertEquals(Duration.ofMinutes(5), AiClient.timeout("5m"));
        assertEquals(Duration.ofMinutes(20), AiClient.timeout("20m"));
        assertEquals(Duration.ofSeconds(90), AiClient.timeout(" 90s "));
        assertEquals(Duration.ofHours(2), AiClient.timeout("2h"));
    }

    @Test
    void 대기_시간_설정이_잘못되면_서버를_켜지_않고_고칠_방법을_알린다() {
        IllegalArgumentException unitless = assertThrows(IllegalArgumentException.class, () -> AiClient.timeout("20"));
        assertTrue(unitless.getMessage().contains("단위를 붙여 주세요(예: 20m, 90s)"), unitless.getMessage());
        for (String bad : List.of("0", "-1m", "20", "abc", "0s", "500ms", "3h", "")) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> AiClient.timeout(bad), bad);
            assertTrue(e.getMessage().contains("MERGEGUARD_AI_TIMEOUT") && e.getMessage().contains("mergeguard.ai-timeout"), e.getMessage());
            assertTrue(e.getMessage().contains("예: 20m"), e.getMessage());
        }
    }

    @Test
    void 기다린_시간은_분이나_초로_적는다() {
        ApiException e = assertThrows(ApiException.class,
                () -> new AiClient(null, Duration.ofSeconds(1)).complete(config("local", slow.getAddress().getPort()), "s", "u"));
        assertTrue(e.getMessage().contains("1초 안에"), e.getMessage());
    }

    @Test
    void 닿지_못하면_주소와_네트워크를_보라고_알린다() throws Exception {
        int closed;
        try (ServerSocket s = new ServerSocket(0)) {
            closed = s.getLocalPort();
        }
        ApiException e = assertThrows(ApiException.class, () -> new AiClient(null, Duration.ofSeconds(5)).complete(config("local", closed), "s", "u"));
        assertTrue(e.getMessage().contains("닿지 못했습니다"), e.getMessage());
        assertFalse(e.getMessage().contains("연결은 됐지만"), e.getMessage());
    }
}
