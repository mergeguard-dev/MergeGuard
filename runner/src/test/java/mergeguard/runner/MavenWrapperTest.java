package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** 처음 쓰는 Maven을 여러 빌드가 함께 설치하지 않는지, 이미 깨진 설치본을 다시 설치하게 하는지 확인한다. */
class MavenWrapperTest {
    private static final Duration LIMIT = Duration.ofSeconds(30);
    private static final List<String> BUILD = List.of("sh", "mvnw", "-q", "package");
    private static final String ZIP = "apache-maven-9.9.9-bin.zip";

    @TempDir
    Path tmp;
    private Path home;
    private Path install;
    private Path maven;

    @BeforeEach
    void paths() throws IOException {
        home = tmp.resolve("m2");
        install = Files.createDirectories(home.resolve("wrapper/dists/apache-maven-9.9.9-bin/abc123"));
        maven = install.resolve("apache-maven-9.9.9");
    }

    /** 진짜 mvnw처럼 설치본이 없으면 잠금 없이 설치한다. 다른 빌드가 설치하는 중이면 실패한다. */
    private Path project(String name, String properties) throws IOException {
        Path root = Files.createDirectories(tmp.resolve(name));
        Files.createDirectories(root.resolve(".mvn/wrapper"));
        Files.writeString(root.resolve(".mvn/wrapper/maven-wrapper.properties"),
                "distributionUrl=https://repo.example/org/apache/maven/apache-maven/9.9.9/" + ZIP + "\n" + properties);
        Files.writeString(root.resolve("mvnw"), """
                cd '%s' || exit 9
                echo "$*" >> '%s'
                if [ -f fail ]; then echo "download failed"; exit 1; fi
                if [ ! -f installed ]; then
                  mkdir installing || { echo "two installs at once"; exit 1; }
                  sleep 0.3
                  rmdir installing
                  touch installed
                fi
                echo "ran $*"
                """.formatted(tmp, tmp.resolve("calls")));
        return root;
    }

    private Exec.Result build(Path root) {
        return MavenWrapper.build(BUILD, root, LIMIT, root.resolve("evidence/build.log"), home);
    }

