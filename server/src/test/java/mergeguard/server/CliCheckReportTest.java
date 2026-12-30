package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 터미널 check가 끝난 점검을 어떻게 알리는지. 팀 테스트 실패와 판정하지 못한 이유를 숨기지 않는다. */
class CliCheckReportTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static String exec(String status, int failed) {
        return "{\"status\":\"OK\",\"teamTests\":{\"status\":\"" + status + "\",\"tests\":5,\"failed\":" + failed + "}}";
    }

    private static JsonNode run(String outcome, String reasons, String record) {
        return JSON.readTree("{\"status\":\"done\",\"outcome\":\"" + outcome + "\",\"reasons\":" + reasons + ",\"violations\":[],\"record\":" + record + "}");
    }

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();

    private int report(JsonNode run) {
        return Cli.report(new PrintStream(bytes, true, StandardCharsets.UTF_8), run, null, "http://127.0.0.1:8080/#/runs/R1", "http://127.0.0.1:8080");
    }

    private String out() {
        return bytes.toString(StandardCharsets.UTF_8);
    }

    @Test
    void 합친_결과에서만_팀_테스트가_실패하면_문제_없음이라고_하지_않고_따로_알린다() {
        JsonNode run = run("PASS", "[]", "{\"executions\":{\"BASE\":" + exec("PASSED", 0) + ",\"A\":" + exec("PASSED", 0) + ",\"B\":"
                + exec("PASSED", 0) + ",\"MERGED\":" + exec("FAILED", 3) + "}}");
        // 판정은 그대로(PASS)이므로 종료 코드도 그대로 0이다
        assertEquals(0, report(run), out());
        assertFalse(out().contains("결과: 문제 없음"), out());
        assertTrue(out().contains("결과: 규칙 위반 없음, 확인 필요"), out());
        assertTrue(out().contains("주의: 합친 결과에서만 팀 테스트가 실패했습니다(5개 중 3개 실패)"), out());
        assertTrue(out().contains("MERGED OK  팀 테스트 5개 중 3개 실패"), out());
    }

    @Test
    void 팀_테스트가_모두_통과하면_전과_같다() {
        JsonNode run = run("PASS", "[]", "{\"executions\":{\"BASE\":" + exec("PASSED", 0) + ",\"A\":" + exec("PASSED", 0) + ",\"B\":"
                + exec("PASSED", 0) + ",\"MERGED\":" + exec("PASSED", 0) + "}}");
        assertEquals(0, report(run), out());
        assertTrue(out().contains("결과: 문제 없음."), out());
        assertFalse(out().contains("주의:"), out());
    }

    @Test
    void 한쪽_브랜치에서도_실패했으면_합쳐서_생긴_문제라고_하지_않는다() {
        JsonNode run = run("PASS", "[]", "{\"executions\":{\"BASE\":" + exec("PASSED", 0) + ",\"A\":" + exec("FAILED", 1) + ",\"B\":"
                + exec("PASSED", 0) + ",\"MERGED\":" + exec("FAILED", 1) + "}}");
        assertEquals(0, report(run), out());
        assertTrue(out().contains("결과: 문제 없음."), out());
        assertTrue(out().contains("주의: 팀 테스트가 실패한 버전이 있습니다: A, MERGED"), out());
    }

    @Test
    void 브랜치에서_되던_요청이_합친_결과에서만_거절되면_규칙이_없어도_알린다() {
        String note = "{\"failedAfterMerge\":[{\"step\":\"지표 조회\",\"before\":{\"BASE\":\"SKIPPED\",\"A\":\"SKIPPED\",\"B\":\"200\"},"
                + "\"merged\":\"403\",\"rules\":%s}]}";
        // 판정은 그대로(PASS)이므로 종료 코드도 0이지만 "문제 없음"이라고 하지 않는다
        assertEquals(0, report(run("PASS", "[]", note.formatted("[]"))), out());
        assertFalse(out().contains("결과: 문제 없음"), out());
        assertTrue(out().contains("주의: 요청 \"지표 조회\": B에서는 성공했는데 합친 결과에서는 응답 403입니다"), out());
        assertTrue(out().contains("succeeds"), out());

        bytes.reset();
        assertEquals(3, report(run("INCONCLUSIVE", "[\"MERGED:ENVIRONMENT_ERROR\"]", note.formatted("[]"))), out());
        assertTrue(out().contains("주의: 요청 \"지표 조회\""), out());

        // 규칙이 이미 합친 결과에서만 생긴 위반으로 잡았으면 되풀이하지 않는다
        bytes.reset();
        JsonNode caught = JSON.readTree("{\"status\":\"done\",\"outcome\":\"VIOLATION\",\"violationCount\":1,\"reasons\":[],\"violations\":[{\"rule\":\"READ\","
                + "\"subjectId\":\"지표 조회\",\"expected\":\"성공(2xx)\",\"actual\":\"응답 403\",\"classification\":\"MERGE_ONLY\"}],\"record\":"
                + note.formatted("[\"READ\"]") + "}");
        assertEquals(1, report(caught), out());
        assertTrue(out().contains("READ 지표 조회: 기대 성공(2xx), 실제 응답 403 (합친 결과에서만)"), out());
        assertFalse(out().contains("주의:"), out());
    }

    @Test
    void 설명되지_않은_거절_때문에_미룬_판정은_환경_문제라고_하지_않고_할_일을_적는다() {
        String note = "{\"failedAfterMerge\":[{\"step\":\"확정\",\"before\":{\"B\":\"200\"},\"merged\":\"409\",\"rules\":[],"
                + "\"confirm\":{\"id\":\"REFUSAL_OK_1\",\"type\":\"refusalExpected\"}}]}";
        assertEquals(3, report(run("INCONCLUSIVE", "[\"MERGED:REFUSED_AFTER_MERGE(요청 \\\"확정\\\" 응답 409)\"]", note)), out());
        assertTrue(out().contains("결과: 판정 보류(INCONCLUSIVE). 브랜치에서 되던 요청이 합친 뒤에 거절됐습니다."), out());
        assertTrue(out().contains("이유: MERGED: REFUSED_AFTER_MERGE(요청 \"확정\" 응답 409)"), out());
        assertTrue(out().contains("왜 생겼나: 합치기 전 브랜치에서는 되던 요청을"), out());
        assertTrue(out().contains("{\"requirement\":\"\",\"rule\":{\"id\":\"REFUSAL_OK_1\""), out());
        assertFalse(out().contains("점검 환경의 문제입니다") || out().contains("판정에 쓰지 않아"), out());

        // 다른 버전의 빌드 실패까지 있으면 거절만의 문제가 아니다
        bytes.reset();
        assertEquals(3, report(run("INCONCLUSIVE", "[\"B:BUILD_FAILED\",\"MERGED:REFUSED_AFTER_MERGE\"]", note)), out());
        assertTrue(out().contains("네 버전을 비교하지 못했습니다"), out());
    }

    @Test
    void 모든_버전이_똑같이_거절한_요청은_결과를_바꾸지_않고_참고로_적는다() {
        JsonNode run = run("PASS", "[]", "{\"refusedEverywhere\":["
                + "{\"step\":\"주문\",\"responses\":\"409,201\",\"refused\":1,\"sent\":2,\"versions\":[\"BASE\",\"A\",\"B\",\"MERGED\"],\"answer\":\"재고 부족\"},"
                + "{\"step\":\"확정\",\"responses\":\"403\",\"refused\":1,\"sent\":1,\"versions\":[\"B\",\"MERGED\"]}]}");
        assertEquals(0, report(run), out());
        assertTrue(out().contains("결과: 문제 없음."), out());
        assertTrue(out().contains("참고: 요청 \"주문\"은(는) 이 입력에서 네 버전 모두가 똑같이 거절했습니다(응답 409,201, 2번 중 1번). 합쳐서 생긴 일이 아니므로 결과와 종료 코드는 그대로입니다. "
                + "이 요청이 성공했을 때의 결과는 이 입력으로 알 수 없습니다. 앱의 답: 재고 부족"), out());
        assertTrue(out().contains("참고: 요청 \"확정\"은(는) 이 입력에서 받은 버전(B, MERGED) 모두가 똑같이 거절했습니다(응답 403). 합쳐서"), out());
    }

    @Test
    void 요청이_거절돼_시험이_되지_않은_점검은_문제_없음이라고_하지_않는다() {
        tools.jackson.databind.node.ObjectNode run = (tools.jackson.databind.node.ObjectNode) run("PASS", "[]", "{}");
        run.put("untested", true).putArray("untestedSteps").add("주문").add("취소");
        // 판정은 그대로(PASS)이므로 종료 코드도 그대로 0이다
        assertEquals(0, report(run), out());
        assertFalse(out().contains("결과: 문제 없음"), out());
        assertTrue(out().contains("결과: 규칙 위반 없음, 시험이 되지 않음."), out());
        assertTrue(out().contains("주의: 이 입력으로는 시험이 되지 않았습니다. 요청 \"주문\", \"취소\"이(가) 받은 모든 버전에서 한 번도 성공하지 못했습니다."), out());
    }

    @Test
    void 남은_규칙_후보와_뒤따른_거절은_결과를_바꾸지_않고_적는다() {
        tools.jackson.databind.node.ObjectNode run = (tools.jackson.databind.node.ObjectNode) run("PASS", "[]",
                "{\"followOnRefusals\":[{\"step\":\"확정\",\"cause\":\"주문\",\"versions\":{\"B\":\"400\",\"MERGED\":\"NOT_SENT\"}}]}");
        run.set("pendingRules", JSON.readTree("[{\"id\":\"STOCK\",\"title\":\"재고는 음수가 아니다\"}]"));
        assertEquals(0, report(run), out());
        assertTrue(out().contains("결과: 문제 없음."), out());
        assertTrue(out().contains("참고: 요청 \"확정\"은(는) 앞의 \"주문\"이(가) 거절돼 대상이 없었습니다(B 400, MERGED 보내지 않음)"), out());
        assertTrue(out().contains("주의: 승인하지 않은 규칙 후보 1개는 이 결과에 들어 있지 않습니다: 재고는 음수가 아니다 (STOCK)"), out());
    }

    @Test
    void 정상으로_확인한_거절은_확인_필요로_바꾸지_않지만_적는다() {
        String base = "{\"failedAfterMerge\":[{\"step\":\"주문\",\"before\":{\"A\":\"201\",\"B\":\"201\"},\"merged\":\"409\",\"rules\":[],%s}]}";
        assertEquals(0, report(run("PASS", "[]", base.formatted("\"expectedBy\":[{\"id\":\"REFUSAL_OK_1\",\"title\":\"재고는 하나뿐\"}]"))), out());
        assertTrue(out().contains("결과: 문제 없음."), out());
        assertFalse(out().contains("주의:"), out());
        assertTrue(out().contains("확인한 거절: 요청 \"주문\"은(는) 합친 결과에서만 응답 409입니다"), out());
        assertTrue(out().contains("재고는 하나뿐 (REFUSAL_OK_1)"), out());
        assertFalse(out().contains("코드가 바뀌었습니다"), out());

        // 확인한 뒤 새 커밋이 들어왔으면 제목은 그대로 두고 그 사실을 덧붙인다
        bytes.reset();
        assertEquals(0, report(run("PASS", "[]", base.formatted("\"expectedBy\":[{\"id\":\"REFUSAL_OK_1\",\"title\":\"재고는 하나뿐\",\"changed\":[\"main\"]}]"))), out());
        assertTrue(out().contains("결과: 문제 없음."), out());
        assertTrue(out().contains("(REFUSAL_OK_1). 확인한 뒤 코드가 바뀌었습니다(새 커밋: main)"), out());

        // 확인하지 않았으면 무엇을 규칙 파일에 넣을지 한 줄로 알려 준다. 이유는 비어 있다
        bytes.reset();
        assertEquals(0, report(run("PASS", "[]", base.formatted("\"confirm\":{\"id\":\"REFUSAL_OK_1\",\"type\":\"refusalExpected\"}"))), out());
        assertTrue(out().contains("결과: 규칙 위반 없음, 확인 필요"), out());
        assertTrue(out().contains("{\"requirement\":\"\",\"rule\":{\"id\":\"REFUSAL_OK_1\",\"type\":\"refusalExpected\",\"title\":\"\"}}"), out());
    }

    @Test
    void 이미지를_받지_못하면_실제_이유와_할_일을_적는다() {
        JsonNode run = run("INCONCLUSIVE", "[\"IMAGE_UNAVAILABLE\"]",
                "{\"environmentError\":\"실행 이미지 eclipse-temurin:21-jre을(를) 받지 못함: toomanyrequests: rate limit\"}");
        assertEquals(3, report(run), out());
        assertTrue(out().contains("결과: 판정 보류"), out());
        assertTrue(out().contains("실제 이유: 실행 이미지 eclipse-temurin:21-jre을(를) 받지 못함: toomanyrequests"), out());
        assertTrue(out().contains("왜 생겼나: Docker는 켜져 있지만"), out());
        assertTrue(out().contains("docker pull eclipse-temurin:21-jre"), out());
        assertFalse(out().contains("Docker가 꺼져 있어"), out());
    }

    @Test
    void 같은_이유가_네_버전에서_나오면_한_번만_적는다() {
        String why = "OBSERVATION_INVALID(규칙 RULE_1, 표 products: stok 필드가 없음. 있는 필드: id, stock)";
        JsonNode run = run("INCONCLUSIVE", "[\"BASE:" + why + "\",\"A:" + why + "\",\"B:" + why + "\",\"MERGED:" + why + "\"]", "{}");
        assertEquals(3, report(run), out());
        assertEquals(1, out().lines().filter(l -> l.contains("이유: ")).count(), out());
        assertTrue(out().contains("이유: 네 버전 모두: " + why), out());
        assertEquals(1, out().lines().filter(l -> l.startsWith("왜 생겼나: 관측한 결과에 규칙을 적용하지 못했습니다")).count(), out());
    }

    // ---------- 입력 여러 개 ----------

    private static JsonNode batch(String outcome, int pass, int violation, int inconclusive, int failed) {
        return JsonMapper.builder().build().readTree("{\"total\":" + (pass + violation + inconclusive + failed) + ",\"outcome\":\"" + outcome
                + "\",\"violationCount\":" + violation * 2 + ",\"counts\":{\"PASS\":" + pass + ",\"VIOLATION\":" + violation
                + ",\"TEXT_CONFLICT\":0,\"INCONCLUSIVE\":" + inconclusive + ",\"INVALID_INPUT\":0,\"failed\":" + failed + ",\"cancelled\":0,\"unfinished\":0}}");
    }

    private int many(JsonNode b) {
        return Cli.manyReport(new PrintStream(bytes, true, StandardCharsets.UTF_8), b, "http://127.0.0.1:8080/#/batches/B1");
    }

    @Test
    void 입력_여러_개의_종료_코드는_전체_결과를_따른다() {
        assertEquals(0, many(batch("PASS", 3, 0, 0, 0)), out());
        assertTrue(out().contains("입력 3개 모두에서"), out());
        assertTrue(out().contains("다른 입력까지 보장하지는 않습니다"), out());
        assertEquals(1, many(batch("VIOLATION", 2, 1, 1, 0)), out());
        assertTrue(out().contains("입력 4개 가운데 1개에서 위반"), out());
        assertEquals(3, many(batch("INCONCLUSIVE", 2, 0, 1, 1)), out());
        assertTrue(out().contains("판정하지 못함 2"), out());
        assertTrue(out().contains("전체는 문제 없음이 아닙니다"), out());
    }

    @Test
    void 입력별_한_줄에는_파일_이름과_결과와_실행_ID가_있다() {
        JsonMapper m = JsonMapper.builder().build();
        assertEquals("[2/3] b.json (case-b): 규칙 위반 2건  R20261230-000000-abcd", Cli.manyLine(2, 3, m.readTree(
                "{\"status\":\"done\",\"outcome\":\"VIOLATION\",\"violationCount\":2,\"caseId\":\"case-b\",\"source\":\"terminal:b.json\",\"runId\":\"R20261230-000000-abcd\"}")));
        assertTrue(Cli.manyLine(1, 3, m.readTree("{\"status\":\"failed\",\"cancelled\":true,\"caseId\":\"c\",\"source\":\"saved:c\",\"runId\":\"R1\"}")).contains("c (c): 취소됨"));
        assertTrue(Cli.manyLine(1, 3, m.readTree("{\"status\":\"done\",\"outcome\":\"INCONCLUSIVE\",\"reasons\":[\"MERGED:BUILD_FAILED\"],\"caseId\":\"c\",\"source\":\"terminal:c.json\",\"runId\":\"R1\"}"))
                .contains("판정 보류 [MERGED:BUILD_FAILED]"));
    }
}
