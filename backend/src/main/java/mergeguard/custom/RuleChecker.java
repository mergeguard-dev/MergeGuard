package mergeguard.custom;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import mergeguard.verdict.Violation;
import tools.jackson.databind.JsonNode;

/** 한 버전의 관측값에 규칙 하나를 적용한다. 필드가 없거나 형이 다르면 통과시키지 않고 예외로 알린다. */
final class RuleChecker {
    static final class InvalidObservation extends RuntimeException {
        InvalidObservation(String message) {
            super(message);
        }
    }

    private RuleChecker() {
    }

    static List<Violation> check(Rule r, JsonNode values, CustomObservation o) {
        if (r.type() == Rule.Type.succeeds) {
            return succeeds(r, o);
        }
        List<JsonNode> all = table(r, r.table(), o);
        try {
            List<JsonNode> rows = filter(all, r.where(), values);
            return switch (r.type()) {
                case unique -> unique(r, rows);
                case each -> each(r, rows, values);
                case group -> group(r, rows, values);
                case perInput -> perInput(r, rows, values);
                case noOverlap -> noOverlap(r, rows);
                case compare -> compare(r, rows, values, o);
                case succeeds, refusalExpected -> throw new IllegalStateException("표를 보지 않는 규칙");
            };
        } catch (InvalidObservation e) {
            if (e.getMessage().startsWith("규칙 ")) {
                throw e;
            }
            // 어느 규칙이 어느 표에서 막혔는지 알려야 규칙의 오타(없는 필드 이름)를 앱 탓으로 읽지 않는다
            throw new InvalidObservation("규칙 " + r.id() + ", 표 " + r.table() + ": " + e.getMessage());
        }
    }

    private static List<JsonNode> table(Rule r, String name, CustomObservation o) {
        Map<String, List<JsonNode>> tables = o.tables();
        List<JsonNode> rows = tables.get(name);
        if (rows == null) {
            throw new InvalidObservation("규칙 " + r.id() + ": 관측한 표에 " + name + " 없음"
                    + (tables.isEmpty() ? "" : ". 있는 표: " + String.join(", ", new java.util.TreeSet<>(tables.keySet()))));
        }
        return rows;
    }

    /** where의 조건이 모두 맞는 행만 남긴다. 조건이 없으면 받은 목록 그대로다. */
    private static List<JsonNode> filter(List<JsonNode> rows, List<Rule.Condition> where, JsonNode values) {
        if (where.isEmpty()) {
            return rows;
        }
        return rows.stream().filter(row -> where.stream().allMatch(c -> matches(row, c, values))).toList();
    }

    /**
     * 행이 조건에 맞는지. 조건의 필드가 행에 아예 없으면 규칙의 오타일 수 있으므로 걸러 내지 않고 알린다.
     * 값이 null인 필드는 "비어 있다"(value가 null인 조건)로만 맞고, 다른 값과 견주면 맞지 않는 행이다.
     */
    private static boolean matches(JsonNode row, Rule.Condition c, JsonNode values) {
        JsonNode left = row.get(c.field());
        if (left == null) {
            throw new InvalidObservation("where의 " + c.field() + " 필드가 없음"
                    + (row.isObject() ? ". 있는 필드: " + String.join(", ", row.propertyNames()) : ""));
        }
        if (c.value().isNull()) {
            return left.isNull() == c.op().equals("==");
        }
        if (c.value().isObject()) {
            // 같은 행의 다른 필드와 견준다. 한쪽이라도 비어 있으면 둘 다 비었을 때만 같고, 크기는 견줄 수 없으니 맞지 않는 행이다
            String name = c.value().get("field").asString();
            JsonNode other = row.get(name);
            if (other == null) {
                throw new InvalidObservation("where의 " + name + " 필드가 없음"
                        + (row.isObject() ? ". 있는 필드: " + String.join(", ", row.propertyNames()) : ""));
            }
            if (left.isNull() || other.isNull()) {
                boolean same = left.isNull() && other.isNull();
                return c.op().equals("==") ? same : c.op().equals("!=") && !same;
            }
            if (!left.isValueNode() || !other.isValueNode()) {
                throw new InvalidObservation("where의 " + c.field() + ", " + name + " 필드가 값이 아님");
            }
            return holdsBetween(left, other, c);
        }
        if (left.isNull()) {
            return c.op().equals("!=");
        }
        if (!left.isValueNode()) {
            throw new InvalidObservation("where의 " + c.field() + " 필드가 값이 아님");
        }
        JsonNode right = c.value();
        if (right.isString() && right.asString().startsWith("$")) {
            right = References.resolve(right.asString(), values, null);
            if (right == null || !right.isValueNode() || right.isNull()) {
                throw new InvalidObservation("입력에 " + c.value().asString() + " 값이 없음");
            }
        }
        return holdsBetween(left, right, c);
    }

