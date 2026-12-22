package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 환경 변수(MERGEGUARD_AI_API_KEY 등)로 준 AI 연결. CI와 서버에 띄울 때 화면에서 연결하지 않아도 쓴다. */
class AiSettingsEnvTest {
    static final String KEY = "sk-ant-test-not-a-real-key";

    @Test
    void 키가_없으면_환경_변수로_연결하지_않는다() {
        assertNull(AiSettings.fromEnv("anthropic", "", ""));
        assertNull(AiSettings.fromEnv("", null, "  "));
    }

    @Test
    void 키만_주면_Anthropic의_기본_모델로_연결한다(@TempDir Path tmp) {
        AiSettings.Config c = AiSettings.fromEnv("", "", KEY);
        assertEquals("anthropic", c.provider());
        assertEquals("claude-opus-5-5", c.model());
        assertNull(c.baseUrl());
        AiSettings s = new AiSettings(tmp.resolve("ai.json"), c);
        assertEquals(KEY, s.require().apiKey());
        assertTrue((Boolean) s.view().get("fromEnv"));
        assertFalse(s.view().toString().contains(KEY), "화면에 보낼 상태에는 키를 넣지 않는다");
        assertFalse(c.toString().contains(KEY), "로그에 찍혀도 키는 나오지 않는다");
    }

    @Test
    void 화면에서_연결한_것이_있으면_그쪽이_먼저다(@TempDir Path tmp) {
        AiSettings s = new AiSettings(tmp.resolve("ai.json"), AiSettings.fromEnv("anthropic", "claude-sonnet-5-5", KEY));
        assertEquals("claude-sonnet-5-5", s.require().model());
        s.save("openrouter", null, null, "sk-or-test-not-a-real-key");
        assertEquals("openrouter", s.require().provider());
        assertFalse((Boolean) s.view().get("fromEnv"));
        s.clear();
        assertEquals("anthropic", s.require().provider(), "화면에서 끊으면 환경 변수의 연결로 돌아간다");
    }

    @Test
    void 키가_필요_없는_서비스나_형식이_틀린_키는_켜지_않는다() {
        assertThrows(IllegalStateException.class, () -> AiSettings.fromEnv("local", "", KEY));
        assertThrows(IllegalStateException.class, () -> AiSettings.fromEnv("openai", "", KEY), "모델을 정하지 않은 서비스");
        IllegalStateException bad = assertThrows(IllegalStateException.class, () -> AiSettings.fromEnv("anthropic", "", "sk ant\nkey"));
        assertFalse(bad.getMessage().contains("sk ant"), "오류에 키를 싣지 않는다");
        assertEquals("gpt-5", AiSettings.fromEnv("openai", "gpt-5", KEY).model());
    }

    @Test
    void Anthropic_답_길이_끝은_정한_범위만_받는다() {
        AiClient c = new AiClient(null, java.time.Duration.ofSeconds(5));
        assertThrows(IllegalArgumentException.class, () -> c.anthropicMaxTokens(100));
        assertEquals(c, c.anthropicMaxTokens(8000));
    }
}
