package mergeguard.custom;

import static mergeguard.custom.CustomJudgeTest.ADAPTER;
import static mergeguard.custom.CustomJudgeTest.SEEN;
import static mergeguard.custom.CustomJudgeTest.json;
import static mergeguard.custom.CustomJudgeTest.rule;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import mergeguard.verdict.ParseResult;

/**
 * 규칙 파일 검사의 경계. 잘못 적은 규칙이 그대로 통과하면 판정이 틀리거나 매번 보류되므로, 무엇을 거절하고 무엇을 받는지 정확한 문장으로 확인한다.
 * 변이 테스트(PIT)에서 기존 테스트가 잡지 못한 곳을 메운다.
 */
class RuleParseEdgeTest {
    static final String UNIQUE = "{'id':'A','title':'t','type':'unique','table':'t','by':['x']}";
    static final String EACH = "{'id':'A','title':'t','type':'each','table':'t','subject':['id'],'field':'x','op':'>=','right':0}";
    static final String GROUP = "{'id':'A','title':'t','type':'group','table':'t','by':['o'],'aggregate':'count','op':'==','right':1}";
    static final String PER = "{'id':'A','title':'t','type':'perInput','table':'t','values':'$orders','itemField':'id','field':'id','op':'==','right':1}";
    static final String STOCK = "{'id':'A','title':'t','type':'compare','table':'items','by':['productId'],'aggregate':'sum','field':'qty','op':'<=',"
            + "'other':{'table':'products','by':['id'],'aggregate':'sum','field':'stock'}}";

    static List<String> errs(String s) {
        ParseResult<Rule> r = Rule.parse(json(s));
        assertFalse(r.ok(), "받아들여졌다: " + s);
        assertNull(r.value());
        return r.errors();
    }

    @Test
    void 규칙은_객체여야_한다() {
        assertEquals(List.of("규칙은 객체여야 한다"), errs("[]"));
        assertEquals(List.of("규칙은 객체여야 한다"), errs("'unique'"));
        ParseResult<Rule> none = Rule.parse(null);
        assertEquals(List.of("규칙은 객체여야 한다"), none.errors());
    }

    @Test
    void 제목은_비어_있지_않고_200자_이하다() {
        String title = "title: 200자 이하 설명이 필요하다";
        assertEquals(List.of(title), errs(UNIQUE.replace("'title':'t'", "'title':' '")));
        assertEquals(List.of(title), errs(UNIQUE.replace("'title':'t'", "'title':7")));
        assertEquals(List.of(title), errs(UNIQUE.replace("'title':'t'", "'title':'" + "가".repeat(201) + "'")));
        assertEquals("가".repeat(200), rule(UNIQUE.replace("'title':'t'", "'title':'" + "가".repeat(200) + "'")).title());
    }

    @Test
    void 표와_요청_이름은_형식이_맞아야_한다() {
        assertEquals(List.of("table: 연결 파일 observe의 이름"), errs(UNIQUE.replace("'table':'t'", "'table':'주문 표'")));
        assertEquals(List.of("table: 연결 파일 observe의 이름"), errs(UNIQUE.replace("'table':'t'", "'table':7")));
        assertEquals(List.of("step: 연결 파일 steps의 이름(name)"), errs("{'id':'A','title':'t','type':'succeeds','step':' '}"));
        assertEquals(List.of("step: 연결 파일 steps의 이름(name)"), errs("{'id':'A','title':'t','type':'succeeds','step':7}"));
        // 표를 보지 않는 규칙에 표가 없다고 하지 않고, 표를 보는 규칙에 요청이 없다고 하지 않는다
        assertEquals("조회", rule("{'id':'A','title':'t','type':'succeeds','step':'조회'}").step());
        assertNull(rule(UNIQUE).step());
    }

    @Test
    void 필드_이름은_형식이_맞아야_한다() {
        assertEquals(List.of("field: 필드 이름 형식이 아니다"), errs(EACH.replace("'field':'x'", "'field':'x y'")));
        assertEquals(List.of("field: 필드 이름 형식이 아니다"), errs(EACH.replace("'field':'x'", "'field':7")));
        assertEquals(List.of("itemField: 필드 이름 형식이 아니다"), errs(PER.replace("'itemField':'id'", "'itemField':'a-b'")));
        assertEquals(List.of("by: 필드 이름 배열이어야 한다"), errs(UNIQUE.replace("['x']", "[7]")));
        assertEquals(List.of("by: 필드 이름 배열이어야 한다"), errs(UNIQUE.replace("['x']", "['x y']")));
        assertEquals(List.of("by: 필드가 하나 이상 필요하다"), errs(UNIQUE.replace("['x']", "[]")));
        assertEquals(List.of("x", "y"), rule(UNIQUE.replace("['x']", "['x','y']")).by());
    }