    private static boolean holdsBetween(JsonNode left, JsonNode right, Rule.Condition c) {
        if (left.isNumber() && right.isNumber()) {
            return holds(left.decimalValue().compareTo(right.decimalValue()), c.op());
        }
        if (!c.op().equals("==") && !c.op().equals("!=") || left.isNumber() != right.isNumber()) {
            throw new InvalidObservation("where의 " + c.field() + " 값을 비교할 수 없음: " + left + " " + c.op() + " " + right);
        }
        return left.asString().equals(right.asString()) == c.op().equals("==");
    }

    /**
     * 두 표를 같은 대상끼리 견준다. 왼쪽(규칙의 표, 있으면 plus를 더한 값)과 오른쪽(other)을 by로 묶어 구하고,
     * 어느 한쪽에라도 나온 대상을 모두 본다. 한쪽에 행이 없는 대상의 값은 0이다(주문이 없는 상품의 주문 수량 합계는 0).
     * other 대신 right가 있으면 두 표의 값을 더한 것(plus)을 숫자나 입력값과 견준다.
     */
    private static List<Violation> compare(Rule r, List<JsonNode> rows, JsonNode values, CustomObservation o) {
        Map<String, BigDecimal> left = totals(rows, r.by(), r.aggregate(), r.field());
        Map<String, BigDecimal> plus = r.plus() == null ? Map.of() : side(r, r.plus(), values, o);
        // 숫자나 입력값과 견줄 때는 모든 대상의 오른쪽 값이 그 값이다
        BigDecimal fixed = r.other() == null ? number(input(r, values), "right") : null;
        Map<String, BigDecimal> right = fixed == null ? side(r, r.other(), values, o) : Map.of();
        java.util.Set<String> keys = new java.util.TreeSet<>(left.keySet());
        keys.addAll(plus.keySet());
        keys.addAll(right.keySet());
        if (r.by().isEmpty()) {
            keys.add(WHOLE);
        }
        List<Violation> out = new ArrayList<>();
        for (String k : keys) {
            BigDecimal l = left.getOrDefault(k, BigDecimal.ZERO).add(plus.getOrDefault(k, BigDecimal.ZERO));
            BigDecimal rt = fixed != null ? fixed : right.getOrDefault(k, BigDecimal.ZERO);
            if (!holds(l.compareTo(rt), r.op())) {
                String what = what(r.table(), r.aggregate(), r.field())
                        + (r.plus() == null ? "" : " + " + what(r.plus().table(), r.plus().aggregate(), r.plus().field()));
                out.add(new Violation(r.id(), k, what + " " + r.op() + " " + (fixed != null ? rt.toPlainString()
                        : what(r.other().table(), r.other().aggregate(), r.other().field()) + " (" + rt.toPlainString() + ")"),
                        what + " = " + l.toPlainString()));
            }
        }
        return out;
    }

    /** by가 없는 compare는 표 전체를 한 대상으로 본다. */
    static final String WHOLE = "전체";

    private static Map<String, BigDecimal> side(Rule r, Rule.Side s, JsonNode values, CustomObservation o) {
        try {
            return totals(filter(table(r, s.table(), o), s.where(), values), s.by(), s.aggregate(), s.field());
        } catch (InvalidObservation e) {
            if (e.getMessage().startsWith("규칙 ")) {
                throw e;
            }
            throw new InvalidObservation("규칙 " + r.id() + ", 표 " + s.table() + ": " + e.getMessage());
        }
    }

