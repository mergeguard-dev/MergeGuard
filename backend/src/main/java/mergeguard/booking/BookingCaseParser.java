package mergeguard.booking;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import mergeguard.verdict.ParseResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * input.schema.json의 booking 형식과 examples/README.md의 추가 검사를 적용한다.
 * 시각은 같은 날 00:00부터의 분. 각 구간은 시작 &lt; 끝, 연장 후 종료 ≤ 1440, 최초 두 구간은 겹치지 않아야 한다.
 */
public final class BookingCaseParser {
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private static final Pattern CASE_ID = Pattern.compile("^[a-z][a-z0-9-]{0,47}$");
    private static final Pattern ROOM = Pattern.compile("^R[0-9]{2,3}$");
    private static final Set<String> FIELDS = Set.of("caseId", "domain", "room", "existing", "extendMinutes", "newBooking", "order");
    private static final Set<String> INTERVAL_FIELDS = Set.of("start", "end");
    private static final int DAY = 1440;

    private BookingCaseParser() {
    }

    public static ParseResult<BookingCase> parse(String json) {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (JacksonException e) {
            return fail(List.of("JSON 문법 오류: " + e.getOriginalMessage()));
        }
        if (root == null || !root.isObject()) {
            return fail(List.of("최상위 값은 객체여야 한다"));
        }

        List<String> errors = new ArrayList<>();
        checkFields("", root, FIELDS, errors);
        if (!errors.isEmpty()) {
            return fail(errors);
        }

        if (!"booking".equals(text(root.get("domain")))) {
            errors.add("domain: booking이어야 한다");
        }
        String caseId = text(root.get("caseId"));
        if (caseId == null || !CASE_ID.matcher(caseId).matches()) {
            errors.add("caseId: 형식 " + CASE_ID.pattern() + "에 맞지 않음");
        }
        String room = text(root.get("room"));
        if (room == null || !ROOM.matcher(room).matches()) {
            errors.add("room: 형식 " + ROOM.pattern() + "에 맞지 않음");
        }
        Interval existing = interval("existing", root.get("existing"), errors);
        Interval newBooking = interval("newBooking", root.get("newBooking"), errors);
        Integer extend = intIn("extendMinutes", root.get("extendMinutes"), 1, 120, errors);
        List<RequestType> order = order(root.get("order"), errors);

        if (existing != null && extend != null && existing.end() + extend > DAY) {
            errors.add("extendMinutes: 연장 후 종료가 24:00(1440)을 넘는다");
        }
        if (existing != null && newBooking != null && existing.overlaps(newBooking)) {
            errors.add("existing/newBooking: 최초 두 구간이 겹친다");
        }
        if (!errors.isEmpty()) {
            return fail(errors);
        }
        return new ParseResult<>(new BookingCase(caseId, room, existing, extend, newBooking, order), List.of());
    }

    private static void checkFields(String prefix, JsonNode node, Set<String> allowed, List<String> errors) {
        for (var e : node.properties()) {
            if (!allowed.contains(e.getKey())) {
                errors.add(prefix + e.getKey() + ": 허용하지 않은 필드");
            }
        }
        for (String f : allowed) {
            if (!node.has(f)) {
                errors.add(prefix + f + ": 필수 필드 누락");
            }
        }
    }

    private static Interval interval(String field, JsonNode node, List<String> errors) {
        if (node == null || !node.isObject()) {
            errors.add(field + ": 객체여야 한다");
            return null;
        }
        int before = errors.size();
        checkFields(field + ".", node, INTERVAL_FIELDS, errors);
        if (errors.size() > before) {
            return null;
        }
        Integer start = intIn(field + ".start", node.get("start"), 0, DAY - 1, errors);
        Integer end = intIn(field + ".end", node.get("end"), 1, DAY, errors);
        if (start == null || end == null) {
            return null;
        }
        if (start >= end) {
            errors.add(field + ": 시작이 끝보다 빨라야 한다");
            return null;
        }
        return new Interval(start, end);
    }

    private static Integer intIn(String field, JsonNode node, int min, int max, List<String> errors) {
        if (node == null || !node.isIntegralNumber() || !node.canConvertToInt()) {
            errors.add(field + ": 정수여야 한다");
            return null;
        }
        int v = node.intValue();
        if (v < min || v > max) {
            errors.add(field + ": " + min + "~" + max + " 범위 밖 " + v);
            return null;
        }
        return v;
    }

    private static List<RequestType> order(JsonNode node, List<String> errors) {
        if (node != null && node.isArray() && node.size() == 2) {
            String first = text(node.get(0));
            String second = text(node.get(1));
            if ("EXTEND".equals(first) && "BOOK".equals(second)) {
                return List.of(RequestType.EXTEND, RequestType.BOOK);
            }
            if ("BOOK".equals(first) && "EXTEND".equals(second)) {
                return List.of(RequestType.BOOK, RequestType.EXTEND);
            }
        }
        errors.add("order: [\"EXTEND\",\"BOOK\"] 또는 [\"BOOK\",\"EXTEND\"]여야 한다");
        return null;
    }

    private static String text(JsonNode n) {
        return n != null && n.isString() ? n.asString() : null;
    }

    private static ParseResult<BookingCase> fail(List<String> errors) {
        return new ParseResult<>(null, List.copyOf(errors));
    }
}
