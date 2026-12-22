package mergeguard.server;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Set;

import org.springframework.http.HttpStatus;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 사용자가 연결한 AI 서비스에 글 하나를 보내고 답을 받는다. 사용자의 키로, 사용자가 누른 때에만 부른다.
 * Anthropic은 Messages API(/v1/messages)로, 나머지(OpenRouter, OpenAI, Gemini, 이 PC의 모델, 호환 주소)는
 * OpenAI 호환 chat completions로 부른다. 둘 다 JDK의 HTTP 클라이언트로 직접 부른다. 공식 SDK는 글 하나를 보내고
 * 받는 데 쓰기에는 설치 묶음을 56MB 키워서 뺐다. 오류 글에는 키를 싣지 않는다.
 */
public class AiClient {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(AiClient.class);
    /** Anthropic과 OpenAI 답 하나의 길이 끝(생각 포함). 요청 하나의 비용 상한이 된다. mergeguard.ai-max-tokens로 바꾼다 */
    private int maxTokens = 16000;
    private static final Duration TIMEOUT = Duration.ofMinutes(5);
    /** 거절 시 서버 쪽 대체 모델 응답(fallbacks)을 켤 수 있는 모델. */
    private static final Set<String> FALLBACK_MODELS = Set.of("claude-fable-5-2", "claude-fable-5-1", "claude-opus-5-5", "claude-opus-5",
            "claude-sonnet-5-5");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    /** 테스트에서 Anthropic 주소를 가짜 서버로 돌린다. 평소에는 null. */
    private final String anthropicBaseUrl;

    /** 답을 기다리는 시간. 테스트에서만 짧게 준다. */
    private final Duration timeout;

    /** 다시 보내기 전에 쉬는 시간의 단위. 테스트에서만 짧게 준다. */
    private final Duration retryWait;

    private static final java.util.regex.Pattern TIMEOUT_VALUE = java.util.regex.Pattern.compile("^(\\d{1,9})(ms|s|m|h)$");
    private static final Duration TIMEOUT_MIN = Duration.ofSeconds(1);
    private static final Duration TIMEOUT_MAX = Duration.ofHours(2);

    /**
     * mergeguard.ai-timeout(MERGEGUARD_AI_TIMEOUT) 값을 읽는다. 단위 없는 숫자는 Spring이 밀리초로 읽어 20분을 뜻한 "20"이 0.02초가 되므로 받지 않는다.
     * 1초보다 짧거나 2시간보다 길거나 읽을 수 없으면 서버를 켜지 않고 이유를 알린다.
     */
    static Duration timeout(String raw) {
        String v = raw == null ? "" : raw.trim();
        String how = " (설정 mergeguard.ai-timeout, 환경 변수 MERGEGUARD_AI_TIMEOUT. 예: 20m, 90s)";
        if (v.matches("^-?\\d+$")) {
            throw new IllegalArgumentException("AI 대기 시간 \"" + v + "\"에 단위를 붙여 주세요(예: 20m, 90s)" + how);
        }
        java.util.regex.Matcher m = TIMEOUT_VALUE.matcher(v);
        if (!m.matches()) {
            throw new IllegalArgumentException("AI 대기 시간 \"" + v + "\"을(를) 읽지 못했습니다. 숫자 뒤에 ms, s, m, h 중 하나를 붙여 주세요" + how);
        }
        long n = Long.parseLong(m.group(1));
        Duration d = switch (m.group(2)) {
            case "ms" -> Duration.ofMillis(n);
            case "s" -> Duration.ofSeconds(n);
            case "m" -> Duration.ofMinutes(n);
            default -> Duration.ofHours(n);
        };
        if (d.compareTo(TIMEOUT_MIN) < 0 || d.compareTo(TIMEOUT_MAX) > 0) {
            throw new IllegalArgumentException("AI 대기 시간 \"" + v + "\"은(는) 1초에서 2시간 사이여야 합니다" + how);
        }
        return d;
    }

    public AiClient() {
        this(null);
    }

    AiClient(String anthropicBaseUrl) {
        this(anthropicBaseUrl, TIMEOUT);
    }

    AiClient(String anthropicBaseUrl, Duration timeout) {
        this(anthropicBaseUrl, timeout, Duration.ofMillis(800));
    }

    AiClient(String anthropicBaseUrl, Duration timeout, Duration retryWait) {
        this.anthropicBaseUrl = anthropicBaseUrl;
        this.timeout = timeout;
        this.retryWait = retryWait;
    }

    public String complete(AiSettings.Config c, String system, String user) {
        return complete(c, system, user, false);
    }

