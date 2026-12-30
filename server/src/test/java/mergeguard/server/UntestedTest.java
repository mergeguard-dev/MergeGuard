package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** 판정은 통과인데 요청이 거의 다 거절돼 시험이 되지 않은 점검을 가려낸다. 판정은 바꾸지 않는다. */
class UntestedTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    /** @param responses "요청=BASE/A/B/MERGED" 꼴. 예: "주문=409/409/409/409" */
    private static ObjectNode record(String outcome, String... responses) {
        ObjectNode rec = JSON.createObjectNode();
        rec.putObject("verdict").put("outcome", outcome);
        ObjectNode ex = rec.putObject("executions");
        List<String> versions = List.of("BASE", "A", "B", "MERGED");
        versions.forEach(v -> ex.putObject(v).putObject("responses"));
        for (String r : responses) {
            String[] codes = r.substring(r.indexOf('=') + 1).split("/");
            for (int i = 0; i < 4; i++) {
                if (!codes[i].equals("-")) {
                    ((ObjectNode) ex.get(versions.get(i)).get("responses")).put(r.substring(0, r.indexOf('=')), codes[i]);
                }
            }
        }
        return rec;
    }

    @Test
    void 상품만_만들어지고_주문부터_모두_거절되면_시험이_되지_않은_점검이다() {
        JsonNode rec = record("PASS", "입고=201/201/201/201", "주문=409/409/409/409", "취소=SKIPPED/400/SKIPPED/400", "확정=SKIPPED/SKIPPED/400/400");
        assertEquals(List.of("주문", "취소", "확정"), Untested.steps(rec));
        assertTrue(Untested.is(record("PASS", "입고=201/201/201/201", "주문=409/409/409/409")), "하나뿐인 요청이 거절됐다");
    }

    @Test
    void 앞의_거절_때문에_보내지_못한_요청도_거절로_센다() {
        ObjectNode rec = record("PASS", "입고=201/201/201/201", "주문=409/409/409/409");
        rec.putArray("followOnRefusals").addObject().put("step", "취소").put("cause", "주문");
        assertEquals(List.of("주문", "취소"), Untested.steps(rec));
    }

    @Test
    void 요청이_통했으면_시험이_된_점검이다() {
        assertFalse(Untested.is(record("PASS", "입고=201/201/201/201", "주문=201/201/201/201", "취소=SKIPPED/200/SKIPPED/200")));
        assertFalse(Untested.is(record("PASS", "입고=201/201/201/201", "주문=201,409/201,409/201,409/201,409")), "여러 번 보낸 요청 가운데 하나라도 통했다");
        assertFalse(Untested.is(record("PASS", "입고=201/201/201/201", "주문=201/201/201/201", "취소=SKIPPED/409/SKIPPED/409")), "거절된 요청보다 통한 요청이 많다");
        assertFalse(Untested.is(record("PASS", "입고=201/201/201/201", "주문=409/409/409/201")), "한 버전에서라도 통했다");
        assertFalse(Untested.is(record("PASS", "로그인=401/401/401/401", "입고=201/201/201/201", "주문=201/201/201/201")), "거절된 뒤에 통한 요청이 있다");
    }

    @Test
    void 통과가_아닌_판정과_요청별_응답이_없는_기록은_건드리지_않는다() {
        assertFalse(Untested.is(record("VIOLATION", "입고=201/201/201/201", "주문=409/409/409/409")));
        assertFalse(Untested.is(record("INCONCLUSIVE", "주문=409/409/409/409")));
        assertFalse(Untested.is(JSON.readTree("{\"verdict\":{\"outcome\":\"PASS\"},\"executions\":{\"BASE\":{\"status\":\"OK\"}}}")));
        assertFalse(Untested.is(null));
    }
}
