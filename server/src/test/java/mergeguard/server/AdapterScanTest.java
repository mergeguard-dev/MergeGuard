package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

        AdapterScan.Result r = AdapterScan.scan(dir, List.of("feature/cancel", "feature/confirm", "main"));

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
}
