package mergeguard.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import mergeguard.verdict.ParseResult;

/** 연결 파일의 두 가지 모양: 앱에 넣은 연결 코드에 묻는 방식과, 저장소에 코드를 더하지 않는 방식. */
class AdapterTest {
    private static String adapter(String extra) {
        return """
                {"schemaVersion":1,%s
                 "steps":[{"name":"order","method":"POST","path":"/api/orders","body":{"id":"$id"}},
                          {"name":"cancel","feature":"CANCEL","method":"POST","path":"/api/orders/{id}/cancel"}],
                 "observe":[{"name":"orders","path":"/api/orders"}],
                 "inputSchema":{"type":"object"}}""".formatted(extra);
    }

    private static final String FILE_FEATURES = """
            "features":[{"name":"CANCEL","whenFile":"src/main/java/shop/CancelService.java"}],""";

    @Test
    void 연결_코드_주소가_없어도_파일로_기능을_정하면_유효하다() {
        ParseResult<Adapter> a = Adapter.parse(adapter(FILE_FEATURES));
        assertTrue(a.ok(), a.errors().toString());
        assertTrue(a.value().fileFeatures());
        assertNull(a.value().resetPath());
        assertEquals("/api/orders", a.value().readyProbePath(), "준비 확인은 첫 관측 주소");
        assertTrue(a.value().runTests(), "테스트 실행은 기본으로 켜져 있다");
        assertEquals(0, a.value().buildSeconds());
    }

    @Test
    void 하위_폴더_프로젝트는_projectDir로_적고_저장소_밖을_가리키면_거절한다() {
        ParseResult<Adapter> top = Adapter.parse(adapter(FILE_FEATURES));
        assertNull(top.value().projectDir());
        assertEquals(java.nio.file.Path.of("/r"), top.value().projectRoot(java.nio.file.Path.of("/r")), "적지 않으면 저장소 맨 위 그대로");

        ParseResult<Adapter> sub = Adapter.parse(adapter(FILE_FEATURES + "\"projectDir\":\"services/order\","));
        assertTrue(sub.ok(), sub.errors().toString());
        assertEquals(java.nio.file.Path.of("/r/services/order"), sub.value().projectRoot(java.nio.file.Path.of("/r")));

        for (String bad : List.of("../other", "a/../../b", "/etc", "a\\\\b", "", ".", "a//b", "a/")) {
            ParseResult<Adapter> a = Adapter.parse(adapter(FILE_FEATURES + "\"projectDir\":\"" + bad + "\","));
            assertFalse(a.ok(), bad);
            assertTrue(a.errors().stream().anyMatch(e -> e.startsWith("projectDir:")), bad + " " + a.errors());
        }
        assertFalse(Adapter.parse(adapter(FILE_FEATURES + "\"projectDir\":3,")).ok());
    }

    @Test
    void 예전_모양은_그대로_읽는다() {
        ParseResult<Adapter> a = Adapter.parse(adapter("\"featuresPath\":\"/mg/features\",\"resetPath\":\"/mg/reset\","));
        assertTrue(a.ok(), a.errors().toString());
        assertFalse(a.value().fileFeatures());
        assertEquals("/mg/features", a.value().readyProbePath());
        assertEquals("/mg/reset", a.value().resetPath());
    }

    @Test
    void 채우지_않고_보내는_주소에_자리표시가_있으면_실행_전에_거절한다() {
        // 준비 확인, 초기화, 기능 묻기 주소는 그대로 보낸다. {id}가 있으면 실행할 때 주소가 깨지던 것을(무료 모델의 초안에서 봄) 형식 검사에서 막는다.
        // 관측 주소는 단계의 주소처럼 입력값으로 채운다.
        ParseResult<Adapter> a = Adapter.parse(adapter(FILE_FEATURES + "\"readyPath\":\"/api/orders/{id}\",\"resetPath\":\"/reset/{saved.token}\",")
                .replace("\"path\":\"/api/orders\"}]", "\"path\":\"/api/orders/{id}/cancel\"}]"));
        assertFalse(a.ok());
        assertEquals(2, a.errors().stream().filter(e -> e.contains("자리표시({...})를 쓸 수 없다")).count(), a.errors().toString());
        assertTrue(a.errors().stream().noneMatch(e -> e.startsWith("observe[0].path:")), a.errors().toString());
        assertTrue(a.errors().stream().anyMatch(e -> e.startsWith("readyPath:")), a.errors().toString());
        assertTrue(a.errors().stream().anyMatch(e -> e.startsWith("resetPath:")), a.errors().toString());
        assertTrue(Adapter.parse(adapter(FILE_FEATURES)).ok(), "단계 주소의 {id}는 입력으로 채우므로 된다");
    }

