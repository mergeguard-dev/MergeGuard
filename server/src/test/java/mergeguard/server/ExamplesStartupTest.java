package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** 예제 풀기는 서버가 포트를 열기 전에 끝난다. 그래야 첫 요청이 빈 프로젝트 목록을 받지 않는다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ExamplesStartupTest {
    static final Path TMP;

    static {
        try {
            TMP = Files.createTempDirectory("mg-examples-startup");
            Path src = TestRepos.noticeLike(TMP.resolve("src"));
            Path dir = Files.createDirectories(TMP.resolve("bundles"));
            TestRepos.git(src, "bundle", "create", dir.resolve("notice-lab.bundle").toString(), "--all");
            Files.writeString(dir.resolve("examples.json"),
                    "[{\"id\":\"notice-lab\",\"domain\":\"notice\",\"title\":\"공지 알림 예제\"}]");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
        r.add("mergeguard.example-bundles", () -> TMP.resolve("bundles").toString());
    }

    /** 가장 먼저 시작하는 생명주기 빈. 웹 서버(포트 열기)는 이보다 뒤에 시작한다. */
    static class BeforeListen implements SmartLifecycle {
        volatile Boolean registered;

        @Override
        public void start() {
            registered = Files.isRegularFile(TMP.resolve("projects/notice-lab/project.json"));
        }

        @Override
        public void stop() {
        }

        @Override
        public boolean isRunning() {
            return registered != null;
        }

        @Override
        public int getPhase() {
            return Integer.MIN_VALUE;
        }
    }

    @TestConfiguration
    static class Config {
        @Bean
        BeforeListen beforeListen() {
            return new BeforeListen();
        }
    }

    @Autowired
    BeforeListen beforeListen;
    @Autowired
    Environment env;

    @Test
    void 포트를_열기_전에_예제가_등록되어_있다() throws Exception {
        assertEquals(Boolean.TRUE, beforeListen.registered);
        HttpResponse<String> res = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + env.getProperty("local.server.port") + "/api/projects")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode());
        assertTrue(res.body().contains("\"notice-lab\""), res.body());
    }
}
