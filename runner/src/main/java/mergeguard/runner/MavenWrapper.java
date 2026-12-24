package mergeguard.runner;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * mvnw로 하는 빌드. mvnw는 처음 쓰는 Maven을 공용 폴더(~/.m2/wrapper/dists)에 잠금 없이 푼다. 두 빌드가 함께 처음 부르면
 * 서로의 파일을 지워 설치본이 깨지고, 그 뒤의 빌드도 계속 실패한다. 그래서 설치만 한 번에 하나씩 먼저 끝내고 빌드는 함께 돌린다.
 */
final class MavenWrapper {
    /** 이미 깨져 있던 설치본을 옮겼을 때만 기록 폴더에 남기는 파일. */
    static final String REPAIR_LOG = "maven-wrapper.log";
    private static final String ASIDE = ".broken-";
    /** 다른 프로그램이 지금 풀고 있는 설치본을 깨진 것으로 보지 않게, 이만큼 파일이 바뀌지 않을 때까지 기다린다. */
    private static final Duration QUIET = Duration.ofSeconds(5);
    private static final Duration QUIET_LIMIT = Duration.ofSeconds(60);
    /** 파일 잠금은 같은 JVM의 다른 스레드를 막지 못한다. */
    private static final ReentrantLock IN_PROCESS = new ReentrantLock();

    private MavenWrapper() {
    }

    /** 저장소의 빌드 명령을 실행한다. mvnw가 아니면 그대로 실행한다. */
    static Exec.Result build(List<String> command, Path root, Duration limit, Path log) {
        return build(command, root, limit, log, userHome());
    }

    static Exec.Result build(List<String> command, Path root, Duration limit, Path log, Path mavenHome) {
        Map<String, String> env = Map.of("TZ", "UTC");
        if (command.size() < 2 || !command.subList(0, 2).equals(List.of("sh", "mvnw"))) {
            return Exec.run(command, root, env, limit, log);
        }
        Properties wrapper = properties(root);
        try {
            IN_PROCESS.lockInterruptibly();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Exec.Result(-1, "중단됨", false);
        }
        try (Lock ignored = Lock.on(mavenHome.resolve("wrapper"))) {
            repair(mavenHome, wrapper, log);
            if (always(wrapper, "alwaysUnpack") || always(wrapper, "alwaysDownload")) {
                // 부를 때마다 설치본을 지우고 다시 푸는 설정이라 빌드도 함께 돌릴 수 없다
                return Exec.run(command, root, env, limit, log);
            }
            // 실패하면 이 출력이 build.log로 남고, 성공하면 빌드가 덮어쓴다
            Exec.Result install = Exec.run(List.of("sh", "mvnw", "-v"), root, env, limit, log);
            if (!install.ok()) {
                return install;
            }
        } finally {
            IN_PROCESS.unlock();
        }
        return Exec.run(command, root, env, limit, log);
    }

    /** mvnw가 Maven을 받아 두는 폴더의 위. */
    private static Path userHome() {
        String set = System.getenv("MAVEN_USER_HOME");
        return set == null || set.isBlank() ? Path.of(System.getProperty("user.home"), ".m2") : Path.of(set);
    }

    private static boolean always(Properties p, String key) {
        return Boolean.parseBoolean(p.getProperty(key));
    }

