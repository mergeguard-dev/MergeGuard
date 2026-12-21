package mergeguard.inputgen;

import java.util.LinkedHashMap;
import java.util.Map;

import tools.jackson.databind.JsonNode;

/** 실행기 run.json에서 방식 판정에 필요한 값만 읽은 것. */
public record RunRecord(String runId, String outcome, boolean mergeOnly, Map<String, TeamTests> teamTests,
        Map<String, String> versions, String ruleVersion) {

    /** @param status PASSED, FAILED, NOT_RUN, UNREADABLE 또는 없음(null) */
    public record TeamTests(String executionStatus, String status, int failed) {
    }

    public static RunRecord of(JsonNode run) {
        boolean mergeOnly = false;
        for (JsonNode f : run.path("verdict").path("findings")) {
            mergeOnly |= "MERGE_ONLY".equals(f.path("classification").asString(""));
        }
        Map<String, TeamTests> team = new LinkedHashMap<>();
        for (var e : run.path("executions").properties()) {
            JsonNode tt = e.getValue().path("teamTests");
            team.put(e.getKey(), new TeamTests(e.getValue().path("status").asString(null),
                    tt.path("status").asString(null), tt.path("failed").asInt(0)));
        }
        Map<String, String> versions = new LinkedHashMap<>();
        for (var e : run.path("versions").properties()) {
            versions.put(e.getKey(), e.getValue().asString(""));
        }
        return new RunRecord(run.path("runId").asString(null), run.path("verdict").path("outcome").asString(null),
                mergeOnly, team, versions, run.path("ruleVersion").asString(null));
    }
}
