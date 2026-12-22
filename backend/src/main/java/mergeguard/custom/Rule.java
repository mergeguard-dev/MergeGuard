package mergeguard.custom;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import mergeguard.verdict.ParseResult;
import tools.jackson.databind.JsonNode;

/**
 * 규칙 하나. 정해진 여섯 종류만 있고 코드나 식을 실행하지 않는다.
 * 다섯은 관측 표를 보고, succeeds는 연결 파일의 요청(steps) 하나가 받은 응답을 본다.
 * 모든 버전에 같은 규칙을 적용한다. whenFeature는 기능 하나만 받는다(둘을 받으면 병합본에서만 검사되어
 * MERGE_ONLY가 저절로 나오기 때문).
 *
 * @param table 볼 관측 표. succeeds는 표를 보지 않으므로 null
 * @param step  succeeds가 볼 요청의 이름(연결 파일 steps의 name). 나머지 종류는 null
 * @param right 비교할 값: 숫자, 문자열, "$입력이름", {"field":"같은 행의 필드"}
 */
public record Rule(String id, String title, Type type, String table, List<String> by, List<String> subject,
        String field, String aggregate, String op, JsonNode right, String values, String itemField, String start,
        String end, String whenFeature, String step) {

    public enum Type { unique, each, group, perInput, noOverlap, succeeds }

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
            Type.succeeds, Set.of("step"));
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
            return new ParseResult<>(null, List.of("type: unique, each, group, perInput, noOverlap, succeeds 중 하나"));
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
        if (type != Type.succeeds && (table == null || !Adapter.NAME.matcher(table).matches())) {
            err.add("table: 연결 파일 observe의 이름");
        }
        String step = Adapter.text(n, "step");
        if (type == Type.succeeds && (step == null || step.isBlank())) {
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
        return err.isEmpty()
                ? new ParseResult<>(new Rule(id, title, type, table, by, subject, Adapter.text(n, "field"), agg, op, right,
                        values, Adapter.text(n, "itemField"), Adapter.text(n, "start"), Adapter.text(n, "end"), when,
                        step), List.of())
                : new ParseResult<>(null, List.copyOf(err));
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
        if (type == Type.succeeds) {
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
