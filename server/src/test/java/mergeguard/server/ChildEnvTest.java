package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 점검할 앱을 빌드하고 띄우는 자식 프로세스에는 AI 키가 넘어가지 않는다 */
class ChildEnvTest {
    @Test
    void AI_키와_MergeGuard_AI_설정은_지우고_나머지는_둔다() {
        Map<String, String> env = new HashMap<>(Map.of("MERGEGUARD_AI_API_KEY", "x", "MERGEGUARD_AI_MODEL", "m", "ANTHROPIC_API_KEY", "x",
                "OPENAI_API_KEY", "x", "AI_API_KEY", "x", "PATH", "/bin", "MERGEGUARD_HOME", "/h", "JAVA_HOME", "/j"));
        ChildEnv.scrub(env);
        assertEquals(Map.of("PATH", "/bin", "MERGEGUARD_HOME", "/h", "JAVA_HOME", "/j"), env);
    }

    @Test
    void 프로세스를_만들_때_지운다() {
        ProcessBuilder pb = new ProcessBuilder("true");
        pb.environment().put("MERGEGUARD_AI_API_KEY", "x");
        assertFalse(ChildEnv.scrub(pb).environment().containsKey("MERGEGUARD_AI_API_KEY"));
    }
}
