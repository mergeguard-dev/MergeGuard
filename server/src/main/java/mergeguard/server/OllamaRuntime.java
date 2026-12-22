package mergeguard.server;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 무료 모델을 돌리는 실행기(Ollama)를 MergeGuard가 직접 받아 켠다. 사용자가 따로 설치하지 않아도 되게 하려는 것이다.
 * 시스템에 설치하지 않는다: 공개 릴리스의 압축 파일을 데이터 폴더 아래에 풀어 두고 거기서 켠다. 폴더를 지우면 없어진다.
 * 받는 파일은 판과 sha256을 코드에 적어 둔 것만 쓴다. 해시가 다르면 풀지 않는다.
 */
public class OllamaRuntime {
    /** @param kind zip 또는 tgz */
    public record Asset(String url, String sha256, long bytes, String kind) {
    }

    // 출처: https://github.com/ollama/ollama/releases/tag/v0.40.25 의 파일 목록(바이트 수 그대로)과 GitHub가 보여 주는 sha256. 2026-12-22 확인.
    // 크기는 어림값이 아니라 정확한 값이어야 한다. 받은 양이 이 값과 같아야 끝까지 받은 것으로 보고, 이어 받기도 이 값에서 멈춘다.
    static final String VERSION = "0.40.25";
    private static final String BASE = "https://github.com/ollama/ollama/releases/download/v" + VERSION + "/";
    private static final Asset WINDOWS_X64 = new Asset(BASE + "ollama-windows-amd64.zip",
            "200af8fb0c11526e1f35fff6302edd18908e571da77d30a228eeed49a73b0ec1", 1_808_745_969L, "zip");
    private static final Asset WINDOWS_ARM = new Asset(BASE + "ollama-windows-arm64.zip",
            "52b7b14809a96b14f982600a73dac4d23b9d53bdda49ead6018ea0fdb8570d3a", 466_513_638L, "zip");
    private static final Asset MAC = new Asset(BASE + "ollama-darwin.tgz",
            "156f23311c9c6fe4c103f9f8dcbb9333856993d670991ab77205cfe23eadd988", 195_338_844L, "tgz");
    /** 리눅스 파일은 zstd 압축이라 JDK만으로는 못 푼다. 이 PC에 zstd가 있을 때만 받는다(supported). */
    private static final Asset LINUX_X64 = new Asset(BASE + "ollama-linux-amd64.tar.zst",
            "48dae470e2cf4a5d42d36dcf8a9364facef4bd277bf2a7a5e7518a9991d4ef99", 1_756_992_961L, "tar.zst");
    private static final Asset LINUX_ARM = new Asset(BASE + "ollama-linux-arm64.tar.zst",
            "cdc2e8b70f6550fc42979eafc2dc1b8d1d2ed9343f430660696bb0a81027c373", 1_822_796_688L, "tar.zst");

    private final Path dir;
    private final Asset asset;
    private final String version;
    private final String host;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private Process process;

    /**
     * @param dir       실행기를 둘 폴더(데이터 폴더 아래)
     * @param asset     이 PC에서 받을 파일. 받을 것이 없는 PC면 null
     * @param ollamaUrl 실행기가 들을 주소. 이 PC 안의 주소여야 한다
     */
    public OllamaRuntime(Path dir, Asset asset, String version, String ollamaUrl) {
        this.dir = dir.toAbsolutePath().normalize();
        this.asset = asset;
        this.version = version;
        URI u = URI.create(ollamaUrl);
        this.host = u.getHost() + ":" + (u.getPort() < 0 ? 80 : u.getPort());
    }

