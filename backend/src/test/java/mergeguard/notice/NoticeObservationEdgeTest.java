package mergeguard.notice;

import static mergeguard.notice.Fixtures.DEPT;
import static mergeguard.notice.Fixtures.example;
import static mergeguard.notice.Fixtures.twoSendersWithoutDedup;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;

/** 발송 기록의 형식 오류. 학생 ID나 발송 경로가 비어 있는 기록으로는 판정하지 않는다. 관측값은 모두 손으로 쓴 값이다. */
class NoticeObservationEdgeTest {
    @Test
    void 학생_ID나_발송_경로가_비어_있으면_OBSERVATION_INVALID() {
        ParseResult<NoticeCase> input = example("notice-disjoint.json");
        String id = input.value().noticeId();
        List<Delivery> bad = new ArrayList<>();
        bad.add(new Delivery(id, null, DEPT));
        bad.add(new Delivery(id, "", DEPT));
        bad.add(new Delivery(id, "  ", DEPT));
        bad.add(new Delivery(id, "S01", null));
        bad.add(new Delivery(id, "S01", " "));
        bad.add(new Delivery(null, "S01", DEPT));
        bad.add(null);
        for (Delivery d : bad) {
            Map<Version, NoticeObservation> obs = new EnumMap<>(twoSendersWithoutDedup(input.value()));
            List<Delivery> list = new ArrayList<>();
            list.add(d);
            obs.put(Version.A, new NoticeObservation(ObservationStatus.OK, list));
            Verdict v = NoticeJudge.judge(input, obs).verdict();
            assertEquals(Outcome.INCONCLUSIVE, v.outcome(), "기록 " + d);
            assertEquals(List.of("A:OBSERVATION_INVALID"), v.reasons(), "기록 " + d);
        }
    }

    @Test
    void 실패한_관측에는_OK를_넣을_수_없다() {
        assertThrows(IllegalArgumentException.class, () -> NoticeObservation.failed(ObservationStatus.OK));
        assertEquals(ObservationStatus.TIMEOUT, NoticeObservation.failed(ObservationStatus.TIMEOUT).status());
    }
}
