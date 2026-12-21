package mergeguard.runner;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import mergeguard.notice.Delivery;
import mergeguard.notice.NoticeCase;
import mergeguard.notice.NoticeCaseParser;
import mergeguard.notice.NoticeCheckResult;
import mergeguard.notice.NoticeJudge;
import mergeguard.notice.NoticeJudgement;
import mergeguard.notice.NoticeObservation;
import mergeguard.runner.probe.NoticeProbe;
import mergeguard.runner.probe.ProbeCall;
import mergeguard.runner.probe.ProbeResult;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Version;

/** 공지 알림: 등록 프로젝트 notice-lab. M2 1차 구현의 공지 전용 코드를 그대로 옮겼다. */
final class NoticeDomain extends Domain {
    static final String SCENARIO_DEPARTMENT = "CS";
    static final String SCENARIO_KEYWORD = "장학";
    static final String SCENARIO_TITLE = "2027학년도 1학기 장학금 신청 안내";
    private static final Map<Version, List<String>> EXPECTED_FEATURES = Map.of(
            Version.BASE, List.of(),
            Version.A, List.of("DEPARTMENT"),
            Version.B, List.of("KEYWORD"),
            Version.MERGED, List.of("DEPARTMENT", "KEYWORD"),
            Version.FIXED, List.of("DEPARTMENT", "KEYWORD"));

    private ParseResult<NoticeCase> parsed;
    private final Map<Version, NoticeObservation> observations = new EnumMap<>(Version.class);

    NoticeDomain(String inputJson) {
        super(inputJson);
    }

    @Override
    String name() {
        return "notice";
    }

    @Override
    String ruleVersion() {
        return "notice@mergeguard-backend-0.1.0-SNAPSHOT";
    }

    @Override
    boolean parse() {
        parsed = NoticeCaseParser.parse(inputJson);
        return parsed.ok();
    }

    @Override
    String caseId() {
        return parsed != null && parsed.ok() ? parsed.value().caseId() : null;
    }

    @Override
    List<String> expectedFeatures(Version v) {
        return EXPECTED_FEATURES.get(v);
    }

    @Override
    ProbeCall probeCall(int readySeconds) {
        NoticeCase c = parsed.value();
        NoticeProbe.Input in = new NoticeProbe.Input(c.noticeId(), SCENARIO_DEPARTMENT, SCENARIO_KEYWORD,
                SCENARIO_TITLE, List.copyOf(c.department()), List.copyOf(c.keyword()), readySeconds);
        return new ProbeCall(NoticeProbe.class.getName(), in, NoticeProbe.Result.class,
                url -> NoticeProbe.run(url, in));
    }

    @Override
    Observed accept(Version v, ProbeResult result) {
        NoticeProbe.Result probe = (NoticeProbe.Result) result;
        List<Delivery> deliveries = probe.deliveries().stream()
                .map(d -> new Delivery(d.noticeId(), d.studentId(), d.channel())).toList();
        observations.put(v, NoticeObservation.ok(deliveries));
        String hash = sha256Lines(deliveries.stream()
                .map(d -> d.noticeId() + "\t" + d.studentId() + "\t" + d.channel()).toList());
        return new Observed(hash, Map.of("deliveryCount", deliveries.size()));
    }

    @Override
    void fail(Version v, ObservationStatus status) {
        observations.put(v, NoticeObservation.failed(status));
    }

    @Override
    Judged judge() {
        NoticeJudgement j = NoticeJudge.judge(parsed, observations);
        Map<String, Object> checks = new LinkedHashMap<>();
        for (Version v : Version.values()) {
            NoticeCheckResult r = j.results().get(v);
            if (r == null) {
                continue;
            }
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("passed", r.passed());
            c.put("totalDeliveries", r.totalDeliveries());
            c.put("distinctRecipients", r.countsByStudent().size());
            c.put("duplicateRecipients", new TreeMap<>(r.duplicateRecipients()));
            c.put("excessDeliveries", r.excessDeliveries());
            c.put("missing", r.missing().stream().sorted().toList());
            c.put("nonTarget", new TreeMap<>(r.nonTarget()));
            checks.put(v.name(), c);
        }
        return new Judged(j.verdict(), checks);
    }
}
