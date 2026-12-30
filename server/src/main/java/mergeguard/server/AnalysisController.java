package mergeguard.server;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.JsonNode;

/** 화면과 터미널이 쓰는 AI 작업·규칙 API. 사람의 결정은 여기로만 들어온다. */
@RestController
@RequestMapping("/api")
class AnalysisController {
    /**
     * @param engine "builtin"이면 AI 없이 서버가 시험 입력을 만든다. "connected"면 설정에서 연결한 AI에게 맡긴다.
     *               빼면 Claude Code가 이어받을 요청만 만든다
     */
    record Request(String projectId, String a, String b, String engine, Integer k, Long seed) {
    }

    private final AnalysisService analyses;
    private final RunService runs;
    private final ProjectRegistry projects;
    private final CustomProjects custom;
    private final RepoImporter importer;
    private final SameOrigin origin;
    private final AiAssist assist;
    private final AutoSetup setup;
    private final ApprovalToken approval;

    AnalysisController(AnalysisService analyses, RunService runs, ProjectRegistry projects, CustomProjects custom,
            RepoImporter importer, SameOrigin origin, AiAssist assist, AutoSetup setup, ApprovalToken approval) {
        this.setup = setup;
        this.approval = approval;
        this.importer = importer;
        this.origin = origin;
        this.assist = assist;
        this.analyses = analyses;
        this.runs = runs;
        this.projects = projects;
        this.custom = custom;
    }

    @PostMapping("/analyses")
    ResponseEntity<JsonNode> create(@RequestBody Request r, jakarta.servlet.http.HttpServletRequest req) {
        GitCheck.require();
        if ("connected".equals(r.engine())) {
            // 저장된 키로 바깥 서비스를 부르고 변경 내용을 보내는 일이라 화면에서 누른 것만 받는다.
            origin.screenOnly(req);
        }
        if (r.engine() != null && !List.of("builtin", "connected").contains(r.engine())) {
            throw ApiException.badRequest("INVALID_REQUEST", "engine은 builtin 또는 connected");
        }
        JsonNode a = "builtin".equals(r.engine()) ? analyses.generate(r.projectId(), r.a(), r.b(), r.k(), r.seed())
                : "connected".equals(r.engine()) ? assist.start(r.projectId(), r.a(), r.b(), r.k())
                : analyses.request(r.projectId(), r.a(), r.b(), "web");
        return ResponseEntity.accepted().location(URI.create("/api/analyses/" + a.get("id").asString())).body(a);
    }

    @GetMapping("/analyses")
    List<? extends JsonNode> list(@RequestParam(defaultValue = "50") int limit) {
        return analyses.list(limit);
    }

    @GetMapping("/analyses/{id}")
    JsonNode get(@PathVariable String id) {
        return analyses.get(id);
    }

    /** 시작되지 않은 분석(대기 항목)이나 제안 없이 실패한 분석을 지운다. 화면에서 누른 것만 받는다. */
    @org.springframework.web.bind.annotation.DeleteMapping("/analyses/{id}")
    ResponseEntity<Void> cancel(@PathVariable String id, jakarta.servlet.http.HttpServletRequest req) {
        origin.screenOnly(req);
        analyses.cancel(id);
        return ResponseEntity.noContent().build();
    }

    /** 사람이 AI 제안을 채택하거나 기각한다. 화면이나 사람이 연 터미널에서만 받는다({@link ApprovalToken}). */
    @PostMapping("/analyses/{id}/proposals/{pid}/decision")
    JsonNode decide(@PathVariable String id, @PathVariable String pid, @RequestBody Decision.Body body, jakarta.servlet.http.HttpServletRequest req) {
        approval.require(req, origin);
        return analyses.decide(id, pid, body.checked());
    }

    @PostMapping("/analyses/{id}/proposals/{pid}/run")
    ResponseEntity<Map<String, Object>> run(@PathVariable String id, @PathVariable String pid) {
        RunJob job = analyses.run(id, pid, true);
        return ResponseEntity.accepted().location(URI.create("/api/runs/" + job.runId())).body(runs.detail(job));
    }

