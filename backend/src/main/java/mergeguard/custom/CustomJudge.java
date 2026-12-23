package mergeguard.custom;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.VerdictClassifier;
import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/**
 * 직접 등록한 프로젝트의 판정. 사람이 승인한 규칙만 받는다.
 * 관측 누락, 검사하지 못한 규칙, 병합본에서도 돌지 않은 단계가 하나라도 있으면 INCONCLUSIVE다.
 */
public final class CustomJudge {
    public record Judgement(Verdict verdict, Map<Version, List<Violation>> violations) {
    }

    private CustomJudge() {
    }

    public static Judgement judge(ParseResult<CustomCase> input, List<Rule> approved, Map<Version, CustomObservation> observations) {
        return judge(input, approved, observations, Map.of());
    }

    /**
     * @param refusals 버전 → 합치기 전 브랜치에서는 되던 요청이 거절된 것 가운데 아무도 설명하지 않은 것(accept에 없고, succeeds 규칙이 보지 않고,
     *                 사람이 정상이라고 확인하지 않았다). 남은 요청과 관측으로 규칙은 검사하되, 이것이 있으면 통과라고 하지 않는다.
     */
    public static Judgement judge(ParseResult<CustomCase> input, List<Rule> approved, Map<Version, CustomObservation> observations,
            Map<Version, List<String>> refusals) {
        // 거절을 정상으로 확인한 기록으로는 위반을 찾지 않는다. 그것만 있으면 검사할 규칙이 없는 것이다.
        List<Rule> rules = approved.stream().filter(Rule::judges).toList();
        if (!input.ok()) {
            return new Judgement(new Verdict(Outcome.INVALID_INPUT, List.of(), input.errors(), List.of()), Map.of());
        }
        if (rules.isEmpty()) {
            return new Judgement(inconclusive(List.of("NO_APPROVED_RULES")), Map.of());
        }
        List<Version> versions = new ArrayList<>(Version.REQUIRED);
        if (observations.containsKey(Version.FIXED)) {
            versions.add(Version.FIXED);
        }
        List<String> reasons = new ArrayList<>();
        Map<Version, List<Violation>> found = new EnumMap<>(Version.class);
        for (Version v : versions) {
            CustomObservation o = observations.get(v);
            if (o == null) {
                reasons.add(v + ":MISSING_OBSERVATION");
            } else if (o.status() != ObservationStatus.OK) {
                reasons.add(v + ":" + o.status());
            } else {
                try {
                    List<Violation> list = new ArrayList<>();
                    for (Rule r : rules) {
                        if (r.whenFeature() == null || o.features().contains(r.whenFeature())) {
                            list.addAll(RuleChecker.check(r, input.value().values(), o));
                        }
                    }
                    found.put(v, List.copyOf(list));
                } catch (RuleChecker.InvalidObservation e) {
                    reasons.add(v + ":OBSERVATION_INVALID(" + e.getMessage() + ")");
                }
            }
        }
        CustomObservation merged = observations.get(Version.MERGED);
        if (merged != null && merged.status() == ObservationStatus.OK) {
            rules.stream().filter(r -> r.whenFeature() != null && !merged.features().contains(r.whenFeature()))
                    .forEach(r -> reasons.add("RULE_NOT_EVALUATED:" + r.id()));
            // 입력의 배열이 비어 한 번도 보내지 않은 요청은 성공했다고 말할 수 없다.
            rules.stream().filter(r -> r.type() == Rule.Type.succeeds && !merged.responses().containsKey(r.step()))
                    .map(r -> "RULE_NOT_EVALUATED:" + r.id()).filter(x -> !reasons.contains(x)).forEach(reasons::add);
            merged.responses().entrySet().stream().filter(e -> CustomObservation.SKIPPED.equals(e.getValue()))
                    .map(Map.Entry::getKey).sorted().forEach(s -> reasons.add("STEP_NOT_RUN:" + s));
        }
        Verdict verdict = reasons.isEmpty() ? VerdictClassifier.classify(found) : null;
        // 이미 찾은 위반은 거절이 있었다고 숨기지 않는다. 통과나 "고친 브랜치에서 사라짐"만 거절 때문에 말할 수 없다.
        boolean clean = verdict == null || verdict.outcome() == Outcome.PASS;
        boolean fixed = clean || verdict.fixedOnlyViolations().isEmpty()
                && verdict.findings().stream().allMatch(f -> Boolean.TRUE.equals(f.resolvedInFixed()));
        for (Version v : versions) {
            if (v == Version.FIXED ? fixed : clean) {
                refusals.getOrDefault(v, List.of()).forEach(r -> reasons.add(v + ":" + ObservationStatus.REFUSED_AFTER_MERGE + "(" + r + ")"));
            }
        }
        return new Judgement(reasons.isEmpty() ? verdict : inconclusive(reasons), found);
    }

    private static Verdict inconclusive(List<String> reasons) {
        return new Verdict(Outcome.INCONCLUSIVE, List.of(), List.copyOf(reasons), List.of());
    }
}
