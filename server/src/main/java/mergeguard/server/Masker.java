package mergeguard.server;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.node.StringNode;

/**
 * AI에 보내는 글에서 비밀번호, 토큰, 키로 보이는 값을 {@code [MASKED-1]} 같은 표시로 바꾼다.
 * 이름(password, secret, token …)에 붙은 값과 널리 쓰이는 키의 모양만 알아본다. 모든 비밀 값을 찾지는 못한다.
 * 같은 값에는 같은 표시를 쓴다. AI가 답에 그 표시를 적으면 그 값이 있어야 동작하는 자리(요청 본문, 시험 입력, 수정할 코드)에서만
 * 원래 값으로 되돌린다. 메모, 이유, 규칙 같은 글에는 표시를 남긴다. 되돌린 값은 {@link #echo}가 AI에 다시 나가지 않게 막는다.
 * 원래 값은 메모리에만 둔다. 프로젝트마다(자동 준비와 시험 입력 만들기는 한 번마다) 따로 만들어 쓴다.
 */
final class Masker {
    /** 표시가 하나라도 들어간 글에 붙이는 설명 */
    static final String HINT = "Values that look like passwords, tokens or keys were replaced with placeholders such as [MASKED-1]. "
            + "The same placeholder always stands for the same value. If a request body, header, path or test input needs that value, write the placeholder exactly as it is; it is put back on the user's machine. "
            + "Only values that appear in source code can be put back into an adapter or test input. Leave out values that appear only in configuration files; the app reads its own configuration.";

    private static final Pattern PLACEHOLDER = Pattern.compile("(\\[MASKED-\\d{1,6}])(\\n*)");

    // ---- 이름
    private static final String WORD = "(?:password|passwd|passphrase|pwd|secret|credential|token|(?-i:[a-z]Pw\\b|\\bpw\\b|[_-](?:pw|PW)\\b)"
            + "|(?:api|access|private|signing|encrypt(?:ion)?|master|jwt|hmac|aes|service|auth|account)[-_.]?key)";
    private static final String NAME = "[\\w.\\-\\[\\]]{0,80}?" + WORD + "[\\w.\\-\\[\\]]{0,60}";
    private static final String START = "(?<![\\w.\\-])";
    /** 이름에 비밀번호, 토큰이 들어 있어도 값은 비밀이 아닌 것(token-header, passwordMinLength …). AI가 읽어야 할 때가 많아 남긴다 */
    private static final Pattern HARMLESS = Pattern.compile("(?i)(?:header|prefix|type|name|url|uri|path|endpoint|expir\\w*|validity|ttl|seconds|minutes|hours|millis|days"
            + "|length|size|limit|count|max|min|enabled|required|param|parameter|field|column|message|msg|error|pattern|regex|label|title|description|class|format"
            + "|algorithm|version|exception|repository|provider|filter|encoder|file|id)[\"']?$");

    // ---- 따옴표 안의 값. diff에서는 줄 머리에 +나 -가 붙는다
    private static final String GAP = "(?:[ \\t]|\\r?\\n[+\\-]?){0,200}+";
    private static final String LITERAL = "(?:\"\"\"(?:(?!\"\"\")[\\s\\S]){0,4000}+\"\"\"|\"(?:\\\\.|[^\"\\\\\\r\\n]){0,4000}+\"|'(?:\\\\.|[^'\\\\\\r\\n]){0,4000}+')";
    private static final Pattern ASSIGNED = Pattern.compile("(?i)" + START + "(" + NAME + ")[\"']?" + GAP + "(?::" + GAP + "[\\w<>?.]{1,60}" + GAP + "(?==))?"
            + "(?:={1,3}|=>|!=|:|(?<=[\"']" + "[ \\t]{0,5}),|(?<=[\\w\\]][ \\t]{1,5})(?=[\"']))" + GAP + "(" + LITERAL + "(?:" + GAP + "\\+" + GAP + LITERAL + "){0,50})");
    private static final Pattern CALLED = Pattern.compile("(?i)" + START + "(" + NAME + ")\\(" + GAP + "(" + LITERAL + "(?:" + GAP + "[+,]" + GAP + LITERAL + "){0,20})");
    private static final Pattern COMPARES = Pattern.compile("(?i)(?:^|\\.)(?:encode|equals|equalsIgnoreCase|matches|contentEquals)$");
    private static final Pattern CONNECTION = Pattern.compile("(?i)getConnection\\([^;{}]{1,300}?,\\s*" + LITERAL + "\\s*,\\s*(" + LITERAL + ")\\s*\\)");
    private static final Pattern ESCAPED = Pattern.compile("(?i)\\\\\"(" + NAME + ")\\\\\"\\s*:\\s*\\\\\"([^\"\\\\]{1,2000})\\\\\"");
    private static final Pattern NAMED_VALUE = Pattern.compile("(?i)[\"'](" + NAME + ")[\"']\\s+value\\s*=\\s*(" + LITERAL + ")");
    private static final Pattern ONE_LITERAL = Pattern.compile(LITERAL);

