package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * AI가 낸 분석·제안을 받아 기계로 검사하고 사람의 결정을 기록한다.
 * 모델을 부르지 않고, 판정을 만들거나 바꾸지 않는다. 판정은 실행기 기록에서만 읽는다.
 */
@Service
public class AnalysisService {
    static final JsonMapper JSON = JsonMapper.builder().build();
    private static final DateTimeFormatter ID_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
    private static final Set<String> SIDES = Set.of("BASE", "A", "B", "MERGED");
    private static final int MAX_PROPOSALS = 100;

    private final AnalysisStore store;
    private final ProjectRegistry projects;
    private final RunService runs;

    AnalysisService(AnalysisStore store, ProjectRegistry projects, RunService runs) {
        this.store = store;
        this.projects = projects;
        this.runs = runs;
    }

    // ---------------------------------------------------------------- 분석

    public ObjectNode request(String projectId, String a, String b, String requestedBy) {
        ProjectRegistry.Project p = projects.find(projectId)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다"));
        List<String> branches = projects.branches(p);
        if (branches.isEmpty()) {
            throw ApiException.badRequest("PROJECT_UNAVAILABLE", "저장소를 열 수 없습니다. server/bin/mergeguard doctor " + p.id() + "로 확인하세요");
        }
        for (String ref : new String[] {a, b}) {
            if (ref == null || !branches.contains(ref)) {
                throw ApiException.badRequest("UNKNOWN_BRANCH", "프로젝트에 없는 브랜치입니다: " + ref);
            }
        }
        ObjectNode n = JSON.createObjectNode();
        try (GitReader git = new GitReader(p.repo())) {
            String ca = git.commit("refs/heads/" + a).orElseThrow();
            String cb = git.commit("refs/heads/" + b).orElseThrow();
            String base = git.base(ca, cb).orElseThrow(() -> ApiException.badRequest("NO_UNIQUE_MERGE_BASE",
                    "두 브랜치의 공통 조상이 하나가 아니어서 비교할 수 없습니다"));
            String id;
            do {
                id = "A" + ID_TIME.format(Instant.now()) + "-" + String.format("%04x", ThreadLocalRandom.current().nextInt(0x10000));
            } while (store.exists(id));
            n.put("id", id).put("status", "requested").putNull("error");
            n.put("projectId", p.id()).put("domain", p.domain());
            n.putObject("refs").put("a", a).put("b", b);
            n.putObject("versions").put("BASE", base).put("A", ca).put("B", cb);
            n.put("requestedBy", requestedBy).putNull("engine").put("createdAt", Instant.now().toString());
            n.putNull("startedAt").putNull("finishedAt").putNull("durationMs");
            GitReader.Merge merge = git.merge(ca, cb);
            ObjectNode g = n.putObject("git");
            g.put("merge", merge.clean() ? "clean" : "conflict");
            ArrayNode conflicts = g.putArray("conflictFiles");
            merge.conflictFiles().forEach(conflicts::add);
            ArrayNode changes = g.putArray("changes");
            Set<String> shared = new TreeSet<>();
            for (String[] s : new String[][] {{"A", a, ca}, {"B", b, cb}}) {
                ObjectNode c = changes.addObject().put("side", s[0]).put("branch", s[1]);
                ArrayNode files = c.putArray("files");
                Set<String> paths = new TreeSet<>();
                for (GitReader.FileStat f : git.files(base, s[2])) {
                    files.addObject().put("path", f.path()).put("added", f.added()).put("removed", f.removed());
                    paths.add(f.path());
                }
                if (s[0].equals("A")) {
                    shared.addAll(paths);
                } else {
                    shared.retainAll(paths);
                }
            }
            ArrayNode sf = g.putArray("sharedFiles");
            shared.forEach(sf::add);
        }
        n.putNull("ai");
        n.putArray("proposals");
        store.create(n);
        return view(n);
    }

    /** 시험 상황을 다시 만들 때 돌아보는 지난 점검 수 */
    private static final int TRIED_LIMIT = 200;

