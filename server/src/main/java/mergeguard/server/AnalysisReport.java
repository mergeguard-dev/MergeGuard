package mergeguard.server;

import java.util.Map;
import java.util.function.Function;

import tools.jackson.databind.JsonNode;

/** AI 작업 기록을 보고서에 붙일 수 있는 Markdown으로 바꾼다. 저장된 값만 쓴다. */
final class AnalysisReport {
    private AnalysisReport() {
    }

    static String markdown(JsonNode a, Function<String, Map<String, Object>> run) {
        StringBuilder s = new StringBuilder();
        s.append("# AI 작업 기록 ").append(a.path("id").asString()).append("\n\n");
        s.append("- 프로젝트 ").append(a.path("projectId").asString()).append(", A ").append(a.path("refs").path("a").asString())
                .append(" (").append(shorten(a.path("versions").path("A"))).append("), B ").append(a.path("refs").path("b").asString())
                .append(" (").append(shorten(a.path("versions").path("B"))).append(")\n");
        s.append("- 도구 ").append(a.path("engine").path("tool").asString("없음")).append(", 모델 ")
                .append(a.path("engine").path("model").asString("기록 없음")).append("\n");
        s.append("- 상태 ").append(a.path("status").asString()).append("\n");
        JsonNode c = a.path("counts");
        s.append("- 제안 ").append(c.path("total").asInt()).append("건: 채택 ").append(c.path("adopted").asInt()).append(", 수정 ")
                .append(c.path("modified").asInt()).append(", 기각 ").append(c.path("rejected").asInt()).append(", 검토 대기 ")
                .append(c.path("pending").asInt()).append(", 기계 검사 탈락 ").append(c.path("invalid").asInt()).append("\n");
        if (a.path("ai").isObject()) {
            s.append("\n## AI 분석\n\n").append(line(a.path("ai").path("summary").asString())).append("\n");
            for (JsonNode i : a.path("ai").path("interactions")) {
                s.append("\n- **").append(line(i.path("title").asString())).append("** (").append(line(i.path("state").asString()))
                        .append(") ").append(line(i.path("reason").asString()));
            }
            s.append("\n");
        }
        s.append("\n## 제안과 결정\n\n| 제안 | 종류 | 내용 | 기계 검사 | 사람의 결정 | 실행 결과 |\n|---|---|---|---|---|---|\n");
        for (JsonNode p : a.path("proposals")) {
            StringBuilder results = new StringBuilder();
            for (JsonNode r : p.path("runIds")) {
                Map<String, Object> x = run.apply(r.asString());
                results.append(results.isEmpty() ? "" : "<br>").append(r.asString()).append(' ')
                        .append(result(x));
            }
            JsonNode d = p.path("decision");
            s.append("| ").append(p.path("id").asString()).append(" | ").append(p.path("type").asString()).append(" | ")
                    .append(cell(p.path("title").asString())).append(" | ").append(p.path("check").path("status").asString()).append(" | ")
                    .append(d.path("status").asString()).append(d.path("note").isString() ? ": " + cell(d.path("note").asString()) : "")
                    .append(" | ").append(results.isEmpty() ? "-" : results).append(" |\n");
        }
        s.append("\n판정은 실행기와 승인된 규칙이 냈습니다. AI 분석과 원인 설명은 판정에 쓰지 않았습니다.\n");
        return s.toString();
    }

    /** 재검증의 판정은 병합본 기준이라 VIOLATION으로 남는다. 수정본에서 풀렸는지를 함께 적는다. */
    private static String result(Map<String, Object> x) {
        if (x.get("outcome") == null) {
            return String.valueOf(x.get("status"));
        }
        if (!"fixed-recheck".equals(x.get("kind")) || !(x.get("violations") instanceof JsonNode v)) {
            return String.valueOf(x.get("outcome"));
        }
        int solved = 0;
        for (JsonNode f : v) {
            solved += f.path("resolvedInFixed").asBoolean(false) ? 1 : 0;
        }
        return x.get("outcome") + ", 위반 " + v.size() + "건 중 " + solved + "건 수정본에서 해결";
    }

    private static String shorten(JsonNode id) {
        String v = id.asString("");
        return v.substring(0, Math.min(7, v.length()));
    }

    private static String line(String v) {
        return v.replaceAll("\\s*\\R\\s*", " ");
    }

    private static String cell(String v) {
        return line(v).replace("|", "\\|");
    }
}
