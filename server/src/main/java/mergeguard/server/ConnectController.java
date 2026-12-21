package mergeguard.server;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 이 앱의 두 가지 선택 로그인: AI 연결과 GitHub 로그인. 둘 다 없어도 앱은 돈다.
 * 키와 토큰은 응답에 싣지 않고, 바꾸는 요청은 이 서버의 화면에서 온 것만 받는다.
 */
@RestController
@RequestMapping("/api")
class ConnectController {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    record AiBody(String provider, String baseUrl, String model, String apiKey) {
    }

    private record Login(String state, String verifier, Instant expiresAt) {
    }

    private final AiSettings ai;
    private final AiClient client;
    private final GitHubLogin github;
    private final SameOrigin origin;
    private final LocalModel local;
    private final ClaudeCode claudeCode;
    /** OpenRouter 주소. 테스트에서 가짜 서버로 바꾼다. */
    private final String openRouter;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    private volatile Login login;

    ConnectController(AiSettings ai, AiClient client, GitHubLogin github, SameOrigin origin, LocalModel local, ClaudeCode claudeCode,
            @org.springframework.beans.factory.annotation.Value("${mergeguard.openrouter-url:https://openrouter.ai}") String openRouter) {
        this.openRouter = openRouter;
        this.local = local;
        this.claudeCode = claudeCode;
        this.ai = ai;
        this.client = client;
        this.github = github;
        this.origin = origin;
    }

    // ---------------------------------------------------------------- AI 연결

    /** 이 PC의 무료 모델(Ollama)이 준비됐는지. */
    @GetMapping("/ai/local")
    Map<String, Object> local() {
        return local.view();
    }

    /** 작은 모델을 받아 연결한다. 내려받기가 시작되므로 화면에서 누른 것만 받는다. */
    @PostMapping("/ai/local/setup")
    Map<String, Object> localSetup(@RequestBody(required = false) Map<String, Object> body, HttpServletRequest req) {
        origin.screenOnly(req);
        Object pick = body == null ? null : body.get("model");
        if (pick != null && !(pick instanceof String)) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "model은 고를 무료 모델 이름(글)이어야 합니다");
        }
        return local.setup(body != null && Boolean.TRUE.equals(body.get("replace")), (String) pick);
    }

    /** 이 PC에 Claude Code가 있는지와, 있으면 쓰는 법, 없으면 설치하는 법. 로그인 정보는 읽지 않는다. */
    @GetMapping("/ai/claude-code")
    Map<String, Object> claudeCode() {
        return claudeCode.view();
    }

    @GetMapping("/ai")
    Map<String, Object> ai() {
        return ai.view();
    }

    @PutMapping("/ai")
    Map<String, Object> connect(@RequestBody AiBody body, HttpServletRequest req) {
        origin.screenOnly(req);
        ai.save(body.provider(), body.baseUrl(), body.model(), body.apiKey());
        if (!"local".equals(body.provider())) {
            // 다른 AI로 바꿨으면 무료 모델 실행기가 메모리를 잡고 있을 까닭이 없다.
            local.released();
        }
        return ai.view();
    }

    @DeleteMapping("/ai")
    Map<String, Object> disconnect(HttpServletRequest req) {
        origin.screenOnly(req);
        ai.clear();
        local.released();
        return ai.view();
    }

    /** 연결한 AI에 짧은 글 하나를 보내 본다. 사용자의 키로 실제 요청이 한 번 나간다. */
    @PostMapping("/ai/test")
    Map<String, Object> test(HttpServletRequest req) {
        origin.screenOnly(req);
        AiSettings.Config c = ai.require();
        client.complete(c, "Reply with the single word: ok", "ping");
        return Map.of("ok", true, "provider", c.provider(), "model", c.model());
    }

    /**
     * OpenRouter 로그인(OAuth PKCE)을 시작한다. 돌려준 주소를 브라우저에서 열면 OpenRouter가 로그인과 허락을 받고
     * 이 PC의 {@code /api/ai/openrouter/callback}으로 코드를 돌려준다.
     * 출처: https://openrouter.ai/docs/guides/overview/auth/oauth (localhost 콜백은 아무 포트나 됨, S256 필수, state 지원. 2026-12-21 확인)
     */
    @PostMapping("/ai/openrouter/login")
    Map<String, Object> openRouterLogin(HttpServletRequest req) throws Exception {
        origin.screenOnly(req);
        SecureRandom random = new SecureRandom();
        byte[] v = new byte[48];
        byte[] s = new byte[24];
        random.nextBytes(v);
        random.nextBytes(s);
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String verifier = b64.encodeToString(v);
        String state = b64.encodeToString(s);
        String challenge = b64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        login = new Login(state, verifier, Instant.now().plus(Duration.ofMinutes(10)));
        // 문서가 예로 드는 것이 localhost라 그 이름으로 돌려받는다. 서버는 127.0.0.1에만 열려 있다.
        String callback = "http://localhost:" + req.getLocalPort() + "/api/ai/openrouter/callback";
        return Map.of("url", openRouter + "/auth?callback_url=" + enc(callback) + "&code_challenge=" + challenge
                + "&code_challenge_method=S256&state=" + state + "&key_label=" + enc("MergeGuard"));
    }

    @GetMapping("/ai/openrouter/callback")
    ResponseEntity<Void> openRouterCallback(@RequestParam(required = false) String code, @RequestParam(required = false) String state) {
        Login l = login;
        login = null;
        String result = "failed";
        if (code != null && l != null && l.state().equals(state) && Instant.now().isBefore(l.expiresAt())) {
            try {
                ObjectNode body = JSON.createObjectNode().put("code", code).put("code_verifier", l.verifier()).put("code_challenge_method", "S256");
                HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(openRouter + "/api/v1/auth/keys")).timeout(Duration.ofSeconds(30))
                        .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(JSON.writeValueAsBytes(body))).build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                JsonNode key = r.statusCode() / 100 == 2 ? JSON.readTree(r.body()).path("key") : null;
                if (key != null && key.isString()) {
                    String model = ai.get().filter(c -> c.provider().equals("openrouter")).map(AiSettings.Config::model).orElse(null);
                    ai.save("openrouter", null, model, key.asString());
                    result = "connected";
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                result = "failed"; // 응답에 키가 있을 수 있어 내용은 남기지 않는다
            }
        }
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create("/#/settings?ai=" + result)).build();
    }

    // ---------------------------------------------------------------- GitHub 로그인

    @GetMapping("/github")
    Map<String, Object> github() {
        return github.view();
    }

    @PostMapping("/github/login")
    Map<String, Object> githubLogin(HttpServletRequest req) {
        origin.screenOnly(req);
        return github.start();
    }

    @DeleteMapping("/github")
    Map<String, Object> githubLogout(HttpServletRequest req) {
        origin.screenOnly(req);
        github.logout();
        return github.view();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
