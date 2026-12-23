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

    HttpResponse<String> delete(String path, String origin) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + env.getProperty("local.server.port") + path)).DELETE();
        if (origin != null) {
            b.header("Origin", origin);
        }
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void 받지_못한_이유가_로그인으로_풀리는_것이면_그렇게_알린다() {
        ApiException anon = RepoImporter.explain("remote: Repository not found.\nfatal: repository 'https://github.com/a/b/' not found", false);
        assertEquals("IMPORT_AUTH", anon.code());
        assertTrue(anon.getMessage().contains("GitHub에 로그인하면"), anon.getMessage());
        assertFalse(anon.getMessage().contains("터미널"), "화면에서 할 수 있는 일을 말한다: " + anon.getMessage());
        ApiException in = RepoImporter.explain("fatal: could not read Username for 'https://github.com': terminal prompts disabled", true);
        assertEquals("IMPORT_AUTH", in.code());
        assertTrue(in.getMessage().contains("로그인한 GitHub 계정"), in.getMessage());
        assertEquals("IMPORT", RepoImporter.explain("fatal: unable to access 'https://github.com/a/b/': Could not resolve host: github.com", false).code());
        assertEquals("IMPORT", RepoImporter.explain("fatal: something else", false).code());
        assertEquals("IMPORT_AUTH", RepoImporter.explain("fatal: unable to access 'https://github.com/a/b/': The requested URL returned error: 403", false).code());
        assertEquals("IMPORT", RepoImporter.explain("fatal: unable to access 'https://github.com/a/app-403/': Could not resolve host: github.com", false).code());
    }

    @Test
    void 점검할_수_없는_저장소는_이유를_알리고_화면에서_지울_수_있다() throws Exception {
        // UPSTREAM의 build.gradle에는 Spring Boot가 없다.
        importer.remote = url -> UPSTREAM.toString();
        String self = "http://127.0.0.1:" + env.getProperty("local.server.port");
        HttpResponse<String> res = post("/api/projects/import", "{\"url\":\"https://github.com/acme/not-boot\"}", self);
        assertEquals(200, res.statusCode(), res.body());
        JsonNode why = JSON.readTree(res.body()).path("unsupported");
        assertEquals(1, why.size(), res.body());
        assertTrue(why.get(0).asString().contains("Spring Boot"), why.toString());
        Path repo = Path.of(JSON.readTree(res.body()).path("repoDir").asString());
        assertTrue(Files.isDirectory(repo.resolve(".git")));

        // 다른 사이트와 Origin 없는 요청(이 PC의 스크립트나 AI)은 지울 수 없다.
        assertEquals(403, delete("/api/projects/not-boot", "https://evil.example").statusCode());
        assertEquals(403, delete("/api/projects/not-boot", null).statusCode());
        assertTrue(registry.find("not-boot").isPresent());

        HttpResponse<String> gone = delete("/api/projects/not-boot", self);
        assertEquals(200, gone.statusCode(), gone.body());
        assertTrue(registry.find("not-boot").isEmpty());
        assertFalse(Files.exists(repo), "받아 둔 저장소 폴더도 지운다");
        assertFalse(Files.exists(TMP.resolve("projects/not-boot")));
        assertEquals(404, delete("/api/projects/not-boot", self).statusCode());
        // 지운 뒤 다시 받으면 처음처럼 받는다.
        HttpResponse<String> again = post("/api/projects/import", "{\"url\":\"https://github.com/acme/not-boot\"}", self);
        assertEquals(200, again.statusCode(), again.body());
        assertTrue(JSON.readTree(again.body()).path("created").asBoolean());
    }

    @Test
    void Spring_Boot_저장소는_지원하지_않는다고_하지_않고_빌드_파일이_없으면_그렇게_말한다() throws Exception {
        Path boot = TestRepos.orders(TMP.resolve("boot-upstream"));
        Files.writeString(boot.resolve("build.gradle"), "plugins {\n    id 'org.springframework.boot' version '4.0.0'\n}\n");
        Path pkg = Files.createDirectories(boot.resolve("src/main/java/api"));
        Files.copy(UPSTREAM.resolve("src/main/java/api/OrderController.java"), pkg.resolve("OrderController.java"));
        TestRepos.git(boot, "add", ".");
        TestRepos.git(boot, "commit", "-q", "-m", "boot");
        importer.remote = url -> boot.toString();
        Map<String, Object> ok = importer.importRepo("https://github.com/acme/boot-app");
        assertEquals(List.of(), ok.get("unsupported"), ok.toString());

        // 여러 모듈로 나뉜 프로젝트는 하위 모듈의 빌드 파일에 적혀 있어도 된다.
        Map<String, Object> reg = Map.of("adapter", "skeleton");
        Path multi = Files.createDirectories(TMP.resolve("multi/app"));
        Files.writeString(multi.resolveSibling("gradlew"), "#!/bin/sh\n");
        Files.writeString(multi.resolveSibling("settings.gradle.kts"), "include(\"app\")\n");
        Files.writeString(multi.resolve("build.gradle.kts"), "plugins { id(\"org.springframework.boot\") }\n");
        assertEquals(List.of(), RepoImporter.unsupported(multi.getParent(), reg));

        Path node = Files.createDirectories(TMP.resolve("node-app"));
        Files.writeString(node.resolve("package.json"), "{}\n");
        List<String> none = RepoImporter.unsupported(node, reg);
        assertEquals(1, none.size(), none.toString());
        assertTrue(none.get(0).contains("빌드 파일"), none.toString());

        // 프로젝트가 하위 폴더에 있어도 된다.
        Path nested = Files.createDirectories(TMP.resolve("guide-repo/complete"));
        Files.writeString(nested.resolve("pom.xml"), "<artifactId>spring-boot-starter-web</artifactId>\n");
        Files.writeString(Files.createDirectories(nested.resolveSibling("initial")).resolve("pom.xml"), "<project/>\n");
        assertEquals(List.of("complete", "initial"), RepoImporter.projectFolders(nested.getParent()));
        assertEquals(List.of(), RepoImporter.unsupported(nested.getParent(), reg), "하위 폴더는 양식에서 고르면 되므로 점검할 수 없는 저장소가 아니다");

        Path noWrapper = Files.createDirectories(TMP.resolve("no-wrapper"));
        Files.writeString(noWrapper.resolve("build.gradle"), "plugins { id 'org.springframework.boot' }\n");
        List<String> wrap = RepoImporter.unsupported(noWrapper, reg);
        assertEquals(1, wrap.size(), wrap.toString());
        assertTrue(wrap.get(0).contains("gradle wrapper"), wrap.toString());

        Path mvc = Files.createDirectories(TMP.resolve("mvc"));
        Files.writeString(mvc.resolve("pom.xml"), "<artifactId>spring-boot-starter-web</artifactId>\n");
        List<String> html = RepoImporter.unsupported(mvc, Map.of("adapter", "none", "htmlOnly", 4));
        assertEquals(1, html.size(), html.toString());
        assertTrue(html.get(0).contains("4개"), html.toString());
    }

    @Test
    void 직접_등록한_프로젝트와_예제는_화면에서_지우지_않는다() throws Exception {
        Path dir = Files.createDirectories(TMP.resolve("projects/by-hand"));
        Files.writeString(dir.resolve("project.json"), JSON.writeValueAsString(Map.of("id", "by-hand", "domain", "custom", "title", "직접 등록",
                "repo", UPSTREAM.toString())));
        String self = "http://127.0.0.1:" + env.getProperty("local.server.port");
        HttpResponse<String> res = delete("/api/projects/by-hand", self);
        assertEquals(400, res.statusCode(), res.body());
        assertEquals("IMPORT", JSON.readTree(res.body()).path("error").asString());
        assertTrue(Files.isDirectory(UPSTREAM.resolve(".git")), "사람의 저장소 폴더는 그대로다");
        assertTrue(Files.isRegularFile(dir.resolve("project.json")));
        assertEquals(400, delete("/api/projects/notice-lab", self).statusCode());
        // origin만 적어 넣은 등록도, 저장소가 서버의 받는 폴더 밖이면 지우지 않는다.
        Files.writeString(dir.resolve("project.json"), JSON.writeValueAsString(Map.of("id", "by-hand", "domain", "custom", "title", "직접 등록",
                "repo", UPSTREAM.toString(), "origin", "https://github.com/acme/by-hand")));
        assertEquals(400, delete("/api/projects/by-hand", self).statusCode());
        assertTrue(Files.isDirectory(UPSTREAM.resolve(".git")));
    }

    @Test
    void 예제_표시는_설정에_적은_저장소와_표시한_등록에만_붙는다() throws Exception {
        Path dir = Files.createDirectories(TMP.resolve("projects/demo-ex"));
        Files.writeString(dir.resolve("project.json"), JSON.writeValueAsString(Map.of("id", "demo-ex", "domain", "custom", "title", "예제",
                "repo", UPSTREAM.toString(), "example", true)));
        assertTrue(registry.find("demo-ex").orElseThrow().example());
        assertTrue(registry.find("notice-lab").orElseThrow().example());
    }

    @Test
    void 주소에_적힌_하위_폴더를_고르고_저장소의_규칙_파일은_초안으로_넣는다() throws Exception {
        Path up = Files.createDirectories(TMP.resolve("guide-upstream"));
        TestRepos.git(up, "init", "-q", "-b", "main");
        for (String d : List.of("complete", "initial")) {
            Files.writeString(Files.createDirectories(up.resolve(d)).resolve("pom.xml"), "<artifactId>spring-boot-starter-web</artifactId>\n");
            Path pkg = Files.createDirectories(up.resolve(d + "/src/main/java/api"));
            Files.copy(UPSTREAM.resolve("src/main/java/api/OrderController.java"), pkg.resolve("OrderController.java"));
        }
        Files.writeString(Files.createDirectories(up.resolve("mergeguard")).resolve("rules.json"),
                "[{\"requirement\":\"주문 금액은 음수가 될 수 없다\",\"rule\":{\"id\":\"PRICE\",\"title\":\"금액은 0 이상\",\"type\":\"each\",\"table\":\"orders\",\"subject\":[\"id\"],\"field\":\"price\",\"op\":\">=\",\"right\":0}}]");
        TestRepos.git(up, "add", ".");
        TestRepos.git(up, "commit", "-q", "-m", "guide");
        TestRepos.git(up, "branch", "feature/a");
        importer.remote = url -> up.toString();
        String self = "http://127.0.0.1:" + env.getProperty("local.server.port");

        // 폴더를 적지 않으면 두 앱의 주소를 섞지 않고 고르게 둔다
        Map<String, Object> plain = importer.importRepo("https://github.com/acme/guide");
        assertEquals("none", plain.get("adapter"), plain.toString());
        assertEquals(List.of("complete", "initial"), plain.get("projectDirs"));
        assertEquals(List.of(), plain.get("unsupported"));
        JsonNode scan = JSON.readTree(get("/api/projects/guide/adapter/scan").body());
        assertFalse(scan.path("rootBuild").asBoolean());
        assertEquals("[\"complete\",\"initial\"]", scan.path("projectDirs").toString());
        assertTrue(scan.path("projectDir").isNull());

        // 브라우저 주소의 폴더. 브랜치 이름에 /가 있어도, 폴더 안쪽까지 연 주소여도 된다
        Map<String, Object> chosen = importer.importRepo("https://github.com/acme/guide/tree/feature/a/complete/src/main?tab=readme");
        assertEquals("skeleton", chosen.get("adapter"), chosen.toString());
        ProjectRegistry.Project p = registry.find("guide").orElseThrow();
        assertEquals("complete", custom.adapter(p).value().projectDir());
        assertEquals("complete", JSON.readTree(get("/api/projects/guide/adapter/scan").body()).path("projectDir").asString());

        // 규칙 파일: 연결 파일을 마치기 전에는 넣지 않고, 화면에서 누른 것만 받는다
        JsonNode offer = JSON.readTree(get("/api/projects/guide").body()).path("repoRules");
        assertEquals("[\"주문 금액은 음수가 될 수 없다\"]", offer.path("fresh").toString(), offer.toString());
        assertTrue(post("/api/projects/guide/rules/from-repo", "{}", self).body().contains("ADAPTER_NOT_READY"));
        assertEquals(200, post("/api/projects/guide/adapter", "{\"adapter\":" + ADAPTER + "}", self).statusCode());
        assertEquals(403, post("/api/projects/guide/rules/from-repo", "{}", null).statusCode());
        HttpResponse<String> added = post("/api/projects/guide/rules/from-repo", "{}", self);
        assertEquals(200, added.statusCode(), added.body());
        JsonNode rule = JSON.readTree(added.body()).path("rules").path("rules").get(0);
        assertEquals("pending", rule.path("decision").path("status").asString(), "승인은 사람이 따로 한다");
        assertEquals(0, JSON.readTree(added.body()).path("refused").size());
        assertEquals(0, JSON.readTree(get("/api/projects/guide").body()).path("repoRules").path("fresh").size());
    }

    @Test
    void 다시_불러와도_승인_전의_AI_초안은_초안으로_남는다() throws Exception {
        importer.remote = url -> UPSTREAM.toString();
        importer.importRepo("https://github.com/acme/again");
        ProjectRegistry.Project p = registry.find("again").orElseThrow();
        custom.proposeAdapter(p, JSON.readTree(ADAPTER), JSON.readTree("{\"tool\":\"t\"}"), null);
        importer.importRepo("https://github.com/acme/again");
        assertEquals("ai-draft", custom.adapterState(p).get("source"));
    }
}