    private static Map<String, BigDecimal> totals(List<JsonNode> rows, List<String> by, String aggregate, String field) {
        Map<String, BigDecimal> out = new TreeMap<>();
        for (JsonNode row : rows) {
            String k = by.isEmpty() ? WHOLE : String.join("/", by.stream().map(f -> same(field(row, f))).toList());
            if ("count".equals(aggregate)) {
                out.merge(k, BigDecimal.ONE, BigDecimal::add);
            } else {
                out.merge(k, number(field(row, field), field),
                        "max".equals(aggregate) ? BigDecimal::max : "min".equals(aggregate) ? BigDecimal::min : BigDecimal::add);
            }
        }
        return out;
    }

    /** 두 표의 대상을 맞출 때 쓰는 값. 한 표는 1, 다른 표는 1.0으로 적은 숫자를 같은 대상으로 본다(다른 종류의 규칙은 전과 같이 적힌 그대로 쓴다). */
    private static String same(JsonNode v) {
        return v.isNumber() ? v.decimalValue().stripTrailingZeros().toPlainString() : v.asString();
    }

    private static String what(String table, String aggregate, String field) {
        return table + "." + Rule.measure(aggregate, field);
    }

    /**
     * 요청이 2xx를 받았는지. 이 버전에 없는 기능이라 보내지 않은 요청은 위반이 아니다(병합본에서 보내지 않았으면 판정기가 보류한다).
     * 반복 단계는 모든 버전이 같은 입력을 같은 순서로 보내므로 순번으로 대상을 나눈다.
     */
    private static List<Violation> succeeds(Rule r, CustomObservation o) {
        String response = o.responses().get(r.step());
        if (response == null || CustomObservation.SKIPPED.equals(response)) {
            return List.of();
        }
        List<Integer> statuses = o.statuses().get(r.step());
        if (statuses == null || statuses.isEmpty()) {
            throw new InvalidObservation("규칙 " + r.id() + ": 요청 \"" + r.step() + "\"의 응답 기록이 없음");
        }
        List<Violation> out = new ArrayList<>();
        for (int i = 0; i < statuses.size(); i++) {
            if (statuses.get(i) / 100 != 2) {
                out.add(new Violation(r.id(), statuses.size() == 1 ? r.step() : r.step() + " #" + (i + 1), "성공(2xx)",
                        "응답 " + statuses.get(i)));
            }
        }
        return out;
    }

    private static List<Violation> unique(Rule r, List<JsonNode> rows) {
        List<Violation> out = new ArrayList<>();
        groups(r.by(), rows).forEach((k, g) -> {
            if (g.size() > 1) {
                out.add(new Violation(r.id(), k, "1건", g.size() + "건"));
            }
        });
        return out;
    }

    private static List<Violation> each(Rule r, List<JsonNode> rows, JsonNode values) {
        // 같은 대상이 여러 행이면 첫 위반만 남긴다(분류 키가 규칙과 대상이므로).
        Map<String, Violation> out = new TreeMap<>();
        for (JsonNode row : rows) {
            JsonNode left = field(row, r.field());
            JsonNode right = r.right().isObject() ? field(row, r.right().get("field").asString()) : input(r, values);
            if (!compare(left, r.op(), right, r)) {
                String key = key(r.subject(), row);
                out.putIfAbsent(key, new Violation(r.id(), key, r.field() + " " + r.op() + " " + right.asString(),
                        r.field() + " = " + left.asString()));
            }
        }
        return List.copyOf(out.values());
    }

    private static List<Violation> group(Rule r, List<JsonNode> rows, JsonNode values) {
        JsonNode right = input(r, values);
        List<Violation> out = new ArrayList<>();
        groups(r.by(), rows).forEach((k, g) -> {
            BigDecimal total = BigDecimal.valueOf(g.size());
            if ("sum".equals(r.aggregate())) {
                total = g.stream().map(x -> number(field(x, r.field()), r.field())).reduce(BigDecimal.ZERO, BigDecimal::add);
            }
            if (!holds(total.compareTo(number(right, "right")), r.op())) {
                String what = "sum".equals(r.aggregate()) ? r.field() + " 합계" : "행 수";
                out.add(new Violation(r.id(), k, what + " " + r.op() + " " + right.asString(), what + " = " + total.toPlainString()));
            }
        });
        return out;
    }

