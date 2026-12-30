package mergeguard.inputgen;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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

import mergeguard.custom.Adapter;
import mergeguard.custom.CustomCase;
import mergeguard.verdict.ParseResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 연결 파일(adapter.json)로 등록한 프로젝트의 입력. 검사 순서는 화면과 서버가 쓰는 것과 같다:
 * 공통 모양(caseId, domain=custom, values) → 연결 파일의 inputSchema → 모든 요청 단계가 값으로 채워지는지.
 * 판정 규칙은 여기서 읽지 않는다. 실행기에 넘길 뿐이다.
 */
public final class AdapterKind implements InputKind {
    private final Adapter adapter;
    private final Schema schema;
    private final String sha256;

    private AdapterKind(Adapter adapter, Schema schema, String sha256) {
        this.adapter = adapter;
        this.schema = schema;
        this.sha256 = sha256;
    }

    public static AdapterKind load(Path adapterFile) throws IOException {
        return of(Files.readAllBytes(adapterFile));
    }

    /** @throws IllegalArgumentException 연결 파일이 규격에 맞지 않거나 inputSchema를 JSON Schema로 읽을 수 없을 때 */
    public static AdapterKind of(byte[] adapterJson) {
        ParseResult<Adapter> a = Adapter.parse(new String(adapterJson, StandardCharsets.UTF_8));
        if (!a.ok()) {
            throw new IllegalArgumentException("연결 파일 오류: " + a.errors());
        }
        Schema schema;
        try {
            schema = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12).getSchema(a.value().inputSchema());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("inputSchema를 JSON Schema로 읽을 수 없다: " + e.getMessage(), e);
        }
        return new AdapterKind(a.value(), schema, Json.sha256(adapterJson));
    }

    @Override
    public String id() {
        return "custom";
    }

    /** 연결 파일 바이트의 sha256. 어떤 연결 파일로 돌렸는지 기록에 남긴다. */
    public String sha256() {
        return sha256;
    }

    /** 연결 파일에 적어 둔 예시 입력. 기존 테스트 방식(EXISTING)에서 실행기를 돌릴 때 넘긴다. 없으면 null. */
    public JsonNode exampleInput() {
        return adapter.exampleInput();
    }

    /** 연결 파일의 inputSchema. 겨냥 입력을 만들 때 읽는다. */
    public JsonNode schemaNode() {
        return adapter.inputSchema();
    }

    @Override
    public Domain.Check check(JsonNode element, String json) {
        ParseResult<CustomCase> c = CustomCase.parse(json);
        if (!c.ok()) {
            return new Domain.Check(null, null, c.errors());
        }
        JsonNode values = c.value().values();
        List<String> errors = new ArrayList<>();
        try {
            for (Error e : schema.validate(values)) {
                errors.add("values" + e);
            }
        } catch (RuntimeException e) {
            errors.add("inputSchema: JSON Schema로 읽을 수 없다(" + e.getClass().getSimpleName() + ")");
        }
        if (errors.isEmpty()) {
            errors.addAll(adapter.calls(values).errors());
            errors.addAll(adapter.resetBody(values).errors());
            errors.addAll(adapter.reads(values).errors());
        }
        if (!errors.isEmpty()) {
            return new Domain.Check(null, null, List.copyOf(errors));
        }
        return new Domain.Check(c.value().caseId(), "custom|" + Json.MAPPER.writeValueAsString(canonical(values)), List.of());
    }

    /** 객체의 키 순서만 맞춘다. 목록의 순서는 요청 순서라서 그대로 둔다. */
    private static JsonNode canonical(JsonNode n) {
        if (n.isObject()) {
            Map<String, JsonNode> sorted = new TreeMap<>();
            n.properties().forEach(e -> sorted.put(e.getKey(), canonical(e.getValue())));
            ObjectNode o = Json.MAPPER.createObjectNode();
            sorted.forEach(o::set);
            return o;
        }
        if (n.isArray()) {
            ArrayNode a = Json.MAPPER.createArrayNode();
            n.forEach(x -> a.add(canonical(x)));
            return a;
        }
        return n;
    }

    /**
     * 실행기에 넘길 규칙 파일을 준비한다. 실행기는 규칙만 담은 배열을 받는다(화면의 "CI용 파일 받기"가 쓰는 모양).
     * 저장소에 두는 모양({"requirement":..., "rule":{...}})이면 rule만 꺼낸 배열을 dir에 새로 써서 그 경로를 돌려주고,
     * decision.status가 적혀 있으면 adopted인 것만 넣는다. 이미 배열 모양이면 받은 파일을 그대로 쓴다.
     * 규칙의 내용은 고치지 않는다. 어떤 규칙을 승인된 것으로 볼지는 사례 목록을 만든 사람이 정한다.
     *
     * @throws IllegalArgumentException 규칙을 읽을 수 없거나 연결 파일과 맞지 않을 때(실행기가 INVALID_INPUT을 낼 파일)
     */
    public Path runnerRules(Path rulesFile, Path dir) throws IOException {
        JsonNode root;
        try {
            root = Json.MAPPER.readTree(Files.readAllBytes(rulesFile));
        } catch (tools.jackson.core.JacksonException e) {
            throw new IllegalArgumentException("규칙 파일 문법 오류 " + rulesFile + ": " + e.getOriginalMessage());
        }
        if (root == null || !root.isArray()) {
            throw new IllegalArgumentException("규칙 파일은 배열이어야 한다: " + rulesFile);
        }
        boolean wrapped = false;
        ArrayNode flat = Json.MAPPER.createArrayNode();
        for (JsonNode n : root) {
            if (n.path("rule").isObject()) {
                wrapped = true;
                String status = n.path("decision").path("status").asString(null);
                if (status == null || "adopted".equals(status)) {
                    flat.add(n.get("rule"));
                }
            } else {
                flat.add(n);
            }
        }
        ParseResult<List<mergeguard.custom.Rule>> rules = mergeguard.custom.Rule.parseAll(flat);
        List<String> errors = new ArrayList<>(rules.errors());
        if (rules.ok()) {
            rules.value().forEach(r -> errors.addAll(r.against(adapter)));
        }
        if (!errors.isEmpty()) {
            throw new IllegalArgumentException("규칙 파일 오류 " + rulesFile + ": " + errors);
        }
        if (!wrapped) {
            return rulesFile;
        }
        byte[] bytes = (Json.PRETTY.writeValueAsString(flat) + "\n").getBytes(StandardCharsets.UTF_8);
        Files.createDirectories(dir);
        Path out = dir.resolve(Json.sha256(bytes).substring(0, 12) + "-rules.json");
        Files.write(out, bytes);
        return out;
    }

    @Override
    public String random(int k, long seed) {
        return SchemaRandomGenerator.generate(adapter.inputSchema(), k, seed);
    }

    @Override
    public String randomVersion() {
        return SchemaRandomGenerator.VERSION;
    }
}
