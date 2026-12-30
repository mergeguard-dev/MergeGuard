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
 * 진짜 Ollama와 진짜 작은 모델로 처음부터 끝까지 해 본다: 모델 받기, 연결, 연결 시험, 시험 상황 제안,
 * 위반 원인 묻기, 문장으로 쓰는 규칙 초안, 수정안 받기.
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
    @Autowired
    FakeRunner fake;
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
        System.out.println("LIVE-RESULT model=" + model + " status=" + a.path("status").asString() + " valid=" + valid + " invalid=" + invalid);
        System.out.println("LIVE-ANALYSIS " + a);
        assertEquals("done", a.path("status").asString(), "작은 모델의 답을 읽지 못했다: " + a.path("error"));
        assertEquals("local", a.path("engine").path("tool").asString());
        assertTrue(valid >= 1, "형식을 지킨 제안이 하나도 없다: " + a);

        // 4. 문장으로 적은 요구사항을 규칙 초안으로 옮기게 한다. 작은 모델이 형식을 못 맞추면 서버가 넣지 않고 AI_FAILED로 답한다.
        //    여기서 보는 것은 끝까지 도는지와, 넣었다면 승인 대기로 들어가는지다. 품질은 기록만 한다.
        HttpResponse<String> drafted = post("/api/projects/" + project + "/rules/from-sentence", "{\"requirement\":\"결제 금액은 음수가 되면 안 된다\"}");
        JsonNode d = JSON.readTree(drafted.body());
        System.out.println("LIVE-RESULT rule-draft http=" + drafted.statusCode() + " drafted=" + d.path("drafted").path("id").asString("-") + " error=" + d.path("error").asString("-"));
        System.out.println("LIVE-RULE " + drafted.body());
        assertTrue(drafted.statusCode() == 200 || "AI_FAILED".equals(d.path("error").asString()), drafted.body());
        if (drafted.statusCode() == 200 && d.path("drafted").isObject()) {
            String ruleId = d.path("drafted").path("id").asString();
            for (JsonNode rule : d.path("rules").path("rules")) {
                if (ruleId.equals(rule.path("id").asString())) {
                    assertEquals("pending", rule.path("decision").path("status").asString(), "AI는 승인하지 못한다");
                    assertEquals("local", rule.path("draftedBy").path("tool").asString());
                }
            }
        }

        // 5. 위반이 난 점검의 원인을 묻는다. 규칙은 사람이 쓴 것을 승인해 쓰고, 실행기는 가짜라 위반 기록은 정해져 있다.
        String rule = "{\"id\":\"LIVE_PAYABLE_NOT_NEGATIVE\",\"title\":\"결제 금액은 0 이상\",\"type\":\"each\",\"table\":\"orders\",\"subject\":[\"id\"],\"field\":\"payable\",\"op\":\">=\",\"right\":0}";
        call("POST", "/api/projects/" + project + "/rules", "{\"requirement\":\"결제 금액은 0 이상\",\"rule\":" + rule + "}");
        call("POST", "/api/projects/" + project + "/rules/LIVE_PAYABLE_NOT_NEGATIVE/decision", "{\"decision\":\"adopted\"}");
        fake.recordVersions = java.util.Map.of("A", head(repo, "feature/coupon"), "B", head(repo, "feature/point"));
        String input = "{\"caseId\":\"live-1\",\"domain\":\"custom\",\"values\":{\"orders\":[{\"id\":\"O1\",\"price\":10000,\"coupon\":7000,\"points\":4000}]}}";
        String run = call("POST", "/api/runs", "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"input\":" + input + "}").path("runId").asString();
        JsonNode ran = call("GET", "/api/runs/" + run, null);
        until = System.currentTimeMillis() + 60_000;
        while (System.currentTimeMillis() < until && !"done".equals(ran.path("status").asString())) {
            Thread.sleep(200);
            ran = call("GET", "/api/runs/" + run, null);
        }
        assertEquals("done", ran.path("status").asString());
        assertTrue(ran.path("violations").size() > 0, "가짜 실행기의 기록에는 위반이 있어야 한다: " + ran);
        HttpResponse<String> explained = post("/api/runs/" + run + "/ai/explain", "{}");
        JsonNode x = JSON.readTree(explained.body());
        int verified = 0;
        int unverified = 0;
        String check = "-";
        if (explained.statusCode() == 200) {
            JsonNode p = x.path("proposals").get(x.path("proposals").size() - 1);
            assertEquals("explanation", p.path("type").asString(), explained.body());
            assertEquals("pending", p.path("decision").path("status").asString(), "받아들일지는 사람이 정한다");
            assertEquals("local", p.path("engine").path("tool").asString());
            check = p.path("check").path("status").asString();
            for (JsonNode e : p.path("explanation").path("evidence")) {
                if (e.path("verified").asBoolean()) {
                    verified++;
                } else {
                    unverified++;
                }
            }
        }
        System.out.println("LIVE-RESULT explain http=" + explained.statusCode() + " check=" + check + " evidenceVerified=" + verified + " evidenceNotVerified=" + unverified + " error=" + x.path("error").asString("-"));
        System.out.println("LIVE-EXPLAIN " + explained.body());
        assertTrue(explained.statusCode() == 200 || "AI_FAILED".equals(x.path("error").asString()), explained.body());

        // 6. 같은 위반의 수정안을 받는다. 작은 모델이 병합본에 적용할 수 있는 답을 못 내면 AI_FAILED이고, 그것도 기록만 한다.
        //    받았다면 제안으로만 붙고 저장소에는 아무것도 생기지 않아야 한다.
        HttpResponse<String> fixed = post("/api/runs/" + run + "/ai/fix", "{}");
        JsonNode fx = JSON.readTree(fixed.body());
        String fixCheck = "-";
        if (fixed.statusCode() == 200) {
            JsonNode p = fx.path("proposals").get(fx.path("proposals").size() - 1);
            assertEquals("fix", p.path("type").asString(), fixed.body());
            assertEquals("pending", p.path("decision").path("status").asString(), "채택할지는 사람이 정한다");
            assertEquals("local", p.path("engine").path("tool").asString());
            assertTrue(!p.path("fix").path("branchCreated").asBoolean(), "채택 전에는 브랜치를 만들지 않는다");
            fixCheck = p.path("check").path("status").asString() + " files=" + p.path("fix").path("files");
        }
        System.out.println("LIVE-RESULT fix http=" + fixed.statusCode() + " check=" + fixCheck + " error=" + fx.path("error").asString("-"));
        System.out.println("LIVE-FIX " + fixed.body());
        assertTrue(fixed.statusCode() == 200 || "AI_FAILED".equals(fx.path("error").asString()), fixed.body());

        JsonNode after = call("GET", "/api/runs/" + run, null);
        assertEquals(ran.path("outcome"), after.path("outcome"), "판정은 실행 결과 그대로");
        assertEquals(ran.path("violations"), after.path("violations"));
    }

    /** 실패해도 답을 그대로 돌려주는 화면 요청 */
    HttpResponse<String> post(String path, String body) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json").header("Origin", base())
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    static String head(Path repo, String branch) throws Exception {
        Process p = new ProcessBuilder("git", "rev-parse", "refs/heads/" + branch).directory(repo.toFile()).start();
        return new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
    }

}
