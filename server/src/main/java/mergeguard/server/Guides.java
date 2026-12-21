package mergeguard.server;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 오류 코드마다 왜 생겼는지와 할 일을 적은 고정된 안내(guides.json).
 * 화면도 같은 파일을 묶어 쓰므로 터미널과 화면이 같은 말을 한다. AI를 부르지 않는다.
 */
public final class Guides {
    private static final Map<String, JsonNode> BY_CODE = load();

    private Guides() {
    }

    private static Map<String, JsonNode> load() {
        try (InputStream in = Guides.class.getResourceAsStream("/guides.json")) {
            if (in == null) {
                return Map.of();
            }
            Map<String, JsonNode> m = new LinkedHashMap<>();
            for (JsonNode g : JsonMapper.builder().build().readTree(in).path("errors")) {
                m.put(g.path("code").asString(), g);
            }
            return m;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 안내가 있는 모든 코드 */
    public static java.util.Set<String> codes() {
        return BY_CODE.keySet();
    }

    public static JsonNode find(String code) {
        return code == null ? null : BY_CODE.get(code);
    }

    /** 지금 이 프로그램이 도는 운영체제: mac, windows, linux */
    static String os() {
        String n = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return n.contains("win") ? "windows" : n.contains("mac") ? "mac" : "linux";
    }

    /** 따로 정하지 않았을 때 서버가 쓰는 포트 */
    static final String DEFAULT_PORT = "8080";

    /** 코드의 원인과 할 일을 줄로. 안내가 없는 코드는 빈 목록. 글 속의 포트는 기본 포트로 채운다 */
    public static List<String> lines(String code, String os) {
        return lines(code, os, DEFAULT_PORT);
    }

    /** 안내 글의 {port}를 실제 포트로, {otherPort}를 그 다음 포트로 바꾼다. 화면(web/src/guides/guides.ts)도 같은 규칙을 쓴다 */
    static String fill(String text, String port) {
        String next;
        try {
            next = String.valueOf(Integer.parseInt(port) + 1);
        } catch (NumberFormatException e) {
            port = DEFAULT_PORT;
            next = "8081";
        }
        return text.replace("{port}", port).replace("{otherPort}", next);
    }

    /** 주소(예: http://127.0.0.1:8081)의 포트. 적혀 있지 않거나 읽지 못하면 기본 포트 */
    static String portOf(String url) {
        if (url == null) {
            return DEFAULT_PORT;
        }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^[a-z]+://[^/]*:(\\d+)").matcher(url);
        return m.find() ? m.group(1) : DEFAULT_PORT;
    }

    /** 코드의 원인과 할 일을 줄로. 글 속의 포트는 port로 채운다 */
    public static List<String> lines(String code, String os, String port) {
        JsonNode g = find(code);
        if (g == null) {
            return List.of();
        }
        List<String> out = new java.util.ArrayList<>();
        out.add("왜 생겼나: " + fill(g.path("cause").asString(), port));
        out.add("이렇게 하세요:");
        int i = 1;
        for (JsonNode s : g.path("steps")) {
            out.add("  " + i++ + ". " + fill(s.asString(), port));
        }
        for (JsonNode s : g.path("stepsByOs").path(os)) {
            out.add("  " + i++ + ". " + fill(s.asString(), port));
        }
        String href = g.path("action").path("href").asString("");
        if (!href.isEmpty()) {
            out.add("  " + g.path("action").path("label").asString() + ": " + href);
        }
        return out;
    }

    /** 터미널 명령이 오류 문장 아래에 붙이는 안내. 화면의 같은 안내 주소도 알려 준다 */
    static void print(PrintStream out, String code, String server) {
        List<String> lines = lines(code, os(), portOf(server));
        if (lines.isEmpty()) {
            return;
        }
        lines.forEach(out::println);
        // 서버에 닿지 못한 오류에는 열리지 않을 화면 주소를 붙이지 않는다
        if (server != null && !code.startsWith("START_")) {
            out.println("서버가 켜져 있으면 화면에서도 볼 수 있습니다: " + server + "/#/help/errors/" + code);
        }
    }
}
