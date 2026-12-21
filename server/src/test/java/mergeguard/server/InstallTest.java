package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InstallTest {
    @Test
    void 설치본이면_설치_폴더에서_실행기와_명령과_플러그인을_찾는다(@TempDir Path tmp) throws Exception {
        Files.writeString(tmp.resolve("VERSION"), "1.2.3\n");
        Path app = Install.app(tmp.toString());
        assertEquals(app.resolve("runner/bin/mergeguard-run"), Install.runner(app, Path.of("/x/server")));
        assertEquals(app.resolve("bin/mergeguard"), Install.cli(app));
        assertEquals(app.resolve("plugin"), Install.plugin(app));
        assertEquals("1.2.3", Install.version(app));
    }

    @Test
    void 소스_폴더에서_켜면_예전_위치_그대로다() {
        assertNull(Install.app(null));
        assertNull(Install.app(" "));
        assertEquals(Path.of("/x/runner/build/install/mergeguard-run/bin/mergeguard-run"), Install.runner(null, Path.of("/x/server")));
        assertEquals("dev", Install.version(null));
    }

    @Test
    void 윈도우에서는_같은_이름의_윈도우용_스크립트를_쓴다() {
        Path run = Path.of("/app/runner/bin/mergeguard-run");
        assertEquals(Path.of("/app/runner/bin/mergeguard-run.bat"), Install.script(run, ".bat", true));
        assertEquals(Path.of("/app/bin/mergeguard.cmd"), Install.script(Path.of("/app/bin/mergeguard"), ".cmd", true));
        assertEquals(run, Install.script(run, ".bat", false));
        // 설정에 확장자까지 적어 두었으면 건드리지 않는다.
        assertEquals(Path.of("/x/run.cmd"), Install.script(Path.of("/x/run.cmd"), ".bat", true));
    }

    @Test
    void 배치_파일에는_cmd가_명령으로_읽을_글자가_든_인자를_넘기지_않는다() {
        // 평범한 값(한글, 띄어쓰기가 든 경로 포함)은 그대로 넘긴다
        java.util.List<String> ok = java.util.List.of("C:\\MG\\runner\\bin\\mergeguard-run.bat", "try", "--ref", "feature/coupon", "--repo", "C:\\Users\\김수빈\\바탕 화면\\shop");
        assertEquals(ok, Install.batSafe(ok));
        for (String bad : new String[] { "a&calc", "a|b", "a>b", "a<b", "a^b", "%PATH%", "a!b", "a\"b", "a\nb" }) {
            assertThrows(IllegalArgumentException.class, () -> Install.batSafe(java.util.List.of("x\\run.BAT", "try", "--ref", bad)), bad);
            assertThrows(IllegalArgumentException.class, () -> Install.batSafe(java.util.List.of("x\\mergeguard.cmd", bad)), bad);
        }
        // 배치 파일이 아니면(맥, 리눅스의 셸 스크립트, git.exe) 셸을 거치지 않으므로 그대로 둔다
        assertEquals(java.util.List.of("/app/mergeguard-run", "a&calc"), Install.batSafe(java.util.List.of("/app/mergeguard-run", "a&calc")));
    }
}
