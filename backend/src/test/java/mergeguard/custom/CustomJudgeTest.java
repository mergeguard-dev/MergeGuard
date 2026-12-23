package mergeguard.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import mergeguard.verdict.Classification;
import mergeguard.verdict.Finding;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Verdict;
import mergeguard.verdict.Version;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 관측값은 모두 손으로 쓴 값이다. */
class CustomJudgeTest {
    static final JsonMapper JSON = JsonMapper.builder().build();
    static final String ADAPTER = """
            {"schemaVersion":1,"featuresPath":"/mg/features","resetPath":"/mg/reset",
             "steps":[{"name":"주문","method":"POST","path":"/orders","body":{"id":"$item.id","price":"$item.price"},"forEach":"$orders"},
                      {"name":"쿠폰","feature":"COUPON","method":"POST","path":"/orders/{orders.0.id}/coupon","body":{"amount":"$coupon"},"accept":[409]}],
             "observe":[{"name":"orders","path":"/mg/orders"}],
             "inputSchema":{"type":"object"}}""";
    static final String INPUT = """
            {"caseId":"c-1","domain":"custom","values":{"orders":[{"id":"O1","price":100}],"coupon":70,"limit":1}}""";

    // ---------- 규칙별 검사 ----------

    @Test
    void unique는_같은_키가_두_번_나오면_키마다_위반_하나() {
        String rule = "{'id':'ONE','title':'한 번만','type':'unique','table':'t','by':['n','s']}";
        assertEquals(List.of(), keys(rule, "[{'n':'N1','s':'S1'},{'n':'N1','s':'S2'}]"));
        assertEquals(List.of("ONE/N1/S1"), keys(rule, "[{'n':'N1','s':'S1'},{'n':'N1','s':'S1'},{'n':'N1','s':'S1'},{'n':'N1','s':'S2'}]"));
    }

    @Test
    void each는_행마다_값을_비교하고_경계값은_통과한다() {
        String rule = "{'id':'POS','title':'음수 금지','type':'each','table':'t','subject':['id'],'field':'pay','op':'>=','right':0}";
        assertEquals(List.of(), keys(rule, "[{'id':'O1','pay':0}]"));
        assertEquals(List.of("POS/O2"), keys(rule, "[{'id':'O1','pay':0},{'id':'O2','pay':-0.01}]"));
    }

    @Test
    void each의_오른쪽은_같은_행의_필드나_입력값일_수_있다() {
        String f = "{'id':'F','title':'t','type':'each','table':'t','subject':['id'],'field':'pay','op':'<=','right':{'field':'price'}}";
        assertEquals(List.of("F/O2"), keys(f, "[{'id':'O1','pay':5,'price':5},{'id':'O2','pay':6,'price':5}]"));
        String in = "{'id':'I','title':'t','type':'each','table':'t','subject':['id'],'field':'used','op':'<=','right':'$limit'}";
        assertEquals(List.of("I/O2"), keys(in, "[{'id':'O1','used':1},{'id':'O2','used':2}]"));
    }

    @Test
    void group은_묶음별_건수나_합계를_비교한다() {
        String sum = "{'id':'SUM','title':'t','type':'group','table':'t','by':['o'],'aggregate':'sum','field':'v','op':'<=','right':100}";
        assertEquals(List.of("SUM/O1"), keys(sum, "[{'o':'O1','v':60},{'o':'O1','v':41},{'o':'O2','v':100}]"));
        String count = "{'id':'CNT','title':'t','type':'group','table':'t','by':['o'],'aggregate':'count','op':'==','right':1}";
        assertEquals(List.of("CNT/O1"), keys(count, "[{'o':'O1'},{'o':'O1'},{'o':'O2'}]"));
    }

    @Test
    void perInput은_기록에_아예_없는_대상도_찾는다() {
        String rule = "{'id':'KEPT','title':'t','type':'perInput','table':'t','values':'$orders','itemField':'id','field':'id','op':'==','right':1}";
        assertEquals(List.of(), keys(rule, "[{'id':'O1'}]"));
        assertEquals(List.of("KEPT/O1"), keys(rule, "[]"));
    }

