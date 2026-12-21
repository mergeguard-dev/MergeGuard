package mergeguard.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 연결 파일의 뼈대를 만든다. 저장소의 소스를 글자로만 읽어 Spring의 주소 표시(@GetMapping 등)를 찾고,
 * 코드를 실행하거나 빌드하지 않는다. 찾은 것은 출발점일 뿐이라 본문과 예시 입력은 사람이 채운다.
 */
final class AdapterScaffold {
    record Endpoint(String method, String path, String file) {
    }

    /** @param htmlOnly JSON을 돌려주지 않는 화면용 컨트롤러에서 찾은 주소 수 */
    record Scan(List<Endpoint> endpoints, int htmlOnly) {
    }

    private static final Pattern CLASS_PREFIX = Pattern.compile("@RequestMapping\\s*\\(\\s*(?:(?:value|path)\\s*=\\s*)?\"([^\"]*)\"");
    private static final Pattern MAPPING = Pattern.compile(
            "@(Get|Post|Put|Patch|Delete)Mapping\\b\\s*(?:\\(\\s*(?:(?:value|path)\\s*=\\s*)?(?:\\{\\s*)?(?:\"([^\"]*)\")?)?");
    private static final Pattern VAR = Pattern.compile("\\{([A-Za-z][A-Za-z0-9_]*)(?::[^}]*)?}");
    private static final int MAX_FILES = 5000;

    private AdapterScaffold() {
    }

    static Scan scan(Path repo) throws IOException {
        List<Endpoint> found = new ArrayList<>();
        int html = 0;
        Path root = repo.resolve("src/main");
        if (!Files.isDirectory(root)) {
            return new Scan(found, 0);
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root, 30)) {
            files = walk.filter(p -> p.toString().endsWith(".java") || p.toString().endsWith(".kt"))
                    .filter(Files::isRegularFile).sorted().limit(MAX_FILES).toList();
        }
        for (Path f : files) {
            if (Files.size(f) > 1_000_000) {
                continue;
            }
            String src = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
            if (!src.contains("Mapping")) {
                continue;
            }
            boolean json = src.contains("@RestController");
            int classAt = Math.max(src.indexOf("class "), 0);
            Matcher prefix = CLASS_PREFIX.matcher(src.substring(0, classAt));
            String base = prefix.find() ? prefix.group(1) : "";
            Matcher m = MAPPING.matcher(src);
            while (m.find()) {
                // 화면용 컨트롤러라도 그 메서드에 @ResponseBody가 붙어 있으면 JSON을 돌려준다.
                // 그 메서드의 표시와 선언부만 본다: 앞쪽은 직전 문장이나 블록의 끝부터, 뒤쪽은 메서드 몸통이 시작하기 전까지.
                int start = Math.max(Math.max(src.lastIndexOf('}', m.start()), src.lastIndexOf(';', m.start())),
                        src.lastIndexOf('{', m.start())) + 1;
                int brace = src.indexOf('{', m.end());
                int end = brace < 0 ? src.length() : brace;
                boolean methodJson = json || src.substring(start, end).contains("@ResponseBody");
                if (!methodJson) {
                    html++;
                    continue;
                }
                String path = join(base, m.group(2) == null ? "" : m.group(2));
                found.add(new Endpoint(m.group(1).toUpperCase(), VAR.matcher(path).replaceAll("{$1}"),
                        repo.relativize(f).toString().replace('\\', '/')));
            }
        }
        return new Scan(found, html);
    }

    private static String join(String a, String b) {
        String p = ("/" + a + "/" + b).replaceAll("/+", "/");
        return p.length() > 1 && p.endsWith("/") ? p.substring(0, p.length() - 1) : p;
    }

    /** 찾은 주소로 만든 연결 파일 뼈대. GET(경로 변수 없음)은 관측, 나머지는 요청 단계가 된다. */
    static ObjectNode skeleton(Scan scan) {
        JsonMapper json = JsonMapper.builder().build();
        ObjectNode root = json.createObjectNode().put("schemaVersion", 1);
        ArrayNode steps = root.putArray("steps");
        ArrayNode observe = root.putArray("observe");
        Set<String> names = new HashSet<>();
        Set<String> inputs = new LinkedHashSet<>();
        for (Endpoint e : scan.endpoints()) {
            boolean hasVar = e.path().contains("{");
            if (e.method().equals("GET") && !hasVar) {
                observe.addObject().put("name", unique(lastWord(e.path()), names)).put("path", e.path());
            } else if (!e.method().equals("GET")) {
                ObjectNode s = steps.addObject().put("name", unique(e.method().toLowerCase() + "_" + lastWord(e.path()), names))
                        .put("method", e.method()).put("path", e.path());
                if (!e.method().equals("DELETE")) {
                    s.putObject("body");
                }
                Matcher v = VAR.matcher(e.path());
                while (v.find()) {
                    inputs.add(v.group(1));
                }
            }
        }
        root.putObject("inputSchema").put("type", "object");
        ObjectNode values = root.putObject("exampleInput").put("caseId", "example").put("domain", "custom").putObject("values");
        inputs.forEach(i -> values.put(i, "1"));
        return root;
    }

    private static String lastWord(String path) {
        String word = "root";
        for (String seg : path.split("/")) {
            if (!seg.isEmpty() && !seg.startsWith("{")) {
                word = seg;
            }
        }
        String clean = word.replaceAll("[^A-Za-z0-9_]", "_").replaceAll("^[^A-Za-z]+", "");
        return clean.isEmpty() ? "x" : clean.length() > 28 ? clean.substring(0, 28) : clean;
    }

    private static String unique(String base, Set<String> used) {
        String name = base;
        for (int i = 2; !used.add(name); i++) {
            name = base + "_" + i;
        }
        return name;
    }
}