    /** @param json 답이 JSON 하나여야 할 때. 이 PC의 작은 모델에는 형식을 지키도록 요청에 적어 보낸다. */
    public String complete(AiSettings.Config c, String system, String user, boolean json) {
        return complete(c, system, user, json ? JSON.createObjectNode() : null);
    }

    /**
     * @param schema 답이 따라야 할 JSON Schema. 빈 객체면 JSON이기만 하면 된다. 이 PC의 모델(Ollama)에는 schema를 그대로 보내
     *     모델이 그 모양 밖의 글자를 내지 못하게 묶는다(structured outputs). 작은 모델이 필드 이름과 모양을 자주 틀리기 때문이다.
     *     다른 서비스에는 보내지 않는다(받는 형식이 서비스마다 다르고 큰 모델은 글로 적은 형식을 잘 지킨다).
     */
    public String complete(AiSettings.Config c, String system, String user, JsonNode schema) {
        String text = c.provider().equals("anthropic") ? anthropic(c, system, user) : compatible(c, system, user, schema);
        if (text == null || text.isBlank()) {
            throw failed("AI가 빈 답을 돌려주었습니다");
        }
        return text;
    }

    private static final String ANTHROPIC_URL = "https://api.anthropic.com";
    /** 응답 모양이 이 판에서 고정돼 있다. 글 하나를 보내고 text 블록을 읽는 데는 새 판이 필요하지 않다. */
    private static final String ANTHROPIC_VERSION = "2023-06-01";
    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";
    /** 한도, 서버 오류, 끊긴 연결은 잠깐 뒤에 다시 보낸다. 공식 SDK의 기본값(두 번)과 같다. */
    private static final int RETRIES = 2;

    /** @param n 1024 이상 128000 이하 */
    AiClient maxTokens(int n) {
        if (n < 1024 || n > 128_000) {
            throw new IllegalArgumentException("mergeguard.ai-max-tokens는 1024 이상 128000 이하로 적어 주세요");
        }
        maxTokens = n;
        return this;
    }

    private String anthropic(AiSettings.Config c, String system, String user) {
        ObjectNode body = JSON.createObjectNode().put("model", c.model()).put("max_tokens", maxTokens).put("system", system);
        body.putArray("messages").addObject().put("role", "user").put("content", user);
        HttpResponse<String> res = null;
        if (FALLBACK_MODELS.contains(c.model())) {
            res = anthropicSend(c, body.deepCopy().put("fallbacks", "default"), true);
            if (res.statusCode() == 400) {
                // 계정이나 모델이 대체 응답을 받지 않으면 그 설정 없이 한 번 더 보낸다.
                res = null;
            }
        }
        if (res == null) {
            res = anthropicSend(c, body, false);
        }
        if (res.statusCode() == 401) {
            throw failed("키가 맞지 않거나 만료됐습니다(401). 설정에서 키를 다시 넣어 주세요");
        }
        if (res.statusCode() == 429) {
            throw failed("AI 서비스의 사용 한도에 걸렸습니다(429). 잠시 뒤 다시 해 주세요");
        }
        JsonNode json;
        try {
            json = JSON.readTree(res.body());
        } catch (RuntimeException e) {
            json = JSON.missingNode();
        }
        if (res.statusCode() / 100 != 2) {
            String said = json.path("error").path("message").asString("");
            throw failed("AI 서비스가 오류를 돌려주었습니다(상태 " + res.statusCode() + "): " + scrub(said.isBlank() ? res.body() : said, c));
        }
        if (!json.path("content").isArray()) {
            throw failed("AI 서비스의 답을 읽지 못했습니다(형식이 다름)");
        }
        // 쓴 양을 남긴다(비용 확인용). 키나 내용은 싣지 않는다
        JsonNode usage = json.path("usage");
        LOG.info("AI 사용량 provider=anthropic model={} input_tokens={} output_tokens={} cache_read_input_tokens={} stop_reason={}",
                json.path("model").asString(c.model()), usage.path("input_tokens").asLong(0), usage.path("output_tokens").asLong(0),
                usage.path("cache_read_input_tokens").asLong(0), json.path("stop_reason").asString(""));
        if ("refusal".equals(json.path("stop_reason").asString(""))) {
            throw failed("AI가 이 요청에 답하기를 거절했습니다");
        }
        StringBuilder text = new StringBuilder();
        for (JsonNode block : json.path("content")) {
            if ("text".equals(block.path("type").asString(""))) {
                text.append(block.path("text").asString(""));
            }
        }
        return text.toString();
    }