    /** 이 PC의 운영체제와 CPU에 맞는 파일. 리눅스는 압축 형식(zstd)을 풀 도구가 JDK에 없어 직접 받지 않는다. */
    static Asset forThisPc() {
        return forPc(System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
    }

    static Asset forPc(String osName, String osArch) {
        String os = osName.toLowerCase(Locale.ROOT);
        String arch = osArch.toLowerCase(Locale.ROOT);
        if (os.startsWith("windows")) {
            return arch.equals("aarch64") || arch.equals("arm64") ? WINDOWS_ARM : arch.equals("amd64") || arch.equals("x86_64") ? WINDOWS_X64 : null;
        }
        if (os.startsWith("linux")) {
            return arch.equals("aarch64") || arch.equals("arm64") ? LINUX_ARM : arch.equals("amd64") || arch.equals("x86_64") ? LINUX_X64 : null;
        }
        return os.startsWith("mac") ? MAC : null;
    }

    public boolean supported() {
        return asset != null && missing() == null;
    }

    /**
     * 이 PC에 맞는 파일은 있는데 그것을 풀 도구가 없으면 그 도구의 이름(지금은 리눅스의 zstd뿐), 아니면 null.
     * 화면이 "Ollama를 직접 설치하세요" 대신 설치 명령 한 줄을 보여 줄 수 있게 한다.
     */
    public String missing() {
        return missing(asset, zstd());
    }

    static String missing(Asset asset, Path zstd) {
        return asset != null && asset.kind().equals("tar.zst") && zstd == null ? "zstd" : null;
    }

    /** PATH에서 zstd를 찾는다. 없으면 null. */
    static Path zstd() {
        for (String d : System.getenv().getOrDefault("PATH", "").split(java.io.File.pathSeparator)) {
            if (d.isBlank()) {
                continue;
            }
            Path p = Path.of(d, "zstd");
            if (Files.isRegularFile(p) && Files.isExecutable(p)) {
                return p;
            }
        }
        return null;
    }

    public long bytes() {
        return asset == null ? 0 : asset.bytes();
    }

    public String version() {
        return version;
    }

    public Path home() {
        return dir.resolve(version);
    }

    public boolean installed() {
        return binary() != null;
    }

    /**
     * 받고 푸는 데 필요한 여유 공간. 압축 파일과 푼 것이 잠깐 함께 있고, 그 뒤에 모델(약 1GB)을 받는다.
     * 윈도우에서 잰 값: 압축 1.8GB, 푼 것 2.3GB(GitHub Actions 실행 50839534717).
     */
    public long spaceNeeded() {
        return bytes() * 3 + 1_200_000_000L;
    }

    public long spaceFree() {
        try {
            Path p = dir;
            while (p != null && !Files.exists(p)) {
                p = p.getParent();
            }
            FileStore s = Files.getFileStore(p == null ? Path.of(".").toAbsolutePath() : p);
            return s.getUsableSpace();
        } catch (IOException e) {
            return Long.MAX_VALUE;
        }
    }

    /** @return 푼 폴더 안의 ollama 실행 파일. 없으면 null */
    Path binary() {
        Path home = home();
        if (!Files.isDirectory(home)) {
            return null;
        }
        try (Stream<Path> s = Files.walk(home, 3)) {
            return s.filter(Files::isRegularFile).filter(p -> {
                String n = p.getFileName().toString();
                return n.equals("ollama") || n.equals("ollama.exe");
            }).min(Comparator.comparingInt(Path::getNameCount)).orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * 받아서 해시를 확인하고 푼다. 이미 있으면 아무것도 하지 않는다.
     *
     * @param progress (받은 바이트, 전체 바이트)
     */
    public synchronized void install(BiConsumer<Long, Long> progress) throws IOException, InterruptedException {
        if (installed()) {
            return;
        }
        if (asset == null) {
            throw new IOException("이 PC에서는 실행기를 자동으로 받을 수 없습니다");
        }
        Files.createDirectories(dir);
        Path archive = dir.resolve("download-" + version + ".part");
        Path tmp = dir.resolve(version + ".tmp");
        // 받다가 끊기면 받은 데까지는 남겨 두고, 다음에 누르면 거기서부터 잇는다(윈도우 파일은 1.8GB다).
        download(archive, progress);
        try {
            deleteTree(tmp);
            Files.createDirectories(tmp);
            if (asset.kind().equals("zip")) {
                unzip(archive, tmp);
            } else {
                untar(archive, tmp, asset.kind());
            }
            deleteTree(home());
            Files.move(tmp, home(), StandardCopyOption.ATOMIC_MOVE);
            Path bin = binary();
            if (bin == null) {
                deleteTree(home());
                throw new IOException("받은 파일 안에 ollama 실행 파일이 없습니다");
            }
            bin.toFile().setExecutable(true);
        } finally {
            Files.deleteIfExists(archive);
            deleteTree(tmp);
        }
    }

    /** 한 번 누름 안에서 끊긴 받기를 다시 잇는 횟수. */
    static final int DOWNLOAD_TRIES = 4;

    /** 테스트에서만 짧게 준다. */
    Duration retryWait = Duration.ofSeconds(2);

    /** 끝까지 받고 sha256을 확인한다. 해시가 다르면 받은 것을 지운다. 끊기면 받은 데까지 남기고 예외를 던진다. */
    private void download(Path to, BiConsumer<Long, Long> progress) throws IOException, InterruptedException {
        for (int attempt = 1;; attempt++) {
            try {
                fetch(to, progress);
                break;
            } catch (IOException e) {
                if (attempt >= DOWNLOAD_TRIES || e instanceof Refused) {
                    throw new IOException(e.getMessage() + (Files.exists(to) ? ". 받은 데까지는 남겨 두었으니 다시 누르면 이어서 받습니다" : ""), e);
                }
                Thread.sleep(retryWait.toMillis() * attempt);
            }
        }
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
        try (InputStream in = Files.newInputStream(to)) {
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                sha.update(buf, 0, n);
            }
        }
        String got = HexFormat.of().formatHex(sha.digest());
        if (!got.equals(asset.sha256())) {
            Files.deleteIfExists(to);
            throw new IOException("받은 파일이 확인해 둔 것과 다릅니다(sha256 불일치). 풀지 않고 지웠습니다");
        }
    }

    /** 다시 시도해도 소용없는 실패(서버가 거절한 요청). */
    static final class Refused extends IOException {
        Refused(String m) {
            super(m);
        }
    }

    /**
     * 받는 양의 상한. 적어 둔 크기는 정확한 값이라 이보다 많이 오면 다른 파일이거나 끝없이 오는 응답이다.
     * sha256 확인은 다 받은 뒤에야 하므로, 그 전에 디스크를 채우지 않게 여기서 끊는다. 여유는 1%와 1MB 가운데 큰 쪽.
     */
    long limit() {
        return asset.bytes() + Math.max(1_000_000L, asset.bytes() / 100);
    }

    private IOException tooBig(Path to, long got) throws IOException {
        Files.deleteIfExists(to);
        return new Refused("받는 파일이 확인해 둔 크기(" + asset.bytes() / 1_000_000 + "MB)보다 커서(" + got / 1_000_000
                + "MB 넘음) 멈추고 지웠습니다. 받는 주소가 다른 파일을 주고 있습니다");
    }

    /** 이미 받은 만큼은 건너뛰고(Range) 나머지를 붙인다. 서버가 이어 받기를 받지 않으면 처음부터 받는다. */
    private void fetch(Path to, BiConsumer<Long, Long> progress) throws IOException, InterruptedException {
        long have = Files.exists(to) ? Files.size(to) : 0;
        if (have > asset.bytes()) {
            Files.delete(to);
            have = 0;
        }
        if (have == asset.bytes()) {
            progress.accept(have, asset.bytes());
            return;
        }
        HttpRequest.Builder req = HttpRequest.newBuilder(URI.create(asset.url())).GET();
        if (have > 0) {
            req.header("Range", "bytes=" + have + "-");
        }
        HttpResponse<InputStream> r = http.send(req.build(), HttpResponse.BodyHandlers.ofInputStream());
        boolean append = have > 0 && r.statusCode() == 206;
        try (InputStream in = r.body()) {
            if (have > 0 && r.statusCode() == 416) {
                // 이어 받을 데가 없다: 이미 끝까지 받은 파일이다. 맞는 파일인지는 받은 뒤의 sha256 확인이 가린다.
                progress.accept(have, have);
                return;
            }
            if (r.statusCode() != 200 && !append) {
                String m = "실행기를 받지 못했습니다(상태 " + r.statusCode() + ")";
                throw r.statusCode() / 100 == 4 ? new Refused(m) : new IOException(m);
            }
            long done = append ? have : 0;
            // 끝은 서버가 알려 준 길이로 잡는다. 적어 둔 크기와 다르면 받은 뒤의 sha256 확인이 걸러 낸다.
            long total = served(r, have, append);
            if (total > limit()) {
                throw tooBig(to, total);
            }
            boolean over = false;
            try (OutputStream out = append ? Files.newOutputStream(to, StandardOpenOption.APPEND)
                    : Files.newOutputStream(to, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                byte[] buf = new byte[1 << 16];
                long told = done;
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (Thread.currentThread().isInterrupted()) {
                        throw new InterruptedException();
                    }
                    if (done + n > limit()) {
                        done += n;
                        over = true;
                        break;
                    }
                    out.write(buf, 0, n);
                    done += n;
                    if (done - told >= (1 << 20)) {
                        told = done;
                        progress.accept(done, total);
                    }
                }
            }
            if (over) {
                throw tooBig(to, done);
            }
            progress.accept(done, total);
            if (done != total) {
                throw new IOException("실행기를 받다가 연결이 끊겼습니다(" + done / 1_000_000 + "MB / " + total / 1_000_000 + "MB)");
            }
        }
    }

    /** 서버가 알려 준 파일 전체 길이. 206이면 Content-Range의 "/전체", 200이면 Content-Length. 알려 주지 않으면 적어 둔 크기. */
    private long served(HttpResponse<?> r, long have, boolean append) {
        if (append) {
            String range = r.headers().firstValue("Content-Range").orElse("");
            int slash = range.lastIndexOf('/');
            if (slash >= 0) {
                try {
                    return Long.parseLong(range.substring(slash + 1).strip());
                } catch (NumberFormatException e) {
                    return asset.bytes();
                }
            }
            return r.headers().firstValueAsLong("Content-Length").stream().map(n -> n + have).findFirst().orElse(asset.bytes());
        }
        return r.headers().firstValueAsLong("Content-Length").orElse(asset.bytes());
    }

    /** 압축 안의 경로가 대상 폴더 밖을 가리키면 멈춘다. */
    static void unzip(Path archive, Path target) throws IOException {
        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                Path out = target.resolve(e.getName()).normalize();
                if (!out.startsWith(target)) {
                    throw new IOException("압축 파일에 폴더 밖을 가리키는 경로가 있습니다: " + e.getName());
                }
                if (e.isDirectory()) {
                    Files.createDirectories(out);
                } else {
                    Files.createDirectories(out.getParent());
                    Files.copy(zip, out, StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    static void untar(Path archive, Path target, String kind) throws IOException, InterruptedException {
        if (kind.equals("tar.zst")) {
            Path zstd = zstd();
            if (zstd == null) {
                throw new IOException("zstd가 없어 압축을 풀 수 없습니다");
            }
            // zstd -dc 받은파일 | tar -xf - : 풀린 tar를 디스크에 한 번 더 쓰지 않는다.
            List<Process> ps = ProcessBuilder.startPipeline(List.of(
                    new ProcessBuilder(zstd.toString(), "-dcq", archive.toString()).redirectError(ProcessBuilder.Redirect.DISCARD),
                    new ProcessBuilder("tar", "-xf", "-", "-C", target.toString()).redirectErrorStream(true)));
            Process tar = ps.get(1);
            String text = new String(tar.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).strip();
            boolean ok = true;
            for (Process p : ps) {
                if (!p.waitFor(10, TimeUnit.MINUTES) || p.exitValue() != 0) {
                    p.destroyForcibly();
                    ok = false;
                }
            }
            if (!ok) {
                throw new IOException("압축을 풀지 못했습니다: " + (text.length() > 200 ? text.substring(0, 200) : text));
            }
            return;
        }
        Process p = new ProcessBuilder("tar", "-xzf", archive.toString(), "-C", target.toString()).redirectErrorStream(true).start();
        p.getOutputStream().close();
        String text = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).strip();
        if (!p.waitFor(10, TimeUnit.MINUTES) || p.exitValue() != 0) {
            p.destroyForcibly();
            throw new IOException("압축을 풀지 못했습니다: " + (text.length() > 200 ? text.substring(0, 200) : text));
        }
    }

    /** 받아 둔 실행기를 켠다. 이미 내가 켠 것이 살아 있으면 그대로 둔다. 켜진 것은 서버를 끌 때 함께 끈다. */
    public synchronized void start() throws IOException {
        if (process != null && process.isAlive()) {
            return;
        }
        Path bin = binary();
        if (bin == null) {
            throw new IOException("실행기가 아직 없습니다");
        }
        Files.createDirectories(dir);
        ProcessBuilder pb = new ProcessBuilder(List.of(bin.toString(), "serve")).directory(bin.getParent().toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(dir.resolve("ollama.log").toFile()));
        // 받아 온 실행기에도 서버를 켤 때 준 AI 키를 넘기지 않는다
        ChildEnv.scrub(pb);
        pb.environment().put("OLLAMA_HOST", host);
        process = pb.start();
    }

    /** 내가 켠 실행기만 끈다. 사용자가 따로 켠 Ollama는 건드리지 않는다. */
    public synchronized void stop() {
        if (process != null) {
            process.descendants().forEach(ProcessHandle::destroy);
            process.destroy();
            process = null;
        }
    }

    public synchronized boolean running() {
        return process != null && process.isAlive();
    }

    private static void deleteTree(Path p) throws IOException {
        if (!Files.exists(p)) {
            return;
        }
        try (Stream<Path> s = Files.walk(p)) {
            for (Path f : s.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(f);
            }
        }
    }
}
