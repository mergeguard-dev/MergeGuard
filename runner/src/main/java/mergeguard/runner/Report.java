package mergeguard.runner;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** run.json 내용을 터미널에 요약한다. 모든 값은 기록에서 읽는다. */
final class Report {
    private Report() {
    }

    @SuppressWarnings("unchecked")
    static void print(Map<String, Object> rec, Path runDir) {
        StringBuilder sb = new StringBuilder();
        sb.append("실행 ID  ").append(rec.get("runId"));
        if (rec.get("parentRunId") != null) {
            sb.append("  (원래 실행 ").append(rec.get("parentRunId")).append(", ").append(rec.get("kind")).append(")");
        }
        sb.append('\n');
        sb.append("입력     ").append(rec.get("caseId")).append("  sha256 ")
                .append(String.valueOf(rec.get("inputSha256")).substring(0, 12)).append('\n');
        Map<String, Object> merge = (Map<String, Object>) rec.get("merge");
        if (merge != null) {
            sb.append("Git 병합 ").append(Boolean.TRUE.equals(merge.get("clean")) ? "자동 병합 성공" : "실패")
                    .append("  ").append(String.valueOf(merge.get("gitOutput")).lines().findFirst().orElse("")).append('\n');
            List<String> conflicts = (List<String>) merge.get("conflictFiles");
            if (!conflicts.isEmpty()) {
                sb.append("충돌 파일 ").append(conflicts).append('\n');
            }
        }
        Map<String, Object> env = (Map<String, Object>) rec.get("environment");
        if (env != null) {
            sb.append("격리     ").append(env.get("isolation")).append("  ").append(env.get("id")).append('\n');
        }
        Map<String, Object> versions = (Map<String, Object>) rec.getOrDefault("versions", Map.of());
        Map<String, Object> execs = (Map<String, Object>) rec.getOrDefault("executions", Map.of());
        Map<String, Object> checks = (Map<String, Object>) rec.getOrDefault("checks", Map.of());
        boolean booking = "booking".equals(rec.get("domain"));
        boolean custom = "custom".equals(rec.get("domain"));
        if (!execs.isEmpty()) {
            sb.append('\n').append(custom
                    ? String.format("%-7s %-8s %-18s %-9s  %-24s %s%n", "버전", "커밋", "실행 상태", "팀테스트", "관측 행", "규칙 위반")
                    : booking
                    ? String.format("%-7s %-8s %-18s %-9s  %-22s %s%n", "버전", "커밋", "실행 상태", "팀테스트",
                            "응답(요청 순서)", "DB 최종 예약")
                    : String.format("%-7s %-8s %-18s %-9s %5s %5s %5s %5s %5s%n", "버전", "커밋", "실행 상태",
                            "팀테스트", "발송", "수신자", "중복", "누락", "비대상"));
        }
        for (String v : List.of("BASE", "A", "B", "MERGED", "FIXED")) {
            Map<String, Object> e = (Map<String, Object>) execs.get(v);
            if (e == null) {
                continue;
            }
            Map<String, Object> c = (Map<String, Object>) checks.get(v);
            Map<String, Object> tt = (Map<String, Object>) e.getOrDefault("teamTests", Map.of());
            String commit = String.valueOf(versions.get(v));
            sb.append(String.format("%-8s %-8s %-19s %-12s", v, commit.substring(0, Math.min(7, commit.length())),
                    e.get("status"),
                    tt.get("tests") == null ? String.valueOf(tt.get("status"))
                            : (Integer.parseInt(String.valueOf(tt.get("tests"))) - Integer.parseInt(String.valueOf(tt.get("failed"))))
                                    + "/" + tt.get("tests")));
            if (c != null && custom) {
                sb.append(String.format("  %-28s %s", c.get("tables"), c.get("violations")));
            } else if (c != null && booking) {
                Map<String, Object> resp = (Map<String, Object>) c.get("responses");
                StringBuilder r = new StringBuilder();
                resp.forEach((k, val) -> r.append(r.isEmpty() ? "" : " ").append(k).append('=').append(val));
                sb.append(String.format("  %-26s %s", r, c.get("dbState")));
                if (!((List<?>) c.get("overlaps")).isEmpty()) {
                    sb.append("  겹침 ").append(c.get("overlaps"));
                }
            } else if (c != null) {
                sb.append(String.format("%5s %7s %6s %6s %7s", c.get("totalDeliveries"), c.get("distinctRecipients"),
                        ((Map<?, ?>) c.get("duplicateRecipients")).size(), ((List<?>) c.get("missing")).size(),
                        ((Map<?, ?>) c.get("nonTarget")).size()));
            } else if (e.get("detail") != null) {
                sb.append("  ").append(e.get("detail"));
            }
            sb.append('\n');
        }
        Map<String, Object> verdict = (Map<String, Object>) rec.get("verdict");
        sb.append('\n').append("판정     ").append(verdict.get("outcome"));
        List<String> reasons = (List<String>) verdict.get("reasons");
        if (!reasons.isEmpty()) {
            sb.append("  ").append(reasons);
        }
        sb.append('\n');
        List<Map<String, Object>> findings = (List<Map<String, Object>>) verdict.get("findings");
        Map<String, List<String>> grouped = new TreeMap<>();
        for (Map<String, Object> f : findings) {
            String key = f.get("classification") + " " + f.get("rule") + " (기대 " + f.get("expected") + ", 실제 "
                    + f.get("actual") + (f.get("resolvedInFixed") == null ? ""
                            : Boolean.TRUE.equals(f.get("resolvedInFixed")) ? ", FIXED에서 해결" : ", FIXED에도 남음")
                    + ")";
            grouped.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(String.valueOf(f.get("subjectId")));
        }
        String unit = booking || custom ? "건 " : "명 ";
        grouped.forEach((k, ids) -> sb.append("  ").append(k).append("  ").append(ids.size()).append(unit)
                .append(ids).append('\n'));
        List<?> fixedOnly = (List<?>) verdict.get("fixedOnlyViolations");
        if (!fixedOnly.isEmpty()) {
            sb.append("  FIXED에서 새로 생긴 위반 ").append(fixedOnly).append('\n');
        }
        boolean held = reasons.stream().anyMatch(r -> r.startsWith("MERGED:REFUSED_AFTER_MERGE"));
        for (Map<String, Object> m : (List<Map<String, Object>>) rec.getOrDefault("failedAfterMerge", List.of())) {
            // 규칙이 이미 합친 결과에서만 생긴 위반으로 잡은 요청은 되풀이하지 않는다
            if (findings.stream().anyMatch(f -> "MERGE_ONLY".equals(f.get("classification")) && ((List<?>) m.get("rules")).contains(f.get("rule")))) {
                continue;
            }
            Object expected = m.get("expectedBy");
            sb.append(expected == null ? "  주의 요청 \"" : "  확인한 거절 \"").append(m.get("step")).append("\": 합치기 전 ").append(m.get("before"))
                    .append(", 합친 결과 ").append(m.get("merged")).append(expected == null ? held ? "  (설명되지 않은 거절이라 판정을 미룸)\n" : "  (알림일 뿐 판정에는 쓰지 않음)\n" : "  " + expected + "\n");
        }
        for (Map<String, Object> m : (List<Map<String, Object>>) rec.getOrDefault("refusedEverywhere", List.of())) {
            sb.append("  참고 요청 \"").append(m.get("step")).append("\": 받은 모든 버전 ").append(m.get("versions")).append("이 똑같이 거절(응답 ")
                    .append(m.get("responses")).append(", ").append(m.get("sent")).append("번 중 ").append(m.get("refused"))
                    .append("번). 합쳐서 생긴 일이 아니라 판정에는 쓰지 않음").append(m.get("answer") == null ? "" : "  앱의 답: " + m.get("answer")).append('\n');
        }
        if (rec.get("comparedToParent") != null) {
            sb.append("재실행 비교 ").append(rec.get("comparedToParent")).append('\n');
        }
        if (rec.get("sourceRepoUnchanged") != null) {
            sb.append("원본 저장소 변경 없음: ").append(rec.get("sourceRepoUnchanged")).append(", 임시 폴더 삭제: ")
                    .append(rec.get("workspaceRemoved")).append('\n');
        }
        sb.append("기록     ").append(runDir.resolve("run.json")).append('\n');
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true,
                java.nio.charset.StandardCharsets.UTF_8).print(sb);
    }
}