    @Test
    void aggregate는_규칙_종류가_받는_것만_쓴다() {
        assertEquals(List.of("aggregate: count 또는 sum"), errs(GROUP.replace("'count'", "'avg'")));
        // max는 compare에서만 쓴다. 볼 필드가 없다는 것도 함께 알린다
        assertEquals(List.of("aggregate: count 또는 sum", "field: max에는 볼 필드가 필요하다"), errs(GROUP.replace("'count'", "'max'")));
        assertEquals(List.of("aggregate: count 또는 sum"), errs(GROUP.replace("'count'", "7")));
        assertEquals(List.of("aggregate: count, sum, max, min 중 하나"), errs(STOCK.replace("'aggregate':'sum','field':'qty'", "'aggregate':'avg','field':'qty'")));
        assertEquals(List.of("aggregate: count, sum, max, min 중 하나"), errs(STOCK.replace("'aggregate':'sum','field':'qty'", "'aggregate':7,'field':'qty'")));
        assertEquals(List.of("field: sum에는 볼 필드가 필요하다"), errs(GROUP.replace("'count'", "'sum'")));
        assertEquals("max", rule(STOCK.replace("'aggregate':'sum','field':'qty'", "'aggregate':'max','field':'qty'")).aggregate());
    }

    @Test
    void right는_숫자나_글자나_입력_이름이고_같은_행의_필드는_each만_받는다() {
        assertEquals(List.of("right: 숫자, 문자열, \"$입력이름\", {\"field\":\"…\"} 중 하나"), errs(EACH.replace("'right':0", "'right':true")));
        assertEquals(List.of("right: 숫자, 문자열, \"$입력이름\", {\"field\":\"…\"} 중 하나"), errs(EACH.replace("'right':0", "'right':'$not a ref'")));
        assertEquals(List.of("right: 숫자, 문자열, \"$입력이름\", {\"field\":\"…\"} 중 하나"),
                errs(EACH.replace("'right':0", "'right':{'field':'a','x':1}")));
        assertEquals(List.of("right: 숫자, 문자열, \"$입력이름\" 중 하나"), errs(GROUP.replace("'right':1", "'right':{'field':'a'}")));
        assertEquals(List.of("right: 숫자, 문자열, \"$입력이름\" 중 하나"), errs(GROUP.replace("'right':1", "'right':[1]")));
        assertEquals("PAID", rule(EACH.replace("'right':0", "'right':'PAID'")).right().asString());
        assertEquals("$limit", rule(EACH.replace("'right':0", "'right':'$limit'")).right().asString());
        assertTrue(rule(EACH.replace("'right':0", "'right':{'field':'a'}")).right().isObject());
    }

    @Test
    void values와_whenFeature는_형식이_맞아야_한다() {
        assertEquals(List.of("values: \"$입력이름\" 형식"), errs(PER.replace("'$orders'", "'orders'")));
        assertEquals(List.of("values: \"$입력이름\" 형식"), errs(PER.replace("'$orders'", "7")));
        assertEquals(List.of("whenFeature: 기능 이름 하나"), errs(UNIQUE.replace("}", ",'whenFeature':'A B'}")));
        assertEquals(List.of("whenFeature: 기능 이름 하나"), errs(UNIQUE.replace("}", ",'whenFeature':['A']}")));
        assertEquals("COUPON", rule(UNIQUE.replace("}", ",'whenFeature':'COUPON'}")).whenFeature());
        assertEquals(List.of("whenFeature: refusalExpected에는 쓰지 않는다"), errs(SEEN.replace("'step':'쿠폰'", "'step':'쿠폰','whenFeature':'COUPON'")));
    }

