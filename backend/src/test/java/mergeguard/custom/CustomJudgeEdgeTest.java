package mergeguard.custom;

import static mergeguard.custom.CustomJudgeTest.all;
import static mergeguard.custom.CustomJudgeTest.four;
import static mergeguard.custom.CustomJudgeTest.judge;
import static mergeguard.custom.CustomJudgeTest.json;
import static mergeguard.custom.CustomJudgeTest.keys;
import static mergeguard.custom.CustomJudgeTest.ok;
import static mergeguard.custom.CustomJudgeTest.rows;
import static mergeguard.custom.CustomJudgeTest.rule;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import mergeguard.verdict.Classification;
import mergeguard.verdict.Finding;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;

/**
 * 판정기와 규칙 검사의 경계 동작. 변이 테스트(PIT)에서 기존 테스트가 잡지 못한 곳을 메운다.
 * 관측값은 모두 손으로 쓴 값이고, 기대값은 규칙의 뜻(문서와 주석)에서 정했다.
 */
class CustomJudgeEdgeTest {
    static final String POS = "{'id':'POS','title':'t','type':'each','table':'t','subject':['id'],'field':'pay','op':'>=','right':0}";
    static final String GOOD = "[{'id':'O1','pay':0}]";
    static final String BAD = "[{'id':'O1','pay':-1}]";

    // ---------- 판정기 ----------

    @Test
    void 입력이_잘못되면_규칙이나_관측과_무관하게_INVALID_INPUT() {
        CustomJudge.Judgement j = CustomJudge.judge(CustomCase.parse("{\"caseId\":\"c-1\",\"domain\":\"notice\",\"values\":{}}"),
                List.of(rule(POS)), all("t", GOOD));
        assertEquals(Outcome.INVALID_INPUT, j.verdict().outcome());
        assertEquals(List.of("domain: custom이어야 한다"), j.verdict().reasons());
        assertEquals(Map.of(), j.violations());
        // 규칙이 없어도 입력 오류가 먼저다
        assertEquals(Outcome.INVALID_INPUT, CustomJudge.judge(CustomCase.parse("[]"), List.of(), all("t", GOOD)).verdict().outcome());
    }