    /**
     * AI 없이 시험 입력을 만든다. 이 프로젝트에서 이미 점검한 입력은 다시 내지 않고, 모든 버전이 요청을 거절해 시험이 되지 않은 입력의 꼴은 피한다. 두 브랜치의 변경에서 글자 단서만 뽑아(이름이 닿는 입력 항목, 적힌 숫자)
     * 겹침과 맞닿는 경계를 겨냥한 입력을 제안으로 붙이고 분석을 끝낸다. 실행과 판정은 다른 제안과 같다.
     *
     * @param k    만들 입력 수(기본 5, 1~20)
     * @param seed 빼면 두 브랜치의 커밋에서 정한다(같은 커밋이면 같은 결과)
     */
    public ObjectNode generate(String projectId, String a, String b, Integer k, Long seed) {
        int count = k == null ? 5 : k;
        if (count < 1 || count > 20) {
            throw ApiException.badRequest("INVALID_REQUEST", "k는 1~20");
        }
        ProjectRegistry.Project project = projects.find(projectId)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다"));
        mergeguard.custom.Adapter adapter = null;
        if (project.custom()) {
            String blocked = runs.custom().adapterBlock(project);
            if (blocked != null) {
                throw new ApiException(HttpStatus.CONFLICT, "ADAPTER_NOT_READY", blocked);
            }
            adapter = runs.custom().adapter(project).value();
        }
        mergeguard.custom.Adapter ad = adapter;
        String id = request(projectId, a, b, "web").get("id").asString();
        String model = mergeguard.inputgen.TargetedInputGenerator.VERSION;
        return view(store.update(id, an -> {
            ObjectNode engine = JSON.createObjectNode().put("tool", "mergeguard").put("model", model);
            an.set("engine", engine);
            an.put("status", "in_progress").put("startedAt", Instant.now().toString());
            String diffA;
            String diffB;
            try (GitReader git = open(an)) {
                diffA = git.diff(version(an, "BASE"), version(an, "A"));
                diffB = git.diff(version(an, "BASE"), version(an, "B"));
            }
            long s = seed != null ? seed
                    : Long.parseUnsignedLong(version(an, "A").substring(0, 12), 16) * 31 + Long.parseUnsignedLong(version(an, "B").substring(0, 12), 16);
            List<mergeguard.inputgen.TargetedInputGenerator.Candidate> list;
            mergeguard.inputgen.TargetedInputGenerator.Outcome outcome = null;
            mergeguard.inputgen.TargetedInputGenerator.Hints hints;
            if (ad != null) {
                ObjectNode base = (ObjectNode) ad.exampleInput().get("values");
                hints = mergeguard.inputgen.DiffHints.from(diffA, diffB, base);
                list = new ArrayList<>();
                outcome = mergeguard.inputgen.TargetedInputGenerator.generate(ad.inputSchema(), base, hints, count, s,
                        v -> CustomProjects.check(ad, envelope(v, "check")).errors().isEmpty(), runs.tried(projectId, TRIED_LIMIT));
                for (var c : outcome.list()) {
                    list.add(new mergeguard.inputgen.TargetedInputGenerator.Candidate(
                            envelope(c.values(), String.format(java.util.Locale.ROOT, "targeted-%02d", list.size() + 1)), c.strategy(), c.title(), c.reason()));
                }
            } else {
                mergeguard.inputgen.Domain domain = mergeguard.inputgen.Domain.of(project.domain());
                hints = mergeguard.inputgen.DiffHints.from(diffA, diffB, mergeguard.inputgen.TargetedInputGenerator.base(domain, s));
                list = mergeguard.inputgen.TargetedInputGenerator.candidates(domain, runs.validator().schema(), hints, count, s);
            }
            for (var c : list) {
                ObjectNode src = JSON.createObjectNode();
                src.put("title", c.title());
                src.put("reason", c.reason());
                ObjectNode n = proposal(an, "input", src, engine);
                n.set("input", c.values());
                check(n, runs.check(project, c.values()).errors());
            }
            ObjectNode ai = JSON.createObjectNode();
            ai.put("summary", "AI 없이 만든 시험 입력 " + list.size() + "개입니다. 두 브랜치의 변경에서 이름이 닿는 입력 항목(A: "
                    + (hints.sideA().isEmpty() ? "없음" : String.join(", ", hints.sideA())) + " / B: "
                    + (hints.sideB().isEmpty() ? "없음" : String.join(", ", hints.sideB()))
                    + ")을 먼저 서로 겹치거나 맞닿게 했습니다. 코드의 뜻은 읽지 않았습니다."
                    + (outcome == null || outcome.learned().isEmpty() ? ""
                            : " 지난 점검에서 모든 버전이 요청을 거절한 꼴(" + String.join(", ", outcome.learned()) + ")은 만들지 않았습니다"
                                    + (outcome.avoided() > 0 ? "(후보 " + outcome.avoided() + "개 뺌)." : "."))
                    + (list.size() < count ? " 이미 점검한 상황과 쓸 수 없는 후보를 빼니 만들 수 있는 것이 " + list.size() + "개였습니다." : ""));
            ai.putArray("changes");
            ai.putArray("interactions");
            an.set("ai", ai);
            an.put("status", "done");
            finish(an);
        }));
    }

    private static ObjectNode envelope(JsonNode values, String caseId) {
        ObjectNode o = JSON.createObjectNode().put("caseId", caseId).put("domain", "custom");
        o.set("values", values);
        return o;
    }

    /** Claude Code가 분석을 시작했다. 새로 만들거나 화면에서 요청한 것을 이어받는다. */
    public ObjectNode begin(String id, String model) {
        return view(store.update(id, a -> {
            checkBranches(a);
            if ("done".equals(a.path("status").asString())) {
                return; // 끝난 분석에는 제안만 더 붙인다.
            }
            a.put("status", "in_progress").putNull("error");
            a.set("engine", engine(model));
            a.put("startedAt", Instant.now().toString());
        }));
    }

    public ObjectNode fail(String id, String code, String message) {
        return view(store.update(id, a -> {
            if ("done".equals(a.path("status").asString())) {
                throw new ApiException(HttpStatus.CONFLICT, "ALREADY_DONE", "이미 끝난 분석입니다");
            }
            a.put("status", "failed");
            a.putObject("error").put("code", text(code, "code", 60)).put("message", text(message, "message", 1000));
            finish(a);
        }));
    }

