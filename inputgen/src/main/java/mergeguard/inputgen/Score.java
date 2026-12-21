package mergeguard.inputgen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 평가 담당자가 개발 폴더 밖 사본(final_label을 붙인 runs.csv)에서 쓰는 집계. docs/03-evaluation.md의 집계 절을 따른다.
 * 개발 중에는 final_label이 없으므로 이 계산을 쓰지 않는다.
 */
public final class Score {
    private Score() {
    }

    public record MethodScore(int conflictCases, int found, int missed, int conflictInconclusive, int normalCases,
            int normalCorrect, int falsePositives, int normalInconclusive, boolean provisional, int attempted,
            int invalid, int duplicate, int runFailed, Double unexecutableRate, Double medianFirstReproductionMs) {
    }

    public record Report(Map<Method, MethodScore> methods, Map<Method, MethodScore> equalValid, int onlyAi,
            int onlyRandom, int both, int neither, int existingMissedOtherFound, List<String> problems,
            Map<String, Map<Method, MethodScore>> byDomain) {
    }

    public static Report compute(List<Map<String, String>> rows) {
        List<String> problems = new ArrayList<>();
        Map<Method, List<Map<String, String>>> byMethod = new EnumMap<>(Method.class);
        Map<Method, List<Map<String, String>>> equalValid = new EnumMap<>(Method.class);
        Map<String, Map<Method, Map<String, String>>> byCase = new LinkedHashMap<>();
        for (Map<String, String> r : rows) {
            String label = r.get("final_label");
            if (!"NORMAL".equals(label) && !"CONFLICT".equals(label)) {
                problems.add(r.get("run_id") + ": final_label이 NORMAL·CONFLICT가 아님 (" + label + ")");
                continue;
            }
            Method m = Method.valueOf(r.get("method"));
            byMethod.computeIfAbsent(m, k -> new ArrayList<>()).add(r);
            byCase.computeIfAbsent(r.get("case_id"), k -> new EnumMap<>(Method.class)).put(m, r);
            String eq = note(r.get("notes"), "equal_valid_prediction");
            if (eq != null) {
                Map<String, String> copy = new LinkedHashMap<>(r);
                copy.put("prediction", eq);
                equalValid.computeIfAbsent(m, k -> new ArrayList<>()).add(copy);
            }
        }
        Map<Method, MethodScore> scores = new EnumMap<>(Method.class);
        byMethod.forEach((m, list) -> scores.put(m, score(list)));
        // 도메인은 rule_version의 '@' 앞부분(notice·booking)에서 읽는다. 도메인마다 따로 보고한다.
        Map<String, Map<Method, List<Map<String, String>>>> grouped = new java.util.TreeMap<>();
        byMethod.forEach((m, list) -> list.forEach(r -> grouped.computeIfAbsent(domainOf(r), k -> new EnumMap<>(Method.class))
                .computeIfAbsent(m, k -> new ArrayList<>()).add(r)));
        Map<String, Map<Method, MethodScore>> byDomain = new java.util.TreeMap<>();
        grouped.forEach((d, mm) -> {
            Map<Method, MethodScore> ms = new EnumMap<>(Method.class);
            mm.forEach((m, list) -> ms.put(m, score(list)));
            byDomain.put(d, ms);
        });
        Map<Method, MethodScore> eqScores = new EnumMap<>(Method.class);
        equalValid.forEach((m, list) -> eqScores.put(m, score(list)));

        int onlyAi = 0;
        int onlyRandom = 0;
        int both = 0;
        int neither = 0;
        int existingMissed = 0;
        for (Map<Method, Map<String, String>> c : byCase.values()) {
            Map<String, String> any = c.values().iterator().next();
            if (!"CONFLICT".equals(any.get("final_label"))) {
                continue;
            }
            String ai = pred(c.get(Method.AI));
            String rnd = pred(c.get(Method.RANDOM));
            if (isConclusive(ai) && isConclusive(rnd)) {
                boolean a = "POSITIVE".equals(ai);
                boolean b = "POSITIVE".equals(rnd);
                if (a && b) {
                    both++;
                } else if (a) {
                    onlyAi++;
                } else if (b) {
                    onlyRandom++;
                } else {
                    neither++;
                }
            }
            if ("NEGATIVE".equals(pred(c.get(Method.EXISTING))) && ("POSITIVE".equals(ai) || "POSITIVE".equals(rnd))) {
                existingMissed++;
            }
        }
        return new Report(scores, eqScores, onlyAi, onlyRandom, both, neither, existingMissed, problems, byDomain);
    }

    static String domainOf(Map<String, String> r) {
        String v = r.get("rule_version");
        if (v == null || v.isEmpty()) {
            return "unknown";
        }
        int at = v.indexOf('@');
        return at < 0 ? v : v.substring(0, at);
    }

    private static String pred(Map<String, String> r) {
        return r == null ? null : r.get("prediction");
    }

    private static boolean isConclusive(String p) {
        return "POSITIVE".equals(p) || "NEGATIVE".equals(p);
    }

    private static MethodScore score(List<Map<String, String>> list) {
        int conflict = 0;
        int found = 0;
        int missed = 0;
        int cInc = 0;
        int normal = 0;
        int nOk = 0;
        int fp = 0;
        int nInc = 0;
        int attempted = 0;
        int invalid = 0;
        int dup = 0;
        int failed = 0;
        List<Long> times = new ArrayList<>();
        for (Map<String, String> r : list) {
            String p = r.get("prediction");
            boolean isConflict = "CONFLICT".equals(r.get("final_label"));
            if (isConflict) {
                conflict++;
                switch (p) {
                    case "POSITIVE" -> {
                        found++;
                        String t = r.get("first_reproduction_ms");
                        if (t != null && !t.isEmpty()) {
                            times.add(Long.parseLong(t));
                        }
                    }
                    case "NEGATIVE" -> missed++;
                    default -> cInc++;
                }
            } else {
                normal++;
                switch (p) {
                    case "POSITIVE" -> fp++;
                    case "NEGATIVE" -> nOk++;
                    default -> nInc++;
                }
            }
            attempted += num(r.get("attempted"));
            invalid += num(r.get("invalid"));
            dup += num(r.get("duplicate"));
            failed += num(r.get("run_failed"));
        }
        Double rate = attempted == 0 ? null : (double) (invalid + dup + failed) / attempted;
        times.sort(null);
        Double median = times.isEmpty() ? null
                : times.size() % 2 == 1 ? (double) times.get(times.size() / 2)
                        : (times.get(times.size() / 2 - 1) + times.get(times.size() / 2)) / 2.0;
        return new MethodScore(conflict, found, missed, cInc, normal, nOk, fp, nInc, cInc + nInc > 0, attempted,
                invalid, dup, failed, rate, median);
    }

    private static int num(String s) {
        return s == null || s.isEmpty() ? 0 : Integer.parseInt(s);
    }

    /** notes의 "키=값; 키=값" 형식에서 값을 찾는다. */
    static String note(String notes, String key) {
        if (notes == null) {
            return null;
        }
        for (String part : notes.split(";")) {
            String p = part.trim();
            if (p.startsWith(key + "=")) {
                return p.substring(key.length() + 1).trim();
            }
        }
        return null;
    }
}
