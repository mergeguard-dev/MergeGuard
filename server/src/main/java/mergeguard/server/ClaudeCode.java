package mergeguard.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 이 PC에 Claude Code가 있는지 본다. 연결 화면이 "있으니 바로 쓰는 법" 또는 "설치하고 로그인하는 법"을 보여 주는 데 쓴다.
 * MergeGuard는 Claude Code의 로그인을 대신 쓰지 않는다. 사용자가 자기 Claude Code 안에서 플러그인 명령을 직접 쓴다.
 * 그래서 여기서는 {@code claude --version}만 불러 보고, 로그인 정보나 설정 파일은 읽지 않는다.
 */
public class ClaudeCode {
    // 설치 명령 출처: https://code.claude.com/docs/en/setup (2026-12-22 확인)
    static final String INSTALL_WINDOWS = "irm https://claude.ai/install.ps1 | iex";
    static final String INSTALL_UNIX = "curl -fsSL https://claude.ai/install.sh | bash";
    private static final Pattern VERSION = Pattern.compile("(\\d+\\.\\d+\\.\\d+)");
    private static final long KEEP_NANOS = TimeUnit.SECONDS.toNanos(20);

    private final Path plugin;
    private final boolean windows;
    private final Function<List<String>, String> run;
    private String cached;
    private long cachedAt;
    private boolean looked;

    public ClaudeCode(Path plugin) {
        this(plugin, Install.WINDOWS, ClaudeCode::exec);
    }

    /** @param run 명령을 돌려 출력(없으면 null)을 주는 것. 테스트에서 바꾼다 */
    ClaudeCode(Path plugin, boolean windows, Function<List<String>, String> run) {
        this.plugin = plugin;
        this.windows = windows;
        this.run = run;
    }

    /** @return installed, version(있을 때), os, install(설치 명령), start(플러그인을 넣어 여는 명령), check(그 안에서 칠 명령) */
    public synchronized Map<String, Object> view() {
        if (!looked || System.nanoTime() - cachedAt > KEEP_NANOS) {
            cached = find();
            cachedAt = System.nanoTime();
            looked = true;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("installed", cached != null);
        if (cached != null) {
            m.put("version", cached);
        }
        m.put("os", windows ? "windows" : "unix");
        m.put("install", windows ? INSTALL_WINDOWS : INSTALL_UNIX);
        m.put("start", "claude --plugin-dir \"" + plugin.resolve("mergeguard") + "\"");
        m.put("check", "/mergeguard:check");
        return m;
    }

    private String find() {
        for (List<String> cmd : candidates()) {
            String out = run.apply(cmd);
            if (out != null) {
                Matcher v = VERSION.matcher(out);
                if (v.find() && out.toLowerCase(java.util.Locale.ROOT).contains("claude")) {
                    return v.group(1);
                }
            }
        }
        return null;
    }

    /** PATH의 claude, 그리고 공식 설치가 두는 자리(~/.local/bin). 서버를 켠 창의 PATH에 없을 수 있어 둘 다 본다. */
    private List<List<String>> candidates() {
        List<List<String>> out = new ArrayList<>();
        Path home = Path.of(System.getProperty("user.home", "."));
        if (windows) {
            out.add(List.of("cmd.exe", "/c", "claude", "--version"));
            Path exe = home.resolve(".local/bin/claude.exe");
            if (Files.isRegularFile(exe)) {
                out.add(List.of(exe.toString(), "--version"));
            }
        } else {
            out.add(List.of("claude", "--version"));
            Path bin = home.resolve(".local/bin/claude");
            if (Files.isExecutable(bin)) {
                out.add(List.of(bin.toString(), "--version"));
            }
        }
        return out;
    }

    private static String exec(List<String> cmd) {
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            p.getOutputStream().close();
            if (!p.waitFor(8, TimeUnit.SECONDS)) {
                return null;
            }
            byte[] b = p.getInputStream().readNBytes(4096);
            return p.exitValue() == 0 ? new String(b, StandardCharsets.UTF_8) : null;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            if (p != null) {
                p.destroyForcibly();
            }
        }
    }
}