    /** @param reveal AI가 인용에 적은 가린 표시를 원래 글로. 확인할 때만 쓰고 저장하는 인용에는 표시를 남긴다 */
    public ObjectNode submit(String id, JsonNode ai, UnaryOperator<JsonNode> reveal) {
        return view(store.update(id, a -> {
            if (!"in_progress".equals(a.path("status").asString())) {
                throw new ApiException(HttpStatus.CONFLICT, "NOT_IN_PROGRESS", "시작한 분석에만 요약을 낼 수 있습니다(현재 "
                        + a.path("status").asString() + ")");
            }
            ObjectNode out = JSON.createObjectNode();
            out.put("summary", text(str(ai, "summary"), "summary", 2000));
            ArrayNode changes = out.putArray("changes");
            ArrayNode inter = out.putArray("interactions");
            try (GitReader git = open(a)) {
                for (JsonNode c : ai.path("changes")) {
                    String side = str(c, "side");
                    if (!"A".equals(side) && !"B".equals(side)) {
                        throw ApiException.badRequest("INVALID_ANALYSIS", "changes[].side는 A 또는 B");
                    }
                    ObjectNode o = changes.addObject().put("side", side).put("summary", text(str(c, "summary"), "changes[].summary", 2000));
                    for (String k : List.of("reads", "writes")) {
                        ArrayNode arr = o.putArray(k);
                        for (JsonNode s : c.path(k)) {
                            ObjectNode e = arr.addObject().put("state", text(str(s, "state"), k + "[].state", 200));
                            e.set("evidence", evidence(git, a, null, s.path("evidence"), reveal));
                        }
                    }
                }
                for (JsonNode i : ai.path("interactions")) {
                    ObjectNode o = inter.addObject().put("id", "I" + (inter.size()));
                    o.put("state", text(str(i, "state"), "interactions[].state", 200));
                    o.put("title", text(str(i, "title"), "interactions[].title", 200));
                    o.put("reason", text(str(i, "reason"), "interactions[].reason", 2000));
                    o.set("evidence", evidence(git, a, null, i.path("evidence"), reveal));
                }
            }
            if (changes.size() != 2 || changes.get(0).get("side").equals(changes.get(1).get("side"))) {
                throw ApiException.badRequest("INVALID_ANALYSIS", "changes에는 A와 B가 하나씩 필요합니다");
            }
            a.set("ai", out);
            a.put("status", "done");
            finish(a);
        }));
    }

    // ---------------------------------------------------------------- 제안

    /** @return 새 제안들의 검사 결과 */
    public ArrayNode proposeInputs(String id, JsonNode inputs, String model) {
        if (!inputs.isArray() || inputs.isEmpty() || inputs.size() > 20) {
            throw ApiException.badRequest("INVALID_REQUEST", "inputs는 1~20개의 배열");
        }
        ArrayNode added = JSON.createArrayNode();
        store.update(id, a -> {
            ProjectRegistry.Project p = project(a);
            for (JsonNode in : inputs) {
                ObjectNode n = proposal(a, "input", in, model);
                JsonNode input = in.get("input");
                n.set("input", input);
                List<String> reasons = inputReasons(a, p, n, input);
                check(n, reasons);
                added.add(n.deepCopy());
            }
        });
        return added;
    }

    private List<String> inputReasons(ObjectNode a, ProjectRegistry.Project p, ObjectNode n, JsonNode input) {
        InputValidator.Checked c = runs.check(p, input);
        List<String> reasons = new ArrayList<>(c.errors());
        if (Masker.hasPlaceholder(String.valueOf(input))) {
            reasons.add("가린 비밀 값의 표시([MASKED-번호])가 남아 있어 실행할 수 없습니다. 소스 코드나 예시 입력에 없는 값입니다");
        }
        if (reasons.isEmpty()) {
            String key = runs.contentKey(p, input);
            for (JsonNode other : a.path("proposals")) {
                if (other != n && "input".equals(other.path("type").asString())
                        && "valid".equals(other.path("check").path("status").asString())
                        && key.equals(runs.contentKey(p, other.get("input")))) {
                    reasons.add(other.get("id").asString() + "과(와) caseId를 뺀 내용이 같음");
                }
            }
        }
        return reasons;
    }

    /** 연결한 AI가 만든 입력 하나. values는 입력 내용만(커스텀) 또는 입력 전체(기본 예제). */
    public record Generated(String title, String reason, JsonNode values) {
    }

    /** 서버가 직접 AI 서비스를 불러 채울 분석을 만든다. Claude Code를 기다리지 않는다. */
    public ObjectNode beginWith(String projectId, String a, String b, ObjectNode engine) {
        ProjectRegistry.Project project = projects.find(projectId)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다"));
        if (project.custom()) {
            String blocked = runs.custom().adapterBlock(project);
            if (blocked != null) {
                throw new ApiException(HttpStatus.CONFLICT, "ADAPTER_NOT_READY", blocked);
            }
        }
        String id = request(projectId, a, b, "web").get("id").asString();
        return view(store.update(id, an -> {
            an.set("engine", engine.deepCopy());
            an.put("status", "in_progress").put("startedAt", Instant.now().toString());
        }));
    }

    /** AI에 보낼 재료: 입력 형식, 유효한 예시, 사람이 승인한 규칙, 두 브랜치의 변경. */
    public ObjectNode context(String id) {
        ObjectNode an = store.get(id);
        ProjectRegistry.Project project = project(an);
        ObjectNode o = JSON.createObjectNode();
        ArrayNode rules = o.putArray("rules");
        if (project.custom()) {
            mergeguard.custom.Adapter ad = runs.custom().adapter(project).value();
            o.set("inputSchema", ad.inputSchema());
            o.set("exampleInput", ad.exampleInput().get("values"));
            for (JsonNode r : runs.custom().rules(project).path("rules")) {
                if ("adopted".equals(r.path("decision").path("status").asString()) && CustomProjects.judges(r.path("rule"))) {
                    ObjectNode copy = ((ObjectNode) r).deepCopy();
                    copy.remove("decision");
                    rules.add(copy);
                }
            }
        } else {
            mergeguard.inputgen.Domain domain = mergeguard.inputgen.Domain.of(project.domain());
            o.set("inputSchema", runs.validator().schema());
            o.set("exampleInput", mergeguard.inputgen.TargetedInputGenerator.base(domain, 1));
        }
        try (GitReader git = open(an)) {
            o.put("diffA", git.diff(version(an, "BASE"), version(an, "A")));
            o.put("diffB", git.diff(version(an, "BASE"), version(an, "B")));
        }
        o.put("branchA", an.path("refs").path("a").asString()).put("branchB", an.path("refs").path("b").asString());
        return o;
    }

