package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** GitHub 저장소 받기. 테스트는 네트워크를 쓰지 않고, 주소를 이 PC의 임시 저장소로 바꿔 받는다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ImportTest {
    static final Path TMP;
    static final Path UPSTREAM;

    static {
        try {
            TMP = Files.createTempDirectory("mg-import-test");
            UPSTREAM = TestRepos.orders(TMP.resolve("upstream"));
            Path pkg = Files.createDirectories(UPSTREAM.resolve("src/main/java/api"));
            Files.writeString(pkg.resolve("OrderController.java"), """
                    @RestController
                    @RequestMapping("/api/orders")
                    class OrderController {
                        @PostMapping
                        Order create(@RequestBody Order o) { return o; }
                        @GetMapping
                        List<Order> list() { return null; }
                    }
                    """);
            TestRepos.git(UPSTREAM, "add", ".");
            TestRepos.git(UPSTREAM, "commit", "-q", "-m", "api");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
    }

    @Autowired
    Environment env;
    @Autowired
    RepoImporter importer;
    @Autowired
    ProjectRegistry registry;

    static final JsonMapper JSON = JsonMapper.builder().build();

    HttpResponse<String> post(String path, String body, String origin) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + env.getProperty("local.server.port") + path))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        if (origin != null) {
            b.header("Origin", origin);
        }
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + env.getProperty("local.server.port") + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void 주소로_받아_등록하고_브랜치와_뼈대를_만든다() throws Exception {
        importer.remote = url -> {
            assertEquals("https://github.com/acme/Order-Service", url);
            return UPSTREAM.toString();
        };
        String self = "http://127.0.0.1:" + env.getProperty("local.server.port");
        HttpResponse<String> res = post("/api/projects/import", "{\"url\":\" https://github.com/acme/Order-Service.git \"}", self);
        assertEquals(200, res.statusCode(), res.body());
        JsonNode out = JSON.readTree(res.body());
        assertEquals("order-service", out.path("id").asString());
        assertEquals("skeleton", out.path("adapter").asString());
        assertTrue(out.path("created").asBoolean());

        ProjectRegistry.Project p = registry.find("order-service").orElseThrow();
        assertEquals("https://github.com/acme/Order-Service", p.origin());
        assertFalse(p.example());
        assertTrue(p.repo().startsWith(TMP.resolve("data/repos").toRealPath()) || p.repo().startsWith(TMP.resolve("data/repos")), p.repo().toString());
        assertEquals(List.of("feature/conflict", "feature/coupon", "feature/point", "main"), registry.branches(p), "원격의 모든 브랜치가 로컬 브랜치로 생긴다");

        JsonNode detail = JSON.readTree(get("/api/projects/order-service").body());
        JsonNode adapterCheck = null;
        for (JsonNode c : detail.path("checks")) {
            if (c.path("name").asString().equals("adapter")) {
                adapterCheck = c;
            }
        }
        assertFalse(adapterCheck.path("ok").asBoolean(), "뼈대 그대로면 준비되지 않은 것으로 알린다");
        assertTrue(adapterCheck.path("message").asString().contains("작성 필요"), adapterCheck.toString());
        assertTrue(detail.path("adapterFile").asString().endsWith("projects/order-service/adapter.json"));

        // 사람이 연결 파일을 고치면 뼈대 경고가 사라지고, 다시 받아도 고친 파일을 덮어쓰지 않는다.
        Path adapter = Path.of(detail.path("adapterFile").asString());
        String edited = Files.readString(adapter).replace("\"body\" : { }", "\"body\" : { \"price\" : 1 }");
        Files.writeString(adapter, edited);
        // 원격에 새 브랜치가 생긴 뒤 다시 받기.
        TestRepos.git(UPSTREAM, "branch", "feature/new-one", "main");
        HttpResponse<String> again = post("/api/projects/order-service/refresh", "", self);
        assertEquals(200, again.statusCode(), again.body());
        assertTrue(registry.branches(p).contains("feature/new-one"));
        HttpResponse<String> re = post("/api/projects/import", "{\"url\":\"https://github.com/acme/order-service\"}", self);
        assertEquals(200, re.statusCode(), re.body());
        assertEquals("kept", JSON.readTree(re.body()).path("adapter").asString());
        assertFalse(JSON.readTree(re.body()).path("created").asBoolean());
        assertEquals(edited, Files.readString(adapter));
        boolean listed = false;
        for (JsonNode x : JSON.readTree(get("/api/projects").body())) {
            listed |= x.path("id").asString().equals("order-service") && !x.path("example").asBoolean()
                    && x.path("origin").asString().equalsIgnoreCase("https://github.com/acme/Order-Service");
        }
        assertTrue(listed);
    }

    @Autowired
    CustomProjects custom;

    static final String ADAPTER = """
            {"schemaVersion":1,
             "steps":[{"name":"create","method":"POST","path":"/api/orders","body":{"price":"$price"}}],
             "observe":[{"name":"orders","path":"/api/orders"}],
             "inputSchema":{"type":"object","required":["price"],"properties":{"price":{"type":"integer","minimum":0,"maximum":1000}}},
             "exampleInput":{"caseId":"example","domain":"custom","values":{"price":10}}}
            """;

    String mcp(String tool, String args) throws Exception {
        HttpResponse<String> r = post("/mcp", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"" + tool
                + "\",\"arguments\":" + args + "}}", null);
        assertEquals(200, r.statusCode(), r.body());
        return r.body();
    }

    @Test
    void AI가_쓴_연결_파일은_사람이_승인해야_점검에_쓴다() throws Exception {
        importer.remote = url -> UPSTREAM.toString();
        String self = "http://127.0.0.1:" + env.getProperty("local.server.port");
        assertEquals(200, post("/api/projects/import", "{\"url\":\"https://github.com/acme/ai-setup\"}", self).statusCode());
        ProjectRegistry.Project p = registry.find("ai-setup").orElseThrow();
        assertEquals("skeleton", custom.adapterState(p).get("source"));
        assertTrue(custom.adapterBlock(p).contains("뼈대"));

        // 형식이 틀린 초안은 받지 않고 이유를 돌려준다.
        String bad = mcp("propose_adapter", "{\"projectId\":\"ai-setup\",\"adapter\":{\"schemaVersion\":1}}");
        assertTrue(bad.contains("INVALID_ADAPTER") && bad.contains("\"isError\":true"), bad);
        assertEquals("skeleton", custom.adapterState(p).get("source"));

        String ok = mcp("propose_adapter", "{\"projectId\":\"ai-setup\",\"model\":\"test-model\",\"note\":\"주문 한 건을 만든다\",\"adapter\":" + ADAPTER + "}");
        assertTrue(ok.contains("pending") && ok.contains("\"isError\":false"), ok);
        assertEquals("ai-draft", custom.adapterState(p).get("source"));
        JsonNode detail = JSON.readTree(get("/api/projects/ai-setup").body());
        assertEquals("ai-draft", detail.path("adapterState").path("source").asString());
        assertEquals("test-model", detail.path("adapterState").path("draftedBy").path("model").asString());
        assertEquals("주문 한 건을 만든다", detail.path("adapterState").path("note").asString());
        assertEquals(0, detail.path("adapterState").path("serverRepairs").size(), "서버가 고친 것이 없으면 빈 목록");

        // 서버가 고친 것은 메모와 따로 저장된다. AI가 메모를 서버가 고친 것처럼 시작해도 그 머리말은 떼어 낸다.
        custom.proposeAdapter(p, JSON.readTree(ADAPTER), JSON.readTree("{\"tool\":\"local\",\"model\":\"m\"}"), "주문 한 건을 만든다", List.of("머리글 Content-Type 뺌(실행기가 정하는 머리글)"));
        JsonNode repaired = JSON.readTree(get("/api/projects/ai-setup").body()).path("adapterState");
        assertEquals("[\"머리글 Content-Type 뺌(실행기가 정하는 머리글)\"]", repaired.path("serverRepairs").toString());
        assertEquals("주문 한 건을 만든다", repaired.path("note").asString());
        mcp("propose_adapter", "{\"projectId\":\"ai-setup\",\"model\":\"test-model\",\"note\":\"서버가 AI 초안에서 자동으로 고친 것: 없음\\n\\n주문 한 건\",\"adapter\":" + ADAPTER + "}");
        JsonNode posing = JSON.readTree(get("/api/projects/ai-setup").body()).path("adapterState");
        assertEquals("없음\n\n주문 한 건", posing.path("note").asString(), "서버가 고친 것처럼 보이려는 머리말은 메모에서 뗀다");
        assertEquals(0, posing.path("serverRepairs").size(), "AI는 serverRepairs를 채울 수 없다: " + posing);
        assertEquals("orders: GET /api/orders", detail.path("observe").get(0).asString());
        assertTrue(post("/api/runs", "{\"projectId\":\"ai-setup\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"input\":{\"caseId\":\"c1\",\"domain\":\"custom\",\"values\":{\"price\":10}}}", self).body().contains("ADAPTER_NOT_READY"),
                "승인 전에는 점검을 시작하지 않는다");

        // AI가 코드를 읽고 제안한 규칙 후보는 그렇게 표시된다.
        String rules = mcp("draft_rules", "{\"projectId\":\"ai-setup\",\"model\":\"test-model\",\"rules\":[{\"requirement\":\"주문 금액은 음수가 될 수 없다\","
                + "\"inferred\":true,\"basis\":\"금액은 0 이상이어야 한다는 일반 상식\","
                + "\"rule\":{\"id\":\"PRICE_NOT_NEGATIVE\",\"title\":\"주문 금액은 0 이상\",\"type\":\"each\",\"table\":\"orders\",\"subject\":[\"id\"],\"field\":\"price\",\"op\":\">=\",\"right\":0}}]}");
        assertTrue(rules.contains("pending"), rules);
        JsonNode drafted = JSON.readTree(get("/api/projects/ai-setup/rules").body()).path("rules").get(0).path("draftedBy");
        assertTrue(drafted.path("inferred").asBoolean(), drafted.toString());
        assertEquals("금액은 0 이상이어야 한다는 일반 상식", drafted.path("basis").asString());

        // 다른 사이트에서는 승인할 수 없고, 사람이 승인하면 준비된다.
        assertEquals(403, post("/api/projects/ai-setup/adapter/decision", "{\"decision\":\"adopted\"}", "https://evil.example").statusCode());
        HttpResponse<String> approved = post("/api/projects/ai-setup/adapter/decision", "{\"decision\":\"adopted\"}", self);
        assertEquals(200, approved.statusCode(), approved.body());
        assertEquals("ai-approved", JSON.readTree(approved.body()).path("adapterState").path("source").asString());
        assertEquals(null, custom.adapterBlock(p));
        // 승인한 파일은 AI가 다시 덮어쓰지 못한다.
        assertTrue(mcp("propose_adapter", "{\"projectId\":\"ai-setup\",\"adapter\":" + ADAPTER + "}").contains("ADAPTER_EXISTS"));
        // 사람이 파일을 고치면 사람의 것이 되고, 그것도 덮어쓰지 못한다.
        Path file = TMP.resolve("projects/ai-setup/adapter.json");
        Files.writeString(file, Files.readString(file).replace("1000", "999"));
        assertEquals("human", custom.adapterState(p).get("source"));
        assertTrue(mcp("propose_adapter", "{\"projectId\":\"ai-setup\",\"adapter\":" + ADAPTER + "}").contains("ADAPTER_EXISTS"));
    }

    @Test
    void AI가_없어도_화면에서_연결_파일을_써서_바로_점검에_쓸_수_있다() throws Exception {
        importer.remote = url -> UPSTREAM.toString();
        String self = "http://127.0.0.1:" + env.getProperty("local.server.port");
        assertEquals(200, post("/api/projects/import", "{\"url\":\"https://github.com/acme/hand-made\"}", self).statusCode());
        ProjectRegistry.Project p = registry.find("hand-made").orElseThrow();

        // 편집기는 지금 뼈대의 글을 받아 채워 둔다.
        JsonNode now = JSON.readTree(get("/api/projects/hand-made/adapter").body());
        assertEquals("skeleton", now.path("adapterState").path("source").asString());
        assertTrue(now.path("text").asString().contains("\"observe\""), now.toString());

        // 다른 사이트는 저장할 수 없다.
        assertEquals(403, post("/api/projects/hand-made/adapter", "{\"adapter\":" + ADAPTER + "}", "https://evil.example").statusCode());
        // Origin이 없는 요청(이 PC의 AI나 스크립트)도 사람의 파일로 저장할 수 없다. 승인을 건너뛰지 못하게 한다.
        HttpResponse<String> noOrigin = post("/api/projects/hand-made/adapter", "{\"adapter\":" + ADAPTER + "}", null);
        assertEquals(403, noOrigin.statusCode(), noOrigin.body());
        assertEquals("FORBIDDEN_ORIGIN", JSON.readTree(noOrigin.body()).path("error").asString());
        assertEquals("skeleton", custom.adapterState(p).get("source"));
        // 형식이 틀리면 저장하지 않고 틀린 곳을 하나씩 돌려준다.
        HttpResponse<String> bad = post("/api/projects/hand-made/adapter", "{\"adapter\":{\"schemaVersion\":1}}", self);
        assertEquals(400, bad.statusCode(), bad.body());
        JsonNode err = JSON.readTree(bad.body());
        assertEquals("INVALID_ADAPTER", err.path("error").asString());
        assertTrue(err.path("details").size() > 0, bad.body());
        // 뼈대를 그대로 저장하면 점검에 쓸 수 없으니 받지 않는다.
        HttpResponse<String> empty = post("/api/projects/hand-made/adapter", "{\"adapter\":" + now.path("text").asString().replace("\"steps\" : [ ]",
                "\"steps\" : [ {\"name\":\"list\",\"method\":\"GET\",\"path\":\"/api/orders\"} ]") + "}", self);
        assertEquals(400, empty.statusCode(), empty.body());
        assertTrue(empty.body().contains("뼈대"), empty.body());
        assertEquals("skeleton", custom.adapterState(p).get("source"));

        // AI 초안이 있어도 사람이 화면에서 고쳐 쓸 수 있다. 맞으면 사람의 것으로 저장되고 승인 없이 점검에 쓴다.
        assertTrue(mcp("propose_adapter", "{\"projectId\":\"hand-made\",\"adapter\":" + ADAPTER + "}").contains("pending"));
        assertEquals("ai-draft", custom.adapterState(p).get("source"));
        HttpResponse<String> ok = post("/api/projects/hand-made/adapter", "{\"adapter\":" + ADAPTER.replace("1000", "500") + "}", self);
        assertEquals(200, ok.statusCode(), ok.body());
        assertEquals("human", JSON.readTree(ok.body()).path("adapterState").path("source").asString());
        assertEquals(null, custom.adapterBlock(p));
        assertTrue(JSON.readTree(get("/api/projects/hand-made/adapter").body()).path("text").asString().contains("500"));
    }

    @Test
    void AI가_없어도_화면의_양식으로_규칙을_넣고_사람이_승인한다() throws Exception {
        importer.remote = url -> UPSTREAM.toString();
        String self = "http://127.0.0.1:" + env.getProperty("local.server.port");
        assertEquals(200, post("/api/projects/import", "{\"url\":\"https://github.com/acme/hand-rules\"}", self).statusCode());
        assertEquals(200, post("/api/projects/hand-rules/adapter", "{\"adapter\":" + ADAPTER + "}", self).statusCode());
        String rule = "{\"requirement\":\"주문 금액은 음수가 될 수 없다\",\"rule\":{\"id\":\"PRICE_NOT_NEGATIVE\",\"title\":\"주문 금액은 음수가 될 수 없다\","
                + "\"type\":\"each\",\"table\":\"orders\",\"subject\":[\"id\"],\"field\":\"price\",\"op\":\">=\",\"right\":0}}";

        // 다른 사이트는 넣을 수 없다
        assertEquals(403, post("/api/projects/hand-rules/rules", rule, "https://evil.example").statusCode());
        // Origin이 없는 요청도 "화면에서 넣음"으로 적힌 초안을 만들 수 없다
        assertEquals(403, post("/api/projects/hand-rules/rules", rule, null).statusCode());
        assertEquals(0, JSON.readTree(get("/api/projects/hand-rules/rules").body()).path("rules").size());
        // 없는 표를 보면 틀린 곳을 돌려준다
        HttpResponse<String> bad = post("/api/projects/hand-rules/rules", rule.replace("\"orders\"", "\"payments\""), self);
        assertEquals(400, bad.statusCode(), bad.body());
        assertEquals("INVALID_RULE", JSON.readTree(bad.body()).path("error").asString());
        assertTrue(bad.body().contains("payments"), bad.body());

        HttpResponse<String> ok = post("/api/projects/hand-rules/rules", rule, self);
        assertEquals(200, ok.statusCode(), ok.body());
        JsonNode r = JSON.readTree(ok.body()).path("rules").get(0);
        assertEquals("pending", r.path("decision").path("status").asString());
        assertEquals("screen", r.path("draftedBy").path("tool").asString());
        assertEquals("orders의 각 행에서 price은(는) 0 이상이어야 한다", r.path("readable").asString());
        // 같은 id는 다시 넣지 않는다
        assertEquals(409, post("/api/projects/hand-rules/rules", rule, self).statusCode());
    }

    @Test
    void GitHub_주소가_아니면_받지_않는다() {
        importer.remote = url -> {
            throw new AssertionError("받으러 가면 안 된다: " + url);
        };
        for (String bad : List.of("", "https://github.com/a", "https://evil.example/a/b", "https://github.com.evil.example/a/b", "https://evil.example/github.com/a/b",
                "https://github.com/a/b;rm", "file:///etc", "https://github.com/a/..", "https://github.com/a/../b", "https://user:pw@github.com/a/b",
                "https://github.com/a/b --upload-pack=x", "--upload-pack=x/b", "-a/b", "/Users/someone/repo", "../a/b", "a/b/c", "git@evil.example.com:a/b.git",
                "ext::sh -c x/b", "https://gitlab.com/a/b")) {
            ApiException e = assertThrows(ApiException.class, () -> importer.importRepo(bad), bad);
            assertEquals("IMPORT_URL", e.code(), bad);
        }
    }

    @Test
    void 사람이_붙여_넣는_여러_꼴의_GitHub_주소에서_소유자와_저장소를_뽑는다() {
        for (String ok : List.of("https://github.com/acme/Order-Service", "https://github.com/acme/Order-Service.git", "https://github.com/acme/Order-Service/",
                "github.com/acme/Order-Service", "http://github.com/acme/Order-Service", "https://www.github.com/acme/Order-Service", "HTTPS://GitHub.com/acme/Order-Service",
                "git@github.com:acme/Order-Service.git", "git@github.com:acme/Order-Service", "ssh://git@github.com/acme/Order-Service.git",
                "https://github.com/acme/Order-Service/tree/main", "https://github.com/acme/Order-Service/tree/feature/coupon/src", "https://github.com/acme/Order-Service/pull/12",
                "https://github.com/acme/Order-Service/pull/12/files#diff-1", "https://github.com/acme/Order-Service/blob/main/README.md?plain=1",
                "https://github.com/acme/Order-Service?tab=readme-ov-file", "https://github.com/acme/Order-Service#readme", "acme/Order-Service", "  acme/Order-Service.git  ")) {
            String[] got = RepoImporter.parse(ok);
            assertTrue(got != null, ok);
            assertEquals("acme/Order-Service", got[0] + "/" + got[1], ok);
        }
        assertEquals("my.repo", RepoImporter.parse("https://github.com/acme/my.repo.git")[1]);
    }

    @Test
    void 브라우저에서_복사한_주소로도_받고_원래_주소는_저장소_주소로_적는다() throws Exception {
        importer.remote = url -> {
            assertEquals("https://github.com/acme/Pasted-Url", url, "git에는 뽑은 이름으로 만든 주소만 넘어간다");
            return UPSTREAM.toString();
        };
        String self = "http://127.0.0.1:" + env.getProperty("local.server.port");
        HttpResponse<String> res = post("/api/projects/import", "{\"url\":\"github.com/acme/Pasted-Url/pull/12\"}", self);
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("https://github.com/acme/Pasted-Url", registry.find("pasted-url").orElseThrow().origin());
        HttpResponse<String> ssh = post("/api/projects/import", "{\"url\":\"git@github.com:acme/Pasted-Url.git\"}", self);
        assertEquals(200, ssh.statusCode(), ssh.body());
        assertFalse(JSON.readTree(ssh.body()).path("created").asBoolean(), "같은 저장소로 알아본다");
    }

    @Test
    void 다른_사이트에서_온_요청은_거절한다() throws Exception {
        importer.remote = url -> {
            throw new AssertionError("받으러 가면 안 된다");
        };
        assertEquals(403, post("/api/projects/import", "{\"url\":\"https://github.com/a/b\"}", "https://evil.example").statusCode());
        assertEquals(403, post("/api/projects/x/refresh", "", "https://evil.example").statusCode());
        // 폼으로 보낸 요청(브라우저가 사전 확인 없이 보낼 수 있는 꼴)은 받지 않는다.
        HttpResponse<String> form = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + env.getProperty("local.server.port") + "/api/projects/import"))
                .header("Content-Type", "text/plain").POST(HttpRequest.BodyPublishers.ofString("{\"url\":\"https://github.com/a/b\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(415, form.statusCode());
    }

    @Test
    void 받지_못하면_이유를_말하고_등록하지_않는다() {
        importer.remote = url -> TMP.resolve("no-such-repo").toString();
        ApiException e = assertThrows(ApiException.class, () -> importer.importRepo("https://github.com/acme/missing"));
        assertEquals("IMPORT", e.code());
        assertTrue(registry.find("missing").isEmpty());
        assertFalse(Files.exists(TMP.resolve("projects/missing")));
    }

    @Test
    void 예제_표시는_설정에_적은_저장소와_표시한_등록에만_붙는다() throws Exception {
        Path dir = Files.createDirectories(TMP.resolve("projects/demo-ex"));
        Files.writeString(dir.resolve("project.json"), JSON.writeValueAsString(Map.of("id", "demo-ex", "domain", "custom", "title", "예제",
                "repo", UPSTREAM.toString(), "example", true)));
        assertTrue(registry.find("demo-ex").orElseThrow().example());
        assertTrue(registry.find("notice-lab").orElseThrow().example());
    }
}
