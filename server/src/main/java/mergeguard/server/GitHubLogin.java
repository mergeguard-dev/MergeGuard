package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * GitHub 로그인(기기 인증 방식). 화면에 코드를 보여 주고, 사용자가 github.com에서 그 코드를 넣어 허락하면 토큰을 받는다.
 * 앱 비밀 값(client secret)을 쓰지 않는다. 토큰은 이 PC의 데이터 폴더 안 github.json(소유자만 읽고 쓰기)에만 두고,
 * 비공개 저장소를 받아 오고 새로 고치는 데에만 쓴다. MergeGuard 계정은 없다.
 *
 * 방식 출처: https://docs.github.com/en/apps/oauth-apps/building-oauth-apps/authorizing-oauth-apps#device-flow (2026-12-21 확인)
 */
public class GitHubLogin {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Path file;
    private final String clientId;
    private final String web;
    private final String api;
    private final Executor executor;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
    /** 폴링 간격을 테스트에서 줄인다. */
    long intervalScaleMs = 1000;

    private record Pending(String userCode, String verificationUri, Instant expiresAt) {
    }

    private volatile Pending pending;
    private volatile String error;
    private int attempt;
    /**
     * 저장된 토큰 파일과 pending을 함께 바꾸거나 함께 읽을 때 잡는다. 이것이 없으면 토큰을 저장한 직후 잠깐
     * "연결됨"과 "코드 입력을 기다리는 중"이 같이 보인다. 네트워크 호출은 이 잠금 안에서 하지 않는다.
     * 순서는 언제나 this 다음에 state다.
     */
    private final Object state = new Object();

    /**
     * @param web github.com 주소(테스트에서는 가짜 서버)
     * @param api api.github.com 주소
     */
    public GitHubLogin(Path file, String clientId, String web, String api, Executor executor) {
        this.file = file;
        this.clientId = clientId;
        this.web = web;
        this.api = api;
        this.executor = executor;
    }

    /** 화면에 보여 줄 상태. 토큰은 넣지 않는다. */
    public Map<String, Object> view() {
        Map<String, Object> m = new LinkedHashMap<>();
        JsonNode saved;
        Pending p;
        synchronized (state) {
            saved = read();
            p = pending;
        }
        m.put("connected", saved != null);
        if (saved != null) {
            m.put("login", saved.path("login").asString(null));
        }
        if (p != null && Instant.now().isBefore(p.expiresAt())) {
            m.put("pending", Map.of("userCode", p.userCode(), "verificationUri", p.verificationUri(), "expiresAt", p.expiresAt().toString()));
        }
        if (error != null) {
            m.put("error", error);
        }
        return m;
    }

    /** 로그인을 시작한다. 돌려준 코드를 사용자가 GitHub 페이지에 넣는 동안 뒤에서 결과를 기다린다. */
    public synchronized Map<String, Object> start() {
        // repo: 비공개 저장소를 받아 오는 데 필요한 범위. GitHub에는 읽기만 하는 범위가 없다.
        JsonNode d = post(web + "/login/device/code", Map.of("client_id", clientId, "scope", "repo"));
        String device = text(d, "device_code");
        String user = text(d, "user_code");
        if (device == null || user == null) {
            throw failed("GitHub가 로그인 코드를 주지 않았습니다" + (text(d, "error") == null ? "" : " (" + text(d, "error") + ")"));
        }
        Pending p = new Pending(user, text(d, "verification_uri") == null ? "https://github.com/login/device" : text(d, "verification_uri"),
                Instant.now().plusSeconds(d.path("expires_in").asLong(900)));
        pending = p;
        error = null;
        int mine = ++attempt;
        long interval = Math.max(1, d.path("interval").asLong(5));
        executor.execute(() -> poll(mine, device, p, interval));
        return view();
    }

    private void poll(int mine, String device, Pending p, long interval) {
        long wait = interval;
        try {
            while (Instant.now().isBefore(p.expiresAt())) {
                Thread.sleep(wait * intervalScaleMs);
                synchronized (this) {
                    if (attempt != mine) {
                        return; // 새로 시작했거나 취소했다
                    }
                }
                JsonNode t = post(web + "/login/oauth/access_token", Map.of("client_id", clientId, "device_code", device,
                        "grant_type", "urn:ietf:params:oauth:grant-type:device_code"));
                String err = text(t, "error");
                if (err == null && text(t, "access_token") != null) {
                    // 계정 이름을 읽는 네트워크 호출은 잠금 밖에서 한다.
                    byte[] token = prepare(t, null);
                    synchronized (this) {
                        if (attempt != mine) {
                            return; // 기다리는 사이에 새로 시작했거나 로그아웃했다. 받은 토큰은 저장하지 않는다
                        }
                        synchronized (state) {
                            Secrets.write(file, token);
                            pending = null;
                            error = null;
                        }
                    }
                    return;
                }
                if ("slow_down".equals(err)) {
                    wait += 5;
                } else if (!"authorization_pending".equals(err)) {
                    done(mine, "access_denied".equals(err) ? "GitHub에서 허락하지 않았습니다" : "expired_token".equals(err) ? "코드가 만료됐습니다. 다시 시작해 주세요"
                            : "GitHub 로그인에 실패했습니다(" + err + ")");
                    return;
                }
            }
            done(mine, "코드가 만료됐습니다. 다시 시작해 주세요");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            done(mine, e instanceof ApiException ? e.getMessage() : "GitHub 로그인 중 오류가 났습니다");
        }
    }