    @Test
    void 기능을_알_방법이_없는데_단계가_기능을_가리키면_무엇을_적을지_알려_준다() {
        ParseResult<Adapter> a = Adapter.parse(adapter(""));
        assertFalse(a.ok());
        assertTrue(a.errors().get(0).contains("CANCEL") && a.errors().get(0).contains("whenFile"), a.errors().toString());
    }

    @Test
    void 두_방식을_함께_쓰거나_저장소_밖_파일을_가리키면_거절한다() {
        assertFalse(Adapter.parse(adapter("\"featuresPath\":\"/mg/features\"," + FILE_FEATURES)).ok());
        for (String bad : List.of("../secret.txt", "/etc/passwd", "src/../../x.java", "")) {
            ParseResult<Adapter> a = Adapter.parse(adapter(
                    "\"features\":[{\"name\":\"CANCEL\",\"whenFile\":\"" + bad + "\"}],"));
            assertFalse(a.ok(), bad);
        }
    }

    @Test
    void 선택_필드의_형식을_검사한다() {
        assertFalse(Adapter.parse(adapter(FILE_FEATURES + "\"runTests\":\"no\",")).ok());
        assertFalse(Adapter.parse(adapter(FILE_FEATURES + "\"buildSeconds\":5,")).ok());
        assertFalse(Adapter.parse(adapter(FILE_FEATURES + "\"readyPath\":\"http://example.com/\",")).ok());
        assertFalse(Adapter.parse(adapter(FILE_FEATURES + "\"resetBody\":{},")).ok(), "resetPath 없는 resetBody");
        ParseResult<Adapter> a = Adapter.parse(adapter(
                FILE_FEATURES + "\"runTests\":false,\"buildSeconds\":600,\"readyPath\":\"/actuator/health\","));
        assertTrue(a.ok(), a.errors().toString());
        assertFalse(a.value().runTests());
        assertEquals(600, a.value().buildSeconds());
        assertEquals("/actuator/health", a.value().readyProbePath());
    }

    @Test
    void 관측_응답_안쪽의_배열_위치를_적을_수_있다() {
        String json = adapter(FILE_FEATURES).replace("\"path\":\"/api/orders\"}]", "\"path\":\"/api/orders\",\"rowsAt\":\"data.content\"}]");
        ParseResult<Adapter> a = Adapter.parse(json);
        assertTrue(a.ok(), a.errors().toString());
        assertEquals("data.content", a.value().observe().get(0).rowsAt());
        assertFalse(Adapter.parse(json.replace("data.content", "data..x")).ok());
    }