    @Test
    void noOverlap은_맞닿는_구간을_허용하고_같은_묶음만_비교한다() {
        String rule = "{'id':'OV','title':'t','type':'noOverlap','table':'t','by':['room'],'subject':['id'],'start':'s','end':'e'}";
        assertEquals(List.of(), keys(rule, "[{'id':'a','room':'R1','s':0,'e':10},{'id':'b','room':'R1','s':10,'e':20},{'id':'c','room':'R2','s':5,'e':15}]"));
        assertEquals(List.of("OV/a+b"), keys(rule, "[{'id':'b','room':'R1','s':9,'e':20},{'id':'a','room':'R1','s':0,'e':10}]"));
    }

    @Test
    void 규칙이_보는_필드가_없으면_통과가_아니라_판정_보류다() {
        String rule = "{'id':'POS','title':'t','type':'each','table':'t','subject':['id'],'field':'pay','op':'>=','right':0}";
        Map<Version, CustomObservation> obs = all("t", "[{'id':'O1','pay':1}]");
        obs.put(Version.MERGED, ok(List.of("COUPON"), "t", "[{'id':'O1','payment':1}]"));
        Verdict v = judge(rule, obs);
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertTrue(v.reasons().get(0).startsWith("MERGED:OBSERVATION_INVALID"), v.reasons().toString());
        // 어느 규칙의 어느 필드인지, 대신 쓸 수 있는 필드가 무엇인지까지 알린다(규칙의 오타를 앱 탓으로 읽지 않게)
        assertEquals("MERGED:OBSERVATION_INVALID(규칙 POS, 표 t: pay 필드가 없음. 있는 필드: id, payment)", v.reasons().get(0));
    }

    @Test
    void 규칙이_가리킨_표가_없으면_있는_표를_알려_준다() {
        String rule = "{'id':'POS','title':'t','type':'each','table':'orders','subject':['id'],'field':'pay','op':'>=','right':0}";
        Verdict v = judge(rule, all("t", "[{'id':'O1','pay':1}]"));
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals("BASE:OBSERVATION_INVALID(규칙 POS: 관측한 표에 orders 없음. 있는 표: t)", v.reasons().get(0));
    }

    // ---------- 버전 간 판정 ----------

    @Test
    void 병합본에서만_생긴_위반은_MERGE_ONLY이고_수정본에서_해결_여부를_남긴다() {
        String rule = "{'id':'POS','title':'t','type':'each','table':'t','subject':['id'],'field':'pay','op':'>=','right':0}";
        Map<Version, CustomObservation> obs = all("t", "[{'id':'O1','pay':1}]");
        obs.put(Version.MERGED, ok(List.of("COUPON"), "t", "[{'id':'O1','pay':-1}]"));
        obs.put(Version.FIXED, ok(List.of("COUPON"), "t", "[{'id':'O1','pay':0}]"));
        Verdict v = judge(rule, obs);
        assertEquals(Outcome.VIOLATION, v.outcome());
        Finding f = v.findings().get(0);
        assertEquals(Classification.MERGE_ONLY, f.classification());
        assertEquals(Boolean.TRUE, f.resolvedInFixed());
    }

