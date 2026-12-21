package mergeguard.notice;

import mergeguard.verdict.ParseResult;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * input.schema.json의 notice 형식과 examples/README.md의 추가 검사를 적용한다.
 * 스키마 라이브러리를 쓰지 않고 notice 형식에 필요한 규칙만 직접 검사한다.
 */
public final class NoticeCaseParser {
    private static final ObjectMapper MAPPER = JsonMapper.builder().build();
    private static final Pattern CASE_ID = Pattern.compile("^[a-z][a-z0-9-]{0,47}$");
    private static final Pattern NOTICE_ID = Pattern.compile("^N[0-9]{2,3}$");
    private static final Pattern STUDENT_ID = Pattern.compile("^S[0-9]{2,3}$");
    private static final int MAX_ITEMS = 100;
    private static final Set<String> FIELDS = Set.of("caseId", "domain", "noticeId", "students", "department", "keyword");

    private NoticeCaseParser() {
    }

    public static ParseResult<NoticeCase> parse(String json) {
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
        for (Iterator<Map.Entry<String, JsonNode>> it = root.properties().iterator(); it.hasNext();) {
            String name = it.next().getKey();
            if (!FIELDS.contains(name)) {
                errors.add(name + ": 허용하지 않은 필드");
            }
        }
        for (String f : FIELDS) {
            if (!root.has(f)) {
                errors.add(f + ": 필수 필드 누락");
            }
        }
        if (!errors.isEmpty()) {
            return fail(errors);
        }

        if (!"notice".equals(textOrNull(root.get("domain")))) {
            errors.add("domain: notice여야 한다");
        }
        String caseId = matched(root, "caseId", CASE_ID, errors);
        String noticeId = matched(root, "noticeId", NOTICE_ID, errors);
        List<String> students = idList(root, "students", errors);
        List<String> department = idList(root, "department", errors);
        List<String> keyword = idList(root, "keyword", errors);

        if (students != null && students.isEmpty()) {
            errors.add("students: 최소 1개");
        }
        if (students != null) {
            Set<String> roster = Set.copyOf(students);
            unknownIds("department", department, roster, errors);
            unknownIds("keyword", keyword, roster, errors);
        }
        if (!errors.isEmpty()) {
            return fail(errors);
        }
        return new ParseResult<>(new NoticeCase(caseId, noticeId, List.copyOf(students),
                orderedSet(department), orderedSet(keyword)), List.of());
    }

    private static Set<String> orderedSet(List<String> ids) {
        return java.util.Collections.unmodifiableSet(new LinkedHashSet<>(ids));
    }

    private static void unknownIds(String field, List<String> ids, Set<String> roster, List<String> errors) {
        if (ids == null) {
            return;
        }
        for (String id : ids) {
            if (!roster.contains(id)) {
                errors.add(field + ": 명단(students)에 없는 ID " + id);
            }
        }
    }

    private static String textOrNull(JsonNode n) {
        return n != null && n.isString() ? n.asString() : null;
    }

    private static String matched(JsonNode root, String field, Pattern p, List<String> errors) {
        String v = textOrNull(root.get(field));
        if (v == null || !p.matcher(v).matches()) {
            errors.add(field + ": 형식 " + p.pattern() + "에 맞지 않음");
            return null;
        }
        return v;
    }

    /** 학생 ID 배열을 읽는다. 형식 오류·중복·개수 초과를 errors에 넣고, 배열이 아니면 null. */
    private static List<String> idList(JsonNode root, String field, List<String> errors) {
        JsonNode n = root.get(field);
        if (!n.isArray()) {
            errors.add(field + ": 배열이어야 한다");
            return null;
        }
        if (n.size() > MAX_ITEMS) {
            errors.add(field + ": 최대 " + MAX_ITEMS + "개");
            return null;
        }
        List<String> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode item : n) {
            String id = textOrNull(item);
            if (id == null || !STUDENT_ID.matcher(id).matches()) {
                errors.add(field + ": 학생 ID 형식 오류 " + item);
                continue;
            }
            if (!seen.add(id)) {
                errors.add(field + ": 같은 그룹 안 중복 ID " + id);
                continue;
            }
            out.add(id);
        }
        return out;
    }

    private static ParseResult<NoticeCase> fail(List<String> errors) {
        return new ParseResult<>(null, List.copyOf(errors));
    }
}