    private synchronized void done(int mine, String message) {
        if (attempt == mine) {
            pending = null;
            error = message;
        }
    }

    /** 이 PC에서 토큰을 지운다. GitHub 쪽의 허락은 GitHub 설정에서 따로 거둘 수 있다. */
    public synchronized void logout() {
        attempt++;
        synchronized (state) {
            pending = null;
            error = null;
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    /** 저장소를 받을 때 쓸 토큰. 만료가 가까우면 새로 받는다. 못 받으면 없는 것으로 친다. */
    public synchronized Optional<String> token() {
        JsonNode s = read();
        if (s == null) {
            return Optional.empty();
        }
        String expires = text(s, "expiresAt");
        if (expires == null || Instant.now().plusSeconds(120).isBefore(Instant.parse(expires))) {
            return Optional.ofNullable(text(s, "accessToken"));
        }
        String refresh = text(s, "refreshToken");
        if (refresh == null) {
            return Optional.empty();
        }
        try {
            JsonNode t = post(web + "/login/oauth/access_token", Map.of("client_id", clientId, "grant_type", "refresh_token", "refresh_token", refresh));
            if (text(t, "access_token") == null) {
                error = "GitHub 로그인이 만료됐습니다. 다시 로그인해 주세요";
                return Optional.empty();
            }
            byte[] token = prepare(t, text(s, "login"));
            synchronized (state) {
                Secrets.write(file, token);
            }
            return Optional.ofNullable(text(t, "access_token"));
        } catch (ApiException e) {
            return Optional.empty();
        }
    }

    /** 저장할 내용을 만든다. 계정 이름을 모르면 GitHub에 물어본다(네트워크). 파일에 쓰는 것은 부르는 쪽이 한다. */
    private byte[] prepare(JsonNode t, String knownLogin) {
        String access = text(t, "access_token");
        ObjectNode n = JSON.createObjectNode().put("accessToken", access);
        if (text(t, "refresh_token") != null) {
            n.put("refreshToken", text(t, "refresh_token"));
        }
        if (t.path("expires_in").isNumber()) {
            n.put("expiresAt", Instant.now().plusSeconds(t.get("expires_in").asLong()).toString());
        }
        String login = knownLogin;
        if (login == null) {
            try {
                HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(api + "/user")).timeout(Duration.ofSeconds(20))
                        .header("Authorization", "Bearer " + access).header("Accept", "application/vnd.github+json").build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                login = r.statusCode() == 200 ? text(JSON.readTree(r.body()), "login") : null;
            } catch (IOException | RuntimeException e) {
                login = null; // 이름을 못 읽어도 로그인은 된 것이다
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        n.put("login", login);
        return JSON.writeValueAsBytes(n);
    }

    private JsonNode read() {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        try {
            return JSON.readTree(Files.readAllBytes(file));
        } catch (IOException | RuntimeException e) {
            return null; // 깨진 파일은 로그인 안 한 것으로 본다. 내용은 오류에 싣지 않는다.
        }
    }

    private JsonNode post(String url, Map<String, String> form) {
        String body = form.entrySet().stream().map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30))
                    .header("Accept", "application/json").header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() / 100 != 2) {
                // 기기 인증을 켜지 않은 앱이면 400이 온다.
                throw failed("GitHub가 요청을 받지 않았습니다(상태 " + r.statusCode() + ")");
            }
            return JSON.readTree(r.body());
        } catch (IOException e) {
            throw failed("GitHub에 닿지 못했습니다. 네트워크를 확인해 주세요");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failed("GitHub 요청이 중단됐습니다");
        }
    }

    private static ApiException failed(String message) {
        return new ApiException(HttpStatus.BAD_GATEWAY, "GITHUB_LOGIN", message);
    }

    private static String text(JsonNode n, String f) {
        JsonNode v = n.get(f);
        return v != null && v.isString() ? v.asString() : null;
    }
}