    // ---- 따옴표 없는 값
    private static final String LINE = "(?im)^(?:@@[^@\\n]*@@ ?)?[ +\\-]?[ \\t]*(?:-[ \\t]+)?(?:(?:ENV|ARG|export|set)[ \\t]+)?";
    private static final Pattern CONFIG_LINE = Pattern.compile(LINE + "[\"']?(" + NAME + ")[\"']?[ \\t]*[:=][ \\t]*(\\S[^\\r\\n]*)");
    private static final Pattern CONFIG_PAIR = Pattern.compile(LINE + "[\"']?name[\"']?:[ \\t]*[\"']?(" + NAME + ")[\"']?[ \\t]*\\r?\\n[ +\\-]?[ \\t]*[\"']?value[\"']?:[ \\t]*(\\S[^\\r\\n]*)");
    private static final Pattern LOOSE = Pattern.compile("(?i)" + START + "(" + NAME + ")[\"']?[ \\t]*[:=][ \\t]*([^\\s\"'`,;&<>(){}\\[\\]$]{3,2000}+)");
    private static final Pattern COMMENT = Pattern.compile("(?im)(?:(?<!:)//|/\\*|^[ +\\-]?[ \\t]*\\*)[^\\r\\n]{0,300}?" + START + "(" + NAME + ")[ \\t]*[:=][ \\t]*([^\\s\"'`,;(){}]{3,2000}+)(?!\\()");
    private static final Pattern XML = Pattern.compile("(?i)<(" + NAME + ")>\\s*([^<\\s][^<]{0,2000})</");
    private static final Pattern QUERY = Pattern.compile("(?i)[?&;](" + NAME + ")=([^&\\s\"'<>;\\\\]{1,2000})");
    private static final Pattern DEFAULT = Pattern.compile("(?i)\\$\\{(" + NAME + "):-?([^}\\r\\n]{1,2000})}");

    // ---- 이름 없이 모양으로 아는 것. 묶음 1을 가린다
    private static final String KEY_TEXT = "[A-Za-z0-9/=+\\\\\"' \\t\\r\\n:,\\-]";
    private static final List<Pattern> SHAPES = List.of(
            Pattern.compile("-----BEGIN [A-Z0-9 ]{0,30}PRIVATE KEY(?: BLOCK)?-----(" + KEY_TEXT + "{1,20000}?(?=-----END )|" + KEY_TEXT + "{16,20000}+)"),
            // 키 파일의 가운데만 diff에 나온 때: 한 줄이 모두 긴 base64
            Pattern.compile("(?m)^[ +\\-]?[ \\t]*[\"']?([A-Za-z0-9+/]{60,}={0,2})(?:\\\\n)?[\"']?[ \\t]*\\+?\\r?$"),
            Pattern.compile("(?<![\\w-])((?:gh[pousr]_|github_pat_)[A-Za-z0-9_]{20,}|glpat-[\\w-]{16,}|(?:AKIA|ASIA)[0-9A-Z]{16}|AIza[\\w-]{30,}|GOCSPX-[\\w-]{16,}"
                    + "|ya29\\.[\\w-]{20,}|xox[abeoprs]-[A-Za-z0-9-]{10,}|sk-[A-Za-z0-9_-]{16,}|(?:sk|rk|pk)_(?:live|test)_[A-Za-z0-9]{10,}|whsec_[A-Za-z0-9+/=]{16,}"
                    + "|npm_[A-Za-z0-9]{30,}|SG\\.[\\w-]{16,}\\.[\\w-]{16,}|\\d{8,10}:[\\w-]{35}|eyJ[\\w-]{8,}\\.[\\w-]{4,}(?:\\.[\\w-]*)?)"),
            Pattern.compile("(\\$2[abxy]\\$\\d\\d\\$[./A-Za-z0-9]{53})"),
            Pattern.compile("hooks\\.slack\\.com/services/([\\w/]{10,})"),
            Pattern.compile("(?i)discord(?:app)?\\.com/api/webhooks/([\\w/-]{10,})"),
            Pattern.compile("(?i)\\b(?:Bearer|Basic)[ \\t]+((?=[A-Za-z+/=._~-]*\\d|[A-Za-z0-9+/=._~-]{20})[A-Za-z0-9+/=._~-]{8,})"),
            Pattern.compile("(?i)\\b(?:IDENTIFIED\\s+BY|PASSWORD)\\s+'([^'\\r\\n]{1,500})'"),
            // 주소 속 계정: scheme://user:password@host
            Pattern.compile("[A-Za-z][A-Za-z0-9+.\\-]{1,30}://[^\\s:/@\"'<>]{0,200}:([^\\s/@\"'<>]{1,500})@"));