    @GetMapping("/analyses/{id}/report")
    ResponseEntity<String> report(@PathVariable String id) {
        return ResponseEntity.ok().contentType(new MediaType("text", "markdown", java.nio.charset.StandardCharsets.UTF_8))
                .body(AnalysisReport.markdown(analyses.get(id), runId -> runs.detail(runs.get(runId))));
    }

    @GetMapping("/runs/{runId}/ai")
    ResponseEntity<JsonNode> forRun(@PathVariable String runId) {
        // AI 없이 시작한 실행은 정상이므로 오류(404)가 아니라 내용 없음(204)이다.
        return analyses.forRun(runId).<ResponseEntity<JsonNode>>map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/projects/{id}")
    Map<String, Object> project(@PathVariable String id) {
        ProjectRegistry.Project p = find(id);
        return detail(p);
    }

    /**
     * GitHub 저장소를 받아 등록한다. 다른 사이트의 페이지가 이 PC의 서버를 시켜 저장소를 받게 하지 못하도록,
     * 브라우저가 보낸 요청이면 이 서버의 화면에서 온 것만 받는다.
     */
    @PostMapping(path = "/projects/import", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> importRepo(@RequestBody Map<String, String> body, jakarta.servlet.http.HttpServletRequest req) {
        GitCheck.require();
        origin.check(req);
        return importer.importRepo(body == null ? null : body.get("url"));
    }

    /** 사람이 AI가 쓴 연결 파일 초안을 승인하거나 거절한다. */
    @PostMapping(path = "/projects/{id}/adapter/decision", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> decideAdapter(@PathVariable String id, @RequestBody Map<String, String> body, jakarta.servlet.http.HttpServletRequest req) {
        approval.require(req, origin);
        ProjectRegistry.Project p = find(id);
        custom.decideAdapter(p, body == null ? null : String.valueOf(body.get("decision")));
        return detail(p);
    }

    /** 지금 연결 파일의 글과 출처. 화면의 편집기가 채워 둘 내용이다. */
    @GetMapping("/projects/{id}/adapter")
    Map<String, Object> adapter(@PathVariable String id) {
        ProjectRegistry.Project p = find(id);
        Map<String, Object> m = new java.util.LinkedHashMap<>();
        m.put("text", custom.adapterText(p));
        m.put("adapterState", custom.adapterState(p));
        return m;
    }

    /**
     * 연결 파일 양식이 고를 거리: 모든 브랜치에서 찾은 JSON API 주소, 요청 본문의 필드, 일부 브랜치에만 있는 주소의 기능 구분 제안.
     * 저장소의 소스를 글자로만 읽는다(체크아웃, 빌드, 실행 없음). 읽기만 하므로 누구의 요청인지는 따지지 않는다.
     */
    @GetMapping("/projects/{id}/adapter/scan")
    AdapterScan.Result scanAdapter(@PathVariable String id) {
        ProjectRegistry.Project p = find(id);
        if (!p.custom() || p.dir() == null) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "ADAPTER_FIXED", "이 프로젝트는 연결 파일을 쓰지 않습니다");
        }
        List<String> branches = projects.branches(p);
        if (branches.isEmpty()) {
            return new AdapterScan.Result(List.of(), List.of(), false, false, List.of(), null, List.of());
        }
        return AdapterScan.scan(p.repo(), branches, custom.importedFolder(p));
    }

    /**
     * 사람이 화면에서 쓴 연결 파일을 저장한다. 파일을 직접 고친 것과 같아 승인 없이 점검에 쓴다.
     * 그래서 이 서버의 화면에서 보낸 것만 받는다. Origin이 없는 요청(MCP로 이어진 AI나 스크립트 같은 이 PC의 다른 프로그램)도 거절한다.
     * 그렇지 않으면 AI가 쓴 파일이 사람의 것으로 저장되어 승인을 건너뛴다. AI는 propose_adapter로 초안을 올린다.
     */
    @PostMapping(path = "/projects/{id}/adapter", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> saveAdapter(@PathVariable String id, @RequestBody JsonNode body, jakarta.servlet.http.HttpServletRequest req) {
        origin.screenOnly(req);
        ProjectRegistry.Project p = find(id);
        custom.saveAdapter(p, body == null ? null : body.get("adapter"));
        return detail(p);
    }

    /** 화면에서 누른 연결 시험의 상태. 한 적이 없으면 {status: "idle"}. */
    @GetMapping("/projects/{id}/trial")
    JsonNode trialState(@PathVariable String id) {
        find(id);
        return setup.trialView(id);
    }

    /** 지금 연결 파일로 한 브랜치를 띄워 시험한다. AI를 부르지 않지만 저장소의 빌드가 이 PC에서 돌기 때문에 화면에서 누른 것만 받는다. */
    @PostMapping(path = "/projects/{id}/trial", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    JsonNode trialStart(@PathVariable String id, @RequestBody Map<String, String> body, jakarta.servlet.http.HttpServletRequest req) {
        GitCheck.require();
        origin.screenOnly(req);
        find(id);
        return setup.startTrial(id, body == null ? null : body.get("branch"));
    }

    /** 자동 준비의 진행 상태. 한 적이 없으면 {status: "idle"}. */
    @GetMapping("/projects/{id}/setup")
    JsonNode setupState(@PathVariable String id) {
        find(id);
        return setup.view(id);
    }

    /**
     * 연결한 AI로 연결 파일 초안과 규칙 후보를 만들고 두 브랜치를 실제로 띄워 시험한다. 소스가 연결한 서비스로 나가고
     * 저장소의 빌드가 이 PC에서 돌기 때문에 화면에서 누른 것만 받는다. 승인은 하지 않는다.
     */
    @PostMapping(path = "/projects/{id}/setup", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    JsonNode setupStart(@PathVariable String id, @RequestBody Map<String, String> body, jakarta.servlet.http.HttpServletRequest req) {
        GitCheck.require();
        origin.screenOnly(req);
        find(id);
        return setup.start(id, body == null ? null : body.get("a"), body == null ? null : body.get("b"), body == null ? null : body.get("requirement"));
    }

    @PostMapping("/projects/{id}/refresh")
    Map<String, Object> refresh(@PathVariable String id, jakarta.servlet.http.HttpServletRequest req) {
        GitCheck.require();
        origin.check(req);
        return importer.refresh(find(id));
    }

    /**
     * 받아 온 프로젝트를 이 PC에서 지운다. 사람이 화면에서 누른 것만 받는다(Origin 없는 요청과 다른 사이트는 거절).
     */
    @org.springframework.web.bind.annotation.DeleteMapping("/projects/{id}")
    Map<String, Object> remove(@PathVariable String id, jakarta.servlet.http.HttpServletRequest req) {
        approval.require(req, origin);
        importer.remove(find(id));
        return Map.of("id", id, "removed", true);
    }

    @GetMapping("/projects/{id}/rules")
    JsonNode rules(@PathVariable String id) {
        return custom.rules(find(id));
    }

    /**
     * 사람이 화면의 양식으로 쓴 규칙을 초안으로 넣는다. AI 없이 규칙을 만드는 길이다. 승인은 따로 한다(넣은 문장을 읽어 보고 승인한다).
     * 형식이나 연결 파일과 맞지 않으면 INVALID_RULE과 틀린 곳을 돌려준다.
     * 초안의 출처를 "화면에서 넣음"으로 적으므로 이 서버의 화면에서 보낸 것만 받는다. AI는 MCP draft_rules로, 터미널은 draft-rule로 넣는다.
     */
    @PostMapping(path = "/projects/{id}/rules", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    JsonNode draftRule(@PathVariable String id, @RequestBody JsonNode body, jakarta.servlet.http.HttpServletRequest req) {
        origin.screenOnly(req);
        ProjectRegistry.Project p = find(id);
        JsonNode requirement = body == null ? null : body.get("requirement");
        custom.draft(p, requirement != null && requirement.isString() ? requirement.asString() : null, body == null ? null : body.get("rule"),
                tools.jackson.databind.node.JsonNodeFactory.instance.objectNode().put("tool", "screen").putNull("model"),
                body != null && body.path("replace").asBoolean(false));
        return custom.rules(p);
    }

    /**
     * 저장소에 들어 있는 규칙 파일(mergeguard/rules.json)의 규칙 가운데 아직 없는 것을 초안으로 넣는다. 승인은 따로 한다.
     * 넣지 못한 규칙은 refused에 이유와 함께 돌려준다.
     */
    @PostMapping(path = "/projects/{id}/rules/from-repo", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> draftRepoRules(@PathVariable String id, jakarta.servlet.http.HttpServletRequest req) {
        origin.screenOnly(req);
        ProjectRegistry.Project p = find(id);
        List<RepoRules.Refused> refused = custom.draftRepoRules(p);
        return Map.of("rules", custom.rules(p), "refused", refused);
    }

    /**
     * 사람이 규칙을 지운다. 승인한 규칙을 지우면 판정에 쓰는 규칙이 바뀌므로 승인과 같은 문을 지난다({@link ApprovalToken}).
     * 지운 규칙의 내용과 결정 기록은 프로젝트 폴더의 rules-removed.json에 남는다.
     */
    @org.springframework.web.bind.annotation.DeleteMapping("/projects/{id}/rules/{ruleId}")
    JsonNode removeRule(@PathVariable String id, @PathVariable String ruleId, jakarta.servlet.http.HttpServletRequest req) {
        approval.require(req, origin);
        ProjectRegistry.Project p = find(id);
        if (!p.custom() || p.dir() == null) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "RULES_FIXED", "공지·예약 규칙은 판정 모듈에 고정되어 있습니다");
        }
        custom.remove(p, ruleId);
        return custom.rules(p);
    }

    /** 사람이 규칙 초안을 승인하거나 거절하고, 내린 결정을 취소(pending)한다. 화면이나 사람이 연 터미널에서만 받는다({@link ApprovalToken}). */
    @PostMapping("/projects/{id}/rules/{ruleId}/decision")
    JsonNode decideRule(@PathVariable String id, @PathVariable String ruleId, @RequestBody Decision.Body body, jakarta.servlet.http.HttpServletRequest req) {
        approval.require(req, origin);
        ProjectRegistry.Project p = find(id);
        if (body != null && "pending".equals(body.decision())) {
            // 결정 취소: 승인이나 거절을 초안으로 되돌린다. 잘못 승인한 규칙을 판정에서 빼는 길이다
            custom.reopen(p, ruleId);
        } else {
            custom.decide(p, ruleId, body.checked());
        }
        return custom.rules(p);
    }

    private ProjectRegistry.Project find(String id) {
        return projects.find(id).orElseThrow(() -> new ApiException(org.springframework.http.HttpStatus.NOT_FOUND,
                "UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다: " + id));
    }

    private Map<String, Object> detail(ProjectRegistry.Project p) {
        List<String> branches = projects.branches(p);
        Map<String, Object> m = custom.detail(p, branches, projects.suggested(p, branches));
        m.put("example", p.example());
        m.put("origin", p.origin());
        // 이 PC의 경로는 서버가 직접 받아 둔 저장소에 한해서만 알려 준다(연결 파일을 어디서 고칠지 알아야 한다).
        if (p.custom() && p.dir() != null && p.origin() != null) {
            m.put("adapterFile", p.dir().resolve("adapter.json").toString());
            m.put("repoDir", p.repo().toString());
        }
        return m;
    }
}