    /** AI가 만든 입력을 검사해 제안으로 붙이고 분석을 끝낸다. 맞지 않는 입력도 이유와 함께 남긴다(실행은 안 된다). */
    public ObjectNode finishWith(String id, ObjectNode engine, String summary, List<Generated> inputs) {
        return view(store.update(id, an -> {
            ProjectRegistry.Project p = project(an);
            int i = 0;
            for (Generated g : inputs) {
                String caseId = String.format(java.util.Locale.ROOT, "ai-%02d", ++i);
                JsonNode input;
                if (p.custom()) {
                    input = envelope(g.values(), caseId);
                } else {
                    input = g.values().isObject() ? ((ObjectNode) g.values().deepCopy()).put("caseId", caseId).put("domain", p.domain()) : g.values();
                }
                ObjectNode src = JSON.createObjectNode().put("title", clip(g.title(), 200, "AI가 만든 시험 상황")).put("reason", clip(g.reason(), 2000, "이유를 적지 않았습니다."));
                ObjectNode n = proposal(an, "input", src, engine);
                n.set("input", input);
                check(n, inputReasons(an, p, n, input));
            }
            ObjectNode ai = JSON.createObjectNode();
            ai.put("summary", clip(summary, 2000, "AI가 시험 입력 " + inputs.size() + "개를 만들었습니다."));
            ai.putArray("changes");
            ai.putArray("interactions");
            an.set("ai", ai);
            an.put("status", "done");
            finish(an);
        }));
    }

    private static String clip(String s, int max, String fallback) {
        if (s == null || s.isBlank()) {
            return fallback;
        }
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }

    public ObjectNode explain(String id, JsonNode body, String model, UnaryOperator<JsonNode> reveal) {
        return explain(id, body, engine(model), reveal);
    }

    /** @param engine 설명을 쓴 쪽. 화면에서 연결한 AI면 {tool: 서비스, model} */
    public ObjectNode explain(String id, JsonNode body, ObjectNode engine, UnaryOperator<JsonNode> reveal) {
        ObjectNode[] out = new ObjectNode[1];
        store.update(id, a -> {
            RunJob job = linkedRun(a, str(body, "runId"));
            ObjectNode n = proposal(a, "explanation", body, engine);
            ObjectNode x = JSON.createObjectNode();
            x.put("runId", job.runId()).put("rule", str(body, "rule")).put("subjectId", str(body, "subjectId"));
            x.put("cause", text(str(body, "cause"), "cause", 4000));
            List<String> reasons = new ArrayList<>();
            boolean real = false;
            for (JsonNode f : runs.findings(job)) {
                real |= f.path("rule").asString().equals(x.path("rule").asString(""))
                        && f.path("subjectId").asString().equals(x.path("subjectId").asString(""));
            }
            if (!real) {
                reasons.add("실행 " + job.runId() + "에 없는 위반입니다: " + x.path("rule").asString("") + "/" + x.path("subjectId").asString(""));
            }
            try (GitReader git = open(a)) {
                x.set("evidence", evidence(git, a, job, body.path("evidence"), reveal));
            }
            if (x.get("evidence").isEmpty()) {
                reasons.add("근거가 하나 이상 필요합니다");
            }
            for (JsonNode e : x.get("evidence")) {
                if (!e.path("verified").asBoolean()) {
                    reasons.add("근거가 기록과 다릅니다: " + e.path("version").asString() + " " + e.path("path").asString("관측") + " (" + e.path("found").asString() + ")");
                }
            }
            n.set("explanation", x);
            check(n, reasons);
            out[0] = n.deepCopy();
        });
        return out[0];
    }

