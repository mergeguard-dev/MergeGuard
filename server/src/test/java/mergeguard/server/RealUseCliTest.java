package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 예제가 아닌 저장소를 등록하는 길: 저장소에 MergeGuard 코드가 없고, id와 폴더를 적지 않아도 된다. */
class RealUseCliTest {
    @TempDir
    Path tmp;
    String out = "";

    /** 연결 코드 주소(featuresPath, resetPath) 없이, 기능은 소스 파일로 구분하는 연결 파일. */
    static String adapter(String couponFile) {
        return """
                {"schemaVersion":1,
                 "features":[{"name":"COUPON","whenFile":"%s"}],
                 "steps":[{"name":"order","method":"POST","path":"/orders","body":{"id":"$id"}},
                          {"name":"coupon","feature":"COUPON","method":"POST","path":"/orders/{id}/coupon"}],
                 "observe":[{"name":"orders","path":"/orders"}],
                 "inputSchema":{"type":"object","required":["id"]},
                 "exampleInput":{"caseId":"ex","domain":"custom","values":{"id":"O1"}}}""".formatted(couponFile);
    }

    int cli(Path cwd, String... args) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int code = new Cli(tmp.resolve("projects"), cwd, "http://127.0.0.1:1", new PrintStream(b, true, StandardCharsets.UTF_8))
                .run(args, null);
        out = b.toString(StandardCharsets.UTF_8);
        return code;
    }

    Path repo(String name, String couponFile) throws Exception {
        Path repo = TestRepos.orders(tmp.resolve(name));
        Files.createDirectories(repo.resolve("mergeguard"));
        Files.writeString(repo.resolve("mergeguard/adapter.json"), adapter(couponFile));
        return repo;
    }

    @Test
    void 저장소_폴더에서_인자_없이_등록하면_폴더_이름이_id가_된다() throws Exception {
        Path repo = repo("My Shop_Api", "src/main/java/Coupon.java");
        assertEquals(0, cli(repo, "register"), out);
        assertTrue(out.contains("등록했습니다: my-shop-api"), out);
        assertTrue(out.contains("저장소 코드 변경 없이 연결"), out);
        assertTrue(out.contains("기능 1개를 소스 파일로 구분"), out);
        assertTrue(out.contains("mergeguard try my-shop-api"), out);
        assertTrue(Files.isRegularFile(tmp.resolve("projects/my-shop-api/adapter.json")));
    }

    @Test
    void 하위_폴더_프로젝트는_projectDir을_적으면_그_폴더의_빌드_파일로_준비를_확인한다() throws Exception {
        Path repo = repo("guides", "src/main/java/Coupon.java");
        Files.deleteIfExists(repo.resolve("gradlew"));
        Files.deleteIfExists(repo.resolve("pom.xml"));
        Files.writeString(Files.createDirectories(repo.resolve("complete")).resolve("pom.xml"), "<project/>");
        cli(repo, "register");
        cli(repo, "doctor", "guides");
        assertTrue(out.contains("하위 폴더 complete") && out.contains("\"projectDir\": \"complete\""), out);

        Path file = repo.resolve("mergeguard/adapter.json");
        Files.writeString(file, Files.readString(file).replaceFirst("\\{", "{\"projectDir\":\"complete\","));
        cli(repo, "register");
        cli(repo, "doctor", "guides");
        assertTrue(out.contains("complete 폴더에 Maven 프로젝트"), out);

        Files.writeString(file, Files.readString(file).replace("\"complete\"", "\"nowhere\""));
        cli(repo, "register");
        cli(repo, "doctor", "guides");
        assertTrue(out.contains("projectDir(nowhere) 폴더에 gradlew도 pom.xml도 없습니다"), out);
    }

    @Test
    void 인자_하나는_폴더가_있으면_폴더로_없으면_id로_읽는다() throws Exception {
        Path repo = repo("shop", "src/main/java/Coupon.java");
        assertEquals(0, cli(tmp, "register", "shop"), out);
        assertTrue(out.contains("등록했습니다: shop → " + repo), out);
        assertEquals(0, cli(repo, "register", "other-name"), out);
        assertTrue(out.contains("등록했습니다: other-name → " + repo), out);
    }

    @Test
    void 저장소_밖의_연결_파일로_등록한_뒤에는_다시_적지_않아도_된다() throws Exception {
        Path repo = TestRepos.orders(tmp.resolve("clean"));
        Path outside = Files.writeString(tmp.resolve("adapter.json"), adapter("src/main/java/Coupon.java"));
        assertEquals(1, cli(repo, "register", "--adapter", "nowhere.json"), out);
        assertTrue(out.contains("연결 파일이 없습니다"), "적은 파일이 없으면 등록하지 않는다: " + out);
        assertFalse(Files.exists(tmp.resolve("projects/clean")));
        assertEquals(0, cli(repo, "register", "--adapter", outside.toString()), out);
        assertEquals(0, cli(repo, "register"), out);
        assertFalse(Files.exists(repo.resolve("mergeguard")), "저장소에는 아무것도 만들지 않는다");
    }

    @Test
    void 어느_브랜치에도_없는_파일을_가리키는_기능은_점검이_알려_준다() throws Exception {
        Path repo = repo("typo", "src/main/java/Cupon.java");
        assertEquals(0, cli(repo, "register"), out);
        assertTrue(out.contains("필요 features") && out.contains("COUPON → src/main/java/Cupon.java"), out);
        assertEquals(2, cli(repo, "doctor", "typo"), out);
    }

    @Test
    void Maven_저장소도_빌드_도구_점검을_통과한다() throws Exception {
        Path repo = repo("mvn-shop", "src/main/java/Coupon.java");
        TestRepos.git(repo, "rm", "-q", "gradlew");
        Files.writeString(repo.resolve("pom.xml"), "<project/>\n");
        assertEquals(0, cli(repo, "register"), out);
        assertTrue(out.contains("정상 gradle: Maven 프로젝트"), out);
        Files.delete(repo.resolve("pom.xml"));
        cli(repo, "doctor", "mvn-shop");
        assertTrue(out.contains("필요 gradle") && out.contains("pom.xml"), out);
    }

    @Test
    void 연결_시험은_등록과_예시_입력이_있어야_한다() throws Exception {
        assertEquals(64, cli(tmp, "try"), out);
        assertEquals(1, cli(tmp, "try", "nope"), out);
        assertTrue(out.contains("등록되지 않은 프로젝트"), out);
        Path repo = TestRepos.orders(tmp.resolve("noexample"));
        Path a = Files.writeString(tmp.resolve("a.json"),
                adapter("src/main/java/Coupon.java").replaceFirst(",\\s*\"exampleInput\".*", "}"));
        assertEquals(0, cli(repo, "register", "--adapter", a.toString()), out);
        assertEquals(1, cli(repo, "try", "noexample"), out);
        assertTrue(out.contains("exampleInput"), out);
    }

    @Test
    void 함께_띄울_서비스의_이미지가_없으면_직접_받으라고_알려_준다() throws Exception {
        Path repo = TestRepos.orders(tmp.resolve("with-db"));
        Path a = Files.writeString(tmp.resolve("db.json"), adapter("src/main/java/Coupon.java").replaceFirst("\\{",
                "{\"env\":{\"DB_URL\":\"jdbc:postgresql://db:5432/app\"},"
                        + "\"services\":[{\"name\":\"db\",\"image\":\"mergeguard-test/no-such-image:0\",\"port\":5432}],"));
        assertEquals(0, cli(repo, "register", "--adapter", a.toString()), out);
        assertTrue(out.contains("필요 services") && out.contains("mergeguard-test/no-such-image:0") && out.contains("docker pull"), out);
    }

    @Test
    void 직접_쓴_규칙을_초안으로_넣되_승인_전에는_판정에_쓰지_않는다() throws Exception {
        Path repo = repo("hand-rules", "src/main/java/Coupon.java");
        assertEquals(0, cli(repo, "register"), out);
        Path rules = Files.writeString(tmp.resolve("r.json"), """
                {"requirement":"결제 금액은 0보다 작아질 수 없다",
                 "rule":{"id":"PAY_NOT_NEGATIVE","title":"결제 금액","type":"each","table":"orders","subject":["id"],
                         "field":"payable","op":">=","right":0}}""");
        assertEquals(0, cli(tmp, "draft-rule", "hand-rules", rules.toString()), out);
        assertTrue(out.contains("초안 PAY_NOT_NEGATIVE") && out.contains("approve-rule hand-rules"), out);
        cli(tmp, "doctor", "hand-rules");
        assertTrue(out.contains("필요 rules"), "초안만으로는 승인된 규칙이 아니다: " + out);
        // 연결 파일에 없는 표를 가리키면 거절한다.
        Files.writeString(rules, Files.readString(rules).replace("\"orders\"", "\"nope\"").replace("PAY_NOT", "PAY2_NOT"));
        assertEquals(1, cli(tmp, "draft-rule", "hand-rules", rules.toString()), out);
        assertEquals(64, cli(tmp, "draft-rule", "hand-rules"), out);
    }

    @Test
    void 기존_파일_안의_글자로_기능을_구분할_때_어느_브랜치에도_없는_글자면_알려_준다() throws Exception {
        Path repo = repo("text-feature", "src/main/java/Coupon.java");
        Path adapter = repo.resolve("mergeguard/adapter.json");
        String base = Files.readString(adapter);
        Files.writeString(adapter, base.replace("Coupon.java\"}", "Coupon.java\",\"whenText\":\"int other\"}"));
        assertEquals(0, cli(repo, "register"), out);
        assertTrue(out.contains("정상 features"), out);
        Path typo = TestRepos.orders(tmp.resolve("text-typo"));
        Files.createDirectories(typo.resolve("mergeguard"));
        Files.writeString(typo.resolve("mergeguard/adapter.json"), base.replace("Coupon.java\"}", "Coupon.java\",\"whenText\":\"no such text\"}"));
        cli(typo, "register");
        assertTrue(out.contains("whenText 오타 확인") && out.contains("no such text"), out);
    }

    @Test
    void 소스에서_API_주소를_찾아_연결_파일_뼈대를_만든다() throws Exception {
        Path repo = TestRepos.orders(tmp.resolve("scaffold"));
        Path pkg = Files.createDirectories(repo.resolve("src/main/java/com/acme/loan"));
        Files.writeString(pkg.resolve("LoanController.java"), """
                package com.acme.loan;
                @RestController
                @RequestMapping("/api/v1/loans")
                public class LoanController {
                    @PostMapping
                    public Loan checkout(@RequestBody Checkout req) { return null; }
                    @PostMapping("/{id:\\d+}/return")
                    public Loan giveBack(@PathVariable long id) { return null; }
                    @GetMapping
                    public Page<Loan> list() { return null; }
                    @GetMapping("/{id}")
                    public Loan one(@PathVariable long id) { return null; }
                    @DeleteMapping(path = "/{id}")
                    public void remove(@PathVariable long id) { }
                }
                """);
        Files.writeString(pkg.resolve("PageController.java"), """
                package com.acme.loan;
                @Controller
                public class PageController {
                    @GetMapping("/loans.html")
                    public String page() { return "loans"; }
                    @GetMapping({ "/vets" })
                    public @ResponseBody Vets vets() { return null; }
                }
                """);
        assertEquals(0, cli(repo, "init"), out);
        assertTrue(out.contains("찾은 API 주소 6개") && out.contains("화면용 주소 1개는 뺌"), out);
        assertTrue(out.contains("POST   /api/v1/loans/{id}/return"), out);
        Path file = repo.resolve("mergeguard/adapter.json");
        mergeguard.verdict.ParseResult<mergeguard.custom.Adapter> a = mergeguard.custom.Adapter.parse(Files.readString(file));
        assertTrue(a.ok(), "뼈대는 그대로 형식 검사를 통과한다: " + a.errors());
        assertEquals(List.of("loans", "vets"), a.value().observe().stream().map(o -> o.name()).toList());
        assertEquals(List.of("post_loans", "post_return", "delete_loans"), a.value().steps().stream().map(st -> st.name()).toList());
        assertEquals(0, cli(repo, "register"), "뼈대 그대로 등록까지는 된다: " + out);
        // 등록은 되지만, 내용이 빈 뼈대를 "정상"으로 보여 주지 않는다.
        assertTrue(out.contains("작성 필요") && !out.contains("연결 파일 정상") && !out.contains("예시 입력 정상"), out);
        assertTrue(cli(repo, "doctor", "scaffold") != 0, out);
        assertTrue(out.contains("작성 필요"), out);
        // 본문과 입력 형식을 채우면 풀린다.
        Path registered = tmp.resolve("projects/scaffold/adapter.json");
        String filled = Files.readString(file)
                .replaceFirst("\\\"body\\\" : \\{ \\}", "\"body\" : { \"member\" : \"\\$member\" }")
                .replace("\"inputSchema\" : {", "\"inputSchema\" : { \"required\" : [ \"member\" ], \"properties\" : { \"member\" : { \"type\" : \"string\", \"maxLength\" : 20 } },")
                .replace("\"values\" : {", "\"values\" : { \"member\" : \"m1\",");
        Files.writeString(file, filled);
        assertEquals(0, cli(repo, "register"), out);
        assertTrue(Files.exists(registered) && out.contains("연결 파일 정상") && !out.contains("작성 필요"), out);
        // 이미 있으면 덮어쓰지 않는다.
        String before = Files.readString(file);
        assertEquals(1, cli(repo, "init"), out);
        assertEquals(before, Files.readString(file));
        // JSON API가 없는 저장소.
        Path html = TestRepos.orders(tmp.resolve("scaffold-html"));
        Path hp = Files.createDirectories(html.resolve("src/main/java/web"));
        Files.writeString(hp.resolve("C.java"), "@Controller class C { @GetMapping(\"/a\") String a() { return \"a\"; } }");
        assertEquals(1, cli(html, "init"), out);
        assertTrue(out.contains("JSON API만 점검") && !Files.exists(html.resolve("mergeguard/adapter.json")), out);
    }

    @Test
    void 점검_진행_줄은_서버의_상태_이름_대신_읽을_수_있는_말로_쓴다() {
        String line = Cli.progressLine(tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree("{\"BASE\":\"observed\",\"A\":\"running\",\"B\":\"pending\",\"MERGED\":\"finished\"}"));
        assertEquals("BASE 관측 완료 | A 빌드·실행 중 | B 대기 | MERGED 관측 없이 끝남", line);
    }

    @Test
    void 등록한_프로젝트를_목록으로_보여_준다() throws Exception {
        assertEquals(0, cli(tmp, "list"), out);
        assertTrue(out.contains("등록한 프로젝트가 없습니다"), out);
        Path repo = repo("listed", "src/main/java/Coupon.java");
        assertEquals(0, cli(repo, "register"), out);
        assertEquals(0, cli(tmp, "list"), out);
        assertTrue(out.contains("listed") && out.contains(repo.toString()), out);
    }

    @Test
    void 없는_프로젝트로_점검하면_입력이_아니라_프로젝트를_틀렸다고_알린다() throws Exception {
        assertEquals(1, cli(tmp, "check", "nope", "a", "b"), out);
        assertTrue(out.contains("등록되지 않은 프로젝트입니다: nope"), out);
        assertTrue(out.contains("mergeguard register"), out);
        assertFalse(out.contains("예시 입력"), out);
        Path repo = repo("known", "src/main/java/Coupon.java");
        assertEquals(0, cli(repo, "register"), out);
        // 등록할 때 쓰이는 파일이 어느 것인지 알린다
        assertTrue(out.contains("점검은 이 사본으로 합니다"), out);
        assertEquals(1, cli(tmp, "check", "nope", "a", "b"), out);
        assertTrue(out.contains("등록된 프로젝트: known"), out);
    }

    @Test
    void 터미널_점검은_서버가_꺼져_있으면_위반과_다른_종료_코드로_알린다() throws Exception {
        Path repo = repo("offline", "src/main/java/Coupon.java");
        assertEquals(0, cli(repo, "register"), out);
        assertEquals(3, cli(tmp, "check", "offline", "feature/coupon", "feature/point"), out);
        assertTrue(out.contains("서버에 연결할 수 없습니다"), out);
        // 오류 아래에 그 코드의 안내가 붙는다. 서버가 꺼져 있으니 열리지 않을 화면 주소는 붙이지 않는다
        assertTrue(out.contains("왜 생겼나: 터미널 명령이 MergeGuard 서버에 연결하지 못했습니다"), out);
        assertTrue(out.contains("mergeguard start"), out);
        assertFalse(out.contains("/#/help/errors/"), out);
        assertEquals(64, cli(tmp, "check", "offline", "feature/coupon"), out);
    }

    @Test
    void 폴더_이름을_id_규칙에_맞게_바꾼다() throws IOException {
        assertEquals("my-shop-api", Cli.defaultId(Path.of("/x/My Shop_Api")));
        assertEquals("shop2", Cli.defaultId(Path.of("/x/2024-shop2")));
        assertEquals("a".repeat(40), Cli.defaultId(Path.of("/x/" + "a".repeat(60))));
    }

    @Test
    void 연결_파일이_없어도_등록하고_화면에서_채우라고_알린다() throws Exception {
        Path repo = TestRepos.orders(tmp.resolve("bare"));
        assertEquals(0, cli(repo, "register"), out);
        assertTrue(out.contains("등록했습니다: bare") && out.contains("http://127.0.0.1:1/#/projects/bare"), out);
        assertTrue(out.contains("/mergeguard:setup") && out.contains("필요 adapter"), out);
        assertFalse(out.contains("mergeguard try"), "아직 할 수 없는 연결 시험은 권하지 않는다: " + out);
        ProjectRegistry.Project p = new ProjectRegistry(List.of(), tmp.resolve("projects")).find("bare").orElseThrow();
        assertEquals("none", new CustomProjects().adapterState(p).get("source"));
        assertFalse(Files.exists(repo.resolve("mergeguard")), "저장소에는 아무것도 만들지 않는다");

        // 승인 전의 AI 초안은 다시 등록해도 AI 초안이다
        tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
        new CustomProjects().proposeAdapter(p, json.readTree(adapter("src/main/java/Coupon.java")), json.readTree("{\"tool\":\"t\"}"), null);
        assertEquals("ai-draft", new CustomProjects().adapterState(p).get("source"));
        assertEquals(0, cli(repo, "register"), out);
        assertEquals("ai-draft", new CustomProjects().adapterState(p).get("source"));
    }

    @Test
    void 등록할_때_저장소의_규칙_파일을_알리고_초안으로만_넣는다() throws Exception {
        Path repo = repo("ruled", "src/main/java/Coupon.java");
        Path rules = repo.resolve("mergeguard/rules.json");
        String good = "{\"requirement\":\"주문 번호는 하나뿐이다\",\"rule\":{\"id\":\"ONE_ORDER\",\"title\":\"주문 번호 중복 없음\",\"type\":\"unique\",\"table\":\"orders\",\"by\":[\"id\"]}}";
        Files.writeString(rules, "[" + good + "," + good.replace("ONE_ORDER", "BAD_TABLE").replace("\"orders\"", "\"nowhere\"") + "]");
        assertEquals(0, cli(repo, "register"), out);
        assertTrue(out.contains("mergeguard/rules.json (새 규칙 2개)"), out);

        ProjectRegistry.Project p = new ProjectRegistry(List.of(), tmp.resolve("projects")).find("ruled").orElseThrow();
        CustomProjects custom = new CustomProjects();
        List<RepoRules.Refused> refused = custom.draftRepoRules(p);
        assertEquals(List.of("BAD_TABLE"), refused.stream().map(RepoRules.Refused::id).toList());
        assertEquals("[]", custom.approved(p), "승인 전에는 판정에 쓰지 않는다");
        assertEquals("repo", custom.rules(p).path("rules").get(0).path("draftedBy").path("tool").asString());

        // 사람이 내린 결정은 저장소의 파일이 바꾸지 못하고, 다시 권하지도 않는다
        Files.writeString(rules, good.replace("주문 번호 중복 없음", "다른 제목"));
        assertEquals(List.of(), custom.repoRules(p).fresh());
        assertEquals("NO_REPO_RULES", org.junit.jupiter.api.Assertions.assertThrows(ApiException.class, () -> custom.draftRepoRules(p)).code());

        Files.writeString(rules, "{ 깨진");
        assertTrue(custom.repoRules(p).problem().contains("JSON"), String.valueOf(custom.repoRules(p)));
        // 저장소 밖을 가리키는 링크는 읽지 않는다
        Files.delete(rules);
        Files.createSymbolicLink(rules, Files.writeString(tmp.resolve("outside.json"), "[" + good.replace("ONE_ORDER", "OUTSIDE") + "]"));
        assertEquals(null, custom.repoRules(p).view());
    }

    @Test
    void 하위_폴더나_모듈의_소스에서도_뼈대를_만든다() throws Exception {
        String api = "@RestController class C { @GetMapping(\"/items\") Object a() { return 1; } @PostMapping(\"/items\") void b(@RequestBody Item i) {} }";
        // 맨 위에서 빌드하는 여러 모듈. 패키지 이름이 build여도 읽는다
        Path multi = TestRepos.orders(tmp.resolve("multi"));
        Files.writeString(Files.createDirectories(multi.resolve("app/src/main/java/com/build")).resolve("C.java"), api);
        assertEquals(0, cli(multi, "init"), out);
        assertTrue(out.contains("찾은 API 주소 2개") && !Files.readString(multi.resolve("mergeguard/adapter.json")).contains("projectDir"), out);

        // 하위 폴더 둘. 주소가 있는 폴더가 하나뿐이면 그것으로 정한다
        Path guide = TestRepos.orders(tmp.resolve("guide"));
        Files.delete(guide.resolve("gradlew"));
        for (String d : List.of("initial", "complete")) {
            Files.writeString(Files.createDirectories(guide.resolve(d)).resolve("gradlew"), "#!/bin/sh\n");
        }
        Files.writeString(Files.createDirectories(guide.resolve("complete/src/main/java/x")).resolve("C.java"), api);
        assertEquals(0, cli(guide, "init"), out);
        Path file = guide.resolve("mergeguard/adapter.json");
        assertEquals("complete", mergeguard.custom.Adapter.parse(Files.readString(file)).value().projectDir());
        assertEquals(0, cli(guide, "register"), out);
        assertTrue(out.contains("complete 폴더에 Gradle Wrapper 있음"), out);

        // 둘 다 있으면 섞지 않고 고르게 한다
        Files.delete(file);
        Files.writeString(Files.createDirectories(guide.resolve("initial/src/main/java/x")).resolve("C.java"), api);
        assertEquals(1, cli(guide, "init"), out);
        assertTrue(out.contains("complete, initial") && out.contains("--project-dir complete") && !Files.exists(file), out);
        assertEquals(0, cli(guide, "init", "--project-dir", "initial/"), out);
        assertEquals("initial", mergeguard.custom.Adapter.parse(Files.readString(file)).value().projectDir());
        assertTrue(out.contains("찾은 API 주소 2개"), out);
    }
}
