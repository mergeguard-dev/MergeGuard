package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

/**
 * 무료 모델의 실행기를 직접 받아 켜는 일. 진짜 Ollama는 받지 않는다: 가짜 릴리스 서버가 작은 zip을 주고,
 * 그 안의 "ollama"는 켜졌다는 표시 파일만 만드는 스크립트다. 가짜 Ollama 주소는 그 표시가 생긴 뒤에야 답한다.
 */
class OllamaRuntimeTest {
    @TempDir
    Path tmp;
    HttpServer server;
    ExecutorService background;
    byte[] archive;
    volatile boolean hasModel;
    volatile boolean pulled;
    final java.util.List<String> ranges = new java.util.concurrent.CopyOnWriteArrayList<>();
    final java.util.concurrent.atomic.AtomicInteger cuts = new java.util.concurrent.atomic.AtomicInteger();
    volatile boolean rangeOk = true;
    /** 있으면 /api/pull이 그 문장으로 실패를 알린다(Ollama가 스트림 안에 error를 넣듯이). */
    volatile String pullError;

    @BeforeEach
    void up() throws IOException {
        Path marker = tmp.resolve("started");
        archive = zip(Map.of("ollama", "#!/bin/sh\necho \"$OLLAMA_HOST $1\" > '" + marker + "'\nexec sleep 300\n", "lib/readme.txt", "lib"));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/release.zip", x -> {
            String range = x.getRequestHeaders().getFirst("Range");
            ranges.add(range == null ? "" : range);
            int from = range != null && rangeOk ? Integer.parseInt(range.replaceAll("\\D+", "")) : 0;
            if (from >= archive.length) {
                // 진짜 GitHub처럼: 파일 끝 이후를 달라면 416
                x.sendResponseHeaders(416, -1);
                x.close();
                return;
            }
            if (from > 0) {
                x.getResponseHeaders().add("Content-Range", "bytes " + from + "-" + (archive.length - 1) + "/" + archive.length);
            }
            x.sendResponseHeaders(from > 0 ? 206 : 200, archive.length - from);
            // cuts가 남아 있으면 절반쯤 보내고 연결을 끊는다
            int end = cuts.getAndDecrement() > 0 ? from + (archive.length - from) / 2 : archive.length;
            x.getResponseBody().write(archive, from, end - from);
            x.getResponseBody().flush();
            if (end < archive.length) {
                // 약속한 길이보다 적게 보내고 끊는다
                x.getResponseBody().close();
                return;
            }
            x.close();
        });
        // 실행기가 켜지기 전에는 Ollama가 없는 것처럼 답하지 않는다(503).
        server.createContext("/api/tags", x -> {
            byte[] b = ("{\"models\":[" + (hasModel ? "{\"name\":\"tiny:1\"}" : "") + "]}").getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(Files.exists(marker) ? 200 : 503, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        server.createContext("/api/pull", x -> {
            x.getRequestBody().readAllBytes();
            byte[] b = (pullError != null
                    ? "{\"status\":\"pulling\",\"completed\":300000000,\"total\":1000000000}\n{\"error\":\"" + pullError + "\"}\n"
                    : "{\"status\":\"pulling\",\"completed\":1,\"total\":2}\n{\"status\":\"success\"}\n").getBytes(StandardCharsets.UTF_8);
            if (pullError != null) {
                x.sendResponseHeaders(200, b.length);
                x.getResponseBody().write(b);
                x.close();
                return;
            }
            pulled = true;
            hasModel = true;
            x.sendResponseHeaders(200, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        // 적어 둔 크기보다 훨씬 큰 파일. big은 길이를 미리 알리고, endless는 알리지 않고 계속 보낸다.
        server.createContext("/big.zip", x -> {
            x.sendResponseHeaders(200, 3_000_000);
            sent(x, 3_000_000);
        });
        server.createContext("/endless.zip", x -> {
            x.sendResponseHeaders(200, 0);
            sent(x, 3_000_000);
        });
        server.start();
        background = Executors.newCachedThreadPool();
    }

    @AfterEach
    void down() {
        server.stop(0);
        background.shutdownNow();
    }

    final java.util.concurrent.atomic.AtomicLong bigSent = new java.util.concurrent.atomic.AtomicLong();

    private void sent(com.sun.net.httpserver.HttpExchange x, int n) {
        byte[] chunk = new byte[64 * 1024];
        try (var out = x.getResponseBody()) {
            for (int done = 0; done < n; done += chunk.length) {
                out.write(chunk, 0, Math.min(chunk.length, n - done));
                bigSent.addAndGet(Math.min(chunk.length, n - done));
            }
        } catch (IOException e) {
            // 받는 쪽이 끊으면 여기서 멈춘다
        }
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static byte[] zip(Map<String, String> files) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(out)) {
            for (Map.Entry<String, String> f : files.entrySet()) {
                z.putNextEntry(new ZipEntry(f.getKey()));
                z.write(f.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static String sha(byte[] b) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
    }

    private OllamaRuntime runtime(String sha) {
        return runtime(sha, archive.length);
    }

    private OllamaRuntime runtime(String sha, long declared) {
        OllamaRuntime rt = new OllamaRuntime(tmp.resolve("data/ollama"), new OllamaRuntime.Asset(url() + "/release.zip", sha, declared, "zip"), "9.9.9", url());
        rt.retryWait = java.time.Duration.ofMillis(10);
        return rt;
    }

    @Test
    void 운영체제에_맞는_파일을_고르고_리눅스는_직접_받지_않는다() {
        assertTrue(OllamaRuntime.forPc("Windows 11", "amd64").url().endsWith("ollama-windows-amd64.zip"));
        assertTrue(OllamaRuntime.forPc("Windows 11", "aarch64").url().endsWith("ollama-windows-arm64.zip"));
        assertTrue(OllamaRuntime.forPc("Mac OS X", "aarch64").url().endsWith("ollama-darwin.tgz"));
        assertTrue(OllamaRuntime.forPc("Linux", "amd64").url().endsWith("ollama-linux-amd64.tar.zst"));
        assertTrue(OllamaRuntime.forPc("Linux", "aarch64").url().endsWith("ollama-linux-arm64.tar.zst"));
        assertNull(OllamaRuntime.forPc("Linux", "riscv64"));
        assertNull(OllamaRuntime.forPc("Windows 11", "x86"));
        for (String[] pc : new String[][] {{"Windows 11", "amd64"}, {"Windows 11", "aarch64"}, {"Mac OS X", "x86_64"}, {"Linux", "amd64"}, {"Linux", "aarch64"}}) {
            OllamaRuntime.Asset a = OllamaRuntime.forPc(pc[0], pc[1]);
            assertTrue(a.url().startsWith("https://github.com/ollama/ollama/releases/download/v" + OllamaRuntime.VERSION + "/"), a.url());
            assertTrue(a.sha256().matches("[0-9a-f]{64}"), a.sha256());
        }
    }

    @Test
    void 받은_파일의_해시가_다르면_풀지_않고_지운다() throws Exception {
        OllamaRuntime rt = runtime("0".repeat(64));
        IOException e = assertThrows(IOException.class, () -> rt.install((a, b) -> { }));
        assertTrue(e.getMessage().contains("sha256"), e.getMessage());
        assertFalse(rt.installed());
        try (var s = Files.list(tmp.resolve("data/ollama"))) {
            assertEquals(0, s.count(), "받다 만 파일이나 풀다 만 폴더가 남지 않는다");
        }
    }

    @Test
    void 받다가_끊기면_받은_데부터_이어_받는다() throws Exception {
        cuts.set(2);
        OllamaRuntime rt = runtime(sha(archive));
        rt.install((a, b) -> { });
        assertTrue(rt.installed());
        assertEquals(3, ranges.size(), ranges.toString());
        assertEquals("", ranges.get(0));
        assertTrue(ranges.get(1).startsWith("bytes=") && ranges.get(2).startsWith("bytes="), ranges.toString());
        try (var s = Files.list(tmp.resolve("data/ollama"))) {
            assertTrue(s.noneMatch(f -> f.getFileName().toString().startsWith("download-")), "다 풀면 받은 파일을 지운다");
        }
    }

    @Test
    void 이번에_다_못_받으면_남겨_두고_다음에_누를_때_잇는다() throws Exception {
        cuts.set(OllamaRuntime.DOWNLOAD_TRIES);
        OllamaRuntime rt = runtime(sha(archive));
        IOException e = assertThrows(IOException.class, () -> rt.install((a, b) -> { }));
        assertTrue(e.getMessage().contains("이어서 받습니다"), e.getMessage());
        Path part = tmp.resolve("data/ollama/download-9.9.9.part");
        long kept = Files.size(part);
        assertTrue(kept > 0 && kept < archive.length, "받은 데까지 남는다: " + kept);
        ranges.clear();
        rt.install((a, b) -> { });
        assertTrue(rt.installed());
        assertEquals(java.util.List.of("bytes=" + kept + "-"), ranges);
    }

    /** 2026-12-22 윈도우 CI: 적어 둔 크기가 어림값(1808000000)이라 끝까지 받고도 "끊겼다"고 멈췄다. 끝은 서버가 알려 준 길이로 본다. */
    @Test
    void 적어_둔_크기가_실제와_달라도_서버가_알려_준_길이만큼_받으면_끝난_것이다() throws Exception {
        OllamaRuntime rt = runtime(sha(archive), archive.length + 5000L);
        rt.install((a, b) -> { });
        assertTrue(rt.installed());
        assertEquals(java.util.List.of(""), ranges, "한 번에 받는다");
    }

    /** 2026-12-22 맥 CI: 끝까지 받은 파일에 이어 받기를 하려다 GitHub가 416을 주자 실패로 멈췄다. 416이면 이미 다 받은 것이고 sha256이 가린다. */
    @Test
    void 이미_끝까지_받은_파일에_이어_받기를_청해_416이_오면_받은_파일을_쓴다() throws Exception {
        Path part = Files.createDirectories(tmp.resolve("data/ollama")).resolve("download-9.9.9.part");
        Files.write(part, archive);
        OllamaRuntime rt = runtime(sha(archive), archive.length + 5000L);
        rt.install((a, b) -> { });
        assertTrue(rt.installed());
        assertEquals(java.util.List.of("bytes=" + archive.length + "-"), ranges);
    }

    @Test
    void 끝까지_받은_파일이_틀렸으면_지우고_알린다() throws Exception {
        Path part = Files.createDirectories(tmp.resolve("data/ollama")).resolve("download-9.9.9.part");
        byte[] wrong = archive.clone();
        wrong[0] ^= 1;
        Files.write(part, wrong);
        OllamaRuntime rt = runtime(sha(archive), archive.length + 5000L);
        IOException e = assertThrows(IOException.class, () -> rt.install((a, b) -> { }));
        assertTrue(e.getMessage().contains("sha256"), e.getMessage());
        assertFalse(Files.exists(part), "틀린 파일은 지워 다음에 처음부터 받는다");
    }

    @Test
    void 서버가_이어_받기를_받지_않으면_처음부터_받는다() throws Exception {
        rangeOk = false;
        cuts.set(1);
        OllamaRuntime rt = runtime(sha(archive));
        rt.install((a, b) -> { });
        assertTrue(rt.installed());
        assertEquals(2, ranges.size(), ranges.toString());
    }

    @Test
    void 해시가_맞으면_풀어_두고_다시_받지_않는다() throws Exception {
        OllamaRuntime rt = runtime(sha(archive));
        long[] last = new long[2];
        rt.install((a, b) -> {
            last[0] = a;
            last[1] = b;
        });
        assertTrue(rt.installed());
        assertEquals(archive.length, last[0]);
        assertEquals(archive.length, last[1]);
        assertTrue(Files.isRegularFile(rt.home().resolve("lib/readme.txt")));
        server.removeContext("/release.zip");
        rt.install((a, b) -> { });
        assertNotNull(rt.binary());
    }

    @Test
    void 리눅스에서_zstd만_없어서_못_받는_것이면_무엇이_없는지_알린다() {
        OllamaRuntime.Asset linux = OllamaRuntime.forPc("Linux", "amd64");
        assertEquals("zstd", OllamaRuntime.missing(linux, null));
        assertEquals(null, OllamaRuntime.missing(linux, Path.of("/usr/bin/zstd")));
        assertEquals(null, OllamaRuntime.missing(OllamaRuntime.forPc("Mac OS X", "aarch64"), null), "맥과 윈도우 파일은 JDK만으로 푼다");
        assertEquals(null, OllamaRuntime.missing(null, null), "맞는 파일이 없는 PC는 도구를 설치해도 받을 수 없다");
        OllamaRuntime rt = new OllamaRuntime(tmp.resolve("data/ollama"), linux, "9.9.9", url());
        assertEquals(rt.missing() == null, rt.supported());
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 리눅스의_zstd_압축은_zstd가_있으면_푼다() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(OllamaRuntime.zstd() != null, "이 PC에 zstd가 없다");
        Path src = Files.createDirectories(tmp.resolve("src/bin"));
        Files.writeString(src.resolve("ollama"), "#!/bin/sh\n");
        Files.createDirectories(tmp.resolve("src/lib/ollama"));
        Files.writeString(tmp.resolve("src/lib/ollama/readme.txt"), "lib");
        Path tar = tmp.resolve("release.tar");
        assertEquals(0, new ProcessBuilder("tar", "-cf", tar.toString(), "-C", tmp.resolve("src").toString(), ".").start().waitFor());
        Path zst = tmp.resolve("release.tar.zst");
        assertEquals(0, new ProcessBuilder(OllamaRuntime.zstd().toString(), "-q", tar.toString(), "-o", zst.toString()).start().waitFor());
        Path target = Files.createDirectories(tmp.resolve("target"));
        OllamaRuntime.untar(zst, target, "tar.zst");
        assertTrue(Files.isRegularFile(target.resolve("bin/ollama")));
        assertEquals("lib", Files.readString(target.resolve("lib/ollama/readme.txt")));
        assertThrows(IOException.class, () -> OllamaRuntime.untar(tar, Files.createDirectories(tmp.resolve("t2")), "tar.zst"), "zstd가 아니면 실패로 알린다");
    }

    @Test
    void 압축_안의_경로가_폴더_밖을_가리키면_멈춘다() throws Exception {
        Path bad = tmp.resolve("bad.zip");
        Files.write(bad, zip(Map.of("../outside.txt", "x")));
        Path target = Files.createDirectories(tmp.resolve("target"));
        assertThrows(IOException.class, () -> OllamaRuntime.unzip(bad, target));
        assertFalse(Files.exists(tmp.resolve("outside.txt")));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 누름_한_번으로_실행기를_받아_켜고_모델을_받아_연결한다() throws Exception {
        OllamaRuntime rt = runtime(sha(archive));
        AiSettings settings = new AiSettings(tmp.resolve("data/ai.json"));
        LocalModel local = new LocalModel(settings, url(), "tiny:1", background, rt);
        try {
            Map<String, Object> before = local.view();
            assertEquals("not_running", before.get("state"));
            assertEquals(Map.of("installed", false, "canInstall", true, "bytes", (long) archive.length), before.get("runtime"));

            assertEquals("installing", local.setup(false).get("state"));
            Map<String, Object> v = local.view();
            for (int i = 0; i < 200 && !"ready".equals(v.get("state")); i++) {
                Thread.sleep(100);
                v = local.view();
            }
            assertEquals("ready", v.get("state"), String.valueOf(v));
            assertNull(v.get("error"));
            assertTrue(pulled, "모델도 받았다");
            assertTrue(rt.running());
            // 실행기는 이 PC 안의 주소로만 듣게 켠다.
            assertEquals(server.getAddress().getHostString() + ":" + server.getAddress().getPort() + " serve", Files.readString(tmp.resolve("started")).strip());
            AiSettings.Config c = settings.get().orElseThrow();
            assertEquals("local", c.provider());
            assertEquals("tiny:1", c.model());
            assertNull(c.apiKey());
        } finally {
            local.close();
        }
        assertFalse(rt.running(), "서버를 끄면 직접 켠 실행기도 끈다");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 서버를_다시_켜면_무료_모델로_연결해_둔_사람의_실행기를_다시_켠다() throws Exception {
        OllamaRuntime rt = runtime(sha(archive));
        rt.install((a, b) -> { });
        AiSettings settings = new AiSettings(tmp.resolve("data/ai.json"));
        LocalModel local = new LocalModel(settings, url(), "tiny:1", background, rt);
        try {
            // 연결하지 않은 사람의 PC에서는 켜지 않는다.
            local.resume();
            assertFalse(rt.running());
            settings.save("local", url() + "/v1", "tiny:1", null);
            local.resume();
            assertTrue(rt.running());
        } finally {
            local.close();
        }
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void 연결을_끊으면_직접_켠_실행기를_끈다() throws Exception {
        OllamaRuntime rt = runtime(sha(archive));
        rt.install((a, b) -> { });
        AiSettings settings = new AiSettings(tmp.resolve("data/ai.json"));
        LocalModel local = new LocalModel(settings, url(), "tiny:1", background, rt);
        try {
            settings.save("local", url() + "/v1", "tiny:1", null);
            local.resume();
            assertTrue(rt.running());
            local.released();
            assertFalse(rt.running());
        } finally {
            local.close();
        }
    }

    @Test
    void 실행기를_받을_수_없는_PC에서는_전처럼_Ollama를_켜_달라고_한다() {
        OllamaRuntime none = new OllamaRuntime(tmp.resolve("data/ollama"), null, "9.9.9", url());
        LocalModel local = new LocalModel(new AiSettings(tmp.resolve("data/ai.json")), url(), "tiny:1", background, none);
        assertEquals(false, ((Map<?, ?>) local.view().get("runtime")).get("canInstall"));
        ApiException e = assertThrows(ApiException.class, () -> local.setup(false));
        assertEquals("LOCAL_MODEL_NOT_RUNNING", e.code());
    }

    @Test
    void 디스크가_모자라면_받기_전에_알린다() {
        OllamaRuntime huge = new OllamaRuntime(tmp.resolve("data/ollama"),
                new OllamaRuntime.Asset(url() + "/release.zip", "0".repeat(64), Long.MAX_VALUE / 8, "zip"), "9.9.9", url());
        LocalModel local = new LocalModel(new AiSettings(tmp.resolve("data/ai.json")), url(), "tiny:1", background, huge);
        ApiException e = assertThrows(ApiException.class, () -> local.setup(false));
        assertEquals("LOCAL_MODEL_NO_SPACE", e.code());
        assertEquals("not_running", local.view().get("state"));
    }

    @Test
    void 받는_파일이_적어_둔_크기보다_크다고_알려_오면_받지_않는다() throws Exception {
        OllamaRuntime rt = new OllamaRuntime(tmp.resolve("data/ollama"), new OllamaRuntime.Asset(url() + "/big.zip", "0".repeat(64), 100, "zip"), "9.9.9", url());
        rt.retryWait = java.time.Duration.ofMillis(10);
        IOException e = assertThrows(IOException.class, () -> rt.install((a, b) -> { }));
        assertTrue(e.getMessage().contains("커서"), e.getMessage());
        assertFalse(Files.exists(tmp.resolve("data/ollama/download-9.9.9.part")), "받던 파일을 남기지 않는다");
    }

    @Test
    void 길이를_알리지_않고_끝없이_보내도_상한에서_끊고_지운다() throws Exception {
        OllamaRuntime rt = new OllamaRuntime(tmp.resolve("data/ollama"), new OllamaRuntime.Asset(url() + "/endless.zip", "0".repeat(64), 100, "zip"), "9.9.9", url());
        rt.retryWait = java.time.Duration.ofMillis(10);
        long[] most = {0};
        IOException e = assertThrows(IOException.class, () -> rt.install((a, b) -> most[0] = Math.max(most[0], a)));
        assertTrue(e.getMessage().contains("커서"), e.getMessage());
        assertTrue(most[0] <= rt.limit(), "상한을 넘겨 쓰지 않는다: " + most[0]);
        assertFalse(Files.exists(tmp.resolve("data/ollama/download-9.9.9.part")), "받던 파일을 남기지 않는다");
    }

    @Test
    void 디스크가_찬_실패를_운영체제마다_알아본다() {
        assertTrue(LocalModel.diskFull(new java.nio.file.FileSystemException("/data/x: No space left on device")));
        assertTrue(LocalModel.diskFull(new IOException("wrap", new IOException("There is not enough space on the disk"))));
        assertTrue(LocalModel.diskFull(new IOException("write /root/.ollama/models/blobs/sha256-1-partial: no space left on device")));
        assertFalse(LocalModel.diskFull(new IOException("Connection reset")));
    }

    @Test
    void 모델을_받다가_디스크가_차면_필요한_공간과_비울_곳을_알린다() throws Exception {
        Files.writeString(tmp.resolve("started"), "x");
        pullError = "write /root/.ollama/models/blobs/sha256-1-partial: no space left on device";
        LocalModel local = new LocalModel(new AiSettings(tmp.resolve("data/ai.json")), url(), "tiny:1", background, null);
        assertEquals("pulling", local.setup(false).get("state"));
        Map<String, Object> v = local.view();
        for (int i = 0; i < 100 && v.get("error") == null; i++) {
            Thread.sleep(50);
            v = local.view();
        }
        assertEquals("LOCAL_MODEL_NO_SPACE", v.get("errorCode"), String.valueOf(v));
        String m = (String) v.get("error");
        assertTrue(m.contains("GB가 남아 있고") && m.contains("GB쯤 비어 있어야") && m.contains("휴지통"), m);
    }
}
