package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.sun.net.httpserver.HttpServer;

import mergeguard.runner.probe.HttpProbe;
import mergeguard.runner.probe.ProbeCall;
import mergeguard.runner.probe.ProbeResult;
import mergeguard.verdict.Outcome;
import mergeguard.verdict.Version;

/** 직접 등록한 프로젝트의 연결부. 앱은 가짜 HTTP 서버, 관측값은 손으로 쓴 값이다. */
class CustomDomainTest {
    static final String ADAPTER = """
            {"schemaVersion":1,"profile":"mergeguard","featuresPath":"/mg/features","resetPath":"/mg/reset",
             "steps":[{"name":"order","method":"POST","path":"/orders","body":{"id":"$id"}},
                      {"name":"coupon","feature":"COUPON","method":"POST","path":"/orders/{id}/coupon","accept":[409]}],
             "observe":[{"name":"orders","path":"/mg/orders"}],"inputSchema":{"type":"object"}}""";
    static final String RULES = """
            [{"id":"PAY","title":"t","type":"each","table":"orders","subject":["id"],"field":"pay","op":">=","right":0}]""";
    static final String INPUT = "{\"caseId\":\"c-1\",\"domain\":\"custom\",\"values\":{\"id\":\"O1\"}}";

    private HttpServer server;
    private final List<String> received = new ArrayList<>();

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private Domain domain() {
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), ADAPTER, RULES);
        assertInstanceOf(CustomDomain.class, d);
        assertTrue(d.parse());
        return d;
    }

    private ProbeResult probe(Domain d, String features, int couponStatus, String rows) throws IOException {
        return probe(d, null, features, couponStatus, 200, rows);
    }

    private ProbeResult probe(Domain d, Version v, String features, int couponStatus, int rowsStatus, String rows) throws IOException {
        Map<String, Object[]> routes = new HashMap<>(Map.of(
                "GET /mg/features", new Object[] {200, "{\"features\":" + features + "}"},
                "POST /mg/reset", new Object[] {204, ""},
                "POST /orders", new Object[] {201, ""},
                "POST /orders/O1/coupon", new Object[] {couponStatus, ""},
                "GET /mg/orders", new Object[] {rowsStatus, rows}));
        stop();
        received.clear();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            String key = ex.getRequestMethod() + " " + ex.getRequestURI().getPath();
            received.add(key);
            Object[] r = routes.getOrDefault(key, new Object[] {404, ""});
            byte[] b = ((String) r[1]).getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders((int) r[0], b.length == 0 ? -1 : b.length);
            if (b.length > 0) {
                ex.getResponseBody().write(b);
            }
            ex.close();
        });
        server.start();
        ProbeCall call = d.probeCall(2, v);
        assertEquals(List.of("--spring.profiles.active=mergeguard"), call.appArgs());
        assertEquals(HttpProbe.class.getName(), call.mainClass());
        return call.inProcess().apply("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @Test
    void 꺼진_기능의_단계는_보내지_않고_SKIPPED로_남긴다() throws IOException {
        Domain d = domain();
        HttpProbe.Result r = (HttpProbe.Result) probe(d, "[]", 200, "[{\"id\":\"O1\",\"pay\":100}]");
        assertEquals("OK", r.status(), r.detail());
        assertEquals("SKIPPED", r.responses().get("coupon"));
        assertEquals("201", r.responses().get("order"));
        assertFalse(received.contains("POST /orders/O1/coupon"));
    }

    @Test
    void 약속한_4xx만_거절로_받고_404와_500은_관측_실패다() throws IOException {
        Domain d = domain();
        assertEquals("409", ((HttpProbe.Result) probe(d, "[\"COUPON\"]", 409, "[]")).responses().get("coupon"));
        assertEquals("PROBE_FAILED", probe(d, "[\"COUPON\"]", 404, "[]").status());
        assertEquals("PROBE_FAILED", probe(d, "[\"COUPON\"]", 500, "[]").status());
        assertEquals("PROBE_FAILED", probe(d, "[\"COUPON\"]", 200, "{\"not\":\"array\"}").status());
    }

    @Test
    void 주소를_옮긴_브랜치에서_옛_주소의_기능이_사라져도_기능이_어긋났다고_하지_않는다() {
        String moved = """
                {"schemaVersion":1,"readyPath":"/ping",
                 "features":[{"name":"V1","whenFile":"A.java"},{"name":"V2","whenFile":"B.java"},{"name":"QUOTA","whenFile":"Q.java"}],
                 "steps":[{"name":"up","feature":"V1","method":"POST","path":"/v1"},
                          {"name":"up2","feature":"V2","insteadOf":"up","method":"POST","path":"/v2"}],
                 "observe":[{"name":"orders","path":"/orders"}],"inputSchema":{"type":"object"}}""";
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), moved, RULES);
        assertTrue(d.parse());
        java.util.function.BiConsumer<Version, List<String>> seen = (v, features) -> {
            assertNull(d.featureProblem(v, features), v + " " + features);
            d.accept(v, new HttpProbe.Result("OK", "", features, Map.of(), Map.of("orders", List.of()), List.of(), Map.of(), null, null, Map.of(), Map.of()));
        };
        seen.accept(Version.BASE, List.of("V1"));
        seen.accept(Version.A, List.of("QUOTA", "V1"));
        seen.accept(Version.B, List.of("V2"));
        assertNull(d.featureProblem(Version.MERGED, List.of("QUOTA", "V2")), "옛 주소의 V1은 합친 결과에 없어도 된다");
        assertTrue(d.featureProblem(Version.MERGED, List.of("V2")).contains("QUOTA"), "서로 대신하지 않는 기능은 전처럼 본다");
    }

    @Test
    void 기능은_병합본이_두_브랜치의_합집합이어야_한다() throws IOException {
        Domain d = domain();
        for (Object[] x : new Object[][] {{Version.BASE, "[]"}, {Version.A, "[\"COUPON\"]"}, {Version.B, "[\"POINT\"]"}}) {
            ProbeResult r = probe(d, (String) x[1], 200, "[{\"id\":\"O1\",\"pay\":1}]");
            assertNull(d.featureProblem((Version) x[0], r.features()));
            d.accept((Version) x[0], r);
        }
        assertNull(d.featureProblem(Version.MERGED, List.of("POINT", "COUPON")));
        assertTrue(d.featureProblem(Version.MERGED, List.of("COUPON")).contains("POINT"));
        ProbeResult m = probe(d, "[\"COUPON\",\"POINT\"]", 200, "[{\"id\":\"O1\",\"pay\":-5}]");
        d.accept(Version.MERGED, m);
        Domain.Judged j = d.judge();
        assertEquals(Outcome.VIOLATION, j.verdict().outcome());
        assertEquals("PAY/O1", j.verdict().findings().get(0).key().toString());
        assertTrue(d.ruleVersion().matches("custom@[0-9a-f]{12}"), d.ruleVersion());
    }

    @Test
    void 연결_파일이나_규칙이_없으면_입력_오류다() {
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), null, null);
        assertFalse(d.parse());
        assertEquals(Outcome.INVALID_INPUT, d.judge().verdict().outcome());
    }

    @Test
    void 산출물은_plain을_뺀_실행_jar_하나를_찾고_여럿이면_고르지_않는다(@TempDir Path src) throws IOException {
        Domain d = domain();
        Path libs = Files.createDirectories(src.resolve("build/libs"));
        assertNull(d.artifact(src));
        Files.writeString(libs.resolve("shop-0.0.1-plain.jar"), "x");
        Path jar = Files.writeString(libs.resolve("shop-0.0.1.jar"), "x");
        assertEquals(jar, d.artifact(src));
        Files.writeString(libs.resolve("other.jar"), "x");
        assertNull(d.artifact(src));
    }

    // ---- 요청이 성공해야 함(succeeds)과 합친 결과에서만 거절된 요청 알림

    static final String MUST = """
            [{"id":"COUPON_OK","title":"t","type":"succeeds","step":"coupon"}]""";

    /** @param status 쿠폰 요청이 버전마다 받는 응답. 0이면 그 버전에 없는 기능 */
    private Domain fourVersions(String adapter, String rules, int... status) throws IOException {
        return fourVersions(INPUT, "feature/a", "feature/b", adapter, rules, status);
    }

    /** 브랜치마다 정해진 가짜 커밋. newCommit에 적은 브랜치는 새 커밋이 들어온 것으로 본다. */
    private String newCommit = "";
    private boolean rulesOnly;

    private String commit(String branch) {
        return (branch.equals(newCommit) ? "f" : "0").repeat(8) + String.format("%032x", branch.hashCode());
    }

    private Domain fourVersions(String input, String a, String b, String adapter, String rules, int... status) throws IOException {
        Domain d = Domain.forInput(input.getBytes(StandardCharsets.UTF_8), adapter, rules);
        d.branches(a, commit(a), b, commit(b), (then, now) -> rulesOnly);
        assertTrue(d.parse(), d.judge().verdict().reasons().toString());
        for (Version v : Version.REQUIRED) {
            int s = status[v.ordinal()];
            observe(d, v, s, 200, 1);
        }
        settle(d);
        return d;
    }

    /** 실행기(FourVersionRunner)가 모든 버전을 돌린 뒤에 하는 것처럼, 버전마다 답이 달랐던 거절을 그 버전의 관측 실패로 돌린다. */
    private static Map<Version, String> settle(Domain d) {
        Map<Version, String> late = d.settle();
        late.keySet().forEach(v -> d.fail(v, mergeguard.verdict.ObservationStatus.ENVIRONMENT_ERROR));
        return late;
    }

    /** 실행기(FourVersionRunner)가 하는 것처럼 한 버전을 관측해 넘긴다. */
    private void observe(Domain d, Version v, int coupon, int orders, int pay) throws IOException {
        ProbeResult r = probe(d, v, coupon == 0 ? "[]" : "[\"COUPON\"]", coupon, orders, "[{\"id\":\"O1\",\"pay\":" + pay + "}]");
        if ("OK".equals(r.status())) {
            d.accept(v, r);
        } else {
            d.fail(v, d.incomplete(v, r));
        }
    }

    private static final String STRICT = ADAPTER.replace(",\"accept\":[409]", "");

    @Test
    void 성공해야_하는_요청이_병합본에서만_거절되면_accept에_있든_없든_위반이다() throws IOException {
        assertEquals(List.of(Version.BASE, Version.A, Version.B, Version.MERGED), Version.REQUIRED);
        for (String adapter : List.of(STRICT, ADAPTER.replace("409", "403"))) {
            Domain d = fourVersions(adapter, MUST, 0, 0, 200, 403);
            assertEquals(Outcome.VIOLATION, d.judge().verdict().outcome());
            var f = d.judge().verdict().findings().get(0);
            assertEquals("COUPON_OK/coupon", f.key().toString());
            assertEquals(mergeguard.verdict.Classification.MERGE_ONLY, f.classification());
        }
        assertEquals(Outcome.PASS, fourVersions(STRICT, MUST, 0, 0, 200, 200).judge().verdict().outcome());
    }

    @Test
    void 성공해야_하는_요청이라도_404와_500은_위반이_아니라_관측_실패다() throws IOException {
        for (int s : new int[] {404, 500}) {
            Domain d = fourVersions(STRICT, MUST, 0, 0, 200, s);
            assertEquals(Outcome.INCONCLUSIVE, d.judge().verdict().outcome());
            assertTrue(d.notes().toString().contains("merged=" + s), d.notes().toString());
        }
    }

    @Test
    void 규칙이_없으면_병합본에서만_거절된_요청을_알리고_accept에_없으면_통과라고_하지_않는다() throws IOException {
        String expected = "{failedAfterMerge=[{step=coupon, before={BASE=SKIPPED, A=SKIPPED, B=200}, merged=403, rules=[]}]}";
        Domain refused = fourVersions(STRICT, RULES, 0, 0, 200, 403);
        assertEquals(Outcome.INCONCLUSIVE, refused.judge().verdict().outcome());
        assertEquals(List.of("MERGED:REFUSED_AFTER_MERGE(요청 \"coupon\" 응답 403)"), refused.judge().verdict().reasons());
        assertEquals(expected.replace("rules=[]}]}", "rules=[], confirm="), refused.notes().toString().replaceFirst("confirm=.*", "confirm="));
        assertTrue(received.contains("GET /mg/orders"), "거절된 뒤에도 관측까지 이어 간다");
        Domain accepted = fourVersions(ADAPTER.replace("409", "403"), RULES, 0, 0, 200, 403);
        assertEquals(Outcome.PASS, accepted.judge().verdict().outcome());
        assertEquals(expected.replace("rules=[]}]}", "rules=[], confirm="), accepted.notes().toString().replaceFirst("confirm=.*", "confirm="));
    }

    @Test
    void 병합본의_거절_뒤에도_관측을_이어_가_진짜_위반을_가리지_않는다() throws IOException {
        Domain d = fourVersions(STRICT, RULES, 0, 0, 200, 403);
        observe(d, Version.MERGED, 403, 200, -5);
        var v = d.judge().verdict();
        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals("PAY/O1", v.findings().get(0).key().toString());
        assertEquals(mergeguard.verdict.Classification.MERGE_ONLY, v.findings().get(0).classification());
        assertTrue(note(d).containsKey("confirm"), "거절 알림도 함께 남는다");
    }

    @Test
    void 한_브랜치가_혼자_막았거나_버전마다_답이_다른_거절은_전처럼_관측_실패다() throws IOException {
        for (int[] s : new int[][] {{200, 403, 200, 403}, {403, 200, 403, 200}, {403, 403, 403, 409}, {403, 403, 409, 409}}) {
            Domain d = fourVersions(STRICT, RULES, s);
            assertEquals(Outcome.INCONCLUSIVE, d.judge().verdict().outcome());
            assertFalse(d.judge().verdict().reasons().toString().contains("REFUSED_AFTER_MERGE"), d.judge().verdict().reasons().toString());
            assertTrue(d.judge().verdict().reasons().stream().allMatch(r -> r.endsWith(":ENVIRONMENT_ERROR")), d.judge().verdict().reasons().toString());
            assertFalse(d.notes().containsKey("refusedEverywhere"), "버전마다 달랐으면 모두 똑같이 거절했다고 하지 않는다");
        }
        // 404와 5xx는 병합본에서만 나도, 모든 버전에서 똑같이 나도 고장이나 없는 주소일 수 있다
        for (int s : new int[] {404, 500}) {
            assertEquals(List.of("MERGED:ENVIRONMENT_ERROR"), fourVersions(STRICT, RULES, 0, 0, 200, s).judge().verdict().reasons());
            assertEquals(List.of("BASE:ENVIRONMENT_ERROR", "A:ENVIRONMENT_ERROR", "B:ENVIRONMENT_ERROR", "MERGED:ENVIRONMENT_ERROR"),
                    fourVersions(STRICT, RULES, s, s, s, s).judge().verdict().reasons());
        }
    }

    // ---- 그 요청을 받은 모든 버전이 똑같이 거절한 요청

    @Test
    void 모든_버전이_똑같이_거절한_요청은_환경_오류가_아니라_알림이고_끝까지_판정한다() throws IOException {
        Domain d = fourVersions(STRICT, RULES, 403, 403, 403, 403);
        assertEquals(Outcome.PASS, d.judge().verdict().outcome(), d.judge().verdict().reasons().toString());
        assertTrue(received.contains("GET /mg/orders"), "거절된 뒤에도 관측까지 이어 간다");
        assertEquals("{refusedEverywhere=[{step=coupon, responses=403, refused=1, sent=1, versions=[BASE, A, B, MERGED]}]}", d.notes().toString());
        // 그 기능이 있는 버전만 받는 요청이면 받은 버전끼리만 견준다
        Domain some = fourVersions(STRICT, RULES, 0, 0, 409, 409);
        assertEquals(Outcome.PASS, some.judge().verdict().outcome(), some.judge().verdict().reasons().toString());
        assertEquals("{refusedEverywhere=[{step=coupon, responses=409, refused=1, sent=1, versions=[B, MERGED]}]}", some.notes().toString());
    }

    @Test
    void 똑같이_거절된_뒤에_찾은_위반은_그대로_위반이다() throws IOException {
        Domain d = fourVersions(STRICT, RULES, 403, 403, 403, 403);
        observe(d, Version.MERGED, 403, 200, -5);
        assertEquals(Map.of(), settle(d));
        var v = d.judge().verdict();
        assertEquals(Outcome.VIOLATION, v.outcome());
        assertEquals(mergeguard.verdict.Classification.MERGE_ONLY, v.findings().get(0).classification());
        assertTrue(d.notes().containsKey("refusedEverywhere"), "알림도 함께 남는다");
    }

    @Test
    void 버전마다_답이_달랐던_거절은_어느_버전이_어떻게_답했는지_알린다() throws IOException {
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), STRICT, RULES);
        d.branches("fa", commit("fa"), "fb", commit("fb"), (then, now) -> false);
        assertTrue(d.parse());
        int[] status = {403, 200, 403, 200};
        for (Version v : Version.REQUIRED) {
            observe(d, v, status[v.ordinal()], 200, 1);
        }
        Map<Version, String> late = d.settle();
        assertEquals(java.util.Set.of(Version.BASE, Version.B), late.keySet(), "거절한 버전만 관측을 쓰지 않는다");
        String why = late.get(Version.BASE);
        assertTrue(why.contains("\"coupon\" 응답 403") && why.contains("BASE 403, A 200, B 403, MERGED 200"), why);
        assertTrue(why.indexOf("succeeds") < why.indexOf("accept"), why);
    }

    @Test
    void 고친_브랜치도_똑같이_거절하면_알림뿐이고_다르게_거절하면_관측_실패다() throws IOException {
        Domain same = fourVersions(STRICT, RULES, 403, 403, 403, 403);
        observe(same, Version.FIXED, 403, 200, 1);
        assertEquals(Map.of(), settle(same));
        assertEquals(Outcome.PASS, same.judge().verdict().outcome(), same.judge().verdict().reasons().toString());
        Domain other = fourVersions(STRICT, RULES, 403, 403, 403, 403);
        observe(other, Version.FIXED, 409, 200, 1);
        assertEquals(java.util.Set.of(Version.FIXED), settle(other).keySet());
        assertEquals(List.of("FIXED:ENVIRONMENT_ERROR"), other.judge().verdict().reasons());
    }

    @Test
    void 로그인이_안_된_응답은_모든_버전이_똑같아도_입력이_거절된_것으로_보지_않는다() throws IOException {
        Domain d = fourVersions(STRICT, RULES, 401, 401, 401, 401);
        assertEquals(List.of("BASE:ENVIRONMENT_ERROR", "A:ENVIRONMENT_ERROR", "B:ENVIRONMENT_ERROR", "MERGED:ENVIRONMENT_ERROR"), d.judge().verdict().reasons());
        assertFalse(d.notes().containsKey("refusedEverywhere"));
        Domain again = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), STRICT, RULES);
        assertTrue(again.parse());
        for (Version v : Version.REQUIRED) {
            observe(again, v, 401, 200, 1);
        }
        String why = again.settle().get(Version.BASE);
        assertTrue(why.contains("응답 401") && why.contains("로그인") && !why.contains("버전마다"), why);
    }

    @Test
    void 성공해야_하는_요청은_모든_버전이_똑같이_거절해도_규칙이_판정한다() throws IOException {
        Domain d = fourVersions(STRICT, MUST, 403, 403, 403, 403);
        assertEquals(Outcome.VIOLATION, d.judge().verdict().outcome());
        assertFalse(d.notes().containsKey("refusedEverywhere"));
    }

    @Test
    void 연결_시험은_한_버전만_보므로_거절에서_멈춘다() throws IOException {
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), STRICT, RULES);
        assertTrue(d.parse());
        HttpProbe.Result carried = (HttpProbe.Result) probe(d, "[\"COUPON\"]", 403, "[]");
        assertEquals("OK", carried.status(), carried.detail());
        assertEquals(Map.of("coupon", ""), carried.refusals());
        ((CustomDomain) d).singleVersion();
        HttpProbe.Result stopped = (HttpProbe.Result) probe(d, "[\"COUPON\"]", 403, "[]");
        assertEquals("PROBE_FAILED", stopped.status());
        assertEquals(new HttpProbe.Unexpected("coupon", 403), stopped.unexpected());
        assertFalse(received.contains("GET /mg/orders"));
    }

    @Test
    void 예전_실행기가_쓴_관측_입력에는_견주기_표시가_없고_거절에서_멈춘다() {
        tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
        Domain d = domain();
        String old = json.writeValueAsString(d.probeCall(2).input()).replace(",\"compare\":true", "");
        assertFalse(old.contains("compare"), old);
        assertNull(json.readValue(old, HttpProbe.Input.class).compare());
        assertEquals(Boolean.TRUE, json.readValue(json.writeValueAsString(d.probeCall(2).input()), HttpProbe.Input.class).compare());
    }

    @Test
    void 관측_주소가_병합본에서만_거절돼도_환경_오류가_아니라_합친_뒤의_거절이다() throws IOException {
        Domain d = fourVersions(STRICT, RULES, 0, 0, 200, 200);
        observe(d, Version.MERGED, 200, 403, 1);
        assertEquals(List.of("MERGED:REFUSED_AFTER_MERGE"), d.judge().verdict().reasons());
        observe(d, Version.MERGED, 200, 500, 1);
        assertEquals(List.of("MERGED:ENVIRONMENT_ERROR"), d.judge().verdict().reasons());
    }

    @Test
    void 고친_브랜치에서도_거절되면_고쳐졌다고_하지_않는다() throws IOException {
        Domain d = fourVersions(STRICT, RULES, 0, 0, 200, 200);
        observe(d, Version.MERGED, 200, 200, -5);
        observe(d, Version.FIXED, 403, 200, 1);
        assertEquals(List.of("FIXED:REFUSED_AFTER_MERGE(요청 \"coupon\" 응답 403)"), d.judge().verdict().reasons());
        // 위반이 그대로 남았으면 그것을 말한다
        observe(d, Version.FIXED, 403, 200, -5);
        assertEquals(Outcome.VIOLATION, d.judge().verdict().outcome());
        assertEquals(false, d.judge().verdict().findings().get(0).resolvedInFixed());
        // 거절 없이 고쳤으면 전과 같다
        observe(d, Version.FIXED, 200, 200, 1);
        assertEquals(true, d.judge().verdict().findings().get(0).resolvedInFixed());
    }

    @Test
    void 정상으로_확인한_거절은_accept에_없어도_통과를_막지_않고_고친_브랜치에도_같은_응답이면_쓰인다() throws IOException {
        String rules = confirmed(fourVersions(STRICT, RULES, 0, 0, 200, 403));
        Domain d = fourVersions(STRICT, rules, 0, 0, 200, 403);
        assertEquals(Outcome.PASS, d.judge().verdict().outcome());
        assertTrue(note(d).containsKey("expectedBy"));
        observe(d, Version.FIXED, 403, 200, 1);
        assertEquals(Outcome.PASS, d.judge().verdict().outcome());
        observe(d, Version.FIXED, 409, 200, 1);
        assertEquals(List.of("FIXED:REFUSED_AFTER_MERGE(요청 \"coupon\" 응답 409)"), d.judge().verdict().reasons());
        assertEquals(Outcome.INCONCLUSIVE, fourVersions(STRICT, rules, 0, 0, 200, 409).judge().verdict().outcome());
        // 확인 기록만 있으면 검사할 규칙이 없는 것이다
        String only = "[" + rules.substring(rules.indexOf(",{\"id\":\"REFUSAL") + 1);
        assertEquals(List.of("NO_APPROVED_RULES"), fourVersions(STRICT, only, 0, 0, 200, 403).judge().verdict().reasons());
    }

    // ---- 사람이 정상적인 거절로 확인한 기록(refusalExpected)

    @SuppressWarnings("unchecked")
    private static Map<String, Object> note(Domain d) {
        return ((List<Map<String, Object>>) d.notes().get("failedAfterMerge")).get(0);
    }

    /** 알림이 준 confirm에 이유만 더해 승인한 규칙 파일. */
    @SuppressWarnings("unchecked")
    private static String confirmed(Domain d) {
        Map<String, Object> rule = new java.util.LinkedHashMap<>((Map<String, Object>) note(d).get("confirm"));
        rule.put("title", "쿠폰은 한 장뿐");
        String one = tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(rule);
        return RULES.strip().replaceFirst("\\]$", java.util.regex.Matcher.quoteReplacement("," + one + "]"));
    }

    @Test
    void 확인한_거절은_똑같은_상황에서만_확인한_것으로_표시하고_알림은_지우지_않는다() throws IOException {
        String rules = confirmed(fourVersions(ADAPTER, RULES, 0, 0, 200, 409));
        Domain same = fourVersions(ADAPTER, rules, 0, 0, 200, 409);
        assertEquals(Outcome.PASS, same.judge().verdict().outcome());
        assertEquals("쿠폰은 한 장뿐", ((List<Map<String, Object>>) note(same).get("expectedBy")).get(0).get("title"));
        assertFalse(note(same).containsKey("confirm"));
        // 합치는 순서와 연결 파일의 띄어쓰기만 다른 것은 같은 상황이다
        assertTrue(note(fourVersions(INPUT, "feature/b", "feature/a", ADAPTER + "\n", rules, 0, 200, 0, 409)).containsKey("expectedBy"));

        // 새 커밋이 들어와도 응답이 같으면 확인한 거절이지만 코드가 바뀐 브랜치를 적는다
        assertFalse(note(same).toString().contains("changed"), note(same).toString());
        newCommit = "feature/b";
        assertTrue(note(fourVersions(ADAPTER, rules, 0, 0, 200, 409)).toString().contains("changed=[feature/b]"));
        assertTrue(note(fourVersions(INPUT, "feature/b", "feature/a", ADAPTER, rules, 0, 200, 0, 409)).toString().contains("changed=[feature/b]"));
        rulesOnly = true;
        assertFalse(note(fourVersions(ADAPTER, rules, 0, 0, 200, 409)).toString().contains("changed"));
        rulesOnly = false;
        newCommit = "";

        // 하나라도 다르면 확인하지 않은 일이다
        String accept = ADAPTER.replace("409", "409,403");
        for (Domain other : List.of(
                fourVersions(INPUT, "feature/a", "feature/c", ADAPTER, rules, 0, 0, 200, 409),
                fourVersions(INPUT.replace("\"O1\"", "\"O1\",\"memo\":1"), "feature/a", "feature/b", ADAPTER, rules, 0, 0, 200, 409),
                fourVersions(accept, rules, 0, 0, 200, 409),
                fourVersions(ADAPTER, rules, 409, 409, 200, 409))) {
            assertFalse(note(other).containsKey("expectedBy"), note(other).toString());
            assertTrue(note(other).containsKey("confirm"));
        }
    }

    @Test
    void 끝나지_않은_실행과_404와_500과_성공해야_하는_요청은_정상으로_확인할_수_없다() throws IOException {
        String rules = confirmed(fourVersions(ADAPTER, RULES, 0, 0, 200, 409));
        // 다른 코드의 거절은 다시 확인해야 한다
        Domain other = fourVersions(ADAPTER, rules, 0, 0, 200, 403);
        assertEquals(Outcome.INCONCLUSIVE, other.judge().verdict().outcome());
        assertTrue(note(other).containsKey("confirm") && !note(other).containsKey("expectedBy"), note(other).toString());
        for (int s : new int[] {404, 500}) {
            Domain d = fourVersions(ADAPTER, rules, 0, 0, 200, s);
            assertEquals(Outcome.INCONCLUSIVE, d.judge().verdict().outcome());
            assertFalse(note(d).containsKey("confirm") || note(d).containsKey("expectedBy"), note(d).toString());
        }
        // 확인한 기록이 있어도 성공해야 한다는 규칙의 위반은 그대로다
        Domain must = fourVersions(ADAPTER, rules.strip().replaceFirst("^\\[", java.util.regex.Matcher.quoteReplacement(MUST.strip().replaceFirst("\\]$", ","))), 0, 0, 200, 409);
        assertEquals(Outcome.VIOLATION, must.judge().verdict().outcome());
        assertFalse(note(must).containsKey("expectedBy"));
    }

    @Test
    void 합쳐서_생긴_것이_아니면_알리지_않는다() throws IOException {
        String accept = ADAPTER.replace("409", "403");
        assertEquals(Map.of(), fourVersions(accept, RULES, 200, 200, 200, 200).notes());
        assertEquals(Map.of(), fourVersions(accept, RULES, 403, 403, 403, 403).notes());
        assertEquals(Map.of(), fourVersions(accept, RULES, 200, 403, 200, 403).notes(), "A가 혼자 막은 요청");
        // 아직 없는 주소를 BASE와 A의 보안 설정이 403으로 막아도, B에서 되던 것이 합친 뒤 안 되면 알린다
        assertFalse(fourVersions(accept, RULES, 403, 403, 200, 403).notes().isEmpty());
    }

    @Test
    void 거절_안내는_규칙을_먼저_말하고_accept는_거절돼도_되는_요청에만_권한다() throws IOException {
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), STRICT, RULES);
        assertTrue(d.parse());
        ((CustomDomain) d).singleVersion();
        String detail = probe(d, "[\"COUPON\"]", 403, "[]").detail();
        assertTrue(detail.contains("succeeds") && detail.indexOf("succeeds") < detail.indexOf("accept"), detail);
        assertFalse(probe(d, "[\"COUPON\"]", 404, "[]").detail().contains("accept"));
    }

    @Test
    void 규칙이_가리킨_요청이_연결_파일에_없으면_실행하지_않는다() {
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), ADAPTER, MUST.replace("\"coupon\"", "\"point\""));
        assertFalse(d.parse());
        assertTrue(d.judge().verdict().reasons().get(0).contains("[order, coupon]"), d.judge().verdict().reasons().toString());
    }

    @Test
    void 요청별_응답은_규칙이_볼_때만_기록에_더해진다() throws IOException {
        tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
        Domain plain = domain();
        String before = json.writeValueAsString(probe(plain, "[\"COUPON\"]", 200, "[]"));
        assertFalse(before.contains("statuses") || before.contains("unexpected") || before.contains("answer"), before);
        Domain must = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), STRICT, MUST);
        assertTrue(must.parse());
        String after = json.writeValueAsString(probe(must, "[\"COUPON\"]", 403, "[]"));
        HttpProbe.Result read = json.readValue(after, HttpProbe.Result.class);
        assertEquals(Map.of("coupon", List.of(403)), read.statuses());
        // 컨테이너 안의 관측 프로그램에는 입력을 JSON으로 넘긴다
        HttpProbe.Input in = (HttpProbe.Input) must.probeCall(2).input();
        assertEquals(List.of("coupon"), json.readValue(json.writeValueAsString(in), HttpProbe.Input.class).mustSucceed());
    }

    // ---- 앞 요청이 거절돼 뒤따라 거절된 요청

    static final String ORDERS = """
            {"schemaVersion":1,
             "steps":[{"name":"입고","method":"POST","path":"/products","body":{"id":"$productId"}},
                      {"name":"주문","method":"POST","path":"/orders","forEach":"$orders","body":{"id":"$item.id","productId":"$productId","grade":"$item.grade","qty":"$item.qty"},"accept":[409]},
                      {"name":"확정","method":"POST","path":"/orders/{item}/confirm","forEach":"$confirms","accept":[409]}],
             "observe":[{"name":"orders","path":"/orders"}],
             "inputSchema":{"type":"object","properties":{"orders":{"items":{"properties":{"grade":{"enum":["VIP"]}}}}}}}""";
    static final String ORDERS_INPUT = """
            {"caseId":"c-1","domain":"custom","values":{"productId":"P1","orders":[{"id":"O1","grade":"VIP","qty":7},{"id":"O2","grade":"VIP","qty":1}],"confirms":["O1","O2"]}}""";

    /** 버전마다 응답이 다른 가짜 앱. 적지 않은 요청은 201, 관측은 빈 목록이다. */
    private Domain orders(String adapter, String rules, Map<Version, Map<String, Integer>> answers) throws IOException {
        Domain d = Domain.forInput(ORDERS_INPUT.getBytes(StandardCharsets.UTF_8), adapter, rules);
        d.branches("fa", commit("fa"), "fb", commit("fb"), (then, now) -> false);
        assertTrue(d.parse(), d.judge().verdict().reasons().toString());
        for (Version v : Version.REQUIRED) {
            stop();
            received.clear();
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", ex -> {
                String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                String key = ex.getRequestURI().getPath() + (body.contains("O2") ? "#O2" : body.contains("O1") ? "#O1" : "");
                received.add(key);
                boolean get = ex.getRequestMethod().equals("GET");
                byte[] b = (get ? "[]" : "{\"no\":\"n" + received.size() + "\"}").getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(get ? 200 : answers.getOrDefault(v, Map.of()).getOrDefault(key, 201), b.length);
                ex.getResponseBody().write(b);
                ex.close();
            });
            server.start();
            ProbeResult r = d.probeCall(2, v).inProcess().apply("http://127.0.0.1:" + server.getAddress().getPort());
            if ("OK".equals(r.status())) {
                d.accept(v, r);
            } else {
                d.fail(v, d.incomplete(v, r));
            }
        }
        settle(d);
        return d;
    }

    private static Map<Version, Map<String, Integer>> every(Map<String, Integer> answers) {
        Map<Version, Map<String, Integer>> m = new HashMap<>();
        Version.REQUIRED.forEach(v -> m.put(v, answers));
        return m;
    }

    @Test
    void 거절된_주문을_뒤에서_가리켜_거절돼도_멈추지_않고_무엇을_못_봤는지_알린다() throws IOException {
        for (int code : new int[] {400, 404}) {
            Domain d = orders(ORDERS, RULES, every(Map.of("/orders#O1", 409, "/orders/O1/confirm", code)));
            assertEquals(Outcome.PASS, d.judge().verdict().outcome(), d.judge().verdict().reasons().toString());
            assertTrue(received.contains("/orders/O2/confirm"), "남은 요청을 이어 간다");
            assertEquals("{followOnRefusals=[{step=확정, cause=주문, versions={BASE=" + code + ", A=" + code + ", B=" + code + ", MERGED=" + code + "}}]}",
                    d.notes().toString());
        }
    }

    @Test
    void 뒤따른_거절이_아니면_따로_설명해야_한다() throws IOException {
        // 모든 버전이 똑같이 거절했으면 입력이 거절된 것이다. 멈추지 않고 그 요청을 알린다
        for (Map<String, Integer> answers : List.<Map<String, Integer>>of(
                Map.of("/orders/O1/confirm", 400),                          // 주문은 받았다
                Map.of("/orders#O1", 409, "/orders/O2/confirm", 400),       // 다른 주문이다
                Map.of("/orders#O1", 409, "/orders/O1/confirm", 403))) {    // 권한 문제일 수 있다
            Domain d = orders(ORDERS, RULES, every(answers));
            assertEquals(Outcome.PASS, d.judge().verdict().outcome(), answers.toString());
            assertEquals("확정", ((List<Map<String, Object>>) d.notes().get("refusedEverywhere")).get(0).get("step"), answers.toString());
            assertFalse(d.notes().containsKey("followOnRefusals"), "앞의 거절을 뒤따른 것으로 보지 않는다");
        }
        Domain two = orders(ORDERS, RULES, every(Map.of("/orders#O1", 409, "/orders#O2", 400))); // 상품과 등급이 같을 뿐 다른 주문이다
        assertEquals("{step=주문, responses=409,400, refused=1, sent=2, versions=[BASE, A, B, MERGED], answer={\"no\":\"n4\"}}",
                ((List<?>) two.notes().get("refusedEverywhere")).get(0).toString());
        // 한 버전만 그랬으면 전처럼 그 버전의 관측을 쓰지 않는다
        for (Map<String, Integer> answers : List.<Map<String, Integer>>of(
                Map.of("/orders/O1/confirm", 400),
                Map.of("/orders#O1", 409, "/orders/O2/confirm", 400),
                Map.of("/orders#O1", 409, "/orders#O2", 400),
                Map.of("/orders#O1", 409, "/orders/O1/confirm", 403),
                Map.of("/orders#O1", 400, "/orders/O1/confirm", 400))) {    // 앞의 거절부터 약속한 응답이 아니다
            Domain d = orders(ORDERS, RULES, Map.of(Version.A, answers));
            assertEquals(List.of("A:ENVIRONMENT_ERROR"), d.judge().verdict().reasons(), answers.toString());
        }
        // 5xx는 모든 버전에서 똑같아도 고장이다
        Domain broken = orders(ORDERS, RULES, every(Map.of("/orders#O1", 409, "/orders/O1/confirm", 500)));
        assertTrue(broken.judge().verdict().reasons().contains("A:ENVIRONMENT_ERROR"));
    }

    @Test
    void 똑같이_거절된_요청이_돌려줬어야_할_값이_필요한_요청은_보내지_않고_이어_간다() throws IOException {
        String adapter = ORDERS.replaceFirst("\"accept\":\\[409]", java.util.regex.Matcher.quoteReplacement(
                "\"save\":{\"no\":\"no\"},\"saveKey\":\"$item.id\""))
                .replace("/orders/{item}/confirm", "/orders/{saved.no[item]}/confirm");
        assertFalse(adapter.contains("\"qty\":\"$item.qty\"},\"accept\""), adapter);
        Domain d = orders(adapter, RULES, every(Map.of("/orders#O1", 422)));
        assertEquals(Outcome.PASS, d.judge().verdict().outcome(), d.judge().verdict().reasons().toString());
        assertEquals(1, received.stream().filter(r -> r.endsWith("/confirm")).count());
        assertEquals("주문", ((List<Map<String, Object>>) d.notes().get("refusedEverywhere")).get(0).get("step"));
        assertTrue(d.notes().get("followOnRefusals").toString().contains("versions={BASE=NOT_SENT"), d.notes().toString());
        // 합치기 전 브랜치에서는 되던 요청이면 전처럼 그 값이 필요한 곳에서 멈추고 합친 뒤의 거절로 판정을 미룬다
        Domain merged = orders(adapter, RULES, Map.of(Version.MERGED, Map.of("/orders#O1", 422)));
        assertEquals(List.of("MERGED:REFUSED_AFTER_MERGE"), merged.judge().verdict().reasons());
    }

    @Test
    void 합친_뒤에만_주문이_거절되면_주문을_알리고_뒤따른_확정은_따로_설명을_요구하지_않는다() throws IOException {
        Domain d = orders(ORDERS, RULES, Map.of(Version.MERGED, Map.of("/orders#O1", 409, "/orders/O1/confirm", 400)));
        assertEquals(Outcome.PASS, d.judge().verdict().outcome(), d.judge().verdict().reasons().toString());
        assertEquals("주문", note(d).get("step"));
        assertEquals(1, ((List<?>) d.notes().get("failedAfterMerge")).size());
        // 앞의 거절이 약속한 응답이 아니면 그것 때문에 판정을 미룬다. 뒤따른 404에서 멈추지는 않는다
        Domain held = orders(ORDERS, RULES, Map.of(Version.MERGED, Map.of("/orders#O1", 422, "/orders/O1/confirm", 404)));
        assertEquals(List.of("MERGED:REFUSED_AFTER_MERGE(요청 \"주문\" 응답 422)"), held.judge().verdict().reasons());
        // 뒤따른 것이 아닌 거절이 섞여 있으면 확정도 설명해야 한다
        Domain mixed = orders(ORDERS, RULES, Map.of(Version.MERGED, Map.of("/orders#O1", 409, "/orders/O1/confirm", 400, "/orders/O2/confirm", 422)));
        assertEquals(List.of("MERGED:REFUSED_AFTER_MERGE(요청 \"확정\" 응답 422)"), mixed.judge().verdict().reasons());
    }

    @Test
    void 성공해야_한다는_규칙이_보는_요청은_뒤따른_거절이어도_위반이다() throws IOException {
        String rules = "[{\"id\":\"CONFIRM_OK\",\"title\":\"t\",\"type\":\"succeeds\",\"step\":\"확정\"}]";
        assertEquals(Outcome.VIOLATION, orders(ORDERS, rules, Map.of(Version.MERGED, Map.of("/orders#O1", 409, "/orders/O1/confirm", 400)))
                .judge().verdict().outcome());
        assertEquals(List.of("MERGED:ENVIRONMENT_ERROR"), orders(ORDERS, rules, Map.of(Version.MERGED, Map.of("/orders#O1", 409, "/orders/O1/confirm", 404)))
                .judge().verdict().reasons());
    }

    @Test
    void 거절된_주문이_번호를_돌려주지_않으면_그_주문의_확정은_보내지_않고_나머지를_이어_간다() throws IOException {
        String adapter = ORDERS.replaceFirst("\"accept\":\\[409]", java.util.regex.Matcher.quoteReplacement(
                "\"accept\":[409],\"save\":{\"no\":\"no\"},\"saveKey\":\"$item.id\""))
                .replace("/orders/{item}/confirm", "/orders/{saved.no[item]}/confirm");
        assertTrue(adapter.contains("saveKey") && adapter.contains("saved.no"), adapter);
        Domain d = orders(adapter, RULES, every(Map.of("/orders#O1", 409)));
        assertEquals(Outcome.PASS, d.judge().verdict().outcome(), d.judge().verdict().reasons().toString());
        assertEquals(1, received.stream().filter(r -> r.endsWith("/confirm")).count());
        assertTrue(d.notes().toString().contains("versions={BASE=NOT_SENT"), d.notes().toString());
    }

    @Test
    void 뒤따른_거절은_컨테이너를_오갈_때도_남는다() {
        tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
        Domain d = Domain.forInput(ORDERS_INPUT.getBytes(StandardCharsets.UTF_8), ORDERS, RULES);
        assertTrue(d.parse());
        HttpProbe.Input in = json.readValue(json.writeValueAsString(d.probeCall(2).input()), HttpProbe.Input.class);
        assertEquals(java.util.Set.of("O1", "P1"), in.calls().get(1).names(), "등급(enum)과 수량은 대상의 이름이 아니다");
        assertEquals(java.util.Set.of("O1"), in.calls().get(3).names());
        HttpProbe.FollowOn f = new HttpProbe.FollowOn("주문", List.of(0), 0);
        HttpProbe.Result r = new HttpProbe.Result("OK", "", List.of(), Map.of(), Map.of(), List.of(), Map.of(), null, null, Map.of("확정", f), Map.of("주문", "재고 부족"));
        assertEquals(Map.of("확정", f), json.readValue(json.writeValueAsString(r), HttpProbe.Result.class).followOns());
        assertEquals(Map.of("주문", "재고 부족"), json.readValue(json.writeValueAsString(r), HttpProbe.Result.class).refusals());
        assertFalse(json.writeValueAsString(new HttpProbe.Result("OK", "", List.of(), Map.of(), Map.of(), List.of(), Map.of(), null, null, Map.of())).contains("refusals"));
    }

    // ---- 저장소에 연결 코드를 더하지 않는 방식 (features를 파일로, 초기화 없음)

    static final String PLAIN_ADAPTER = """
            {"schemaVersion":1,
             "features":[{"name":"COUPON","whenFile":"src/main/java/shop/Coupon.java"}],
             "steps":[{"name":"order","method":"POST","path":"/orders","body":{"id":"$id"}},
                      {"name":"coupon","feature":"COUPON","method":"POST","path":"/orders/{id}/coupon","accept":[409]}],
             "observe":[{"name":"orders","path":"/page","rowsAt":"content"}],
             "inputSchema":{"type":"object"}}""";

    private ProbeResult plainProbe(Domain d, Version v, String page) throws IOException {
        stop();
        received.clear();
        Map<String, Object[]> routes = Map.of(
                "POST /orders", new Object[] {201, ""},
                "POST /orders/O1/coupon", new Object[] {200, ""},
                "GET /page", new Object[] {200, page});
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            String key = ex.getRequestMethod() + " " + ex.getRequestURI().getPath();
            received.add(key);
            Object[] r = routes.getOrDefault(key, new Object[] {404, ""});
            byte[] b = ((String) r[1]).getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders((int) r[0], b.length == 0 ? -1 : b.length);
            if (b.length > 0) {
                ex.getResponseBody().write(b);
            }
            ex.close();
        });
        server.start();
        ProbeCall call = d.probeCall(2, v);
        assertEquals(List.of(), call.appArgs(), "profile을 적지 않으면 앱 인자를 더하지 않는다");
        return call.inProcess().apply("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @Test
    void 연결_코드가_없으면_소스_파일로_기능을_정하고_초기화_요청을_보내지_않는다(@TempDir Path tmp) throws IOException {
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), PLAIN_ADAPTER, RULES);
        assertTrue(d.parse());
        Path base = Files.createDirectories(tmp.resolve("base"));
        Path a = Files.createDirectories(tmp.resolve("a/src/main/java/shop"));
        Files.writeString(a.resolve("Coupon.java"), "class Coupon {}");
        d.source(Version.BASE, base);
        d.source(Version.A, tmp.resolve("a"));

        HttpProbe.Result r = (HttpProbe.Result) plainProbe(d, Version.BASE, "{\"content\":[{\"id\":\"O1\",\"pay\":1}],\"total\":1}");
        assertEquals("OK", r.status(), r.detail());
        assertEquals(List.of(), r.features());
        assertEquals("SKIPPED", r.responses().get("coupon"));
        assertEquals(1, r.tables().get("orders").size(), "rowsAt으로 응답 안쪽 배열을 읽는다");
        assertEquals(List.of("GET /page", "POST /orders", "GET /page"), received, "준비 확인, 요청, 관측만 보낸다");

        HttpProbe.Result ra = (HttpProbe.Result) plainProbe(d, Version.A, "{\"content\":[]}");
        assertEquals(List.of("COUPON"), ra.features());
        assertEquals("200", ra.responses().get("coupon"));
        assertTrue(received.contains("POST /orders/O1/coupon"));
    }

    @Test
    void 객체_응답인데_rowsAt이_없으면_어떤_필드가_있는지_알려_준다(@TempDir Path tmp) throws IOException {
        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8), PLAIN_ADAPTER.replace(",\"rowsAt\":\"content\"", ""), RULES);
        assertTrue(d.parse());
        d.source(Version.BASE, tmp);
        ProbeResult r = plainProbe(d, Version.BASE, "{\"content\":[],\"total\":0}");
        assertEquals("PROBE_FAILED", r.status());
        assertTrue(r.detail().contains("rowsAt") && r.detail().contains("content"), r.detail());
    }

    @Test
    void 빌드_명령은_Gradle_Wrapper가_먼저고_없으면_Maven이다(@TempDir Path src) throws IOException {
        Domain d = domain();
        assertNull(d.buildCommand(src), "빌드 도구가 없으면 고르지 않는다");
        Files.writeString(src.resolve("pom.xml"), "<project/>");
        assertEquals(List.of("mvn", "-q", "-B", "-Dmaven.test.failure.ignore=true", "package"), d.buildCommand(src));
        Files.writeString(src.resolve("mvnw"), "#!/bin/sh");
        assertEquals(List.of("sh", "mvnw", "-q", "-B", "-Dmaven.test.failure.ignore=true", "package"), d.buildCommand(src));
        Files.writeString(src.resolve("gradlew"), "#!/bin/sh");
        assertEquals(FourVersionRunner.BUILD_COMMAND, d.buildCommand(src), "기존 Gradle 프로젝트의 명령은 바뀌지 않는다");

        Domain quick = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8),
                ADAPTER.replaceFirst("\\{", "{\"runTests\":false,\"buildSeconds\":900,"), RULES);
        assertTrue(quick.parse());
        assertFalse(quick.buildCommand(src).contains("test"));
        assertEquals(900, quick.buildLimit().toSeconds());
        Domain skipping = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8),
                ADAPTER.replaceFirst("\\{", "{\"runTests\":false,\"skipTasks\":[\"test\",\"asciidoctor\"],"), RULES);
        assertTrue(skipping.parse());
        assertEquals(List.of("sh", "gradlew", "--no-daemon", "--quiet", "--console=plain", "bootJar", "--continue", "-x", "test", "-x", "asciidoctor"),
                skipping.buildCommand(src));
        Files.delete(src.resolve("gradlew"));
        assertTrue(quick.buildCommand(src).contains("-DskipTests"));
    }

    @Test
    void projectDir이_있으면_그_하위_폴더에서_빌드하고_jar를_찾는다(@TempDir Path src) throws IOException {
        assertEquals(src, domain().projectRoot(src), "적지 않으면 저장소 맨 위");

        Domain d = Domain.forInput(INPUT.getBytes(StandardCharsets.UTF_8),
                ADAPTER.replaceFirst("\\{", "{\"projectDir\":\"services/order\","), RULES);
        assertTrue(d.parse());
        Path root = d.projectRoot(src);
        assertEquals(src.resolve("services/order"), root);
        assertNull(d.buildCommand(root), "그 폴더가 없는 버전은 빌드 도구 없음으로 끝난다");

        Files.createDirectories(root);
        Files.writeString(src.resolve("pom.xml"), "<project/>");
        assertNull(d.buildCommand(root), "저장소 맨 위의 빌드 파일은 보지 않는다");
        Files.writeString(root.resolve("gradlew"), "#!/bin/sh");
        assertEquals(FourVersionRunner.BUILD_COMMAND, d.buildCommand(root));

        Path jar = Files.writeString(Files.createDirectories(root.resolve("build/libs")).resolve("order-1.0.jar"), "x");
        Files.writeString(Files.createDirectories(src.resolve("build/libs")).resolve("other-1.0.jar"), "x");
        assertEquals(jar, d.artifact(root));
    }

    @Test
    void Maven_산출물은_target에서_실행_jar_하나를_찾는다(@TempDir Path src) throws IOException {
        Domain d = domain();
        Path target = Files.createDirectories(src.resolve("target"));
        Files.writeString(target.resolve("shop-1.0-sources.jar"), "x");
        Files.writeString(target.resolve("shop-1.0.jar.original"), "x");
        Path jar = Files.writeString(target.resolve("shop-1.0.jar"), "x");
        assertEquals(jar, d.artifact(src));
    }

    // ---- 여러 모듈 저장소

    private static Path bootJar(Path p) throws IOException {
        Files.createDirectories(p.getParent());
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(Files.newOutputStream(p))) {
            z.putNextEntry(new java.util.zip.ZipEntry("BOOT-INF/classes/"));
            z.closeEntry();
        }
        return p;
    }

    @Test
    void 여러_모듈_저장소는_모듈_폴더의_실행_jar_하나를_찾는다(@TempDir Path src) throws IOException {
        Domain d = domain();
        Files.createDirectories(src.resolve("build"));
        Path jar = Files.writeString(Files.createDirectories(src.resolve("app/build/libs")).resolve("app-1.0.jar"), "x");
        Files.writeString(src.resolve("app/build/libs/app-1.0-plain.jar"), "x");
        assertEquals(jar, d.artifact(src));
    }

    @Test
    void 모듈마다_jar가_있으면_Spring_Boot로_묶인_하나만_고른다(@TempDir Path src) throws IOException {
        Domain d = domain();
        Files.writeString(Files.createDirectories(src.resolve("common/target")).resolve("common-1.0.jar"), "x");
        Path boot = bootJar(src.resolve("services/api/target/api-1.0.jar"));
        assertEquals(boot, d.artifact(src));
        bootJar(src.resolve("services/admin/target/admin-1.0.jar"));
        assertNull(d.artifact(src), "실행 jar가 둘이면 고르지 않는다");
        String why = Smoke.noJar(src);
        assertTrue(why.contains("services/admin/target/admin-1.0.jar") && why.contains("services/api/target/api-1.0.jar") && why.contains("\"artifact\""), why);
    }

    @Test
    void 맨_위에_jar가_있으면_모듈_폴더는_보지_않는다(@TempDir Path src) throws IOException {
        Domain d = domain();
        Path top = Files.writeString(Files.createDirectories(src.resolve("target")).resolve("shop-1.0.jar"), "x");
        bootJar(src.resolve("app/target/app-1.0.jar"));
        assertEquals(top, d.artifact(src));
    }

    @Test
    void 팀_테스트_결과는_모듈_폴더의_것까지_모두_더한다(@TempDir Path src) throws IOException {
        assertEquals(Map.of("status", "NOT_RUN"), FourVersionRunner.teamTests(src));
        String suite = "<?xml version=\"1.0\"?>\n<testsuite name=\"t\" time=\"0.1\" tests=\"%d\" errors=\"%d\" skipped=\"0\" failures=\"%d\">\n</testsuite>";
        // Maven 여러 모듈: 맨 위에는 pom만 있고 보고서는 모듈에 생긴다
        Files.writeString(Files.createDirectories(src.resolve("app/target/surefire-reports")).resolve("TEST-a.xml"), suite.formatted(5, 0, 0));
        assertEquals("{status=PASSED, tests=5, failed=0}", FourVersionRunner.teamTests(src).toString());
        // Gradle 모듈과 두 단계 아래 모듈
        Files.writeString(Files.createDirectories(src.resolve("core/build/test-results/test")).resolve("TEST-b.xml"), suite.formatted(3, 1, 0));
        Files.writeString(Files.createDirectories(src.resolve("services/api/target/surefire-reports")).resolve("TEST-c.xml"), suite.formatted(2, 0, 1));
        assertEquals("{status=FAILED, tests=10, failed=2}", FourVersionRunner.teamTests(src).toString());
        // 맨 위의 보고서도 전처럼 센다. 모듈이 아닌 폴더와 너무 깊은 폴더는 보지 않는다
        Files.writeString(Files.createDirectories(src.resolve("target/surefire-reports")).resolve("TEST-d.xml"), suite.formatted(1, 0, 0));
        Files.writeString(Files.createDirectories(src.resolve("node_modules/x/target/surefire-reports")).resolve("TEST-e.xml"), suite.formatted(100, 0, 100));
        Files.writeString(Files.createDirectories(src.resolve("src/it/target/surefire-reports")).resolve("TEST-f.xml"), suite.formatted(100, 0, 100));
        Files.writeString(Files.createDirectories(src.resolve("a/b/c/target/surefire-reports")).resolve("TEST-g.xml"), suite.formatted(100, 0, 100));
        assertEquals("{status=FAILED, tests=11, failed=2}", FourVersionRunner.teamTests(src).toString());
    }

    @Test
    void 빌드_로그에서_다음_할_일을_알아본다() {
        assertTrue(BuildHints.build("[ERROR] Failed to execute goal ...: Fatal error compiling: error: release version 25 not supported").get(0).contains("Java 판"));
        assertTrue(BuildHints.build("> Could not resolve org.springframework.boot:spring-boot-starter-web:4.0.0.").get(0).contains("의존성"));
        assertTrue(BuildHints.build("[ERROR] COMPILATION ERROR :\n[ERROR] /src/Foo.java:[3,1] cannot find symbol").get(0).contains("컴파일"));
        assertTrue(BuildHints.build("sh: mvn: command not found").get(0).contains("Maven"));
        assertTrue(BuildHints.build("BUILD SUCCESSFUL").isEmpty());
    }

    @Test
    void 앱_로그에서_DB가_없어_못_켜진_것을_알아본다() {
        String log = """
                ***************************
                APPLICATION FAILED TO START
                ***************************
                Description:
                Failed to configure a DataSource: 'url' attribute is not specified and no embedded datasource could be configured.
                """;
        List<String> hints = BuildHints.app(log);
        assertEquals(1, hints.size(), hints.toString());
        assertTrue(hints.get(0).contains("services"), hints.get(0));
        assertTrue(BuildHints.app("APPLICATION FAILED TO START\nParameter 0 required a bean of type 'x.Mailer'").get(0).contains("profile"));
        assertTrue(BuildHints.app("Started App in 2.1 seconds").isEmpty());
    }
}
