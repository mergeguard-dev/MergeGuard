package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class AdapterKindTest {

    static String stock(String caseId, String values) {
        return "{\"caseId\":\"" + caseId + "\",\"domain\":\"custom\",\"values\":" + values + "}";
    }

    static final String OK = "{\"productId\":\"P1\",\"stock\":10,\"orders\":[{\"id\":\"O1\",\"qty\":6}],\"cancels\":[\"O1\"],\"confirms\":[]}";

    @Test
    void 입력_형식에_맞지_않는_원소는_형식_오류로_세고_고치지_않는다() throws Exception {
        AdapterKind kind = AdapterKind.load(SchemaRandomGeneratorTest.STOCKROOM);
        byte[] raw = ("[" + String.join(",",
                stock("c1", OK),
                stock("c2", OK.replace("\"stock\":10", "\"stock\":-1")),                 // 범위 밖
                stock("c3", OK.replace("\"P1\"", "\"X1\"")),                             // 패턴 밖
                stock("c4", "{\"productId\":\"P1\",\"stock\":10}"),                      // 필수 항목 없음
                "{\"caseId\":\"c5\",\"domain\":\"notice\",\"values\":" + OK + "}",       // 다른 종류
                stock("c6", OK.replace("}", ",\"extra\":1}"))) + "]").getBytes(StandardCharsets.UTF_8);
        ImportReport r = ProposalImporter.read(raw, kind, 6);
        assertEquals(1, r.valid().size(), r.rejected().toString());
        assertEquals("c1", r.valid().get(0).caseId());
        assertEquals(5, r.invalidCount());
    }

    @Test
    void 이름과_키_순서만_다른_입력은_중복이고_목록_순서가_다르면_다른_입력이다() throws Exception {
        AdapterKind kind = AdapterKind.load(SchemaRandomGeneratorTest.STOCKROOM);
        String two = "{\"productId\":\"P1\",\"stock\":10,\"orders\":[{\"id\":\"O1\",\"qty\":6},{\"id\":\"O2\",\"qty\":1}],\"cancels\":[\"O1\",\"O2\"],\"confirms\":[]}";
        String reordered = "{\"confirms\":[],\"cancels\":[\"O1\",\"O2\"],\"orders\":[{\"qty\":6,\"id\":\"O1\"},{\"id\":\"O2\",\"qty\":1}],\"stock\":10,\"productId\":\"P1\"}";
        String otherOrder = two.replace("[\"O1\",\"O2\"]", "[\"O2\",\"O1\"]");
        byte[] raw = ("[" + stock("c1", two) + "," + stock("c2", reordered) + "," + stock("c3", otherOrder) + "]")
                .getBytes(StandardCharsets.UTF_8);
        ImportReport r = ProposalImporter.read(raw, kind, 3);
        assertEquals(2, r.valid().size());
        assertEquals(1, r.duplicateCount());
        assertEquals(2, r.rejected().get(0).index());
    }

    @Test
    void 규격에_맞지_않는_연결_파일은_읽지_않는다() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> AdapterKind.of("{\"schemaVersion\":1}".getBytes(StandardCharsets.UTF_8)));
        assertTrue(e.getMessage().startsWith("연결 파일 오류"), e.getMessage());
    }
}
