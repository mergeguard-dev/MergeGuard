package mergeguard.server;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 연결 시험에서 읽은 표로 규칙 후보를 만든다. 이 PC의 작은 모델은 규칙을 직접 쓰게 하면 뜻이 거꾸로인 것을 내고("주문 수량은 재고보다
 * 커야 한다"), 번호로 고르게 해도 사람이 적은 문장과 다른 규칙을 골랐다(2026-12-23 측정). 그래서 후보는 서버가 내고, 고르는 것은 승인하는 사람이 한다.
 * 두 브랜치의 시험에서 모두 지켜진 조건만 낸다. 브랜치 하나만으로 이미 깨지는 규칙은 합친 뒤의 문제를 가려내지 못한다.
 */
final class RuleOptions {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    /** 사람이 하나씩 읽고 승인할 만한 수 */
    static final int MAX = 6;

    /** @param text 사람이 읽을 한 문장. 규칙의 제목과 요구사항으로 쓴다 */
    record Option(ObjectNode rule, String text) {
    }

    private RuleOptions() {
    }

    /**
     * @param trials  브랜치마다 {@link AutoSetup#observed}가 읽은 표
     * @param adapter 연결 파일. 예시 입력의 숫자 값과 견주는 규칙을 만드는 데 쓴다
     */
    static List<Option> of(List<JsonNode> trials, JsonNode adapter) {
        JsonNode values = adapter.path("exampleInput").path("values");
        // 처음 값을 넘지 않는 것, 음수가 되지 않는 것, 두 번 나오지 않는 것 순서로 낸다. 앞의 것일수록 두 변경이 부딪힐 때 잘 깨진다
        List<Option> limits = new ArrayList<>();
        List<Option> signs = new ArrayList<>();
        List<Option> uniques = new ArrayList<>();
        Set<String> tables = new LinkedHashSet<>();
        trials.forEach(t -> t.forEach(x -> tables.add(x.path("table").asString())));
        for (String table : tables) {
            List<JsonNode> rows = new ArrayList<>();
            List<List<JsonNode>> each = new ArrayList<>();
            for (JsonNode t : trials) {
                List<JsonNode> here = new ArrayList<>();
                t.forEach(x -> {
                    if (x.path("table").asString().equals(table)) {
                        x.path("rows").forEach(here::add);
                    }
                });
                rows.addAll(here);
                each.add(here);
            }
            if (rows.isEmpty()) {
                continue;
            }
            List<String> fields = rows.get(0).propertyNames().stream().filter(f -> rows.stream().allMatch(r -> r.path(f).isValueNode() && !r.path(f).isNull())).toList();
            if (fields.isEmpty()) {
                continue;
            }
            // 행을 가리키는 열. id가 없으면 첫 열로 어느 행인지 알린다
            String subject = fields.contains("id") ? "id" : fields.get(0);
            for (String f : fields) {
                if (f.equals("id") || f.endsWith("Id") || !rows.stream().allMatch(r -> r.path(f).isNumber())) {
                    continue;
                }
                if (rows.stream().allMatch(r -> r.path(f).asDouble() >= 0)) {
                    signs.add(new Option(compare(table, subject, f, "NOT_NEGATIVE", ">=", JSON.getNodeFactory().numberNode(0)),
                            table + "의 " + f + "은(는) 0보다 작아질 수 없다"));
                }
                for (String in : values.propertyNames()) {
                    if (in.equals(f) && values.path(in).isNumber() && rows.stream().allMatch(r -> r.path(f).asDouble() <= values.path(in).asDouble())) {
                        limits.add(new Option(compare(table, subject, f, "NOT_ABOVE_INITIAL", "<=", JSON.getNodeFactory().stringNode("$" + in)),
                                table + "의 " + f + "은(는) 처음 입력한 " + in + "보다 많아질 수 없다"));
                    }
                }
            }
            // 가리키는 열이 겹치지 않아야 한다: 같은 주문에 결제가 둘, 같은 학생에게 같은 공지가 둘
            for (String f : fields) {
                if ((f.equals("id") || f.endsWith("Id")) && each.stream().allMatch(t -> distinct(t, f))) {
                    ObjectNode r = head(table + "_" + f + "_UNIQUE", "unique", table);
                    r.putArray("by").add(f);
                    uniques.add(new Option(r, table + "에 같은 " + f + "이(가) 두 번 나올 수 없다"));
                }
            }
        }
        List<Option> out = new ArrayList<>(limits);
        out.addAll(signs);
        out.addAll(uniques);
        List<Option> kept = out.size() > MAX ? out.subList(0, MAX) : out;
        kept.forEach(o -> o.rule().put("title", o.text().length() > 100 ? o.text().substring(0, 100) : o.text()));
        return List.copyOf(kept);
    }

    private static boolean distinct(List<JsonNode> rows, String f) {
        Set<String> seen = new HashSet<>();
        return rows.stream().allMatch(r -> seen.add(r.path(f).toString()));
    }

    private static ObjectNode compare(String table, String subject, String field, String what, String op, JsonNode right) {
        ObjectNode r = head(table + "_" + field + "_" + what, "each", table);
        r.putArray("subject").add(subject);
        r.put("field", field).put("op", op).set("right", right);
        return r;
    }

    private static ObjectNode head(String id, String type, String table) {
        String clean = upper(id);
        return JSON.createObjectNode().put("id", clean.length() > 60 ? clean.substring(0, 60) : clean).put("title", "").put("type", type).put("table", table);
    }

    private static String upper(String s) {
        return s.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toUpperCase(Locale.ROOT);
    }
}
