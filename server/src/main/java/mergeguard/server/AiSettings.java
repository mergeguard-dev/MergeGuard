package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 사용자가 연결한 AI 서비스 하나의 설정. 이 PC의 데이터 폴더 안 ai.json(소유자만 읽고 쓰기)에만 둔다.
 * 키는 밖으로 내보내지 않는다: {@link #view()}에는 키가 있는지 여부만 들어간다.
 */
public class AiSettings {
    /** @param apiKey 없을 수 있다(이 PC에서 도는 모델) */
    public record Config(String provider, String baseUrl, String model, String apiKey) {
        @Override
        public String toString() {
            return "Config[" + provider + ", " + baseUrl + ", " + model + ", key=" + (apiKey == null ? "none" : "set") + "]";
        }
    }

    /**
     * @param baseUrl      정해진 주소. null이면 사용자가 적는다
     * @param defaultModel null이면 사용자가 적는다
     * @param keyRequired  키가 꼭 있어야 하는지
     */
    public record Provider(String id, String title, String baseUrl, String defaultModel, boolean keyRequired, String keyPage) {
    }

    // 주소 출처: OpenRouter https://openrouter.ai/docs/guides/overview/auth/oauth ,
    // Gemini https://ai.google.dev/gemini-api/docs/openai (OpenAI 호환 주소, 키는 Bearer). 2026-12-21 확인.
    static final List<Provider> PROVIDERS = List.of(
            new Provider("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openrouter/auto", true, "https://openrouter.ai/keys"),
            new Provider("anthropic", "Anthropic (Claude)", null, "claude-opus-5-5", true, "https://platform.claude.com/"),
            // 기본 모델은 가장 싼 gpt-5-nano(1M 토큰당 입력 $0.05, 출력 $0.40). 출처: https://developers.openai.com/api/docs/models/gpt-5-nano , 2026-12-22 확인
            new Provider("openai", "OpenAI", "https://api.openai.com/v1", "gpt-5-nano", true, "https://platform.openai.com/api-keys"),
            new Provider("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai", null, true,
                    "https://aistudio.google.com/apikey"),
            new Provider("local", "이 PC에서 도는 모델 (Ollama 등)", "http://127.0.0.1:11434/v1", null, false, null),
            new Provider("compatible", "OpenAI 호환 주소", null, null, false, null));

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Path file;
    /** 환경 변수로 준 연결. 화면에서 연결한 것(ai.json)이 없을 때만 쓴다. null이면 없음 */
    private final Config fromEnv;

    public AiSettings(Path file) {
        this(file, null);
    }

    public AiSettings(Path file, Config fromEnv) {
        this.file = file;
        this.fromEnv = fromEnv;
    }

    /**
     * 환경 변수(MERGEGUARD_AI_API_KEY, MERGEGUARD_AI_PROVIDER, MERGEGUARD_AI_MODEL)로 준 연결. 키가 비어 있으면 null.
     * 서비스를 적지 않으면 키 모양으로 고른다({@link #providerOfKey}).
     * 키가 필요한 서비스(anthropic, openai, openrouter, gemini)만 받는다. 키는 어디에도 적지 않는다.
     */
    static Config fromEnv(String providerId, String model, String key) {
        if (blank(key)) {
            return null;
        }
        String id = blank(providerId) ? providerOfKey(key) : providerId.strip();
        if (id == null) {
            throw new IllegalStateException("MERGEGUARD_AI_API_KEY의 모양으로 서비스를 알 수 없습니다(sk-ant-, sk-proj-, sk-or-, AIza 가운데 어느 것으로도 시작하지 않음). "
                    + "키를 보낼 곳을 짐작하지 않습니다. MERGEGUARD_AI_PROVIDER에 anthropic, openai, openrouter, gemini 가운데 하나를 적어 주세요");
        }
        Provider p = provider(id);
        if (!p.keyRequired() || p.baseUrl() == null && !p.id().equals("anthropic")) {
            throw new IllegalStateException("MERGEGUARD_AI_PROVIDER는 anthropic, openai, openrouter, gemini 가운데 하나여야 합니다");
        }
        String m = blank(model) ? p.defaultModel() : model.strip();
        if (m == null) {
            throw new IllegalStateException(p.id() + "는 모델을 정해야 합니다. MERGEGUARD_AI_MODEL을 적어 주세요");
        }
        String k = key.strip();
        if (k.length() > 500 || k.chars().anyMatch(ch -> ch <= ' ' || ch > 126)) {
            // 키의 내용은 싣지 않는다
            throw new IllegalStateException("MERGEGUARD_AI_API_KEY의 형식이 맞지 않습니다(빈칸이나 줄바꿈이 섞였는지 확인해 주세요)");
        }
        return new Config(p.id(), p.id().equals("anthropic") ? null : p.baseUrl(), m, k);
    }

    static Provider provider(String id) {
        return PROVIDERS.stream().filter(p -> p.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.badRequest("INVALID_REQUEST", "provider는 " + PROVIDERS.stream().map(Provider::id).toList() + " 중 하나"));
    }

    /**
     * 키의 앞부분으로 어느 서비스의 키인지 짐작한다. 모르는 모양이면 null. 화면(providerOfKey in SettingsScreen.tsx)과 같은 규칙이다.
     * Anthropic은 sk-ant-, OpenRouter는 sk-or-, Gemini는 AIza, OpenAI는 sk-proj-, sk-svcacct-, sk-admin-만 본다.
     * 그냥 sk-로 시작하는 키는 여러 회사가 쓰므로(예: 다른 OpenAI 호환 서비스) 짐작하지 않는다. 짐작이 틀리면 키가 다른 회사로 나간다.
     */
    static String providerOfKey(String key) {
        String k = key == null ? "" : key.strip();
        if (k.startsWith("sk-ant-")) {
            return "anthropic";
        }
        if (k.startsWith("sk-or-")) {
            return "openrouter";
        }
        if (k.startsWith("AIza")) {
            return "gemini";
        }
        if (k.startsWith("sk-proj-") || k.startsWith("sk-svcacct-") || k.startsWith("sk-admin-")) {
            return "openai";
        }
        return null;
    }

    public synchronized Optional<Config> get() {
        if (!Files.isRegularFile(file)) {
            return Optional.ofNullable(fromEnv);
        }
        try {
            JsonNode n = JSON.readTree(Files.readAllBytes(file));
            return Optional.of(new Config(text(n, "provider"), text(n, "baseUrl"), text(n, "model"), text(n, "apiKey")));
        } catch (IOException | RuntimeException e) {
            // 내용은 키일 수 있으므로 오류에 싣지 않는다.
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "AI_SETTINGS_BROKEN", "AI 연결 설정 파일을 읽지 못했습니다. 연결을 끊고 다시 연결해 주세요");
        }
    }

    public Config require() {
        return get().orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "AI_NOT_CONNECTED", "연결된 AI가 없습니다. 설정에서 먼저 연결해 주세요"));
    }

    /** 화면에 보여 줄 상태. 키는 넣지 않는다. */
    public Map<String, Object> view() {
        Map<String, Object> m = new LinkedHashMap<>();
        Optional<Config> c = get();
        m.put("connected", c.isPresent());
        c.ifPresent(v -> {
            m.put("provider", v.provider());
            m.put("title", provider(v.provider()).title());
            m.put("model", v.model());
            m.put("baseUrl", v.baseUrl());
            m.put("keySet", v.apiKey() != null);
            // 환경 변수로 준 연결이면 화면에서 끊어도 다시 켜면 돌아온다
            m.put("fromEnv", fromEnv != null && !Files.isRegularFile(file));
        });
        m.put("providers", PROVIDERS);
        return m;
    }

    /**
     * @param apiKey 비어 있고 같은 서비스가 이미 연결돼 있으면 있던 키를 그대로 쓴다
     */
    public synchronized Config save(String providerId, String baseUrl, String model, String apiKey) {
        Provider p = provider(providerId);
        String url = p.baseUrl() != null && !p.id().equals("local") ? p.baseUrl() : blank(baseUrl) ? p.baseUrl() : baseUrl.strip();
        if (p.id().equals("anthropic")) {
            url = null;
        } else {
            url = checkUrl(url);
        }
        String m = blank(model) ? p.defaultModel() : model.strip();
        if (m == null || m.length() > 100 || m.chars().anyMatch(ch -> ch <= ' ' || Character.isISOControl(ch))) {
            throw ApiException.badRequest("INVALID_REQUEST", "모델 이름을 적어 주세요(100자 이하, 빈칸 없이)");
        }
        if (p.id().equals("local") && !isLocal(url)) {
            throw ApiException.badRequest("INVALID_REQUEST", "\"이 PC의 모델\"은 localhost나 127.0.0.1 주소만 받습니다. 다른 주소는 \"OpenAI 호환 주소\"로 연결해 주세요");
        }
        // 저장된 키는 같은 서비스의 같은 주소로만 다시 쓴다. 주소가 바뀌면 키가 새 주소로 나가지 않게 다시 입력받는다.
        String sameUrl = url;
        String key = blank(apiKey)
                ? get().filter(c -> c.provider().equals(p.id()) && java.util.Objects.equals(c.baseUrl(), sameUrl)).map(Config::apiKey).orElse(null)
                : apiKey.strip();
        if (key != null && (key.length() > 500 || key.chars().anyMatch(ch -> ch <= ' ' || ch > 126))) {
            throw ApiException.badRequest("INVALID_REQUEST", "키 형식이 맞지 않습니다(빈칸이나 줄바꿈이 섞였는지 확인해 주세요)");
        }
        if (key == null && p.keyRequired()) {
            throw ApiException.badRequest("INVALID_REQUEST", "키를 붙여 넣어 주세요");
        }
        Config c = new Config(p.id(), url, m, key);
        ObjectNode n = JSON.createObjectNode().put("provider", c.provider()).put("baseUrl", c.baseUrl()).put("model", c.model()).put("apiKey", c.apiKey());
        Secrets.write(file, JSON.writeValueAsBytes(n));
        return c;
    }

    public synchronized void clear() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 키를 평문으로 보내지 않도록 https만 받는다. 이 PC 안의 주소는 http도 된다. */
    static String checkUrl(String url) {
        try {
            URI u = URI.create(url == null ? "" : url);
            String host = u.getHost();
            boolean local = host != null && (host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]"));
            if (host == null || u.getUserInfo() != null || u.getQuery() != null || u.getFragment() != null
                    || !("https".equals(u.getScheme()) || local && "http".equals(u.getScheme()))) {
                throw new IllegalArgumentException();
            }
            String s = u.toString();
            return s.endsWith("/") ? s.substring(0, s.length() - 1) : s;
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("INVALID_REQUEST", "주소는 https://로 시작해야 합니다(이 PC 안의 주소만 http://localhost 가능)");
        }
    }

    private static boolean isLocal(String url) {
        String h = URI.create(url).getHost();
        return h != null && (h.equals("localhost") || h.equals("127.0.0.1") || h.equals("[::1]") || h.equals("::1"));
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    private static String text(JsonNode n, String f) {
        JsonNode v = n.get(f);
        return v != null && v.isString() ? v.asString() : null;
    }
}