    @Test
    void 관측이_아예_없는_버전은_MISSING_OBSERVATION() {
        Map<Version, CustomObservation> obs = all("t", GOOD);
        obs.remove(Version.A);
        Verdict v = judge(POS, obs);
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("A:MISSING_OBSERVATION"), v.reasons());
    }

    @Test
    void 판정_결과에는_버전별로_찾은_위반이_함께_나온다() {
        Map<Version, CustomObservation> obs = all("t", GOOD);
        obs.put(Version.MERGED, ok(List.of("COUPON"), "t", BAD));
        CustomJudge.Judgement j = CustomJudge.judge(CustomJudgeTest.input(), List.of(rule(POS)), obs);
        assertEquals(List.of(), j.violations().get(Version.BASE));
        assertEquals(1, j.violations().get(Version.MERGED).size());
        assertEquals("POS", j.violations().get(Version.MERGED).get(0).rule());
        assertEquals("O1", j.violations().get(Version.MERGED).get(0).subjectId());
        assertEquals("pay >= 0", j.violations().get(Version.MERGED).get(0).expected());
        assertEquals("pay = -1", j.violations().get(Version.MERGED).get(0).actual());
    }

    @Test
    void whenFeature가_있는_규칙은_그_기능이_켜진_버전에서만_검사한다() {
        String rule = "{'id':'POS','title':'t','type':'each','table':'t','subject':['id'],'field':'pay','op':'>=','right':0,'whenFeature':'POINT'}";
        // 네 버전 모두 같은 나쁜 행이 있지만 기능은 병합본에서만 켜졌다. 꺼진 버전까지 검사하면 "전부터 있던 문제"가 된다.
        Map<Version, CustomObservation> obs = all("t", BAD);
        obs.put(Version.MERGED, ok(List.of("POINT"), "t", BAD));
        Verdict v = judge(rule, obs);
        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals(Classification.MERGE_ONLY, v.findings().get(0).classification());
        // 기능 조건이 없는 규칙은 모든 버전에서 본다
        assertEquals(Classification.PRE_EXISTING, judge(POS, obs).findings().get(0).classification());
    }

    @Test
    void 같은_규칙을_검사하지_못한_이유는_한_번만_적는다() {
        String rule = "{'id':'READ','title':'t','type':'succeeds','step':'조회','whenFeature':'POINT'}";
        // 병합본에서 기능도 꺼져 있고 요청도 보내지 않았다
        Verdict v = judge(rule, all("t", "[]"));
        assertEquals(List.of("RULE_NOT_EVALUATED:READ"), v.reasons());
    }

    @Test
    void 통과일_때는_어느_버전의_설명되지_않은_거절이든_통과를_막는다() {
        Map<Version, List<String>> refused = Map.of(Version.A, List.of("요청 \"확정\" 응답 409"));
        Verdict v = CustomJudge.judge(CustomJudgeTest.input(), List.of(rule(POS)), all("t", GOOD), refused).verdict();
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("A:REFUSED_AFTER_MERGE(요청 \"확정\" 응답 409)"), v.reasons());
    }

    @Test
    void 수정본의_거절은_위반이_모두_사라졌다고_말할_때만_막는다() {
        List<Rule> rules = List.of(rule(POS));
        Map<Version, List<String>> refused = Map.of(Version.FIXED, List.of("요청 \"확정\" 응답 409"));

        // 수정본에서 위반이 사라졌다: "고쳐졌다"고 말하려는 참이므로 거절이 있으면 보류한다
        Map<Version, CustomObservation> resolved = all("t", GOOD);
        resolved.put(Version.MERGED, ok(List.of("COUPON"), "t", BAD));
        resolved.put(Version.FIXED, ok(List.of("COUPON"), "t", GOOD));
        Verdict held = CustomJudge.judge(CustomJudgeTest.input(), rules, resolved, refused).verdict();
        assertEquals(Outcome.INCONCLUSIVE, held.outcome());
        assertEquals(List.of("FIXED:REFUSED_AFTER_MERGE(요청 \"확정\" 응답 409)"), held.reasons());
        // 거절이 없으면 같은 관측은 해결된 위반이다
        Verdict plain = CustomJudge.judge(CustomJudgeTest.input(), rules, resolved).verdict();
        assertEquals(Outcome.VIOLATION, plain.outcome());
        assertEquals(Boolean.TRUE, plain.findings().get(0).resolvedInFixed());

        // 수정본에도 위반이 남았다: 이미 찾은 위반을 거절 때문에 숨기지 않는다
        Map<Version, CustomObservation> unresolved = new HashMap<>(resolved);
        unresolved.put(Version.FIXED, ok(List.of("COUPON"), "t", BAD));
        Verdict kept = CustomJudge.judge(CustomJudgeTest.input(), rules, unresolved, refused).verdict();
        assertEquals(Outcome.VIOLATION, kept.outcome());
        assertEquals(Boolean.FALSE, kept.findings().get(0).resolvedInFixed());

        // 수정본에서 다른 위반이 새로 생겼다: 역시 숨기지 않는다
        Map<Version, CustomObservation> fresh = new HashMap<>(resolved);
        fresh.put(Version.FIXED, ok(List.of("COUPON"), "t", "[{'id':'O1','pay':0},{'id':'O9','pay':-3}]"));
        Verdict newOne = CustomJudge.judge(CustomJudgeTest.input(), rules, fresh, refused).verdict();
        assertEquals(Outcome.VIOLATION, newOne.outcome());
        assertEquals(1, newOne.fixedOnlyViolations().size());

        // 병합본의 거절은 위반을 찾았으면 적지 않고, 수정본의 거절만 적는다
        Map<Version, List<String>> both = Map.of(Version.MERGED, List.of("m"), Version.FIXED, List.of("f"));
        assertEquals(List.of("FIXED:REFUSED_AFTER_MERGE(f)"),
                CustomJudge.judge(CustomJudgeTest.input(), rules, resolved, both).verdict().reasons());
    }

    // ---------- 표와 필드가 없을 때 ----------

    @Test
    void 관측한_표가_하나도_없으면_있는_표_목록을_붙이지_않는다() {
        Map<Version, CustomObservation> obs = new EnumMap<>(Version.class);
        for (Version v : Version.REQUIRED) {
            obs.put(v, new CustomObservation(ObservationStatus.OK, List.of(), Map.of(), Map.of()));
        }
        assertEquals("BASE:OBSERVATION_INVALID(규칙 POS: 관측한 표에 t 없음)", judge(POS, obs).reasons().get(0));
    }

    @Test
    void 규칙이_보는_필드가_비었거나_값이_아니면_보류한다() {
        assertEquals("BASE:OBSERVATION_INVALID(규칙 POS, 표 t: pay 필드가 없거나 값이 아님)",
                judge(POS, all("t", "[{'id':'O1','pay':null}]")).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 POS, 표 t: pay 필드가 없거나 값이 아님)",
                judge(POS, all("t", "[{'id':'O1','pay':{'amount':1}}]")).reasons().get(0));
        // 행이 객체가 아니면 있는 필드를 알려 줄 수 없다
        assertEquals("BASE:OBSERVATION_INVALID(규칙 POS, 표 t: pay 필드가 없거나 값이 아님)",
                judge(POS, all("t", "[5]")).reasons().get(0));
    }

    // ---------- 행 조건(where)의 경계 ----------

    static final String WHERE = "{'id':'R','title':'t','type':'each','table':'t','subject':['id'],'field':'n','op':'>=','right':0,'where':[%s]}";

    @Test
    void where에서_한쪽만_빈_두_필드는_다르다고만_맞는다() {
        String rows = "[{'id':'O1','n':-1,'a':null,'b':1},{'id':'O2','n':-1,'a':2,'b':null}]";
        assertEquals(List.of(), keys(WHERE.formatted("{'field':'a','op':'==','value':{'field':'b'}}"), rows));
        assertEquals(List.of("R/O1", "R/O2"), keys(WHERE.formatted("{'field':'a','op':'!=','value':{'field':'b'}}"), rows));
        // 크기는 견줄 수 없으니 맞지 않는 행이다(보류가 아니다)
        assertEquals(List.of(), keys(WHERE.formatted("{'field':'a','op':'<','value':{'field':'b'}}"), rows));
        assertEquals(List.of(), keys(WHERE.formatted("{'field':'a','op':'>=','value':{'field':'b'}}"), rows));
    }

    @Test
    void where의_필드가_값이_아니면_보류한다() {
        String rows = "[{'id':'O1','n':-1,'a':{'x':1},'b':1,'c':[1]}]";
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: where의 a, b 필드가 값이 아님)",
                judge(WHERE.formatted("{'field':'a','op':'==','value':{'field':'b'}}"), all("t", rows)).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: where의 b, c 필드가 값이 아님)",
                judge(WHERE.formatted("{'field':'b','op':'==','value':{'field':'c'}}"), all("t", rows)).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: where의 a 필드가 값이 아님)",
                judge(WHERE.formatted("{'field':'a','op':'==','value':1}"), all("t", rows)).reasons().get(0));
    }

    @Test
    void where의_빈_값은_숫자와도_같지_않고_크기를_견주면_맞지_않는다() {
        String rows = "[{'id':'O1','n':-1,'k':null},{'id':'O2','n':-1,'k':5}]";
        assertEquals(List.of("R/O2"), keys(WHERE.formatted("{'field':'k','op':'==','value':5}"), rows));
        assertEquals(List.of("R/O1"), keys(WHERE.formatted("{'field':'k','op':'!=','value':5}"), rows));
        assertEquals(List.of("R/O2"), keys(WHERE.formatted("{'field':'k','op':'>=','value':5}"), rows));
    }

    @Test
    void where가_가리킨_입력값이_없거나_값이_아니면_보류한다() {
        String rows = "[{'id':'O1','n':1}]";
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: 입력에 $nothing 값이 없음)",
                judge(WHERE.formatted("{'field':'n','op':'==','value':'$nothing'}"), all("t", rows)).reasons().get(0));
        // 배열은 값 하나가 아니다
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: 입력에 $orders 값이 없음)",
                judge(WHERE.formatted("{'field':'n','op':'==','value':'$orders'}"), all("t", rows)).reasons().get(0));
        // 입력에 null로 적힌 값도 없는 값이다
        Verdict v = CustomJudge.judge(CustomCase.parse("{\"caseId\":\"c-1\",\"domain\":\"custom\",\"values\":{\"limit\":null}}"),
                List.of(rule(WHERE.formatted("{'field':'n','op':'==','value':'$limit'}"))), all("t", rows)).verdict();
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: 입력에 $limit 값이 없음)", v.reasons().get(0));
    }

    @Test
    void where에서_글자의_크기나_숫자와_글자는_견줄_수_없어_보류한다() {
        String rows = "[{'id':'O1','n':1,'s':'PAID','k':5}]";
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: where의 s 값을 비교할 수 없음: \"PAID\" < \"Q\")",
                judge(WHERE.formatted("{'field':'s','op':'<','value':'Q'}"), all("t", rows)).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: where의 k 값을 비교할 수 없음: 5 == \"5\")",
                judge(WHERE.formatted("{'field':'k','op':'==','value':'5'}"), all("t", rows)).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: where의 s 값을 비교할 수 없음: \"PAID\" != 5)",
                judge(WHERE.formatted("{'field':'s','op':'!=','value':5}"), all("t", rows)).reasons().get(0));
    }

    // ---------- 규칙 종류별 경계 ----------

    @Test
    void each는_글자를_같다와_다르다로만_견준다() {
        String eq = "{'id':'S','title':'t','type':'each','table':'t','subject':['id'],'field':'status','op':'==','right':'PAID'}";
        assertEquals(List.of("S/O2"), keys(eq, "[{'id':'O1','status':'PAID'},{'id':'O2','status':'OPEN'}]"));
        assertEquals(List.of("S/O1"), keys(eq.replace("==", "!="), "[{'id':'O1','status':'PAID'},{'id':'O2','status':'OPEN'}]"));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 S, 표 t: status 값을 비교할 수 없음: \"PAID\" < \"PAID\")",
                judge(eq.replace("==", "<"), all("t", "[{'id':'O1','status':'PAID'}]")).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 S, 표 t: status 값을 비교할 수 없음: 1 == \"PAID\")",
                judge(eq, all("t", "[{'id':'O1','status':1}]")).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 POS, 표 t: pay 값을 비교할 수 없음: \"0\" >= 0)",
                judge(POS, all("t", "[{'id':'O1','pay':'0'}]")).reasons().get(0));
    }

    @Test
    void 초과와_미만은_같은_값을_허용하지_않는다() {
        String gt = "{'id':'G','title':'t','type':'each','table':'t','subject':['id'],'field':'n','op':'>','right':5}";
        assertEquals(List.of("G/a", "G/b"), keys(gt, "[{'id':'a','n':4},{'id':'b','n':5},{'id':'c','n':6}]"));
        assertEquals(List.of("G/b", "G/c"), keys(gt.replace("'>'", "'<'"), "[{'id':'a','n':4},{'id':'b','n':5},{'id':'c','n':6}]"));
        assertEquals(List.of("G/b"), keys(gt.replace("'>'", "'!='"), "[{'id':'a','n':4},{'id':'b','n':5},{'id':'c','n':6}]"));
        assertEquals(List.of("G/a", "G/c"), keys(gt.replace("'>'", "'=='"), "[{'id':'a','n':4},{'id':'b','n':5.0},{'id':'c','n':6}]"));
    }

    @Test
    void each의_오른쪽이_가리킨_입력값이_없으면_보류한다() {
        String rule = "{'id':'I','title':'t','type':'each','table':'t','subject':['id'],'field':'used','op':'<=','right':'%s'}";
        assertEquals("BASE:OBSERVATION_INVALID(규칙 I, 표 t: 입력에 $nothing 값이 없음)",
                judge(rule.formatted("$nothing"), all("t", "[{'id':'O1','used':1}]")).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 I, 표 t: 입력에 $orders 값이 없음)",
                judge(rule.formatted("$orders"), all("t", "[{'id':'O1','used':1}]")).reasons().get(0));
        // 입력에 null로 적힌 값도 없는 값이다
        Verdict v = CustomJudge.judge(CustomCase.parse("{\"caseId\":\"c-1\",\"domain\":\"custom\",\"values\":{\"limit\":null}}"),
                List.of(rule(rule.formatted("$limit"))), all("t", "[{'id':'O1','used':1}]")).verdict();
        assertEquals("BASE:OBSERVATION_INVALID(규칙 I, 표 t: 입력에 $limit 값이 없음)", v.reasons().get(0));
    }

    @Test
    void group의_위반은_무엇을_얼마와_견줬는지_적는다() {
        String sum = "{'id':'SUM','title':'t','type':'group','table':'t','by':['o'],'aggregate':'sum','field':'v','op':'<=','right':100}";
        Finding s = judge(sum, all("t", "[{'o':'O1','v':60},{'o':'O1','v':41}]")).findings().get(0);
        assertEquals("v 합계 <= 100", s.evidence().get(Version.BASE).expected());
        assertEquals("v 합계 = 101", s.evidence().get(Version.BASE).actual());
        String count = "{'id':'CNT','title':'t','type':'group','table':'t','by':['o'],'aggregate':'count','op':'==','right':1}";
        Finding c = judge(count, all("t", "[{'o':'O1'},{'o':'O1'}]")).findings().get(0);
        assertEquals("행 수 == 1", c.evidence().get(Version.BASE).expected());
        assertEquals("행 수 = 2", c.evidence().get(Version.BASE).actual());
        // 합계는 행 수가 아니라 값의 합이다
        assertEquals(List.of(), keys(sum, "[{'o':'O1','v':1},{'o':'O1','v':1},{'o':'O1','v':1}]"));
    }

    @Test
    void perInput은_입력_항목마다_그_항목의_행만_센다() {
        String rule = "{'id':'KEPT','title':'t','type':'perInput','table':'t','values':'$orders','itemField':'id','field':'id','op':'==','right':1}";
        // 다른 대상의 행은 세지 않는다
        assertEquals(List.of(), keys(rule, "[{'id':'O1'},{'id':'X'},{'id':'Y'}]"));
        assertEquals(List.of("KEPT/O1"), keys(rule, "[{'id':'O1'},{'id':'O1'}]"));
        Finding f = judge(rule, all("t", "[]")).findings().get(0);
        assertEquals("행 수 == 1", f.evidence().get(Version.BASE).expected());
        assertEquals("0건", f.evidence().get(Version.BASE).actual());
    }

    @Test
    void perInput은_itemField가_없으면_입력_항목_자체를_대상으로_쓴다() {
        String rule = "{'id':'KEPT','title':'t','type':'perInput','table':'t','values':'$ids','field':'id','op':'==','right':1}";
        Verdict v = CustomJudge.judge(CustomCase.parse("{\"caseId\":\"c-1\",\"domain\":\"custom\",\"values\":{\"ids\":[\"A\",\"B\"]}}"),
                List.of(rule(rule)), all("t", "[{'id':'A'}]")).verdict();
        assertEquals(List.of("KEPT/B"), v.findings().stream().map(f -> f.key().toString()).toList());
    }

    @Test
    void perInput이_가리킨_입력이_없거나_배열이_아니면_보류한다() {
        String rule = "{'id':'KEPT','title':'t','type':'perInput','table':'t','values':'%s','itemField':'id','field':'id','op':'==','right':1}";
        assertEquals("BASE:OBSERVATION_INVALID(규칙 KEPT, 표 t: 입력 $nothing이(가) 배열이 아님)",
                judge(rule.formatted("$nothing"), all("t", "[]")).reasons().get(0));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 KEPT, 표 t: 입력 $coupon이(가) 배열이 아님)",
                judge(rule.formatted("$coupon"), all("t", "[]")).reasons().get(0));
    }

    @Test
    void noOverlap의_위반은_겹친_구간을_적고_대상은_이름순으로_잇는다() {
        String rule = "{'id':'OV','title':'t','type':'noOverlap','table':'t','by':['room'],'subject':['id'],'start':'s','end':'e'}";
        Finding f = judge(rule, all("t", "[{'id':'b','room':'R1','s':9,'e':20},{'id':'a','room':'R1','s':0,'e':10}]")).findings().get(0);
        assertEquals("OV/a+b", f.key().toString());
        assertEquals("겹침 없음", f.evidence().get(Version.BASE).expected());
        assertEquals("[9, 10) 겹침", f.evidence().get(Version.BASE).actual());
    }

    @Test
    void by가_없는_compare는_행이_하나도_없어도_표_전체를_견준다() {
        String rule = "{'id':'ANY','title':'t','type':'compare','table':'items','aggregate':'count','op':'>=','right':1}";
        assertEquals(List.of("ANY/전체"), CustomJudgeTest.keys2(rule, "[]", "[]"));
        assertEquals(List.of(), CustomJudgeTest.keys2(rule, "[{'p':'P1'}]", "[]"));
    }

    @Test
    void succeeds는_응답_기록이_비어_있으면_보류한다() {
        CustomObservation empty = new CustomObservation(ObservationStatus.OK, List.of("COUPON"), Map.of("조회", "403"),
                Map.of("t", List.of()), Map.of("조회", List.of()));
        CustomObservation good = CustomJudgeTest.answered(200);
        Verdict v = judge(CustomJudgeTest.READ, four(good, good, good, empty));
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("MERGED:OBSERVATION_INVALID(규칙 READ: 요청 \"조회\"의 응답 기록이 없음)"), v.reasons());
    }

    @Test
    void succeeds는_2xx만_성공으로_본다() {
        CustomObservation good = CustomJudgeTest.answered(200);
        for (int status : new int[] {199, 300, 302, 400, 500}) {
            Verdict v = judge(CustomJudgeTest.READ, four(good, good, good, CustomJudgeTest.answered(status)));
            assertEquals(Outcome.VIOLATION, v.outcome(), "응답 " + status);
            assertEquals("성공(2xx)", v.findings().get(0).evidence().get(Version.MERGED).expected());
        }
        for (int status : new int[] {200, 201, 299}) {
            assertEquals(Outcome.PASS, judge(CustomJudgeTest.READ, four(good, good, good, CustomJudgeTest.answered(status))).outcome(), "응답 " + status);
        }
    }

    // ---------- 입력 파싱 ----------

    @Test
    void 입력은_객체이고_허용한_필드만_가져야_한다() {
        assertEquals(List.of("최상위 값은 객체여야 한다"), CustomCase.parse("[]").errors());
        assertTrue(CustomCase.parse("{").errors().get(0).startsWith("JSON 문법 오류: "));
        assertFalse(CustomCase.parse("{").ok());
        assertEquals(List.of("extra: 허용하지 않은 필드"),
                CustomCase.parse("{\"caseId\":\"c-1\",\"domain\":\"custom\",\"values\":{},\"extra\":1}").errors());
        assertEquals(List.of("caseId: 소문자로 시작하는 영문·숫자·하이픈 48자 이하"),
                CustomCase.parse("{\"caseId\":\"C-1\",\"domain\":\"custom\",\"values\":{}}").errors());
        assertEquals(List.of("caseId: 소문자로 시작하는 영문·숫자·하이픈 48자 이하"),
                CustomCase.parse("{\"caseId\":7,\"domain\":\"custom\",\"values\":{}}").errors());
        assertEquals(List.of("domain: custom이어야 한다"),
                CustomCase.parse("{\"caseId\":\"c-1\",\"domain\":7,\"values\":{}}").errors());
        assertEquals(List.of("values: 객체가 필요하다"),
                CustomCase.parse("{\"caseId\":\"c-1\",\"domain\":\"custom\",\"values\":[]}").errors());
        CustomCase ok = CustomCase.parse("{\"caseId\":\"c-1\",\"domain\":\"custom\",\"values\":{\"n\":1}}").value();
        assertEquals("c-1", ok.caseId());
        assertEquals(json("{'n':1}"), ok.values());
        assertEquals(1, rows("[{'n':1}]").size());
    }
}
