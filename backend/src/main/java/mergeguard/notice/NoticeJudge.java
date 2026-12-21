package mergeguard.notice;

import mergeguard.verdict.ParseResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.VerdictClassifier;
import mergeguard.verdict.Version;
import mergeguard.verdict.Violation;

/**
 * 입력 검증 → 관측 유효성 → 버전별 검사 → 버전 간 분류 순으로 판정한다.
 * 관측 하나라도 얻지 못하면 위반 분류를 만들지 않고 INCONCLUSIVE로 끝낸다.
 */
public final class NoticeJudge {
    private NoticeJudge() {
    }

    public static NoticeJudgement judge(ParseResult<NoticeCase> input, Map<Version, NoticeObservation> observations) {
        if (!input.ok()) {
            return new NoticeJudgement(
                    new Verdict(Outcome.INVALID_INPUT, List.of(), input.errors(), List.of()), Map.of());
        }
        NoticeCase c = input.value();

        List<Version> toCheck = new ArrayList<>(Version.REQUIRED);
        if (observations.containsKey(Version.FIXED)) {
            toCheck.add(Version.FIXED);
        }

        List<String> reasons = new ArrayList<>();
        for (Version v : toCheck) {
            NoticeObservation o = observations.get(v);
            if (o == null) {
                reasons.add(v + ":MISSING_OBSERVATION");
            } else if (o.status() != ObservationStatus.OK) {
                reasons.add(v + ":" + o.status());
            } else if (!wellFormed(c, o.deliveries())) {
                reasons.add(v + ":OBSERVATION_INVALID");
            }
        }

        Map<Version, NoticeCheckResult> results = new EnumMap<>(Version.class);
        for (Version v : toCheck) {
            NoticeObservation o = observations.get(v);
            if (o != null && o.status() == ObservationStatus.OK && wellFormed(c, o.deliveries())) {
                results.put(v, NoticeChecker.check(c, v, o.deliveries()));
            }
        }

        if (!reasons.isEmpty()) {
            return new NoticeJudgement(new Verdict(Outcome.INCONCLUSIVE, List.of(), List.copyOf(reasons), List.of()),
                    Collections.unmodifiableMap(results));
        }

        Map<Version, List<Violation>> violations = new EnumMap<>(Version.class);
        results.forEach((v, r) -> violations.put(v, r.violations()));
        return new NoticeJudgement(VerdictClassifier.classify(violations), Collections.unmodifiableMap(results));
    }

    /** 모든 기록이 이 공지에 대한 것이고 학생 ID와 발송 경로가 비어 있지 않은지. */
    private static boolean wellFormed(NoticeCase c, List<Delivery> deliveries) {
        for (Delivery d : deliveries) {
            if (d == null || !c.noticeId().equals(d.noticeId())
                    || isBlank(d.studentId()) || isBlank(d.channel())) {
                return false;
            }
        }
        return true;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
