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
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.errors.BadRequestException;
import com.anthropic.errors.RateLimitException;
import com.anthropic.errors.UnauthorizedException;
import com.anthropic.models.beta.AnthropicBeta;
import com.anthropic.models.beta.messages.BetaMessage;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 사용자가 연결한 AI 서비스에 글 하나를 보내고 답을 받는다. 사용자의 키로, 사용자가 누른 때에만 부른다.
 * Anthropic은 공식 SDK로, 나머지(OpenRouter, OpenAI, Gemini, 이 PC의 모델, 호환 주소)는 OpenAI 호환
 * chat completions로 부른다. 오류 글에는 키를 싣지 않는다.
 */
public class AiClient {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Duration TIMEOUT = Duration.ofMinutes(5);
    /** 거절 시 서버 쪽 대체 모델 응답(fallbacks)을 켤 수 있는 모델. */
    private static final Set<String> FALLBACK_MODELS = Set.of("claude-fable-5-2", "claude-fable-5-1", "claude-opus-5-5", "claude-opus-5",
            "claude-sonnet-5-5");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    /** 테스트에서 Anthropic 주소를 가짜 서버로 돌린다. 평소에는 null. */
    private final String anthropicBaseUrl;

    /** 답을 기다리는 시간. 테스트에서만 짧게 준다. */
    private final Duration timeout;

    public AiClient() {
        this(null);
    }

    AiClient(String anthropicBaseUrl) {
        this(anthropicBaseUrl, TIMEOUT);
    }

    AiClient(String anthropicBaseUrl, Duration timeout) {
        this.anthropicBaseUrl = anthropicBaseUrl;
        this.timeout = timeout;
    }

    public String complete(AiSettings.Config c, String system, String user) {
        return complete(c, system, user, false);
    }

    /** @param json 답이 JSON 하나여야 할 때. 이 PC의 작은 모델에는 형식을 지키도록 요청에 적어 보낸다. */
    public String complete(AiSettings.Config c, String system, String user, boolean json) {
        String text = c.provider().equals("anthropic") ? anthropic(c, system, user) : compatible(c, system, user, json);
        if (text == null || text.isBlank()) {
            throw failed("AI가 빈 답을 돌려주었습니다");
        }
        return text;
    }

    private String anthropic(AiSettings.Config c, String system, String user) {
        AnthropicOkHttpClient.Builder b = AnthropicOkHttpClient.builder().apiKey(c.apiKey()).timeout(timeout);
        if (anthropicBaseUrl != null) {
            b.baseUrl(anthropicBaseUrl);
        }
        AnthropicClient client = b.build();
        try {
            if (FALLBACK_MODELS.contains(c.model())) {
                try {
                    BetaMessage m = client.beta().messages().create(com.anthropic.models.beta.messages.MessageCreateParams.builder()
                            .model(c.model()).maxTokens(16000L).system(system).addUserMessage(user)
                            .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01).fallbacksDefault().build());
                    if (m.stopReason().equals(Optional.of(BetaStopReason.REFUSAL))) {
                        throw failed("AI가 이 요청에 답하기를 거절했습니다");
                    }
                    return m.content().stream().flatMap(x -> x.text().stream()).map(t -> t.text()).collect(Collectors.joining());
                } catch (BadRequestException e) {
                    // 계정이나 모델이 대체 응답을 받지 않으면 그 설정 없이 한 번 더 보낸다.
                }
            }
            Message m = client.messages().create(MessageCreateParams.builder().model(c.model()).maxTokens(16000L).system(system)
                    .addUserMessage(user).build());
            if (m.stopReason().equals(Optional.of(StopReason.REFUSAL))) {
                throw failed("AI가 이 요청에 답하기를 거절했습니다");
            }
            return m.content().stream().flatMap(x -> x.text().stream()).map(t -> t.text()).collect(Collectors.joining());
        } catch (UnauthorizedException e) {
            throw failed("키가 맞지 않거나 만료됐습니다(401). 설정에서 키를 다시 넣어 주세요");
        } catch (RateLimitException e) {
            throw failed("AI 서비스의 사용 한도에 걸렸습니다(429). 잠시 뒤 다시 해 주세요");
        } catch (AnthropicServiceException e) {
            throw failed("AI 서비스가 오류를 돌려주었습니다(상태 " + e.statusCode() + "): " + scrub(e.getMessage(), c));
        } catch (AnthropicException e) {
            throw failed("AI 서비스에 닿지 못했습니다: " + scrub(e.getMessage(), c));
        } finally {
            client.close();
        }
    }

    private String compatible(AiSettings.Config c, String system, String user, boolean json) {
        ObjectNode body = JSON.createObjectNode().put("model", c.model());
        body.putArray("messages").addObject().put("role", "system").put("content", system);
        ((tools.jackson.databind.node.ArrayNode) body.get("messages")).addObject().put("role", "user").put("content", user);
        if (json && c.provider().equals("local")) {
            body.putObject("response_format").put("type", "json_object");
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
            throw failed("AI 서비스가 오류를 돌려주었습니다(상태 " + res.statusCode() + "): " + scrub(res.body(), c));
        }
        try {
            JsonNode content = JSON.readTree(res.body()).path("choices").path(0).path("message").path("content");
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
                ? head + "이 PC의 모델은 긴 요청에 시간이 오래 걸립니다. 다른 프로그램을 닫고 다시 해 보거나, 설정에서 다른 AI를 연결해 보세요"
                : head + "잠시 뒤 다시 해 주세요";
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
