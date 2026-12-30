package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.networknt.schema.Error;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;

import mergeguard.custom.Adapter;
import mergeguard.custom.CustomCase;
import mergeguard.custom.Rule;
import mergeguard.verdict.ParseResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/** 직접 등록한 프로젝트의 연결 파일과 규칙. 규칙은 사람이 승인한 것만 실행에 넘긴다. */
@Service
public class CustomProjects {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final JsonMapper PRETTY = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    private static final int MAX_RULES = 100;

    /** @return 연결 파일. 문제가 있으면 errors */
    public ParseResult<Adapter> adapter(ProjectRegistry.Project p) {
        Path f = p.dir() == null ? null : p.dir().resolve("adapter.json");
        if (f == null || !Files.isRegularFile(f)) {
            return new ParseResult<>(null, List.of("연결 파일이 없습니다. 프로젝트 화면의 \"화면에서 직접 쓰기\"에서 채우세요"));
        }
        try {
            return Adapter.parse(Files.readString(f));
        } catch (IOException e) {
            return new ParseResult<>(null, List.of("adapter.json을 읽지 못함: " + e.getMessage()));
        }
    }

    /** 입력 검사: 공통 모양 → 프로젝트 inputSchema → 모든 단계의 값이 채워지는지. */
    public InputValidator.Checked check(ProjectRegistry.Project p, JsonNode input) {
        ParseResult<Adapter> a = adapter(p);
        if (!a.ok()) {
            return new InputValidator.Checked(null, null, a.errors());
        }
        return check(a.value(), input);
    }

