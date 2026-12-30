package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AdapterScanTest {
    private static final String CONTROLLER = """
            package shop;
            import org.springframework.web.bind.annotation.*;
            @RestController
            @RequestMapping("/api/products")
            class ProductController {
                @GetMapping
                java.util.List<Product> all() { return null; }
                @PostMapping
                Product add(@Valid @RequestBody AddRequest req) { return null; }
            %s}
            """;

    @Test
    void 모든_브랜치에서_주소를_찾고_한쪽에만_있는_주소에는_기능_구분을_제안한다(@TempDir Path dir) throws Exception {
        Path src = Files.createDirectories(dir.resolve("src/main/java/shop"));
        TestRepos.git(dir, "init", "-q", "-b", "main");
        Files.writeString(src.resolve("ProductController.java"), CONTROLLER.formatted(""));
        Files.writeString(src.resolve("AddRequest.java"),
                "package shop;\nrecord AddRequest(@NotBlank String id, int stock, java.math.BigDecimal price, java.util.List<String> tags, boolean active) {}\n");
        TestRepos.git(dir, "add", ".");
        TestRepos.git(dir, "commit", "-q", "-m", "base");
        // 한 브랜치는 기존 파일에 주소를 더하고, 다른 브랜치는 새 파일을 더한다
        TestRepos.git(dir, "switch", "-q", "-c", "feature/cancel", "main");
        Files.writeString(src.resolve("ProductController.java"), CONTROLLER.formatted(
                "    @PostMapping(\"/{id}/cancel\")\n    Product cancel(@PathVariable String id, @RequestBody CancelBody body) { return null; }\n"
                        + "    static class CancelBody {\n        private int quantity;\n        private String reason = \"none\";\n        static final int MAX = 3;\n        public int getQuantity() { return quantity; }\n    }\n"));
        TestRepos.git(dir, "commit", "-qam", "cancel");
        TestRepos.git(dir, "switch", "-q", "-c", "feature/confirm", "main");
        Files.writeString(src.resolve("ConfirmController.java"),
                "package shop;\n@RestController\nclass ConfirmController {\n    @PutMapping(path = \"/api/products/{id}/confirm\")\n    void confirm(@PathVariable String id) {}\n}\n");
        TestRepos.git(dir, "add", ".");
        TestRepos.git(dir, "commit", "-q", "-m", "confirm");
        TestRepos.git(dir, "switch", "-q", "main");

        AdapterScan.Result r = AdapterScan.scan(dir, List.of("feature/cancel", "feature/confirm", "main"), null);
        assertEquals(List.of(), r.projectDirs());

        assertEquals(List.of("GET /api/products", "POST /api/products", "POST /api/products/{id}/cancel", "PUT /api/products/{id}/confirm"),
                r.endpoints().stream().map(e -> e.method() + " " + e.path()).sorted().toList());
        AdapterScan.Found add = find(r, "POST /api/products");
        assertEquals(3, add.branches().size());
        assertNull(add.feature());
        assertEquals(List.of("id:string", "stock:integer", "price:number", "tags:array", "active:boolean"),
                add.body().stream().map(f -> f.name() + ":" + f.kind()).toList());

        // 기존 파일에 더한 주소: 파일은 다른 브랜치에도 있으므로 그 주소의 글자로 가른다
        AdapterScan.Found cancel = find(r, "POST /api/products/{id}/cancel");
        assertEquals(List.of("feature/cancel"), cancel.branches());
        assertEquals("src/main/java/shop/ProductController.java", cancel.feature().whenFile());
        assertEquals("/{id}/cancel", cancel.feature().whenText());
        assertEquals(List.of("quantity:integer", "reason:string"), cancel.body().stream().map(f -> f.name() + ":" + f.kind()).toList());

        // 새 파일로 더한 주소: 파일이 있는지만 보면 된다
        AdapterScan.Found confirm = find(r, "PUT /api/products/{id}/confirm");
        assertNotNull(confirm.feature());
        assertEquals("src/main/java/shop/ConfirmController.java", confirm.feature().whenFile());
        assertNull(confirm.feature().whenText());
        assertTrue(confirm.body().isEmpty());
        // 작업 폴더는 그대로 main이다(체크아웃하지 않는다)
        assertTrue(Files.notExists(src.resolve("ConfirmController.java")));
    }

    @Test
    void 코틀린_데이터_클래스의_필드도_읽는다() {
        assertEquals(List.of("id:string", "count:integer", "note:string"),
                AdapterScaffold.fields("Req", "data class Req(val id: String, @field:Min(1) val count: Int = 1, var note: String?)").stream()
                        .map(f -> f.name() + ":" + f.kind()).toList());
    }

    @Test
    void 연결_시험의_글에서_관측한_표와_필드를_읽는다() {
        String output = AutoSetup.withoutJvmNotes(String.join("\n",
                "Picked up JAVA_TOOL_OPTIONS: -Dx=y",
                "연결 시험: feature/cancel-order (16d78fe)",
                "  요청   POST /api/products -> 201",
                "         (건너뜀) post_confirm: 이 브랜치에 없는 기능",
                "  관측   orders 1행",
                "         {\"id\":\"1\",\"productId\":\"1\",\"qty\":2,\"status\":\"CANCELLED\"}",
                "  관측   products 4행",
                "         {\"id\":\"1\",\"stock\":5}",
                "         {\"id\":\"2\",\"stock\":0,\"note\":\"x\"}",
                "  관측   empty 0행",
                "결과: 연결이 동작합니다."));
        assertTrue(output.startsWith("연결 시험"), output);
        tools.jackson.databind.JsonNode o = AutoSetup.observed(output);
        assertEquals(3, o.size());
        assertEquals("orders", o.get(0).path("table").asString());
        assertEquals("[\"id\",\"productId\",\"qty\",\"status\"]", o.get(0).path("fields").toString());
        assertEquals(4, o.get(1).path("count").asInt());
        assertEquals(2, o.get(1).path("rows").size());
        assertEquals("[\"id\",\"stock\",\"note\"]", o.get(1).path("fields").toString());
        assertEquals(0, o.get(2).path("rows").size());
    }

    private static AdapterScan.Found find(AdapterScan.Result r, String key) {
        return r.endpoints().stream().filter(e -> (e.method() + " " + e.path()).equals(key)).findFirst().orElseThrow();
    }

    private static String rest(String type, String path, String body) {
        return "package x;\n@RestController\nclass " + type + " {\n    @GetMapping(\"" + path + "\")\n    Object all() { return null; }\n    @PostMapping(\"" + path
                + "\")\n    void add(@RequestBody " + body + " r) {}\n}\n";
    }

    private static void write(Path root, String file, String text) throws Exception {
        Path f = root.resolve(file);
        Files.createDirectories(f.getParent());
        Files.writeString(f, text);
    }

    @Test
    void 맨_위에서_빌드하는_여러_모듈_저장소의_모듈_안도_읽는다(@TempDir Path dir) throws Exception {
        TestRepos.git(dir, "init", "-q", "-b", "main");
        write(dir, "pom.xml", "<project/>");
        write(dir, "app/pom.xml", "<project/>");
        write(dir, "app/src/main/java/x/OrderController.java", rest("OrderController", "/orders", "OrderRequest"));
        write(dir, "core/pom.xml", "<project/>");
        write(dir, "core/src/main/java/x/OrderRequest.java", "record OrderRequest(String id, int qty) {}");
        // 시험용 컨트롤러는 찾지 않는다
        write(dir, "app/src/test/java/x/FakeController.java", rest("FakeController", "/fake", "OrderRequest"));
        TestRepos.git(dir, "add", ".");
        TestRepos.git(dir, "commit", "-q", "-m", "base");

        AdapterScan.Result r = AdapterScan.scan(dir, List.of("main"), null);

        assertTrue(r.rootBuild());
        assertEquals(List.of(), r.projectDirs(), "모듈의 pom.xml은 따로 빌드하는 프로젝트가 아니다");
        assertEquals(List.of("GET /orders", "POST /orders"), r.endpoints().stream().map(e -> e.method() + " " + e.path()).toList());
        assertNull(find(r, "POST /orders").projectDir());
        assertEquals(List.of("id:string", "qty:integer"), find(r, "POST /orders").body().stream().map(f -> f.name() + ":" + f.kind()).toList());
    }

    @Test
    void 빌드_파일과_설정_파일에서_DB와_로그인과_환경_변수의_단서를_읽는다(@TempDir Path dir) throws Exception {
        TestRepos.git(dir, "init", "-q", "-b", "main");
        write(dir, "services/bank/gradlew", "");
        write(dir, "services/bank/build.gradle", "dependencies {\n implementation 'org.springframework.boot:spring-boot-starter-security'\n"
                + " runtimeOnly 'org.postgresql:postgresql'\n testRuntimeOnly 'com.h2database:h2'\n}\n");
        write(dir, "services/bank/src/main/resources/application.yml", "spring:\n  datasource:\n    url: ${DB_URL}\n    username: ${DB_USER:app}\n"
                + "server:\n  port: ${server.port.internal:8080}\n");
        write(dir, "services/bank/src/main/java/x/AccountController.java", rest("AccountController", "/accounts", "Object"));
        // 시험용 설정과 다른 프로젝트의 것은 섞지 않는다
        write(dir, "services/bank/src/test/resources/application.yml", "x: ${TEST_ONLY}\n");
        write(dir, "services/mail/gradlew", "");
        write(dir, "services/mail/build.gradle", "dependencies {\n implementation 'org.springframework.boot:spring-boot-starter-data-redis'\n}\n");
        TestRepos.git(dir, "add", ".");
        TestRepos.git(dir, "commit", "-q", "-m", "base");
        TestRepos.git(dir, "switch", "-q", "-c", "feature/audit");
        write(dir, "services/bank/src/main/resources/application.yml", "spring:\n  datasource:\n    url: ${DB_URL}\n    username: ${DB_USER}\n"
                + "audit:\n  key: ${AUDIT_KEY:none}\n");
        TestRepos.git(dir, "commit", "-q", "-am", "audit");

        AdapterScan.Result r = AdapterScan.scan(dir, List.of("feature/audit", "main"), null);

        AdapterHints bank = r.hints().stream().filter(h -> "services/bank".equals(h.projectDir())).findFirst().orElseThrow();
        assertEquals(List.of("postgres"), bank.databases());
        assertTrue(bank.embedded(), "메모리 DB도 있으면 DB 없이 뜰 수도 있다고 알린다");
        assertTrue(bank.security());
        assertEquals(List.of("DB_URL=null", "DB_USER=null", "AUDIT_KEY=none"), bank.env().stream().map(e -> e.name() + "=" + e.fallback()).toList(),
                "한 브랜치에서라도 기본값 없이 읽으면 꼭 줘야 하는 값이다. 소문자 이름은 환경 변수가 아니다");
        AdapterHints mail = r.hints().stream().filter(h -> "services/mail".equals(h.projectDir())).findFirst().orElseThrow();
        assertEquals(List.of("redis"), mail.databases());
        assertFalse(mail.security());
    }

    @Test
    void 하위_폴더의_프로젝트마다_주소를_나누고_같은_이름의_본문은_가까운_것을_읽는다(@TempDir Path dir) throws Exception {
        TestRepos.git(dir, "init", "-q", "-b", "main");
        write(dir, "README.md", "monorepo");
        for (String s : List.of("order", "stock")) {
            write(dir, "services/" + s + "/gradlew", "#!/bin/sh");
            write(dir, "services/" + s + "/src/main/java/x/ItemController.java", rest("ItemController", "/items", "Item"));
            write(dir, "services/" + s + "/src/main/java/x/Item.java", "record Item(String " + s + "Id) {}");
        }
        TestRepos.git(dir, "add", ".");
        TestRepos.git(dir, "commit", "-q", "-m", "base");
        // 한 브랜치에서 한 서비스에만 더한 주소의 기능 구분도 저장소 맨 위에서 시작하는 경로다
        TestRepos.git(dir, "switch", "-q", "-c", "feature/hold");
        write(dir, "services/stock/src/main/java/x/HoldController.java", rest("HoldController", "/holds", "Item"));
        TestRepos.git(dir, "add", ".");
        TestRepos.git(dir, "commit", "-q", "-m", "hold");

        AdapterScan.Result r = AdapterScan.scan(dir, List.of("feature/hold", "main"), "services/stock");

        assertEquals(false, r.rootBuild());
        assertEquals(List.of("services/order", "services/stock"), r.projectDirs());
        assertEquals("services/stock", r.projectDir());
        assertEquals(List.of("services/order:orderId", "services/stock:stockId"), r.endpoints().stream()
                .filter(e -> e.method().equals("POST") && e.path().equals("/items")).map(e -> e.projectDir() + ":" + e.body().get(0).name()).sorted().toList());
        assertEquals("services/stock/src/main/java/x/HoldController.java", find(r, "POST /holds").feature().whenFile());
        assertNull(AdapterScan.scan(dir, List.of("main"), "services").projectDir(), "빌드할 수 없는 폴더는 권하지 않는다");
    }

    @Test
    void 따로_빌드하는_폴더를_경로만_보고_정한다() {
        ProjectFolders f = ProjectFolders.of(List.of("gradlew", "app/build.gradle", "tools/demo/gradlew", "tools/demo/web/pom.xml",
                "legacy/pom.xml", "legacy/core/pom.xml", "app/src/main/resources/template/pom.xml"));
        assertTrue(f.root());
        assertEquals(List.of("legacy", "tools/demo", "tools/demo/web"), f.sub());
        assertEquals("legacy", f.owner("legacy/core/src/main/java/A.java"));
        assertNull(f.owner("app/src/main/java/A.java"));
        assertNull(f.owner("legacy2/A.java"), "이름이 비슷한 폴더와 헷갈리지 않는다");
    }

    @Test
    void AI에게_맡길_때_하위_폴더는_하나로_정해질_때만_채운다() {
        ProjectFolders two = ProjectFolders.of(List.of("services/order/gradlew", "services/stock/pom.xml"));
        assertEquals("services/stock", SetupSource.projectDir(two, List.of("services/stock/src/main/java/A.java", "services/stock/src/main/java/B.java")));
        assertNull(SetupSource.projectDir(two, List.of("services/stock/src/main/java/A.java", "services/order/src/main/java/B.java")));
        assertNull(SetupSource.projectDir(two, List.of()));
        assertEquals("complete", SetupSource.projectDir(ProjectFolders.of(List.of("complete/pom.xml")), List.of()));
        assertNull(SetupSource.projectDir(ProjectFolders.of(List.of("pom.xml", "tools/gradlew")), List.of("tools/src/main/java/A.java")));

        tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
        java.util.List<String> fixed = new java.util.ArrayList<>();
        assertEquals("{\"schemaVersion\":1,\"projectDir\":\"complete\"}", AutoSetup.inFolder(json.readTree("{\"schemaVersion\":1}"), "complete", fixed).toString());
        assertEquals(1, fixed.size());
        assertEquals("{\"projectDir\":\"initial\"}", AutoSetup.inFolder(json.readTree("{\"projectDir\":\"initial\"}"), "complete", fixed).toString());
        assertEquals("{}", AutoSetup.inFolder(json.readTree("{\"projectDir\":\".\"}"), null, fixed).toString());
        assertEquals(1, fixed.size(), "AI가 적은 값을 그대로 두면 고친 것으로 적지 않는다");
    }
}
