package mergeguard.server;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** 등록 → 규칙 승인 → AI 분석·제안(MCP) → 사람의 결정(HTTP) → 재검증. 실행기와 모델은 가짜다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AiFlowTest {
    static final Path TMP;
    static final Path ADAPTER = Path.of("../lab/shop-lab-src/mergeguard/adapter.json").toAbsolutePath().normalize();

    static {
        try {
            TMP = Files.createTempDirectory("mg-ai-test");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
        r.add("mergeguard.schema", () -> RunApiTest.EXAMPLES.resolve("input.schema.json").toString());
    }

    @TestConfiguration
    static class Fake {
        @Bean
        @Primary
        FakeRunner fakeRunner() {
            return new FakeRunner();
        }
    }

    static final JsonMapper JSON = JsonMapper.builder().build();
    static int seq;
    @Autowired
    FakeRunner fake;
    @Autowired
    Environment env;
    final HttpClient http = HttpClient.newHttpClient();
    String project;
    Path repo;

    @BeforeEach
    void setUp() throws Exception {
        fake.reset();
        project = "shop-" + (++seq);
        repo = TestRepos.orders(TMP.resolve(project));
        assertEquals(0, cli("register", project, repo.toString(), "--adapter", ADAPTER.toString()), "등록에 성공하면 0");
        assertTrue(out.contains("필요 rules"), out);
        assertEquals(2, cli("doctor", project), "규칙 승인 전이라 점검은 2");
    }

    // ------------------------------------------------------------ AI 없는 입력 만들기

    @Test
    void AI_없이도_두_브랜치의_변경에서_시험_입력을_만들어_제안으로_붙인다() throws Exception {
        String body = "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"engine\":\"builtin\",\"k\":4}";
        Res r = post("/api/analyses", body);
        assertEquals(202, r.status, r.body);
        assertEquals("done", r.json.path("status").asString(), r.body);
        assertEquals("mergeguard", r.json.path("engine").path("tool").asString());
        assertEquals("targeted-v2", r.json.path("engine").path("model").asString());
        assertTrue(r.json.path("ai").path("summary").asString().contains("AI 없이"), r.body);
        JsonNode ps = r.json.path("proposals");
        assertEquals(4, ps.size(), r.body);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (JsonNode p : ps) {
            assertEquals("input", p.path("type").asString());
            assertEquals("valid", p.path("check").path("status").asString(), p.toString());
            assertEquals("pending", p.path("decision").path("status").asString(), "실행할지는 사람이 정한다");
            assertEquals("mergeguard", p.path("engine").path("tool").asString());
            assertFalse(p.path("reason").asString().isBlank());
            assertTrue(seen.add(p.path("input").path("values").toString()), "서로 다른 입력");
            assertTrue(seen.add(p.path("title").asString()), "목록에서 구별되는 이름: " + p.path("title"));
        }
        // 같은 커밋이면 같은 입력이 나온다.
        Res again = post("/api/analyses", body);
        for (int i = 0; i < ps.size(); i++) {
            assertEquals(ps.get(i).path("input"), again.json.path("proposals").get(i).path("input"));
        }
        assertError(post("/api/analyses", body.replace("\"k\":4", "\"k\":50")), 400, "INVALID_REQUEST");
    }

    @Test
    void 다시_만들면_이미_점검한_상황은_빼고_모든_버전이_거절한_꼴은_피한다() throws Exception {
        approveRule();
        String body = "{\"projectId\":\"" + project + "\",\"a\":\"feature/coupon\",\"b\":\"feature/point\",\"engine\":\"builtin\",\"k\":6,\"seed\":7}";
        Res first = post("/api/analyses", body);
        String id = first.json.path("id").asString();
        // 쿠폰이 가격보다 큰 상황 하나는 주문부터 모든 버전이 거절했고, 다른 하나는 요청이 통했다고 하자.
        JsonNode over = null;
        JsonNode fine = null;
        for (JsonNode p : first.json.path("proposals")) {
            JsonNode o = p.path("input").path("values").path("orders").get(0);
            if (o.path("coupon").asLong() > o.path("price").asLong()) {
                over = over == null ? p : over;
            } else {
                fine = fine == null ? p : fine;
            }
        }
        assertTrue(over != null && fine != null, first.body);
        for (JsonNode p : List.of(fine, over)) {
            boolean refused = p == over;
            fake.recordEdit = rec -> {
                rec.putObject("verdict").put("outcome", "PASS").putArray("findings");
                ObjectNode ex = rec.putObject("executions");
                for (String v : List.of("BASE", "A", "B", "MERGED")) {
                    ex.putObject(v).put("status", "OK").putObject("responses").put("주문 생성", refused ? "409" : "201")
                            .put("쿠폰 사용", v.equals("BASE") || v.equals("B") ? "SKIPPED" : refused ? "400" : "200");
                }
            };
            Res run = post("/api/analyses/" + id + "/proposals/" + p.path("id").asString() + "/run", "");
            assertEquals(202, run.status, run.body);
            JsonNode done = finished(run.json.path("runId").asString());
            // 판정은 둘 다 통과다. 거절된 쪽만 목록과 상세에 표시가 붙는다.
            assertEquals("PASS", done.path("outcome").asString(), done.toString());
            assertEquals(refused, done.path("untested").asBoolean(), done.toString());
            assertEquals(refused ? 2 : 0, done.path("untestedSteps").size(), done.toString());
            assertFalse(done.path("needsReview").asBoolean(true), done.toString());
            for (JsonNode s : get("/api/runs").json) {
                if (s.path("runId").asString().equals(done.path("runId").asString())) {
                    assertEquals(refused, s.path("untested").asBoolean(), s.toString());
                }
            }
            assertEquals(refused, tool("get_run", "{\"runId\":\"" + done.path("runId").asString() + "\"}").json().path("untested").asBoolean());
        }
        fake.recordEdit = null;
        Res again = post("/api/analyses", body);
        assertEquals(202, again.status, again.body);
        String summary = again.json.path("ai").path("summary").asString();
        assertTrue(summary.contains("지난 점검에서 모든 버전이 요청을 거절한 꼴(") && summary.contains("orders[0].price < orders[0].coupon"), summary);
        assertFalse(again.json.path("proposals").isEmpty(), again.body);
        for (JsonNode p : again.json.path("proposals")) {
            JsonNode values = p.path("input").path("values");
            JsonNode o = values.path("orders").get(0);
            assertFalse(values.equals(fine.path("input").path("values")), "이미 점검한 상황: " + p.path("title"));
            assertFalse(o.path("coupon").asLong() > o.path("price").asLong(), "거절된 꼴: " + p.path("title"));
        }
        // 다른 프로젝트의 지난 점검은 보지 않는다.
        String other = "shop-" + (++seq);
        assertEquals(0, cli("register", other, repo.toString(), "--adapter", ADAPTER.toString()));
        Res fresh = post("/api/analyses", body.replace(project, other));
        assertEquals(first.json.path("proposals").size(), fresh.json.path("proposals").size(), fresh.body);
        for (int i = 0; i < first.json.path("proposals").size(); i++) {
            assertEquals(first.json.path("proposals").get(i).path("input").path("values"), fresh.json.path("proposals").get(i).path("input").path("values"));
        }
    }

    @Test
    void 통과했어도_합친_결과에서만_팀_테스트가_깨졌으면_목록에_확인이_필요하다고_적는다() throws Exception {
        approveRule();
        String id = analyzed();
        tool("propose_inputs", inputs(id, over("c1")));
        fake.recordEdit = rec -> {
            rec.putObject("verdict").put("outcome", "PASS").putArray("findings");
            ObjectNode ex = rec.putObject("executions");
            for (String v : List.of("BASE", "A", "B", "MERGED")) {
                ex.putObject(v).put("status", "OK").putObject("teamTests").put("status", v.equals("MERGED") ? "FAILED" : "PASSED").put("tests", 5).put("failed", v.equals("MERGED") ? 2 : 0);
            }
        };
        JsonNode done = finished(tool("start_run", ids(id, "P1")).json().path("runId").asString());
        assertEquals("PASS", done.path("outcome").asString(), "판정은 그대로다");
        assertTrue(done.path("needsReview").asBoolean(false), done.toString());
        assertFalse(done.path("untested").asBoolean(true), done.toString());
        fake.recordEdit = rec -> rec.putObject("verdict").put("outcome", "PASS").putArray("findings");
        tool("propose_inputs", inputs(id, over("c2").replace("7000", "7001")));
        JsonNode plain = finished(tool("start_run", ids(id, "P2")).json().path("runId").asString());
        assertFalse(plain.path("needsReview").asBoolean(true), plain.toString());
    }

    // ------------------------------------------------------------ 등록과 규칙

    @Test
    void 등록하면_바로_보이고_빠진_준비를_알려_준다() throws Exception {
        Res r = get("/api/projects/" + project);
        assertEquals(200, r.status, r.body);
        assertEquals("custom", r.json.path("domain").asString());
        assertTrue(r.json.path("inputSchema").isObject());
        JsonNode rules = null;
        for (JsonNode c : r.json.path("checks")) {
            if (c.path("name").asString().equals("rules")) {
                rules = c;
            }
        }
        assertFalse(rules.path("ok").asBoolean(true));
        assertFalse(r.body.contains(repo.toString()));
        assertError(get("/api/projects/none"), 404, "UNKNOWN_PROJECT");
    }

    @Test
    void 처음_고를_브랜치_쌍은_충돌_없이_합쳐지는_기능_브랜치다() throws Exception {
        // 이름순 첫 두 개(feature/conflict, feature/coupon)는 텍스트 충돌이라 권하지 않는다.
        JsonNode s = get("/api/projects/" + project).json.path("suggested");
        assertEquals("feature/conflict", s.path("a").asString(), s.toString());
        assertEquals("feature/point", s.path("b").asString());
        for (JsonNode p : get("/api/projects").json) {
            if (p.path("id").asString().equals(project)) {
                assertEquals(s, p.path("suggested"));
                assertFalse(p.path("ready").asBoolean(true), "승인한 규칙이 없으면 아직 점검할 수 없다");
            }
        }
        approveRule();
        for (JsonNode p : get("/api/projects").json) {
            if (p.path("id").asString().equals(project)) {
                assertTrue(p.path("ready").asBoolean(false), p.toString());
            }
        }
    }

    @Test
    void 서버가_켜진_뒤에_만든_저장소도_재시작_없이_보인다() throws Exception {
        Path late = TMP.resolve("late-" + project);
        Path dir = Files.createDirectories(TMP.resolve("projects/late-" + project));
        Files.copy(ADAPTER, dir.resolve("adapter.json"));
        Files.writeString(dir.resolve("project.json"), JSON.createObjectNode().put("id", "late-" + project).put("domain", "custom")
                .put("title", "나중").put("repo", late.toString()).toString());
        assertFalse(get("/api/projects/late-" + project).json.path("available").asBoolean(true));
        TestRepos.orders(late);
        assertTrue(get("/api/projects/late-" + project).json.path("available").asBoolean());
    }

    @Test
    void 등록한_저장소_폴더가_사라졌으면_같은_id로_다른_폴더를_다시_등록할_수_있다() throws Exception {
        Path moved = TestRepos.orders(TMP.resolve(project + "-moved"));
        Path gone = TMP.resolve(project + "-gone");
        Files.move(repo, gone);
        assertEquals(0, cli("register", project, moved.toString(), "--adapter", ADAPTER.toString()), out);
        assertTrue(get("/api/projects/" + project).json.path("available").asBoolean());
        Files.move(gone, repo);
        assertEquals(1, cli("doctor", "none"));
    }

    @Test
    void AI_기록이_없는_실행의_ai_조회는_오류가_아니라_204다() throws Exception {
        approveRule();
        ObjectNode body = JSON.createObjectNode().put("projectId", project).put("a", "feature/coupon").put("b", "feature/point");
        body.set("input", JSON.readTree(over("plain")));
        String run = post("/api/runs", body.toString()).json.path("runId").asString();
        Res r = get("/api/runs/" + run + "/ai");
        assertEquals(204, r.status, r.body);
        assertTrue(r.body.isEmpty());
        assertError(get("/api/runs/R20000101-000000-0000/ai"), 404, "RUN_NOT_FOUND");
    }

    @Test
    void 잘못된_등록은_이유를_모두_알리고_아무것도_만들지_않는다() throws Exception {
        assertEquals(1, cli("register", "Bad_Id", "https://example.invalid/x.git"));
        assertTrue(out.contains("원격 주소"), out);
        assertTrue(out.contains("id는"), out);
        Path bad = Files.writeString(TMP.resolve("bad-adapter.json"), "{\"schemaVersion\":1}");
        assertEquals(1, cli("register", "bad-adapter", repo.toString(), "--adapter", bad.toString()));
        assertTrue(out.contains("adapter.json "), out);
        assertFalse(Files.exists(TMP.resolve("projects/bad-adapter")));
        assertEquals(1, cli("register", project, TestRepos.orders(TMP.resolve(project + "-other")).toString(), "--adapter", ADAPTER.toString()));
        assertTrue(out.contains("다른 저장소"), out);
    }

    @Test
    void 터미널_승인은_콘솔이_없으면_거절한다() {
        assertEquals(77, cli("approve", "A20261218-000000-0000", "P1"));
        assertEquals(77, cli("approve-rule", project, "X"));
    }

    @Test
    void 규칙_초안은_승인하기_전에는_실행에_쓰이지_않는다() throws Exception {
        JsonNode d = tool("draft_rules", "{\"projectId\":\"%s\",\"model\":\"m\",\"rules\":[%s,%s]}".formatted(project, RULE,
                RULE.replace("PAYABLE_NOT_NEGATIVE", "BAD_RULE").replace("\"payable\"", "\"payable\",\"run\":\"rm\""))).json();
        assertEquals("pending", d.path("rules").get(0).path("status").asString());
        assertEquals("refused", d.path("rules").get(1).path("status").asString());

        String id = analyzed();
        tool("propose_inputs", inputs(id, over("c1")));
        Tool refused = tool("start_run", ids(id, "P1"));
        assertTrue(refused.error && refused.text.startsWith("NO_APPROVED_RULES"), refused.text);
        assertTrue(fake.calls.isEmpty());

        Res ok = decide("/api/projects/" + project + "/rules/PAYABLE_NOT_NEGATIVE/decision", "{\"decision\":\"adopted\",\"by\":\"테스트\"}");
        assertEquals(200, ok.status, ok.body);
        assertTrue(ok.json.path("ruleVersion").asString().startsWith("custom:" + project + "@"));
        assertError(decide("/api/projects/" + project + "/rules/PAYABLE_NOT_NEGATIVE/decision", "{\"decision\":\"rejected\"}"), 409, "ALREADY_DECIDED");
        finished(tool("start_run", ids(id, "P1")).json().path("runId").asString());
        List<String> args = fake.calls.get(0);
        JsonNode used = JSON.readTree(Path.of(args.get(args.indexOf("--rules") + 1)).toFile());
        assertEquals(1, used.size());
        assertEquals("PAYABLE_NOT_NEGATIVE", used.get(0).path("id").asString());
        assertTrue(args.contains("--adapter"));
    }

    @Test
    void 점검할_때_남아_있던_규칙_후보를_결과에_적고_나중에_승인해도_그_기록은_그대로다() throws Exception {
        String second = RULE.replace("PAYABLE_NOT_NEGATIVE", "SECOND");
        assertFalse(tool("draft_rules", "{\"projectId\":\"%s\",\"rules\":[%s,%s,%s]}".formatted(project, RULE, second,
                RULE.replace("PAYABLE_NOT_NEGATIVE", "THIRD"))).error);
        String rules = "/api/projects/" + project + "/rules/";
        assertEquals(200, decide(rules + "PAYABLE_NOT_NEGATIVE/decision", "{\"decision\":\"adopted\"}").status);
        assertEquals(200, decide(rules + "THIRD/decision", "{\"decision\":\"rejected\"}").status);
        String id = analyzed();
        tool("propose_inputs", inputs(id, over("c1")));
        String run = tool("start_run", ids(id, "P1")).json().path("runId").asString();
        finished(run);
        assertEquals(200, decide(rules + "SECOND/decision", "{\"decision\":\"adopted\"}").status);
        JsonNode pending = get("/api/runs/" + run).json.path("pendingRules");
        assertEquals(1, pending.size(), pending.toString());
        assertEquals("SECOND", pending.get(0).path("id").asString());
        assertFalse(pending.get(0).path("title").asString().isBlank());
    }

    @Test
    void 승인한_규칙도_결정을_취소하고_고치고_지울_수_있다() throws Exception {
        assertFalse(tool("draft_rules", "{\"projectId\":\"%s\",\"rules\":[%s]}".formatted(project, RULE)).error);
        String rules = "/api/projects/" + project + "/rules";
        String one = rules + "/PAYABLE_NOT_NEGATIVE";
        assertError(decide(one + "/decision", "{\"decision\":\"pending\"}"), 409, "NOT_DECIDED");
        assertEquals(200, decide(one + "/decision", "{\"decision\":\"adopted\",\"by\":\"테스트\"}").status);

        // 결정 취소: 초안으로 돌아가 판정에서 빠지고, 승인했던 기록은 남는다
        assertError(post(one + "/decision", "{\"decision\":\"pending\"}"), 403, "APPROVAL_NOT_FROM_PERSON");
        Res reopened = decide(one + "/decision", "{\"decision\":\"pending\"}");
        assertEquals(200, reopened.status, reopened.body);
        JsonNode r = reopened.json.path("rules").get(0);
        assertEquals("pending", r.path("decision").path("status").asString());
        assertEquals("reopened", r.path("history").get(0).path("event").asString());
        assertEquals("adopted", r.path("history").get(0).path("decision").path("status").asString());
        assertEquals("테스트", r.path("history").get(0).path("decision").path("by").asString());
        assertTrue(reopened.json.path("ruleVersion").isNull());
        assertEquals(200, decide(one + "/decision", "{\"decision\":\"adopted\"}").status);

        // 고쳐서 다시 넣기: 화면에서 replace를 켠 것만. 승인했던 규칙은 초안으로 돌아가고 예전 내용이 기록에 남는다
        String fixed = "{\"requirement\":\"결제 금액은 1원 이상\",\"replace\":true,\"rule\":" + RULE.substring(RULE.indexOf("\"rule\":") + 7, RULE.length() - 1).replace("\"right\":0", "\"right\":1") + "}";
        assertError(decide(rules, fixed.replace("\"replace\":true,", "")), 409, "RULE_EXISTS");
        assertError(post(rules, fixed), 403, "FORBIDDEN_ORIGIN");
        Res replaced = decide(rules, fixed);
        assertEquals(200, replaced.status, replaced.body);
        assertEquals(1, replaced.json.path("rules").size());
        r = replaced.json.path("rules").get(0);
        assertEquals("pending", r.path("decision").path("status").asString());
        assertEquals(1, r.path("rule").path("right").asInt());
        assertEquals("screen", r.path("draftedBy").path("tool").asString());
        assertEquals(2, r.path("history").size());
        assertEquals("replaced", r.path("history").get(1).path("event").asString());
        assertEquals(0, r.path("history").get(1).path("rule").path("right").asInt());
        // AI가 같은 id로 다시 넣어도 사람이 넣은 초안을 바꾸지 못한다
        assertEquals("refused", tool("draft_rules", "{\"projectId\":\"%s\",\"rules\":[%s]}".formatted(project, RULE)).json().path("rules").get(0).path("status").asString());

        // 지우기: 승인과 같은 문을 지난다. 지운 규칙은 판정에서 빠지고 기록 파일에 남는다
        assertEquals(200, decide(one + "/decision", "{\"decision\":\"adopted\"}").status);
        assertError(send(HttpRequest.newBuilder(URI.create(base() + one)).DELETE().build()), 403, "APPROVAL_NOT_FROM_PERSON");
        Res gone = send(HttpRequest.newBuilder(URI.create(base() + one)).header("Origin", base()).DELETE().build());
        assertEquals(200, gone.status, gone.body);
        assertEquals(0, gone.json.path("rules").size());
        assertTrue(gone.json.path("ruleVersion").isNull());
        assertError(send(HttpRequest.newBuilder(URI.create(base() + one)).header("Origin", base()).DELETE().build()), 404, "RULE_NOT_FOUND");
        JsonNode removed = JSON.readTree(TMP.resolve("projects").resolve(project).resolve("rules-removed.json").toFile());
        assertEquals("adopted", removed.get(0).path("decision").path("status").asString());
        assertTrue(removed.get(0).path("removedAt").isString());
        // 지운 id로 다시 넣을 수 있다
        assertEquals("pending", tool("draft_rules", "{\"projectId\":\"%s\",\"rules\":[%s]}".formatted(project, RULE)).json().path("rules").get(0).path("status").asString());
    }

    @Test
    void 승인은_화면이나_사람이_연_터미널만_할_수_있고_AI는_할_수_없다() throws Exception {
        assertFalse(tool("draft_rules", "{\"projectId\":\"%s\",\"rules\":[%s]}".formatted(project, RULE)).error);
        String path = "/api/projects/" + project + "/rules/PAYABLE_NOT_NEGATIVE/decision";
        String body = "{\"decision\":\"adopted\",\"by\":\"테스트\"}";

        // Origin도 승인용 값도 없는 요청(MCP로 이어진 AI나 스크립트가 이 PC에서 직접 부른 것)은 거절한다
        assertError(post(path, body), 403, "APPROVAL_NOT_FROM_PERSON");
        assertError(post("/api/analyses/A-none/proposals/P1/decision", body), 403, "APPROVAL_NOT_FROM_PERSON");
        assertError(post("/api/projects/" + project + "/adapter/decision", "{\"decision\":\"adopted\"}"), 403, "APPROVAL_NOT_FROM_PERSON");
        // 틀린 값과 다른 사이트도 거절한다
        assertError(decideWith(path, body, ApprovalToken.HEADER, "guess"), 403, "APPROVAL_NOT_FROM_PERSON");
        assertError(decideWith(path, body, "Origin", "https://evil.example"), 403, "FORBIDDEN_ORIGIN");
        assertEquals("pending", get("/api/projects/" + project + "/rules").json.path("rules").get(0).path("decision").path("status").asString());

        // 서버가 켤 때 작업 폴더에 둔 값은 소유자만 읽을 수 있고, 어떤 응답에도 실리지 않는다
        Path file = ApprovalToken.fileIn(TMP.resolve("data"));
        String token = ApprovalToken.read(TMP.resolve("data"));
        assertNotNull(token);
        assertTrue(token.length() >= 40, token);
        if (java.nio.file.FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            assertEquals("rw-------", java.nio.file.attribute.PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
        }
        for (String read : List.of("/api/system", "/api/projects/" + project, "/api/projects/" + project + "/rules")) {
            assertFalse(get(read).body.contains(token), read);
        }
        assertFalse(tool("list_projects", "{}").text.contains(token));

        // 사람이 연 터미널(mergeguard approve-rule)은 그 값을 보내 승인한다
        Res ok = decideWith(path, body, ApprovalToken.HEADER, token);
        assertEquals(200, ok.status, ok.body);
        assertEquals("adopted", ok.json.path("rules").get(0).path("decision").path("status").asString());
    }

    @Test
    void 승인용_값은_켤_때마다_새로_만든다() throws Exception {
        Path dir = Files.createTempDirectory("mg-approval");
        new ApprovalToken(dir);
        String first = ApprovalToken.read(dir);
        new ApprovalToken(dir);
        assertNotEquals(first, ApprovalToken.read(dir));
        assertEquals(null, ApprovalToken.read(dir.resolve("none")));
    }

    // ------------------------------------------------------------ 분석

    @Test
    void 화면에서_요청한_분석을_이어받아_근거를_직접_확인한다() throws Exception {
        Res req = post("/api/analyses", "{\"projectId\":\"%s\",\"a\":\"feature/coupon\",\"b\":\"feature/point\"}".formatted(project));
        assertEquals(202, req.status, req.body);
        assertEquals("requested", req.json.path("status").asString());
        assertEquals("clean", req.json.path("git").path("merge").asString());
        String id = req.json.path("id").asString();

        Tool t = tool("start_analysis", "{\"analysisId\":\"" + id + "\",\"model\":\"m\"}");
        assertTrue(t.text.contains("class Coupon") && t.text.contains("class Point"), t.text);
        assertEquals("in_progress", get("/api/analyses/" + id).json.path("status").asString());

        JsonNode s = tool("submit_analysis", analysis(id, "o.payable -= n;", "지어낸 코드")).json();
        JsonNode i = s.path("ai").path("interactions").get(0);
        assertEquals("I1", i.path("id").asString());
        assertTrue(i.path("evidence").get(0).path("verified").asBoolean());
        assertEquals("4행", i.path("evidence").get(0).path("found").asString());
        assertFalse(i.path("evidence").get(1).path("verified").asBoolean(true));
        assertEquals("done", get("/api/analyses/" + id).json.path("status").asString());
        assertTrue(tool("submit_analysis", analysis(id, "a", "b")).text.startsWith("NOT_IN_PROGRESS"));
    }

    @Test
    void 도구가_돌려주는_코드에서_비밀_값을_가리고_수정안에는_원래_값을_남긴다() throws Exception {
        approveRule();
        String point = "class Point {\n    static final String API_TOKEN = \"hunter2-do-not-send\";\n    void use(Order o, int n) {\n        if (n > o.price) return;\n        o.payable -= n;\n    }\n}\n";
        TestRepos.git(repo, "switch", "-q", "feature/point");
        Files.writeString(repo.resolve("src/main/java/Point.java"), point);
        TestRepos.git(repo, "commit", "-q", "-a", "-m", "token");
        TestRepos.git(repo, "switch", "-q", "main");

        String id = post("/api/analyses", "{\"projectId\":\"%s\",\"a\":\"feature/coupon\",\"b\":\"feature/point\"}".formatted(project)).json.path("id").asString();
        Tool t = tool("start_analysis", "{\"analysisId\":\"" + id + "\",\"model\":\"m\"}");
        assertFalse(t.text.contains("hunter2"), t.text);
        java.util.regex.Matcher shown = java.util.regex.Pattern.compile("API_TOKEN = \"(\\[MASKED-\\d+])\"").matcher(t.text);
        assertTrue(shown.find(), t.text);
        Tool file = tool("read_file", "{\"analysisId\":\"" + id + "\",\"version\":\"B\",\"path\":\"src/main/java/Point.java\"}");
        assertTrue(file.text.contains("2\t    static final String API_TOKEN = \"" + shown.group(1) + "\";"), file.text);

        // 가린 줄을 그대로 인용해도 근거로 확인된다
        JsonNode s = tool("submit_analysis", analysis(id, "o.payable -= n;", "API_TOKEN = \\\"" + shown.group(1) + "\\\"")).json();
        assertTrue(s.path("ai").path("interactions").get(0).path("evidence").get(1).path("verified").asBoolean(), s.toString());
        assertFalse(s.toString().contains("hunter2"));
        String run = ran(id);
        // 파일 전체를 다시 쓰는 수정안에 표시가 들어 있어도 저장소에는 원래 값이 남는다
        String content = point.replace("n > o.price", "n > o.payable").replace("hunter2-do-not-send", shown.group(1));
        String ask = JSON.writeValueAsString(Map.of("analysisId", id, "runId", run, "title", "t", "reason", "r", "summary", "s",
                "files", List.of(Map.of("path", "src/main/java/Point.java", "content", content))));
        Tool fix = tool("propose_fix", ask);
        assertFalse(fix.error || fix.text.contains("hunter2"), fix.text);
        String diff = get("/api/analyses/" + id).json.path("proposals").get(1).path("fix").path("diff").asString();
        assertTrue(diff.contains("+        if (n > o.payable)") && diff.contains(" \"hunter2-do-not-send\"") && !diff.contains("MASKED"), diff);
        // 저장한 인용과 글에는 표시가 남고, 다른 프로젝트에서는 이 표시를 되돌리지 않는다
        JsonNode saved = get("/api/analyses/" + id).json;
        assertTrue(saved.path("ai").path("interactions").get(0).path("evidence").get(1).path("quote").asString().contains(shown.group(1)), saved.toString());
        Tool titled = tool("propose_inputs", inputs(id, over("c9")).replaceFirst("\"title\":\"", "\"title\":\"" + shown.group(1) + " "));
        assertFalse(titled.error || titled.text.contains("hunter2"), titled.text);
        assertFalse(get("/api/analyses/" + id).json.path("proposals").get(2).toString().contains("hunter2"));
        setUp();
        approveRule();
        String other = analyzed();
        String otherAsk = JSON.writeValueAsString(Map.of("analysisId", other, "runId", ran(other), "title", "t", "reason", "r", "summary", "s",
                "files", List.of(Map.of("path", "src/main/java/Point.java", "content", content))));
        Tool crossed = tool("propose_fix", otherAsk);
        assertTrue(crossed.error && crossed.text.startsWith("INVALID_REQUEST: [MASKED-") && !crossed.text.contains("hunter2"), crossed.text);
        assertTrue(tool("propose_fix", ask.replaceAll("\\[MASKED-\\d+]", "[MASKED-9999]")).text.startsWith("INVALID_REQUEST: [MASKED-"));
    }

    @Test
    void 시작_전인_분석은_화면에서_지울_수_있고_시작한_분석은_지우지_않는다() throws Exception {
        String body = "{\"projectId\":\"%s\",\"a\":\"feature/coupon\",\"b\":\"feature/point\"}".formatted(project);
        String waiting = post("/api/analyses", body).json.path("id").asString();
        HttpRequest.Builder del = HttpRequest.newBuilder(URI.create(base() + "/api/analyses/" + waiting)).DELETE();
        // 스크립트나 AI 도구는 지우지 못한다
        assertError(send(del.build()), 403, "FORBIDDEN_ORIGIN");
        assertEquals(204, send(del.header("Origin", base()).build()).status);
        assertError(get("/api/analyses/" + waiting), 404, "ANALYSIS_NOT_FOUND");
        assertFalse(get("/api/analyses").body.contains(waiting));

        String started = post("/api/analyses", body).json.path("id").asString();
        tool("start_analysis", "{\"analysisId\":\"" + started + "\",\"model\":\"m\"}");
        assertError(send(HttpRequest.newBuilder(URI.create(base() + "/api/analyses/" + started)).DELETE().header("Origin", base()).build()),
                409, "ANALYSIS_NOT_CANCELLABLE");
        assertEquals("in_progress", get("/api/analyses/" + started).json.path("status").asString());
    }

    @Test
    void 없는_브랜치와_분석_뒤_바뀐_브랜치는_거절한다() throws Exception {
        assertError(post("/api/analyses", "{\"projectId\":\"%s\",\"a\":\"nope\",\"b\":\"feature/point\"}".formatted(project)), 400, "UNKNOWN_BRANCH");
        approveRule();
        String id = analyzed();
        tool("propose_inputs", inputs(id, over("c1")));
        TestRepos.git(repo, "switch", "-q", "feature/point");
        TestRepos.git(repo, "commit", "-q", "--allow-empty", "-m", "moved");
        assertTrue(tool("start_run", ids(id, "P1")).text.startsWith("BRANCH_MOVED"));
        assertTrue(fake.calls.isEmpty());
    }

    @Test
    void 분석_실패는_이유와_함께_남고_제안_0건과_구분된다() throws Exception {
        String id = start();
        tool("fail_analysis", "{\"analysisId\":\"%s\",\"code\":\"TOO_LARGE\",\"message\":\"변경이 너무 큼\"}".formatted(id));
        JsonNode a = get("/api/analyses/" + id).json;
        assertEquals("failed", a.path("status").asString());
        assertEquals("TOO_LARGE", a.path("error").path("code").asString());
    }

    @Test
    void 터미널에서_점검을_시작하고_결과를_종료_코드로_받는다() throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        Cli cli = new Cli(TMP.resolve("projects"), TMP, "http://127.0.0.1:" + env.getProperty("local.server.port"),
                new PrintStream(b, true, java.nio.charset.StandardCharsets.UTF_8));
        cli.pollMillis = 50;
        assertEquals(3, cli.run(new String[] {"check", project, "feature/coupon", "feature/point"}, null),
                "승인된 규칙이 없으면 위반(1)과 구분되는 코드: " + b);
        assertTrue(b.toString(java.nio.charset.StandardCharsets.UTF_8).contains("승인된 규칙이 없어"), b.toString());
        approveRule();
        b.reset();
        int code = cli.run(new String[] {"check", project, "feature/coupon", "feature/point"}, null);
        String text = b.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(1, code, text);
        assertTrue(text.contains("규칙 위반 1건") && text.contains("S23: 기대") && text.contains("/#/runs/R"), text);
        assertTrue(fake.calls.get(0).contains("feature/coupon"), "실행기가 받은 브랜치");
        b.reset();
        assertEquals(3, cli.run(new String[] {"check", project, "feature/coupon", "feature/point", "--fixed", "nope"}, null), b.toString());
        assertTrue(b.toString(java.nio.charset.StandardCharsets.UTF_8).contains("nope"), "없는 고친 브랜치는 시작 전에 알린다");
    }

    // ------------------------------------------------------------ 입력 제안

    @Test
    void 입력_제안은_스키마와_중복을_검사하고_탈락해도_기록에_남는다() throws Exception {
        approveRule();
        String id = analyzed();
        JsonNode r = tool("propose_inputs", inputs(id, over("c1"), over("other-id"), over("c3").replace("\"price\":10000", "\"price\":-1"))).json();
        assertEquals("valid", r.get(0).path("check").path("status").asString(), r.toString());
        assertEquals("invalid", r.get(1).path("check").path("status").asString());
        assertTrue(r.get(1).path("check").path("reasons").get(0).asString().contains("P1"));
        assertEquals("invalid", r.get(2).path("check").path("status").asString());
        assertTrue(tool("start_run", ids(id, "P3")).text.startsWith("PROPOSAL_INVALID"));
        assertEquals(2, get("/api/analyses/" + id).json.path("counts").path("invalid").asInt());
    }

    @Test
    void 클로드가_실행하면_검토_대기_사람이_실행하면_채택_고쳐_실행하면_수정이다() throws Exception {
        approveRule();
        String id = analyzed();
        tool("propose_inputs", inputs(id, over("c1"), over("c2").replace("7000", "7001"), over("c3").replace("7000", "7002")));
        String run = tool("start_run", ids(id, "P1")).json().path("runId").asString();
        finished(run);
        assertEquals("pending", decision(id, "P1"));
        JsonNode d = get("/api/runs/" + run).json;
        assertEquals(id, d.path("analysisId").asString());
        assertEquals("P1", d.path("proposalId").asString());
        assertEquals(id, get("/api/runs/" + run + "/ai").json.path("id").asString());

        assertEquals(202, post("/api/analyses/" + id + "/proposals/P2/run", "").status);
        assertEquals("adopted", decision(id, "P2"));

        ObjectNode body = JSON.createObjectNode().put("projectId", project).put("a", "feature/coupon").put("b", "feature/point")
                .put("analysisId", id).put("proposalId", "P3");
        body.set("input", JSON.readTree(over("c3")));
        Res edited = post("/api/runs", body.toString());
        assertEquals(202, edited.status, edited.body);
        assertEquals("modified", decision(id, "P3"));

        Res rejected = decide("/api/analyses/" + id + "/proposals/P1/decision", "{\"decision\":\"rejected\",\"note\":\"중복\",\"by\":\"테스트\"}");
        assertEquals(200, rejected.status, rejected.body);
        JsonNode c = rejected.json.path("counts");
        assertEquals(List.of(0, 1, 1, 1), List.of(c.path("pending").asInt(), c.path("adopted").asInt(), c.path("modified").asInt(), c.path("rejected").asInt()));
        assertTrue(tool("start_run", ids(id, "P1")).text.startsWith("ALREADY_DECIDED"));
    }

    // ------------------------------------------------------------ 설명과 수정안

    @Test
    void 원인_설명은_실행_기록과_다르면_탈락한다() throws Exception {
        approveRule();
        String id = analyzed();
        String run = ran(id);
        String ok = explain(id, run, "S23", 1);
        assertEquals("valid", tool("explain_result", ok).json().get(0).path("check").path("status").asString());
        JsonNode wrongCount = tool("explain_result", explain(id, run, "S23", 2)).json().get(0);
        assertEquals("invalid", wrongCount.path("check").path("status").asString());
        assertEquals("1건", wrongCount.path("evidence").get(1).path("found").asString());
        assertEquals("invalid", tool("explain_result", explain(id, run, "없는대상", 1)).json().get(0).path("check").path("status").asString());
    }

    @Test
    void 수정안은_사람이_채택한_뒤에만_브랜치가_생기고_재검증된다() throws Exception {
        approveRule();
        String id = analyzed();
        String run = ran(id);
        Map<String, String> before = RunApiTest.hashTree(repo);
        Tool fix = tool("propose_fix", fix(id, run, "src/main/java/Point.java"));
        assertFalse(fix.error, fix.text);
        assertTrue(fix.json().path("diff").asString().contains("o.payable"));
        assertTrue(tool("start_run", ids(id, "P2")).text.startsWith("REVIEW_REQUIRED"));
        assertError(post("/api/analyses/" + id + "/proposals/P2/run", ""), 409, "REVIEW_REQUIRED");
        assertEquals(before, RunApiTest.hashTree(repo));
        assertTrue(tool("propose_fix", fix(id, run, "build.gradle")).text.startsWith("INVALID_FIX"));

        Res ok = decide("/api/analyses/" + id + "/proposals/P2/decision", "{\"decision\":\"adopted\",\"by\":\"테스트\"}");
        assertEquals(200, ok.status, ok.body);
        JsonNode f = ok.json.path("proposals").get(1).path("fix");
        assertTrue(f.path("branchCreated").asBoolean());
        String re = tool("start_run", ids(id, "P2")).json().path("runId").asString();
        JsonNode done = finished(re);
        assertEquals("fixed-recheck", done.path("kind").asString());
        assertEquals(run, done.path("parentRunId").asString());
        List<String> args = fake.calls.get(1);
        assertEquals(f.path("branch").asString(), args.get(args.indexOf("--fixed") + 1));
        Res report = get("/api/analyses/" + id + "/report");
        assertTrue(report.body.contains(re) && report.body.contains("채택 1"), report.body);
        assertTrue(report.body.contains("위반 1건 중 0건 수정본에서 해결"), report.body);

        TestRepos.git(repo, "branch", "-f", f.path("branch").asString(), "main");
        assertTrue(tool("start_run", ids(id, "P2")).text.startsWith("BRANCH_MOVED"));
    }

    // ------------------------------------------------------------ MCP 규약

    @Test
    void MCP_초기화와_알림과_출처_검사() throws Exception {
        Res init = post("/mcp", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-06-18\"}}");
        assertEquals("2025-06-18", init.json.path("result").path("protocolVersion").asString());
        assertEquals(202, post("/mcp", "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}").status);
        assertEquals(405, get("/mcp").status);
        assertEquals(-32601, post("/mcp", "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"nope\"}").json.path("error").path("code").asInt());
        Res evil = send(HttpRequest.newBuilder(URI.create(base() + "/mcp")).header("Content-Type", "application/json")
                .header("Origin", "https://evil.example").POST(HttpRequest.BodyPublishers.ofString("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}")).build());
        assertEquals(403, evil.status);
    }

    @Test
    void MCP_도구에는_사람의_결정을_대신하는_기능이_없다() throws Exception {
        JsonNode tools = post("/mcp", "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}").json.path("result").path("tools");
        List<String> names = new ArrayList<>();
        tools.forEach(t -> {
            names.add(t.path("name").asString());
            assertEquals("object", t.path("inputSchema").path("type").asString());
        });
        assertEquals(14, names.size());
        assertTrue(names.stream().noneMatch(n -> n.matches(".*(approve|adopt|decide|reject).*")), names.toString());
        assertTrue(tool("approve", "{}").text.startsWith("UNKNOWN_TOOL"));
    }

    // ------------------------------------------------------------ 도우미

    static final String RULE = "{\"requirement\":\"결제 금액은 0원보다 작을 수 없다\",\"rule\":{\"id\":\"PAYABLE_NOT_NEGATIVE\",\"title\":\"결제 금액\","
            + "\"type\":\"each\",\"table\":\"orders\",\"subject\":[\"id\"],\"field\":\"payable\",\"op\":\">=\",\"right\":0}}";

    void approveRule() throws Exception {
        assertFalse(tool("draft_rules", "{\"projectId\":\"%s\",\"rules\":[%s]}".formatted(project, RULE)).error);
        assertEquals(200, decide("/api/projects/" + project + "/rules/PAYABLE_NOT_NEGATIVE/decision", "{\"decision\":\"adopted\"}").status);
    }

    String start() throws Exception {
        tool("start_analysis", "{\"projectId\":\"%s\",\"a\":\"feature/coupon\",\"b\":\"feature/point\"}".formatted(project));
        return get("/api/analyses?limit=1").json.get(0).path("id").asString();
    }

    String analyzed() throws Exception {
        String id = start();
        assertFalse(tool("submit_analysis", analysis(id, "o.payable -= n;", "n > o.price")).error);
        return id;
    }

    String ran(String id) throws Exception {
        tool("propose_inputs", inputs(id, over("c1")));
        String run = tool("start_run", ids(id, "P1")).json().path("runId").asString();
        finished(run);
        return run;
    }

    static String analysis(String id, String q1, String q2) {
        String side = "{\"side\":\"%s\",\"summary\":\"s\",\"reads\":[{\"state\":\"Order.price\",\"evidence\":[]}],\"writes\":[]}";
        return "{\"analysisId\":\"%s\",\"summary\":\"요약\",\"changes\":[%s,%s],\"interactions\":[{\"state\":\"Order.payable\",\"title\":\"t\",\"reason\":\"r\",\"evidence\":[%s,%s]}]}"
                .formatted(id, side.formatted("A"), side.formatted("B"), code(q1), code(q2));
    }

    static String code(String quote) {
        return "{\"kind\":\"code\",\"version\":\"MERGED\",\"path\":\"src/main/java/Point.java\",\"line\":4,\"quote\":\"" + quote + "\"}";
    }

    static String over(String caseId) {
        return "{\"caseId\":\"" + caseId + "\",\"domain\":\"custom\",\"values\":{\"orders\":[{\"id\":\"O1\",\"price\":10000,\"coupon\":7000,\"points\":4000}]}}";
    }

    static String inputs(String id, String... inputs) {
        List<String> l = new ArrayList<>();
        for (String i : inputs) {
            l.add("{\"title\":\"t\",\"reason\":\"r\",\"interactionId\":\"I1\",\"input\":" + i + "}");
        }
        return "{\"analysisId\":\"" + id + "\",\"model\":\"m\",\"inputs\":[" + String.join(",", l) + "]}";
    }

    static String ids(String id, String pid) {
        return "{\"analysisId\":\"" + id + "\",\"proposalId\":\"" + pid + "\"}";
    }

    static String explain(String id, String run, String subject, int count) {
        return ("{\"analysisId\":\"%s\",\"runId\":\"%s\",\"rule\":\"NOTICE_DUPLICATE\",\"subjectId\":\"%s\",\"title\":\"t\",\"reason\":\"r\",\"cause\":\"c\","
                + "\"evidence\":[%s,{\"kind\":\"observation\",\"version\":\"MERGED\",\"match\":{\"id\":\"S23\",\"payable\":-1000},\"count\":%d}]}")
                .formatted(id, run, subject, code("n > o.price"), count);
    }

    static String fix(String id, String run, String path) {
        return ("{\"analysisId\":\"%s\",\"runId\":\"%s\",\"title\":\"t\",\"reason\":\"r\",\"summary\":\"남은 금액과 비교\","
                + "\"files\":[{\"path\":\"%s\",\"find\":\"n > o.price\",\"replace\":\"n > o.payable\"}]}").formatted(id, run, path);
    }

    String decision(String id, String pid) throws Exception {
        for (JsonNode p : get("/api/analyses/" + id).json.path("proposals")) {
            if (p.path("id").asString().equals(pid)) {
                return p.path("decision").path("status").asString();
            }
        }
        throw new AssertionError(pid);
    }

    JsonNode finished(String run) throws Exception {
        JsonNode r = tool("get_run", "{\"runId\":\"" + run + "\",\"waitSeconds\":20}").json();
        assertEquals("done", r.path("status").asString(), r.toString());
        return get("/api/runs/" + run).json;
    }

    record Tool(boolean error, String text) {
        JsonNode json() {
            assertFalse(error, text);
            return JSON.readTree(text);
        }
    }

    Tool tool(String name, String args) throws Exception {
        Res r = post("/mcp", "{\"jsonrpc\":\"2.0\",\"id\":9,\"method\":\"tools/call\",\"params\":{\"name\":\"" + name + "\",\"arguments\":" + args + "}}");
        assertEquals(200, r.status, r.body);
        JsonNode x = r.json.path("result");
        return new Tool(x.path("isError").asBoolean(), x.path("content").get(0).path("text").asString());
    }

    String out = "";

    int cli(String... args) {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int code = new Cli(TMP.resolve("projects"), TMP, "http://127.0.0.1:1", new PrintStream(b, true, java.nio.charset.StandardCharsets.UTF_8)).run(args, null);
        out = b.toString(java.nio.charset.StandardCharsets.UTF_8);
        return code;
    }

    void assertError(Res r, int status, String code) {
        assertEquals(status, r.status, r.body);
        assertEquals(code, r.json.path("error").asString(), r.body);
    }

    record Res(int status, String body, JsonNode json) {
    }

    String base() {
        return "http://127.0.0.1:" + env.getProperty("local.server.port");
    }

    Res get(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base() + path)).GET().build());
    }

    Res post(String path, String body) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    /** 승인·거절: 화면에서 누른 것처럼 같은 출처의 Origin을 붙인다 */
    Res decide(String path, String body) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json").header("Origin", base())
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    Res decideWith(String path, String body, String header, String value) throws Exception {
        return send(HttpRequest.newBuilder(URI.create(base() + path)).header("Content-Type", "application/json").header(header, value)
                .POST(HttpRequest.BodyPublishers.ofString(body)).build());
    }

    Res send(HttpRequest req) throws Exception {
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        JsonNode n = null;
        try {
            n = r.body().isBlank() ? null : JSON.readTree(r.body());
        } catch (Exception ignored) {
            // 텍스트 응답
        }
        return new Res(r.statusCode(), r.body(), n);
    }
}