    /**
     * 끝난 점검과 이어진 분석의 id. 사람이 고른 입력으로 돌려 분석이 없는 점검이면, 그 점검의 커밋으로 분석 기록을 새로 만들어 잇는다.
     * 연결한 AI가 원인을 설명할 때 근거를 확인할 커밋과 실행 기록이 한 곳에 묶여야 하기 때문이다.
     * 그 사이 브랜치가 바뀌었으면 만들지 않는다(다른 코드를 근거로 삼게 된다).
     *
     * @param engine 이 기록을 만들게 한 쪽(연결한 AI)
     */
    public String forRunOrNew(RunJob job, ObjectNode engine) {
        Optional<AnalysisStore.Link> linked = runs.link(job);
        if (linked.isPresent()) {
            return linked.get().analysisId();
        }
        if (job.status() != RunStatus.DONE) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_DONE", "끝난 점검만 물을 수 있습니다");
        }
        JsonNode input;
        try {
            input = JSON.readTree(Files.readAllBytes(runs.inputFile(job)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Object ran = runs.detail(job).get("versions");
        synchronized (store) {
            // 기다리는 사이 다른 요청이 먼저 이었을 수 있다
            linked = runs.link(job);
            if (linked.isPresent()) {
                return linked.get().analysisId();
            }
            ObjectNode made = request(job.projectId(), job.refs().a(), job.refs().b(), "explain");
            String id = made.get("id").asString();
            for (String side : List.of("A", "B")) {
                Object sha = ran instanceof Map<?, ?> m ? m.get(side) : null;
                if (sha == null || !sha.equals(version(made, side))) {
                    store.delete(id);
                    throw new ApiException(HttpStatus.CONFLICT, "BRANCH_MOVED",
                            "이 점검 뒤에 브랜치가 바뀌어 그때의 코드로 설명할 수 없습니다. 다시 점검한 뒤에 물어 주세요");
                }
            }
            store.update(id, an -> {
                an.set("engine", engine.deepCopy());
                an.put("status", "done").put("startedAt", Instant.now().toString());
                ObjectNode src = JSON.createObjectNode().put("title", "직접 고른 시험 상황").put("reason", "사람이 화면에서 고른 입력으로 점검했습니다.");
                ObjectNode n = proposal(an, "input", src, JSON.createObjectNode().put("tool", "screen").putNull("model"));
                n.set("input", input);
                check(n, List.of());
                ((ArrayNode) n.get("runIds")).add(job.runId());
                settle(an, n, new Decision("adopted", null, "run", job.runId() + " 실행"));
                ObjectNode ai = JSON.createObjectNode();
                ai.put("summary", "사람이 고른 입력으로 한 점검입니다. 시험 상황은 AI가 만들지 않았고, 위반의 원인만 AI에게 물었습니다.");
                ai.putArray("changes");
                ai.putArray("interactions");
                an.set("ai", ai);
                finish(an);
            });
            return id;
        }
    }

    public ObjectNode proposeFix(String id, JsonNode body, String model) {
        return proposeFix(id, body, engine(model));
    }

    /** @param engine 수정안을 쓴 쪽. 화면에서 연결한 AI면 {tool: 서비스, model} */
    public ObjectNode proposeFix(String id, JsonNode body, ObjectNode engine) {
        List<GitReader.Change> changes = changes(body.path("files"));
        ObjectNode[] out = new ObjectNode[1];
        store.update(id, a -> {
            RunJob job = linkedRun(a, str(body, "runId"));
            ObjectNode n = proposal(a, "fix", body, engine);
            String pid = n.get("id").asString();
            ObjectNode f = JSON.createObjectNode();
            f.put("runId", job.runId()).put("summary", text(str(body, "summary"), "summary", 2000));
            try (GitReader git = open(a)) {
                GitReader.Fix fix = git.fix(version(a, "A"), version(a, "B"), changes, message(id, pid));
                ArrayNode files = f.putArray("files");
                fix.files().forEach(files::add);
                f.put("diff", fix.diff()).put("branch", "mergeguard/fix-" + id.substring(id.length() - 4) + "-" + pid.toLowerCase(java.util.Locale.ROOT))
                        .put("commit", fix.commit()).put("branchCreated", false);
            }
            try {
                Files.createDirectories(store.dir(id));
                JSON.writeValue(fixFile(id, pid).toFile(), changes);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            n.set("fix", f);
            check(n, List.of());
            out[0] = n.deepCopy();
        });
        return out[0];
    }

    // ---------------------------------------------------------------- 사람의 결정

    public ObjectNode decide(String id, String pid, Decision d) {
        return view(store.update(id, a -> {
            ObjectNode p = find(a, pid);
            undecided(p);
            if ("adopted".equals(d.status())) {
                valid(p);
                if ("fix".equals(p.path("type").asString())) {
                    checkBranches(a);
                    publish(a, p);
                }
            }
            settle(a, p, d);
        }));
    }

    private void publish(ObjectNode a, ObjectNode p) {
        ObjectNode f = (ObjectNode) p.get("fix");
        String id = a.get("id").asString();
        String pid = p.get("id").asString();
        List<GitReader.Change> changes = List.of(JSON.readValue(fixFile(id, pid).toFile(), GitReader.Change[].class));
        try (GitReader git = open(a)) {
            git.publish(version(a, "A"), version(a, "B"), changes, message(id, pid), f.get("commit").asString(), f.get("branch").asString());
        }
        f.put("branchCreated", true);
    }

    /** 결정을 적는다. 사람의 요청으로 다시 낸 제안이 채택되면 원래 제안은 modified가 된다. */
    private static void settle(ObjectNode a, ObjectNode p, Decision d) {
        p.set("decision", d.toJson());
        JsonNode original = p.get("revises");
        if ("adopted".equals(d.status()) && original != null && original.isString()) {
            ObjectNode o = find(a, original.asString());
            if ("pending".equals(o.path("decision").path("status").asString())) {
                o.set("decision", new Decision("modified", d.by(), d.via(), p.get("id").asString() + "(으)로 바꿔 채택").toJson());
            }
        }
    }

    // ---------------------------------------------------------------- 실행

    /** @param byHuman 화면에서 사람이 눌렀으면 입력 제안을 채택으로 기록한다. Claude Code가 실행하면 검토 대기로 남는다. */
    public RunJob run(String id, String pid, boolean byHuman) {
        ObjectNode a = store.get(id);
        ObjectNode p = find(a, pid);
        checkBranches(a);
        String type = p.path("type").asString();
        if (type.equals("input")) {
            return submit(a, p, p.get("input"), byHuman ? "adopted" : null);
        }
        if (!type.equals("fix")) {
            throw ApiException.badRequest("INVALID_REQUEST", "입력 제안이나 수정안만 실행할 수 있습니다");
        }
        if (!"adopted".equals(p.path("decision").path("status").asString())) {
            throw new ApiException(HttpStatus.CONFLICT, "REVIEW_REQUIRED",
                    "사람이 채택한 수정안만 재검증할 수 있습니다. 화면에서 채택하거나 터미널에서 server/bin/mergeguard approve " + id + " " + pid);
        }
        JsonNode f = p.get("fix");
        try (GitReader git = open(a)) {
            if (!git.commit("refs/heads/" + f.get("branch").asString()).equals(Optional.of(f.get("commit").asString()))) {
                throw new ApiException(HttpStatus.CONFLICT, "BRANCH_MOVED", "수정 브랜치가 검토한 커밋과 다릅니다: " + f.get("branch").asString());
            }
        }
        RunJob parent = runs.get(f.get("runId").asString());
        JsonNode input;
        try {
            input = JSON.readTree(Files.readAllBytes(runs.inputFile(parent)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        RunJob job = runs.submit(new RunService.CreateRun(parent.projectId(), parent.refs().a(), parent.refs().b(),
                f.get("branch").asString(), parent.runId(), source(p, id, pid), input, null, null));
        link(id, pid, job, null);
        return job;
    }

    /** 화면에서 제안 입력을 (고쳐서) 실행했다. 같은 내용이면 adopted, 다르면 modified다. */
    public RunJob runEdited(RunService.CreateRun req) {
        ObjectNode a = store.get(req.analysisId());
        ObjectNode p = find(a, req.proposalId());
        if (!"input".equals(p.path("type").asString()) || !a.path("projectId").asString().equals(req.projectId())
                || !a.path("refs").path("a").asString().equals(req.a()) || !a.path("refs").path("b").asString().equals(req.b())) {
            throw ApiException.badRequest("INVALID_REQUEST", "분석의 프로젝트·브랜치와 같은 입력 제안이어야 합니다");
        }
        checkBranches(a);
        boolean same = p.get("input").equals(req.input());
        return submit(a, p, req.input(), same ? "adopted" : "modified");
    }

    private RunJob submit(ObjectNode a, ObjectNode p, JsonNode input, String decision) {
        if (!"modified".equals(decision)) {
            valid(p);
        }
        String status = p.path("decision").path("status").asString();
        if ("rejected".equals(status)) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_DECIDED", "거절한 제안입니다");
        }
        String id = a.get("id").asString();
        String pid = p.get("id").asString();
        RunJob job = runs.submit(new RunService.CreateRun(a.get("projectId").asString(), a.path("refs").path("a").asString(),
                a.path("refs").path("b").asString(), null, null, source(p, id, pid), input, null, null));
        link(id, pid, job, decision);
        return job;
    }

    private void link(String id, String pid, RunJob job, String decision) {
        store.update(id, a -> {
            ObjectNode p = find(a, pid);
            ((ArrayNode) p.get("runIds")).add(job.runId());
            if (decision != null && "pending".equals(p.path("decision").path("status").asString())) {
                settle(a, p, new Decision(decision, null, "run", decision.equals("modified") ? "입력을 고쳐 " + job.runId() + " 실행" : job.runId() + " 실행"));
            }
        });
    }

    // ---------------------------------------------------------------- 조회

    public ObjectNode get(String id) {
        return view(store.get(id));
    }

    /**
     * 시작되지 않은 분석(Claude Code 실행을 기다리는 것)과 제안 없이 실패한 분석을 지운다.
     * 제안이 하나라도 있는 분석은 사람의 결정과 실행 기록이 걸려 있으므로 지우지 않는다.
     */
    public void cancel(String id) {
        synchronized (store) {
            ObjectNode a = store.get(id);
            String status = a.path("status").asString();
            boolean empty = a.path("proposals").isEmpty();
            if (!("requested".equals(status) || "failed".equals(status) && empty)) {
                throw new ApiException(HttpStatus.CONFLICT, "ANALYSIS_NOT_CANCELLABLE",
                        "시작 전이거나 제안 없이 실패한 분석만 지울 수 있습니다(지금 상태: " + status + ", 제안 " + a.path("proposals").size() + "개)");
            }
            store.delete(id);
        }
    }

    public List<ObjectNode> list(int limit) {
        return store.list(limit).stream().map(AnalysisService::view).toList();
    }

    /** 실행과 연결된 분석. 실행이 없으면 404, 실행은 있는데 AI 기록이 없으면 빈 값. */
    public Optional<ObjectNode> forRun(String runId) {
        return runs.link(runs.get(runId)).map(l -> get(l.analysisId()));
    }

    /** MCP 도구가 읽는 원문. 버전별 파일은 분석에 고정된 커밋에서 읽는다. */
    public Optional<String> file(String id, String side, String path) {
        ObjectNode a = store.get(id);
        try (GitReader git = open(a)) {
            return git.file(tree(git, a, side), path);
        }
    }

    public String diff(String id, String side) {
        ObjectNode a = store.get(id);
        try (GitReader git = open(a)) {
            return git.diff(version(a, "BASE"), version(a, side));
        }
    }

    public ProjectRegistry.Project project(JsonNode analysis) {
        return projects.find(analysis.path("projectId").asString())
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_PROJECT", "등록이 사라진 프로젝트입니다"));
    }

    static ObjectNode view(ObjectNode a) {
        int total = 0;
        int invalid = 0;
        Map<String, Integer> by = new java.util.HashMap<>();
        for (JsonNode p : a.path("proposals")) {
            total++;
            if ("invalid".equals(p.path("check").path("status").asString())) {
                invalid++;
            } else {
                by.merge(p.path("decision").path("status").asString(), 1, Integer::sum);
            }
        }
        ObjectNode c = a.putObject("counts").put("total", total).put("invalid", invalid);
        for (String s : List.of("pending", "adopted", "modified", "rejected")) {
            c.put(s, by.getOrDefault(s, 0));
        }
        return a;
    }

    // ---------------------------------------------------------------- 근거 확인

    /** AI가 적은 근거를 고정된 커밋과 실행 기록에서 직접 찾아본다. */
    private ArrayNode evidence(GitReader git, ObjectNode a, RunJob job, JsonNode list, UnaryOperator<JsonNode> reveal) {
        ArrayNode out = JSON.createArrayNode();
        if (list.size() > 20) {
            throw ApiException.badRequest("INVALID_REQUEST", "근거는 20개까지");
        }
        for (JsonNode e : list) {
            ObjectNode o = out.addObject();
            String kind = str(e, "kind");
            String version = str(e, "version");
            o.put("kind", kind).put("version", version);
            if ("code".equals(kind)) {
                String path = str(e, "path");
                String quote = str(e, "quote");
                o.put("path", path);
                o.set("line", e.path("line").isInt() ? e.get("line") : null);
                o.put("quote", quote);
                String found = "이 버전에 파일이 없음";
                boolean ok = false;
                if (SIDES.contains(String.valueOf(version)) && path != null && quote != null && !quote.isBlank()) {
                    Optional<String> text = git.file(tree(git, a, version), path);
                    if (text.isPresent()) {
                        int line = locate(text.get(), str(reveal.apply(e), "quote"), e.path("line").asInt(0));
                        ok = line > 0;
                        found = ok ? line + "행" : "인용한 코드가 파일에 없음";
                    }
                } else {
                    found = "version은 BASE·A·B·MERGED, path와 quote가 필요함";
                }
                o.put("verified", ok).put("found", found);
            } else if ("observation".equals(kind)) {
                o.set("match", e.path("match"));
                o.set("count", e.path("count"));
                Optional<JsonNode> obs = job == null || version == null ? Optional.empty() : runs.observation(job, version);
                if (obs.isEmpty()) {
                    o.put("verified", false).put("found", "관측 기록 없음");
                } else {
                    long n = count(obs.get(), reveal.apply(e.path("match")));
                    o.put("verified", e.path("count").isIntegralNumber() && !e.path("match").isEmpty() && e.path("count").asLong() == n)
                            .put("found", n + "건");
                }
            } else {
                throw ApiException.badRequest("INVALID_REQUEST", "evidence[].kind는 code 또는 observation");
            }
        }
        return out;
    }

    /** 줄 앞뒤 공백을 무시하고 인용을 찾는다. 여러 곳이면 AI가 적은 줄에 가장 가까운 곳. 없으면 0. */
    static int locate(String text, String quote, int near) {
        List<String> file = text.lines().map(String::strip).toList();
        List<String> q = quote.strip().lines().map(String::strip).toList();
        int best = 0;
        for (int i = 0; i + q.size() <= file.size(); i++) {
            boolean hit = q.size() == 1 ? file.get(i).contains(q.get(0)) : file.subList(i, i + q.size()).equals(q);
            if (hit && (best == 0 || Math.abs(i + 1 - near) < Math.abs(best - near))) {
                best = i + 1;
            }
        }
        return best;
    }

    /** 관측 기록의 모든 행 중 match의 필드가 전부 같은 행 수. 요청 순서(steps)는 문자열이라 걸리지 않는다. */
    static long count(JsonNode n, JsonNode match) {
        long c = 0;
        if (n.isArray()) {
            for (JsonNode row : n) {
                boolean all = row.isObject();
                for (Map.Entry<String, JsonNode> m : match.properties()) {
                    JsonNode v = row.get(m.getKey());
                    all &= v != null && v.isValueNode() && v.asString().equals(m.getValue().asString(""));
                }
                c += all ? 1 : 0;
            }
        } else if (n.isObject()) {
            for (Map.Entry<String, JsonNode> e : n.properties()) {
                c += count(e.getValue(), match);
            }
        }
        return c;
    }

    // ---------------------------------------------------------------- 도우미

    private GitReader open(JsonNode a) {
        return new GitReader(project(a).repo());
    }

    private static String version(JsonNode a, String v) {
        return a.path("versions").path(v).asString();
    }

    private static String tree(GitReader git, JsonNode a, String side) {
        if (!SIDES.contains(side)) {
            throw ApiException.badRequest("INVALID_REQUEST", "version은 BASE, A, B, MERGED 중 하나");
        }
        if (!side.equals("MERGED")) {
            return version(a, side);
        }
        GitReader.Merge m = git.merge(version(a, "A"), version(a, "B"));
        if (!m.clean()) {
            throw ApiException.badRequest("TEXT_CONFLICT", "텍스트 충돌이라 병합본이 없습니다: " + m.conflictFiles());
        }
        return m.tree();
    }

    private void checkBranches(JsonNode a) {
        try (GitReader git = open(a)) {
            for (String s : List.of("a", "b")) {
                String ref = a.path("refs").path(s).asString();
                if (!git.commit("refs/heads/" + ref).equals(Optional.of(version(a, s.toUpperCase(java.util.Locale.ROOT))))) {
                    throw new ApiException(HttpStatus.CONFLICT, "BRANCH_MOVED", ref + " 브랜치가 분석한 뒤 바뀌었습니다. 새로 분석하세요");
                }
            }
        }
    }

    /** 이 분석의 같은 커밋으로 끝까지 돈 실행만 설명·수정 대상으로 삼는다. */
    private RunJob linkedRun(ObjectNode a, String runId) {
        RunJob job = runs.get(runId);
        boolean linked = runs.link(job).map(l -> l.analysisId().equals(a.get("id").asString())).orElse(false);
        if (!linked || job.status() != RunStatus.DONE) {
            throw ApiException.badRequest("INVALID_REQUEST", "이 분석의 제안으로 실행해 끝난 실행이 아닙니다: " + runId);
        }
        return job;
    }

    private static ObjectNode proposal(ObjectNode a, String type, JsonNode src, String model) {
        return proposal(a, type, src, engine(model));
    }

    private static ObjectNode proposal(ObjectNode a, String type, JsonNode src, ObjectNode engine) {
        ArrayNode list = (ArrayNode) a.get("proposals");
        if (list.size() >= MAX_PROPOSALS) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_PROPOSALS", "한 분석의 제안은 " + MAX_PROPOSALS + "개까지");
        }
        String id = "P" + (list.size() + 1);
        String revises = str(src, "revises");
        if (revises != null) {
            ObjectNode o = find(a, revises);
            if (!o.path("type").asString().equals(type)) {
                throw ApiException.badRequest("INVALID_REQUEST", "revises는 같은 종류의 제안이어야 합니다");
            }
            o.put("supersededBy", id);
        }
        ObjectNode n = list.addObject();
        n.put("id", id).put("type", type);
        n.put("title", text(str(src, "title"), "title", 200));
        n.put("reason", text(str(src, "reason"), "reason", 2000));
        n.put("interactionId", str(src, "interactionId"));
        n.set("engine", engine.deepCopy());
        n.put("createdAt", Instant.now().toString());
        n.set("decision", AnalysisStore.pending());
        n.put("revises", revises).putNull("supersededBy");
        n.putArray("runIds");
        n.putNull("input").putNull("explanation").putNull("fix");
        return n;
    }

    private static void check(ObjectNode p, List<String> reasons) {
        ObjectNode c = p.putObject("check").put("status", reasons.isEmpty() ? "valid" : "invalid");
        ArrayNode r = c.putArray("reasons");
        reasons.forEach(r::add);
    }

    private static ObjectNode find(ObjectNode a, String pid) {
        for (JsonNode p : a.path("proposals")) {
            if (p.path("id").asString().equals(pid)) {
                return (ObjectNode) p;
            }
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "PROPOSAL_NOT_FOUND", "제안 없음: " + pid);
    }

    private static void valid(JsonNode p) {
        if (!"valid".equals(p.path("check").path("status").asString())) {
            List<String> why = new ArrayList<>();
            p.path("check").path("reasons").forEach(r -> why.add(r.asString()));
            throw new ApiException(HttpStatus.CONFLICT, "PROPOSAL_INVALID", "기계 검사를 통과하지 못한 제안입니다", why);
        }
    }

    private static void undecided(JsonNode p) {
        if (!"pending".equals(p.path("decision").path("status").asString())) {
            throw new ApiException(HttpStatus.CONFLICT, "ALREADY_DECIDED", "이미 결정한 제안입니다: " + p.path("id").asString());
        }
    }

    private static List<GitReader.Change> changes(JsonNode files) {
        if (!files.isArray() || files.isEmpty() || files.size() > 20) {
            throw ApiException.badRequest("INVALID_FIX", "files는 1~20개의 배열");
        }
        List<GitReader.Change> out = new ArrayList<>();
        Set<String> seen = new TreeSet<>();
        for (JsonNode f : files) {
            GitReader.Change c = new GitReader.Change(str(f, "path"), str(f, "content"), str(f, "find"), str(f, "replace"));
            if (!seen.add(String.valueOf(c.path()))) {
                throw ApiException.badRequest("INVALID_FIX", "같은 파일은 한 번만 적습니다(여러 곳을 고치면 content 사용): " + c.path());
            }
            out.add(c);
        }
        return out;
    }

    private Path fixFile(String id, String pid) {
        return store.dir(id).resolve("fix-" + pid + ".json");
    }

    private static String message(String id, String pid) {
        return "MergeGuard AI fix " + id + " " + pid;
    }

    /** 실행 기록에 남는 출처. 제안을 만든 도구(claude-code, mergeguard, 연결한 AI 서비스)를 앞에 붙인다. */
    private static String source(JsonNode proposal, String id, String pid) {
        String tool = proposal.path("engine").path("tool").asString("claude-code");
        return tool + ":" + id + "/" + pid;
    }

    static ObjectNode engine(String model) {
        if (model != null && (model.length() > 100 || model.chars().anyMatch(Character::isISOControl))) {
            throw ApiException.badRequest("INVALID_REQUEST", "model은 100자 이하");
        }
        return JSON.createObjectNode().put("tool", "claude-code").put("model", model);
    }

    private static void finish(ObjectNode a) {
        Instant now = Instant.now();
        a.put("finishedAt", now.toString());
        JsonNode s = a.get("startedAt");
        if (s != null && s.isString()) {
            a.put("durationMs", Duration.between(Instant.parse(s.asString()), now).toMillis());
        }
    }

    static String str(JsonNode n, String f) {
        JsonNode v = n == null ? null : n.get(f);
        return v != null && v.isString() ? v.asString() : null;
    }

    private static String text(String s, String name, int max) {
        if (s == null || s.isBlank() || s.length() > max) {
            throw ApiException.badRequest("INVALID_REQUEST", name + "은(는) 1~" + max + "자 문장이어야 합니다");
        }
        return s;
    }
}
