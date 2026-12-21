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
import java.nio.file.Path;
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
 * Ollama가 없는 PC에서는 같은 누름 한 번으로 실행기({@link OllamaRuntime})까지 받아 켠다(설치본에서만, 윈도우와 맥).
 */
public class LocalModel {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final AiSettings settings;
    private final String ollama;
    private final String model;
    private final ExecutorService background;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

    /** @param state installing(실행기 받는 중), starting(실행기 켜는 중), pulling(모델 받는 중) */
    private record Progress(String state, String status, long completed, long total) {
    }

    private volatile Progress progress;
    private volatile String error;
    /** 오류에 맞는 안내가 있으면 그 코드(화면이 안내 화면으로 잇는다). 지금은 디스크가 찼을 때만. */
    private volatile String errorCode;

    private final OllamaRuntime runtime;

    public LocalModel(AiSettings settings, String ollama, String model, ExecutorService background) {
        this(settings, ollama, model, background, null);
    }

    /** @param runtime 실행기를 직접 받아 켤 수 있으면 그것. 없으면 null(사용자가 Ollama를 따로 설치해 켠다) */
    public LocalModel(AiSettings settings, String ollama, String model, ExecutorService background, OllamaRuntime runtime) {
        this.runtime = runtime;
        this.settings = settings;
        this.ollama = ollama.endsWith("/") ? ollama.substring(0, ollama.length() - 1) : ollama;
        this.model = model;
        this.background = background;
    }

