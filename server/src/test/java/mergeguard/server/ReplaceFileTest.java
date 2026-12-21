package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.json.JsonMapper;

/**
 * 프로젝트 파일을 바꾸는 동안 읽는 쪽이 반쯤 쓰인 파일을 보지 않는지 본다.
 * 자동 준비가 초안을 저장하는 순간 화면이 상태를 물으면 "등록되지 않은 프로젝트"가 나오던 것의 회귀 확인이다.
 */
class ReplaceFileTest {
    static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void 바꾸는_동안_읽어도_언제나_온전한_파일이_보인다(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("project.json");
        CustomProjects.replace(file, body(0));
        AtomicBoolean stop = new AtomicBoolean();
        AtomicInteger reads = new AtomicInteger();
        AtomicReference<String> broken = new AtomicReference<>();
        Thread reader = new Thread(() -> {
            while (!stop.get() && broken.get() == null) {
                try {
                    // 등록부가 읽는 방식 그대로
                    if (JSON.readTree(file.toFile()).path("filler").asString().length() != 200_000) {
                        broken.set("내용이 잘렸다");
                    }
                    reads.incrementAndGet();
                } catch (RuntimeException e) {
                    broken.set(e.toString());
                }
            }
        });
        reader.start();
        try {
            for (int i = 1; i <= 300; i++) {
                CustomProjects.replace(file, body(i));
            }
        } finally {
            stop.set(true);
            reader.join();
        }
        assertEquals(null, broken.get(), "바꾸는 도중에 읽은 쪽이 온전하지 않은 파일을 봤다");
        assertTrue(reads.get() > 0, "읽는 쪽이 한 번도 읽지 못했다");
        assertEquals(300, JSON.readTree(file.toFile()).path("n").asInt());
        try (var left = Files.list(dir)) {
            assertEquals(1, left.count(), "임시 파일이 남았다");
        }
    }

    static byte[] body(int n) {
        return JSON.writeValueAsString(JSON.createObjectNode().put("n", n).put("filler", "x".repeat(200_000))).getBytes(StandardCharsets.UTF_8);
    }
}
