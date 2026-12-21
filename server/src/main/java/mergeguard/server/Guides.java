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

    /** 코드의 원인과 할 일을 줄로. 안내가 없는 코드는 빈 목록 */
    public static List<String> lines(String code, String os) {
        JsonNode g = find(code);
        if (g == null) {
            return List.of();
        }
        List<String> out = new java.util.ArrayList<>();
        out.add("왜 생겼나: " + g.path("cause").asString());
        out.add("이렇게 하세요:");
        int i = 1;
        for (JsonNode s : g.path("steps")) {
            out.add("  " + i++ + ". " + s.asString());
        }
        for (JsonNode s : g.path("stepsByOs").path(os)) {
            out.add("  " + i++ + ". " + s.asString());
        }
        String href = g.path("action").path("href").asString("");
        if (!href.isEmpty()) {
            out.add("  " + g.path("action").path("label").asString() + ": " + href);
        }
        return out;
    }

    /** 터미널 명령이 오류 문장 아래에 붙이는 안내. 화면의 같은 안내 주소도 알려 준다 */
    static void print(PrintStream out, String code, String server) {
        List<String> lines = lines(code, os());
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