    @Test
    void 관측_주소를_입력값과_저장한_값으로_채우고_객체_하나도_한_행으로_읽게_적을_수_있다() {
        String steps = "\"steps\":[{\"name\":\"open\",\"method\":\"POST\",\"path\":\"/api/accounts\",\"forEach\":\"$accounts\","
                + "\"body\":{\"owner\":\"$item.owner\"},\"save\":{\"no\":\"id\"},\"saveKey\":\"$item.owner\"}],";
        String json = "{\"schemaVersion\":1," + steps + "\"observe\":["
                + "{\"name\":\"accounts\",\"path\":\"/api/accounts/{saved.no[item.owner]}\",\"forEach\":\"$accounts\",\"single\":true},"
                + "{\"name\":\"branch\",\"path\":\"/api/branches/{branch}/summary\",\"rowsAt\":\"data\",\"single\":true},"
                + "{\"name\":\"all\",\"path\":\"/api/accounts\"}],\"inputSchema\":{\"type\":\"object\"}}";
        ParseResult<Adapter> a = Adapter.parse(json);
        assertTrue(a.ok(), a.errors().toString());
        assertEquals("/api/accounts", a.value().readyProbePath(), "채워야 하는 주소로는 앱이 켜졌는지 묻지 않는다");
        tools.jackson.databind.JsonNode values = tools.jackson.databind.json.JsonMapper.builder().build()
                .readTree("{\"branch\":\"seoul 1\",\"accounts\":[{\"owner\":\"kim\"},{\"owner\":\"lee\"}]}");
        ParseResult<List<Adapter.Read>> reads = a.value().reads(values);
        assertTrue(reads.ok(), reads.errors().toString());
        assertEquals(List.of(
                new Adapter.Read("accounts", "/api/accounts/{saved.no[kim]}", null, true, true),
                new Adapter.Read("accounts", "/api/accounts/{saved.no[lee]}", null, true, true),
                new Adapter.Read("branch", "/api/branches/seoul%201/summary", "data", true, true),
                new Adapter.Read("all", "/api/accounts", null, false, false)), reads.value());

        tools.jackson.databind.node.ObjectNode less = (tools.jackson.databind.node.ObjectNode) values.deepCopy();
        less.remove("branch");
        assertFalse(a.value().reads(less).ok(), "주소에 넣을 입력이 없으면 점검 전에 알린다");
        assertTrue(Adapter.parse(json.replace(",\"forEach\":\"$accounts\",\"single\":true", ",\"single\":true")).errors().toString().contains("forEach"),
                "{item…}은 forEach 없이 쓸 수 없다");
        assertTrue(Adapter.parse(json.replace("saved.no[item.owner]", "saved.nope")).errors().toString().contains("saved.nope"), "저장한 적 없는 값");
        assertFalse(Adapter.parse(json.replace("\"single\":true},{\"name\":\"branch\"", "\"single\":\"yes\"},{\"name\":\"branch\"")).ok());
        ParseResult<Adapter> only = Adapter.parse(json.replace(",{\"name\":\"all\",\"path\":\"/api/accounts\"}", ""));
        assertEquals("/", only.value().readyProbePath(), "채우는 주소뿐이면 맨 위 주소로 켜졌는지 묻는다");
    }

    @Test
    void 기능은_그_버전의_소스에_파일이_있을_때만_켜진다(@TempDir Path src) throws IOException {
        Adapter a = Adapter.parse(adapter(FILE_FEATURES)).value();
        assertEquals(List.of(), a.detectFeatures(src));
        Path f = src.resolve("src/main/java/shop/CancelService.java");
        Files.createDirectories(f.getParent());
        Files.writeString(f, "class CancelService {}");
        assertEquals(List.of("CANCEL"), a.detectFeatures(src));
        Files.delete(f);
        Files.createDirectories(f);
        assertEquals(List.of(), a.detectFeatures(src), "폴더는 파일로 치지 않는다");
    }

    @Test
    void 새_파일이_없는_기능은_기존_파일_안의_글자로_구분한다(@TempDir Path src) throws IOException {
        String json = adapter(FILE_FEATURES.replace("CancelService.java\"}", "CancelService.java\",\"whenText\":\"/{id}/cancel\"}"));
        ParseResult<Adapter> parsed = Adapter.parse(json);
        assertTrue(parsed.ok(), parsed.errors().toString());
        Adapter a = parsed.value();
        Path f = src.resolve("src/main/java/shop/CancelService.java");
        Files.createDirectories(f.getParent());
        Files.writeString(f, "class CancelService { /* 주문만 */ }");
        assertEquals(List.of(), a.detectFeatures(src), "파일은 있어도 그 글자가 없으면 꺼진 것");
        Files.writeString(f, "class CancelService { @PostMapping(\"/{id}/cancel\") void cancel() {} }");
        assertEquals(List.of("CANCEL"), a.detectFeatures(src));
        assertFalse(Adapter.parse(json.replace("\"whenText\":\"/{id}/cancel\"", "\"whenText\":\"\"")).ok());
        assertFalse(Adapter.parse(json.replace("\"whenText\":\"/{id}/cancel\"", "\"whenText\":5")).ok());
    }

