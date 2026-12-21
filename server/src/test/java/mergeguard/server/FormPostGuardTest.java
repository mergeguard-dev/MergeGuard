package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** 다른 사이트의 폼이나 스크립트가 실행, 결정을 시키지 못하고, 터미널과 플러그인은 그대로 되는지. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class FormPostGuardTest {
    static final Path TMP;

    static {
        try {
            TMP = Files.createTempDirectory("mg-guard-test");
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

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    HttpResponse<String> send(String method, String path, String body, String type, String origin) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(base() + path));
        if (type != null) {
            b.header("Content-Type", type);
        }
        if (origin != null) {
            b.header("Origin", origin);
        }
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    static final String RUN = "{\"projectId\":\"none\",\"a\":\"a\",\"b\":\"b\",\"input\":{}}";

    @Test
    void 폼이_보낼_수_있는_형식의_본문은_받지_않는다() throws Exception {
        for (String type : new String[] { "application/x-www-form-urlencoded", "text/plain", "multipart/form-data; boundary=x" }) {
            for (String path : new String[] { "/api/runs", "/api/analyses", "/api/analyses/A1/proposals/P1/decision", "/api/analyses/A1/proposals/P1/run",
                    "/api/projects/p/rules/r/decision", "/api/projects/p/adapter/decision", "/api/projects/import", "/mcp" }) {
                HttpResponse<String> r = send("POST", path, RUN, type, null);
                assertEquals(415, r.statusCode(), type + " " + path + " " + r.body());
                assertTrue(r.body().contains("JSON_REQUIRED"), r.body());
            }
        }
        // 형식을 적지 않은 본문도 받지 않는다.
        assertEquals(415, send("POST", "/api/runs", RUN, null, null).statusCode());
        // 본문 없이 형식만 폼으로 적은 요청도 받지 않는다.
        assertEquals(415, send("POST", "/api/runs/R1/replay", null, "text/plain", null).statusCode());
    }

    @Test
    void 다른_사이트에서_온_요청은_JSON이어도_받지_않는다() throws Exception {
        for (String path : new String[] { "/api/runs", "/api/analyses", "/api/analyses/A1/proposals/P1/decision", "/mcp" }) {
            HttpResponse<String> r = send("POST", path, RUN, "application/json", "https://evil.example");
            assertEquals(403, r.statusCode(), path + " " + r.body());
            assertTrue(r.body().contains("FORBIDDEN_ORIGIN"), r.body());
        }
        assertEquals(403, send("POST", "/api/runs/R1/replay", null, null, "https://evil.example").statusCode());
        assertEquals(403, send("POST", "/api/runs/R1/replay", null, null, "null").statusCode(), "sandbox나 파일에서 연 페이지");
    }

    @Test
    void 화면과_터미널과_플러그인이_보내는_요청은_그대로_된다() throws Exception {
        // 터미널(CLI)과 플러그인: Origin 없이 JSON. 막히지 않고 원래의 답(없는 프로젝트라 404나 400)이 온다.
        HttpResponse<String> cli = send("POST", "/api/runs", RUN, "application/json", null);
        assertTrue(cli.statusCode() == 400 || cli.statusCode() == 404, cli.statusCode() + " " + cli.body());
        HttpResponse<String> charset = send("POST", "/api/runs", RUN, "application/json; charset=UTF-8", null);
        assertEquals(cli.statusCode(), charset.statusCode(), charset.body());
        HttpResponse<String> mcp = send("POST", "/mcp", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", "application/json", null);
        assertEquals(200, mcp.statusCode(), mcp.body());
        assertTrue(mcp.body().contains("\"tools\""), mcp.body());
        // 화면: 같은 출처의 Origin. 본문 없는 요청(재실행, 새로 고침)은 형식 없이 온다.
        HttpResponse<String> replay = send("POST", "/api/runs/R-none/replay", null, null, base());
        assertEquals(404, replay.statusCode(), replay.body());
        HttpResponse<String> web = send("POST", "/api/runs", RUN, "application/json", base());
        assertEquals(cli.statusCode(), web.statusCode(), web.body());
        // 읽기는 건드리지 않는다.
        assertEquals(200, send("GET", "/api/runs", null, null, null).statusCode());
        assertNotEquals(415, send("GET", "/api/system", null, null, null).statusCode());
    }
}
