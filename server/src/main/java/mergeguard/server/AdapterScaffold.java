package mergeguard.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 연결 파일의 뼈대를 만든다. 저장소의 소스를 글자로만 읽어 Spring의 주소 표시(@GetMapping 등)를 찾고,
 * 코드를 실행하거나 빌드하지 않는다. 찾은 것은 출발점일 뿐이라 본문과 예시 입력은 사람이 채운다.
 */
final class AdapterScaffold {
    /**
     * @param literal  주소 표시에 적힌 글자 그대로(예 "/{id}/cancel"). 그 주소가 있는 버전의 파일에만 나오는 글자로 쓴다. 없으면 null
     * @param bodyType 요청 본문(@RequestBody)의 타입 이름. 본문이 없거나 알아내지 못하면 null
     */
    record Endpoint(String method, String path, String file, String literal, String bodyType) {
        Endpoint(String method, String path, String file) {
            this(method, path, file, null, null);
        }
    }

    /** @param kind integer, number, boolean, string, array, object 가운데 하나 */
    record Field(String name, String kind) {
    }

    /** 자바: @RequestBody [@Valid] [final] 타입 이름, 코틀린: @RequestBody 이름: 타입 */
    private static final Pattern REQUEST_BODY = Pattern.compile(
            "@RequestBody\\s*(?:\\([^)]*\\)\\s*)?(?:@[\\w.]+(?:\\([^)]*\\))?\\s+)*(?:final\\s+)?(?:(?:[\\w.]+\\.)?([A-Z]\\w*)(?:<[^>]*>)?\\s+\\w+|\\w+\\s*:\\s*([A-Z]\\w*))");