    private static final Pattern NOT_A_SECRET = Pattern.compile("(?is)\\s*|null|nil|none|true|false|bearer\\s*|basic\\s*|\\*+|\\[MASKED-\\d+]"
            + "|\\$\\{[\\w.\\-]+(?::-?(?:\\[MASKED-\\d+])?)?}|\\$\\{\\{[^}]*}}|\\$\\w+(?:\\.\\w+)*|\\{\\{[^}]*}}|#\\{[^}]*}[,;]?|\\{[\\w.\\[\\]]*}|/(?:[A-Za-z_\\-{}]+/?)*|[|>][+\\-]?");

    /**
     * 값 끝의 주석(빈칸 뒤의 #부터 줄 끝까지)이 시작하는 자리. 없으면 -1.
     * 정규식 "\\s+#.*$"와 같은 자리를 찾되 글자를 한 번씩만 본다. 정규식은 # 없이 빈칸만 긴 줄에서 걸리는 시간이 길이의 제곱으로 늘었다.
     */
    static int commentTail(String v) {
        int n = v.length();
        int end = n; // 맨 끝의 줄바꿈 하나는 "$" 앞에 올 수 있다
        if (end > 0 && isLineEnd(v.charAt(end - 1))) {
            end -= end > 1 && v.charAt(end - 1) == '\n' && v.charAt(end - 2) == '\r' ? 2 : 1;
        }
        int lastLineEnd = -1; // 그 앞에 남은 마지막 줄바꿈. 주석은 그 뒤에서만 시작할 수 있다
        for (int i = end - 1; i >= 0; i--) {
            if (isLineEnd(v.charAt(i))) {
                lastLineEnd = i;
                break;
            }
        }
        int i = 0;
        while (i < n) {
            if (!isSpace(v.charAt(i))) {
                i++;
                continue;
            }
            int start = i;
            while (i < n && isSpace(v.charAt(i))) {
                i++;
            }
            if (i < n && v.charAt(i) == '#' && i > lastLineEnd) {
                return start;
            }
        }
        return -1;
    }

