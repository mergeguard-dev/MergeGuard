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
            return new ParseResult<>(null, List.of("연결 파일 adapter.json이 없습니다. server/bin/mergeguard register로 다시 등록하세요"));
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
        for (Error e : SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12)
                .getSchema(a.inputSchema()).validate(c.value().values())) {
            errors.add("values" + e);
        }
        if (errors.isEmpty()) {
            errors.addAll(a.calls(c.value().values()).errors());
            errors.addAll(a.resetBody(c.value().values()).errors());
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

    private static String approvedJson(ArrayNode rules) {
        ArrayNode out = JSON.createArrayNode();
        rules.forEach(r -> {
            if ("adopted".equals(r.path("decision").path("status").asString())) {
                out.add(r.get("rule"));
            }
        });
        return JSON.writeValueAsString(out);
    }

    /** 초안 추가. 승인 전에는 판정에 쓰이지 않는다. 같은 id의 초안이 이미 있으면 거절된 것만 바꿀 수 있다. */
    public synchronized ObjectNode draft(ProjectRegistry.Project p, String requirement, JsonNode rule, JsonNode draftedBy) {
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
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).path("id").asString().equals(r.value().id())) {
                if (!"rejected".equals(rules.get(i).path("decision").path("status").asString())) {
                    throw new ApiException(HttpStatus.CONFLICT, "RULE_EXISTS", "같은 id의 규칙이 이미 있습니다: " + r.value().id());
                }
                rules.remove(i);
                break;
            }
        }
        if (rules.size() >= MAX_RULES) {
            throw new ApiException(HttpStatus.CONFLICT, "TOO_MANY_RULES", "규칙은 " + MAX_RULES + "개까지입니다");
        }
        ObjectNode n = rules.addObject();
        n.put("id", r.value().id());
        n.put("requirement", requirement);
        n.put("readable", r.value().readable());
        n.set("rule", rule);
        n.set("draftedBy", draftedBy);
        n.put("createdAt", Instant.now().toString());
        n.set("decision", AnalysisStore.pending());
        write(p, rules);
        return n;
    }

    public synchronized void decide(ProjectRegistry.Project p, String ruleId, Decision d) {
        ArrayNode rules = read(p);
        for (JsonNode r : rules) {
            if (r.path("id").asString().equals(ruleId)) {
                if (!"pending".equals(r.path("decision").path("status").asString())) {
                    throw new ApiException(HttpStatus.CONFLICT, "ALREADY_DECIDED", "이미 결정한 규칙입니다: " + ruleId);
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
            Path tmp = p.dir().resolve("rules.json.tmp");
            PRETTY.writeValue(tmp.toFile(), rules);
            Files.move(tmp, p.dir().resolve("rules.json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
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
        boolean gradlew = Files.isRegularFile(p.repo().resolve("gradlew"));
        // Maven은 직접 등록한 프로젝트만 빌드한다. 공지·예약 예제는 고정된 Gradle 실행 규격을 쓴다.
        boolean maven = p.custom() && Files.isRegularFile(p.repo().resolve("pom.xml"));
        add(out, "gradle", gradlew || maven, gradlew ? "Gradle Wrapper 있음"
                : maven ? (Files.isRegularFile(p.repo().resolve("mvnw")) ? "Maven Wrapper 있음" : "Maven 프로젝트(pom.xml). 이 PC의 mvn으로 빌드합니다")
                : "저장소 최상위에 gradlew도 pom.xml도 없습니다. Gradle Wrapper(gradle wrapper로 만들 수 있음)나 Maven을 쓰는 Spring Boot 프로젝트를 실행합니다");
        if (p.custom()) {
            ParseResult<Adapter> a = adapter(p);
            Path adapterFile = p.dir() == null ? null : p.dir().resolve("adapter.json");
            if (skeletonUntouched(p)) {
                // 자동으로 만든 뼈대는 형식은 맞지만 요청 본문과 입력이 비어 있어 그대로는 점검이 뜻이 없다.
                add(out, "adapter", false, "자동으로 만든 뼈대 그대로입니다. 요청 본문과 예시 입력을 채워야 점검할 수 있습니다: " + adapterFile
                        + " (저장소 폴더에서 Claude Code의 /mergeguard:setup을 쓰거나 docs/QUICKSTART.md의 표를 보고 직접 고칩니다)");
            } else if (p.origin() != null && adapterFile != null && !Files.isRegularFile(adapterFile)) {
                add(out, "adapter", false, "연결 파일이 없습니다. 저장소에서 JSON API 주소를 찾지 못해 뼈대를 만들지 못했습니다. 직접 써서 여기에 두세요: "
                        + adapterFile + " (형식은 docs/QUICKSTART.md)");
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
                add(out, "exampleInput", e.isEmpty(), e.isEmpty() ? "예시 입력 정상" : String.join(" / ", e));
            }
            int n = JSON.readTree(approved(p)).size();
            add(out, "rules", n > 0, n > 0 ? "승인된 규칙 " + n + "개"
                    : "승인된 규칙이 없습니다. Claude Code에서 /mergeguard:rules로, 또는 직접 쓴 규칙을 'mergeguard draft-rule'로 초안을 넣고 화면이나 터미널에서 승인하세요");
        }
        return out;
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
        m.put("checks", checks(p, branches));
        return m;
    }
}