    static InputValidator.Checked check(Adapter a, JsonNode input) {
        ParseResult<CustomCase> c = CustomCase.parse(JSON.writeValueAsString(input));
        if (!c.ok()) {
            return new InputValidator.Checked(null, null, c.errors());
        }
        List<String> errors = new ArrayList<>();
        try {
            for (Error e : SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                    .getSchema(a.inputSchema()).validate(c.value().values())) {
                errors.add("values" + e);
            }
        } catch (RuntimeException e) {
            // AI가 쓴 inputSchema가 JSON Schema로 읽히지 않으면(없는 $ref 등) 검사기가 예외를 던진다. 자동 준비 전체를 멈추지 않고 고칠 거리로 돌려준다
            errors.add("inputSchema: JSON Schema로 읽을 수 없다(" + e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage().lines().findFirst().orElse("")) + ")");
        }
        if (errors.isEmpty()) {
            errors.addAll(a.calls(c.value().values()).errors());
            errors.addAll(a.resetBody(c.value().values()).errors());
            errors.addAll(a.reads(c.value().values()).errors());
        }
        return errors.isEmpty() ? new InputValidator.Checked("custom", c.value().caseId(), List.of())
                : new InputValidator.Checked(null, null, errors);
    }

    // ---------------------------------------------------------------- 규칙

    public synchronized ObjectNode rules(ProjectRegistry.Project p) {
        ObjectNode out = JSON.createObjectNode();
        out.put("projectId", p.id());
        out.put("editable", p.custom());
        if (!p.custom()) {
            out.putNull("ruleVersion");
            out.putArray("rules");
            return out;
        }
        ArrayNode rules = read(p);
        String approved = approvedJson(rules);
        out.put("ruleVersion", approved.equals("[]") ? null : "custom:" + p.id() + "@"
                + RunService.sha256(approved.getBytes(java.nio.charset.StandardCharsets.UTF_8)).substring(0, 12));
        out.set("rules", rules);
        return out;
    }

    /** 승인된 규칙만 담은 JSON 배열. 실행기에 넘기는 바이트이고 규칙 버전의 해시 대상이다. */
    public synchronized String approved(ProjectRegistry.Project p) {
        return approvedJson(read(p));
    }

    /** 아직 승인도 거절도 하지 않은 규칙 후보(id, title). 판정에 쓰지 않으므로 결과를 볼 때 남아 있었다고 알린다. */
    public synchronized ArrayNode pending(ProjectRegistry.Project p) {
        ArrayNode out = JSON.createArrayNode();
        read(p).forEach(r -> {
            if ("pending".equals(r.path("decision").path("status").asString()) && judges(r.path("rule"))) {
                out.addObject().put("id", r.path("rule").path("id").asString()).put("title", r.path("rule").path("title").asString());
            }
        });
        return out;
    }

    /** 승인된 규칙 가운데 판정에 쓰는 것이 있는지. 정상적인 거절로 확인한 기록만 있으면 검사할 것이 없다. */
    static boolean judging(String approvedRules) {
        for (JsonNode r : JSON.readTree(approvedRules)) {
            if (judges(r)) {
                return true;
            }
        }
        return false;
    }

    static boolean judges(JsonNode rule) {
        return !Rule.Type.refusalExpected.name().equals(rule.path("type").asString(""));
    }

    private static String approvedJson(ArrayNode rules) {
        ArrayNode out = JSON.createArrayNode();
        rules.forEach(r -> {
            if ("adopted".equals(r.path("decision").path("status").asString())) {
                out.add(r.get("rule"));
            }
        });
        return JSON.writeValueAsString(out);
    }

    /**
     * 연결 파일이 누구 손에서 나왔고 지금 점검에 써도 되는지.
     * none: 없음, skeleton: 자동으로 만든 뼈대 그대로, ai-draft: AI가 쓴 초안(사람 승인 전), ai-rejected: 사람이 거절한 초안,
     * ai-approved: AI가 쓰고 사람이 승인함, human: 사람이 쓰거나 고친 파일.
     */
    public Map<String, Object> adapterState(ProjectRegistry.Project p) {
        Map<String, Object> m = new LinkedHashMap<>();
        Path file = p.dir() == null ? null : p.dir().resolve("adapter.json");
        if (file == null || !Files.isRegularFile(file)) {
            m.put("source", "none");
            return m;
        }
        JsonNode meta = meta(p);
        String sha;
        try {
            sha = RepoImporter.sha(file);
        } catch (IOException e) {
            m.put("source", "human");
            return m;
        }
        JsonNode draft = meta.path("adapterDraft");
        if (meta.path("skeletonSha").asString("").equals(sha) || emptySkeleton(file)) {
            m.put("source", "skeleton");
        } else if (draft.path("sha").asString("").equals(sha)) {
            m.put("source", meta.path("adapterApproved").asString("").equals(sha) ? "ai-approved"
                    : draft.path("rejected").asBoolean(false) ? "ai-rejected" : "ai-draft");
            m.put("draftedBy", draft.path("by"));
            m.put("at", draft.path("at").asString(null));
            m.put("note", draft.path("note").asString(null));
            List<String> repairs = new java.util.ArrayList<>();
            draft.path("serverRepairs").forEach(x -> repairs.add(x.asString("")));
            m.put("serverRepairs", repairs);
        } else {
            m.put("source", "human");
        }
        return m;
    }

    /** 점검에 쓸 수 없는 연결 파일이면 그 이유. 쓸 수 있으면 null. */
    public String adapterBlock(ProjectRegistry.Project p) {
        return switch ((String) adapterState(p).get("source")) {
            case "skeleton" -> "연결 파일이 내용 없는 뼈대입니다. 요청 본문과 입력 형식, 예시 입력을 채워야 점검할 수 있습니다";
            case "ai-draft" -> "연결 파일이 AI가 쓴 초안입니다. 프로젝트 화면에서 내용을 확인하고 승인하면 점검에 씁니다";
            case "ai-rejected" -> "연결 파일 초안을 거절한 상태입니다. 새 초안을 받거나 직접 고쳐야 점검할 수 있습니다";
            default -> null;
        };
    }

    /**
     * AI가 쓴 연결 파일 초안을 받는다. 형식과 예시 입력을 검사하고, 사람이 승인하기 전에는 점검에 쓰지 않는다.
     * 사람이 쓰거나 고친 파일은 덮어쓰지 않는다.
     */
    public synchronized Map<String, Object> proposeAdapter(ProjectRegistry.Project p, JsonNode adapter, JsonNode draftedBy, String note) {
        return proposeAdapter(p, adapter, draftedBy, note, List.of());
    }

    /** 서버가 고친 것으로 보이려는 AI 메모의 머리말. 화면은 serverRepairs만 서버가 고친 것으로 보이므로 메모에서는 떼어 낸다 */
    private static final java.util.regex.Pattern POSING = java.util.regex.Pattern.compile("^\\s*(서버가\\s*)?AI 초안에서 자동으로 고친 것\\s*:?\\s*");

    /**
     * @param serverRepairs 서버가 AI 초안에서 자동으로 고친 것(AutoSetup.repair). AI의 메모(note)와 따로 저장하고 따로 보인다.
     *     메모는 AI가 쓴 글이라 그 안의 말로 서버가 고친 것처럼 보이게 할 수 없어야 한다.
     */
    public synchronized Map<String, Object> proposeAdapter(ProjectRegistry.Project p, JsonNode adapter, JsonNode draftedBy, String note, List<String> serverRepairs) {
        if (note != null) {
            note = POSING.matcher(note).replaceFirst("");
        }
        if (!p.custom() || p.dir() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "ADAPTER_FIXED", "이 프로젝트는 연결 파일을 쓰지 않습니다");
        }
        String source = (String) adapterState(p).get("source");
        if (source.equals("human") || source.equals("ai-approved")) {
            throw new ApiException(HttpStatus.CONFLICT, "ADAPTER_EXISTS", source.equals("human")
                    ? "사람이 쓰거나 고친 연결 파일이 있어 덮어쓰지 않습니다. 바꾸려면 사람이 그 파일을 지우거나 옮겨야 합니다: " + p.dir().resolve("adapter.json")
                    : "사람이 승인한 연결 파일이 있습니다. 새 초안을 받으려면 프로젝트 화면에서 승인을 취소해야 합니다");
        }
        if (note != null && note.length() > 2000) {
            throw ApiException.badRequest("INVALID_ADAPTER", "note는 2000자 이하");
        }
        String text = validated(adapter, "연결 파일 초안이 형식에 맞지 않습니다");
        ParseResult<Adapter> a = Adapter.parse(text);
        try {
            Path file = p.dir().resolve("adapter.json");
            replace(file, text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ObjectNode meta = (ObjectNode) meta(p);
            meta.remove(List.of("skeletonSha", "adapterApproved"));
            ObjectNode d = meta.putObject("adapterDraft");
            d.put("sha", RepoImporter.sha(file));
            d.set("by", draftedBy);
            d.put("at", Instant.now().toString());
            if (note != null && !note.isBlank()) {
                d.put("note", note);
            }
            if (!serverRepairs.isEmpty()) {
                tools.jackson.databind.node.ArrayNode r = d.putArray("serverRepairs");
                serverRepairs.forEach(r::add);
            }
            replace(p.dir().resolve("project.json"), PRETTY.writeValueAsBytes(meta));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "연결 파일을 저장하지 못했습니다: " + e.getMessage());
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "pending");
        out.put("steps", a.value().steps().size());
        out.put("next", "사람의 승인이 필요합니다. 승인 전에도 연결 시험(mergeguard try " + p.id() + " <브랜치>)은 할 수 있습니다. 승인은 프로젝트 화면에서 사람이 합니다");
        return out;
    }

    /** 연결 파일 내용을 검사해 저장할 글로 바꾼다. 형식, 예시 입력이 맞지 않으면 틀린 곳을 하나씩 담아 거절한다. */
    private String validated(JsonNode adapter, String message) {
        if (adapter == null || !adapter.isObject()) {
            throw ApiException.badRequest("INVALID_ADAPTER", "adapter는 연결 파일 내용(객체)입니다");
        }
        String text = PRETTY.writeValueAsString(adapter) + "\n";
        ParseResult<Adapter> a = Adapter.parse(text);
        List<String> errors = new ArrayList<>(a.errors());
        if (a.ok() && a.value().exampleInput() == null) {
            errors.add("exampleInput: 모든 요청이 한 번은 나가는 예시 입력이 필요합니다");
        } else if (a.ok()) {
            check(a.value(), a.value().exampleInput()).errors().forEach(e -> errors.add("exampleInput " + e));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ADAPTER", message, errors);
        }
        return text;
    }

    /** 지금 연결 파일의 글. 파일이 없으면 null. 형식이 틀린 파일도 고칠 수 있게 글 그대로 돌려준다 */
    public String adapterText(ProjectRegistry.Project p) {
        if (!p.custom() || p.dir() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "ADAPTER_FIXED", "이 프로젝트는 연결 파일을 쓰지 않습니다");
        }
        Path file = p.dir().resolve("adapter.json");
        try {
            return Files.isRegularFile(file) ? Files.readString(file) : null;
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "연결 파일을 읽지 못했습니다: " + e.getMessage());
        }
    }

    /**
     * 사람이 화면에서 쓴 연결 파일을 저장한다. 파일을 직접 고친 것과 같아서 사람의 것(human)이 되고, 따로 승인하지 않아도 점검에 쓴다.
     * AI 초안이나 승인한 파일 위에 써도 된다. 형식이 틀리면 저장하지 않는다.
     */
    public synchronized void saveAdapter(ProjectRegistry.Project p, JsonNode adapter) {
        if (!p.custom() || p.dir() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "ADAPTER_FIXED", "이 프로젝트는 연결 파일을 쓰지 않습니다");
        }
        String text = validated(adapter, "연결 파일이 형식에 맞지 않아 저장하지 않았습니다");
        if (emptySkeleton(adapter)) {
            // 이대로 두면 뼈대로 보여 점검에 쓰지 않는다. 저장하기 전에 알린다.
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ADAPTER", "연결 파일이 아직 내용 없는 뼈대와 같아 저장하지 않았습니다",
                    List.of("steps[].body 또는 inputSchema.properties: 요청 본문이나 입력 형식을 하나 이상 채우세요"));
        }
        try {
            Path file = p.dir().resolve("adapter.json");
            replace(file, text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ObjectNode meta = (ObjectNode) meta(p);
            meta.remove(List.of("skeletonSha", "adapterApproved", "adapterDraft"));
            replace(p.dir().resolve("project.json"), PRETTY.writeValueAsBytes(meta));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "연결 파일을 저장하지 못했습니다: " + e.getMessage());
        }
    }

    /** 사람이 AI 초안을 승인하거나 거절한다. 승인을 취소(pending)하면 다시 초안 상태가 된다. */
    public synchronized void decideAdapter(ProjectRegistry.Project p, String decision) {
        String source = (String) adapterState(p).get("source");
        if (!source.startsWith("ai-")) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_ADAPTER_DRAFT", "승인할 AI 초안이 없습니다");
        }
        if (!java.util.Set.of("adopted", "rejected", "pending").contains(decision)) {
            throw ApiException.badRequest("INVALID_REQUEST", "decision은 adopted, rejected, pending 중 하나");
        }
        try {
            ObjectNode meta = (ObjectNode) meta(p);
            ObjectNode d = (ObjectNode) meta.get("adapterDraft");
            d.remove("rejected");
            meta.remove("adapterApproved");
            if (decision.equals("adopted")) {
                meta.put("adapterApproved", d.path("sha").asString());
            } else if (decision.equals("rejected")) {
                d.put("rejected", true);
            }
            replace(p.dir().resolve("project.json"), PRETTY.writeValueAsBytes(meta));
        } catch (IOException | RuntimeException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "저장하지 못했습니다: " + e.getMessage());
        }
    }

    private static JsonNode meta(ProjectRegistry.Project p) {
        Path f = p.dir() == null ? null : p.dir().resolve("project.json");
        if (f == null || !Files.isRegularFile(f)) {
            return JSON.createObjectNode();
        }
        try {
            return JSON.readTree(f.toFile());
        } catch (RuntimeException e) {
            return JSON.createObjectNode();
        }
    }

    /** 초안 추가. 승인 전에는 판정에 쓰이지 않는다. 같은 id의 초안이 이미 있으면 거절된 것만 바꿀 수 있다. */
    public synchronized ObjectNode draft(ProjectRegistry.Project p, String requirement, JsonNode rule, JsonNode draftedBy) {
        return draft(p, requirement, rule, draftedBy, false);
    }

    /**
     * @param replace 사람이 화면에서 규칙을 고쳐 다시 넣는 경우. 같은 id의 규칙이 어떤 상태든 새 초안으로 바꾼다.
     *     승인했던 규칙도 초안으로 돌아가므로 다시 읽고 승인해야 판정에 쓰인다. 예전 내용과 결정은 history에 남긴다.
     *     AI(MCP)와 터미널의 초안 넣기는 이 값을 켜지 않는다. 사람이 승인한 규칙을 AI가 바꿔 끼울 수 없어야 한다.
     */
    public synchronized ObjectNode draft(ProjectRegistry.Project p, String requirement, JsonNode rule, JsonNode draftedBy, boolean replace) {
        if (!p.custom()) {
            throw new ApiException(HttpStatus.CONFLICT, "RULES_FIXED", "공지·예약 규칙은 판정 모듈에 고정되어 있습니다");
        }
        if (requirement == null || requirement.isBlank() || requirement.length() > 500) {
            throw ApiException.badRequest("INVALID_RULE", "requirement는 500자 이하 요구사항 문장입니다");
        }
        ParseResult<Rule> r = Rule.parse(rule);
        ParseResult<Adapter> a = adapter(p);
        List<String> errors = new ArrayList<>(r.errors());
        errors.addAll(a.errors());
        if (r.ok() && a.ok()) {
            errors.addAll(r.value().against(a.value()));
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RULE", "규칙 초안이 형식에 맞지 않습니다", errors);
        }
        ArrayNode rules = read(p);
        ArrayNode history = null;
        int at = -1;
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).path("id").asString().equals(r.value().id())) {
                if (!replace && !"rejected".equals(rules.get(i).path("decision").path("status").asString())) {
                    throw new ApiException(HttpStatus.CONFLICT, "RULE_EXISTS", "같은 id의 규칙이 이미 있습니다: " + r.value().id()
                            + ". 화면의 규칙 목록에서 그 규칙을 고치거나 지울 수 있습니다");
                }
                if (replace) {
                    history = past(rules.get(i), "replaced");
                    at = i;
                }
                rules.remove(i);
                break;
            }
        }
        if (rules.size() >= MAX_RULES) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_RULES", "규칙은 " + MAX_RULES + "개까지입니다");
        }
        // 고친 규칙은 목록의 같은 자리에 둔다
        ObjectNode n = at >= 0 ? rules.insertObject(at) : rules.addObject();
        n.put("id", r.value().id());
        n.put("requirement", requirement);
        n.put("readable", r.value().readable());
        n.set("rule", rule);
        n.set("draftedBy", draftedBy);
        n.put("createdAt", Instant.now().toString());
        n.set("decision", AnalysisStore.pending());
        if (history != null) {
            n.set("history", history);
        }
        write(p, rules);
        return n;
    }

    /** 저장소에 들어 있는 규칙 파일과, 그 가운데 아직 이 프로젝트에 없는 규칙. */
    public synchronized RepoRules repoRules(ProjectRegistry.Project p) {
        java.util.Set<String> have = new java.util.HashSet<>();
        read(p).forEach(r -> have.add(r.path("id").asString("")));
        return RepoRules.read(p.repo(), have);
    }

    /**
     * 저장소 규칙 파일의 새 규칙을 초안으로 넣는다. 이미 있는 id는 건드리지 않는다(사람이 승인하거나 거절한 결정을 저장소의 파일이 바꾸지 못한다).
     *
     * @return 형식이나 연결 파일과 맞지 않아 넣지 못한 것
     */
    public synchronized List<RepoRules.Refused> draftRepoRules(ProjectRegistry.Project p) {
        RepoRules file = repoRules(p);
        if (file.fresh().isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_REPO_RULES", file.problem() != null ? file.problem()
                    : "저장소의 " + CiExport.RULES + "에 새로 넣을 규칙이 없습니다");
        }
        String block = adapterBlock(p);
        ParseResult<Adapter> a = adapter(p);
        if (block != null || !a.ok()) {
            // 규칙이 가리키는 표와 단계는 연결 파일에 있다. 연결 파일이 없으면 맞는지 볼 수 없다
            throw new ApiException(HttpStatus.CONFLICT, "ADAPTER_NOT_READY", block != null ? block : "연결 파일을 먼저 마쳐야 규칙을 넣을 수 있습니다", a.errors());
        }
        List<RepoRules.Refused> refused = new ArrayList<>();
        ObjectNode by = JSON.createObjectNode().put("tool", "repo").putNull("model");
        for (JsonNode r : file.fresh()) {
            try {
                draft(p, r.path("requirement").isString() ? r.path("requirement").asString() : null, r.path("rule"), by);
            } catch (ApiException e) {
                refused.add(new RepoRules.Refused(RepoRules.id(r), e.details().isEmpty() ? e.getMessage() : String.join(" / ", e.details())));
            }
        }
        return refused;
    }

    /** GitHub 주소에 적혀 있던 하위 폴더(…/tree/main/complete). 없으면 null */
    public String importedFolder(ProjectRegistry.Project p) {
        return meta(p).path("projectDir").asString(null);
    }

    /** 지나간 일을 남길 수 있는 만큼. 넘으면 오래된 것부터 버린다 */
    private static final int MAX_HISTORY = 20;

    /**
     * 규칙 항목의 지난 기록에 지금 상태를 한 줄 더한 것. 결정을 취소하거나 고쳐 넣어도 누가 언제 무엇을 승인했었는지는 남는다.
     * 판정은 decision만 보므로 기록은 판정에 쓰이지 않는다.
     */
    private static ArrayNode past(JsonNode entry, String event) {
        ArrayNode history = JSON.createArrayNode();
        entry.path("history").forEach(history::add);
        ObjectNode h = history.addObject();
        h.put("event", event);
        h.put("at", Instant.now().toString());
        h.set("decision", entry.path("decision"));
        h.put("requirement", entry.path("requirement").asString(null));
        h.put("readable", entry.path("readable").asString(null));
        h.set("rule", entry.path("rule"));
        while (history.size() > MAX_HISTORY) {
            history.remove(0);
        }
        return history;
    }

    /**
     * 승인이나 거절을 취소해 초안으로 되돌린다. 잘못 승인한 규칙을 판정에서 빼는 길이다. 취소한 결정은 history에 남긴다.
     */
    public synchronized void reopen(ProjectRegistry.Project p, String ruleId) {
        ArrayNode rules = read(p);
        for (JsonNode r : rules) {
            if (r.path("id").asString().equals(ruleId)) {
                if ("pending".equals(r.path("decision").path("status").asString())) {
                    throw new ApiException(HttpStatus.CONFLICT, "NOT_DECIDED", "아직 결정하지 않은 초안입니다: " + ruleId);
                }
                ArrayNode history = past(r, "reopened");
                ((ObjectNode) r).set("decision", AnalysisStore.pending());
                ((ObjectNode) r).set("history", history);
                write(p, rules);
                return;
            }
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "RULE_NOT_FOUND", "규칙 없음: " + ruleId);
    }

    /**
     * 규칙을 목록에서 지운다. 어떤 상태든 지울 수 있다. 지운 규칙은 판정에 쓰이지 않고, 내용과 결정 기록은
     * 프로젝트 폴더의 rules-removed.json에 남긴다(판정도 화면도 읽지 않는 기록용 파일).
     */
    public synchronized void remove(ProjectRegistry.Project p, String ruleId) {
        ArrayNode rules = read(p);
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).path("id").asString().equals(ruleId)) {
                ObjectNode gone = (ObjectNode) rules.remove(i);
                gone.put("removedAt", Instant.now().toString());
                try {
                    Path file = p.dir().resolve("rules-removed.json");
                    ArrayNode removed = JSON.createArrayNode();
                    if (Files.isRegularFile(file)) {
                        try {
                            JSON.readTree(file.toFile()).forEach(removed::add);
                        } catch (RuntimeException e) {
                            // 기록 파일이 깨졌으면 새로 쓴다. 지우기 자체는 막지 않는다
                        }
                    }
                    removed.add(gone);
                    while (removed.size() > MAX_RULES) {
                        removed.remove(0);
                    }
                    replace(file, PRETTY.writeValueAsBytes(removed));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
                write(p, rules);
                return;
            }
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "RULE_NOT_FOUND", "규칙 없음: " + ruleId);
    }

    public synchronized void decide(ProjectRegistry.Project p, String ruleId, Decision d) {
        ArrayNode rules = read(p);
        for (JsonNode r : rules) {
            if (r.path("id").asString().equals(ruleId)) {
                if (!"pending".equals(r.path("decision").path("status").asString())) {
                    throw new ApiException(HttpStatus.CONFLICT, "ALREADY_DECIDED", "이미 결정한 규칙입니다: " + ruleId
                            + ". 바꾸려면 화면의 규칙 목록에서 결정을 취소하거나, 고쳐서 다시 넣거나, 지웁니다");
                }
                ((ObjectNode) r).set("decision", d.toJson());
                write(p, rules);
                return;
            }
        }
        throw new ApiException(HttpStatus.NOT_FOUND, "RULE_NOT_FOUND", "규칙 없음: " + ruleId);
    }

    private static ArrayNode read(ProjectRegistry.Project p) {
        Path f = p.dir() == null ? null : p.dir().resolve("rules.json");
        if (f == null || !Files.isRegularFile(f)) {
            return JSON.createArrayNode();
        }
        return (ArrayNode) JSON.readTree(f.toFile());
    }

    private static void write(ProjectRegistry.Project p, ArrayNode rules) {
        try {
            replace(p.dir().resolve("rules.json"), PRETTY.writeValueAsBytes(rules));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * 파일을 통째로 바꾼다. 옆에 다 쓴 뒤 이름을 바꾸므로, 그 사이에 읽는 쪽은 예전 것이나 새것 가운데 하나를 온전히 본다.
     * 제자리에 쓰면 쓰는 도중에 읽은 쪽이 반쯤 쓰인 파일을 보게 된다. 등록부는 읽지 못한 project.json을 없는 프로젝트로
     * 다루므로, 자동 준비가 초안을 저장하는 순간 화면이 상태를 물으면 "등록되지 않은 프로젝트"가 나왔다.
     * 윈도우에서는 누가 그 파일을 읽고 있으면 이름 바꾸기가 잠깐 거절될 수 있어 몇 번 다시 해 본다.
     */
    static void replace(Path file, byte[] content) throws IOException {
        Path tmp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
        try {
            Files.write(tmp, content);
            IOException last = null;
            for (int i = 0; i < 20; i++) {
                try {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                    return;
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    throw e;
                } catch (IOException e) {
                    last = e;
                    try {
                        Thread.sleep(25);
                    } catch (InterruptedException x) {
                        Thread.currentThread().interrupt();
                        throw e;
                    }
                }
            }
            throw last;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    // ---------------------------------------------------------------- 등록 상태

    /** 실행할 준비가 됐는지. 저장소를 읽기만 한다. */
    public List<Map<String, Object>> checks(ProjectRegistry.Project p, List<String> branches) {
        List<Map<String, Object>> out = new ArrayList<>();
        add(out, "repo", !branches.isEmpty(), branches.isEmpty()
                ? "등록한 경로에서 저장소를 열 수 없거나 로컬 브랜치가 없습니다. server/bin/mergeguard doctor " + p.id()
                        + "로 경로를 확인하세요. 저장소를 만들면 서버를 다시 켜지 않아도 보이고, 경로가 바뀌었으면 register를 다시 실행하세요"
                : "로컬 브랜치 " + branches.size() + "개");
        // 연결 파일에 projectDir이 있으면 빌드 파일을 그 하위 폴더에서 찾는다. 실행기가 빌드하는 곳과 같은 폴더다.
        Adapter known = p.custom() ? adapter(p).value() : null;
        String sub = known == null ? null : known.projectDir();
        Path root = sub == null ? p.repo() : p.repo().resolve(sub);
        String where = sub == null ? "" : sub + " 폴더에 ";
        boolean gradlew = Files.isRegularFile(root.resolve("gradlew"));
        // Maven은 직접 등록한 프로젝트만 빌드한다. 공지·예약 예제는 고정된 Gradle 실행 규격을 쓴다.
        boolean maven = p.custom() && Files.isRegularFile(root.resolve("pom.xml"));
        List<String> nested = sub == null && p.custom() && !gradlew && !maven ? RepoImporter.projectFolders(p.repo()) : List.of();
        add(out, "gradle", gradlew || maven, gradlew ? where + "Gradle Wrapper 있음"
                : maven ? where + (Files.isRegularFile(root.resolve("mvnw")) ? "Maven Wrapper 있음" : "Maven 프로젝트(pom.xml). 이 PC의 mvn으로 빌드합니다")
                : sub != null ? "연결 파일의 projectDir(" + sub + ") 폴더에 gradlew도 pom.xml도 없습니다. 지금 꺼내 둔 브랜치에 그 폴더가 있는지, 폴더 이름이 맞는지 확인하세요"
                : !nested.isEmpty() ? "저장소 최상위에 gradlew도 pom.xml도 없습니다. 하위 폴더 " + String.join(", ", nested)
                        + " 에 빌드 파일이 있습니다. 연결 파일 양식의 \"점검할 폴더\"에서 고르거나 연결 파일에 \"projectDir\": \"" + nested.get(0) + "\" 처럼 적으면 그 폴더에서 빌드합니다"
                : "저장소 최상위에 gradlew도 pom.xml도 없습니다. Gradle Wrapper(gradle wrapper로 만들 수 있음)나 Maven을 쓰는 Spring Boot 프로젝트를 실행합니다");
        if (p.custom()) {
            ParseResult<Adapter> a = adapter(p);
            Path adapterFile = p.dir() == null ? null : p.dir().resolve("adapter.json");
            String blocked = adapterBlock(p);
            if (blocked != null && !"skeleton".equals(adapterState(p).get("source"))) {
                add(out, "adapter", false, blocked);
            } else if (blocked != null) {
                // 자동으로 만든 뼈대는 형식은 맞지만 요청 본문과 입력이 비어 있어 그대로는 점검이 뜻이 없다.
                add(out, "adapter", false, "작성 필요: 내용 없는 뼈대입니다. 요청 본문과 입력 형식, 예시 입력을 채워야 점검할 수 있습니다: " + adapterFile
                        + " (AI 없이는 프로젝트 화면의 \"화면에서 직접 쓰기\"에서 채웁니다. 항목의 뜻은 docs/QUICKSTART.md의 표에 있습니다. Claude Code를 쓴다면 저장소 폴더에서 /mergeguard:setup에 맡겨도 됩니다)");
            } else if (adapterFile != null && !Files.isRegularFile(adapterFile)) {
                add(out, "adapter", false, "연결 파일이 없습니다. 프로젝트 화면의 \"화면에서 직접 쓰기\"에서 저장소에서 찾은 주소를 골라 채우세요"
                        + " (Claude Code를 쓴다면 저장소 폴더에서 /mergeguard:setup에 맡겨도 됩니다. 직접 쓴 파일은 여기에 둡니다: " + adapterFile + ")");
            } else {
                add(out, "adapter", a.ok(), a.ok() ? "연결 파일 정상, 요청 단계 " + a.value().steps().size() + "개"
                        + (a.value().fileFeatures() ? ", 저장소 코드 변경 없이 연결" : ", 앱의 연결 코드 사용")
                        : String.join(" / ", a.errors()));
            }
            if (a.ok() && a.value().fileFeatures() && !a.value().features().isEmpty() && !branches.isEmpty()) {
                List<String> missing = a.value().features().stream()
                        .filter(f -> !everTracked(p.repo(), f.whenFile())).map(f -> f.name() + " → " + f.whenFile()).toList();
                // whenText는 어느 브랜치 끝의 그 파일에든 한 번은 나와야 한다(오타면 어느 버전에서도 기능이 켜지지 않는다).
                List<String> noText = a.value().features().stream()
                        .filter(f -> f.whenText() != null && everTracked(p.repo(), f.whenFile())
                                && branches.stream().noneMatch(b -> fileContains(p.repo(), b, f.whenFile(), f.whenText())))
                        .map(f -> f.name() + " → \"" + f.whenText() + "\"").toList();
                add(out, "features", missing.isEmpty() && noText.isEmpty(), !missing.isEmpty()
                        ? "어느 브랜치에도 없는 파일을 가리키는 기능이 있습니다(경로 오타 확인): " + String.join(", ", missing)
                        : !noText.isEmpty() ? "어느 브랜치의 파일에도 나오지 않는 글자를 찾는 기능이 있습니다(whenText 오타 확인): " + String.join(", ", noText)
                        : "기능 " + a.value().features().size() + "개를 소스 파일로 구분");
            }
            if (a.ok() && !a.value().services().isEmpty()) {
                // 함께 띄울 컨테이너(DB 등). MergeGuard는 이미지를 내려받지 않으므로 이 PC에 있어야 한다.
                List<String> absent = a.value().services().stream().map(Adapter.Service::image)
                        .filter(i -> !imagePresent.test(i)).toList();
                add(out, "services", absent.isEmpty(), absent.isEmpty()
                        ? "함께 띄울 서비스 " + a.value().services().size() + "개의 이미지가 이 PC에 있음"
                        : "이 PC에 없는 이미지: " + String.join(", ", absent)
                                + ". Docker를 켜고 터미널에서 docker pull <이미지>를 직접 실행하세요(MergeGuard는 내려받지 않습니다)");
            }
            if (a.ok() && a.value().exampleInput() != null) {
                List<String> e = check(a.value(), a.value().exampleInput()).errors();
                boolean skeleton = "skeleton".equals(adapterState(p).get("source"));
                add(out, "exampleInput", e.isEmpty() && !skeleton, skeleton ? "작성 필요: 뼈대의 예시 입력은 자리만 잡아 둔 것입니다. 실제 입력 한 건을 합성 값으로 적으세요"
                        : e.isEmpty() ? "예시 입력 정상" : String.join(" / ", e));
            }
            int n = JSON.readTree(approved(p)).size();
            add(out, "rules", n > 0, n > 0 ? "승인된 규칙 " + n + "개"
                    : "승인된 규칙이 없습니다. AI 없이는 프로젝트 화면의 \"양식으로 규칙 쓰기\"나 터미널의 'mergeguard draft-rule'로 초안을 넣고(Claude Code에서는 /mergeguard:rules) 화면이나 터미널에서 승인하세요");
        }
        return out;
    }

    /**
     * 내용이 빈 뼈대인지: 입력 형식에 정의한 값이 하나도 없고, 본문을 보내는 요청의 본문이 모두 비어 있다.
     * mergeguard init이 저장소에 만든 뼈대는 표시가 따로 없으므로 내용으로 알아본다. 고쳐서 본문이나 입력 형식을 채우면 풀린다.
     */
    static boolean emptySkeleton(Path adapterFile) {
        try {
            return emptySkeleton(JSON.readTree(adapterFile.toFile()));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** 요청 본문도 입력 형식도 없는, 자동 뼈대와 다를 바 없는 내용인가 */
    static boolean emptySkeleton(JsonNode a) {
        try {
            JsonNode props = a.path("inputSchema").path("properties");
            if (props.isObject() && !props.isEmpty()) {
                return false;
            }
            for (JsonNode s : a.path("steps")) {
                if (s.has("body") && !(s.get("body").isObject() && s.get("body").isEmpty())) {
                    return false;
                }
            }
            return a.path("steps").isArray() && a.path("observe").isArray();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** GitHub에서 받을 때 만든 뼈대를 아직 고치지 않았는지. */
    static boolean skeletonUntouched(ProjectRegistry.Project p) {
        if (p.dir() == null) {
            return false;
        }
        try {
            Path adapter = p.dir().resolve("adapter.json");
            Path meta = p.dir().resolve("project.json");
            if (!Files.isRegularFile(adapter) || !Files.isRegularFile(meta)) {
                return false;
            }
            JsonNode sha = JSON.readTree(meta.toFile()).path("skeletonSha");
            return sha.isString() && sha.asString().equals(RepoImporter.sha(adapter));
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** 이미지가 이 PC의 Docker에 있는지. 테스트에서 바꿔 끼운다. */
    java.util.function.Predicate<String> imagePresent = CustomProjects::dockerHasImage;

    private static boolean dockerHasImage(String image) {
        try {
            Process proc = new ProcessBuilder("docker", "image", "inspect", "--format", "{{.Id}}", image)
                    .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!proc.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) {
                proc.destroyForcibly();
                return false;
            }
            return proc.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** 어느 브랜치의 이력에든 이 경로의 파일이 있었는지. 저장소를 읽기만 한다. */
    /** 그 브랜치 끝의 파일에 글자가 있는지. Git을 못 부르면 있다고 본다(이 점검은 판단하지 않는다). */
    private static boolean fileContains(Path repo, String branch, String file, String text) {
        try {
            Process proc = new ProcessBuilder("git", "-C", repo.toString(), "show", "refs/heads/" + branch + ":" + file)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            String out = new String(proc.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            return proc.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) && out.contains(text);
        } catch (IOException e) {
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return true;
        }
    }

    private static boolean everTracked(Path repo, String file) {
        try {
            Process proc = new ProcessBuilder("git", "-C", repo.toString(), "log", "--branches", "-1", "--format=%H", "--", file)
                    .redirectErrorStream(true).start();
            String out = new String(proc.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            return proc.waitFor(10, java.util.concurrent.TimeUnit.SECONDS) && proc.exitValue() == 0 && !out.isBlank();
        } catch (IOException e) {
            return true; // Git을 못 부르면 이 점검은 판단하지 않는다(저장소 점검이 따로 알린다).
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return true;
        }
    }

    private static void add(List<Map<String, Object>> out, String name, boolean ok, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("ok", ok);
        m.put("message", message);
        out.add(m);
    }

    public Map<String, Object> detail(ProjectRegistry.Project p, List<String> branches, ProjectRegistry.Pair suggested) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id());
        m.put("domain", p.domain());
        m.put("title", p.title());
        m.put("branches", branches);
        m.put("available", !branches.isEmpty());
        m.put("suggested", suggested);
        Adapter a = p.custom() ? adapter(p).value() : null;
        m.put("inputSchema", a == null ? null : a.inputSchema());
        m.put("exampleInput", a == null ? null : a.exampleInput());
        m.put("steps", a == null ? null : a.steps().stream().map(s -> s.name() + ": " + s.method() + " " + s.path()
                + (s.feature() == null ? "" : " (" + s.feature() + " 기능이 켜진 버전만)")).toList());
        m.put("observe", a == null ? null : a.observe().stream().map(o -> o.name() + ": GET " + o.path()).toList());
        m.put("features", a == null ? null : a.features().stream().map(f -> f.name() + ": " + f.whenFile()
                + (f.whenText() == null ? "" : " 안의 \"" + f.whenText() + "\"")).toList());
        if (p.custom()) {
            m.put("adapterState", adapterState(p));
            m.put("repoRules", repoRules(p).view());
        }
        m.put("checks", checks(p, branches));
        return m;
    }
}