    @Test
    void 고를_값이_객체이거나_필드_이름이_enum이어도_요청을_펼친다() {
        // 글자인 enum과 const 값은 대상의 이름에서 빼고, 객체나 배열인 값과 이름이 enum, const인 필드는 건너뛴다.
        for (String properties : List.of(
                "\"enum\":{\"type\":\"object\",\"properties\":{\"x\":{\"type\":\"string\"}}}",
                "\"const\":{\"type\":\"object\"}",
                "\"tag\":{\"enum\":[{\"k\":1},{\"k\":2}]}",
                "\"tag\":{\"enum\":[[1],null,\"VIP\"]}",
                "\"tag\":{\"const\":\"VIP\"}")) {
            ParseResult<Adapter> a = Adapter.parse(adapter(FILE_FEATURES)
                    .replace("\"body\":{\"id\":\"$id\"}", "\"body\":{\"id\":\"$id\",\"tag\":\"$tag\"}")
                    .replace("\"inputSchema\":{\"type\":\"object\"}", "\"inputSchema\":{\"type\":\"object\",\"properties\":{" + properties + "}}"));
            assertTrue(a.ok(), properties + " " + a.errors());
            ParseResult<List<Adapter.Call>> calls = a.value().calls(
                    tools.jackson.databind.json.JsonMapper.shared().readTree("{\"id\":\"O-1\",\"tag\":\"VIP\"}"));
            assertTrue(calls.ok(), properties + " " + calls.errors());
            assertEquals(properties.contains("VIP") ? java.util.Set.of("O-1") : java.util.Set.of("O-1", "VIP"),
                    calls.value().get(0).names(), properties);
        }
    }

    private static String steps(String steps) {
        return """
                {"schemaVersion":1,"features":[{"name":"OLD","whenFile":"A.java"},{"name":"NEW","whenFile":"B.java"}],
                 "steps":[%s],
                 "observe":[{"name":"orders","path":"/api/orders"}],
                 "inputSchema":{"type":"object"}}""".formatted(steps);
    }

    @Test
    void 파일을_올리는_단계와_응답_머리글_저장과_대신_보내는_단계를_읽는다() throws Exception {
        ParseResult<Adapter> a = Adapter.parse(steps("""
                {"name":"up","feature":"OLD","method":"POST","path":"/api/upload","body":{"kind":"csv"},
                 "files":{"file":{"filename":"rows.csv","text":"$csv","type":"text/csv"},"icon":{"filename":"i.png","base64":"AAEC"}},
                 "saveHeader":{"job":"Location/last"}},
                {"name":"up2","feature":"NEW","insteadOf":"up","method":"POST","path":"/api/v2/upload",
                 "files":{"file":{"filename":"rows.csv","text":"a,b"}},"saveHeader":{"job":"Location/last"}},
                {"name":"see","method":"GET","path":"/api/jobs/{saved.job}"}"""));
        assertTrue(a.ok(), a.errors().toString());
        var calls = a.value().calls(tools.jackson.databind.json.JsonMapper.builder().build().readTree("{\"csv\":\"id\\n1\\n\"}"));
        assertTrue(calls.ok(), calls.errors().toString());
        Adapter.Call up = calls.value().get(0);
        assertEquals("id\n1\n", up.files().get("file").text());
        assertEquals("text/csv", up.files().get("file").type());
        assertEquals("application/octet-stream", up.files().get("icon").type());
        assertEquals(3, up.files().get("icon").bytes().length);
        assertEquals(java.util.Map.of("job", "Location/last"), up.saveHeader());
        assertEquals("up", up.group());
        assertEquals("up", calls.value().get(1).group(), "대신 보내는 단계는 처음 단계와 한 묶음이다");
        assertEquals("text/plain", calls.value().get(1).files().get("file").type());
        assertEquals("see", calls.value().get(2).group());
        // 입력에 글자가 없으면 요청을 만들 때 알린다
        var missing = a.value().calls(tools.jackson.databind.json.JsonMapper.builder().build().readTree("{}"));
        assertTrue(missing.errors().stream().anyMatch(e -> e.contains("files.file.text")), missing.errors().toString());
    }

