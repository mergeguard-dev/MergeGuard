package mergeguard.server;

import java.io.Console;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import mergeguard.custom.Adapter;
import mergeguard.verdict.ParseResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 터미널 명령(server/bin/mergeguard). 저장소 경로는 HTTP가 아니라 여기서만 받는다.
 * 승인 명령은 사람이 앉아 있는 터미널에서만 된다. 파이프나 AI 도구의 셸에는 콘솔이 없어 거절된다.
 */
final class Cli {
    static final Set<String> COMMANDS = Set.of("list", "init", "register", "doctor", "try", "check", "draft-rule", "export", "approve", "reject", "approve-rule", "reject-rule");
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

    private final Path projectsDir;
    private final Path cwd;
    private final String server;
    private final PrintStream out;

    Cli(Path projectsDir, Path cwd, String server, PrintStream out) {
        this.projectsDir = projectsDir;
        this.cwd = cwd;
        this.server = server;
        this.out = out;
    }

    static int main(String[] args) {
        String cwd = System.getenv("MERGEGUARD_CWD");
        String url = System.getenv("MERGEGUARD_URL");
        return new Cli(Path.of("projects").toAbsolutePath(), Path.of(cwd == null ? "." : cwd).toAbsolutePath(),
                url == null ? "http://127.0.0.1:8080" : url,
                new PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true, java.nio.charset.StandardCharsets.UTF_8))
                .run(args, System.console());
    }

    int run(String[] args, Console console) {
        try {
            return switch (args[0]) {
                case "list" -> list();
                case "init" -> init(args);
                case "register" -> register(args);
                case "doctor" -> doctor(args.length > 1 ? args[1] : null);
                case "try" -> tryConnection(args, console);
                case "check" -> {
                    try {
                        yield check(args);
                    } catch (IOException | ApiException e) {
                        // 종료 코드 1은 "규칙 위반"이라는 뜻이므로, 점검을 시작하지 못한 경우는 3으로 구분한다.
                        out.println("오류: " + e.getMessage());
                        if (e instanceof ApiException a) {
                            a.details().forEach(d -> out.println("  - " + d));
                            Guides.print(out, a.code(), server);
                        }
                        yield 3;
                    } finally {
                        cancelOnStop(null);
                    }
                }
                case "draft-rule" -> draftRule(args);
                case "export" -> CiExport.cli(projectsDir, cwd, args, out);
                default -> decide(args, console);
            };
        } catch (ApiException e) {
            out.println("오류: " + e.getMessage());
            e.details().forEach(d -> out.println("  - " + d));
            Guides.print(out, e.code(), server);
            return 1;
        } catch (IOException e) {
            out.println("오류: " + e.getMessage());
            return 1;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return 1;
        }
    }

    private int register(String[] args) throws IOException {
        List<String> pos = new ArrayList<>();
        Map<String, String> opt = new LinkedHashMap<>();
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("--example")) {
                opt.put("example", "true"); // 써 보기용 예제로 표시한다. 화면의 "예제" 쪽에만 나온다
            } else if (args[i].startsWith("--") && i + 1 < args.length && Set.of("--title", "--domain", "--adapter").contains(args[i])) {
                opt.put(args[i].substring(2), args[++i]);
            } else {
                pos.add(args[i]);
            }
        }
        if (pos.size() > 2 || pos.stream().anyMatch(x -> x.startsWith("--"))) {
            out.println("사용법: mergeguard register [id] [저장소 폴더] [--title 이름] [--adapter adapter.json] [--domain custom|notice|booking]");
            out.println("  id와 폴더를 빼면 지금 폴더를 그 폴더 이름으로 등록합니다");
            return 64;
        }
        // 인자 하나는 폴더가 있으면 폴더, 없으면 id로 읽는다. 빠진 쪽은 지금 폴더와 그 이름으로 채운다.
        if (pos.size() == 1 && Files.isDirectory(cwd.resolve(pos.get(0)))) {
            pos.add(0, defaultId(cwd.resolve(pos.get(0)).normalize()));
        } else if (pos.size() == 1) {
            pos.add(".");
        } else if (pos.isEmpty()) {
            pos.add(defaultId(cwd));
            pos.add(".");
        }
        String id = pos.get(0);
        String domain = opt.getOrDefault("domain", "custom");
        List<String> errors = new ArrayList<>();
        if (!ProjectRegistry.ID.matcher(id).matches()) {
            errors.add("id는 소문자로 시작하는 영문·숫자·하이픈 2~40자: " + id);
        }
        if (!ProjectRegistry.DOMAINS.contains(domain)) {
            errors.add("--domain은 custom, notice, booking 중 하나: " + domain);
        }
        if (pos.get(1).contains("://") || pos.get(1).startsWith("git@")) {
            errors.add("원격 주소는 등록할 수 없습니다. 이 PC에 복제한 폴더를 적으세요");
        }
        Path repo = errors.isEmpty() ? cwd.resolve(pos.get(1)).normalize() : null;
        if (repo != null && !Files.exists(repo.resolve(".git"))) {
            errors.add("Git 저장소 최상위 폴더가 아닙니다: " + repo);
        }
        Path adapter = null;
        if (errors.isEmpty() && domain.equals("custom")) {
            adapter = opt.containsKey("adapter") ? cwd.resolve(opt.get("adapter")).normalize() : repo.resolve("mergeguard/adapter.json");
            Path kept = projectsDir.resolve(id).resolve("adapter.json");
            if (!opt.containsKey("adapter") && !Files.isRegularFile(adapter) && Files.isRegularFile(kept)) {
                adapter = kept; // 저장소에 파일을 두지 않고 --adapter로 등록했던 프로젝트는 등록해 둔 사본을 그대로 쓴다
            }
            if (!Files.isRegularFile(adapter) && !opt.containsKey("adapter")) {
                adapter = null; // 연결 파일 없이 등록한다. 화면의 양식에서 채운다
            } else if (!Files.isRegularFile(adapter)) {
                errors.add("연결 파일이 없습니다: " + adapter);
            } else {
                ParseResult<Adapter> a = Adapter.parse(Files.readString(adapter));
                a.errors().forEach(e -> errors.add("adapter.json " + e));
                if (a.ok() && a.value().exampleInput() != null) {
                    CustomProjects.check(a.value(), a.value().exampleInput()).errors().forEach(e -> errors.add("exampleInput " + e));
                }
            }
        }
        if (!errors.isEmpty()) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "REGISTER", "등록하지 않았습니다", errors);
        }
        Path dir = Files.createDirectories(projectsDir.resolve(id));
        Path file = dir.resolve("project.json");
        String before = Files.exists(file) ? JSON.readTree(file.toFile()).path("repo").asString() : repo.toString();
        if (!before.equals(repo.toString())) {
            // 폴더를 옮겼거나 다른 PC에서 가져온 등록이면 예전 경로에 저장소가 없다. 그때만 새 경로로 바꾼다.
            if (Files.exists(Path.of(before).resolve(".git"))) {
                throw new ApiException(org.springframework.http.HttpStatus.CONFLICT, "REGISTER", "같은 id가 다른 저장소로 등록되어 있습니다: "
                        + before + " (다른 id를 쓰거나 " + dir + " 폴더를 지운 뒤 다시 등록하세요)");
            }
            out.println("예전에 등록한 경로에 저장소가 없어 새 경로로 바꿉니다: " + before);
        }
        if (adapter != null && !adapter.equals(dir.resolve("adapter.json"))) {
            Files.copy(adapter, dir.resolve("adapter.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            // 점검에 쓰이는 파일은 이 사본 하나다. 어느 쪽을 고쳐야 하는지 헷갈리지 않게 알린다
            out.println("연결 파일을 복사했습니다: " + adapter + " → " + dir.resolve("adapter.json")
                    + " (점검은 이 사본으로 합니다. 앞으로는 화면이나 이 사본을 고치고, 저장소의 파일을 고쳤다면 register를 다시 하세요)");
        }
        JsonNode old = Files.exists(file) ? JSON.readTree(file.toFile()) : JSON.createObjectNode();
        String title = opt.containsKey("title") ? opt.get("title") : old.path("title").asString(id);
        ObjectNode n = JSON.createObjectNode().put("id", id).put("domain", domain).put("title", title).put("repo", repo.toString());
        // 다시 등록해도 예제 표시와 받아 온 주소, 뼈대 표시는 지우지 않는다.
        if (opt.containsKey("example") || old.path("example").asBoolean(false)) {
            n.put("example", true);
        }
        for (String keep : List.of("origin", "skeletonSha", "projectDir", "adapterDraft", "adapterApproved")) {
            if (old.has(keep)) {
                n.set(keep, old.get(keep)); // AI 초안 표시를 지우면 승인 전의 초안이 사람이 쓴 파일로 보인다
            }
        }
        JSON.writeValue(file.toFile(), n);
        out.println("등록했습니다: " + id + " → " + repo);
        // 등록은 끝났다. 남은 준비(규칙 승인 등)는 안내만 하고 종료 코드에는 넣지 않는다. 점검 결과가 필요하면 doctor를 쓴다.
        if (doctor(id) != 0) {
            out.println("등록은 됐습니다. 위의 '필요' 항목을 마치면 실행할 수 있습니다.");
        }
        if (domain.equals("custom")) {
            nextSteps(new ProjectRegistry(List.of(), projectsDir).find(id).orElseThrow(), adapter == null);
        }
        if (domain.equals("custom") && adapter != null) {
            out.println("연결이 실제로 되는지는 'mergeguard try " + id + " <브랜치>'로 먼저 볼 수 있습니다(브랜치 하나만 띄워 봅니다).");
        }
        return 0;
    }

    /** 등록한 뒤 화면에서 이어 할 일: 연결 파일 채우기, 저장소에 있는 규칙 파일 넣기 */
    private void nextSteps(ProjectRegistry.Project p, boolean noAdapter) {
        String screen = server + "/#/projects/" + p.id();
        if (noAdapter) {
            out.println("연결 파일은 화면에서 채우세요: " + screen + " (서버가 꺼져 있으면 'mergeguard start'로 켭니다."
                    + " 터미널에서 뼈대부터 만들려면 'mergeguard init', Claude Code가 있으면 /mergeguard:setup)");
        }
        RepoRules rules = new CustomProjects().repoRules(p);
        if (!rules.fresh().isEmpty()) {
            out.println("저장소에 규칙 파일이 있습니다: " + CiExport.RULES + " (새 규칙 " + rules.fresh().size() + "개). "
                    + (noAdapter ? "연결 파일을 마친 뒤 " : "") + "화면에서 초안으로 넣고 승인할 수 있습니다: " + screen);
        } else if (rules.problem() != null) {
            out.println(rules.problem());
        }
    }

    /** 등록한 프로젝트를 한 줄씩 보여 준다. 예제는 서버가 켜질 때 따로 준비하므로 여기에 없다. */
    private int list() {
        List<ProjectRegistry.Project> all = new ProjectRegistry(List.of(), projectsDir).all();
        if (all.isEmpty()) {
            out.println("등록한 프로젝트가 없습니다. 저장소 폴더에서 'mergeguard register'로 등록하거나, 화면에서 GitHub 주소로 불러오세요");
            return 0;
        }
        for (ProjectRegistry.Project p : all) {
            out.println(String.format("%-24s %s   %s", p.id(), p.title(), p.repo()));
        }
        out.println("지우려면 " + projectsDir + " 아래의 그 id 폴더를 지웁니다(저장소는 건드리지 않습니다)");
        return 0;
    }

    /** 폴더 이름에서 만든 프로젝트 id. 규칙에 맞지 않는 글자는 하이픈으로 바꾼다. */
    static String defaultId(Path folder) {
        String name = folder.toAbsolutePath().normalize().getFileName() == null ? ""
                : folder.toAbsolutePath().normalize().getFileName().toString();
        String id = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^[^a-z]+|-+$", "");
        return id.length() > 40 ? id.substring(0, 40).replaceAll("-+$", "") : id;
    }

    /** 연결 시험: 브랜치 하나만 빌드해 띄우고 연결 파일의 요청과 관측이 되는지 본다. 서버가 꺼져 있어도 된다. */
    static final String WEAK_NOTICE = "약한 격리: 점검하는 앱을 컨테이너 대신 이 PC의 프로세스로 띄웁니다. 네트워크, 이 PC의 파일, 자원 사용에 제한이 없습니다. 믿을 수 있는 저장소에만 쓰세요.";

    /**
     * Docker가 꺼져 있을 때 약한 격리로 띄워도 되는지 본다. 확인이 기억돼 있으면 알리고 진행하고,
     * 없으면 터미널에서 한 번 묻는다. 물을 터미널이 없으면(스크립트, CI) 띄우지 않는다.
     *
     * @param ask 터미널에 묻고 답을 받는 함수. 터미널이 아니면 null
     * @return 0이면 진행, 아니면 그 종료 코드로 멈춘다
     */
    static int weakGate(WeakIsolation weak, java.util.function.UnaryOperator<String> ask, PrintStream out) {
        if (weak.confirmed()) {
            out.println("Docker가 꺼져 있습니다. " + WEAK_NOTICE);
            return 0;
        }
        if (ask == null) {
            out.println("오류: Docker가 꺼져 있고 약한 격리로 띄워도 되는지 확인받지 않아 시험하지 않았습니다.");
            out.println("Docker를 켜거나, 터미널에서 직접 이 명령을 실행해 확인하세요. MergeGuard 화면 위의 알림에서 확인해도 됩니다.");
            return 3;
        }
        out.println("Docker가 꺼져 있습니다. " + WEAK_NOTICE);
        String answer = ask.apply("약한 격리로 띄울까요? 답은 이 PC에 기억합니다. 진행하려면 yes 입력: ");
        if (answer == null || !answer.trim().equalsIgnoreCase("yes")) {
            out.println("띄우지 않았습니다. Docker를 켠 뒤 다시 실행하세요.");
            return 3;
        }
        weak.confirm("terminal");
        return 0;
    }

    private int tryConnection(String[] args, Console console) throws IOException, InterruptedException {
        if (args.length < 2) {
            out.println("사용법: mergeguard try <프로젝트 ID> [브랜치 ...]   (브랜치를 빼면 저장소가 지금 가리키는 커밋)");
            return 64;
        }
        ProjectRegistry reg = new ProjectRegistry(List.of(), projectsDir);
        ProjectRegistry.Project p = reg.find(args[1]).orElse(null);
        if (p == null || !p.custom()) {
            out.println(p == null ? "등록되지 않은 프로젝트: " + args[1] : "연결 시험은 직접 등록한 프로젝트에만 씁니다: " + args[1]);
            return 1;
        }
        ParseResult<Adapter> a = new CustomProjects().adapter(p);
        if (!a.ok() || a.value().exampleInput() == null) {
            out.println("오류: 연결 시험에는 연결 파일과 그 안의 exampleInput이 필요합니다");
            a.errors().forEach(e -> out.println("  - " + e));
            return 1;
        }
        List<String> errors = CustomProjects.check(a.value(), a.value().exampleInput()).errors();
        if (!errors.isEmpty()) {
            out.println("오류: exampleInput이 inputSchema나 요청 단계와 맞지 않습니다");
            errors.forEach(e -> out.println("  - " + e));
            return 1;
        }
        Path runner = Install.runner(Install.app(), projectsDir.getParent());
        if (!Files.isExecutable(runner)) {
            out.println(Install.app() != null ? "오류: 설치본에 실행기가 없습니다. 다시 설치하세요: " + runner
                    : "오류: 실행기가 없습니다. 'mergeguard start'를 한 번 실행하면 만들어집니다: " + runner);
            return 1;
        }
        List<String> branches = args.length > 2 ? List.of(args).subList(2, args.length) : List.of("HEAD");
        for (String b : branches) {
            if (!b.equals("HEAD") && !ProjectRegistry.BRANCH.matcher(b).matches()) {
                out.println("오류: 브랜치 이름이 아닙니다: " + b);
                return 64;
            }
        }
        boolean docker = false;
        try {
            docker = new ProcessBuilder("docker", "info").redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).start().waitFor() == 0;
        } catch (IOException e) {
            // Docker가 없으면 아래에서 프로세스 격리로 돌린다.
        }
        if (!docker) {
            WeakIsolation weak = new WeakIsolation("confirm", projectsDir.resolveSibling("data"));
            int refused = weakGate(weak, console == null ? null : q -> console.readLine("%s", q), out);
            if (refused != 0) {
                return refused;
            }
        }
        Path input = Files.createTempFile("mergeguard-try-", ".json");
        int worst = 0;
        try {
            JSON.writeValue(input.toFile(), a.value().exampleInput());
            for (String b : branches) {
                out.println(p.id() + " " + p.repo());
                out.flush();
                List<String> cmd;
                try {
                    cmd = Install.batSafe(List.of(runner.toString(), "try", "--repo", p.repo().toString(), "--ref", b,
                            "--input", input.toString(), "--adapter", p.dir().resolve("adapter.json").toString(),
                            "--isolation", docker ? "docker" : "process"));
                } catch (IllegalArgumentException e) {
                    out.println("오류: " + e.getMessage());
                    return 1;
                }
                int exit = ChildEnv.scrub(new ProcessBuilder(cmd)).inheritIO().start().waitFor();
                worst = Math.max(worst, exit);
            }
        } finally {
            Files.deleteIfExists(input);
        }
        return worst;
    }

    /** 사람이 직접 쓴 규칙을 초안으로 넣는다. 승인은 따로 한다. */
    /** 저장소의 소스에서 API 주소를 찾아 연결 파일 뼈대를 만든다. 이미 있으면 덮어쓰지 않는다. */
    private int init(String[] args) throws IOException {
        String dir = null;
        if (args.length >= 3 && args[args.length - 2].equals("--project-dir")) {
            dir = args[args.length - 1].replaceAll("/+$", "");
            args = java.util.Arrays.copyOf(args, args.length - 2);
        }
        if (args.length > 2 || (args.length == 2 && args[1].startsWith("--"))) {
            out.println("사용법: mergeguard init [저장소 폴더] [--project-dir 하위 폴더]   (저장소 폴더를 빼면 지금 폴더)");
            return 64;
        }
        Path repo = (args.length == 2 ? cwd.resolve(args[1]) : cwd).normalize();
        if (!Files.exists(repo.resolve(".git"))) {
            out.println("Git 저장소 최상위 폴더가 아닙니다: " + repo);
            return 1;
        }
        Path target = repo.resolve("mergeguard/adapter.json");
        if (Files.exists(target)) {
            out.println("연결 파일이 이미 있습니다: " + target + " (덮어쓰지 않습니다. 바로 'mergeguard register'를 쓰세요)");
            return 1;
        }
        AdapterScaffold.Scan scan = AdapterScaffold.scan(repo, dir);
        if (!scan.choices().isEmpty()) {
            out.println("저장소에 따로 빌드하는 프로젝트가 여럿 있습니다: " + String.join(", ", scan.choices()));
            out.println("점검할 폴더를 골라 다시 실행하세요: mergeguard init --project-dir " + scan.choices().get(0));
            return 1;
        }
        if (scan.endpoints().isEmpty()) {
            out.println("JSON을 돌려주는 API 주소(@RestController의 @GetMapping 등)를 찾지 못했습니다."
                    + (scan.htmlOnly() > 0 ? " 화면을 그리는 주소만 " + scan.htmlOnly() + "개 있습니다. MergeGuard는 JSON API만 점검합니다." : "")
                    + " 직접 쓰려면 docs/QUICKSTART.md의 예시를 보세요");
            return 1;
        }
        ObjectNode skeleton = AdapterScaffold.skeleton(scan);
        out.println("찾은 API 주소 " + scan.endpoints().size() + "개" + (scan.htmlOnly() > 0 ? " (화면용 주소 " + scan.htmlOnly() + "개는 뺌)" : ""));
        if (scan.projectDir() != null) {
            out.println("하위 폴더 " + scan.projectDir() + " 의 프로젝트로 정했습니다(projectDir)");
        }
        scan.endpoints().forEach(e -> out.println("  " + String.format("%-6s", e.method()) + " " + e.path() + "   " + e.file()));
        if (skeleton.path("observe").isEmpty()) {
            out.println("경로 변수 없는 GET 주소가 없어 관측할 곳을 정하지 못했습니다. 파일을 만들지 않았습니다. docs/QUICKSTART.md를 보고 직접 써 주세요");
            return 1;
        }
        Files.createDirectories(target.getParent());
        Files.writeString(target, JSON.writeValueAsString(skeleton) + "\n");
        out.println("뼈대를 만들었습니다: " + target);
        out.println("이 파일은 출발점입니다. 지금 체크아웃된 브랜치의 소스를 글자로만 읽어 만들었고 맞는지 확인하지 않았습니다."
                + " 다른 브랜치에만 있는 주소는 직접 더합니다. 고칠 곳:");
        out.println("  1. steps: 시나리오에 필요한 요청만 순서대로 남기고, body와 경로의 {이름}을 입력값으로 채웁니다(\"$이름\", 반복은 forEach)");
        out.println("  2. observe: 판정에 쓸 목록만 남깁니다. 응답이 {\"content\": [...]}처럼 감싸져 있으면 rowsAt을, 하나씩만 주는 주소(/api/orders/{id})면 single을 적습니다");
        out.println("  3. exampleInput.values와 inputSchema: 실제 입력 한 건을 합성 값으로 적습니다");
        out.println("  4. 한 브랜치에만 있는 요청에는 feature를 적고 features에서 구분합니다(whenFile, 새 파일이 없으면 whenText)");
        out.println("그다음: mergeguard register, mergeguard try <id> <브랜치>. 항목 설명은 docs/QUICKSTART.md");
        out.println("register를 하면 이 파일의 사본을 " + projectsDir.resolve("<id>").resolve("adapter.json")
                + " 에 두고 그 사본으로 점검합니다. 등록한 뒤에는 화면(프로젝트 > 연결 파일)이나 그 사본을 고치세요."
                + " 이 파일을 다시 고쳤다면 register를 다시 하면 사본이 바뀝니다. GitHub Action은 저장소의 이 파일을 씁니다");
        return 0;
    }

    /** 버전별 진행을 사람이 읽는 한 줄로. 서버의 상태 이름을 그대로 내보내지 않는다. */
    static String progressLine(JsonNode progress) {
        List<String> parts = new ArrayList<>();
        progress.forEachEntry((v, s) -> parts.add(v + " " + switch (s.asString()) {
            case "pending" -> "대기";
            case "running" -> "빌드·실행 중";
            case "observed" -> "관측 완료";
            case "finished" -> "관측 없이 끝남";
            default -> s.asString();
        }));
        return String.join(" | ", parts);
    }

    private int draftRule(String[] args) throws IOException {
        if (args.length != 3) {
            out.println("사용법: mergeguard draft-rule <프로젝트 ID> <규칙 파일.json>");
            out.println("  파일: {\"requirement\": 요구사항 문장, \"rule\": {id, title, type, …}} 하나 또는 그 배열. 형식은 docs/QUICKSTART.md 4번");
            return 64;
        }
        ProjectRegistry.Project p = new ProjectRegistry(List.of(), projectsDir).find(args[1]).orElse(null);
        if (p == null) {
            out.println("등록되지 않은 프로젝트: " + args[1]);
            return 1;
        }
        Path file = cwd.resolve(args[2]);
        if (!Files.isRegularFile(file)) {
            out.println("파일이 없습니다: " + file);
            return 1;
        }
        JsonNode all;
        try {
            all = JSON.readTree(Files.readString(file));
        } catch (tools.jackson.core.JacksonException e) {
            out.println("오류: JSON 문법 오류: " + e.getOriginalMessage());
            return 1;
        }
        CustomProjects custom = new CustomProjects();
        ObjectNode by = JSON.createObjectNode().put("tool", "terminal").putNull("model");
        int added = 0;
        for (JsonNode r : all.isArray() ? all : List.of(all)) {
            ObjectNode n = custom.draft(p, r.path("requirement").isString() ? r.path("requirement").asString() : null, r.path("rule"), by);
            out.println("초안 " + n.path("id").asString() + ": " + n.path("readable").asString());
            added++;
        }
        out.println("초안 " + added + "개를 넣었습니다. 아직 판정에 쓰이지 않습니다. 화면의 프로젝트 페이지나 'mergeguard approve-rule "
                + p.id() + " <규칙 ID>'로 승인하세요.");
        return 0;
    }

    /**
     * 써 보기용 예제 프로젝트의 공개 예시 입력(examples/ 폴더). 화면과 같은 것을 고른다: 이름이 그 도메인으로 시작하는 것 가운데 -overlap, 없으면 첫째.
     * 서버가 아는 예제가 아니거나 맞는 예시가 없으면 null.
     */
    private Map.Entry<String, JsonNode> sharedExample(String projectId) throws IOException, InterruptedException {
        String domain = null;
        for (JsonNode p : http("GET", server + "/api/projects", null)) {
            if (projectId.equals(p.path("id").asString()) && !"custom".equals(p.path("domain").asString())) {
                domain = p.path("domain").asString(null);
            }
        }
        if (domain == null) {
            return null;
        }
        Map.Entry<String, JsonNode> first = null;
        for (JsonNode e : http("GET", server + "/api/examples", null)) {
            String name = e.path("name").asString();
            if (name.startsWith(domain) && e.path("input").isObject()) {
                if (name.endsWith("-overlap")) {
                    return Map.entry(name, e.get("input"));
                }
                first = first == null ? Map.entry(name, e.get("input")) : first;
            }
        }
        return first;
    }

    /** 켜져 있는 서버에 점검을 맡기고 끝날 때까지 기다린다. 종료 코드: 문제 없음 0, 규칙 위반 1, Git 충돌 2, 판정 보류나 실패 3. */
    private int check(String[] args) throws IOException, InterruptedException {
        List<String> pos = new ArrayList<>();
        String inputFile = null;
        String fixed = null;
        // --input을 여러 번 주거나 --inputs로 폴더를 주면 입력 여러 개를 한 번에 점검한다
        List<String> inputFiles = new ArrayList<>();
        String inputsDir = null;
        boolean saved = false;
        for (int i = 1; i < args.length; i++) {
            if (args[i].equals("--input") && i + 1 < args.length) {
                inputFile = args[++i];
                inputFiles.add(inputFile);
            } else if (args[i].equals("--inputs") && i + 1 < args.length) {
                inputsDir = args[++i];
            } else if (args[i].equals("--saved")) {
                saved = true;
            } else if (args[i].equals("--fixed") && i + 1 < args.length) {
                fixed = args[++i];
            } else {
                pos.add(args[i]);
            }
        }
        if (pos.size() != 3 || pos.stream().anyMatch(x -> x.startsWith("--"))) {
            out.println("사용법: mergeguard check <프로젝트 ID> <브랜치 A> <브랜치 B> [--input 입력.json]... [--inputs 입력 폴더] [--saved] [--fixed 고친 브랜치]");
            out.println("  입력을 빼면 연결 파일의 exampleInput으로 점검합니다. 서버가 켜져 있어야 합니다");
            out.println("  --input을 여러 번 쓰거나 --inputs로 폴더(그 안의 .json 파일 전부)를 주면 입력 여러 개를 한 번에 점검하고 입력별 결과와 전체 결과를 냅니다");
            out.println("  --saved는 이 프로젝트에 저장해 둔 상황(화면에서 \"늘 돌릴 상황으로 저장\")을 모두 돌립니다");
            out.println("  --fixed를 주면 고친 브랜치도 같은 입력으로 돌려 위반이 사라졌는지 봅니다");
            return 64;
        }
        if (saved) {
            if (!inputFiles.isEmpty() || inputsDir != null) {
                out.println("--saved는 --input, --inputs와 함께 쓰지 않습니다");
                return 64;
            }
            return checkMany(pos, null, fixed);
        }
        if (inputsDir != null) {
            Path dir = cwd.resolve(inputsDir);
            if (!Files.isDirectory(dir)) {
                out.println("폴더가 없습니다: " + dir);
                return 1;
            }
            try (java.util.stream.Stream<Path> files = Files.list(dir)) {
                List<String> found = files.filter(f -> Files.isRegularFile(f) && f.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".json"))
                        .sorted().map(Path::toString).toList();
                if (found.isEmpty()) {
                    out.println("폴더에 .json 파일이 없습니다: " + dir);
                    return 1;
                }
                inputFiles.addAll(found);
            }
        }
        if (inputFiles.size() > 1) {
            return checkMany(pos, inputFiles, fixed);
        }
        if (inputsDir != null) {
            inputFile = inputFiles.get(0);
        }
        JsonNode input;
        String source = inputFile == null ? "terminal:exampleInput" : "terminal:" + Path.of(inputFile).getFileName();
        if (inputFile != null) {
            Path f = cwd.resolve(inputFile);
            if (!Files.isRegularFile(f)) {
                out.println("파일이 없습니다: " + f);
                return 1;
            }
            try {
                input = JSON.readTree(Files.readString(f));
            } catch (tools.jackson.core.JacksonException e) {
                out.println("오류: 입력 JSON 문법 오류: " + e.getOriginalMessage());
                return 1;
            }
        } else {
            ProjectRegistry registry = new ProjectRegistry(List.of(), projectsDir);
            ProjectRegistry.Project p = registry.find(pos.get(0)).orElse(null);
            // 써 보기용 예제는 서버가 켜질 때 준비하므로 여기 목록에 없다. 화면이 처음 골라 두는 공개 예시를 서버에서 받아 쓴다.
            Map.Entry<String, JsonNode> shared = null;
            if (p == null || !p.custom()) {
                try {
                    shared = sharedExample(pos.get(0));
                } catch (ApiException e) {
                    // 서버에 물을 수 없으면 전처럼 여기 등록된 것만 보고 알린다
                }
            }
            if (shared != null) {
                out.println("입력을 주지 않아 공개 예시 " + shared.getKey() + "(으)로 점검합니다(화면이 처음 골라 두는 것과 같습니다). 다른 입력은 --input <입력.json>");
                input = shared.getValue();
                source = "terminal:example:" + shared.getKey();
            } else if (p == null) {
                List<String> ids = registry.all().stream().map(ProjectRegistry.Project::id).toList();
                out.println("오류: 등록되지 않은 프로젝트입니다: " + pos.get(0));
                out.println(ids.isEmpty() ? "  등록된 프로젝트가 없습니다. 'mergeguard register'로 먼저 등록하세요"
                        : "  등록된 프로젝트: " + String.join(", ", ids));
                return 1;
            } else {
                ParseResult<Adapter> a = p.custom() ? new CustomProjects().adapter(p) : null;
                if (a == null || !a.ok() || a.value().exampleInput() == null) {
                    out.println("오류: 이 프로젝트에는 쓸 예시 입력이 없습니다. --input <입력.json>으로 알려 주세요");
                    return 1;
                }
                input = a.value().exampleInput();
            }
        }
        ObjectNode body = JSON.createObjectNode().put("projectId", pos.get(0)).put("a", pos.get(1)).put("b", pos.get(2))
                .put("source", source);
        body.set("input", input);
        if (fixed != null) {
            body.put("fixed", fixed);
        }
        String id = http("POST", server + "/api/runs", JSON.writeValueAsString(body)).path("runId").asString();
        out.println("점검 " + id + " 시작: " + pos.get(1) + " 와 " + pos.get(2) + " (입력 " + input.path("caseId").asString("?") + ")");
        out.println("  멈추려면 Ctrl+C를 누르세요. 점검도 함께 취소합니다");
        cancelOnStop(id);
        JsonNode run;
        String lastProgress = "";
        long deadline = System.nanoTime() + java.time.Duration.ofMinutes(30).toNanos();
        while (true) {
            run = http("GET", server + "/api/runs/" + id, null);
            if (stopping) {
                Thread.currentThread().join(); // 멈추는 말은 cancelRun이 한다. 그것이 끝나면 프로그램도 끝난다
            }
            String status = run.path("status").asString();
            if (status.equals("done") || status.equals("failed")) {
                break;
            }
            String now = run.path("progress").isObject() ? progressLine(run.path("progress"))
                    : status.equals("queued") ? "다른 점검이 끝나기를 기다리는 중" : "";
            if (!now.isEmpty() && !now.equals(lastProgress)) {
                out.println("  " + now);
                lastProgress = now;
            }
            if (System.nanoTime() > deadline) {
                out.println("30분이 지나 기다리기를 멈춥니다. 결과는 화면에서 확인하세요: " + server + "/#/runs/" + id);
                return 3;
            }
            Thread.sleep(pollMillis);
        }
        String link = server + "/#/runs/" + id;
        if (run.path("status").asString().equals("failed")) {
            out.println("실행 실패: " + run.path("error").path("code").asString() + " " + run.path("error").path("message").asString());
            Guides.print(out, run.path("error").path("code").asString(), null);
            out.println("자세히: " + link);
            return 3;
        }
        return report(out, run, fixed, link, server);
    }

    private static final List<String> TESTED = List.of("BASE", "A", "B", "MERGED");

    private static String testCount(JsonNode t) {
        return t.path("tests").isNumber() ? t.path("tests").asInt() + "개 중 " + t.path("failed").asInt() + "개 실패" : "실패";
    }

    /** 갈라지기 전과 두 브랜치의 팀 테스트는 통과했는데 합친 결과에서만 실패했는가 */
    static boolean mergedOnlyTestFailure(JsonNode rec) {
        JsonNode e = rec.path("executions");
        return "FAILED".equals(e.path("MERGED").path("teamTests").path("status").asString())
                && List.of("BASE", "A", "B").stream().allMatch(v -> "PASSED".equals(e.path(v).path("teamTests").path("status").asString()));
    }

    /**
     * 팀 테스트 실패 알림. 팀 테스트는 판정에 쓰지 않으므로 종료 코드는 바꾸지 않고, 결과 아래에 따로 알린다.
     * 실패한 버전이 없으면 null.
     */
    static String teamTestWarning(JsonNode rec) {
        JsonNode e = rec.path("executions");
        List<String> failed = TESTED.stream().filter(v -> "FAILED".equals(e.path(v).path("teamTests").path("status").asString())).toList();
        if (failed.isEmpty()) {
            return null;
        }
        if (mergedOnlyTestFailure(rec)) {
            return "합친 결과에서만 팀 테스트가 실패했습니다(" + testCount(e.path("MERGED").path("teamTests")) + "). 갈라지기 전과 두 브랜치에서는 "
                    + "통과했으므로 합쳐서 생긴 문제일 수 있습니다. 합친 결과의 빌드 로그에서 실패한 테스트를 확인하세요. 팀 테스트는 판정에 쓰지 않아 위 결과와 종료 코드는 그대로입니다.";
        }
        return "팀 테스트가 실패한 버전이 있습니다: " + String.join(", ", failed) + ". 팀 테스트는 판정에 쓰지 않아 위 결과와 종료 코드는 그대로입니다.";
    }

    /**
     * 브랜치에서는 성공했는데 합친 결과에서는 성공하지 못한 요청. 실행기가 알려 준 사실이고 판정에는 쓰지 않으므로 종료 코드는 바꾸지 않는다.
     * 규칙이 이미 "합친 결과에서만" 위반으로 잡은 요청은 되풀이하지 않는다. 사람이 똑같은 상황을 정상으로 확인한 요청은
     * expectedRefusals가 따로 적는다.
     */
    static List<String> failedAfterMerge(JsonNode run, JsonNode rec) {
        boolean held = refusedOnly(run);
        List<String> found = new ArrayList<>();
        run.path("violations").forEach(f -> {
            if ("MERGE_ONLY".equals(f.path("classification").asString())) {
                found.add(f.path("rule").asString());
            }
        });
        List<String> lines = new ArrayList<>();
        for (JsonNode m : rec.path("failedAfterMerge")) {
            List<String> rules = new ArrayList<>();
            m.path("rules").forEach(r -> rules.add(r.asString()));
            if (rules.stream().anyMatch(found::contains) || !m.path("expectedBy").isEmpty()) {
                continue;
            }
            String merged = m.path("merged").asString();
            List<String> worked = new ArrayList<>();
            for (String v : List.of("A", "B")) {
                String r = m.path("before").path(v).asString("");
                if (r.matches("2\\d\\d(,2\\d\\d)*")) {
                    worked.add(v);
                }
            }
            lines.add("요청 \"" + m.path("step").asString() + "\": " + String.join(", ", worked) + "에서는 성공했는데 합친 결과에서는 응답 " + merged
                    + "입니다. 합쳐서 생긴 문제일 수 있습니다. "
                    + (!rules.isEmpty() ? "규칙 " + String.join(", ", rules) + "이(가) 보는 요청입니다."
                            : merged.matches(".*(404|5\\d\\d).*") ? "합친 결과의 앱 로그를 확인하세요."
                            : "성공해야 하는 요청이면 '요청이 성공해야 함'(succeeds) 규칙을 승인하고 다시 점검하세요.")
                    + (held ? "" : " 이 알림은 판정에 쓰지 않아 위 결과와 종료 코드는 그대로입니다.") + howToConfirm(m.path("confirm")));
        }
        return lines;
    }

    /** 판정을 미룬 이유가 합친 결과(나 고친 브랜치)에서만 거절된 요청뿐인지. 점검 환경의 문제와 다르게 말한다. */
    static boolean refusedOnly(JsonNode run) {
        JsonNode reasons = run.path("reasons");
        return !reasons.isEmpty() && reasons.valueStream().allMatch(r -> r.asString().matches("(?s)(MERGED|FIXED):REFUSED_AFTER_MERGE.*"));
    }

    /** 정상적인 거절일 때 할 일. 이유는 비워 둔다. 채우지 않고 넣으면 서버가 받지 않는다. */
    private static String howToConfirm(JsonNode confirm) {
        if (!confirm.isObject()) {
            return "";
        }
        ObjectNode rule = ((ObjectNode) confirm).deepCopy();
        rule.put("title", "");
        ObjectNode draft = JSON.createObjectNode().put("requirement", "");
        draft.set("rule", rule);
        return "\n  정상적인 거절이면 결과 화면에서 이유를 적어 확인하거나, 아래의 requirement와 title에 이유를 적어 규칙 파일에 넣고 승인하세요. "
                + "똑같은 상황에서만 확인한 거절로 표시합니다.\n  " + draft;
    }

    private static String changedSince(JsonNode changed) {
        List<String> branches = new ArrayList<>();
        changed.forEach(b -> branches.add(b.asString()));
        return branches.isEmpty() ? "" : ". 확인한 뒤 코드가 바뀌었습니다(새 커밋: " + String.join(", ", branches) + "). 거절된 이유가 그대로인지 확인하세요";
    }

    /** 사람이 정상적인 거절로 확인해 둔 요청. 결과는 "확인 필요"로 바꾸지 않지만 숨기지 않고 적는다. */
    static List<String> expectedRefusals(JsonNode rec) {
        List<String> lines = new ArrayList<>();
        for (JsonNode m : rec.path("failedAfterMerge")) {
            for (JsonNode by : m.path("expectedBy")) {
                lines.add("요청 \"" + m.path("step").asString() + "\"은(는) 합친 결과에서만 응답 " + m.path("merged").asString()
                        + "입니다. 정상적인 거절로 확인해 둔 상황과 같습니다: " + by.path("title").asString() + " (" + by.path("id").asString() + ")" + changedSince(by.path("changed")));
            }
        }
        return lines;
    }

    /** 앞 요청이 거절돼 뒤따라 거절되거나 보내지 못한 요청. 결과는 그대로지만 이 상황에서 보지 못한 것을 적는다. */
    static List<String> followOnRefusals(JsonNode rec) {
        List<String> lines = new ArrayList<>();
        for (JsonNode m : rec.path("followOnRefusals")) {
            List<String> versions = new ArrayList<>();
            m.path("versions").forEachEntry((v, s) -> versions.add(v + " " + ("NOT_SENT".equals(s.asString()) ? "보내지 않음" : s.asString())));
            String step = m.path("step").asString();
            lines.add("요청 \"" + step + "\"은(는) 앞의 \"" + m.path("cause").asString() + "\"이(가) 거절돼 대상이 없었습니다(" + String.join(", ", versions)
                    + "). \"" + step + "\"이(가) 성공했을 때의 결과는 이 상황으로 알 수 없습니다.");
        }
        return lines;
    }

    /**
     * 그 요청을 받은 모든 버전이 똑같이 거절한 요청(재고보다 많은 주문처럼 입력이 원래 거절되는 것). 합쳐서 생긴 일이 아니므로 결과는 그대로지만,
     * 이 입력으로는 그 요청이 성공했을 때를 보지 못했다는 것을 적는다.
     */
    static List<String> refusedEverywhere(JsonNode rec) {
        List<String> lines = new ArrayList<>();
        for (JsonNode m : rec.path("refusedEverywhere")) {
            List<String> versions = new ArrayList<>();
            m.path("versions").forEach(v -> versions.add(v.asString()));
            int sent = m.path("sent").asInt();
            String answer = m.path("answer").asString("");
            lines.add("요청 \"" + m.path("step").asString() + "\"은(는) 이 입력에서 " + (versions.containsAll(TESTED) ? "네 버전 모두" : "받은 버전(" + String.join(", ", versions) + ") 모두")
                    + "가 똑같이 거절했습니다(응답 " + m.path("responses").asString() + (sent > 1 ? ", " + sent + "번 중 " + m.path("refused").asInt() + "번" : "")
                    + "). 합쳐서 생긴 일이 아니므로 결과와 종료 코드는 그대로입니다. 이 요청이 성공했을 때의 결과는 이 입력으로 알 수 없습니다."
                    + (answer.isEmpty() ? "" : " 앱의 답: " + answer));
        }
        return lines;
    }

    /** 점검할 때 승인하지 않은 규칙 후보가 있었으면 그 말. 없으면 null. */
    static String pendingRules(JsonNode run) {
        List<String> rules = new ArrayList<>();
        run.path("pendingRules").forEach(r -> rules.add(r.path("title").asString() + " (" + r.path("id").asString() + ")"));
        return rules.isEmpty() ? null : "승인하지 않은 규칙 후보 " + rules.size() + "개는 이 결과에 들어 있지 않습니다: " + String.join(", ", rules)
                + ". 읽어 보고 맞으면 승인한 뒤 다시 점검하세요.";
    }

    private static final java.util.regex.Pattern VERSIONED = java.util.regex.Pattern.compile("^(BASE|A|B|MERGED|FIXED):(.*)$", java.util.regex.Pattern.DOTALL);

    /**
     * 판정하지 못한 이유를 겹치지 않게 줄로 묶는다. 같은 이유가 여러 버전에서 나오면 한 줄로 합친다.
     * 안내가 있는 코드는 codes에 담아 돌려준다.
     */
    static List<String> reasonLines(JsonNode reasons, List<String> codes) {
        Map<String, List<String>> groups = new java.util.LinkedHashMap<>();
        for (JsonNode r : reasons) {
            java.util.regex.Matcher m = VERSIONED.matcher(r.asString());
            String text = m.matches() ? m.group(2) : r.asString();
            List<String> versions = groups.computeIfAbsent(text, k -> new ArrayList<>());
            if (m.matches() && !versions.contains(m.group(1))) {
                versions.add(m.group(1));
            }
            for (String part : text.split("[:( ]")) {
                if (Guides.find(part) != null) {
                    if (!codes.contains(part)) {
                        codes.add(part);
                    }
                    break;
                }
            }
        }
        List<String> lines = new ArrayList<>();
        groups.forEach((text, versions) -> lines.add(versions.isEmpty() ? text
                : (versions.containsAll(TESTED) ? "네 버전 모두" : String.join(", ", versions)) + ": " + text));
        return lines;
    }

    /**
     * 입력 여러 개를 한 번에 점검한다(묶음 점검). 입력마다 한 줄, 끝에 전체 결과를 적는다.
     * 종료 코드는 전체 결과를 따른다: 모든 입력이 문제 없음 0, 하나라도 규칙 위반 1, Git 충돌 2, 판정하지 못한 입력이 있으면 3.
     */
    private int checkMany(List<String> pos, List<String> files, String fixed) throws IOException, InterruptedException {
        ObjectNode body = JSON.createObjectNode().put("projectId", pos.get(0)).put("a", pos.get(1)).put("b", pos.get(2));
        if (fixed != null) {
            body.put("fixed", fixed);
        }
        if (files == null) {
            body.put("saved", true);
        }
        tools.jackson.databind.node.ArrayNode inputs = files == null ? JSON.createArrayNode() : body.putArray("inputs");
        for (String name : files == null ? List.<String>of() : files) {
            Path f = cwd.resolve(name);
            if (!Files.isRegularFile(f)) {
                out.println("파일이 없습니다: " + f);
                return 1;
            }
            try {
                inputs.addObject().put("source", "terminal:" + f.getFileName()).set("input", JSON.readTree(Files.readString(f)));
            } catch (tools.jackson.core.JacksonException e) {
                out.println("오류: 입력 JSON 문법 오류(" + f.getFileName() + "): " + e.getOriginalMessage());
                return 1;
            }
        }
        JsonNode batch = http("POST", server + "/api/batches", JSON.writeValueAsString(body));
        String id = batch.path("batchId").asString();
        int total = batch.path("total").asInt();
        String link = server + "/#/batches/" + id;
        out.println("묶음 점검 " + id + " 시작: " + pos.get(1) + " 와 " + pos.get(2) + " (입력 " + total + "개, 하나씩 차례로 돌립니다)");
        out.println("  멈추려면 Ctrl+C를 누르세요. 남은 점검도 함께 취소합니다");
        cancelOnStop(id);
        int reported = 0;
        String lastProgress = "";
        long deadline = System.nanoTime() + java.time.Duration.ofMinutes(30L * total).toNanos();
        while (true) {
            batch = http("GET", server + "/api/batches/" + id, null);
            if (stopping) {
                Thread.currentThread().join();
            }
            JsonNode rows = batch.path("runs");
            // 끝난 입력은 차례대로 한 번씩 적는다
            while (reported < rows.size() && List.of("done", "failed").contains(rows.get(reported).path("status").asString())) {
                out.println(manyLine(reported + 1, total, rows.get(reported)));
                reported++;
                lastProgress = "";
            }
            if (batch.path("status").asString().equals("done")) {
                break;
            }
            if (reported < rows.size() && rows.get(reported).path("progress").isObject()) {
                String now = "[" + (reported + 1) + "/" + total + "] " + progressLine(rows.get(reported).path("progress"));
                if (!now.equals(lastProgress)) {
                    out.println("  " + now);
                    lastProgress = now;
                }
            }
            if (System.nanoTime() > deadline) {
                out.println("기다리기를 멈춥니다(입력 하나에 30분씩 잡았습니다). 결과는 화면에서 확인하세요: " + link);
                return 3;
            }
            Thread.sleep(pollMillis);
        }
        return manyReport(out, batch, link);
    }

    /** 묶음 점검에서 끝난 입력 하나를 한 줄로. */
    static String manyLine(int index, int total, JsonNode run) {
        String name = run.path("source").asString("").replaceFirst("^(terminal|saved):", "");
        String what;
        if (run.path("status").asString().equals("failed")) {
            what = run.path("cancelled").asBoolean(false) ? "취소됨" : "실행 실패 " + run.path("error").path("code").asString();
        } else {
            what = switch (run.path("outcome").asString("")) {
                case "PASS" -> "문제 없음";
                case "VIOLATION" -> "규칙 위반 " + run.path("violationCount").asInt() + "건";
                case "TEXT_CONFLICT" -> "Git 충돌";
                case "INVALID_INPUT" -> "입력 오류";
                default -> {
                    List<String> why = new ArrayList<>();
                    run.path("reasons").forEach(r -> why.add(r.asString()));
                    yield "판정 보류" + (why.isEmpty() ? "" : " " + why);
                }
            };
        }
        return "[" + index + "/" + total + "] " + name + " (" + run.path("caseId").asString("?") + "): " + what + "  " + run.path("runId").asString();
    }

    /** 묶음 점검의 전체 결과를 적고 종료 코드를 정한다. 전체 결과는 서버가 입력별 판정을 세어 낸 것이다. */
    static int manyReport(PrintStream out, JsonNode batch, String link) {
        JsonNode c = batch.path("counts");
        int total = batch.path("total").asInt();
        int undecided = total - c.path("PASS").asInt() - c.path("VIOLATION").asInt() - c.path("TEXT_CONFLICT").asInt();
        List<String> parts = new ArrayList<>();
        parts.add("문제 없음 " + c.path("PASS").asInt());
        parts.add("규칙 위반 " + c.path("VIOLATION").asInt());
        if (c.path("TEXT_CONFLICT").asInt() > 0) {
            parts.add("Git 충돌 " + c.path("TEXT_CONFLICT").asInt());
        }
        parts.add("판정하지 못함 " + undecided);
        out.println("입력 " + total + "개: " + String.join(", ", parts));
        String outcome = batch.path("outcome").asString("");
        switch (outcome) {
            case "PASS" -> out.println("전체 결과: 문제 없음. 입력 " + total + "개 모두에서 합쳐도 규칙을 지킵니다(다른 입력까지 보장하지는 않습니다).");
            case "VIOLATION" -> out.println("전체 결과: 규칙 위반. 입력 " + total + "개 가운데 " + c.path("VIOLATION").asInt() + "개에서 위반이 나왔습니다(모두 "
                    + batch.path("violationCount").asInt() + "건). 지금 합치면 안 됩니다.");
            case "TEXT_CONFLICT" -> out.println("전체 결과: Git 충돌. 먼저 충돌을 풀어야 점검할 수 있습니다.");
            default -> out.println("전체 결과: 판정 보류. 입력 " + undecided + "개를 판정하지 못했습니다. 나머지가 문제 없음이어도 전체는 문제 없음이 아닙니다.");
        }
        out.println("자세히: " + link);
        return switch (outcome) {
            case "PASS" -> 0;
            case "VIOLATION" -> 1;
            case "TEXT_CONFLICT" -> 2;
            default -> 3;
        };
    }

    /** 끝난 점검의 결과를 적고 종료 코드를 정한다. */
    static int report(PrintStream out, JsonNode run, String fixed, String link, String server) {
        JsonNode rec = run.path("record").isObject() ? run.path("record") : run;
        rec.path("executions").forEachEntry((v, e) -> out.println("  " + String.format("%-7s", v) + e.path("status").asString()
                + ("FAILED".equals(e.path("teamTests").path("status").asString()) ? "  팀 테스트 " + testCount(e.path("teamTests")) : "")
                + (e.path("detail").isString() ? "  " + e.path("detail").asString() : "")));
        String outcome = run.path("outcome").asString("");
        List<String> failedAfterMerge = failedAfterMerge(run, rec);
        switch (outcome) {
            case "PASS" -> out.println(mergedOnlyTestFailure(rec)
                    ? "결과: 규칙 위반 없음, 확인 필요. 이 입력에서 규칙은 지켰지만 합친 결과에서만 팀 테스트가 실패했습니다."
                    : !failedAfterMerge.isEmpty()
                    ? "결과: 규칙 위반 없음, 확인 필요. 이 입력에서 규칙은 지켰지만 브랜치에서 되던 요청이 합친 결과에서는 성공하지 못했습니다."
                    : run.path("untested").asBoolean(false)
                    ? "결과: 규칙 위반 없음, 시험이 되지 않음. 보낸 요청이 거절돼 이 입력으로는 합쳐도 되는지 알 수 없습니다."
                    : "결과: 문제 없음. 이 입력에서는 합쳐도 규칙을 지킵니다(다른 입력까지 보장하지는 않습니다).");
            case "VIOLATION" -> {
                out.println("결과: 규칙 위반 " + run.path("violationCount").asInt() + "건. 지금 합치면 안 됩니다.");
                int shown = 0;
                for (JsonNode f : run.path("violations")) {
                    if (shown++ == 10) {
                        out.println("  … 나머지는 화면에서");
                        break;
                    }
                    out.println("  " + f.path("rule").asString() + " " + f.path("subjectId").asString() + ": 기대 "
                            + f.path("expected").asString() + ", 실제 " + f.path("actual").asString()
                            + ("MERGE_ONLY".equals(f.path("classification").asString()) ? " (합친 결과에서만)"
                                    : " (" + f.path("classification").asString() + ")"));
                }
            }
            case "TEXT_CONFLICT" -> out.println("결과: Git 충돌. 먼저 충돌을 풀어야 점검할 수 있습니다.");
            default -> {
                out.println("결과: 판정 보류(" + outcome + "). " + (refusedOnly(run)
                        ? "브랜치에서 되던 요청이 합친 뒤에 거절됐습니다. 합쳐서 생긴 문제일 수 있습니다." : "네 버전을 비교하지 못했습니다.") + " 문제 없음이 아닙니다.");
                List<String> codes = new ArrayList<>();
                reasonLines(run.path("reasons"), codes).forEach(l -> out.println("  이유: " + l));
                if (rec.path("environmentError").isString()) {
                    out.println("  실제 이유: " + rec.path("environmentError").asString());
                }
                codes.forEach(c -> Guides.print(out, c, server));
            }
        }
        if (run.path("untested").asBoolean(false)) {
            List<String> steps = new ArrayList<>();
            run.path("untestedSteps").forEach(s -> steps.add("\"" + s.asString() + "\""));
            out.println("주의: 이 입력으로는 시험이 되지 않았습니다. 요청 " + String.join(", ", steps)
                    + "이(가) 받은 모든 버전에서 한 번도 성공하지 못했습니다. 판정은 그대로지만, 이 요청들이 성공하는 입력으로 다시 점검하세요.");
        }
        failedAfterMerge.forEach(l -> out.println("주의: " + l));
        expectedRefusals(rec).forEach(l -> out.println("확인한 거절: " + l));
        refusedEverywhere(rec).forEach(l -> out.println("참고: " + l));
        followOnRefusals(rec).forEach(l -> out.println("참고: " + l));
        String pending = pendingRules(run);
        if (pending != null) {
            out.println("주의: " + pending);
        }
        String testWarning = teamTestWarning(rec);
        if (testWarning != null) {
            out.println("주의: " + testWarning);
        }
        if (fixed != null && outcome.equals("VIOLATION")) {
            int open = 0;
            for (JsonNode f : run.path("violations")) {
                open += f.path("resolvedInFixed").asBoolean(false) ? 0 : 1;
            }
            int fresh = rec.path("verdict").path("fixedOnlyViolations").size();
            String fixedStatus = rec.path("executions").path("FIXED").path("status").asString("");
            if (!fixedStatus.equals("OK")) {
                out.println("고친 브랜치 " + fixed + ": 실행이 끝까지 되지 않아(" + fixedStatus + ") 고쳐졌는지 알 수 없습니다.");
                out.println("자세히: " + link);
                return 3;
            }
            out.println("고친 브랜치 " + fixed + ": " + (open == 0 && fresh == 0 ? "위의 위반이 모두 사라졌습니다. 이 입력에서는 고쳐졌습니다."
                    : "아직 남은 위반 " + open + "건" + (fresh > 0 ? ", 새로 생긴 위반 " + fresh + "건" : "") + "."));
            out.println("자세히: " + link);
            return open == 0 && fresh == 0 ? 0 : 1;
        }
        out.println("자세히: " + link);
        return switch (outcome) {
            case "PASS" -> 0;
            case "VIOLATION" -> 1;
            case "TEXT_CONFLICT" -> 2;
            default -> 3;
        };
    }

    /** 점검 상태를 다시 묻는 간격. 테스트에서 줄인다. */
    long pollMillis = 2000;

    private int doctor(String id) {
        ProjectRegistry reg = new ProjectRegistry(List.of(), projectsDir);
        CustomProjects custom = new CustomProjects();
        boolean ok = true;
        boolean any = false;
        for (ProjectRegistry.Project p : reg.all()) {
            if (id != null && !id.equals(p.id())) {
                continue;
            }
            any = true;
            out.println(p.id() + " (" + p.domain() + ", " + p.title() + ") " + p.repo());
            for (Map<String, Object> c : custom.checks(p, reg.branches(p))) {
                ok &= (Boolean) c.get("ok");
                out.println("  " + (Boolean.TRUE.equals(c.get("ok")) ? "정상 " : "필요 ") + c.get("name") + ": " + c.get("message"));
            }
        }
        if (!any) {
            out.println(id == null ? "등록한 프로젝트가 없습니다. 저장소 폴더에서 'mergeguard register'로 등록합니다" : "등록되지 않은 프로젝트: " + id);
            return 1;
        }
        return ok ? 0 : 2;
    }

    private int decide(String[] args, Console console) throws IOException, InterruptedException {
        if (args.length != 3) {
            out.println("사용법: mergeguard approve|reject <분석 ID> <제안 ID>  또는  approve-rule|reject-rule <프로젝트 ID> <규칙 ID>");
            return 64;
        }
        if (console == null) {
            out.println("승인과 거절은 사람이 직접 연 터미널에서만 할 수 있습니다. 화면에서 결정해도 됩니다.");
            return 77;
        }
        boolean rule = args[0].endsWith("-rule");
        boolean adopt = args[0].startsWith("approve");
        String base = server + (rule ? "/api/projects/" : "/api/analyses/") + args[1];
        JsonNode all = http("GET", rule ? base + "/rules" : base, null);
        JsonNode target = null;
        for (JsonNode n : all.path(rule ? "rules" : "proposals")) {
            if (n.path("id").asString().equals(args[2])) {
                target = n;
            }
        }
        if (target == null) {
            out.println("없습니다: " + args[2]);
            return 1;
        }
        if (rule) {
            out.println("요구사항: " + target.path("requirement").asString() + "\n판정 규칙: " + target.path("readable").asString());
        } else {
            out.println(target.path("type").asString() + ": " + target.path("title").asString() + "\n이유: " + target.path("reason").asString());
            out.println(target.path("fix").isObject() ? target.path("fix").path("diff").asString() : target.path("input").isObject()
                    ? target.path("input").toString() : target.path("explanation").path("cause").asString());
        }
        String by = console.readLine("%n이름: ");
        String note = console.readLine("메모(없으면 Enter): ");
        if (!"yes".equals(console.readLine("%s하려면 yes 입력: ", adopt ? "채택" : "기각"))) {
            out.println("그대로 두었습니다");
            return 1;
        }
        ObjectNode body = JSON.createObjectNode().put("decision", adopt ? "adopted" : "rejected").put("by", by).put("via", "terminal")
                .put("note", note == null || note.isBlank() ? null : note);
        // 사람이 연 터미널이라는 표: 서버가 켤 때 작업 폴더에 둔 값(ApprovalToken). 화면과 이 명령만 승인할 수 있다.
        String token = ApprovalToken.read(projectsDir.resolveSibling("data"));
        if (token == null) {
            out.println("승인용 파일(" + ApprovalToken.fileIn(projectsDir.resolveSibling("data")) + ")을 읽지 못했습니다. 서버를 켠 작업 폴더에서 실행하거나 화면에서 결정하세요.");
            return 1;
        }
        http("POST", base + (rule ? "/rules/" : "/proposals/") + args[2] + "/decision", JSON.writeValueAsString(body), token);
        out.println("기록했습니다");
        return 0;
    }

    private Thread onStop;
    private volatile boolean stopping;

    /** 이 프로그램이 Ctrl+C 등으로 멈추면 그 점검을 취소하게 해 둔다. null이면 그만둔다. */
    private void cancelOnStop(String runId) {
        if (runId != null) {
            onStop = new Thread(() -> {
                stopping = true;
                cancelRun(runId);
            });
            Runtime.getRuntime().addShutdownHook(onStop);
        } else if (onStop != null && !stopping) {
            try {
                Runtime.getRuntime().removeShutdownHook(onStop);
            } catch (IllegalStateException e) {
                // 막 멈추기 시작했다
            }
        }
    }

    /** 서버에 점검 취소를 부탁하고, 뒷정리가 끝날 때까지 잠시 기다린다. */
    void cancelRun(String runId) {
        boolean many = runId.startsWith("B");
        String screen = server + (many ? "/#/batches/" : "/#/runs/") + runId;
        String byHand = "점검이 아직 돌고 있을 수 있습니다. 화면에서 \"점검 취소\"를 누르세요: " + screen;
        out.println("\n점검을 멈추는 중입니다...");
        try {
            String token = ApprovalToken.read(projectsDir.resolveSibling("data"));
            if (token == null) {
                out.println(byHand);
                return;
            }
            String url = server + (many ? "/api/batches/" : "/api/runs/") + runId;
            http("POST", url + "/cancel", "", token);
            long until = System.nanoTime() + java.time.Duration.ofSeconds(30).toNanos();
            while (System.nanoTime() < until) {
                JsonNode run = http("GET", url, null);
                if (many && run.path("status").asString().equals("done")) {
                    out.println("남은 점검을 취소했습니다. 끝난 입력의 결과: " + screen);
                    return;
                }
                if (!many && !run.path("status").asString().equals("running")) {
                    out.println(run.path("error").path("message").asString("점검이 끝났습니다. 결과: " + screen));
                    return;
                }
                Thread.sleep(300);
            }
            out.println("30초 안에 뒷정리가 끝나지 않았습니다. 서버가 마저 치웁니다: " + screen);
        } catch (ApiException e) {
            out.println(e.code().equals("RUN_NOT_CANCELLABLE") ? "점검이 이미 끝났습니다. 결과: " + screen : byHand);
        } catch (IOException e) {
            out.println(byHand);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private JsonNode http(String method, String url, String body) throws IOException, InterruptedException {
        return http(method, url, body, null);
    }

    private JsonNode http(String method, String url, String body, String approvalToken) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url));
        if (approvalToken != null) {
            b.header(ApprovalToken.HEADER, approvalToken);
        }
        if (body == null) {
            b.GET();
        } else {
            b.header("Content-Type", "application/json").method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        HttpResponse<String> r;
        try {
            r = HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
        } catch (java.net.ConnectException e) {
            // 서버가 꺼져 있으면 화면 주소를 알려 줘도 열리지 않으므로 안내 글만 붙인다
            throw new ApiException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "START_SERVER_UNREACHABLE", "서버에 연결할 수 없습니다(" + server + ")");
        }
        JsonNode n = JSON.readTree(r.body());
        if (r.statusCode() / 100 != 2) {
            // 서버가 준 오류 코드를 그대로 들고 올라가 그 코드의 안내를 붙인다
            List<String> details = new ArrayList<>();
            n.path("details").forEach(d -> details.add(d.asString()));
            org.springframework.http.HttpStatus st = org.springframework.http.HttpStatus.resolve(r.statusCode());
            throw new ApiException(st == null ? org.springframework.http.HttpStatus.BAD_GATEWAY : st, n.path("error").asString("HTTP_ERROR"),
                    n.path("message").asString("HTTP " + r.statusCode()), details);
        }
        return n;
    }
}
