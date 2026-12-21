package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
}
