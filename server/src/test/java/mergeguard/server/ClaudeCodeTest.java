package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 이 PC에 Claude Code가 있는지 보는 일. 진짜 claude는 부르지 않는다. */
class ClaudeCodeTest {
    @Test
    void 있으면_판과_쓰는_법을_준다() {
        List<List<String>> ran = new ArrayList<>();
        ClaudeCode cc = new ClaudeCode(Path.of("/opt/mergeguard/plugin"), false, cmd -> {
            ran.add(cmd);
            return "2.1.353 (Claude Code)\n";
        });
        Map<String, Object> v = cc.view();
        assertEquals(true, v.get("installed"));
        assertEquals("2.1.353", v.get("version"));
        assertEquals("claude --plugin-dir \"" + Path.of("/opt/mergeguard/plugin").resolve("mergeguard") + "\"", v.get("start"));
        assertEquals("/mergeguard:check", v.get("check"));
        assertEquals(List.of("claude", "--version"), ran.get(0));
        cc.view();
        assertEquals(1, ran.size(), "화면이 되풀이해 물어도 잠깐은 다시 부르지 않는다");
    }

    @Test
    void 없으면_운영체제에_맞는_설치_명령을_준다() {
        Map<String, Object> win = new ClaudeCode(Path.of("plugin"), true, cmd -> null).view();
        assertEquals(false, win.get("installed"));
        assertNull(win.get("version"));
        assertEquals("irm https://claude.ai/install.ps1 | iex", win.get("install"));
        Map<String, Object> unix = new ClaudeCode(Path.of("plugin"), false, cmd -> null).view();
        assertEquals("curl -fsSL https://claude.ai/install.sh | bash", unix.get("install"));
    }

    @Test
    void 이름만_같은_다른_프로그램은_Claude_Code로_보지_않는다() {
        assertFalse((Boolean) new ClaudeCode(Path.of("plugin"), false, cmd -> "some tool 1.2.3\n").view().get("installed"));
        assertTrue((Boolean) new ClaudeCode(Path.of("plugin"), true, cmd -> "2.0.1 (Claude Code)").view().get("installed"));
    }
}
