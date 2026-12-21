package mergeguard.custom;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import mergeguard.verdict.ParseResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 직접 등록한 프로젝트의 입력. values의 세부 모양은 프로젝트의 inputSchema가 정하고 서버가 검사한다. */
public record CustomCase(String caseId, JsonNode values) {
    private static final Pattern CASE_ID = Pattern.compile("^[a-z][a-z0-9-]{0,47}$");
    private static final Set<String> FIELDS = Set.of("caseId", "domain", "values");

    public static ParseResult<CustomCase> parse(String json) {
        JsonNode root;
        try {
            root = JsonMapper.builder().build().readTree(json);
        } catch (JacksonException e) {
            return new ParseResult<>(null, List.of("JSON 문법 오류: " + e.getOriginalMessage()));
        }
        if (root == null || !root.isObject()) {
            return new ParseResult<>(null, List.of("최상위 값은 객체여야 한다"));
        }
        List<String> errors = new ArrayList<>();
        root.propertyNames().forEach(n -> {
            if (!FIELDS.contains(n)) {
                errors.add(n + ": 허용하지 않은 필드");
            }
        });
        JsonNode id = root.path("caseId");
        if (!id.isString() || !CASE_ID.matcher(id.asString()).matches()) {
            errors.add("caseId: 소문자로 시작하는 영문·숫자·하이픈 48자 이하");
        }
        if (!root.path("domain").isString() || !"custom".equals(root.path("domain").asString())) {
            errors.add("domain: custom이어야 한다");
        }
        if (!root.path("values").isObject()) {
            errors.add("values: 객체가 필요하다");
        }
        return errors.isEmpty() ? new ParseResult<>(new CustomCase(id.asString(), root.get("values")), List.of())
                : new ParseResult<>(null, List.copyOf(errors));
    }
}
