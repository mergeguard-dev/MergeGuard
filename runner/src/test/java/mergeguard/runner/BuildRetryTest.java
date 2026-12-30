package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** 내려받기가 잠깐 거절돼 실패한 빌드만 한 번 다시 한다. 켜지지 못한 앱의 로그에서 빠진 설정을 알아본다. */
@DisabledOnOs(OS.WINDOWS)
class BuildRetryTest {
    @TempDir
    Path dir;
    private Duration wait;

    @BeforeEach
    void shortWait() {
        wait = FourVersionRunner.RETRY_WAIT;
        FourVersionRunner.RETRY_WAIT = Duration.ofMillis(10);
    }

    @AfterEach
    void restore() {
        FourVersionRunner.RETRY_WAIT = wait;
    }

    private Exec.Result build(String script) throws IOException {
        Files.writeString(dir.resolve("build.sh"), "echo x >> count\n" + script + "\n");
        return FourVersionRunner.buildRetrying(List.of("sh", "build.sh"), dir, Duration.ofSeconds(20), dir.resolve("build.log"));
    }

    private long runs() throws IOException {
        return Files.readAllLines(dir.resolve("count")).size();
    }

    @Test
    void 내려받기가_거절돼_실패하면_한_번_다시_하고_처음_로그를_남긴다() throws IOException {
        Exec.Result r = build("if [ $(wc -l < count) -lt 2 ]; then echo \"Could not GET 'https://repo/x.pom'. Received status code 429 from server\"; exit 1; fi; echo BUILD SUCCESSFUL");
        assertTrue(r.ok(), r.output());
        assertEquals(2, runs());
        assertTrue(Files.readString(dir.resolve("build-first.log")).contains("429"));
        assertTrue(Files.readString(dir.resolve("build.log")).contains("BUILD SUCCESSFUL"));
    }

    @Test
    void 다시_해도_거절되면_두_번에서_멈추고_실패를_돌려준다() throws IOException {
        Exec.Result r = build("echo \"Could not GET 'https://repo/x.pom'. Received status code 429 from server\"; exit 1");
        assertFalse(r.ok());
        assertEquals(2, runs());
        assertTrue(BuildHints.transientDownload(r.output()));
    }

    @Test
    void 컴파일_오류와_성공한_빌드는_다시_하지_않는다() throws IOException {
        assertFalse(build("echo 'error: cannot find symbol'; exit 1").ok());
        assertEquals(1, runs());
        Files.delete(dir.resolve("count"));
        assertTrue(build("echo ok").ok());
        assertEquals(1, runs());
        assertFalse(Files.exists(dir.resolve("build-first.log")));
    }

    @Test
    void 내려받기_거절은_잠깐의_실패로_읽고_컴파일_오류나_테스트가_찍은_글은_아니다() {
        assertTrue(BuildHints.transientDownload("> Could not resolve com.h2database:h2:2.2.224.\n   > Could not get resource 'https://repo.maven.apache.org/maven2/h2.pom'.\n"
                + "      > Could not GET 'https://repo.maven.apache.org/maven2/h2.pom'. Received status code 429 from server: Too Many Requests"));
        assertTrue(BuildHints.transientDownload("[ERROR] Failed to read artifact descriptor for a:b:jar:1: Could not transfer artifact a:b:pom:1 "
                + "from/to central (https://repo.maven.apache.org/maven2): status code: 503, reason phrase: Service Unavailable (503)"));
        assertTrue(BuildHints.transientDownload("Could not transfer artifact a:b:pom:1 from/to central (https://repo1.maven.org/maven2): Connection reset"));
        assertFalse(BuildHints.transientDownload("> Could not resolve com.acme:gone:1.0.\n  > Could not find com.acme:gone:1.0. Searched in the following locations: https://repo/x.pom"));
        assertFalse(BuildHints.transientDownload("OrderTest > refund FAILED\n    java.net.SocketException: Connection reset\n\n\n\n\n3 tests completed, 1 failed"));
        assertFalse(BuildHints.transientDownload("error: cannot find symbol"));
        assertFalse(BuildHints.transientDownload(null));
    }

    @Test
    void 켜지지_못한_앱의_로그에서_빠진_설정_이름과_넣을_환경_변수를_알려_준다() {
        String log = "APPLICATION FAILED TO START\n\nDescription:\n\nBinding to target failed:\n\n    Property: app.mail.api-key\n    Value: \"null\"\n"
                + "Caused by: java.lang.IllegalArgumentException: Could not resolve placeholder 'pay.secret' in value \"${pay.secret}\"\n"
                + "Could not resolve placeholder 'PAY_REGION:kr' in value";
        assertEquals(List.of("pay.secret", "PAY_REGION", "app.mail.api-key"), BuildHints.missingSettings(log));
        String hint = BuildHints.app(log).get(0);
        assertTrue(hint.contains("pay.secret") && hint.contains("PAY_SECRET") && hint.contains("APP_MAIL_APIKEY") && hint.contains("env"), hint);
        assertEquals(List.of(), BuildHints.missingSettings("Started App in 2.1 seconds"));
    }
}