    private List<String> calls() throws IOException {
        return Files.readAllLines(tmp.resolve("calls"));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 함께_시작한_빌드도_설치는_한_번에_하나씩_한다() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<Exec.Result>> all = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                Path root = project("p" + i, "");
                all.add(pool.submit(() -> build(root)));
            }
            for (Future<Exec.Result> f : all) {
                assertTrue(f.get().ok(), f.get().output());
                assertEquals("ran -q package", f.get().output().strip());
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 설치하지_못하면_빌드를_시작하지_않고_그_이유를_남긴다() throws Exception {
        Path root = project("p", "");
        Files.writeString(tmp.resolve("fail"), "");
        Exec.Result r = build(root);
        assertFalse(r.ok());
        assertTrue(r.output().contains("download failed"), r.output());
        assertTrue(Files.readString(root.resolve("evidence/build.log")).contains("download failed"));
        assertEquals(List.of("-v"), calls());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 부를_때마다_다시_푸는_설정이면_빌드도_하나씩_한다() throws Exception {
        assertTrue(build(project("p", "alwaysUnpack=true\n")).ok());
        assertEquals(List.of("-q package"), calls());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void mvnw가_아닌_빌드는_설치_단계를_거치지_않는다() throws Exception {
        Path root = Files.createDirectories(tmp.resolve("g"));
        Files.writeString(root.resolve("gradlew"), "echo gradle $*");
        Exec.Result r = MavenWrapper.build(List.of("sh", "gradlew", "bootJar"), root, LIMIT, root.resolve("evidence/build.log"), home);
        assertEquals("gradle bootJar", r.output().strip());
        assertFalse(Files.exists(home.resolve("wrapper/mergeguard.lock")));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 이미_깨진_설치본은_옆으로_옮기고_남긴다() throws Exception {
        zip(install.resolve(ZIP));
        unpack();
        Files.delete(maven.resolve("lib/maven-core.jar"));
        old();
        Path root = project("p", "");
        assertTrue(build(root).ok());
        assertFalse(Files.exists(maven));
        assertTrue(Files.isRegularFile(install.resolve(ZIP)), "멀쩡한 zip은 두어 다시 받지 않게 한다");
        Path aside;
        try (Stream<Path> s = Files.list(install.getParent())) {
            aside = s.filter(p -> p.getFileName().toString().startsWith("abc123.broken-")).findFirst().orElseThrow();
        }
        assertTrue(Files.isRegularFile(aside.resolve("apache-maven-9.9.9/bin/m2.conf")));
        assertTrue(Files.readString(root.resolve("evidence").resolve(MavenWrapper.REPAIR_LOG)).contains(aside.toString()));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 멀쩡한_설치본은_설정을_고쳤어도_그대로_둔다() throws Exception {
        zip(install.resolve(ZIP));
        unpack();
        Files.writeString(maven.resolve("conf/settings.xml"), "<settings>내가 고친 것</settings>");
        old();
        Path root = project("p", "");
        assertTrue(build(root).ok());
        assertTrue(Files.readString(maven.resolve("conf/settings.xml")).contains("내가 고친 것"));
        assertFalse(Files.exists(root.resolve("evidence").resolve(MavenWrapper.REPAIR_LOG)));
    }

    @Test
    void 무엇을_옮길지는_zip과_견줘_정한다() throws Exception {
        Path zip = install.resolve(ZIP);
        zip(zip);
        assertEquals(List.of(), MavenWrapper.broken(install, zip), "아직 풀지 않은 것은 mvnw가 푼다");
        unpack();
        assertEquals(List.of(), MavenWrapper.broken(install, zip));

        Files.writeString(maven.resolve("lib/maven-core.jar"), "잘린 jar");
        assertEquals(List.of(maven), MavenWrapper.broken(install, zip));
        unpack();
        Path extra = Files.createDirectories(install.resolve("another"));
        assertEquals(List.of(extra, maven), MavenWrapper.broken(install, zip), "폴더가 둘이면 mvnw가 거절한다");
        Files.delete(extra);

        byte[] whole = Files.readAllBytes(zip);
        Files.write(zip, java.util.Arrays.copyOf(whole, whole.length / 2));
        assertEquals(List.of(), MavenWrapper.broken(install, zip), "풀어 둔 것이 쓸 만하면 zip은 쓰이지 않는다");
        Files.delete(maven.resolve("boot/plexus-classworlds-2.jar"));
        assertEquals(List.of(maven, zip), MavenWrapper.broken(install, zip));
    }

    @Test
    void 빌드_로그에서_깨진_Maven을_알아본다() {
        for (String log : List.of(
                "Exception in thread \"main\" java.io.FileNotFoundException: Could not locate the Maven launcher JAR in Maven distribution '/h/.m2/x'.",
                "java.nio.file.FileAlreadyExistsException: /h/lib/a.jar\n\tat org.apache.maven.wrapper.Installer.unzip(Installer.java:197)")) {
            assertTrue(BuildHints.build(log).get(0).contains(".m2/wrapper/dists"), log);
        }
    }

    private static final List<String> FILES = List.of("bin/m2.conf", "boot/plexus-classworlds-2.jar", "conf/settings.xml", "lib/maven-core.jar");

    private void zip(Path to) throws IOException {
        try (OutputStream out = Files.newOutputStream(to); ZipOutputStream z = new ZipOutputStream(out)) {
            for (String f : FILES) {
                z.putNextEntry(new ZipEntry("apache-maven-9.9.9/" + f));
                z.write(("내용 " + f).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
    }

    private void unpack() throws IOException {
        for (String f : FILES) {
            Path p = maven.resolve(f);
            Files.createDirectories(p.getParent());
            Files.writeString(p, "내용 " + f);
        }
    }

    /** 방금 바뀐 파일이 있으면 누가 설치하는 중으로 보고 기다린다. 시험에서는 오래된 것으로 만든다. */
    private void old() throws IOException {
        try (Stream<Path> s = Files.walk(install)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                Files.setLastModifiedTime(p, FileTime.fromMillis(System.currentTimeMillis() - 60_000));
            }
        }
    }
}
