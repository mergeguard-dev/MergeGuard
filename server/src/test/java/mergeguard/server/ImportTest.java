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
        assertTrue(adapterCheck.path("message").asString().contains("뼈대 그대로"), adapterCheck.toString());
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

    @Test
    void GitHub_주소가_아니면_받지_않는다() {
        importer.remote = url -> {
            throw new AssertionError("받으러 가면 안 된다: " + url);
        };
        for (String bad : List.of("", "http://github.com/a/b", "https://github.com/a", "https://github.com/a/b/tree/main", "https://evil.example/a/b",
                "https://github.com/a/b;rm", "git@github.com:a/b.git", "file:///etc", "https://github.com/a/..", "https://user:pw@github.com/a/b",
                "https://github.com/a/b --upload-pack=x", "/Users/someone/repo")) {
            ApiException e = assertThrows(ApiException.class, () -> importer.importRepo(bad), bad);
            assertEquals("IMPORT_URL", e.code(), bad);
        }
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
