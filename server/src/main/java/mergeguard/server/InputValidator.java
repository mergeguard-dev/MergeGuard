package mergeguard.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import mergeguard.booking.BookingCaseParser;
import mergeguard.notice.NoticeCaseParser;
import mergeguard.verdict.ParseResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 입력을 두 번 검사한다. 먼저 공개 스키마(examples/input.schema.json), 다음에 판정 모듈의 파서.
 * 파서는 스키마가 표현하지 못하는 조건(구독자가 명단에 있는지 등)을 본다. 실행기는 같은 파서를 다시 쓴다.
 */
public final class InputValidator {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Schema schema;
    private final JsonNode raw;
    /** oneOf 가지를 domain 값으로 나눠 둔 것. 입력의 domain에 맞는 가지 하나로만 검사해 이유를 짧게 만든다. */
    private final Map<String, Schema> byDomain = new TreeMap<>();

    public InputValidator(Path schemaFile) {
        if (!Files.isRegularFile(schemaFile)) {
            throw new IllegalStateException("입력 스키마 파일 없음: " + schemaFile.toAbsolutePath());
        }
        try {
            String text = Files.readString(schemaFile);
            SchemaRegistry registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
            this.schema = registry.getSchema(text);
            this.raw = JSON.readTree(text);
            for (JsonNode branch : JSON.readTree(text).path("oneOf")) {
                JsonNode domain = branch.path("properties").path("domain").path("const");
                if (domain.isString()) {
                    byDomain.put(domain.asString(), registry.getSchema(branch));
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("입력 스키마를 읽지 못함: " + schemaFile, e);
        }
    }

    /** @param domain,caseId 검사를 통과했을 때만 값이 있다 */
    public record Checked(String domain, String caseId, List<String> errors) {
    }

    public Checked check(JsonNode input) {
        if (input == null || !input.isObject()) {
            return new Checked(null, null, List.of("$: 입력은 JSON 객체여야 한다"));
        }
        List<String> errors = new ArrayList<>();
        Schema target = schema;
        if (!byDomain.isEmpty()) {
            JsonNode d = input.get("domain");
            target = d != null && d.isString() ? byDomain.get(d.asString()) : null;
            if (target == null) {
                return new Checked(null, null, List.of("/domain: " + String.join(", ", byDomain.keySet())
                        + " 중 하나여야 한다"));
            }
        }
        for (Error e : target.validate(input)) {
            errors.add(e.toString());
        }
        if (!errors.isEmpty()) {
            return new Checked(null, null, errors);
        }
        String domain = input.path("domain").asString();
        String text = JSON.writeValueAsString(input);
        ParseResult<?> parsed = switch (domain) {
            case "notice" -> NoticeCaseParser.parse(text);
            case "booking" -> BookingCaseParser.parse(text);
            default -> new ParseResult<>(null, List.of("domain: 알 수 없는 값 " + domain));
        };
        if (!parsed.ok()) {
            return new Checked(null, null, parsed.errors());
        }
        return new Checked(domain, input.path("caseId").asString(), List.of());
    }

    /** @return 입력 스키마 원문(oneOf). 입력 생성기가 값의 범위를 읽는다 */
    public JsonNode schema() {
        return raw;
    }
}