    /** 정규식의 \\s와 같다 */
    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == 0x0B || c == '\f' || c == '\r';
    }

    /** 정규식의 "."이 건너지 못하는 글자 */
    private static boolean isLineEnd(char c) {
        return c == '\n' || c == '\r' || c == 0x85 || c == 0x2028 || c == 0x2029;
    }
    /** 환경 변수의 기본값만 비밀이다. 변수 이름은 연결 파일의 env를 쓰는 데 필요하다 */
    private static final Pattern ENV_DEFAULT = Pattern.compile("(\\$\\{[\\w.\\-]+:-?)([^{}]+)}");
    private static final Pattern CODE = Pattern.compile("(?i).*\\.(?:java|kts?|gradle|groovy|scala|jsx?|tsx?|mjs|cjs|vue|py|go|rb|cs|c|cc|cpp|h|hpp|swift|php|rs|dart)");
    private static final Pattern DIFF_FILE = Pattern.compile("(?m)^(?=diff --git )");

    private final Map<String, String> tokens = new LinkedHashMap<>();
    private final Map<String, String> values = new LinkedHashMap<>();
    /** 소스 코드나 승인된 예시 입력에 있던 값. 설정 파일이나 로그에만 있던 값은 연결 파일과 시험 입력에 넣지 않는다 */
    private final Set<String> usable = new HashSet<>();
    /** 되돌린 값(글로 나타날 수 있는 모양마다) → 표시 */
    private final Map<String, String> restored = new LinkedHashMap<>();
    /** 표시를 되돌린 글 전체 → 되돌리기 전의 글 */
    private final Map<String, String> restoredTexts = new HashMap<>();
    private boolean code;
    private boolean trusted;

    /** 파일 하나. 확장자로 코드와 설정을 가른다: 코드에서는 따옴표 안의 값만, 설정에서는 따옴표 없는 값도 가린다 */
    synchronized String file(String path, String text) {
        if (!CODE.matcher(path).matches()) {
            return plain(text);
        }
        trusted = true;
        try {
            return code(text);
        } finally {
            trusted = false;
        }
    }

    /** git diff. 파일마다 {@link #file}처럼 가린다 */
    synchronized String diff(String diff) {
        StringBuilder out = new StringBuilder(diff.length());
        for (String part : DIFF_FILE.split(diff)) {
            int end = part.indexOf('\n');
            String head = (end < 0 ? part : part.substring(0, end)).strip().replaceAll("\"$", "");
            out.append(file(part.startsWith("diff --git ") ? head : "", part));
        }
        return known(out.toString());
    }

    /** 설정 파일, 로그처럼 코드가 아닌 글 */
    synchronized String plain(String text) {
        String t = common(text);
        t = named(CONFIG_PAIR, t);
        t = named(CONFIG_LINE, t);
        return named(LOOSE, t);
    }

    private String code(String text) {
        code = true;
        try {
            return named(COMMENT, common(text));
        } finally {
            code = false;
        }
    }

    private String common(String text) {
        String t = shapes(text);
        t = named(DEFAULT, t);
        t = named(QUERY, t);
        t = named(ESCAPED, t);
        t = named(XML, t);
        t = named(NAMED_VALUE, t);
        t = named(ASSIGNED, t);
        t = named(CALLED, t);
        return replace(CONNECTION, t, 1, m -> true);
    }

    /**
     * 이름을 보지 않고, 모양으로 아는 키와 앞에서 이미 가린 값만 가린다. 형식 자체를 읽어야 하는 글(연결 파일, 규칙, 도구의 답)에 쓴다.
     * 짧거나 숫자가 없는 값은 흔한 낱말일 수 있어 다른 자리에서 찾아 바꾸지 않는다.
     */
    synchronized String known(String text) {
        String t = shapes(text);
        for (Map.Entry<String, String> e : tokens.entrySet()) {
            String v = e.getKey();
            if (v.length() >= 8 && v.chars().anyMatch(Character::isDigit) && v.chars().anyMatch(Character::isLetter) && t.contains(v)) {
                t = Pattern.compile("(?<![\\w])" + Pattern.quote(v) + "(?![\\w])").matcher(t).replaceAll(Matcher.quoteReplacement(e.getValue()));
            }
        }
        return t;
    }

    /** 값이 든 JSON(관측 기록). 이름이 비밀번호 같은 필드의 글과, 모양으로 아는 키를 가린다. 받은 것은 바꾸지 않는다 */
    synchronized JsonNode json(JsonNode n) {
        return walk(n, null, (name, s) -> name != null && secretName(name) && !NOT_A_SECRET.matcher(s).matches() ? token(s) : again(known(s)));
    }

    /** 사람이 승인한 예시 입력. 가린 값을 시험 입력에 다시 쓸 수 있다 */
    synchronized JsonNode example(JsonNode n) {
        trusted = true;
        try {
            return json(n);
        } finally {
            trusted = false;
        }
    }

    /** 형식을 읽어야 하는 JSON(연결 파일, 규칙, 입력 형식). 가렸거나 되돌린 글과 똑같은 글만 다시 가린다 */
    synchronized JsonNode same(JsonNode n) {
        return walk(n, null, (name, s) -> again(s));
    }

    /** 도구의 답. 인용과 diff는 코드로 읽고, 되돌린 값은 글 속에 있어도 가린다 */
    synchronized JsonNode answer(JsonNode n) {
        return walk(json(n), null, (name, s) -> echo("diff".equals(name) ? diff(s) : "quote".equals(name) ? code(s) : s));
    }

    /**
     * 되돌린 값이 들어 있을 수 있는 글(형식 검사의 오류, 앱 로그, 도구의 답)에서 그 값을 다시 가린다. 짧거나 흔한 낱말이어도 가린다.
     * JSON이나 주소로 바뀐 모양도 본다. 한두 글자는 글 속에서 가려낼 수 없어 똑같은 글일 때만({@link #again}) 가린다.
     */
    synchronized String echo(String text) {
        String values = restored.keySet().stream().filter(v -> v.length() >= 3).sorted((x, y) -> y.length() - x.length())
                .map(v -> v.length() >= 6 ? Pattern.quote(v) : "(?<!\\w)" + Pattern.quote(v) + "(?!\\w)").collect(java.util.stream.Collectors.joining("|"));
        // 이미 있는 표시의 번호를 값으로 잘못 보지 않게 표시를 먼저 건너뛴다
        String t = values.isEmpty() ? text : Pattern.compile("\\[MASKED-\\d+]|" + values).matcher(text)
                .replaceAll(m -> Matcher.quoteReplacement(restored.getOrDefault(m.group(), m.group())));
        return again(t);
    }

    private String again(String s) {
        String before = restoredTexts.get(s);
        return before != null ? before : tokens.getOrDefault(s, s);
    }

    /** 표시를 모두 원래 값으로. 그 값이 있던 저장소에서 찾거나 고치는 데 쓴다(인용 확인, 관측 행 찾기, 수정안). 모르는 표시는 그대로 둔다 */
    synchronized JsonNode restore(JsonNode n) {
        return walk(n, null, (name, s) -> restore(s));
    }

    synchronized String restore(String s) {
        return restore(s, false);
    }

    /** 연결 파일. 앱에 보내는 값의 자리에서만, 소스 코드에 있던 값만 되돌린다. 단계 이름 같은 글에는 표시를 남긴다 */
    synchronized JsonNode adapter(JsonNode adapter) {
        return values(adapter, false);
    }

    /** 시험 입력. 소스 코드나 예시 입력에 있던 값만 되돌린다 */
    synchronized JsonNode input(JsonNode input) {
        return values(input, true);
    }

    /** 연결 파일에서 값이 동작에 쓰이는 필드. 그 아래는 모두 값으로 본다 */
    private static final Set<String> VALUE_FIELDS = Set.of("body", "resetBody", "headers", "env", "path", "resetPath", "readyPath", "exampleInput", "const", "enum", "default");

    private JsonNode values(JsonNode n, boolean inside) {
        if (n instanceof ObjectNode o) {
            ObjectNode out = o.objectNode();
            o.properties().forEach(e -> out.set(e.getKey(), values(e.getValue(), inside || VALUE_FIELDS.contains(e.getKey()))));
            return out;
        }
        if (n instanceof ArrayNode a) {
            ArrayNode out = a.arrayNode();
            a.forEach(x -> out.add(values(x, inside)));
            return out;
        }
        return inside && n.isString() ? StringNode.valueOf(restore(n.asString(), true)) : n;
    }

    /** 연결 파일의 값 자리에 되돌리지 못한 표시가 남았는지 */
    synchronized boolean leftover(JsonNode adapter) {
        boolean[] left = new boolean[1];
        JsonNode shown = values(adapter, false);
        find(shown, false, left);
        return left[0];
    }

    private static void find(JsonNode n, boolean inside, boolean[] left) {
        if (n instanceof ObjectNode o) {
            o.properties().forEach(e -> find(e.getValue(), inside || VALUE_FIELDS.contains(e.getKey()), left));
        } else if (n instanceof ArrayNode a) {
            a.forEach(x -> find(x, inside, left));
        } else if (inside && n.isString() && hasPlaceholder(n.asString())) {
            left[0] = true;
        }
    }

    /** @param asValue 앱에 보낼 값으로 쓴다: 쓸 수 있는 값만 되돌리고, 코드의 이스케이프(\\")를 푼다 */
    private String restore(String s, boolean asValue) {
        if (s.indexOf("[MASKED-") < 0) {
            return s;
        }
        String out = PLACEHOLDER.matcher(s).replaceAll(m -> {
            String raw = values.get(m.group(1));
            if (raw == null || asValue && !usable.contains(raw)) {
                return Matcher.quoteReplacement(m.group());
            }
            for (String form : List.of(raw, unescaped(raw))) {
                restored.put(form, m.group(1));
                restored.put(inJson(form), m.group(1));
                restored.put(java.net.URLEncoder.encode(form, java.nio.charset.StandardCharsets.UTF_8), m.group(1));
            }
            // 여러 줄 값은 가릴 때 줄 수를 맞추려고 빈 줄을 붙였다. 되돌릴 때는 그만큼 뺀다
            return Matcher.quoteReplacement((asValue ? unescaped(raw) : raw) + m.group(2).substring(Math.min(m.group(2).length(), lines(raw))));
        });
        if (!out.equals(s)) {
            restoredTexts.put(out, s);
        }
        return out;
    }

    private static String unescaped(String raw) {
        try {
            return raw.indexOf('\\') < 0 ? raw : raw.translateEscapes();
        } catch (IllegalArgumentException e) {
            return raw;
        }
    }

    private static String inJson(String s) {
        String quoted = StringNode.valueOf(s).toString();
        return quoted.substring(1, quoted.length() - 1);
    }

    static boolean hasPlaceholder(String s) {
        return s != null && PLACEHOLDER.matcher(s).find();
    }

    // ----------------------------------------------------------------

    private static final Pattern WHOLE_NAME = Pattern.compile("(?i)" + NAME);

    private static boolean secretName(String name) {
        return WHOLE_NAME.matcher(name).matches() && !HARMLESS.matcher(name).find();
    }

    private String shapes(String text) {
        String t = text;
        for (Pattern p : SHAPES) {
            t = replace(p, t, 1, m -> true);
        }
        return t;
    }

    private String named(Pattern p, String text) {
        Quotes quotes = new Quotes(text);
        return replace(p, text, 2, m -> {
            String name = m.group(1);
            if ((p == ASSIGNED || p == CALLED) && text.charAt(m.start(2)) == '"' && quotes.inside(m.start(1))
                    && !(text.charAt(m.start(1) - 1) == '"' && m.end(1) < text.length() && text.charAt(m.end(1)) == '"')) {
                return false; // 이름이 다른 글의 일부다("password =", "/oauth/token"). 뒤의 따옴표는 그 글을 닫는 것이다
            }
            if (p == ASSIGNED && !code && text.substring(m.end(1), m.start(2)).indexOf(',') >= 0) {
                return false; // JSON의 쉼표는 다음 필드로 넘어가는 자리다
            }
            if (p == CALLED) {
                // password("x"), setPassword("x"), passwordEncoder.encode("x")는 가리고 tokenStore.find("x")는 두다
                String last = name.substring(name.lastIndexOf('.') + 1);
                return COMPARES.matcher(name).find() || secretName(last);
            }
            return !HARMLESS.matcher(name).find();
        });
    }

    /** 자리가 그 줄의 큰따옴표 안인지. 앞에서 뒤로 한 번만 훑는다 */
    private static final class Quotes {
        private final String text;
        private int at;
        private boolean in;

        Quotes(String text) {
            this.text = text;
        }

        boolean inside(int pos) {
            for (; at < pos; at++) {
                char c = text.charAt(at);
                if (c == '\n') {
                    in = false;
                } else if (c == '\\') {
                    at++;
                } else if (c == '"' && !(at > 0 && at + 1 < text.length() && text.charAt(at - 1) == '\'' && text.charAt(at + 1) == '\'')) {
                    in = !in;
                }
            }
            return in;
        }
    }

    private String replace(Pattern p, String text, int group, Predicate<Matcher> when) {
        Matcher m = p.matcher(text);
        StringBuilder out = null;
        int from = 0;
        while (m.find()) {
            if (!when.test(m)) {
                continue;
            }
            String old = m.group(group);
            String now = value(p, old);
            if (!now.equals(old)) {
                out = out == null ? new StringBuilder(text.length()) : out;
                out.append(text, from, m.start(group)).append(now);
                from = m.end(group);
            }
        }
        return out == null ? text : out.append(text, from, text.length()).toString();
    }

    private String value(Pattern p, String v) {
        char first = v.charAt(0);
        if ((first == '"' || first == '\'') && p != CONFIG_LINE && p != CONFIG_PAIR) {
            return ONE_LITERAL.matcher(v).replaceAll(m -> Matcher.quoteReplacement(quoted(m.group())));
        }
        if (p == CONFIG_LINE || p == CONFIG_PAIR) {
            Matcher q = ONE_LITERAL.matcher(v);
            if (q.lookingAt()) {
                // 따옴표 뒤에 남는 것은 쉼표나 주석이다. 주석에 값이 또 적혀 있을 수 있어 쉼표와 닫는 괄호만 남긴다
                String rest = v.substring(q.end());
                return quoted(q.group()) + (rest.matches("[\\s,;}\\])]*") ? rest : "");
            }
            if (first == '{' || first == '[' && !PLACEHOLDER.matcher(v).lookingAt() || first == '&' || first == '!') {
                return v; // 안쪽 값은 LOOSE와 ASSIGNED가 본다
            }
            int comment = commentTail(v);
            String bare = v.startsWith("# ") ? "" : comment >= 0 ? v.substring(0, comment) : v.stripTrailing();
            Matcher env = ENV_DEFAULT.matcher(bare);
            if (env.matches()) {
                return env.group(1) + (NOT_A_SECRET.matcher(env.group(2)).matches() ? env.group(2) : token(env.group(2))) + "}";
            }
            return NOT_A_SECRET.matcher(bare).matches() ? v : token(bare);
        }
        if (p == LOOSE || p == COMMENT) {
            return NOT_A_SECRET.matcher(v).matches() || v.startsWith("//") ? v : token(v);
        }
        return NOT_A_SECRET.matcher(v).matches() ? v : token(v);
    }

    private String quoted(String literal) {
        int q = literal.startsWith("\"\"\"") && literal.length() >= 6 ? 3 : 1;
        String in = literal.substring(q, literal.length() - q);
        return NOT_A_SECRET.matcher(in).matches() ? literal : literal.substring(0, q) + token(in) + literal.substring(literal.length() - q);
    }

    /** 줄 수는 그대로 둔다(AI가 줄 번호로 근거를 적는다) */
    private String token(String masked) {
        String raw = PLACEHOLDER.matcher(masked).replaceAll(m -> Matcher.quoteReplacement(values.getOrDefault(m.group(1), m.group(1))));
        if (trusted) {
            usable.add(raw);
        }
        String t = tokens.computeIfAbsent(raw, k -> "[MASKED-" + (tokens.size() + 1) + "]");
        values.put(t, raw);
        return t + "\n".repeat(lines(raw));
    }

    private static int lines(String s) {
        return (int) s.chars().filter(c -> c == '\n').count();
    }

    private interface Change {
        String apply(String name, String text);
    }

    private static JsonNode walk(JsonNode n, String name, Change change) {
        if (n instanceof ObjectNode o) {
            ObjectNode out = o.objectNode();
            // 연결 파일의 save {"token": "data.accessToken"}은 비밀 값이 아니라 응답의 어디를 읽을지다
            o.properties().forEach(e -> out.set(e.getKey(), walk(e.getValue(), "save".equals(name) ? name : e.getKey(), change)));
            return out;
        }
        if (n instanceof ArrayNode a) {
            ArrayNode out = a.arrayNode();
            a.forEach(x -> out.add(walk(x, name, change)));
            return out;
        }
        return n != null && n.isString() ? StringNode.valueOf(change.apply(name, n.asString())) : n;
    }
}
