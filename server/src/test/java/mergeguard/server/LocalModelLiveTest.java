package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 진짜 Ollama와 진짜 작은 모델로 처음부터 끝까지 해 본다: 모델 받기, 연결, 연결 시험, 시험 상황 제안.
 * 모델을 1GB쯤 내려받으므로 평소 테스트에서는 돌지 않고, GitHub Actions의 local-model 작업에서만 돈다
 * (환경 변수 MERGEGUARD_LIVE_OLLAMA=1, Ollama가 127.0.0.1:11434에 켜져 있어야 한다).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "MERGEGUARD_LIVE_OLLAMA", matches = "1")
class LocalModelLiveTest {
    static final Path TMP;

    static {
        try {
            TMP = Files.createTempDirectory("mg-local-model-live");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
        r.add("mergeguard.schema", () -> RunApiTest.EXAMPLES.resolve("input.schema.json").toString());
    }

    @TestConfiguration
    static class Fake {
        @Bean
        @Primary
        FakeRunner fakeRunner() {
            return new FakeRunner();
        }
    }

    static final JsonMapper JSON = JsonMapper.builder().build();
    @Autowired
    Environment env;
    final HttpClient http = HttpClient.newHttpClient();

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    JsonNode call(String method, String path, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json");
        if (!"GET".equals(method)) {
            b.header("Origin", base());
        }
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertTrue(r.statusCode() < 300, method + " " + path + " " + r.statusCode() + " " + r.body());
        return JSON.readTree(r.body());
    }

    @Test
    void 무료_모델을_받아_연결하고_시험_상황을_제안받는다() throws Exception {
        JsonNode before = call("GET", "/api/ai/local", null);
        assertTrue(!"not_running".equals(before.path("state").asString()), "Ollama가 켜져 있어야 한다: " + before);
        String model = before.path("model").asString();

        // 1. 화면의 "무료 모델 받아서 연결"과 같은 요청. 진짜로 내려받는다.
        long pullStart = System.currentTimeMillis();
        call("POST", "/api/ai/local/setup", "");
        JsonNode ai = null;
        long until = System.currentTimeMillis() + 20 * 60_000;
        while (System.currentTimeMillis() < until) {
            ai = call("GET", "/api/ai", null);
            JsonNode lm = call("GET", "/api/ai/local", null);
            assertTrue(!lm.hasNonNull("error"), "받기 실패: " + lm);
            if (ai.path("connected").asBoolean()) {
                break;
            }
            Thread.sleep(3000);
        }
        assertTrue(ai.path("connected").asBoolean(), "20분 안에 받아 연결하지 못했다: " + call("GET", "/api/ai/local", null));
        long pullSeconds = (System.currentTimeMillis() - pullStart) / 1000;
        assertEquals("local", ai.path("provider").asString());
        assertEquals(model, ai.path("model").asString());
        assertEquals("ready", call("GET", "/api/ai/local", null).path("state").asString());

        // 2. 연결 시험: 모델이 실제로 답한다.
        assertTrue(call("POST", "/api/ai/test", "").path("ok").asBoolean());

        // 3. 두 브랜치의 변경을 읽혀 시험 상황을 제안받는다.
        String project = "live-shop";
        Path repo = TestRepos.orders(TMP.resolve(project));
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        assertEquals(0, new Cli(TMP.resolve("projects"), TMP, "http://127.0.0.1:1", new java.io.PrintStream(out, true, StandardCharsets.UTF_8))
                .run(new String[] { "register", project, repo.toString(), "--adapter", AiFlowTest.ADAPTER.toString() }, null), out.toString(StandardCharsets.UTF_8));
        JsonNode started = call("POST", "/api/analyses", "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"engine\":\"connected\",\"k\":3}");
        String id = started.path("id").asString();
        JsonNode a = started;
        until = System.currentTimeMillis() + 15 * 60_000;
        while (System.currentTimeMillis() < until && "in_progress".equals(a.path("status").asString())) {
            Thread.sleep(3000);
            a = call("GET", "/api/analyses/" + id, null);
        }
        int valid = 0;
        int invalid = 0;
        for (JsonNode p : a.path("proposals")) {
            if ("valid".equals(p.path("check").path("status").asString())) {
                valid++;
            } else {
                invalid++;
            }
        }
        // 품질은 사람이 읽어 판단하도록 그대로 남긴다. 여기서 보는 것은 끝까지 도는지와 형식을 지킨 제안이 하나라도 나오는지다.
        System.out.println("LIVE-RESULT model=" + model + " status=" + a.path("status").asString() + " valid=" + valid + " invalid=" + invalid + " pullSeconds=" + pullSeconds
                + " proposeSeconds=" + a.path("durationMs").asLong() / 1000);
        System.out.println("LIVE-ANALYSIS " + a);
        assertEquals("done", a.path("status").asString(), "작은 모델의 답을 읽지 못했다: " + a.path("error"));
        assertEquals("local", a.path("engine").path("tool").asString());
        assertTrue(valid >= 1, "형식을 지킨 제안이 하나도 없다: " + a);
    }

}
