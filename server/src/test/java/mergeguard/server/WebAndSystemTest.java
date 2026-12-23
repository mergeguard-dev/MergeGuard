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

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 서버 하나로 화면까지: 빌드한 화면 폴더가 있으면 같은 주소에서 내보내고, API는 그대로 컨트롤러가 받는다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebAndSystemTest {
    static final Path TMP;

    static {
        try {
            TMP = Files.createTempDirectory("mg-web-test");
            Files.createDirectories(TMP.resolve("web/assets"));
            Files.writeString(TMP.resolve("web/index.html"), "<!doctype html><title>MergeGuard</title>");
            Files.writeString(TMP.resolve("web/assets/app.js"), "console.log(1)");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
        r.add("mergeguard.web-dir", () -> TMP.resolve("web").toString());
    }

    @Autowired
    Environment env;

    HttpResponse<String> get(String path) throws Exception {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + env.getProperty("local.server.port") + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void 첫_주소에서_화면을_내보내고_API는_그대로다() throws Exception {
        HttpResponse<String> index = get("/");
        assertEquals(200, index.statusCode());
        assertTrue(index.body().contains("<title>MergeGuard</title>"), index.body());
        assertEquals("console.log(1)", get("/assets/app.js").body());
        HttpResponse<String> projects = get("/api/projects");
        assertEquals(200, projects.statusCode());
        assertTrue(projects.headers().firstValue("Content-Type").orElse("").contains("json"));
        assertEquals(404, get("/api/nope").statusCode(), "없는 API 주소를 화면으로 돌려보내지 않는다");
    }

    @Test
    void 예시_입력을_서버가_직접_내보낸다() throws Exception {
        HttpResponse<String> res = get("/api/examples");
        assertEquals(200, res.statusCode());
        JsonNode list = JsonMapper.builder().build().readTree(res.body());
        java.util.List<String> names = new java.util.ArrayList<>();
        list.forEach(e -> names.add(e.path("name").asString()));
        // examples/ 폴더의 공개 예시 넷. 스키마 파일은 예시가 아니다.
        assertEquals(java.util.List.of("booking-boundary", "booking-overlap", "notice-disjoint", "notice-overlap"), names);
        for (JsonNode e : list) {
            // 화면은 이름의 앞부분으로 그 프로젝트의 예시를 고른다. 입력의 domain과 맞아야 한다.
            assertTrue(e.path("name").asString().startsWith(e.path("input").path("domain").asString() + "-"), e.toString());
            assertEquals(e.path("name").asString(), e.path("input").path("caseId").asString(), e.toString());
        }
    }

    @Test
    void 화면이_붙여_넣을_명령의_위치를_알려_준다() throws Exception {
        JsonNode s = JsonMapper.builder().build().readTree(get("/api/system").body());
        assertTrue(s.path("cli").asString().endsWith("/bin/mergeguard"), s.toString());
        assertTrue(Path.of(s.path("cli").asString()).isAbsolute());
        assertTrue(s.path("plugin").asString().endsWith("/plugin"), s.toString());
        // 화면이 약한 격리(process)일 때 안내를 띄울 수 있게 지금 방식을 알려 준다. 설정의 기본값은 docker다.
        assertEquals("docker", s.path("isolation").asString(), s.toString());
        // 격리 방식을 설정으로 정한 서버는 확인을 묻지 않고, 화면에서 바꿀 수도 없다
        assertFalse(s.path("isolationAsked").asBoolean(), s.toString());
    }

    @Autowired
    SystemController system;

    @Test
    void 끄기는_작업_폴더의_승인용_값을_보낸_터미널만_할_수_있고_프로세스_번호를_알려_준다() throws Exception {
        JsonNode s = JsonMapper.builder().build().readTree(get("/api/system").body());
        assertEquals(ProcessHandle.current().pid(), s.path("pid").asLong(), s.toString());

        java.util.concurrent.CountDownLatch exited = new java.util.concurrent.CountDownLatch(1);
        Runnable before = system.exit;
        system.exit = exited::countDown;
        try {
            String base = "http://127.0.0.1:" + env.getProperty("local.server.port");
            HttpRequest.Builder stop = HttpRequest.newBuilder(URI.create(base + "/api/system/stop")).POST(HttpRequest.BodyPublishers.noBody());
            assertEquals(403, HttpClient.newHttpClient().send(stop.build(), HttpResponse.BodyHandlers.ofString()).statusCode());
            assertEquals(403, HttpClient.newHttpClient().send(stop.copy().header("Origin", base).build(), HttpResponse.BodyHandlers.ofString()).statusCode());
            assertEquals(1, exited.getCount());
            String token = ApprovalToken.read(TMP.resolve("data"));
            assertEquals(202, HttpClient.newHttpClient().send(stop.copy().header(ApprovalToken.HEADER, token).build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode());
            assertTrue(exited.await(5, java.util.concurrent.TimeUnit.SECONDS));
        } finally {
            system.exit = before;
        }
    }

    @Test
    void Docker가_필요한지와_지금_닿는지를_따로_알려_준다() throws Exception {
        JsonNode d = JsonMapper.builder().build().readTree(get("/api/system/docker").body());
        assertTrue(d.path("needed").asBoolean(), d.toString());
        assertTrue(d.path("available").isBoolean(), d.toString());

        Path docker = TMP.resolve("docker");
        assertFalse(new DockerCheck(docker.toString()).available(), "명령이 없음");
        for (String[] c : new String[][] {{"echo linux", "true"}, {"echo windows", "false"}, {"exit 1", "false"}}) {
            Files.writeString(docker, "#!/bin/sh\n" + c[0] + "\n");
            assertTrue(docker.toFile().setExecutable(true));
            assertEquals(Boolean.parseBoolean(c[1]), new DockerCheck(docker.toString()).available(), c[0]);
        }
    }
}
