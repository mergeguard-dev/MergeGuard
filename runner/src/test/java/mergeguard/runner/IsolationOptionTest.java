package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class IsolationOptionTest {
    @Test
    void 격리_방식은_docker와_process만_받는다() {
        assertTrue(Main.knownIsolation(null), "값이 없으면 기본값 docker");
        assertTrue(Main.knownIsolation("docker"));
        assertTrue(Main.knownIsolation("process"));
        // 모르는 값을 받아들이면 docker가 아니라는 이유로 약한 격리(process)로 실행된다
        assertFalse(Main.knownIsolation("confirm"));
        assertFalse(Main.knownIsolation("Docker"));
        assertFalse(Main.knownIsolation(""));
    }

    @Test
    void 앱_컨테이너는_관리자가_아닌_계정으로_권한_없이_실행한다() {
        List<String> opts = Isolation.Docker.appPrivileges("1000:1000");
        assertEquals(List.of("--user", "1000:1000", "--cap-drop", "ALL", "--security-opt", "no-new-privileges"), opts);
    }

    @Test
    void 앱을_실행할_계정은_관리자가_아니다(@TempDir Path dir) throws Exception {
        String user = Isolation.Docker.containerUser(dir);
        assertTrue(user.matches("[1-9]\\d*:\\d+"), "관리자(0)로는 실행하지 않는다: " + user);
        if (Files.getFileStore(dir).supportsFileAttributeView("unix")) {
            int uid = (Integer) Files.getAttribute(dir, "unix:uid");
            assertEquals(uid > 0 ? uid + ":" + Files.getAttribute(dir, "unix:gid") : Isolation.Docker.NOBODY, user);
        }
        // 주인을 알 수 없는 폴더(없는 경로)도 nobody로 실행한다
        assertEquals(Isolation.Docker.NOBODY, Isolation.Docker.containerUser(dir.resolve("없는-폴더")));
    }

    @Test
    void 서비스_컨테이너는_기본_권한을_빼고_필요한_것만_돌려받는다() {
        List<String> opts = Isolation.Docker.SERVICE_PRIVILEGES;
        assertEquals(List.of("--cap-drop", "ALL"), opts.subList(0, 2));
        assertTrue(opts.containsAll(List.of("--security-opt", "no-new-privileges")));
        // 네트워크와 시스템을 건드리는 권한은 돌려주지 않는다
        for (String cap : List.of("NET_RAW", "NET_ADMIN", "SYS_ADMIN", "SYS_CHROOT", "MKNOD", "AUDIT_WRITE", "SETFCAP", "KILL", "NET_BIND_SERVICE")) {
            assertFalse(opts.contains(cap), cap);
        }
    }
}
