package mergeguard.custom;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.regex.Pattern;

import mergeguard.verdict.ParseResult;
import tools.jackson.databind.JsonNode;

/**
 * 규칙 하나. 정해진 종류만 있고 코드나 식을 실행하지 않는다.
 * 다섯은 관측 표를 보고, succeeds는 연결 파일의 요청(steps) 하나가 받은 응답을 본다.
 * refusalExpected로는 위반을 찾지 않는다(accept에 없는 거절이 통과를 막지 않게 할 뿐이다). 합친 결과에서만 거절된 요청을 사람이 보고 정상이라고 확인한 기록이다.
 * 모든 버전에 같은 규칙을 적용한다. whenFeature는 기능 하나만 받는다(둘을 받으면 병합본에서만 검사되어
 * MERGE_ONLY가 저절로 나오기 때문).
 *
 * @param table 볼 관측 표. succeeds는 표를 보지 않으므로 null
 * @param step  succeeds와 refusalExpected가 볼 요청의 이름(연결 파일 steps의 name). 나머지 종류는 null
 * @param seen  refusalExpected에서 사람이 확인한 상황. 나머지 종류는 null
 * @param right 비교할 값: 숫자, 문자열, "$입력이름", {"field":"같은 행의 필드"}
 */
public record Rule(String id, String title, Type type, String table, List<String> by, List<String> subject,
        String field, String aggregate, String op, JsonNode right, String values, String itemField, String start,
        String end, String whenFeature, String step, Seen seen) {

    public enum Type { unique, each, group, perInput, noOverlap, succeeds, refusalExpected;

        /** 관측 표를 보는 종류인지. 나머지 둘은 요청 하나를 본다. */
        boolean readsTable() {
            return this != succeeds && this != refusalExpected;
        }
    }

    /**
     * 사람이 확인한 거절 한 번의 상황. 하나라도 달라지면 확인하지 않은 일이므로 다시 알린다.
     *
     * @param caseId    입력의 caseId
     * @param setup     연결 파일과 입력 값의 지문. 같은 이름의 입력이라도 내용이 바뀌면 달라진다
     * @param a,b       합친 두 브랜치
     * @param responses BASE, A, B, MERGED가 받은 응답. 여러 번 보낸 요청이 거절되면 보낸 순서대로 모두 적는다
     * @param commits   확인할 때 A와 B의 커밋. 비교하지 않고, 그 뒤 코드가 바뀌었는지 알리는 데만 쓴다.
     *                  비교하면 CI에서는 확인한 기록을 대상 브랜치에 넣는 순간 커밋이 달라져 언제나 맞지 않는다
     */
    public record Seen(String caseId, String setup, String a, String b, Map<String, String> responses, Map<String, String> commits) {
        public static final List<String> VERSIONS = List.of("BASE", "A", "B", "MERGED");

        /** 커밋을 뺀 나머지가 모두 같은지. 합치는 순서만 바뀐 것은 같은 상황이다. */
        public boolean same(Seen o) {
            return alike(o) || alike(o.swap());
        }

        /**
         * 같은 상황이지만 확인한 뒤 코드가 바뀐 브랜치의 이름.
         *
         * @param sameCode (확인할 때 커밋, 지금 커밋)의 코드가 같은지. 커밋이 다를 때만 묻는다. 알 수 없으면 false여야 한다
         */
        public List<String> changedSince(Seen now, BiPredicate<String, String> sameCode) {
            Seen o = alike(now) ? now : now.swap();
            List<String> out = new ArrayList<>();
            if (moved(commits.get("A"), o.commits.get("A"), sameCode)) {
                out.add(a);
            }
            if (moved(commits.get("B"), o.commits.get("B"), sameCode)) {
                out.add(b);
            }
            return out;
        }

        private static boolean moved(String then, String now, BiPredicate<String, String> sameCode) {
            return !then.equals(now) && !sameCode.test(then, now);
        }

        private boolean alike(Seen o) {
            return caseId.equals(o.caseId) && setup.equals(o.setup) && a.equals(o.a) && b.equals(o.b) && responses.equals(o.responses);
        }

        private Seen swap() {
            return new Seen(caseId, setup, b, a, swapped(responses), Map.of("A", commits.get("B"), "B", commits.get("A")));
        }

        private static Map<String, String> swapped(Map<String, String> r) {
            return Map.of("BASE", r.get("BASE"), "A", r.get("B"), "B", r.get("A"), "MERGED", r.get("MERGED"));
        }
    }

    static final Map<String, String> OPS = Map.of("==", "과(와) 같아야 한다", "!=", "과(와) 달라야 한다", ">=", " 이상이어야 한다",
            "<=", " 이하여야 한다", ">", "보다 커야 한다", "<", "보다 작아야 한다");
    private static final Pattern ID = Pattern.compile("^[A-Z][A-Z0-9_]{0,59}$");
    private static final Pattern FIELD = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,59}$");
    private static final Set<String> COMMON = Set.of("id", "title", "type", "whenFeature");
    private static final Map<Type, Set<String>> REQUIRED = Map.of(
            Type.unique, Set.of("table", "by"),
            Type.each, Set.of("table", "subject", "field", "op", "right"),
            Type.group, Set.of("table", "by", "aggregate", "op", "right"),
            Type.perInput, Set.of("table", "values", "field", "op", "right"),
            Type.noOverlap, Set.of("table", "by", "subject", "start", "end"),
            Type.succeeds, Set.of("step"),
            Type.refusalExpected, Set.of("step", "seen"));
    private static final Map<Type, Set<String>> OPTIONAL = Map.of(Type.group, Set.of("field"), Type.perInput, Set.of("itemField"));

    public static ParseResult<Rule> parse(JsonNode n) {
        if (n == null || !n.isObject()) {
            return new ParseResult<>(null, List.of("규칙은 객체여야 한다"));
        }
        List<String> err = new ArrayList<>();
        Type type = null;
        for (Type t : Type.values()) {
            if (t.name().equals(Adapter.text(n, "type"))) {
                type = t;
            }
        }
        if (type == null) {
            return new ParseResult<>(null, List.of("type: unique, each, group, perInput, noOverlap, succeeds, refusalExpected 중 하나"));
        }
        Set<String> need = REQUIRED.get(type);
        Set<String> may = OPTIONAL.getOrDefault(type, Set.of());
        n.propertyNames().forEach(f -> {
            if (!COMMON.contains(f) && !need.contains(f) && !may.contains(f)) {
                err.add(f + ": 이 종류의 규칙에 없는 필드");
            }
        });
        need.stream().sorted().filter(f -> !n.has(f)).forEach(f -> err.add(f + ": 필수 필드 누락"));
        String id = Adapter.text(n, "id");
        if (id == null || !ID.matcher(id).matches()) {
            err.add("id: 대문자·숫자·_ 60자 이하 (예 PAY_NOT_NEGATIVE)");
        }
        String title = Adapter.text(n, "title");
        if (title == null || title.isBlank() || title.length() > 200) {
            err.add("title: 200자 이하 설명이 필요하다");
        }
        String table = Adapter.text(n, "table");
        if (type.readsTable() && (table == null || !Adapter.NAME.matcher(table).matches())) {
            err.add("table: 연결 파일 observe의 이름");
        }
        String step = Adapter.text(n, "step");
        if (!type.readsTable() && (step == null || step.isBlank())) {
            err.add("step: 연결 파일 steps의 이름(name)");
        }
        List<String> by = fields(n, "by", err);
        List<String> subject = fields(n, "subject", err);
        for (String f : List.of("field", "itemField", "start", "end")) {
            String v = Adapter.text(n, f);
            if (n.has(f) && (v == null || !FIELD.matcher(v).matches())) {
                err.add(f + ": 필드 이름 형식이 아니다");
            }
        }
        String agg = Adapter.text(n, "aggregate");
        if (n.has("aggregate") && !"count".equals(agg) && !"sum".equals(agg)) {
            err.add("aggregate: count 또는 sum");
        }
        if ("sum".equals(agg) && !n.has("field")) {
            err.add("field: sum에는 더할 필드가 필요하다");
        }
        String op = Adapter.text(n, "op");
        if (n.has("op") && (op == null || !OPS.containsKey(op))) {
            err.add("op: ==, !=, >=, <=, >, < 중 하나");
        }
        JsonNode right = n.get("right");
        if (right != null) {
            boolean fieldRef = right.isObject() && right.size() == 1 && Adapter.text(right, "field") != null;
            boolean okText = right.isString() && (!right.asString().startsWith("$")
                    || References.REF.matcher(right.asString()).matches());
            if (!right.isNumber() && !okText && !(fieldRef && type == Type.each)) {
                err.add("right: 숫자, 문자열, \"$입력이름\"" + (type == Type.each ? ", {\"field\":\"…\"}" : "") + " 중 하나");
            }
        }
        String values = Adapter.text(n, "values");
        if (n.has("values") && (values == null || !References.REF.matcher(values).matches())) {
            err.add("values: \"$입력이름\" 형식");
        }
        String when = Adapter.text(n, "whenFeature");
        if (n.has("whenFeature") && (when == null || !Adapter.NAME.matcher(when).matches())) {
            err.add("whenFeature: 기능 이름 하나");
        }
        Seen seen = null;
        if (type == Type.refusalExpected) {
            if (when != null) {
                err.add("whenFeature: refusalExpected에는 쓰지 않는다");
            }
            seen = seen(n.path("seen"), err);
        }
        return err.isEmpty()
                ? new ParseResult<>(new Rule(id, title, type, table, by, subject, Adapter.text(n, "field"), agg, op, right,
                        values, Adapter.text(n, "itemField"), Adapter.text(n, "start"), Adapter.text(n, "end"), when,
                        step, seen), List.of())
                : new ParseResult<>(null, List.copyOf(err));
    }

    private static final Pattern SETUP = Pattern.compile("^[0-9a-f]{16}$");
    private static final Pattern COMMIT = Pattern.compile("^[0-9a-f]{40,64}$");
    private static final Pattern RESPONSE = Pattern.compile("^(SKIPPED|[1-5]\\d\\d(,[1-5]\\d\\d)*)$");
    /** 확인할 수 있는 거절. accept와 같은 범위다. 404와 5xx는 없는 주소나 고장일 수 있어 정상이라고 적어 둘 수 없다. */
    private static final Pattern REFUSED = Pattern.compile("^(2\\d\\d|4(?!04)\\d\\d)(,(2\\d\\d|4(?!04)\\d\\d))*$");

    private static Seen seen(JsonNode n, List<String> err) {
        Map<String, String> responses = new java.util.LinkedHashMap<>();
        for (String v : Seen.VERSIONS) {
            String r = Adapter.text(n.path("responses"), v);
            if (r == null || !RESPONSE.matcher(r).matches()) {
                err.add("seen.responses." + v + ": 그 버전이 받은 응답(예 \"201\", \"201,409\", \"SKIPPED\")");
            } else {
                responses.put(v, r);
            }
        }
        String merged = responses.get("MERGED");
        if (merged != null && !refusal(merged)) {
            err.add("seen.responses.MERGED: 404를 뺀 4xx 거절이 있어야 한다. 404와 5xx는 정상적인 거절로 확인할 수 없다");
        }
        String caseId = Adapter.text(n, "case");
        String setup = Adapter.text(n, "setup");
        String a = Adapter.text(n, "a");
        String b = Adapter.text(n, "b");
        if (caseId == null || a == null || b == null || caseId.isBlank() || a.isBlank() || b.isBlank()) {
            err.add("seen: case(입력의 caseId), a, b(두 브랜치)가 필요하다");
        }
        if (setup == null || !SETUP.matcher(setup).matches()) {
            err.add("seen.setup: 점검 결과가 알려 준 16자리 값");
        }
        Map<String, String> commits = new java.util.LinkedHashMap<>();
        for (String v : List.of("A", "B")) {
            String c = Adapter.text(n.path("commits"), v);
            if (c == null || !COMMIT.matcher(c).matches()) {
                err.add("seen.commits." + v + ": 확인할 때 그 브랜치의 커밋 ID");
            } else {
                commits.put(v, c);
            }
        }
        n.propertyNames().stream().filter(f -> !Set.of("case", "setup", "a", "b", "responses", "commits").contains(f))
                .forEach(f -> err.add("seen." + f + ": 없는 필드"));
        return new Seen(caseId, setup, a, b, responses, commits);
    }

    /** 합친 결과의 응답이 정상적인 거절로 확인할 수 있는 것인지. 거절이 하나 이상이고 404나 5xx가 섞이지 않았다. */
    public static boolean refusal(String merged) {
        return REFUSED.matcher(merged).matches() && java.util.Arrays.stream(merged.split(",")).anyMatch(s -> s.startsWith("4"));
    }

    /** 판정에 쓰는 규칙인지. refusalExpected만 있으면 검사한 것이 없으므로 승인된 규칙이 없는 것과 같다. */
    public boolean judges() {
        return type != Type.refusalExpected;
    }

    /** 규칙 배열(승인된 규칙 파일)을 읽는다. */
    public static ParseResult<List<Rule>> parseAll(JsonNode array) {
        if (array == null || !array.isArray()) {
            return new ParseResult<>(null, List.of("규칙 파일은 배열이어야 한다"));
        }
        List<Rule> out = new ArrayList<>();
        List<String> err = new ArrayList<>();
        for (JsonNode n : array) {
            ParseResult<Rule> r = parse(n);
            if (r.ok()) {
                out.add(r.value());
            } else {
                err.addAll(r.errors());
            }
        }
        return err.isEmpty() ? new ParseResult<>(List.copyOf(out), List.of()) : new ParseResult<>(null, err);
    }

    /** 연결 파일과 맞는지. 비어 있으면 맞다. */
    public List<String> against(Adapter a) {
        List<String> err = new ArrayList<>();
        if (!type.readsTable()) {
            List<String> steps = a.steps().stream().map(Adapter.Step::name).toList();
            if (!steps.contains(step)) {
                err.add("step: " + step + "은(는) 연결 파일의 요청이 아니다. 쓸 수 있는 요청 " + steps);
            }
            return err;
        }
        List<String> tables = a.observe().stream().map(Adapter.Observe::name).toList();
        if (!tables.contains(table)) {
            err.add("table: " + table + "은(는) 관측 표가 아니다. 쓸 수 있는 표 " + tables);
        }
        return err;
    }

    /** 사람이 승인 전에 읽는 문장. 규칙의 실제 필드에서만 만든다. */
    public String readable() {
        String body = switch (type) {
            case unique -> table + "에서 (" + String.join(", ", by) + ") 조합은 한 번만 나와야 한다";
            case each -> table + "의 각 행에서 " + field + "은(는) " + side() + OPS.get(op);
            case group -> table + "을(를) (" + String.join(", ", by) + ")별로 묶었을 때 "
                    + ("sum".equals(aggregate) ? field + " 합계" : "행 수") + "는 " + side() + OPS.get(op);
            case perInput -> "입력 " + values + "의 각 대상" + (itemField == null ? "" : "(" + itemField + ")") + "에 대해 "
                    + table + "." + field + "이(가) 일치하는 행 수는 " + side() + OPS.get(op);
            case noOverlap -> table + "에서 (" + String.join(", ", by) + ")이(가) 같은 행끼리 " + start + "~" + end
                    + " 구간이 겹치면 안 된다 (맞닿는 것은 허용)";
            case succeeds -> "요청 \"" + step + "\"은(는) 보낼 때마다 성공(2xx)해야 한다. 거절(404를 뺀 4xx)되면 위반이다";
            case refusalExpected -> "입력 " + seen.caseId() + "(으)로 " + seen.a() + "와(과) " + seen.b() + "을(를) 합칠 때 요청 \"" + step
                    + "\"이(가) 거절되는 것은 정상이다. 확인한 응답: " + String.join(", ", Seen.VERSIONS.stream()
                            .map(v -> ("MERGED".equals(v) ? "합친 결과" : v) + " " + seen.responses().get(v)).toList())
                    + ". 입력, 연결 파일, 브랜치 이름, 응답 가운데 하나라도 달라지면 다시 알린다. 브랜치에 새 커밋이 들어와도 응답이 같으면"
                    + " 확인한 거절로 보고, 그 사이 코드가 바뀌었으면 그렇게 적는다(확인할 때 커밋 " + seen.commits().get("A").substring(0, 7) + ", "
                    + seen.commits().get("B").substring(0, 7) + "). 규칙 위반을 찾는 데는 쓰지 않는다";
        };
        return whenFeature == null ? body : whenFeature + " 기능이 켜진 버전에서: " + body;
    }

    private String side() {
        return right.isObject() ? "같은 행의 " + right.get("field").asString()
                : right.isString() && right.asString().startsWith("$") ? "입력 " + right.asString() : right.asString();
    }

    private static List<String> fields(JsonNode n, String name, List<String> err) {
        if (!n.has(name)) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (JsonNode f : n.get(name)) {
            if (!f.isString() || !FIELD.matcher(f.asString()).matches()) {
                err.add(name + ": 필드 이름 배열이어야 한다");
                return List.of();
            }
            out.add(f.asString());
        }
        if (out.isEmpty()) {
            err.add(name + ": 필드가 하나 이상 필요하다");
        }
        return List.copyOf(out);
    }
}