    /**
     * 요청 본문 타입의 필드를 그 타입이 선언된 소스의 글에서 읽는다. record와 코틀린 data class는 괄호 안을, 클래스는 인스턴스 필드를 본다.
     * 코드를 실행하지 않는다. 읽지 못하면 빈 목록이고, 그때는 사람이 본문 칸을 채운다.
     */
    static List<Field> fields(String type, String src) {
        List<Field> out = new ArrayList<>();
        Matcher rec = Pattern.compile("\\b(?:record|class)\\s+" + Pattern.quote(type) + "\\b\\s*(?:<[^>{(]*>)?\\s*\\(").matcher(src);
        if (rec.find()) {
            int depth = 1;
            int i = rec.end();
            StringBuilder cur = new StringBuilder();
            List<String> params = new ArrayList<>();
            int angle = 0;
            for (; i < src.length() && depth > 0; i++) {
                char c = src.charAt(i);
                if (c == '(') {
                    depth++;
                } else if (c == ')') {
                    depth--;
                    if (depth == 0) {
                        break;
                    }
                } else if (c == '<') {
                    angle++;
                } else if (c == '>') {
                    angle--;
                }
                if (c == ',' && depth == 1 && angle == 0) {
                    params.add(cur.toString());
                    cur.setLength(0);
                } else {
                    cur.append(c);
                }
            }
            params.add(cur.toString());
            for (String raw : params) {
                // 표시(@NotNull, @Min(1) 등)와 기본값을 떼고 타입과 이름만 남긴다
                String p = raw.replaceAll("@[\\w.:]+(\\([^)]*\\))?", " ").replaceAll("=.*$", "").strip();
                Matcher kt = Pattern.compile("^(?:(?:private|public|internal|override)\\s+)*(?:val|var)\\s+(\\w+)\\s*:\\s*(.+)$", Pattern.DOTALL).matcher(p);
                Matcher java = Pattern.compile("^(?:final\\s+)?(.+?)\\s+(\\w+)$", Pattern.DOTALL).matcher(p);
                if (kt.matches()) {
                    out.add(new Field(kt.group(1), kind(kt.group(2))));
                } else if (java.matches()) {
                    out.add(new Field(java.group(2), kind(java.group(1))));
                }
            }
            return out;
        }
        Matcher cls = Pattern.compile("\\bclass\\s+" + Pattern.quote(type) + "\\b[^{]*\\{").matcher(src);
        if (cls.find()) {
            int depth = 1;
            int i = cls.end();
            StringBuilder top = new StringBuilder();
            for (; i < src.length() && depth > 0; i++) {
                char c = src.charAt(i);
                if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                } else if (depth == 1) {
                    top.append(c);
                }
                if (depth == 1 && c == '}') {
                    top.append(';');
                }
            }
            Matcher f = Pattern.compile("(?:^|[;\\n])\\s*(?:@[\\w.]+(?:\\([^)]*\\))?\\s+)*(?:(?:private|protected|public)\\s+)?((?:final\\s+)?)([\\w.]+(?:<[^;=()]*>)?(?:\\[])?)\\s+(\\w+)\\s*(?:=[^;]*)?;")
                    .matcher(top);
            while (f.find()) {
                String t = f.group(2);
                if (!Set.of("return", "static", "import", "package", "throw", "new").contains(t) && !f.group(0).contains("static ")) {
                    out.add(new Field(f.group(3), kind(t)));
                }
            }
        }
        return out;
    }

    private static String kind(String type) {
        String t = type.strip().replaceAll("\\?$", "");
        String raw = t.replaceAll("<.*$", "").replaceAll("^.*\\.", "");
        if (t.endsWith("[]") || Set.of("List", "Set", "Collection", "Iterable", "ArrayList", "MutableList", "Array").contains(raw)) {
            return "array";
        }
        return switch (raw) {
            case "int", "long", "short", "byte", "Integer", "Long", "Short", "Byte", "BigInteger", "Int" -> "integer";
            case "double", "float", "Double", "Float", "BigDecimal", "Number" -> "number";
            case "boolean", "Boolean" -> "boolean";
            case "Map", "HashMap", "JsonNode", "ObjectNode", "Object", "Any" -> "object";
            default -> "string";
        };
    }

    /**
     * @param htmlOnly   JSON을 돌려주지 않는 화면용 컨트롤러에서 찾은 주소 수
     * @param projectDir 주소를 찾은 하위 프로젝트 폴더. 저장소 맨 위에서 빌드하면 null
     * @param choices    하위 프로젝트가 여럿이라 고르지 못했을 때 그 폴더들. 이때 endpoints는 비어 있다
     */
    record Scan(List<Endpoint> endpoints, int htmlOnly, String projectDir, List<String> choices) {
    }

    private static final Pattern CLASS_PREFIX = Pattern.compile("@RequestMapping\\s*\\(\\s*(?:(?:value|path)\\s*=\\s*)?\"([^\"]*)\"");
    private static final Pattern MAPPING = Pattern.compile(
            "@(Get|Post|Put|Patch|Delete)Mapping\\b\\s*(?:\\(\\s*(?:(?:value|path)\\s*=\\s*)?(?:\\{\\s*)?(?:\"([^\"]*)\")?)?");
    private static final Pattern VAR = Pattern.compile("\\{([A-Za-z][A-Za-z0-9_]*)(?::[^}]*)?}");
    private static final int MAX_FILES = 5000;

    private AdapterScaffold() {
    }

    /**
     * 작업 폴더의 어느 깊이에 있는 src/main이든 읽는다. 빌드 파일이 하위 폴더에만 있으면 그 폴더의 주소만 담는다:
     * 서로 다른 앱의 주소가 한 연결 파일에 섞이면 점검이 되지 않는다.
     *
     * @param wanted 사람이 고른 하위 프로젝트 폴더. 없으면 null이고, 고를 것이 하나뿐이면 그것으로 정한다
     */
    static Scan scan(Path repo, String wanted) throws IOException {
        List<String> all = ProjectFolders.files(repo);
        ProjectFolders folders = ProjectFolders.of(all);
        Map<String, List<Endpoint>> found = new TreeMap<>();
        Map<String, Integer> html = new HashMap<>();
        for (String f : all.stream().filter(ProjectFolders::mainSource).limit(MAX_FILES).toList()) {
            Path file = repo.resolve(f);
            if (Files.size(file) > 1_000_000) {
                continue;
            }
            String owner = wanted != null && f.startsWith(wanted + "/") ? wanted : folders.owner(f);
            String key = owner == null ? "" : owner;
            List<Endpoint> here = found.computeIfAbsent(key, k -> new ArrayList<>());
            html.merge(key, parse(f, new String(Files.readAllBytes(file), StandardCharsets.UTF_8), here), Integer::sum);
        }
        String dir = wanted == null ? "" : wanted;
        if (wanted == null && (!folders.root() || found.getOrDefault("", List.of()).isEmpty())) {
            List<String> withApi = folders.sub().stream().filter(d -> !found.getOrDefault(d, List.of()).isEmpty()).toList();
            // 주소를 찾은 폴더가 하나뿐이면 그것으로 정한다. 어디에도 없고 맨 위에서 빌드할 수 있으면 맨 위로 둔다
            List<String> choices = withApi.isEmpty() && !folders.root() ? folders.sub() : withApi;
            if (choices.size() > 1) {
                return new Scan(List.of(), html.values().stream().mapToInt(Integer::intValue).sum(), null, choices);
            }
            if (choices.size() == 1) {
                dir = choices.get(0);
            }
        }
        return new Scan(found.getOrDefault(dir, List.of()), html.getOrDefault(dir, 0), dir.isEmpty() ? null : dir, List.of());
    }

    /**
     * 소스 파일 하나의 글에서 JSON을 돌려주는 주소를 찾아 found에 더한다. 작업 폴더의 파일이든 다른 브랜치의 파일이든 글만 받는다.
     *
     * @return JSON을 돌려주지 않는 화면용 주소 수
     */
    static int parse(String file, String src, List<Endpoint> found) {
        if (!src.contains("Mapping")) {
            return 0;
        }
        int html = 0;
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
            Matcher body = REQUEST_BODY.matcher(src.substring(m.end(), end));
            found.add(new Endpoint(m.group(1).toUpperCase(java.util.Locale.ROOT), VAR.matcher(path).replaceAll("{$1}"), file,
                    m.group(2) == null || m.group(2).isEmpty() ? null : m.group(2),
                    body.find() ? (body.group(1) != null ? body.group(1) : body.group(2)) : null));
        }
        return html;
    }

    private static String join(String a, String b) {
        String p = ("/" + a + "/" + b).replaceAll("/+", "/");
        return p.length() > 1 && p.endsWith("/") ? p.substring(0, p.length() - 1) : p;
    }

    /** 찾은 주소로 만든 연결 파일 뼈대. GET(경로 변수 없음)은 관측, 나머지는 요청 단계가 된다. */
    static ObjectNode skeleton(Scan scan) {
        JsonMapper json = JsonMapper.builder().build();
        ObjectNode root = json.createObjectNode().put("schemaVersion", 1);
        if (scan.projectDir() != null) {
            root.put("projectDir", scan.projectDir());
        }
        ArrayNode steps = root.putArray("steps");
        ArrayNode observe = root.putArray("observe");
        Set<String> names = new HashSet<>();
        Set<String> inputs = new LinkedHashSet<>();
        for (Endpoint e : scan.endpoints()) {
            boolean hasVar = e.path().contains("{");
            if (e.method().equals("GET") && !hasVar) {
                observe.addObject().put("name", unique(lastWord(e.path()), names)).put("path", e.path());
            } else if (!e.method().equals("GET")) {
                ObjectNode s = steps.addObject().put("name", unique(e.method().toLowerCase(java.util.Locale.ROOT) + "_" + lastWord(e.path()), names))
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
