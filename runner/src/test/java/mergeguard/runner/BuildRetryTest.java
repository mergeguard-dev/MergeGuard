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
        Exec.Result r = build("if [ $(wc -l < count) -lt 2 ]; then echo \"      > Could not GET 'https://repo/x.pom'. Received status code 429 from server: Too Many Requests\"; exit 1; fi; echo BUILD SUCCESSFUL");
        assertTrue(r.ok(), r.output());
        assertEquals(2, runs());
        assertTrue(Files.readString(dir.resolve("build-first.log")).contains("429"));
        assertTrue(Files.readString(dir.resolve("build.log")).contains("BUILD SUCCESSFUL"));
    }

    @Test
    void 다시_해도_거절되면_두_번에서_멈추고_실패를_돌려준다() throws IOException {
        Exec.Result r = build("echo \"      > Could not GET 'https://repo/x.pom'. Received status code 429 from server: Too Many Requests\"; exit 1");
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

    private static final String GRADLE_429 = "> Could not resolve com.h2database:h2:2.2.224.\n   > Could not get resource 'https://repo.maven.apache.org/maven2/h2.pom'.\n"
            + "      > Could not GET 'https://repo.maven.apache.org/maven2/h2.pom'. Received status code 429 from server: Too Many Requests";
    private static final String MAVEN_503 = "[ERROR] Failed to read artifact descriptor for a:b:jar:1: Could not transfer artifact a:b:pom:1 "
            + "from/to central (https://repo.maven.apache.org/maven2): status code: 503, reason phrase: Service Unavailable (503)";

    @Test
    void 빌드_도구가_내려받지_못했다고_찍은_줄의_거절과_끊긴_연결만_잠깐의_실패로_읽는다() {
        assertTrue(BuildHints.transientDownload(GRADLE_429));
        assertTrue(BuildHints.transientDownload(MAVEN_503));
        assertTrue(BuildHints.transientDownload("Could not transfer artifact a:b:pom:1 from/to central (https://repo1.maven.org/maven2): Connection reset"));
        assertTrue(BuildHints.transientDownload("   > Could not get resource 'https://plugins.gradle.org/m2/x.pom'.\n      > Could not GET 'https://plugins.gradle.org/m2/x.pom'.\n"
                + "         > Read timed out"));
        assertTrue(BuildHints.transientDownload("> Could not download h2-2.2.224.jar (com.h2database:h2:2.2.224)\n   > Could not get resource 'https://repo/h2.jar'.\n"
                + "      > repo.maven.apache.org: Temporary failure in name resolution"));
    }

    @Test
    void 코드_탓_빌드_실패는_주소나_끊긴_연결이라는_글이_있어도_내려받기_실패로_읽지_않는다() {
        // 없는 의존성(404)은 한쪽 브랜치가 저장소나 판을 바꿔서 생길 수 있다
        assertFalse(BuildHints.transientDownload("> Could not resolve com.acme:gone:1.0.\n  > Could not find com.acme:gone:1.0. Searched in the following locations: https://repo/x.pom"));
        assertFalse(BuildHints.transientDownload("Could not transfer artifact a:b:pom:1 from/to central (https://repo1.maven.org/maven2): status code: 404, reason phrase: Not Found (404)"));
        assertFalse(BuildHints.transientDownload("> Could not GET 'https://repo/x.pom'. Received status code 401 from server: Unauthorized"));
        // 테스트가 찍은 글
        assertFalse(BuildHints.transientDownload("OrderTest > refund FAILED\n    java.net.SocketException: Connection reset\n        at https://pay.example/api\n"));
        assertFalse(BuildHints.transientDownload("PayClientTest > calls https://pay.example/v1/charge STANDARD_OUT\n    Received status code 503 from server\n    retrying x.jar download"));
        assertFalse(BuildHints.transientDownload("2026-12-30 WARN HttpClient : GET https://pay.example/health failed: Read timed out\n> Task :bootJar FAILED\nMain class name has not been configured"));
        // 주소가 보일 뿐인 줄 가까이에 까닭 글이 있는 것
        assertFalse(BuildHints.transientDownload("Downloading https://services.gradle.org/distributions/gradle-9.1-bin.zip\nUnzipping done\njava.net.UnknownHostException: db.internal"));
        assertFalse(BuildHints.transientDownload("> Could not get resource 'https://repo/x.pom'.\nsomething else\n> Read timed out"), "내려받기 줄에 이어진 까닭이 아니다");
        // 컴파일 오류나 실패한 테스트가 함께 있으면 내려받기 거절이 찍혀 있어도 빌드 실패다
        assertFalse(BuildHints.transientDownload(GRADLE_429 + "\n/src/Order.java:12: error: cannot find symbol\n> Task :compileJava FAILED"));
        assertFalse(BuildHints.transientDownload(MAVEN_503 + "\n[ERROR] COMPILATION ERROR :\n[ERROR] /src/Foo.java:[3,1] cannot find symbol"));
        assertFalse(BuildHints.transientDownload(GRADLE_429 + "\n> Task :test FAILED\n3 tests completed, 1 failed"));
        assertFalse(BuildHints.transientDownload(MAVEN_503 + "\n[ERROR] Tests run: 5, Failures: 1, Errors: 0, Skipped: 0"));
        assertFalse(BuildHints.transientDownload("e: file:///src/App.kt:3:5 Unresolved reference: Foo\n" + GRADLE_429));
        assertFalse(BuildHints.transientDownload("error: cannot find symbol"));
        assertFalse(BuildHints.transientDownload(""));
        assertFalse(BuildHints.transientDownload(null));
    }

    @Test
    void 코드_탓으로_실패한_빌드는_다시_하지_않고_빌드_실패로_돌려준다() throws IOException {
        Exec.Result r = build("echo \"> Could not GET 'https://repo/x.pom'. Received status code 429 from server\"; echo '/src/Order.java:12: error: cannot find symbol'; echo '> Task :compileJava FAILED'; exit 1");
        assertFalse(r.ok());
        assertEquals(1, runs());
        assertFalse(BuildHints.transientDownload(r.output()), "FourVersionRunner는 이 값이 거짓이면 BUILD_FAILED로 남긴다");
        assertFalse(Files.exists(dir.resolve("build-first.log")));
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