    /**
     * 화면에 보여 줄 상태. state는 not_running, no_model, installing, starting, pulling, ready 가운데 하나.
     * runtime은 실행기를 직접 받아 켤 수 있는지: canInstall이 true면 not_running에서도 누름 한 번으로 끝까지 간다.
     */
    public Map<String, Object> view() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("model", model);
        m.put("server", ollama);
        Map<String, Object> rt = new LinkedHashMap<>();
        boolean have = runtime != null && runtime.installed();
        rt.put("installed", have);
        rt.put("canInstall", runtime != null && (have || runtime.supported()));
        rt.put("bytes", runtime == null || have ? 0 : runtime.bytes());
        m.put("runtime", rt);
        Progress p = progress;
        if (p != null) {
            m.put("state", p.state());
            m.put("status", p.status());
            m.put("completed", p.completed());
            m.put("total", p.total());
            return m;
        }
        Boolean has = hasModel();
        m.put("state", has == null ? "not_running" : has ? "ready" : "no_model");
        if (error != null) {
            m.put("error", error);
            if (errorCode != null) {
                m.put("errorCode", errorCode);
            }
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
            if (runtime == null || !(runtime.installed() || runtime.supported())) {
                throw new ApiException(HttpStatus.CONFLICT, "LOCAL_MODEL_NOT_RUNNING", "이 PC에서 Ollama가 켜져 있지 않습니다. 설치해 켠 뒤 다시 눌러 주세요");
            }
            if (!runtime.installed() && runtime.spaceFree() < runtime.spaceNeeded()) {
                throw new ApiException(HttpStatus.CONFLICT, "LOCAL_MODEL_NO_SPACE", "무료 모델을 받을 디스크 공간이 모자랍니다. "
                        + gb(runtime.spaceNeeded()) + "GB쯤 필요한데 " + gb(runtime.spaceFree()) + "GB가 남아 있습니다");
            }
            error = null;
            errorCode = null;
            progress = runtime.installed() ? new Progress("starting", "모델 실행기를 켜는 중", 0, 0) : new Progress("installing", "모델 실행기를 받는 중", 0, runtime.bytes());
            background.execute(() -> prepare(now));
            return view();
        }
        error = null;
        errorCode = null;
        if (has) {
            connect();
            return view();
        }
        progress = new Progress("pulling", "받을 준비 중", 0, 0);
        background.execute(() -> pull(now));
        return view();
    }

    private static String gb(long bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f", bytes / 1e9);
    }

    /** 실행기를 받아(없을 때만) 켜고, 답할 때까지 기다린 뒤 모델을 받는다. */
    private void prepare(AiSettings.Config atStart) {
        try {
            if (!runtime.installed()) {
                runtime.install((done, total) -> progress = new Progress("installing", "모델 실행기를 받는 중", done, total));
            }
            progress = new Progress("starting", "모델 실행기를 켜는 중", 0, 0);
            Boolean has = startAndWait();
            if (has == null) {
                throw new IOException("모델 실행기를 켰지만 " + START_WAIT.toSeconds() + "초 안에 답이 없습니다. 기록은 " + runtime.home().resolveSibling("ollama.log") + " 에 있습니다");
            }
            if (has) {
                finish(atStart);
                progress = null;
                return;
            }
            progress = new Progress("pulling", "받을 준비 중", 0, 0);
        } catch (IOException | RuntimeException e) {
            if (diskFull(e)) {
                noSpace(runtime.spaceFree(), runtime.installed() ? MODEL_SPACE : runtime.spaceNeeded());
            } else {
                fail("무료 모델을 준비하지 못했습니다: ", e);
            }
            progress = null;
            return;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            error = "무료 모델 준비가 중단됐습니다";
            progress = null;
            return;
        }
        pull(atStart);
    }

    static final Duration START_WAIT = Duration.ofSeconds(90);

    private Boolean startAndWait() throws IOException, InterruptedException {
        runtime.start();
        long until = System.nanoTime() + START_WAIT.toNanos();
        Boolean has = hasModel();
        while (has == null && System.nanoTime() < until && runtime.running()) {
            Thread.sleep(500);
            has = hasModel();
        }
        return has;
    }

    /**
     * 서버를 켤 때 부른다. 전에 직접 받아 둔 실행기로 연결해 둔 사용자가, 다시 켠 뒤에도 그대로 쓰게 한다.
     * 받는 일은 하지 않는다. 이 PC의 모델로 연결돼 있고 실행기가 꺼져 있을 때만 켠다.
     */
    public void resume() {
        try {
            AiSettings.Config now = settings.get().orElse(null);
            if (runtime != null && runtime.installed() && now != null && now.provider().equals("local") && now.baseUrl().equals(ollama + "/v1") && hasModel() == null) {
                runtime.start();
            }
        } catch (IOException | RuntimeException e) {
            // 켜지 못해도 서버는 그대로 켜진다. 화면의 연결 상태에서 다시 누를 수 있다.
        }
    }

    /**
     * 연결을 끊거나 다른 AI로 바꿨을 때 부른다. 이 서버가 직접 켠 실행기만 끄고, 사용자가 따로 켠 Ollama는 건드리지 않는다.
     * 받거나 켜는 중이면 그대로 둔다(그 일이 끝나면 연결된다).
     */
    public synchronized void released() {
        if (runtime != null && progress == null) {
            runtime.stop();
        }
    }

    /** 서버를 끌 때 부른다. 직접 켠 실행기만 끈다. */
    public void close() {
        if (runtime != null) {
            runtime.stop();
        }
    }

    /** 모델 하나를 받아 두는 데 드는 공간 어림값(작은 모델 약 1GB와 여유). */
    static final long MODEL_SPACE = 1_200_000_000L;

    /**
     * 디스크가 차서 실패했는지. 자바의 쓰기 오류와 Ollama가 돌려준 오류 문장을 함께 본다.
     * 맥과 리눅스는 "No space left on device", 윈도우는 "There is not enough space on the disk".
     */
    static boolean diskFull(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            String m = t.getMessage() == null ? "" : t.getMessage().toLowerCase(java.util.Locale.ROOT);
            if (m.contains("no space left") || m.contains("not enough space") || m.contains("disk full") || m.contains("enospc")
                    || m.contains("disk quota exceeded") || m.contains("디스크 공간이 부족")) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    /** @param need 끝까지 하는 데 더 있어야 하는 공간 */
    private void noSpace(long free, long need) {
        errorCode = "LOCAL_MODEL_NO_SPACE";
        error = "디스크 공간이 모자라 멈췄습니다. 지금 " + gb(free) + "GB가 남아 있고, 끝까지 하려면 " + gb(Math.max(need, free + 100_000_000L))
                + "GB쯤 비어 있어야 합니다. 휴지통, 다운로드 폴더, 쓰지 않는 프로그램이나 큰 파일을 정리한 뒤 다시 눌러 주세요. 받은 데까지는 남아 있어 그다음부터 잇습니다";
    }

    /** 이 폴더가 있는 디스크의 남은 공간. 모르면 0. */
    static long free(Path dir) {
        try {
            Path p = dir;
            while (p != null && !java.nio.file.Files.exists(p)) {
                p = p.getParent();
            }
            return p == null ? 0 : java.nio.file.Files.getFileStore(p).getUsableSpace();
        } catch (IOException e) {
            return 0;
        }
    }

    private void fail(String lead, Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().replaceAll("\\s+", " ");
        error = lead + (m.length() > 300 ? m.substring(0, 300) : m);
    }

    /** 받는 동안 연결이 달라졌으면 덮어쓰지 않는다. 받는 동안 연결을 끊었으면 지워지는 것이 없으니 그대로 연결한다. */
    private synchronized void finish(AiSettings.Config atStart) {
        AiSettings.Config now = settings.get().orElse(null);
        if (now == null || now.equals(atStart)) {
            connect();
        } else {
            error = "모델은 받았습니다. 받는 동안 " + AiSettings.provider(now.provider()).title()
                    + "에 연결되어 무료 모델로 바꾸지 않았습니다. 바꾸려면 다시 눌러 주세요";
        }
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
                    progress = new Progress("pulling", status, n.path("completed").asLong(0), n.path("total").asLong(0));
                    ok = status.equals("success");
                }
            }
            if (!ok) {
                throw new IOException(last == null ? "받기가 중간에 끊겼습니다" : last);
            }
            finish(atStart);
        } catch (IOException | RuntimeException e) {
            if (diskFull(e)) {
                Progress p = progress;
                long left = p != null && p.total() > p.completed() ? p.total() - p.completed() : 0;
                noSpace(free(runtime != null ? runtime.home() : Path.of(System.getProperty("user.home"), ".ollama")), left + MODEL_SPACE / 2);
                return;
            }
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
