package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** 화면이나 터미널에서 만든 연결 파일과 승인한 규칙을 GitHub Action이 읽는 저장소 파일로 내보내기. */
class CiExportTest {
    static final JsonMapper JSON = JsonMapper.builder().build();
    @TempDir
    Path tmp;
    String out = "";

    int cli(Path cwd, String... args) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int code = new Cli(tmp.resolve("projects"), cwd, "http://127.0.0.1:1", new PrintStream(b, true, StandardCharsets.UTF_8))
                .run(args, null);
        out = b.toString(StandardCharsets.UTF_8);
        return code;
    }

    ProjectRegistry.Project project(String id) {
        return new ProjectRegistry(List.of(), tmp.resolve("projects")).find(id).orElseThrow();
    }

    static JsonNode rule(String id) {
        return JSON.readTree("""
                {"id":"%s","title":"결제 금액","type":"each","table":"orders","subject":["id"],"field":"payable","op":">=","right":0}"""
                .formatted(id));
    }

    /** 저장소 밖의 연결 파일로 등록하고(저장소에는 mergeguard 폴더가 없다) 규칙 둘을 넣어 하나만 승인한다. */
    Path registered(String id) throws Exception {
        Path repo = TestRepos.orders(tmp.resolve(id));
        Path adapter = Files.writeString(tmp.resolve(id + "-adapter.json"), RealUseCliTest.adapter("src/main/java/Coupon.java"));
        assertEquals(0, cli(repo, "register", id, ".", "--adapter", adapter.toString()), out);
        CustomProjects custom = new CustomProjects();
        ObjectNode by = JSON.createObjectNode().put("tool", "screen").putNull("model");
        custom.draft(project(id), "결제 금액은 0보다 작아질 수 없다", rule("PAY_NOT_NEGATIVE"), by);
        custom.draft(project(id), "아직 읽어 보지 않은 초안", rule("NOT_YET"), by);
        custom.decide(project(id), "PAY_NOT_NEGATIVE", new Decision("adopted", "tester", "web", null));
        return repo;
    }

    @Test
    void 저장한_상황도_저장소의_inputs_폴더로_내보낸다() throws Exception {
        Path repo = registered("shop");
        ProjectRegistry.Project p = project("shop");
        JsonNode input = JSON.readTree("{\"caseId\":\"coupon twice\",\"steps\":[]}");
        SavedInputs.Saved saved = new SavedInputs(p.dir()).save(p, input);
        assertEquals("coupon-twice", saved.name());
        assertEquals(0, cli(tmp, "export", "shop"), out);
        Path file = repo.resolve("mergeguard/inputs/coupon-twice.json");
        assertTrue(Files.isRegularFile(file), out);
        assertEquals(input, JSON.readTree(Files.readString(file)));
        assertTrue(out.contains("mergeguard/inputs/coupon-twice.json"), out);
    }

    @Test
    void 승인한_규칙만_Action이_읽는_모양으로_저장소에_쓴다() throws Exception {
        Path repo = registered("shop");
        assertEquals(0, cli(tmp, "export", "shop"), out);
        assertTrue(out.contains("승인한 규칙 1개") && out.contains("초안 1개는 넣지 않았습니다"), out);
        assertEquals(RealUseCliTest.adapter("src/main/java/Coupon.java"), Files.readString(repo.resolve("mergeguard/adapter.json")));
        JsonNode rules = JSON.readTree(Files.readString(repo.resolve("mergeguard/rules.json")));
        assertEquals(1, rules.size(), "승인하지 않은 초안은 내보내지 않는다");
        assertEquals("결제 금액은 0보다 작아질 수 없다", rules.get(0).path("requirement").asString());
        assertEquals(rule("PAY_NOT_NEGATIVE"), rules.get(0).path("rule"));
        assertEquals(List.of("requirement", "rule"), List.copyOf(rules.get(0).propertyNames()), "결정 기록은 붙이지 않는다");
        assertFalse(Files.exists(repo.resolve(".github")), "--workflow 없이는 워크플로를 만들지 않는다");
        assertTrue(out.contains("--workflow"), out);

        // 내보낸 파일은 Action이 하듯 다른 등록에 그대로 다시 넣을 수 있다.
        assertEquals(0, cli(repo, "register", "shop-ci", "."), out);
        assertEquals(0, cli(repo, "draft-rule", "shop-ci", "mergeguard/rules.json"), out);
        assertTrue(out.contains("초안 PAY_NOT_NEGATIVE"), out);
    }

    @Test
    void 저장소의_파일이_다르면_쓰지_않고_force를_줘야_덮어쓴다() throws Exception {
        Path repo = registered("shop");
        Files.createDirectories(repo.resolve("mergeguard"));
        Files.writeString(repo.resolve("mergeguard/rules.json"), "[]\n");
        assertEquals(1, cli(tmp, "export", "shop"), out);
        assertTrue(out.contains("mergeguard/rules.json") && out.contains("--force"), out);
        assertEquals("[]\n", Files.readString(repo.resolve("mergeguard/rules.json")));
        assertFalse(Files.exists(repo.resolve("mergeguard/adapter.json")), "하나라도 다르면 아무것도 쓰지 않는다");
        assertEquals(0, cli(tmp, "export", "shop", "--force"), out);
        assertTrue(Files.readString(repo.resolve("mergeguard/rules.json")).contains("PAY_NOT_NEGATIVE"));
        // 같은 내용이면 다시 해도 된다.
        assertEquals(0, cli(tmp, "export", "shop"), out);
        assertTrue(out.contains("같음"), out);
    }

    @Test
    void workflow를_주면_예시를_만들되_있는_것은_건드리지_않는다() throws Exception {
        Path repo = registered("shop");
        assertEquals(0, cli(tmp, "export", "shop", "--workflow"), out);
        String wf = Files.readString(repo.resolve(".github/workflows/mergeguard.yml"));
        assertTrue(wf.contains("fetch-depth: 0") && wf.contains("uses: mergeguard-dev/MergeGuard@main") && wf.contains("pull-requests: write"), wf);
        Files.writeString(repo.resolve(".github/workflows/mergeguard.yml"), "mine\n");
        assertEquals(0, cli(tmp, "export", "shop", "--workflow", "--force"), out);
        assertEquals("mine\n", Files.readString(repo.resolve(".github/workflows/mergeguard.yml")));
    }

    @Test
    void 릴리스한_판이면_워크플로를_그_태그로_고정한다() {
        assertTrue(CiExport.workflow("0.11.0").contains("MergeGuard@v0.11.0\n"));
        assertTrue(CiExport.workflow("0.12.0-dev.7").contains("MergeGuard@v0.12.0\n"));
        assertTrue(CiExport.workflow("dev").contains("MergeGuard@main\n"));
        assertTrue(CiExport.workflow("0.15.0").contains("\n  merge_group:"), "병합 큐에서도 돈다");
        assertTrue(CiExport.workflow("0.15.0").contains("\n  pull_request:\n"));
    }

    @Test
    void 승인한_규칙이_없으면_내보내지_않고_이유를_말한다() throws Exception {
        Path repo = TestRepos.orders(tmp.resolve("bare"));
        Path adapter = Files.writeString(tmp.resolve("a.json"), RealUseCliTest.adapter("src/main/java/Coupon.java"));
        assertEquals(0, cli(repo, "register", "bare", ".", "--adapter", adapter.toString()), out);
        assertEquals(1, cli(tmp, "export", "bare"), out);
        assertTrue(out.contains("승인한 규칙이 없습니다"), out);
        assertFalse(Files.exists(repo.resolve("mergeguard")));
        ApiException e = assertThrows(ApiException.class, () -> CiExport.build(new CustomProjects(), project("bare"), "dev"));
        assertEquals("EXPORT_NOT_READY", e.code());
        assertEquals(64, cli(tmp, "export"), out);
        assertEquals(1, cli(tmp, "export", "nope"), out);
    }

    @Test
    void 받아_온_저장소에는_쓰지_않고_직접_복제한_폴더를_받는다() throws Exception {
        Path repo = registered("shop");
        Path meta = tmp.resolve("projects/shop/project.json");
        ObjectNode n = (ObjectNode) JSON.readTree(meta.toFile());
        Files.writeString(meta, JSON.writeValueAsString(n.put("origin", "https://github.com/example/shop")));
        assertEquals(1, cli(tmp, "export", "shop"), out);
        assertTrue(out.contains("받아 온 저장소"), out);
        assertEquals(1, cli(tmp, "export", "shop", repo.toString()), out);
        assertFalse(Files.exists(repo.resolve("mergeguard")), "받아 온 저장소는 바꾸지 않는다");
        Path mine = TestRepos.orders(tmp.resolve("my-clone"));
        assertEquals(0, cli(tmp, "export", "shop", mine.toString()), out);
        assertTrue(Files.isRegularFile(mine.resolve("mergeguard/rules.json")));
    }
}
