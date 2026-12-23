package mergeguard.server;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 연결 파일 초안을 AI 없이 소스에서 읽은 것만으로 만든다. 이 PC의 작은 모델은 주소, 입력 형식, 예시 값을 한 번에 맞춰 쓰지 못해서
 * (2026-12-22, 12-23 측정) 자동 준비가 먼저 이것을 만들어 연결 시험을 해 보고, 되지 않을 때만 모델에게 맡긴다.
 *
 * 만드는 모양은 하나다: 자료를 만드는 POST를 필요한 순서로 보내고, 두 브랜치가 더한 요청을 같은 자료에 보낸 뒤, 목록 GET을 읽는다.
 * 이 모양에 맞지 않으면 억지로 만들지 않고 이유를 돌려준다. 맞게 만들었는지는 연결 시험이, 쓸지는 사람이 정한다.
 */
final class SourceDraft {
    /**
     * @param adapter 만든 초안. 만들지 못했으면 null
     * @param note    만들었으면 어떤 상황인지, 못 만들었으면 그 이유
     */
    record Result(JsonNode adapter, String note) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern VAR = Pattern.compile("\\{([A-Za-z][A-Za-z0-9_]*)}");
    /** 클래스에 붙은 @Profile("이름"). "!dev"나 여러 이름은 하나로 정할 수 없어 읽지 않는다 */
    private static final Pattern PROFILE = Pattern.compile("(?m)^@Profile\\(\\s*\"([A-Za-z0-9_-]{1,40})\"\\s*\\)");
    private static final Pattern NAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,39}$");
    /** 자료를 만드는 요청이 아닌 것. 로그인이 필요한 앱은 연결 시험에서 401로 드러나 모델이나 사람에게 넘어간다 */
    private static final Set<String> NOT_DATA = Set.of("login", "logout", "auth", "token", "signup", "register", "reset", "refresh");
    private static final int MAX_CREATORS = 4;
    private static final int MAX_ACTIONS = 6;
    private static final int MAX_OBSERVE = 6;

    /** 자료를 만드는 POST 하나. name은 자료의 이름(orders면 order) */
    private record Creator(String name, AdapterScan.Found at) {
        /** 본문에 글자 id가 있으면 우리가 정한 id를 보낸다. 없거나 숫자면 앱이 붙이는 것으로 보고 응답에서 꺼내 쓴다 */
        boolean ownId() {
            return at.body().stream().anyMatch(f -> f.name().equals("id") && f.kind().equals("string"));
        }
    }

    private record Action(AdapterScan.Found at, Creator target) {
    }

    private static final class Unfit extends RuntimeException {
        Unfit(String why) {
            super(why, null, false, false);
        }
    }

    private final Set<String> inputNames = new LinkedHashSet<>();
    private final ObjectNode props = JSON.createObjectNode();
    private final ObjectNode values = JSON.createObjectNode();

    private SourceDraft() {
    }

    /** @param projectDir 연결 파일에 적을 하위 프로젝트 폴더. 저장소 맨 위의 프로젝트면 null */
    static Result read(Path repo, String a, String b, String projectDir) {
        AdapterScan.Result scan = AdapterScan.scan(repo, List.of(a, b), projectDir);
        String dir = projectDir != null || scan.rootBuild() ? projectDir : scan.projectDirs().size() == 1 ? scan.projectDirs().get(0) : null;
        List<AdapterScan.Found> found = scan.endpoints().stream().filter(e -> java.util.Objects.equals(e.projectDir(), dir)).toList();
        boolean refuses;
        Map<String, String> profiles = new LinkedHashMap<>();
        try (GitReader git = new GitReader(repo)) {
            String ca = git.commit(a).orElseThrow();
            String cb = git.commit(b).orElseThrow();
            String base = git.base(ca, cb).orElse(null);
            for (AdapterScan.Found e : found) {
                if (e.branches().size() == 2 && (base == null || !has(git, base, e))) {
                    return new Result(null, "두 브랜치에만 있고 공통 조상에 없는 주소가 있음: " + e.method() + " " + e.path());
                }
            }
            refuses = !git.grep(ca, "CONFLICT|409", "src/main").isEmpty() || !git.grep(cb, "CONFLICT|409", "src/main").isEmpty();
            for (AdapterScan.Found e : found) {
                Matcher m = PROFILE.matcher(git.file(e.branches().contains(a) ? ca : cb, e.file()).orElse(""));
                if (m.find()) {
                    profiles.put(e.file(), m.group(1));
                }
            }
        }
        return withProfile(make(found, a, b, dir, refuses), found, profiles);
    }

    /**
     * 초안이 쓰는 주소 가운데 어떤 Spring 프로필에서만 켜지는 것이 있으면 그 프로필로 앱을 켜게 한다. 적지 않으면 그 주소가 404다.
     *
     * @param profiles 소스 파일 → 그 파일의 @Profile 이름
     */
    static Result withProfile(Result r, List<AdapterScan.Found> found, Map<String, String> profiles) {
        if (r.adapter() == null) {
            return r;
        }
        Set<String> used = new LinkedHashSet<>();
        r.adapter().path("observe").forEach(o -> used.add("GET " + o.path("path").asString()));
        Set<String> need = new LinkedHashSet<>();
        for (AdapterScan.Found e : found) {
            // 보내는 요청의 주소는 자리표시를 바꿔 적었으므로, 관측이 아닌 것은 모두 본다
            if (profiles.containsKey(e.file()) && (!e.method().equals("GET") && r.adapter().path("steps").toString().contains(e.path().replaceAll("\\{.*", ""))
                    || used.contains(e.method() + " " + e.path()))) {
                need.add(profiles.get(e.file()));
            }
        }
        if (need.size() > 1) {
            return new Result(null, "주소마다 켜지는 Spring 프로필이 달라 하나로 정하지 못함: " + String.join(", ", need));
        }
        if (need.isEmpty()) {
            return r;
        }
        String profile = need.iterator().next();
        ((ObjectNode) r.adapter()).put("profile", profile);
        return new Result(r.adapter(), r.note() + " 쓰는 주소가 " + profile + " 프로필에서만 켜져 그 프로필로 띄웁니다.");
    }

    private static boolean has(GitReader git, String ref, AdapterScan.Found e) {
        List<AdapterScaffold.Endpoint> l = new ArrayList<>();
        git.file(ref, e.file()).ifPresent(src -> AdapterScaffold.parse(e.file(), src, l));
        return l.stream().anyMatch(x -> x.method().equals(e.method()) && x.path().equals(e.path()));
    }

    /** @param refuses 앱의 코드가 409로 거절하는지. 그러면 되풀이해 보내는 요청에서 409를 정상적인 거절로 둔다 */
    static Result make(List<AdapterScan.Found> found, String a, String b, String projectDir, boolean refuses) {
        try {
            return new SourceDraft().build(found, a, b, projectDir, refuses);
        } catch (Unfit e) {
            return new Result(null, e.getMessage());
        }
    }

    private Result build(List<AdapterScan.Found> found, String a, String b, String projectDir, boolean refuses) {
        Map<String, Creator> creators = new LinkedHashMap<>();
        for (AdapterScan.Found e : found) {
            if (e.method().equals("POST") && !e.path().contains("{") && e.feature() == null && e.branches().size() == 2 && !e.body().isEmpty()
                    && !NOT_DATA.contains(last(e.path()).toLowerCase(Locale.ROOT))) {
                creators.putIfAbsent(singular(last(e.path())), new Creator(singular(last(e.path())), e));
            }
        }
        List<Action> actions = new ArrayList<>();
        for (AdapterScan.Found e : found) {
            if (e.branches().size() == 1 && !e.method().equals("GET")) {
                if (e.feature() == null) {
                    throw new Unfit(e.path() + "이(가) 있는 버전을 가려낼 글자를 찾지 못함");
                }
                actions.add(new Action(e, target(e, creators)));
            }
        }
        if (actions.isEmpty()) {
            throw new Unfit("두 브랜치가 더한 요청(POST, PUT, PATCH, DELETE)이 없음");
        }
        if (actions.size() > MAX_ACTIONS) {
            throw new Unfit("두 브랜치가 더한 요청이 " + actions.size() + "개라 한 상황에 담기 어려움");
        }
        // 두 브랜치의 요청이 쓰는 자료와, 그 자료가 가리키는 자료(주문이면 상품)를 먼저 만든다
        List<Creator> order = new ArrayList<>();
        Set<Creator> targets = new LinkedHashSet<>();
        for (Action x : actions) {
            targets.add(x.target());
            add(x.target(), creators, order, new LinkedHashSet<>());
            for (AdapterScaffold.Field f : x.at().body()) {
                Creator other = ref(f, creators);
                if (other != null) {
                    add(other, creators, order, new LinkedHashSet<>());
                }
            }
        }
        if (order.size() > MAX_CREATORS) {
            throw new Unfit("먼저 만들 자료가 " + order.size() + "가지라 한 상황에 담기 어려움");
        }

        ObjectNode root = JSON.createObjectNode().put("schemaVersion", 1);
        if (projectDir != null) {
            root.put("projectDir", projectDir);
        }
        ArrayNode features = root.putArray("features");
        ArrayNode steps = root.putArray("steps");
        Set<String> stepNames = new LinkedHashSet<>();
        for (Creator c : order) {
            create(steps.addObject(), c, targets.contains(c), creators, targets, refuses, stepNames);
        }
        Map<AdapterScan.Feature, String> named = new LinkedHashMap<>();
        for (Action x : actions) {
            String name = named.computeIfAbsent(x.at().feature(), f -> {
                String n = unique(word(last(x.at().path())).toUpperCase(Locale.ROOT), new LinkedHashSet<>(named.values()));
                ObjectNode o = features.addObject().put("name", n).put("whenFile", f.whenFile());
                if (f.whenText() != null) {
                    o.put("whenText", f.whenText());
                }
                return n;
            });
            // A의 요청은 첫 자료에, B의 요청은 두 자료 모두에 보낸다. 같은 자료에서 만나는 경우와 따로 쓰는 경우가 한 예시에 다 들어간다
            act(steps.addObject(), x, name, x.at().branches().contains(a) ? 1 : 2, creators, targets, refuses, stepNames);
        }
        observe(root.putArray("observe"), found, order);

        ObjectNode schema = root.putObject("inputSchema").put("type", "object");
        ArrayNode required = schema.putArray("required");
        inputNames.forEach(required::add);
        schema.put("additionalProperties", false);
        schema.set("properties", props);
        root.putObject("exampleInput").put("caseId", "example").put("domain", "custom").set("values", values);
        return new Result(root, "소스에서 찾은 주소와 필드로 만든 초안입니다. 먼저 " + String.join(", ", order.stream().map(c -> c.at().path()).toList())
                + "에 자료를 만들고, " + a + "와 " + b + "가 더한 " + String.join(", ", actions.stream().map(x -> x.at().path()).toList())
                + "을(를) 같은 자료에 보냅니다. 예시 값과 값의 범위는 필드 이름으로 짐작한 것이니 확인해 주세요."
                + (refuses ? " 되풀이해 보내는 요청의 409는 정상적인 거절로 두었습니다." : ""));
    }

    /** 요청이 가리키는 자료: 주소에서 {id} 바로 앞의 이름, 없으면 본문의 orderId 같은 필드 */
    private static Creator target(AdapterScan.Found e, Map<String, Creator> creators) {
        Matcher m = VAR.matcher(e.path());
        if (m.find()) {
            if (m.find()) {
                throw new Unfit("자리표시가 둘 이상인 주소는 채울 값을 정하지 못함: " + e.path());
            }
            Creator c = creators.get(singular(last(e.path().substring(0, e.path().indexOf('{')))));
            if (c == null) {
                throw new Unfit(e.path() + "에 쓸 자료를 만드는 POST를 찾지 못함");
            }
            return c;
        }
        return e.body().stream().map(f -> ref(f, creators)).filter(java.util.Objects::nonNull).findFirst()
                .orElseThrow(() -> new Unfit(e.path() + "이(가) 어느 자료를 바꾸는지 알아내지 못함"));
    }

    /** 본문의 productId처럼 다른 자료를 가리키는 필드면 그 자료 */
    private static Creator ref(AdapterScaffold.Field f, Map<String, Creator> creators) {
        return f.name().length() > 2 && f.name().endsWith("Id") ? creators.get(f.name().substring(0, f.name().length() - 2).toLowerCase(Locale.ROOT)) : null;
    }

    private static void add(Creator c, Map<String, Creator> creators, List<Creator> out, Set<Creator> path) {
        if (out.contains(c)) {
            return;
        }
        if (!path.add(c)) {
            throw new Unfit("자료끼리 서로를 가리켜 만드는 순서를 정하지 못함: " + c.at().path());
        }
        for (AdapterScaffold.Field f : c.at().body()) {
            Creator parent = ref(f, creators);
            if (parent != null) {
                add(parent, creators, out, path);
            }
        }
        out.add(c);
    }

    /** many면 두 개를 만들고(요청들이 이 자료를 나눠 쓴다), 아니면 하나만 만들어 모두가 함께 쓴다 */
    private void create(ObjectNode step, Creator c, boolean many, Map<String, Creator> creators, Set<Creator> targets, boolean refuses, Set<String> stepNames) {
        step.put("name", unique("create " + c.name(), stepNames)).put("method", "POST").put("path", c.at().path());
        ObjectNode body = JSON.createObjectNode();
        if (!many) {
            for (AdapterScaffold.Field f : c.at().body()) {
                if (f.name().equals("id") && !c.ownId()) {
                    continue;
                }
                Creator other = ref(f, creators);
                if (other != null) {
                    body.put(f.name(), refTo(other, targets, null));
                    continue;
                }
                String name = input(f.name().equals("id") ? c.name() + "Id" : f.name(), c.name());
                props.set(name, f.name().equals("id") ? idSchema(c) : schema(f));
                values.set(name, f.name().equals("id") ? JSON.getNodeFactory().stringNode(id(c, 1)) : example(f, false, 1));
                body.put(f.name(), "$" + name);
            }
            if (!c.ownId()) {
                step.putObject("save").put(c.name() + "Id", "id");
            }
            step.set("body", body);
            return;
        }
        String list = input(plural(c.name()), "all");
        step.put("forEach", "$" + list);
        ObjectNode item = JSON.createObjectNode().put("type", "object");
        ArrayNode need = item.putArray("required");
        item.put("additionalProperties", false);
        ObjectNode fields = item.putObject("properties");
        ObjectNode[] ex = { JSON.createObjectNode(), JSON.createObjectNode() };
        // 앱이 id를 붙이면 우리끼리 부르는 이름(ref)을 두고, 응답의 id를 그 이름으로 저장한다. ref는 앱에 보내지 않는다
        String key = c.ownId() ? "id" : "ref";
        need.add(key);
        fields.set(key, idSchema(c));
        for (int i = 0; i < ex.length; i++) {
            ex[i].put(key, id(c, i + 1));
        }
        for (AdapterScaffold.Field f : c.at().body()) {
            if (f.name().equals("id")) {
                if (c.ownId()) {
                    body.put("id", "$item.id");
                }
                continue;
            }
            Creator other = ref(f, creators);
            if (other != null) {
                if (targets.contains(other)) {
                    itemRef(need, fields, ex, f.name(), other);
                }
                body.put(f.name(), refTo(other, targets, "item." + f.name()));
                continue;
            }
            if (f.name().equals("ref")) {
                throw new Unfit(c.at().path() + "의 본문에 ref 필드가 있어 이름이 겹침");
            }
            need.add(f.name());
            fields.set(f.name(), schema(f));
            for (int i = 0; i < ex.length; i++) {
                ex[i].set(f.name(), example(f, true, i + 1));
            }
            body.put(f.name(), "$item." + f.name());
        }
        if (!c.ownId()) {
            step.putObject("save").put(c.name() + "Id", "id");
            step.put("saveKey", "$item.ref");
        }
        step.set("body", body);
        if (refuses) {
            step.putArray("accept").add(409);
        }
        list(list, item, 1, ex);
    }

    private void act(ObjectNode step, Action x, String feature, int count, Map<String, Creator> creators, Set<Creator> targets, boolean refuses, Set<String> stepNames) {
        AdapterScan.Found e = x.at();
        Creator t = x.target();
        String word = word(last(e.path()));
        boolean inPath = e.path().contains("{");
        String verb = word.equalsIgnoreCase(plural(t.name())) || singular(word).equals(t.name()) ? e.method().toLowerCase(Locale.ROOT) + capital(t.name()) : word;
        step.put("name", unique(e.method().toLowerCase(Locale.ROOT) + " " + word, stepNames)).put("method", e.method());
        String list = input(plural(verb), "do");
        step.put("forEach", "$" + list);
        // 본문이 없으면 자료의 id만 늘어놓는다(["O1"]). 본문이 있으면 {order: "O1", amount: 3} 꼴이다
        boolean plain = e.body().isEmpty();
        String at = plain ? "item" : "item." + t.name();
        if (inPath) {
            step.put("path", VAR.matcher(e.path()).replaceAll(Matcher.quoteReplacement(t.ownId() ? "{" + at + "}" : "{saved." + t.name() + "Id[" + at + "]}")));
        } else {
            step.put("path", e.path());
        }
        ObjectNode item = plain ? idSchema(t) : JSON.createObjectNode().put("type", "object");
        JsonNode[] ex = new JsonNode[count];
        if (plain) {
            for (int i = 0; i < count; i++) {
                ex[i] = JSON.getNodeFactory().stringNode(id(t, i + 1));
            }
        } else {
            ArrayNode need = item.putArray("required");
            item.put("additionalProperties", false);
            ObjectNode fields = item.putObject("properties");
            ObjectNode[] rows = new ObjectNode[count];
            for (int i = 0; i < count; i++) {
                rows[i] = JSON.createObjectNode();
                ex[i] = rows[i];
            }
            itemRef(need, fields, rows, t.name(), t);
            ObjectNode body = JSON.createObjectNode();
            for (AdapterScaffold.Field f : e.body()) {
                Creator other = ref(f, creators);
                if (other != null) {
                    if (other != t && targets.contains(other)) {
                        itemRef(need, fields, rows, f.name(), other);
                    }
                    body.put(f.name(), refTo(other, targets, other == t ? at : "item." + f.name()));
                    continue;
                }
                if (fields.has(f.name())) {
                    throw new Unfit(e.path() + "의 본문 필드 " + f.name() + "이(가) 자료 이름과 겹침");
                }
                need.add(f.name());
                fields.set(f.name(), schema(f));
                for (ObjectNode row : rows) {
                    row.set(f.name(), example(f, true, 1));
                }
                body.put(f.name(), "$item." + f.name());
            }
            step.set("body", body);
        }
        step.put("feature", feature);
        if (refuses) {
            step.putArray("accept").add(409);
        }
        list(list, item, 0, ex);
    }

    private static void itemRef(ArrayNode need, ObjectNode fields, ObjectNode[] rows, String name, Creator to) {
        if (fields.has(name)) {
            throw new Unfit("필드 이름이 겹침: " + name);
        }
        need.add(name);
        fields.set(name, idSchema(to));
        for (int i = 0; i < rows.length; i++) {
            rows[i].put(name, id(to, i + 1));
        }
    }

    /** 다른 자료의 id를 본문에 쓰는 글. 하나만 만든 자료면 그것을, 여럿이면 항목이 고른 것을 쓴다 */
    private String refTo(Creator to, Set<Creator> targets, String itemPath) {
        if (targets.contains(to)) {
            if (itemPath == null) {
                throw new Unfit(to.at().path() + "의 자료 가운데 어느 것을 쓸지 정하지 못함");
            }
            return to.ownId() ? "$" + itemPath : "$saved." + to.name() + "Id[" + itemPath + "]";
        }
        return to.ownId() ? "$" + to.name() + "Id" : "$saved." + to.name() + "Id";
    }

    private void list(String name, JsonNode item, int min, JsonNode[] ex) {
        ObjectNode p = props.putObject(name).put("type", "array").put("minItems", min).put("maxItems", 10);
        p.set("items", item);
        ArrayNode l = values.putArray(name);
        for (JsonNode x : ex) {
            l.add(x);
        }
    }

    /** 결과로 읽을 목록. 만든 자료의 목록을 앞에 두고, 자료와 상관없어 보이는 것은 뺀다. */
    private static void observe(ArrayNode out, List<AdapterScan.Found> found, List<Creator> order) {
        Set<String> names = new LinkedHashSet<>();
        List<AdapterScan.Found> lists = found.stream().filter(e -> e.method().equals("GET") && !e.path().contains("{") && e.branches().size() == 2).toList();
        for (Creator c : order) {
            lists.stream().filter(e -> singular(last(e.path())).equals(c.name())).findFirst().ifPresent(e -> {
                if (out.size() < MAX_OBSERVE) {
                    out.addObject().put("name", unique(word(last(e.path())), names)).put("path", e.path());
                }
            });
        }
        if (out.isEmpty()) {
            throw new Unfit("만든 자료의 목록을 돌려주는 GET 주소를 찾지 못함");
        }
    }

    private static JsonNode schema(AdapterScaffold.Field f) {
        return switch (f.kind()) {
            case "integer" -> JSON.createObjectNode().put("type", "integer").put("minimum", counts(f.name()) ? 1 : 0).put("maximum", 1_000_000);
            case "number" -> JSON.createObjectNode().put("type", "number").put("minimum", 0).put("maximum", 1_000_000);
            case "boolean" -> JSON.createObjectNode().put("type", "boolean");
            case "string" -> JSON.createObjectNode().put("type", "string").put("minLength", 1).put("maxLength", 100);
            default -> throw new Unfit("본문 필드 " + f.name() + "의 안쪽 모양을 읽지 못함");
        };
    }

    private static JsonNode example(AdapterScaffold.Field f, boolean item, int n) {
        String name = f.name().toLowerCase(Locale.ROOT);
        return switch (f.kind()) {
            // 여럿이 나눠 쓰는 자료(재고 10)는 넉넉하게, 하나하나의 요청(수량 3, 2)은 작게 둔다. 두 브랜치가 함께 쓰는 첫 자료를 크게 두어
            // 거기서 생긴 어긋남이 둘째 자료의 변화에 묻히지 않게 한다
            case "integer", "number" -> JSON.getNodeFactory().numberNode(name.contains("price") ? 10_000 : name.contains("amount") ? 6_000 : item ? 4 - n : 10);
            case "boolean" -> JSON.getNodeFactory().booleanNode(true);
            default -> JSON.getNodeFactory().stringNode(name.contains("email") ? "user" + n + "@example.com"
                    : name.endsWith("at") || name.contains("time") ? "2030-01-01T1" + n + ":00:00" : name.contains("date") ? "2030-01-0" + n : f.name() + n);
        };
    }

    private static boolean counts(String field) {
        String n = field.toLowerCase(Locale.ROOT);
        return n.contains("qty") || n.contains("quantity") || n.contains("count");
    }

    private static ObjectNode idSchema(Creator c) {
        return JSON.createObjectNode().put("type", "string").put("pattern", "^" + c.name().substring(0, 1).toUpperCase(Locale.ROOT) + "[0-9]{1,3}$");
    }

    private static String id(Creator c, int n) {
        return c.name().substring(0, 1).toUpperCase(Locale.ROOT) + n;
    }

    private String input(String wanted, String prefix) {
        String name = inputNames.contains(wanted) ? prefix + capital(wanted) : wanted;
        if (!NAME.matcher(name).matches() || name.equals("item") || name.equals("saved")) {
            throw new Unfit("입력 이름으로 쓸 수 없는 이름: " + name);
        }
        return unique(name, inputNames);
    }

    private static String unique(String base, Set<String> used) {
        String name = base;
        for (int i = 2; !used.add(name); i++) {
            name = base + i;
        }
        return name;
    }

    private static String last(String path) {
        String word = "";
        for (String seg : path.split("/")) {
            if (!seg.isEmpty() && !seg.startsWith("{")) {
                word = seg;
            }
        }
        return word;
    }

    /** 주소 조각(use-coupon)을 이름(useCoupon)으로 */
    private static String word(String seg) {
        StringBuilder out = new StringBuilder();
        for (String p : seg.split("[^A-Za-z0-9]+")) {
            out.append(out.isEmpty() ? p : capital(p));
        }
        String w = out.toString().replaceAll("^[^A-Za-z]+", "");
        return w.isEmpty() ? "x" : w.length() > 28 ? w.substring(0, 28) : w;
    }

    private static String singular(String seg) {
        String w = word(seg).toLowerCase(Locale.ROOT);
        return w.endsWith("ies") && w.length() > 4 ? w.substring(0, w.length() - 3) + "y"
                : w.endsWith("sses") || w.endsWith("xes") || w.endsWith("ches") ? w.substring(0, w.length() - 2)
                : w.endsWith("s") && !w.endsWith("ss") && w.length() > 2 ? w.substring(0, w.length() - 1) : w;
    }

    private static String plural(String w) {
        return w.endsWith("s") ? w : w.endsWith("y") && w.length() > 2 && "aeiou".indexOf(w.charAt(w.length() - 2)) < 0 ? w.substring(0, w.length() - 1) + "ies" : w + "s";
    }

    private static String capital(String w) {
        return w.isEmpty() ? w : w.substring(0, 1).toUpperCase(Locale.ROOT) + w.substring(1);
    }
}
