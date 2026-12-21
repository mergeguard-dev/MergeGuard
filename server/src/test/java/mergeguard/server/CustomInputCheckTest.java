package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import mergeguard.custom.Adapter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** AI가 쓴 inputSchema가 망가져 있어도 자동 준비가 멈추지 않고 고칠 거리로 돌려준다(무료 모델 측정에서 SchemaException으로 멈춤, 2026-12-22). */
class CustomInputCheckTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static Adapter adapter(String inputSchema) {
        return Adapter.parse("""
                {"schemaVersion":1,
                 "steps":[{"name":"order","method":"POST","path":"/api/orders","body":{"id":"$id"}}],
                 "observe":[{"name":"orders","path":"/api/orders"}],
                 "inputSchema":%s}""".formatted(inputSchema)).value();
    }

    @Test
    void 읽을_수_없는_입력_스키마는_예외_대신_오류로_돌려준다() {
        JsonNode input = JSON.readTree("{\"caseId\":\"example\",\"domain\":\"custom\",\"values\":{\"id\":\"O1\"}}");
        for (String bad : new String[] {
                "{\"type\":\"object\",\"properties\":{\"id\":{\"$ref\":\"#/definitions/nope\"}}}",
                "{\"type\":\"object\",\"$ref\":\"#/$defs/missing\"}" }) {
            InputValidator.Checked c = CustomProjects.check(adapter(bad), input);
            assertFalse(c.errors().isEmpty(), bad);
        }
        assertTrue(CustomProjects.check(adapter("{\"type\":\"object\",\"properties\":{\"id\":{\"type\":\"string\"}}}"), input).errors().isEmpty());
    }
}