    @Test
    void 파일과_머리글_저장과_대신_보내는_단계를_잘못_적으면_무엇이_틀렸는지_알린다() {
        java.util.function.Function<String, java.util.List<String>> errors = step -> Adapter.parse(steps(
                "{\"name\":\"first\",\"feature\":\"OLD\",\"method\":\"POST\",\"path\":\"/a\"},"
                        + "{\"name\":\"plain\",\"method\":\"POST\",\"path\":\"/p\"}," + step)).errors();
        String head = "{\"name\":\"x\",\"feature\":\"NEW\",\"method\":\"POST\",\"path\":\"/b\",";
        assertTrue(errors.apply(head + "\"files\":{\"f\":{\"filename\":\"../a\",\"text\":\"x\"}}}").get(0).contains("files.f.filename"));
        assertTrue(errors.apply(head + "\"files\":{\"f\":{\"filename\":\"a.txt\",\"text\":\"x\",\"base64\":\"AA==\"}}}").get(0).contains("하나만"));
        assertTrue(errors.apply(head + "\"files\":{\"f\":{\"filename\":\"a.txt\"}}}").get(0).contains("하나만"));
        assertTrue(errors.apply(head + "\"files\":{\"f\":{\"filename\":\"a.txt\",\"base64\":\"***\"}}}").get(0).contains("base64"));
        assertTrue(errors.apply(head + "\"files\":{\"f\":{\"filename\":\"a.txt\",\"text\":\"x\",\"type\":\"csv\"}}}").get(0).contains("files.f.type"));
        assertTrue(errors.apply(head + "\"files\":{\"f\":{\"filename\":\"a.txt\",\"text\":\"x\",\"path\":\"/etc/passwd\"}}}").stream()
                .anyMatch(e -> e.contains("path")), "저장소나 PC의 파일을 가리키는 항목은 없다");
        assertTrue(errors.apply(head + "\"body\":[1],\"files\":{\"f\":{\"filename\":\"a.txt\",\"text\":\"x\"}}}").get(0).contains("body"));
        assertTrue(errors.apply(head.replace("POST", "GET") + "\"files\":{\"f\":{\"filename\":\"a.txt\",\"text\":\"x\"}}}").get(0).contains("GET"));
        assertTrue(errors.apply(head + "\"files\":{}}").get(0).contains("files:"));
        assertTrue(errors.apply(head + "\"saveHeader\":{\"id\":\"Loca tion\"}}").get(0).contains("saveHeader.id"));
        assertTrue(errors.apply(head + "\"save\":{\"id\":\"id\"},\"saveHeader\":{\"id\":\"Location\"}}").get(0).contains("같은 이름"));
        assertTrue(errors.apply(head + "\"insteadOf\":\"nope\"}").get(0).contains("insteadOf"));
        assertTrue(errors.apply(head + "\"insteadOf\":\"x\"}").get(0).contains("insteadOf"), "자기 자신은 가리킬 수 없다");
        assertTrue(errors.apply(head + "\"insteadOf\":\"plain\"}").get(0).contains("feature"), "늘 보내는 단계를 대신할 수는 없다");
        assertTrue(errors.apply(head + "\"insteadOf\":\"first\"},{\"name\":\"y\",\"feature\":\"NEW\",\"method\":\"POST\",\"path\":\"/c\",\"insteadOf\":\"x\"}")
                .get(0).contains("insteadOf"), "사슬로 잇지 않는다");
        assertEquals(java.util.List.of(), errors.apply(head + "\"insteadOf\":\"first\"}"));
    }

    @Test
    void 빌드에서_뺄_작업_이름과_긴_환경_변수_값을_받는다() {
        ParseResult<Adapter> a = Adapter.parse(adapter("\"skipTasks\":[\"test\",\":docs:asciidoctor\"],\"env\":{\"SPRING_DATASOURCE_URL\":\"" + "x".repeat(1500) + "\"},"
                + "\"features\":[{\"name\":\"CANCEL\",\"whenFile\":\"C.java\"}],"));
        assertTrue(a.ok(), a.errors().toString());
        assertEquals(java.util.List.of("test", ":docs:asciidoctor"), a.value().skipTasks());
        assertEquals(java.util.List.of(), Adapter.parse(adapter("\"features\":[{\"name\":\"CANCEL\",\"whenFile\":\"C.java\"}],")).value().skipTasks());
        for (String bad : java.util.List.of("\"test\"", "[\"-Dx=1\"]", "[\"test --init-script x\"]", "[1]")) {
            ParseResult<Adapter> b = Adapter.parse(adapter("\"skipTasks\":" + bad + ",\"features\":[{\"name\":\"CANCEL\",\"whenFile\":\"C.java\"}],"));
            assertTrue(b.errors().stream().anyMatch(e -> e.startsWith("skipTasks:")), bad + " " + b.errors());
        }
        assertFalse(Adapter.parse(adapter("\"env\":{\"A\":\"" + "x".repeat(2001) + "\"},\"features\":[{\"name\":\"CANCEL\",\"whenFile\":\"C.java\"}],")).ok());
    }
}