    @Test
    void 관측을_하나라도_못_얻으면_INCONCLUSIVE() {
        Map<Version, CustomObservation> obs = all("t", "[]");
        obs.put(Version.B, CustomObservation.failed(ObservationStatus.BUILD_FAILED));
        Verdict v = judge("{'id':'U','title':'t','type':'unique','table':'t','by':['id']}", obs);
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("B:BUILD_FAILED"), v.reasons());
    }

    @Test
    void 승인된_규칙이_하나도_없으면_PASS가_아니다() {
        Verdict v = CustomJudge.judge(input(), List.of(), all("t", "[]")).verdict();
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("NO_APPROVED_RULES"), v.reasons());
    }

    @Test
    void whenFeature가_병합본에서_꺼져_있으면_규칙을_검사하지_못했다고_남긴다() {
        String rule = "{'id':'U','title':'t','type':'unique','table':'t','by':['id'],'whenFeature':'POINT'}";
        Verdict v = judge(rule, all("t", "[{'id':'1'},{'id':'1'}]"));
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("RULE_NOT_EVALUATED:U"), v.reasons());
    }

    @Test
    void 병합본에서도_실행되지_않은_단계가_있으면_보류한다() {
        Map<Version, CustomObservation> obs = all("t", "[]");
        obs.put(Version.MERGED, new CustomObservation(ObservationStatus.OK, List.of(), Map.of("쿠폰", "SKIPPED"), Map.of("t", List.of())));
        Verdict v = judge("{'id':'U','title':'t','type':'unique','table':'t','by':['id']}", obs);
        assertEquals(List.of("STEP_NOT_RUN:쿠폰"), v.reasons());
    }

    // ---------- 규칙·연결 파일 검사 ----------

    @Test
    void 잘못된_규칙은_이유와_함께_거절한다() {
        assertErr("{'id':'bad id','title':'t','type':'unique','table':'t','by':['x']}", "id");
        assertErr("{'id':'A','title':'t','type':'script','table':'t'}", "type");
        assertErr("{'id':'A','title':'t','type':'unique','table':'t'}", "by");
        assertErr("{'id':'A','title':'t','type':'each','table':'t','subject':['id'],'field':'x','op':'=~','right':1}", "op");
        assertErr("{'id':'A','title':'t','type':'unique','table':'t','by':['x'],'expected':42}", "expected");
    }

    @Test
    void 규칙은_연결_파일에_있는_표만_볼_수_있다() {
        Adapter a = Adapter.parse(ADAPTER).value();
        Rule r = rule("{'id':'A','title':'t','type':'unique','table':'nope','by':['x']}");
        assertTrue(r.against(a).get(0).contains("orders"), r.against(a).toString());
        assertEquals(List.of(), rule("{'id':'A','title':'t','type':'unique','table':'orders','by':['id']}").against(a));
    }

    @Test
    void 사람이_읽을_수_있는_문장으로_바꾼다() {
        assertEquals("orders의 각 행에서 payable은(는) 0 이상이어야 한다",
                rule("{'id':'A','title':'t','type':'each','table':'orders','subject':['id'],'field':'payable','op':'>=','right':0}").readable());
    }

    @Test
    void 연결_파일은_외부_주소와_상위_경로와_이상한_프로필을_거절한다() {
        assertTrue(Adapter.parse(ADAPTER).ok(), Adapter.parse(ADAPTER).errors().toString());
        for (String[] bad : new String[][] {{"\"/mg/features\"", "\"http://evil/x\""}, {"\"/mg/reset\"", "\"//evil\""},
                {"\"schemaVersion\":1", "\"schemaVersion\":1,\"profile\":\"a;rm\""},
                {"\"schemaVersion\":1", "\"schemaVersion\":1,\"artifact\":\"../x.jar\""},
                {"\"schemaVersion\":1", "\"schemaVersion\":1,\"typo\":1"},
                {"\"$coupon\"", "\"$cupon.\""}}) {
            assertFalse(Adapter.parse(ADAPTER.replace(bad[0], bad[1])).ok(), bad[1]);
        }
    }

    @Test
    void 단계를_실제_요청으로_펼친다() {
        Adapter a = Adapter.parse(ADAPTER).value();
        ParseResult<List<Adapter.Call>> r = a.calls(input().value().values());
        assertTrue(r.ok(), r.errors().toString());
        assertEquals("{\"id\":\"O1\",\"price\":100}", JSON.writeValueAsString(r.value().get(0).body()));
        assertEquals("/orders/O1/coupon", r.value().get(1).path());
        assertEquals("COUPON", r.value().get(1).feature());
        ParseResult<List<Adapter.Call>> missing = a.calls(JSON.readTree("{\"orders\":[]}"));
        assertFalse(missing.ok());
    }

    // ---------- 정상적인 거절로 확인한 기록(refusalExpected) ----------

    static final String SEEN = "{'id':'OK','title':'재고는 하나뿐','type':'refusalExpected','step':'쿠폰','seen':{'case':'c','setup':'0123456789abcdef',"
            + "'a':'fa','b':'fb','responses':{'BASE':'SKIPPED','A':'201','B':'200','MERGED':'201,409'},"
            + "'commits':{'A':'1111111111111111111111111111111111111111','B':'2222222222222222222222222222222222222222'}}}";

    @Test
    void 정상으로_확인한_기록만_있으면_승인된_규칙이_없는_것과_같다() {
        ParseResult<CustomCase> in = CustomCase.parse("{\"caseId\":\"c\",\"domain\":\"custom\",\"values\":{}}");
        Verdict v = CustomJudge.judge(in, List.of(rule(SEEN)), Map.of()).verdict();
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals(List.of("NO_APPROVED_RULES"), v.reasons());
    }

    @Test
    void 확인한_기록은_상황을_모두_적어야_하고_404와_5xx는_정상이라고_적을_수_없다() {
        for (String merged : List.of("404", "500", "201", "409,404", "SKIPPED")) {
            assertErr(SEEN.replace("201,409", merged), "seen.responses.MERGED: 404를 뺀 4xx 거절이 있어야 한다");
        }
        assertErr(SEEN.replace("'a':'fa',", ""), "seen: case(입력의 caseId), a, b(두 브랜치)가 필요하다");
        assertErr(SEEN.replace("0123456789abcdef", "?"), "seen.setup: 점검 결과가 알려 준 16자리 값");
        assertErr(SEEN.replace("'A':'1111", "'A':'main1"), "seen.commits.A: 확인할 때 그 브랜치의 커밋 ID");
        assertErr(SEEN.replace("재고는 하나뿐", ""), "title: 200자 이하 설명이 필요하다");
        assertTrue(rule(SEEN).readable().contains("합친 결과 201,409. 입력, 연결 파일, 브랜치 이름, 응답 가운데 하나라도 달라지면 다시 알린다"), rule(SEEN).readable());
    }

    @Test
    void 합치는_순서만_바뀐_것은_같은_상황이다() {
        Rule.Seen s = rule(SEEN).seen();
        assertTrue(s.same(rule(SEEN.replace("'a':'fa','b':'fb'", "'a':'fb','b':'fa'").replace("'A':'201','B':'200'", "'A':'200','B':'201'")).seen()));
        assertFalse(s.same(rule(SEEN.replace("'a':'fa','b':'fb'", "'a':'fb','b':'fa'")).seen()));
        assertFalse(s.same(rule(SEEN.replace("201,409", "409,409")).seen()));
    }

    @Test
    void 새_커밋이_들어와도_같은_상황이지만_어느_브랜치인지_알려_준다() {
        Rule.Seen s = rule(SEEN).seen();
        assertEquals(List.of(), s.changedSince(s, (then, now) -> false));
        Rule.Seen moved = rule(SEEN.replace("'B':'2222", "'B':'3333")).seen();
        assertTrue(s.same(moved));
        assertEquals(List.of("fb"), s.changedSince(moved, (then, now) -> false));
        assertEquals(List.of(), s.changedSince(moved, (then, now) -> then.startsWith("2222") && now.startsWith("3333")), "코드가 같으면 적지 않는다");
        Rule.Seen swapped = rule(SEEN.replace("'a':'fa','b':'fb'", "'a':'fb','b':'fa'").replace("'A':'201','B':'200'", "'A':'200','B':'201'")
                .replace("'A':'1111", "'A':'x").replace("'B':'2222", "'B':'1111").replace("'A':'x", "'A':'2222")
                .replaceAll("'A':'2222(1+)'", "'A':'" + "2".repeat(40) + "'").replaceAll("'B':'1111(2+)'", "'B':'" + "1".repeat(40) + "'")).seen();
        assertEquals(List.of(), s.changedSince(swapped, (then, now) -> false));
    }

    // ---------- 요청이 성공해야 함(succeeds) ----------

    static final String READ = "{'id':'READ','title':'t','type':'succeeds','step':'조회'}";

    /** statuses가 비어 있으면 그 버전에 없는 기능이라 보내지 않은 것이다. */
    static CustomObservation answered(Integer... statuses) {
        List<Integer> list = List.of(statuses);
        String joined = list.isEmpty() ? "SKIPPED" : String.join(",", list.stream().map(String::valueOf).distinct().toList());
        return new CustomObservation(ObservationStatus.OK, List.of("COUPON"), Map.of("조회", joined), Map.of("t", List.of()),
                list.isEmpty() ? Map.of() : Map.of("조회", list));
    }

    static Map<Version, CustomObservation> four(CustomObservation base, CustomObservation a, CustomObservation b, CustomObservation merged) {
        return new EnumMap<>(Map.of(Version.BASE, base, Version.A, a, Version.B, b, Version.MERGED, merged));
    }

    @Test
    void 한_브랜치에서_성공하던_요청이_병합본에서만_거절되면_MERGE_ONLY() {
        // BASE와 A에는 아직 없는 요청이다. 양쪽에서 성공해야만 잡는다면 놓친다.
        Map<Version, CustomObservation> obs = four(answered(), answered(), answered(200), answered(403));
        obs.put(Version.FIXED, answered(200));
        Verdict v = judge(READ, obs);
        assertEquals(Outcome.VIOLATION, v.outcome());
        Finding f = v.findings().get(0);
        assertEquals("READ/조회", f.key().toString());
        assertEquals(Classification.MERGE_ONLY, f.classification());
        assertEquals(Boolean.TRUE, f.resolvedInFixed());
        assertEquals("응답 403", f.evidence().get(Version.MERGED).actual());
        assertEquals(Outcome.PASS, judge(READ, four(answered(), answered(), answered(200), answered(204))).outcome());
    }

    @Test
    void 브랜치나_BASE에서_이미_거절되면_병합_탓으로_돌리지_않는다() {
        assertEquals(Classification.BRANCH_FAILURE,
                judge(READ, four(answered(200), answered(403), answered(200), answered(403))).findings().get(0).classification());
        assertEquals(Classification.PRE_EXISTING,
                judge(READ, four(answered(403), answered(403), answered(403), answered(403))).findings().get(0).classification());
    }

    @Test
    void 반복_요청은_몇_번째가_거절됐는지_따로_본다() {
        // 첫 요청은 전부터 거절됐고 둘째만 병합본에서 거절됐다. 한데 묶으면 둘째가 "전부터 있던 문제"에 가려진다.
        Verdict v = judge(READ, four(answered(409, 200), answered(409, 200), answered(409, 200), answered(409, 409)));
        assertEquals(List.of("READ/조회 #1:PRE_EXISTING", "READ/조회 #2:MERGE_ONLY"),
                v.findings().stream().map(f -> f.key() + ":" + f.classification()).toList());
    }

    @Test
    void 병합본에서_보내지_못했거나_실행이_끝나지_않으면_통과가_아니다() {
        Verdict skipped = judge(READ, four(answered(200), answered(200), answered(200), answered()));
        assertEquals(Outcome.INCONCLUSIVE, skipped.outcome());
        assertEquals(List.of("STEP_NOT_RUN:조회"), skipped.reasons());
        CustomObservation never = new CustomObservation(ObservationStatus.OK, List.of("COUPON"), Map.of(), Map.of("t", List.of()));
        assertEquals(List.of("RULE_NOT_EVALUATED:READ"), judge(READ, four(never, never, never, never)).reasons());
        Verdict failed = judge(READ, four(answered(200), answered(200), answered(200),
                CustomObservation.failed(ObservationStatus.ENVIRONMENT_ERROR)));
        assertEquals(Outcome.INCONCLUSIVE, failed.outcome());
        CustomObservation noRecord = new CustomObservation(ObservationStatus.OK, List.of("COUPON"), Map.of("조회", "403"), Map.of());
        Verdict missing = judge(READ, four(answered(200), answered(200), answered(200), noRecord));
        assertEquals(Outcome.INCONCLUSIVE, missing.outcome());
        assertTrue(missing.reasons().get(0).startsWith("MERGED:OBSERVATION_INVALID"), missing.reasons().toString());
    }

    @Test
    void 설명되지_않은_거절은_통과를_막지만_찾은_위반을_가리지_않는다() {
        List<Rule> rules = List.of(rule("{'id':'POS','title':'t','type':'each','table':'t','subject':['id'],'field':'pay','op':'>=','right':0}"));
        CustomObservation good = new CustomObservation(ObservationStatus.OK, List.of(), Map.of(), Map.of("t", List.of(json("{'id':'O1','pay':0}"))));
        CustomObservation bad = new CustomObservation(ObservationStatus.OK, List.of(), Map.of(), Map.of("t", List.of(json("{'id':'O1','pay':-1}"))));
        Map<Version, List<String>> refused = Map.of(Version.MERGED, List.of("요청 \"확정\" 응답 409"));
        Verdict held = CustomJudge.judge(CustomCase.parse(INPUT), rules, four(good, good, good, good), refused).verdict();
        assertEquals(Outcome.INCONCLUSIVE, held.outcome());
        assertEquals(List.of("MERGED:REFUSED_AFTER_MERGE(요청 \"확정\" 응답 409)"), held.reasons());
        Verdict found = CustomJudge.judge(CustomCase.parse(INPUT), rules, four(good, good, good, bad), refused).verdict();
        assertEquals(Outcome.VIOLATION, found.outcome());
        assertEquals(List.of(), found.reasons());
        assertEquals(Outcome.PASS, CustomJudge.judge(CustomCase.parse(INPUT), rules, four(good, good, good, good)).verdict().outcome());
    }

    @Test
    void succeeds는_표가_아니라_연결_파일의_요청_이름을_받는다() {
        assertErr("{'id':'READ','title':'t','type':'succeeds'}", "step: 필수 필드 누락");
        assertErr("{'id':'READ','title':'t','type':'succeeds','step':'조회','table':'t'}", "table: 이 종류의 규칙에 없는 필드");
        assertErr("{'id':'U','title':'t','type':'unique','by':['id']}", "table: 필수 필드 누락");
        Adapter a = Adapter.parse(ADAPTER).value();
        assertTrue(rule(READ).against(a).get(0).contains("[주문, 쿠폰]"), rule(READ).against(a).toString());
        Rule ok = rule("{'id':'READ','title':'t','type':'succeeds','step':'쿠폰'}");
        assertEquals(List.of(), ok.against(a));
        assertTrue(ok.readable().contains("쿠폰") && ok.readable().contains("2xx"), ok.readable());
    }

    // ---------- 도우미 ----------

    static JsonNode json(String s) {
        return JSON.readTree(s.replace('\'', '"'));
    }

    static Rule rule(String s) {
        ParseResult<Rule> r = Rule.parse(json(s));
        assertTrue(r.ok(), r.errors().toString());
        return r.value();
    }

    static void assertErr(String s, String word) {
        ParseResult<Rule> r = Rule.parse(json(s));
        assertFalse(r.ok());
        assertTrue(r.errors().toString().contains(word), r.errors().toString());
    }

    static ParseResult<CustomCase> input() {
        return CustomCase.parse(INPUT);
    }

    static List<JsonNode> rows(String s) {
        List<JsonNode> out = new ArrayList<>();
        json(s).forEach(out::add);
        return out;
    }

    static CustomObservation ok(List<String> features, String table, String rows) {
        return new CustomObservation(ObservationStatus.OK, features, Map.of(), Map.of(table, rows(rows)));
    }

    static Map<Version, CustomObservation> all(String table, String rows) {
        Map<Version, CustomObservation> m = new EnumMap<>(Version.class);
        for (Version v : Version.REQUIRED) {
            m.put(v, ok(List.of("COUPON"), table, rows));
        }
        return m;
    }

    static Verdict judge(String rule, Map<Version, CustomObservation> obs) {
        return CustomJudge.judge(input(), List.of(rule(rule)), new HashMap<>(obs)).verdict();
    }

    static List<String> keys(String rule, String rows) {
        Verdict v = judge(rule, all("t", rows));
        assertTrue(v.reasons().isEmpty(), v.reasons().toString());
        return v.findings().stream().map(f -> f.key().toString()).toList();
    }
}