    private HttpResponse<String> anthropicSend(AiSettings.Config c, ObjectNode body, boolean fallback) {
        String base = anthropicBaseUrl != null ? anthropicBaseUrl : ANTHROPIC_URL;
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(base + "/v1/messages")).timeout(timeout)
                .header("Content-Type", "application/json").header("x-api-key", c.apiKey()).header("anthropic-version", ANTHROPIC_VERSION)
                .POST(HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(body)));
        if (fallback) {
            req.header("anthropic-beta", FALLBACK_BETA);
        }
        String host = URI.create(base).getHost();
        for (int attempt = 0;; attempt++) {
            boolean last = attempt >= RETRIES;
            try {
                HttpResponse<String> res = http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (last || (res.statusCode() != 429 && res.statusCode() / 100 != 5)) {
                    return res;
                }
            } catch (HttpConnectTimeoutException e) {
                if (last) {
                    throw failed("AI 서비스에 닿지 못했습니다(" + host + "). 네트워크를 확인해 주세요");
                }
            } catch (HttpTimeoutException e) {
                // 답을 기다리다 시간이 넘은 요청은 다시 보내지 않는다. 같은 시간을 또 기다리게 된다.
                long sec = timeout.toSeconds();
                throw failed("AI에 연결은 됐지만 " + (sec >= 60 ? (sec / 60) + "분" : Math.max(1, sec) + "초") + " 안에 답이 오지 않아 기다리기를 그만두었습니다("
                        + host + "). 잠시 뒤 다시 해 주세요");
            } catch (IOException e) {
                if (last) {
                    throw failed("AI 서비스에 닿지 못했습니다(" + host + "). 네트워크를 확인해 주세요");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw failed("AI 요청이 중단됐습니다");
            }
            try {
                Thread.sleep(retryWait.toMillis() * (attempt + 1));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw failed("AI 요청이 중단됐습니다");
            }
        }
    }

    /**
     * 이 PC의 모델 답의 길이 끝. 예시 답(EXAMPLE)이 1000토큰쯤이라 3000이면 넉넉하다. 그래픽 카드 없는 PC에서 1.5b가 초당 10토큰 남짓이라
     * 6000이면 되풀이에 빠진 답 하나가 기다리는 시간(5분)을 넘길 수 있다(추정. 2026-12-22 측정에서 첫 요청부터 5분을 넘긴 경우가 있었다). 끊긴 답은 형식 오류로 돌려보낸다.
     */
    static final int LOCAL_MAX_TOKENS = 3000;

    private String compatible(AiSettings.Config c, String system, String user, JsonNode schema) {
        ObjectNode body = JSON.createObjectNode().put("model", c.model());
        body.putArray("messages").addObject().put("role", "system").put("content", system);
        ((tools.jackson.databind.node.ArrayNode) body.get("messages")).addObject().put("role", "user").put("content", user);
        boolean local = c.provider().equals("local");
        boolean openai = c.provider().equals("openai");
        if (openai) {
            // 새 OpenAI 모델은 max_tokens 대신 이 이름을 받는다. 생각에 쓰는 토큰도 여기에 든다
            body.put("max_completion_tokens", maxTokens);
        }
        if (local) {
            // 작은 모델은 같은 글자를 되풀이하다 기다리는 시간을 다 쓸 때가 있다. 답(연결 파일 하나)에 넉넉한 길이에서 끊는다
            body.put("max_tokens", LOCAL_MAX_TOKENS);
        }
        if (schema != null && (local || openai)) {
            if (schema.isEmpty()) {
                body.putObject("response_format").put("type", "json_object");
            } else {
                // OpenAI의 strict는 모든 필드가 required여야 해서 이 스키마를 받지 않는다. 모양을 따르도록 보내되 엄격하게 묶지는 않는다
                ObjectNode format = body.putObject("response_format").put("type", "json_schema");
                format.putObject("json_schema").put("name", "answer").put("strict", local).set("schema", schema);
            }
        }
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(c.baseUrl() + "/chat/completions")).timeout(timeout)
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(body)));
        if (c.apiKey() != null) {
            req.header("Authorization", "Bearer " + c.apiKey());
        }
        if (c.provider().equals("openrouter")) {
            req.header("X-Title", "MergeGuard");
        }
        HttpResponse<String> res = send(c, req.build());
        // 스키마를 받지 못하는 옛 Ollama이면 JSON이기만 하라는 요청으로 한 번 더 보낸다
        // OpenAI 모델이 이 스키마를 받지 않을 때(400)도 같다
        if ((local && res.statusCode() / 100 == 4 || openai && res.statusCode() == 400) && schema != null && !schema.isEmpty()) {
            body.putObject("response_format").put("type", "json_object");
            req = req.copy().POST(HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(body)));
            res = send(c, req.build());
        }
        // 이 PC의 작은 모델은 같은 글자를 되풀이하다 스스로 멈추고 5xx를 돌려줄 때가 있다. 비용이 들지 않으므로 한 번만 더 물어본다.
        if (c.provider().equals("local") && res.statusCode() / 100 == 5) {
            res = send(c, req.build());
        }
        if (res.statusCode() == 401 || res.statusCode() == 403) {
            throw failed("키가 맞지 않거나 권한이 없습니다(" + res.statusCode() + "). 설정에서 다시 연결해 주세요");
        }
        if (res.statusCode() == 429) {
            throw failed("AI 서비스의 사용 한도에 걸렸습니다(429). 잠시 뒤 다시 해 주세요");
        }
        if (res.statusCode() / 100 != 2) {
            String message = "AI 서비스가 오류를 돌려주었습니다(상태 " + res.statusCode() + "): " + scrub(res.body(), c);
            // Ollama는 같은 글자를 되풀이하는 답을 도중에 끊고 500을 돌려준다. 모델의 답이 망가진 것이라 다시 물을 만하다
            throw res.body().contains("repeat limit") ? new Repeated(message) : failed(message);
        }
        try {
            JsonNode json = JSON.readTree(res.body());
            if (openai) {
                // 쓴 양을 남긴다(비용 확인용). 키나 내용은 싣지 않는다
                JsonNode usage = json.path("usage");
                LOG.info("AI 사용량 provider=openai model={} input_tokens={} output_tokens={} cache_read_input_tokens={} stop_reason={}",
                        json.path("model").asString(c.model()), usage.path("prompt_tokens").asLong(0), usage.path("completion_tokens").asLong(0),
                        usage.path("prompt_tokens_details").path("cached_tokens").asLong(0),
                        json.path("choices").path(0).path("finish_reason").asString(""));
            }
            JsonNode content = json.path("choices").path(0).path("message").path("content");
            return content.isString() ? content.asString() : null;
        } catch (RuntimeException e) {
            throw failed("AI 서비스의 답을 읽지 못했습니다(형식이 다름)");
        }
    }

    private HttpResponse<String> send(AiSettings.Config c, HttpRequest req) {
        try {
            return http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpConnectTimeoutException e) {
            throw failed("AI 서비스에 닿지 못했습니다(" + URI.create(c.baseUrl()).getHost() + "). 주소와 네트워크를 확인해 주세요");
        } catch (HttpTimeoutException e) {
            // 연결은 됐는데 답이 제때 오지 않은 것이다. 연결 문제처럼 읽히면 사용자가 주소와 네트워크를 뒤지게 된다.
            throw failed(slow(c));
        } catch (IOException e) {
            throw failed("AI 서비스에 닿지 못했습니다(" + URI.create(c.baseUrl()).getHost() + "). 주소와 네트워크를 확인해 주세요");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failed("AI 요청이 중단됐습니다");
        }
    }

    private String slow(AiSettings.Config c) {
        long s = timeout.toSeconds();
        String waited = s >= 60 ? (s / 60) + "분" : Math.max(1, s) + "초";
        String head = "AI에 연결은 됐지만 " + waited + " 안에 답이 오지 않아 기다리기를 그만두었습니다(" + URI.create(c.baseUrl()).getHost() + "). ";
        return c.provider().equals("local")
                ? head + "이 PC의 모델은 긴 요청에 시간이 오래 걸립니다. 다른 프로그램을 닫고 다시 해 보거나, 더 기다리려면 MERGEGUARD_AI_TIMEOUT=20m 처럼 기다릴 시간을 늘려 켜거나, 설정에서 다른 AI를 연결해 보세요"
                : head + "잠시 뒤 다시 해 주세요";
    }

    /** 모델이 같은 글자를 되풀이해 답이 도중에 끊겼다. 서비스 고장이 아니라 그 답만 망가진 것이다 */
    static final class Repeated extends ApiException {
        Repeated(String message) {
            super(HttpStatus.BAD_GATEWAY, "AI_FAILED", message);
        }
    }

    private static ApiException failed(String message) {
        return new ApiException(HttpStatus.BAD_GATEWAY, "AI_FAILED", message);
    }

    /** 바깥 서비스가 돌려준 글을 짧게 자르고, 혹시 키가 되돌아왔으면 지운다. */
    static String scrub(String s, AiSettings.Config c) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("\\s+", " ").strip();
        if (c.apiKey() != null) {
            t = t.replace(c.apiKey(), "[키]");
        }
        return t.length() > 300 ? t.substring(0, 300) + "…" : t;
    }
}
