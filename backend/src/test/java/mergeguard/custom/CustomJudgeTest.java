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

    // ---------- 행 조건(where) ----------

    @Test
    void where가_있으면_조건이_모두_맞는_행만_본다() {
        String rows = "[{'id':'O1','status':'PAID','pay':-1,'qty':1},{'id':'O2','status':'CANCELLED','pay':-5,'qty':1},{'id':'O3','status':'PAID','pay':3,'qty':0}]";
        String each = "{'id':'POS','title':'t','type':'each','table':'t','subject':['id'],'field':'pay','op':'>=','right':0,%s}";
        assertEquals(List.of("POS/O1", "POS/O2"), keys(each.replace(",%s", ""), rows));
        assertEquals(List.of("POS/O1"), keys(each.formatted("'where':[{'field':'status','op':'==','value':'PAID'}]"), rows));
        // 조건이 여럿이면 모두 맞아야 한다
        assertEquals(List.of(), keys(each.formatted("'where':[{'field':'status','op':'==','value':'PAID'},{'field':'qty','op':'<','value':1}]"), rows));
        assertEquals(List.of("POS/O2"), keys(each.formatted("'where':[{'field':'status','op':'!=','value':'PAID'}]"), rows));
    }

    @Test
    void where는_표를_보는_다른_종류에도_똑같이_먹는다() {
        String w = ",'where':[{'field':'active','op':'==','value':true}]}";
        String rows = "[{'id':'a','k':'K1','v':60,'s':0,'e':10,'active':true},{'id':'b','k':'K1','v':60,'s':5,'e':15,'active':false},{'id':'c','k':'K1','v':30,'s':10,'e':20,'active':true}]";
        assertEquals(List.of("U/K1"), keys("{'id':'U','title':'t','type':'unique','table':'t','by':['k']}", "[{'k':'K1','active':true},{'k':'K1','active':false}]"));
        assertEquals(List.of(), keys("{'id':'U','title':'t','type':'unique','table':'t','by':['k']" + w, "[{'k':'K1','active':true},{'k':'K1','active':false}]"));
        String group = "{'id':'G','title':'t','type':'group','table':'t','by':['k'],'aggregate':'sum','field':'v','op':'<=','right':100";
        assertEquals(List.of("G/K1"), keys(group + "}", rows));
        assertEquals(List.of(), keys(group + w, rows));
        String overlap = "{'id':'OV','title':'t','type':'noOverlap','table':'t','by':['k'],'subject':['id'],'start':'s','end':'e'";
        assertEquals(List.of("OV/a+b", "OV/b+c"), keys(overlap + "}", rows));
        assertEquals(List.of(), keys(overlap + w, rows));
        String per = "{'id':'P','title':'t','type':'perInput','table':'t','values':'$orders','itemField':'id','field':'id','op':'==','right':1";
        assertEquals(List.of(), keys(per + "}", "[{'id':'O1','active':false}]"));
        assertEquals(List.of("P/O1"), keys(per + w, "[{'id':'O1','active':false}]"));
    }

    @Test
    void where의_값은_입력값이나_빈_값일_수_있다() {
        String rows = "[{'id':'O1','n':1,'cancelledAt':null},{'id':'O2','n':2,'cancelledAt':'2026-01-01'}]";
        String rule = "{'id':'R','title':'t','type':'each','table':'t','subject':['id'],'field':'n','op':'<','right':0,'where':[%s]}";
        assertEquals(List.of("R/O1"), keys(rule.formatted("{'field':'n','op':'<=','value':'$limit'}"), rows));
        assertEquals(List.of("R/O1"), keys(rule.formatted("{'field':'cancelledAt','op':'==','value':null}"), rows));
        assertEquals(List.of("R/O2"), keys(rule.formatted("{'field':'cancelledAt','op':'!=','value':null}"), rows));
        // 비어 있는 값은 다른 값과 같지 않다
        assertEquals(List.of("R/O2"), keys(rule.formatted("{'field':'cancelledAt','op':'==','value':'2026-01-01'}"), rows));
        assertEquals(List.of("R/O1"), keys(rule.formatted("{'field':'cancelledAt','op':'!=','value':'2026-01-01'}"), rows));
    }

    @Test
    void where는_같은_행의_두_필드를_견줄_수_있다() {
        String rows = "[{'id':'O1','n':-1,'paid':5,'total':5,'a':null,'b':null},{'id':'O2','n':-1,'paid':3,'total':5,'a':null,'b':'x'},{'id':'O3','n':-1,'paid':7,'total':5,'a':'x','b':'x'}]";
        String rule = "{'id':'R','title':'t','type':'each','table':'t','subject':['id'],'field':'n','op':'>=','right':0,'where':[%s]}";
        assertEquals(List.of("R/O1"), keys(rule.formatted("{'field':'paid','op':'==','value':{'field':'total'}}"), rows));
        assertEquals(List.of("R/O2"), keys(rule.formatted("{'field':'paid','op':'<','value':{'field':'total'}}"), rows));
        assertEquals(List.of("R/O1", "R/O3"), keys(rule.formatted("{'field':'paid','op':'>=','value':{'field':'total'}}"), rows));
        // 비어 있는 값: 둘 다 비었을 때만 같다
        assertEquals(List.of("R/O1", "R/O3"), keys(rule.formatted("{'field':'a','op':'==','value':{'field':'b'}}"), rows));
        assertEquals(List.of("R/O2"), keys(rule.formatted("{'field':'a','op':'!=','value':{'field':'b'}}"), rows));
        // 견줄 필드가 없으면 보류
        Verdict v = judge(rule.formatted("{'field':'paid','op':'==','value':{'field':'sum'}}"), all("t", "[{'id':'O1','n':1,'paid':1}]"));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: where의 sum 필드가 없음. 있는 필드: id, n, paid)", v.reasons().get(0));
        assertEquals("t에서 paid < 같은 행의 total 행만 본다. t의 각 행에서 n은(는) 0 이상이어야 한다",
                rule(rule.formatted("{'field':'paid','op':'<','value':{'field':'total'}}")).readable());
        assertErr(rule.formatted("{'field':'paid','op':'<','value':{'field':'bad name'}}"), "where");
        assertErr(rule.formatted("{'field':'paid','op':'<','value':{'field':'total','x':1}}"), "where");
    }

    @Test
    void compare는_최댓값과_최솟값도_견준다() {
        // 대상별 가장 큰 입찰가는 그 상품의 현재가와 같아야 한다
        String max = "{'id':'TOP','title':'t','type':'compare','table':'items','by':['productId'],'aggregate':'max','field':'qty',"
                + "'op':'==','other':{'table':'products','by':['id'],'aggregate':'min','field':'stock'}}";
        String products = "[{'id':'P1','stock':7},{'id':'P1','stock':9},{'id':'P2','stock':-4}]";
        assertEquals(List.of(), keys2(max, "[{'productId':'P1','qty':3},{'productId':'P1','qty':7},{'productId':'P2','qty':-4},{'productId':'P2','qty':-9}]", products));
        assertEquals(List.of("TOP/P1"), keys2(max, "[{'productId':'P1','qty':3},{'productId':'P1','qty':8},{'productId':'P2','qty':-4}]", products));
        Verdict v = judge(max, two("[{'productId':'P1','qty':8},{'productId':'P2','qty':-4}]", products));
        assertEquals("items.qty 최댓값 == products.stock 최솟값 (7)", v.findings().get(0).evidence().get(Version.MERGED).expected());
        assertEquals("items.qty 최댓값 = 8", v.findings().get(0).evidence().get(Version.MERGED).actual());
        assertEquals("(productId)이(가) 같은 대상마다 items의 qty 최댓값은(는) products의 stock 최솟값과(와) 같아야 한다. 한쪽 표에 없는 대상은 0으로 본다",
                rule(max).readable());
        // 최솟값을 숫자와: 표 전체에서 가장 작은 값이 0 이상
        String min = "{'id':'LOW','title':'t','type':'compare','table':'items','aggregate':'min','field':'qty','op':'>=','right':0}";
        assertEquals(List.of("LOW/전체"), keys2(min, "[{'qty':3},{'qty':-1}]", "[]"));
        assertEquals(List.of(), keys2(min, "[{'qty':3},{'qty':0}]", "[]"));
        assertErr(max.replace("'aggregate':'max','field':'qty'", "'aggregate':'max'"), "field");
        assertErr(max.replace("'aggregate':'min','field':'stock'", "'aggregate':'avg','field':'stock'"), "other.aggregate");
        // group은 전과 같이 count와 sum만 받는다
        assertErr("{'id':'G','title':'t','type':'group','table':'t','by':['k'],'aggregate':'max','field':'v','op':'<=','right':1}", "aggregate");
    }

    @Test
    void where의_필드가_없으면_행을_빼지_않고_판정을_보류한다() {
        String rule = "{'id':'R','title':'t','type':'each','table':'t','subject':['id'],'field':'n','op':'>=','right':0,'where':[{'field':'state','op':'==','value':'PAID'}]}";
        Verdict v = judge(rule, all("t", "[{'id':'O1','n':-1,'status':'PAID'}]"));
        assertEquals(Outcome.INCONCLUSIVE, v.outcome());
        assertEquals("BASE:OBSERVATION_INVALID(규칙 R, 표 t: where의 state 필드가 없음. 있는 필드: id, n, status)", v.reasons().get(0));
        // 글자와 숫자를 크기로 견줄 수는 없다
        String order = rule.replace("'state','op':'=='", "'status','op':'>'");
        assertTrue(judge(order, all("t", "[{'id':'O1','n':1,'status':'PAID'}]")).reasons().get(0).contains("비교할 수 없음"));
    }

    @Test
    void where가_있어도_합친_결과에서만_생긴_위반을_가린다() {
        String rule = "{'id':'PAID_POS','title':'t','type':'each','table':'t','subject':['id'],'field':'pay','op':'>=','right':0,'where':[{'field':'status','op':'==','value':'PAID'}]}";
        Map<Version, CustomObservation> obs = all("t", "[{'id':'O1','status':'CANCELLED','pay':-30},{'id':'O2','status':'PAID','pay':10}]");
        assertEquals(Outcome.PASS, judge(rule, obs).outcome());
        obs.put(Version.MERGED, ok(List.of("COUPON"), "t", "[{'id':'O1','status':'CANCELLED','pay':-30},{'id':'O2','status':'PAID','pay':-20}]"));
        Verdict v = judge(rule, obs);
        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals(Classification.MERGE_ONLY, v.findings().get(0).classification());
        assertEquals("PAID_POS/O2", v.findings().get(0).key().toString());
    }

    // ---------- 두 표 비교(compare) ----------

    static final String STOCK = "{'id':'STOCK','title':'t','type':'compare','table':'items','by':['productId'],'aggregate':'sum','field':'qty',"
            + "'op':'<=','other':{'table':'products','by':['id'],'aggregate':'sum','field':'stock'}}";

    @Test
    void compare는_한_표의_대상별_합계를_다른_표의_같은_대상과_견준다() {
        String products = "[{'id':'P1','stock':5},{'id':'P2','stock':1}]";
        assertEquals(List.of(), keys2(STOCK, "[{'productId':'P1','qty':2},{'productId':'P1','qty':3},{'productId':'P2','qty':1}]", products));
        assertEquals(List.of("STOCK/P1"), keys2(STOCK, "[{'productId':'P1','qty':2},{'productId':'P1','qty':4},{'productId':'P2','qty':1}]", products));
        Verdict v = judge(STOCK, two("[{'productId':'P1','qty':6}]", products));
        assertEquals("items.qty 합계 <= products.stock 합계 (5)", v.findings().get(0).evidence().get(Version.MERGED).expected());
        assertEquals("items.qty 합계 = 6", v.findings().get(0).evidence().get(Version.MERGED).actual());
    }

    @Test
    void compare는_한쪽에만_있는_대상을_0으로_본다() {
        // 주문이 없는 상품: 0 <= 재고. 상품 표에 없는 대상의 주문: 수량 <= 0이 아니므로 위반
        assertEquals(List.of(), keys2(STOCK, "[]", "[{'id':'P1','stock':5}]"));
        assertEquals(List.of("STOCK/P9"), keys2(STOCK, "[{'productId':'P9','qty':1}]", "[{'id':'P1','stock':5}]"));
    }

    @Test
    void compare는_더할_값과_행_조건을_받는다() {
        String rule = "{'id':'KEEP','title':'t','type':'compare','table':'items','by':['productId'],'aggregate':'sum','field':'qty',"
                + "'where':[{'field':'status','op':'!=','value':'CANCELLED'}],'plus':{'table':'products','by':['id'],'aggregate':'sum','field':'stock'},"
                + "'op':'==','other':{'table':'products','by':['id'],'aggregate':'sum','field':'received'}}";
        String products = "[{'id':'P1','stock':4,'received':10},{'id':'P2','stock':7,'received':7}]";
        assertEquals(List.of(), keys2(rule, "[{'productId':'P1','qty':6,'status':'PAID'},{'productId':'P1','qty':3,'status':'CANCELLED'}]", products));
        assertEquals(List.of("KEEP/P1"), keys2(rule, "[{'productId':'P1','qty':6,'status':'PAID'},{'productId':'P1','qty':3,'status':'PAID'}]", products));
        // other에도 조건을 붙일 수 있고 행 수끼리도 견준다
        String count = "{'id':'SEATS','title':'t','type':'compare','table':'items','by':['productId'],'aggregate':'count','op':'==',"
                + "'other':{'table':'products','by':['id'],'aggregate':'count','where':[{'field':'stock','op':'>','value':5}]}}";
        assertEquals(List.of("SEATS/P1"), keys2(count, "[{'productId':'P2','qty':1,'status':'PAID'}]", "[{'id':'P1','stock':6},{'id':'P2','stock':7}]"));
    }

    @Test
    void compare는_숫자로_적힌_대상을_모양이_달라도_같은_대상으로_본다() {
        // 한 표는 1, 다른 표는 1.0이나 글자 "1"
        assertEquals(List.of(), keys2(STOCK, "[{'productId':1,'qty':2}]", "[{'id':1.0,'stock':5}]"));
        assertEquals(List.of(), keys2(STOCK, "[{'productId':1.50,'qty':2}]", "[{'id':1.5,'stock':5}]"));
        assertEquals(List.of(), keys2(STOCK, "[{'productId':1,'qty':2}]", "[{'id':'1','stock':5}]"));
        assertEquals(List.of("STOCK/1"), keys2(STOCK, "[{'productId':1,'qty':6}]", "[{'id':1.0,'stock':5}]"));
        assertEquals(List.of("STOCK/100"), keys2(STOCK, "[{'productId':100,'qty':6}]", "[{'id':100.0,'stock':5}]"));
    }

    @Test
    void compare의_잘못_적기_쉬운_곳은_무엇을_고칠지_알려_준다() {
        String right = "{'id':'N','title':'t','type':'compare','table':'items','aggregate':'count','op':'<=','right':%s}";
        assertTrue(Rule.parse(json(right.formatted("'$limit'"))).ok());
        assertErr(right.formatted("'abc'"), "숫자나");
        // 비운 by는 한 가지 안내만
        ParseResult<Rule> other = Rule.parse(json(STOCK.replace("'by':['id'],", "'by':[],")));
        assertEquals(List.of("other.by: 표 전체를 견줄 때는 by를 비워 두지 말고 양쪽 모두 아예 뺀다"), other.errors());
        ParseResult<Rule> main = Rule.parse(json("{'id':'N','title':'t','type':'compare','table':'items','by':[],'aggregate':'count','op':'<=','right':1}"));
        assertEquals(List.of("by: 표 전체를 견줄 때는 by를 비워 두지 말고 아예 뺀다"), main.errors());
    }

    @Test
    void 숫자나_입력값과_견주는_compare는_왼쪽에_나온_대상만_본다() {
        // "상품마다 주문 1건 이상"을 right로 적으면 주문이 없는 상품은 대상에 없어 잡지 못한다. other로 상품 표와 견줘야 한다
        String right = "{'id':'HAS','title':'t','type':'compare','table':'items','by':['productId'],'aggregate':'count','op':'>=','right':1}";
        assertEquals(List.of(), keys2(right, "[{'productId':'P1','qty':1}]", "[{'id':'P1','stock':1},{'id':'P2','stock':1}]"));
        String other = "{'id':'HAS','title':'t','type':'compare','table':'items','by':['productId'],'aggregate':'count','op':'>=',"
                + "'other':{'table':'products','by':['id'],'aggregate':'count'}}";
        assertEquals(List.of("HAS/P2"), keys2(other, "[{'productId':'P1','qty':1}]", "[{'id':'P1','stock':1},{'id':'P2','stock':1}]"));
    }

    @Test
    void compare에_by가_없으면_표_전체를_견준다() {
        String rule = "{'id':'TOTAL','title':'t','type':'compare','table':'items','aggregate':'sum','field':'qty','op':'==',"
                + "'other':{'table':'products','aggregate':'sum','field':'stock'}}";
        assertEquals(List.of(), keys2(rule, "[{'qty':2},{'qty':3}]", "[{'stock':5}]"));
        assertEquals(List.of("TOTAL/전체"), keys2(rule, "[{'qty':2}]", "[{'stock':5}]"));
        assertEquals(List.of("TOTAL/전체"), keys2(rule, "[]", "[{'stock':5}]"));
        assertEquals(List.of(), keys2(rule, "[]", "[]"));
    }

    @Test
    void compare는_두_표를_더한_값을_입력값이나_숫자와도_견준다() {
        // 취소하지 않은 주문 수량 + 남은 재고 == 입고 수량(입력의 limit = 1)
        String rule = "{'id':'KEEP','title':'t','type':'compare','table':'items','by':['productId'],'aggregate':'sum','field':'qty',"
                + "'where':[{'field':'status','op':'!=','value':'CANCELLED'}],'plus':{'table':'products','by':['id'],'aggregate':'sum','field':'stock'},"
                + "'op':'==','right':'$limit'}";
        assertEquals(List.of(), keys2(rule, "[{'productId':'P1','qty':1,'status':'PAID'},{'productId':'P1','qty':1,'status':'CANCELLED'}]", "[{'id':'P1','stock':0}]"));
        assertEquals(List.of("KEEP/P1"), keys2(rule, "[{'productId':'P1','qty':1,'status':'PAID'}]", "[{'id':'P1','stock':1}]"));
        Verdict v = judge(rule, two("[{'productId':'P1','qty':1,'status':'PAID'}]", "[{'id':'P1','stock':1}]"));
        assertEquals("items.qty 합계 + products.stock 합계 == 1", v.findings().get(0).evidence().get(Version.MERGED).expected());
        assertEquals("items.qty 합계 + products.stock 합계 = 2", v.findings().get(0).evidence().get(Version.MERGED).actual());
        assertEquals("(productId)이(가) 같은 대상마다 items의 qty 합계에 products의 stock 합계을(를) 더한 값은(는) 입력 $limit과(와) 같아야 한다. 한쪽 표에 없는 대상은 0으로 본다",
                rule(rule.replace(",'where':[{'field':'status','op':'!=','value':'CANCELLED'}]", "")).readable());
        // 표 전체의 행 수를 숫자와
        String whole = "{'id':'N','title':'t','type':'compare','table':'items','aggregate':'count','op':'<=','right':1}";
        assertEquals(List.of("N/전체"), keys2(whole, "[{'qty':1},{'qty':1}]", "[]"));
        assertEquals(List.of(), keys2(whole, "[]", "[]"));
    }

    @Test
    void compare가_보는_표나_필드가_없으면_판정을_보류한다() {
        Verdict v = judge(STOCK, all("items", "[{'productId':'P1','qty':1}]"));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 STOCK: 관측한 표에 products 없음. 있는 표: items)", v.reasons().get(0));
        v = judge(STOCK, two("[{'productId':'P1','qty':1}]", "[{'id':'P1','left':1}]"));
        assertEquals("BASE:OBSERVATION_INVALID(규칙 STOCK, 표 products: stock 필드가 없음. 있는 필드: id, left)", v.reasons().get(0));
        v = judge(STOCK, two("[{'productId':'P1','qty':'많이'}]", "[{'id':'P1','stock':1}]"));
        assertTrue(v.reasons().get(0).startsWith("BASE:OBSERVATION_INVALID(규칙 STOCK, 표 items: qty 값이 숫자가 아님"), v.reasons().toString());
    }

    @Test
    void compare로_합친_결과에서만_어긋난_두_표를_찾는다() {
        Map<Version, CustomObservation> obs = two("[{'productId':'P1','qty':5}]", "[{'id':'P1','stock':5}]");
        assertEquals(Outcome.PASS, judge(STOCK, obs).outcome());
        obs.put(Version.MERGED, new CustomObservation(ObservationStatus.OK, List.of("COUPON"), Map.of(),
                Map.of("items", rows("[{'productId':'P1','qty':5},{'productId':'P1','qty':1}]"), "products", rows("[{'id':'P1','stock':5}]"))));
        Verdict v = judge(STOCK, obs);
        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals(Classification.MERGE_ONLY, v.findings().get(0).classification());
    }

    @Test
    void 잘못된_where와_compare는_이유와_함께_거절한다() {
        String each = "{'id':'A','title':'t','type':'each','table':'t','subject':['id'],'field':'x','op':'>=','right':0,'where':%s}";
        assertErr(each.formatted("[]"), "where");
        assertErr(each.formatted("{'field':'s','op':'==','value':1}"), "where");
        assertErr(each.formatted("[{'field':'s','op':'~','value':1}]"), "where");
        assertErr(each.formatted("[{'field':'s','op':'==','value':[1]}]"), "where");
        assertErr(each.formatted("[{'field':'s','op':'==','value':1,'expr':'x'}]"), "where");
        assertErr(each.formatted("[{'field':'s','op':'<','value':null}]"), "null");
        assertErr(each.formatted("[{'field':'s','op':'==','value':'$not a ref'}]"), "where");
        assertErr("{'id':'A','title':'t','type':'succeeds','step':'주문','where':[{'field':'s','op':'==','value':1}]}", "where");
        assertErr(STOCK.replace(",'other':{'table':'products','by':['id'],'aggregate':'sum','field':'stock'}", ""), "other");
        assertErr(STOCK.replace("'by':['id'],", "'by':['id','x'],"), "other.by");
        assertErr(STOCK.replace("'by':['id'],", ""), "other.by");
        assertErr(STOCK.replace(",'field':'stock'", ""), "other.field");
        assertErr(STOCK.replace("'field':'stock'", "'field':'stock','right':3"), "other.right");
        assertErr(STOCK.replace("'op':'<='", "'op':'<=','right':3"), "하나만");
        assertErr(STOCK.replace(",'other':{'table':'products','by':['id'],'aggregate':'sum','field':'stock'}", ",'right':{'field':'x'}"), "right");
        assertErr(STOCK.replace("'op':'<='", "'op':'<=','plus':{'table':'products'}"), "plus.aggregate");
        assertErr("{'id':'A','title':'t','type':'unique','table':'t','by':['x'],'other':{'table':'u','by':['x'],'aggregate':'count'}}", "other");
    }

    @Test
    void compare는_연결_파일에_있는_표만_볼_수_있다() {
        Adapter a = Adapter.parse(ADAPTER).value();
        Rule r = rule(STOCK.replace("'items'", "'orders'"));
        assertTrue(r.against(a).get(0).startsWith("other.table: products"), r.against(a).toString());
    }

    @Test
    void where와_compare도_사람이_읽을_수_있는_문장으로_바꾼다() {
        assertEquals("orders에서 status == PAID, cancelledAt이(가) 비어 있는 행만 본다. orders의 각 행에서 payable은(는) 0 이상이어야 한다",
                rule("{'id':'A','title':'t','type':'each','table':'orders','subject':['id'],'field':'payable','op':'>=','right':0,"
                        + "'where':[{'field':'status','op':'==','value':'PAID'},{'field':'cancelledAt','op':'==','value':null}]}").readable());
        assertEquals("(productId)이(가) 같은 대상마다 items의 qty 합계은(는) products의 stock 합계 이하여야 한다. 한쪽 표에 없는 대상은 0으로 본다",
                rule(STOCK).readable());
        assertEquals("items의 행 수에 products(stock > 0 행만)의 stock 합계을(를) 더한 값은(는) products의 행 수과(와) 같아야 한다. 한쪽 표에 없는 대상은 0으로 본다",
                rule("{'id':'A','title':'t','type':'compare','table':'items','aggregate':'count','op':'==',"
                        + "'plus':{'table':'products','aggregate':'sum','field':'stock','where':[{'field':'stock','op':'>','value':0}]},"
                        + "'other':{'table':'products','aggregate':'count'}}").readable());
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

    static Map<Version, CustomObservation> two(String items, String products) {
        Map<Version, CustomObservation> m = new EnumMap<>(Version.class);
        for (Version v : Version.REQUIRED) {
            m.put(v, new CustomObservation(ObservationStatus.OK, List.of("COUPON"), Map.of(),
                    Map.of("items", rows(items), "products", rows(products))));
        }
        return m;
    }

    static List<String> keys2(String rule, String items, String products) {
        Verdict v = judge(rule, two(items, products));
        assertTrue(v.reasons().isEmpty(), v.reasons().toString());
        return v.findings().stream().map(f -> f.key().toString()).toList();
    }

    static List<String> keys(String rule, String rows) {
        Verdict v = judge(rule, all("t", rows));
        assertTrue(v.reasons().isEmpty(), v.reasons().toString());
        return v.findings().stream().map(f -> f.key().toString()).toList();
    }
}