    @Test
    void where는_조건이_하나에서_다섯_개까지다() {
        String one = "{'field':'s','op':'==','value':1}";
        String five = String.join(",", one, one, one, one, one);
        String size = "where: 조건 1~5개의 배열이어야 한다. 조건이 없으면 where를 뺀다";
        assertEquals(5, rule(EACH.replace("}", ",'where':[" + five + "]}")).where().size());
        assertEquals(List.of(size), errs(EACH.replace("}", ",'where':[" + five + "," + one + "]}")));
        assertEquals(List.of(size), errs(EACH.replace("}", ",'where':[]}")));
        assertEquals(List.of(size), errs(EACH.replace("}", ",'where':" + one + "}")));
    }

    @Test
    void where의_null과_참거짓은_같다와_다르다로만_견준다() {
        String only = "where: null과 true/false는 ==, !=로만 비교한다";
        assertEquals(List.of(only), errs(EACH.replace("}", ",'where':[{'field':'s','op':'<','value':null}]}")));
        assertEquals(List.of(only), errs(EACH.replace("}", ",'where':[{'field':'s','op':'>=','value':true}]}")));
        assertEquals(1, rule(EACH.replace("}", ",'where':[{'field':'s','op':'!=','value':true}]}")).where().size());
        assertEquals(1, rule(EACH.replace("}", ",'where':[{'field':'s','op':'==','value':null}]}")).where().size());
        assertEquals(1, rule(EACH.replace("}", ",'where':[{'field':'s','op':'<','value':3}]}")).where().size());
    }

    @Test
    void compare의_other와_plus는_모양이_맞아야_한다() {
        String shape = "{\"table\":\"표\",\"by\":[…],\"aggregate\":\"sum\",\"field\":\"필드\"} 모양의 객체";
        String other = "{'table':'products','by':['id'],'aggregate':'sum','field':'stock'}";
        assertEquals(List.of("other: " + shape), errs(STOCK.replace(other, "'products'")));
        assertEquals(List.of("plus: " + shape), errs(STOCK.replace("'op':'<='", "'op':'<=','plus':7")));
        assertEquals(List.of("other.table: 연결 파일 observe의 이름"), errs(STOCK.replace("'table':'products'", "'table':'상품 표'")));
        assertEquals(List.of("other.table: 연결 파일 observe의 이름"), errs(STOCK.replace("'table':'products',", "")));
        assertEquals(List.of("other.field: 필드 이름 형식이 아니다"), errs(STOCK.replace("'field':'stock'", "'field':'s t'")));
        assertEquals(List.of("other.field: 필드 이름 형식이 아니다"), errs(STOCK.replace("'field':'stock'", "'field':7")));
        assertEquals(List.of("other.extra: 없는 필드"), errs(STOCK.replace("'field':'stock'", "'field':'stock','extra':1")));
        // by를 빈 배열로 적으면 "필드가 하나 이상 필요하다"가 아니라 빼라고 알린다
        assertEquals(List.of("by: 표 전체를 견줄 때는 by를 비워 두지 말고 아예 뺀다", "other.by: 왼쪽 by와 필드 수가 같아야 한다(0개)"),
                errs(STOCK.replace("'by':['productId']", "'by':[]")));
        assertEquals(List.of("right: compare에서는 숫자나 \"$입력이름\"만 쓴다"),
                errs(STOCK.replace("," + "'other':" + other, ",'right':'많이'")));
    }

    @Test
    void 확인한_기록은_버전마다_응답을_적고_모르는_필드를_받지_않는다() {
        assertEquals(List.of("seen.responses.A: 그 버전이 받은 응답(예 \"201\", \"201,409\", \"SKIPPED\")"), errs(SEEN.replace("'A':'201',", "")));
        assertEquals(List.of("seen.responses.B: 그 버전이 받은 응답(예 \"201\", \"201,409\", \"SKIPPED\")"), errs(SEEN.replace("'B':'200'", "'B':'ok'")));
        String need = "seen: case(입력의 caseId), a, b(두 브랜치)가 필요하다";
        assertEquals(List.of(need), errs(SEEN.replace("'case':'c',", "")));
        assertEquals(List.of(need), errs(SEEN.replace("'case':'c'", "'case':' '")));
        assertEquals(List.of(need), errs(SEEN.replace("'a':'fa'", "'a':' '")));
        assertEquals(List.of(need), errs(SEEN.replace("'b':'fb',", "")));
        assertEquals(List.of(need), errs(SEEN.replace("'b':'fb'", "'b':''")));
        assertEquals(List.of("seen.note: 없는 필드"), errs(SEEN.replace("'case':'c'", "'case':'c','note':'x'")));
    }

