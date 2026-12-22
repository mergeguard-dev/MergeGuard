package mergeguard.server;

import java.util.List;
import java.util.Map;

/**
 * 점검할 앱을 빌드하고 띄우는 자식 프로세스(실행기, 연결 시험)와 받아 온 Ollama에 AI 키가 넘어가지 않게 환경 변수를 지운다.
 * 그 앱의 빌드 스크립트와 코드는 남의 코드일 수 있어서, 서버를 켤 때 준 키를 읽게 두면 안 된다.
 */
final class ChildEnv {
    /** 지우는 이름. MERGEGUARD_AI_로 시작하는 것도 모두 지운다 */
    // 한 줄로 적는다. 따옴표 안의 대문자 낱말 하나는 GuidesTest가 오류 코드로 읽는다
    static final List<String> SECRETS = List.of(
            "AI_API_KEY ANTHROPIC_API_KEY ANTHROPIC_AUTH_TOKEN OPENAI_API_KEY OPENROUTER_API_KEY GEMINI_API_KEY GOOGLE_API_KEY".split(" "));

    private ChildEnv() {
    }

    static ProcessBuilder scrub(ProcessBuilder pb) {
        scrub(pb.environment());
        return pb;
    }

    static void scrub(Map<String, String> env) {
        env.keySet().removeIf(k -> k.toUpperCase(java.util.Locale.ROOT).startsWith("MERGEGUARD_AI_") || SECRETS.contains(k.toUpperCase(java.util.Locale.ROOT)));
    }
}