    private static Properties properties(Path root) {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(root.resolve(".mvn/wrapper/maven-wrapper.properties"))) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            // 읽지 못하면 고칠 설치본을 모를 뿐이다. 설정이 잘못됐으면 mvnw가 스스로 이유를 말한다.
        }
        return p;
    }

    /**
     * 이 프로젝트가 쓰는 Maven의 설치본이 이미 깨져 있으면 옆으로 옮겨 mvnw가 다시 풀게 한다. 지우지는 않는다.
     * 옆에 있는 원본 zip과 견줘 확인한 것만 옮긴다. zip을 남기지 않는 방식(only-script)의 설치본은 견줄 것이 없어 건드리지 않는다.
     */
    private static void repair(Path mavenHome, Properties wrapper, Path log) {
        String url = wrapper.getProperty("distributionUrl", "").strip();
        String zipName = url.substring(url.lastIndexOf('/') + 1);
        if (!zipName.endsWith(".zip")) {
            return;
        }
        Path versions = mavenHome.resolve("wrapper/dists").resolve(zipName.substring(0, zipName.length() - 4));
        List<String> notes = new ArrayList<>();
        try {
            // 폴더 이름의 해시는 wrapper 판마다 셈법이 달라서, 같은 Maven 판의 폴더를 모두 본다
            for (Path install : children(versions)) {
                Path zip = install.resolve(zipName);
                if (install.getFileName().toString().contains(ASIDE) || !Files.isRegularFile(zip)) {
                    continue;
                }
                List<Path> broken = settled(install, zip);
                if (broken.isEmpty()) {
                    continue;
                }
                Path aside = Files.createDirectory(install.resolveSibling(install.getFileName() + ASIDE + System.currentTimeMillis()));
                for (Path p : broken) {
                    Files.move(p, aside.resolve(p.getFileName()));
                }
                notes.add("깨진 Maven 설치본을 옮기고 다시 설치한다: " + install + " -> " + aside + " (옮긴 폴더는 지워도 된다)");
            }
        } catch (IOException e) {
            notes.add("깨진 Maven 설치본을 옮기지 못함: " + e);
        }
        if (!notes.isEmpty()) {
            try {
                Files.createDirectories(log.getParent());
                Files.write(log.resolveSibling(REPAIR_LOG), notes);
            } catch (IOException ignored) {
                // 안내를 남기지 못해도 빌드는 할 수 있다.
            }
        }
    }

    /** 깨져 보이면 파일이 더 바뀌지 않을 때까지 기다렸다가 다시 본다. 계속 바뀌면 누가 쓰는 중이므로 건드리지 않는다. */
    private static List<Path> settled(Path install, Path zip) throws IOException {
        long end = System.nanoTime() + QUIET_LIMIT.toNanos();
        while (true) {
            List<Path> broken = broken(install, zip);
            if (broken.isEmpty() || System.currentTimeMillis() - lastChange(install) > QUIET.toMillis()) {
                return broken;
            }
            if (System.nanoTime() > end) {
                return List.of();
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return List.of();
            }
        }
    }

    private static long lastChange(Path install) throws IOException {
        long last = 0;
        try (Stream<Path> all = Files.walk(install)) {
            for (Path p : (Iterable<Path>) all::iterator) {
                last = Math.max(last, Files.getLastModifiedTime(p).toMillis());
            }
        } catch (java.io.UncheckedIOException | java.nio.file.NoSuchFileException e) {
            return System.currentTimeMillis(); // 보는 사이에 지워졌다. 누가 쓰는 중이다.
        }
        return last;
    }

    /** 옮겨야 mvnw가 다시 설치하는 것들. 멀쩡하면 비어 있다. */
    static List<Path> broken(Path install, Path zip) throws IOException {
        List<Path> dirs = children(install);
        if (dirs.size() == 1 && complete(install, zip)) {
            return List.of();
        }
        List<Path> out = new ArrayList<>(dirs);
        if (!readable(zip)) {
            if (dirs.size() == 1 && launcher(dirs.get(0))) {
                return List.of(); // mvnw는 풀어 둔 것이 있으면 zip을 보지 않는다
            }
            out.add(zip);
        }
        return out;
    }

    /** zip에 든 jar와 실행 설정이 모두 풀려 있는지. 사람이 고칠 수 있는 conf 같은 파일은 보지 않는다. */
    private static boolean complete(Path install, Path zip) {
        try (ZipFile z = new ZipFile(zip.toFile())) {
            for (ZipEntry e : (Iterable<ZipEntry>) z.stream().map(ZipEntry.class::cast)::iterator) {
                boolean jar = e.getName().endsWith(".jar");
                if (!jar && !e.getName().endsWith("/bin/m2.conf")) {
                    continue;
                }
                Path p = install.resolve(e.getName());
                if (!Files.isRegularFile(p) || jar && Files.size(p) != e.getSize()) {
                    return false;
                }
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean launcher(Path maven) throws IOException {
        Path boot = maven.resolve("boot");
        if (!Files.isDirectory(boot)) {
            return false;
        }
        try (DirectoryStream<Path> jars = Files.newDirectoryStream(boot, "plexus-classworlds-*.jar")) {
            return jars.iterator().hasNext();
        }
    }

    /** 끝까지 읽어 본다. ZipFile은 읽으면서 CRC까지 확인하지 않으므로 직접 견준다. */
    private static boolean readable(Path zip) {
        try (ZipFile z = new ZipFile(zip.toFile())) {
            for (ZipEntry e : (Iterable<ZipEntry>) z.stream().map(ZipEntry.class::cast)::iterator) {
                java.util.zip.CheckedInputStream in = new java.util.zip.CheckedInputStream(z.getInputStream(e), new java.util.zip.CRC32());
                in.transferTo(OutputStream.nullOutputStream());
                if (in.getChecksum().getValue() != e.getCrc()) {
                    return false;
                }
            }
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static List<Path> children(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isDirectory).sorted().toList();
        }
    }

    /** 이 PC에서 함께 도는 다른 점검과의 잠금. 잠그지 못하는 폴더면 잠금 없이 간다(mvnw가 스스로 이유를 말한다). */
    private record Lock(FileChannel channel, FileLock lock) implements AutoCloseable {
        static Lock on(Path dir) {
            FileChannel c = null;
            try {
                Files.createDirectories(dir);
                c = FileChannel.open(dir.resolve("mergeguard.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                return new Lock(c, c.lock());
            } catch (IOException e) {
                Lock none = new Lock(c, null);
                none.close();
                return none;
            }
        }

        @Override
        public void close() {
            try {
                if (channel != null) {
                    channel.close(); // 잠금도 함께 풀린다
                }
            } catch (IOException ignored) {
                // 프로세스가 끝나면 풀린다.
            }
        }
    }
}
