package mergeguard.inputgen;

import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** 실행기 run.json의 필요한 부분만 흉내 낸 테스트용 기록. 실제 실행 결과를 복사한 값이 아니다. */
final class RunJson {
    static final JsonMapper M = JsonMapper.builder().build();

    private RunJson() {
    }

    /** teamFailed: BASE, A, B, MERGED 순 실패 수. null이면 해당 버전 빌드 실패. */
    static JsonNode run(String runId, String outcome, List<String> classifications, Integer... teamFailed) {
        ObjectNode r = M.createObjectNode();
        r.put("runId", runId);
        r.put("ruleVersion", "notice@test");
        ObjectNode versions = r.putObject("versions");
        versions.put("BASE", "b".repeat(40));
        versions.put("A", "a".repeat(40));
        versions.put("B", "c".repeat(40));
        versions.put("MERGED", "d".repeat(40));
        ObjectNode ex = r.putObject("executions");
        String[] names = {"BASE", "A", "B", "MERGED"};
        if (!"TEXT_CONFLICT".equals(outcome)) {
            for (int i = 0; i < names.length; i++) {
                ObjectNode e = ex.putObject(names[i]);
                Integer f = i < teamFailed.length ? teamFailed[i] : Integer.valueOf(0);
                ObjectNode tt = e.putObject("teamTests");
                if (f == null) {
                    e.put("status", "BUILD_FAILED");
                    tt.put("status", "NOT_RUN");
                } else {
                    e.put("status", "OK");
                    tt.put("status", f == 0 ? "PASSED" : "FAILED");
                    tt.put("tests", 3);
                    tt.put("failed", f);
                }
            }
        }
        ObjectNode verdict = r.putObject("verdict");
        verdict.put("outcome", outcome);
        verdict.putArray("reasons");
        ArrayNode findings = verdict.putArray("findings");
        for (String c : classifications) {
            ObjectNode f = findings.addObject();
            f.put("rule", "NOTICE_DUPLICATE");
            f.put("classification", c);
        }
        return r;
    }

    static JsonNode pass(String runId) {
        return run(runId, "PASS", List.of());
    }

    static JsonNode mergeOnly(String runId) {
        return run(runId, "VIOLATION", List.of("MERGE_ONLY"));
    }
}
