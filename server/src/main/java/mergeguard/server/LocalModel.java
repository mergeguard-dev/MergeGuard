package mergeguard.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;

import org.springframework.http.HttpStatus;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 키도 계정도 없이 쓰는 이 PC의 모델. 모델을 돌리는 일은 Ollama가 하고, 여기서는 켜져 있는지 보고, 사용자가 누르면
 * 작은 모델 하나를 받게 한 뒤 "이 PC의 모델"로 연결한다. 받는 것은 사용자가 화면에서 누른 때에만 한다.
 */
public class LocalModel {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final AiSettings settings;
    private final String ollama;
    private final String model;
    private final ExecutorService background;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    private record Progress(String status, long completed, long total) {
    }

    private volatile Progress progress;
    private volatile String error;

    public LocalModel(AiSettings settings, String ollama, String model, ExecutorService background) {
        this.settings = settings;
        this.ollama = ollama.endsWith("/") ? ollama.substring(0, ollama.length() - 1) : ollama;
        this.model = model;
        this.background = background;
    }

    /** 화면에 보여 줄 상태. state는 not_running, no_model, pulling, ready 가운데 하나. */
    public Map<String, Object> view() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("model", model);
        m.put("server", ollama);
        Progress p = progress;
        if (p != null) {
            m.put("state", "pulling");
            m.put("status", p.status());
            m.put("completed", p.completed());
            m.put("total", p.total());
            return m;
        }
        Boolean has = hasModel();
        m.put("state", has == null ? "not_running" : has ? "ready" : "no_model");
        if (error != null) {
            m.put("error", error);
        }
        return m;
    }

    /** 모델을 받고(이미 있으면 바로) "이 PC의 모델"로 연결한다. 받는 일은 뒤에서 하고 진행은 view()로 본다. */
    /**
     * @param replace 다른 AI가 이미 연결돼 있을 때 그 연결과 저장된 키를 지우고 바꿔도 되는지. false인데 다른 연결이 있으면 409로 묻는다.
     */
    public synchronized Map<String, Object> setup(boolean replace) {
        if (progress != null) {
            return view();
        }
        AiSettings.Config now = settings.get().orElse(null);
        if (now != null && !replace && !(now.provider().equals("local") && now.baseUrl().equals(ollama + "/v1") && now.model().equals(model))) {
            throw new ApiException(HttpStatus.CONFLICT, "AI_ALREADY_CONNECTED", "이미 " + AiSettings.provider(now.provider()).title()
                    + "에 연결돼 있습니다. 무료 모델로 바꾸면 그 연결과 저장된 키가 지워집니다");
        }
        Boolean has = hasModel();
        if (has == null) {
            throw new ApiException(HttpStatus.CONFLICT, "LOCAL_MODEL_NOT_RUNNING", "이 PC에서 Ollama가 켜져 있지 않습니다. 설치해 켠 뒤 다시 눌러 주세요");
        }
        error = null;
        if (has) {
            connect();
            return view();
        }
        progress = new Progress("받을 준비 중", 0, 0);
        background.execute(() -> pull(now));
        return view();
    }

    private void connect() {
        settings.save("local", ollama + "/v1", model, null);
    }

    /** @return 모델이 있으면 true, 없으면 false, Ollama에 닿지 못하면 null */
    private Boolean hasModel() {
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(ollama + "/api/tags")).timeout(Duration.ofSeconds(5)).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() != 200) {
                return null;
            }
            for (JsonNode n : JSON.readTree(r.body()).path("models")) {
                String name = n.path("name").asString("");
                if (name.equals(model) || name.equals(model + ":latest") || n.path("model").asString("").equals(model)) {
                    return true;
                }
            }
            return false;
        } catch (IOException | RuntimeException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    /** @param atStart 받기를 시작할 때의 연결(없으면 null). 받는 동안 연결이 달라졌으면 끝났을 때 묻지 않고 덮어쓰지 않는다. */
    private void pull(AiSettings.Config atStart) {
        try {
            byte[] body = JSON.writeValueAsBytes(JSON.createObjectNode().put("model", model).put("stream", true));
            HttpResponse<InputStream> r = http.send(HttpRequest.newBuilder(URI.create(ollama + "/api/pull")).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body)).build(), HttpResponse.BodyHandlers.ofInputStream());
            boolean ok = false;
            String last = null;
            try (BufferedReader in = new BufferedReader(new InputStreamReader(r.body(), StandardCharsets.UTF_8))) {
                if (r.statusCode() != 200) {
                    throw new IOException("상태 " + r.statusCode());
                }
                String line;
                while ((line = in.readLine()) != null) {
                    if (line.isBlank()) {
                        continue;
                    }
                    JsonNode n = JSON.readTree(line);
                    if (n.hasNonNull("error")) {
                        last = n.path("error").asString();
                        break;
                    }
                    String status = n.path("status").asString("");
                    progress = new Progress(status, n.path("completed").asLong(0), n.path("total").asLong(0));
                    ok = status.equals("success");
                }
            }
            if (!ok) {
                throw new IOException(last == null ? "받기가 중간에 끊겼습니다" : last);
            }
            synchronized (this) {
                AiSettings.Config now = settings.get().orElse(null);
                // 받는 동안 연결을 끊었으면 지워지는 것이 없으니 그대로 연결한다.
                if (now == null || now.equals(atStart)) {
                    connect();
                } else {
                    error = "모델은 받았습니다. 받는 동안 " + AiSettings.provider(now.provider()).title()
                            + "에 연결되어 무료 모델로 바꾸지 않았습니다. 바꾸려면 다시 눌러 주세요";
                }
            }
        } catch (IOException | RuntimeException e) {
            String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().replaceAll("\\s+", " ");
            error = "모델을 받지 못했습니다: " + (m.length() > 200 ? m.substring(0, 200) : m);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            error = "모델 받기가 중단됐습니다";
        } finally {
            progress = null;
        }
    }
}
