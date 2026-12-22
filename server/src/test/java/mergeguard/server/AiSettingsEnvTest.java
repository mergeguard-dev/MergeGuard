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
    // 진짜 키처럼 보이지 않게 둘로 나눠 적는다(tools/check_public.sh가 sk-ant- 꼴을 막는다)
    static final String KEY = "sk-" + "ant-fake";
    static final String OPENAI_KEY = "sk-" + "proj-fake";

    @Test
    void 키가_없으면_환경_변수로_연결하지_않는다() {
        assertNull(AiSettings.fromEnv("anthropic", "", ""));
        assertNull(AiSettings.fromEnv("", null, "  "));
    }

    @Test
    void 키_모양으로_서비스를_고른다() {
        assertEquals("anthropic", AiSettings.providerOfKey(KEY));
        assertEquals("openai", AiSettings.providerOfKey(OPENAI_KEY));
        assertEquals("openai", AiSettings.providerOfKey("sk-" + "svcacct-fake"));
        assertNull(AiSettings.providerOfKey("sk-" + "fake"), "그냥 sk-는 여러 회사가 쓰므로 짐작하지 않는다(틀리면 키가 다른 회사로 나간다)");
        assertEquals("openrouter", AiSettings.providerOfKey("sk-" + "or-fake"));
        assertEquals("gemini", AiSettings.providerOfKey("AI" + "zaFake"));
        assertNull(AiSettings.providerOfKey("fake"));
        assertNull(AiSettings.providerOfKey(null));
    }

    @Test
    void OpenAI_키면_가장_싼_GPT로_연결한다() {
        AiSettings.Config c = AiSettings.fromEnv("", "", OPENAI_KEY);
        assertEquals("openai", c.provider());
        assertEquals("gpt-5-nano", c.model());
        assertEquals("https://api.openai.com/v1", c.baseUrl());
        assertEquals("anthropic", AiSettings.fromEnv("anthropic", "", OPENAI_KEY).provider(), "서비스를 적으면 키 모양보다 그쪽이 먼저다");
        assertThrows(IllegalStateException.class, () -> AiSettings.fromEnv("", "", "fake-key"), "모양을 모르는 키는 서비스를 적어야 한다");
        IllegalStateException plain = assertThrows(IllegalStateException.class, () -> AiSettings.fromEnv("", "", "sk-" + "fake"));
        assertTrue(plain.getMessage().contains("MERGEGUARD_AI_PROVIDER"), plain.getMessage());
        assertEquals("openai", AiSettings.fromEnv("openai", "", "sk-" + "fake").provider(), "서비스를 적으면 그대로 쓴다");
    }

    @Test
    void Anthropic_키만_주면_Claude의_기본_모델로_연결한다(@TempDir Path tmp) {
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
        s.save("openrouter", null, null, "sk-" + "or-fake");
        assertEquals("openrouter", s.require().provider());
        assertFalse((Boolean) s.view().get("fromEnv"));
        s.clear();
        assertEquals("anthropic", s.require().provider(), "화면에서 끊으면 환경 변수의 연결로 돌아간다");
    }

    @Test
    void 키가_필요_없는_서비스나_형식이_틀린_키는_켜지_않는다() {
        assertThrows(IllegalStateException.class, () -> AiSettings.fromEnv("local", "", KEY));
        assertThrows(IllegalStateException.class, () -> AiSettings.fromEnv("compatible", "", KEY), "주소를 정해야 하는 서비스");
        IllegalStateException bad = assertThrows(IllegalStateException.class, () -> AiSettings.fromEnv("anthropic", "", "sk ant\nkey"));
        assertFalse(bad.getMessage().contains("sk ant"), "오류에 키를 싣지 않는다");
        assertEquals("gpt-5", AiSettings.fromEnv("openai", "gpt-5", KEY).model());
    }

    @Test
    void 답_길이_끝은_정한_범위만_받는다() {
        AiClient c = new AiClient(null, java.time.Duration.ofSeconds(5));
        assertThrows(IllegalArgumentException.class, () -> c.maxTokens(100));
        assertEquals(c, c.maxTokens(8000));
    }
}