    @Test
    void 확인한_뒤_코드가_바뀐_브랜치만_알린다() {
        Rule.Seen then = rule(SEEN).seen();
        Rule.Seen aMoved = rule(SEEN.replace("'A':'1111", "'A':'3333")).seen();
        assertEquals(List.of("fa"), then.changedSince(aMoved, (x, y) -> false));
        assertEquals(List.of(), then.changedSince(aMoved, (x, y) -> true));
        assertEquals(List.of(), then.changedSince(then, (x, y) -> false));
    }

    @Test
    void 규칙_파일은_배열이고_하나라도_잘못되면_전체를_거절한다() {
        assertEquals(List.of("규칙 파일은 배열이어야 한다"), Rule.parseAll(json("{}")).errors());
        assertEquals(List.of("규칙 파일은 배열이어야 한다"), Rule.parseAll(null).errors());
        assertFalse(Rule.parseAll(null).ok());
        ParseResult<List<Rule>> good = Rule.parseAll(json("[" + UNIQUE + "," + EACH.replace("'id':'A'", "'id':'B'") + "]"));
        assertTrue(good.ok());
        assertEquals(List.of("A", "B"), good.value().stream().map(Rule::id).toList());
        assertEquals(List.of(), good.errors());
        ParseResult<List<Rule>> bad = Rule.parseAll(json("[" + UNIQUE + "," + UNIQUE.replace("'title':'t'", "'title':''") + ",7]"));
        assertFalse(bad.ok());
        assertNull(bad.value());
        assertEquals(List.of("title: 200자 이하 설명이 필요하다", "규칙은 객체여야 한다"), bad.errors());
        assertEquals(List.of(), Rule.parseAll(json("[]")).value());
    }

    @Test
    void compare가_더하는_표도_연결_파일에_있어야_한다() {
        Adapter a = Adapter.parse(ADAPTER).value();
        Rule r = rule("{'id':'A','title':'t','type':'compare','table':'orders','aggregate':'count','op':'==',"
                + "'plus':{'table':'refunds','aggregate':'count'},'other':{'table':'orders','aggregate':'count'}}");
        assertEquals(List.of("plus.table: refunds은(는) 관측 표가 아니다. 쓸 수 있는 표 [orders]"), r.against(a));
        assertEquals(List.of(), rule(UNIQUE.replace("'table':'t'", "'table':'orders'")).against(a));
    }

    @Test
    void 종류마다_사람이_읽는_문장을_만든다() {
        assertEquals("t에서 (x) 조합은 한 번만 나와야 한다", rule(UNIQUE).readable());
        assertEquals("t을(를) (o)별로 묶었을 때 행 수는 1과(와) 같아야 한다", rule(GROUP).readable());
        assertEquals("t을(를) (o)별로 묶었을 때 v 합계는 입력 $limit 이하여야 한다",
                rule(GROUP.replace("'aggregate':'count','op':'==','right':1", "'aggregate':'sum','field':'v','op':'<=','right':'$limit'")).readable());
        assertEquals("입력 $orders의 각 대상(id)에 대해 t.id이(가) 일치하는 행 수는 1과(와) 같아야 한다", rule(PER).readable());
        assertEquals("입력 $orders의 각 대상에 대해 t.id이(가) 일치하는 행 수는 1과(와) 같아야 한다", rule(PER.replace("'itemField':'id',", "")).readable());
        assertEquals("t의 각 행에서 x은(는) 같은 행의 y 이상이어야 한다", rule(EACH.replace("'right':0", "'right':{'field':'y'}")).readable());
        assertEquals("t의 각 행에서 x은(는) PAID과(와) 같아야 한다", rule(EACH.replace("'op':'>=','right':0", "'op':'==','right':'PAID'")).readable());
        assertEquals("COUPON 기능이 켜진 버전에서: t에서 (x) 조합은 한 번만 나와야 한다", rule(UNIQUE.replace("}", ",'whenFeature':'COUPON'}")).readable());
        assertEquals("t에서 s == 입력 $limit, k != 3 행만 본다. t에서 (x) 조합은 한 번만 나와야 한다",
                rule(UNIQUE.replace("}", ",'where':[{'field':'s','op':'==','value':'$limit'},{'field':'k','op':'!=','value':3}]}")).readable());
    }
}
