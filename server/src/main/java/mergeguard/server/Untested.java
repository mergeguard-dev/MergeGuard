package mergeguard.server;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.JsonNode;

/**
 * 판정은 "문제 없음"인데 보낸 요청이 거의 다 거절돼 아무것도 시험하지 못한 점검을 가린다(재고보다 많은 주문처럼 입력이 원래 거절되는 상황).
 * 판정을 바꾸지 않는다. 목록에서 초록색 "문제 없음"과 구별해 보여 주고, 시험 상황을 다시 만들 때 같은 꼴을 피하는 데만 쓴다.
 *
 * <p>요청 하나는 그 요청을 받은 버전 가운데 한 곳에서라도 2xx를 받았으면 성공한 것, 받은 모든 버전에서 한 번도 성공하지 못했으면 거절된 것이다
 * (연결 파일의 accept에 적은 거절도 거절이다). 거절된 요청이 성공한 요청보다 많거나 같고, 처음 거절된 요청 뒤로 성공한 요청이 없으면
 * 시험이 되지 않은 점검이다. 상품만 만들어지고 주문, 취소, 확정이 모두 거절된 것이 그렇다.
 */
final class Untested {
    private static final List<String> VERSIONS = List.of("BASE", "A", "B", "MERGED");

    private Untested() {
    }

    /** @return 거절된 요청의 이름들. 시험이 된 점검이거나 판정이 통과가 아니면 빈 목록 */
    static List<String> steps(JsonNode rec) {
        if (rec == null || !"PASS".equals(rec.path("verdict").path("outcome").asString(""))) {
            return List.of();
        }
        Set<String> names = new LinkedHashSet<>();
        for (String v : VERSIONS) {
            JsonNode responses = rec.path("executions").path(v).path("responses");
            if (!responses.isObject()) {
                return List.of();   // 공지와 예약 예제, 예전 기록에는 요청별 응답이 없다
            }
            responses.propertyNames().forEach(names::add);
        }
        // 앞의 거절 때문에 한 번도 보내지 못한 요청은 응답 목록에 없다.
        rec.path("followOnRefusals").forEach(f -> names.add(f.path("step").asString("")));
        names.remove("");
        List<String> refused = new ArrayList<>();
        int worked = 0;
        boolean workedAfterRefusal = false;
        for (String step : names) {
            boolean sent = false;
            boolean ok = false;
            for (String v : VERSIONS) {
                for (String code : rec.path("executions").path(v).path("responses").path(step).asString("").split(",")) {
                    sent |= code.matches("\\d{3}");
                    ok |= code.matches("2\\d\\d");
                }
            }
            for (JsonNode f : rec.path("followOnRefusals")) {
                sent |= step.equals(f.path("step").asString(""));
            }
            if (ok) {
                worked++;
                workedAfterRefusal |= !refused.isEmpty();
            } else if (sent) {
                refused.add(step);
            }
        }
        return !refused.isEmpty() && refused.size() >= worked && !workedAfterRefusal ? List.copyOf(refused) : List.of();
    }

    static boolean is(JsonNode rec) {
        return !steps(rec).isEmpty();
    }
}
