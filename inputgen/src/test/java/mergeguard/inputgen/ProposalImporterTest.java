package mergeguard.inputgen;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import mergeguard.notice.NoticeCaseParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProposalImporterTest {

    static String notice(String caseId, String noticeId, String students, String dept, String kw) {
        return """
                {"caseId":"%s","domain":"notice","noticeId":"%s","students":[%s],"department":[%s],"keyword":[%s]}"""
                .formatted(caseId, noticeId, students, dept, kw);
    }

    static String booking(String caseId, int es, int ee, int ext, int ns, int ne, String order) {
        return """
                {"caseId":"%s","domain":"booking","room":"R01","existing":{"start":%d,"end":%d},"extendMinutes":%d,\
                "newBooking":{"start":%d,"end":%d},"order":%s}""".formatted(caseId, es, ee, ext, ns, ne, order);
    }

    static byte[] array(String... elements) {
        return ("[" + String.join(",\n", elements) + "]").getBytes(StandardCharsets.UTF_8);
    }

    static final String S3 = "\"S01\",\"S02\",\"S03\"";

    @Test
    void 유효한_제안_K개를_모두_받는다() {
        byte[] raw = array(
                notice("c1", "N01", S3, "\"S01\"", "\"S02\""),
                notice("c2", "N01", S3, "\"S01\",\"S02\"", "\"S02\""),
                notice("c3", "N01", S3, "", ""),
                notice("c4", "N01", S3, "\"S01\",\"S02\",\"S03\"", "\"S01\",\"S02\",\"S03\""),
                notice("c5", "N01", S3, "\"S03\"", ""));
        ImportReport r = ProposalImporter.read(raw, Domain.NOTICE, 5);
        assertEquals(5, r.attempted());
        assertEquals(5, r.valid().size());
        assertEquals(0, r.invalidCount());
        assertEquals(0, r.duplicateCount());
        assertEquals(List.of("c1", "c2", "c3", "c4", "c5"), r.valid().stream().map(AcceptedInput::caseId).toList());
    }

    @Test
    void 허용하지_않은_필드가_있는_원소만_무효로_세고_다시_만들지_않는다() {
        String withAnswer = notice("c2", "N01", S3, "\"S01\"", "\"S01\"").replace("}", ",\"expected\":\"CONFLICT\"}");
        byte[] raw = array(notice("c1", "N01", S3, "\"S01\"", ""), withAnswer, notice("c3", "N01", S3, "", "\"S02\""));
        ImportReport r = ProposalImporter.read(raw, Domain.NOTICE, 3);
        assertEquals(3, r.attempted());
        assertEquals(2, r.valid().size());
        assertEquals(1, r.invalidCount());
        Rejected bad = r.rejected().get(0);
        assertEquals(2, bad.index());
        assertEquals(RejectReason.INVALID, bad.reason());
        assertTrue(bad.errors().stream().anyMatch(e -> e.contains("expected")), bad.errors().toString());
    }

    @Test
    void caseId만_다르거나_순서만_다른_입력은_중복으로_센다() {
        byte[] raw = array(
                notice("c1", "N01", S3, "\"S01\",\"S02\"", "\"S02\""),
                notice("c2", "N01", "\"S03\",\"S02\",\"S01\"", "\"S02\",\"S01\"", "\"S02\""),
                notice("c3", "N02", S3, "\"S01\",\"S02\"", "\"S02\""));
        ImportReport r = ProposalImporter.read(raw, Domain.NOTICE, 3);
        assertEquals(2, r.valid().size());
        assertEquals(1, r.duplicateCount());
        Rejected dup = r.rejected().get(0);
        assertEquals(RejectReason.DUPLICATE, dup.reason());
        assertEquals(2, dup.index());
        assertEquals(1, dup.duplicateOf());
    }

    @Test
    void K개를_넘는_원소는_시도하지_않고_예산_초과로_기록한다() {
        byte[] raw = array(notice("c1", "N01", S3, "\"S01\"", ""), notice("c2", "N01", S3, "\"S02\"", ""),
                notice("c3", "N01", S3, "\"S03\"", ""));
        ImportReport r = ProposalImporter.read(raw, Domain.NOTICE, 2);
        assertEquals(2, r.attempted());
        assertEquals(2, r.valid().size());
        assertEquals(1, r.overBudget());
    }

    @Test
    void K개보다_적으면_부족분을_기록하고_채우지_않는다() {
        ImportReport r = ProposalImporter.read(array(notice("c1", "N01", S3, "\"S01\"", "")), Domain.NOTICE, 5);
        assertEquals(1, r.attempted());
        assertEquals(4, r.shortfall());
        assertEquals(1, r.valid().size());
    }

    @Test
    void 배열이_아니거나_JSON이_깨지면_K개_모두_무효다() {
        for (String bad : List.of("{\"caseId\":\"c1\"}", "[{\"caseId\":", "", "설명 문장과 함께 [ ]")) {
            ImportReport r = ProposalImporter.read(bad.getBytes(StandardCharsets.UTF_8), Domain.NOTICE, 5);
            assertEquals(5, r.attempted(), bad);
            assertEquals(5, r.invalidCount(), bad);
            assertNotNull(r.topLevelError(), bad);
            assertTrue(r.valid().isEmpty());
        }
    }

    @Test
    void 도메인이_다른_원소는_무효다() {
        byte[] raw = array(booking("b1", 540, 600, 10, 600, 660, "[\"EXTEND\",\"BOOK\"]"));
        ImportReport r = ProposalImporter.read(raw, Domain.NOTICE, 1);
        assertEquals(1, r.invalidCount());
        assertTrue(r.rejected().get(0).errors().get(0).contains("domain"));
    }

    @Test
    void 예약_추가_검사를_적용한다() {
        byte[] raw = array(
                booking("b1", 540, 600, 10, 600, 660, "[\"EXTEND\",\"BOOK\"]"),
                booking("b2", 540, 600, 10, 590, 660, "[\"EXTEND\",\"BOOK\"]"), // 최초 구간 겹침
                booking("b3", 1400, 1430, 20, 0, 60, "[\"BOOK\",\"EXTEND\"]"), // 연장 후 1450
                booking("b4", 540, 600, 10, 600, 660, "[\"BOOK\",\"EXTEND\"]"));
        ImportReport r = ProposalImporter.read(raw, Domain.BOOKING, 4);
        assertEquals(2, r.valid().size());
        assertEquals(2, r.invalidCount());
        assertEquals(List.of(2, 3), r.rejected().stream().map(Rejected::index).toList());
    }

    @Test
    void 저장할_때_원본을_바이트_그대로_보관하고_입력을_하나씩_나눈다(@TempDir Path dir) throws Exception {
        byte[] raw = array(notice("c1", "N01", S3, "\"S01\"", "\"S01\""),
                notice("c2", "N01", S3, "\"S01\"", "\"S01\""), "42");
        ImportReport r = ProposalImporter.read(raw, Domain.NOTICE, 3);
        List<Path> files = ProposalImporter.write(dir, raw, r);
        assertArrayEquals(raw, Files.readAllBytes(dir.resolve("proposal.original.json")));
        assertEquals(1, files.size());
        assertTrue(NoticeCaseParser.parse(Files.readString(files.get(0))).ok());
        String manifest = Files.readString(dir.resolve("import.json"));
        assertTrue(manifest.contains("\"originalSha256\""), manifest);
        assertTrue(manifest.contains("\"DUPLICATE\""), manifest);
        assertTrue(manifest.contains("\"INVALID\""), manifest);
    }

    @Test
    void 공개_예시_네_개는_각_도메인에서_유효하다() throws Exception {
        Path ex = Path.of(System.getProperty("mergeguard.examples", "../examples"));
        byte[] notice = array(Files.readString(ex.resolve("notice-overlap.json")),
                Files.readString(ex.resolve("notice-disjoint.json")));
        byte[] booking = array(Files.readString(ex.resolve("booking-overlap.json")),
                Files.readString(ex.resolve("booking-boundary.json")));
        assertEquals(2, ProposalImporter.read(notice, Domain.NOTICE, 2).valid().size());
        assertEquals(2, ProposalImporter.read(booking, Domain.BOOKING, 2).valid().size());
    }
}
