package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Git 없이 켠 서버: 화면과 설정은 그대로 열리고, 저장소를 읽는 요청만 GIT_MISSING으로 거절한다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GitCheckTest {
    static final Path TMP;

    static {
        try {
            TMP = Files.createTempDirectory("mg-nogit-test");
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

    final HttpClient http = HttpClient.newHttpClient();
    final JsonMapper json = JsonMapper.builder().build();

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path)).header("Origin", base());
        if (body != null) {
            b.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @BeforeEach
    void noGit() {
        GitCheck.set(false);
    }

    @AfterEach
    void reset() {
        GitCheck.set(null);
    }

    @Test
    void 명령이_Git이_없다고_알리면_불러_보지_않고_없다고_본다() {
        assertFalse(GitCheck.probe("1", "git"));
        assertFalse(GitCheck.probe(null, TMP.resolve("no-such-git").toString()));
    }

    @Test
    void 화면과_설정은_열리고_Git이_없다고_알린다() throws Exception {
        HttpResponse<String> sys = send("GET", "/api/system", null);
        assertEquals(200, sys.statusCode(), sys.body());
        assertFalse(json.readTree(sys.body()).path("git").asBoolean(true), sys.body());
        assertEquals(200, send("GET", "/api/projects", null).statusCode());
        assertEquals(200, send("GET", "/api/ai", null).statusCode());
    }

    @Test
    void 불러오기와_점검은_같은_안내로_거절한다() throws Exception {
        for (String[] req : new String[][] {
                {"/api/projects/import", "{\"url\":\"https://github.com/mergeguard-dev/MergeGuard\"}"},
                {"/api/runs", "{}"},
                {"/api/analyses", "{\"projectId\":\"x\",\"a\":\"a\",\"b\":\"b\"}"}}) {
            HttpResponse<String> r = send("POST", req[0], req[1]);
            assertEquals(409, r.statusCode(), req[0] + " " + r.body());
            JsonNode e = json.readTree(r.body());
            assertEquals(GitCheck.CODE, e.path("error").asString(), req[0] + " " + r.body());
            assertTrue(e.path("message").asString().contains("Git이 필요합니다"), r.body());
        }
    }

    @Test
    void Git이_있으면_있다고_알린다() throws Exception {
        GitCheck.set(true);
        assertTrue(json.readTree(send("GET", "/api/system", null).body()).path("git").asBoolean(false));
    }
}