    private static List<Violation> perInput(Rule r, List<JsonNode> rows, JsonNode values) {
        JsonNode items = References.resolve(r.values(), values, null);
        if (items == null || !items.isArray()) {
            throw new InvalidObservation("입력 " + r.values() + "이(가) 배열이 아님");
        }
        JsonNode right = input(r, values);
        Map<String, Violation> out = new TreeMap<>();
        for (JsonNode item : items) {
            JsonNode id = r.itemField() == null ? item : field(item, r.itemField());
            long n = rows.stream().filter(x -> field(x, r.field()).asString().equals(id.asString())).count();
            if (!holds(BigDecimal.valueOf(n).compareTo(number(right, "right")), r.op())) {
                out.putIfAbsent(id.asString(), new Violation(r.id(), id.asString(), "행 수 " + r.op() + " " + right.asString(), n + "건"));
            }
        }
        return List.copyOf(out.values());
    }

    private static List<Violation> noOverlap(Rule r, List<JsonNode> rows) {
        List<Violation> out = new ArrayList<>();
        groups(r.by(), rows).forEach((k, g) -> {
            for (int i = 0; i < g.size(); i++) {
                for (int j = i + 1; j < g.size(); j++) {
                    BigDecimal s = number(field(g.get(i), r.start()), r.start()).max(number(field(g.get(j), r.start()), r.start()));
                    BigDecimal e = number(field(g.get(i), r.end()), r.end()).min(number(field(g.get(j), r.end()), r.end()));
                    if (s.compareTo(e) < 0) {
                        String a = key(r.subject(), g.get(i));
                        String b = key(r.subject(), g.get(j));
                        String pair = a.compareTo(b) <= 0 ? a + "+" + b : b + "+" + a;
                        out.add(new Violation(r.id(), pair, "겹침 없음", "[" + s.toPlainString() + ", " + e.toPlainString() + ") 겹침"));
                    }
                }
            }
        });
        return out;
    }

    private static JsonNode input(Rule r, JsonNode values) {
        if (!r.right().isString() || !r.right().asString().startsWith("$")) {
            return r.right();
        }
        JsonNode v = References.resolve(r.right().asString(), values, null);
        if (v == null || !v.isValueNode() || v.isNull()) {
            throw new InvalidObservation("입력에 " + r.right().asString() + " 값이 없음");
        }
        return v;
    }

    private static boolean compare(JsonNode left, String op, JsonNode right, Rule r) {
        if (left.isNumber() && right.isNumber()) {
            return holds(left.decimalValue().compareTo(right.decimalValue()), op);
        }
        if (!op.equals("==") && !op.equals("!=") || left.isNumber() != right.isNumber()) {
            throw new InvalidObservation(r.field() + " 값을 비교할 수 없음: " + left + " " + op + " " + right);
        }
        return left.asString().equals(right.asString()) == op.equals("==");
    }

    private static boolean holds(int c, String op) {
        return switch (op) {
            case "==" -> c == 0;
            case "!=" -> c != 0;
            case ">=" -> c >= 0;
            case "<=" -> c <= 0;
            case ">" -> c > 0;
            case "<" -> c < 0;
            default -> throw new IllegalArgumentException(op);
        };
    }

    private static Map<String, List<JsonNode>> groups(List<String> by, List<JsonNode> rows) {
        Map<String, List<JsonNode>> m = new TreeMap<>();
        rows.forEach(x -> m.computeIfAbsent(key(by, x), k -> new ArrayList<>()).add(x));
        return m;
    }

    private static String key(List<String> fields, JsonNode row) {
        return String.join("/", fields.stream().map(f -> field(row, f).asString()).toList());
    }

    private static JsonNode field(JsonNode row, String name) {
        JsonNode v = row.get(name);
        if (v == null || v.isNull() || !v.isValueNode()) {
            if (v == null && row.isObject()) {
                throw new InvalidObservation(name + " 필드가 없음. 있는 필드: " + String.join(", ", row.propertyNames()));
            }
            throw new InvalidObservation(name + " 필드가 없거나 값이 아님");
        }
        return v;
    }

    private static BigDecimal number(JsonNode n, String name) {
        if (!n.isNumber()) {
            throw new InvalidObservation(name + " 값이 숫자가 아님: " + n);
        }
        return n.decimalValue();
    }
}
