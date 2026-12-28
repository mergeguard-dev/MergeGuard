package mergeguard.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;

import mergeguard.custom.Adapter;
import mergeguard.verdict.ParseResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * GitHub 저장소를 이 PC로 받아 와 프로젝트로 등록한다. 화면에서 주소를 받는 유일한 곳이다.
 * 받는 곳은 github.com의 저장소뿐이다. 주소는 사람이 붙여 넣는 여러 꼴(https 없이, git@github.com:…, 브라우저 주소창의 …/tree/main, …/pull/12)에서
 * 소유자와 저장소 이름만 뽑아 https://github.com/소유자/저장소 로 고쳐 받는다. 받은 것은 서버의 저장소 폴더 안에만 둔다.
 * 받기(clone, fetch)는 코드를 실행하지 않는다: 훅과 하위 모듈을 끄고, 로그인 창을 띄우지 않는다.
 * 비공개 저장소는 연결 화면에서 한 GitHub 로그인이나 이 PC의 git에 이미 저장된 로그인으로 받는다. 주소로 토큰이나 비밀번호를 받지 않는다.
 */
public final class RepoImporter {
    private static final String OWNER = "([A-Za-z0-9](?:[A-Za-z0-9-]{0,38}))";
    private static final String NAME = "([A-Za-z0-9._-]{1,100}?)(?:\\.git)?";
    /** 브라우저 주소. https://, http://, www. 는 없어도 되고, 저장소 뒤의 경로(/tree/main, /pull/12), ?와 # 뒤는 버린다. */
    static final Pattern GITHUB = Pattern.compile(
            "^(?:https?://)?(?:www\\.)?github\\.com/" + OWNER + "/" + NAME + "(?:[/?#]\\S*)?$", Pattern.CASE_INSENSITIVE);
    /** git이 쓰는 SSH 주소: git@github.com:소유자/저장소.git, ssh://git@github.com/소유자/저장소.git */
    static final Pattern GITHUB_SSH = Pattern.compile(
            "^(?:ssh://)?git@github\\.com[:/]" + OWNER + "/" + NAME + "/?$", Pattern.CASE_INSENSITIVE);
    /** 소유자/저장소 만 적은 것 */
    static final Pattern SHORT = Pattern.compile("^" + OWNER + "/" + NAME + "/?$");
    private static final Pattern TREE = Pattern.compile("^[^?#]*?github\\.com/[^/?#]+/[^/?#]+/tree/([^?#]+)", Pattern.CASE_INSENSITIVE);
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    private static final int CLONE_SECONDS = 600;

    private final Path reposDir;
    private final Path projectsDir;
    private final ProjectRegistry registry;
    /** 주소를 실제로 받을 곳으로 바꾼다. 테스트에서만 바꿔 끼운다. */
    UnaryOperator<String> remote = UnaryOperator.identity();
    private final Object lock = new Object();

    private volatile java.util.function.Supplier<java.util.Optional<String>> token = java.util.Optional::empty;

    /** GitHub 로그인 토큰을 주는 곳. 없으면 지금까지처럼 공개 저장소이거나 이 PC의 git 로그인으로 받는다. */
    public void tokenSource(java.util.function.Supplier<java.util.Optional<String>> source) {
        this.token = source;
    }

    public RepoImporter(Path reposDir, Path projectsDir, ProjectRegistry registry) {
        this.reposDir = reposDir.toAbsolutePath().normalize();
        this.projectsDir = projectsDir.toAbsolutePath().normalize();
        this.registry = registry;
    }

    /** @return 프로젝트 id와, 연결 파일을 어떻게 마련했는지 */
    public Map<String, Object> importRepo(String rawUrl) {
        String[] parsed = parse(rawUrl);
        if (parsed == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT_URL",
                    "GitHub 저장소 주소로 읽지 못했습니다. https://github.com/소유자/저장소 처럼 적어 주세요. GitHub가 아닌 곳의 저장소는 이 PC에 복제한 뒤 터미널에서 mergeguard register로 등록합니다");
        }
        String owner = parsed[0];
        String name = parsed[1];
        String tree = parsed[2];
        String origin = "https://github.com/" + owner + "/" + name;
        synchronized (lock) {
            try {
                String id = idFor(owner, name, origin);
                Path repo = reposDir.resolve(id);
                boolean fresh = !Files.exists(repo.resolve(".git"));
                if (fresh) {
                    if (Files.exists(repo)) {
                        throw new ApiException(HttpStatus.CONFLICT, "IMPORT", "받을 자리에 다른 폴더가 있습니다: " + repo + " (지우거나 옮긴 뒤 다시 시도하세요)");
                    }
                    Files.createDirectories(reposDir);
                    git(null, CLONE_SECONDS, "clone", "--quiet", "--no-recurse-submodules", remote.apply(origin), repo.toString());
                }
                sync(repo);
                Map<String, Object> out = new LinkedHashMap<>();
                out.put("id", id);
                out.put("created", fresh);
                out.put("repoDir", repo.toString());
                out.putAll(register(id, owner + "/" + name, origin, repo, folderIn(repo, tree)));
                out.put("unsupported", unsupported(repo, out));
                return out;
            } catch (IOException e) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "IMPORT", "저장소를 받는 중 파일 오류: " + e.getMessage());
            }
        }
    }

    /**
     * 사람이 붙여 넣은 글에서 소유자와 저장소 이름을 뽑는다. GitHub 저장소로 읽을 수 없으면 null.
     * 뽑은 두 이름만 git에 넘기므로, 주소에 섞인 다른 글자(로그인 정보, 옵션처럼 보이는 글)는 git에 넘어가지 않는다.
     * 셋째는 브라우저 주소의 /tree/ 뒤에 적힌 "브랜치/폴더"(없으면 null). 받은 뒤 저장소에 있는 폴더와 견주는 데만 쓴다.
     */
    static String[] parse(String rawUrl) {
        String url = rawUrl == null ? "" : rawUrl.strip();
        for (Pattern p : List.of(GITHUB, GITHUB_SSH, SHORT)) {
            Matcher m = p.matcher(url);
            if (m.matches()) {
                String name = m.group(2);
                Matcher tree = TREE.matcher(url);
                return name.equals(".") || name.equals("..") ? null
                        : new String[] {m.group(1), name, tree.find() ? tree.group(1) : null};
            }
        }
        return null;
    }

    /**
     * 주소의 /tree/ 뒤(브랜치/폴더)에서 하위 프로젝트 폴더를 고른다. 브랜치 이름에도 /가 들어가므로 실제 브랜치 이름과 견준다.
     * 폴더 안쪽까지 연 주소면 그 폴더가 든 프로젝트다. 빌드할 수 있는 폴더가 아니면 null이고, 그때는 화면에서 고른다.
     */
    private String folderIn(Path repo, String tree) {
        if (tree == null) {
            return null;
        }
        ProjectFolders folders = ProjectFolders.of(repo);
        // 주소의 %20 같은 글자는 풀지 않는다. 연결 파일의 projectDir에는 영문, 숫자, . _ - 만 쓸 수 있어 풀어야 맞는 폴더는 어차피 쓰지 못한다
        return git(repo, 30, "for-each-ref", "--format=%(refname:short)", "refs/heads/").lines()
                .filter(b -> tree.startsWith(b + "/"))
                .max(java.util.Comparator.comparingInt(String::length))
                .map(b -> folders.owner(tree.substring(b.length()).replaceAll("^/+|/+$", "") + "/")).orElse(null);
    }

    /** 이미 받아 둔 저장소를 GitHub의 지금 상태로 맞춘다. */
    public Map<String, Object> refresh(ProjectRegistry.Project p) {
        if (p.origin() == null || p.dir() == null || !p.repo().startsWith(reposDir)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT", "GitHub에서 받아 온 프로젝트가 아닙니다. 이 저장소는 직접 git pull 하세요");
        }
        synchronized (lock) {
            sync(p.repo());
        }
        return Map.of("id", p.id(), "branches", registry.branches(p));
    }

    /**
     * 원격의 모든 브랜치를 같은 이름의 로컬 브랜치로 맞춘다(점검은 로컬 브랜치 이름으로 한다).
     * 작업 폴더는 기본 브랜치의 끝을 브랜치 없이 펼쳐 둔다. 이 폴더에서 직접 고친 것이 있으면 덮어쓰지 않도록 받기 전에 확인한다.
     */
    private void sync(Path repo) {
        String dirty = git(repo, 30, "status", "--porcelain", "--untracked-files=no");
        if (!dirty.isBlank()) {
            throw new ApiException(HttpStatus.CONFLICT, "IMPORT", "받아 둔 폴더에 직접 고친 파일이 있어 새로 받지 않았습니다: " + repo
                    + " (고친 것을 되돌리거나 다른 곳에 옮긴 뒤 다시 시도하세요)");
        }
        git(repo, 30, "checkout", "--quiet", "--detach");
        git(repo, CLONE_SECONDS, "fetch", "--quiet", "--prune", "--no-tags", "--no-recurse-submodules", "origin",
                "+refs/heads/*:refs/heads/*", "+refs/heads/*:refs/remotes/origin/*");
        String head = git(repo, 30, "rev-parse", "--verify", "--quiet", "refs/remotes/origin/HEAD").strip();
        if (!head.isEmpty()) {
            git(repo, 60, "checkout", "--quiet", "--detach", head);
        }
    }

    private Map<String, Object> register(String id, String title, String origin, Path repo, String folder) throws IOException {
        Path dir = Files.createDirectories(projectsDir.resolve(id));
        Path kept = dir.resolve("adapter.json");
        Path inRepo = repo.resolve("mergeguard/adapter.json");
        Map<String, Object> out = new LinkedHashMap<>();
        String skeletonSha = null;
        Path file = dir.resolve("project.json");
        ObjectNode n = JSON.createObjectNode();
        if (Files.isRegularFile(file) && JSON.readTree(file.toFile()) instanceof ObjectNode old) {
            // 다시 받아도 AI 초안 표시와 승인 기록 같은 나머지 항목은 그대로 둔다. 지우면 승인 전의 AI 초안이 사람이 쓴 파일로 보인다.
            n = old;
            skeletonSha = old.path("skeletonSha").isString() ? old.path("skeletonSha").asString() : null;
        }
        // 규칙 파일(RepoRules)과 같이 보통 파일일 때만 가져온다
        if (Files.isRegularFile(inRepo, java.nio.file.LinkOption.NOFOLLOW_LINKS) && !Files.isSymbolicLink(inRepo.getParent())) {
            // 저장소가 연결 파일을 갖고 있으면 그것이 기준이다. 받을 때마다 다시 가져온다.
            Files.copy(inRepo, kept, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            ParseResult<Adapter> a = Adapter.parse(Files.readString(kept));
            out.put("adapter", a.ok() ? "repo" : "repo-invalid");
            skeletonSha = null;
            n.remove(List.of("adapterDraft", "adapterApproved"));
        } else if (Files.isRegularFile(kept)) {
            out.put("adapter", sha(kept).equals(skeletonSha) ? "skeleton" : "kept");
        } else {
            AdapterScaffold.Scan scan = AdapterScaffold.scan(repo, folder);
            ObjectNode skeleton = AdapterScaffold.skeleton(scan);
            if (scan.endpoints().isEmpty() || skeleton.path("observe").isEmpty()) {
                out.put("adapter", "none");
                out.put("htmlOnly", scan.htmlOnly());
                out.put("projectDirs", scan.choices());
            } else {
                Files.writeString(kept, JSON.writeValueAsString(skeleton) + "\n");
                skeletonSha = sha(kept);
                out.put("adapter", "skeleton");
                out.put("endpoints", scan.endpoints().size());
            }
        }
        out.put("adapterFile", kept.toString());
        n.put("id", id).put("domain", "custom").put("title", title)
                .put("repo", repo.toString()).put("origin", origin);
        if (skeletonSha != null) {
            n.put("skeletonSha", skeletonSha);
        } else {
            n.remove("skeletonSha");
        }
        if (folder != null) {
            n.put("projectDir", folder); // 양식이 처음 골라 둘 폴더. 점검은 연결 파일의 projectDir만 본다
        }
        JSON.writeValue(file.toFile(), n);
        return out;
    }

    private static final Pattern BUILD_FILE = Pattern.compile("(?:build|settings)\\.gradle(?:\\.kts)?|pom\\.xml|libs\\.versions\\.toml|.*\\.gradle(?:\\.kts)?");
    private static final Pattern SPRING_BOOT = Pattern.compile("spring[-.]?boot|springframework\\.boot", Pattern.CASE_INSENSITIVE);

    /**
     * 받아 온 저장소가 지금 점검할 수 있는 종류가 아니면 그 이유들. 쓸 수 있어 보이면 빈 목록.
     * 파일을 읽기만 하고 아무것도 실행하지 않는다. 화면은 이 이유를 보여 주고, 그래도 열지 지울지 사람이 고른다.
     */
    static List<String> unsupported(Path repo, Map<String, Object> registered) throws IOException {
        List<String> why = new ArrayList<>();
        boolean gradlew = Files.isRegularFile(repo.resolve("gradlew"));
        boolean maven = Files.isRegularFile(repo.resolve("pom.xml"));
        boolean gradle = Files.isRegularFile(repo.resolve("build.gradle")) || Files.isRegularFile(repo.resolve("build.gradle.kts"))
                || Files.isRegularFile(repo.resolve("settings.gradle")) || Files.isRegularFile(repo.resolve("settings.gradle.kts"));
        // 하위 폴더에만 있으면 화면의 양식에서 폴더를 고른다. 점검할 수 없는 이유가 아니다
        List<String> nested = gradlew || maven || gradle ? List.of() : projectFolders(repo);
        if (!gradlew && !maven && nested.isEmpty()) {
            why.add(gradle ? "Gradle 프로젝트인데 저장소 최상위에 Gradle Wrapper(gradlew)가 없습니다. 저장소에서 gradle wrapper를 실행해 생긴 파일을 올리면 됩니다"
                    : "저장소에 Gradle이나 Maven 빌드 파일(gradlew, pom.xml)이 없습니다. 다른 언어의 프로젝트는 아직 점검하지 못합니다");
        }
        if ((gradlew || maven || gradle || !nested.isEmpty()) && !mentionsSpringBoot(repo)) {
            why.add("빌드 파일에서 Spring Boot를 찾지 못했습니다. 지금은 Spring Boot로 만든 서버만 띄워 점검합니다");
        }
        Object html = registered.get("htmlOnly");
        if ("none".equals(registered.get("adapter")) && html instanceof Integer n && n > 0) {
            why.add("화면(HTML)을 그리는 주소만 " + n + "개 찾았습니다. 지금은 JSON을 주고받는 API만 점검합니다");
        }
        return why;
    }

    /** 저장소 맨 위에 빌드 파일이 없을 때 연결 파일의 projectDir에 적을 후보. 글에 넣을 것이라 많아도 다섯 개. */
    static List<String> projectFolders(Path repo) {
        return ProjectFolders.of(repo).sub().stream().limit(5).toList();
    }

    /** 빌드 파일 가운데 Spring Boot를 적은 것이 있는지. 여러 모듈이나 하위 폴더로 나뉜 프로젝트는 안쪽에 적혀 있다. */
    private static boolean mentionsSpringBoot(Path repo) throws IOException {
        for (String f : ProjectFolders.files(repo)) {
            Path file = repo.resolve(f);
            if (!BUILD_FILE.matcher(file.getFileName().toString()).matches() || Files.size(file) > 1_000_000) {
                continue;
            }
            try {
                if (SPRING_BOOT.matcher(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)).find()) {
                    return true;
                }
            } catch (IOException ignored) {
                // 읽지 못한 파일은 건너뛴다.
            }
        }
        return false;
    }

    /**
     * 받아 온 프로젝트를 이 PC에서 지운다: 받아 둔 저장소 폴더와 그 프로젝트의 연결 파일, 규칙. GitHub의 저장소는 건드리지 않는다.
     * 화면에서 받아 온 것만 지운다. 직접 등록한 저장소(mergeguard register)와 예제는 사람의 폴더라 지우지 않는다.
     */
    public void remove(ProjectRegistry.Project p) {
        Path repo = p.repo().toAbsolutePath().normalize();
        Path dir = p.dir() == null ? null : p.dir().toAbsolutePath().normalize();
        if (p.origin() == null || p.example() || dir == null || !repo.startsWith(reposDir) || repo.equals(reposDir)
                || !dir.startsWith(projectsDir) || dir.equals(projectsDir)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "IMPORT", "GitHub에서 받아 온 프로젝트만 화면에서 지울 수 있습니다. 직접 등록한 프로젝트는 그 프로젝트 폴더를 지우면 목록에서 빠집니다: "
                    + (dir == null ? p.id() : dir));
        }
        synchronized (lock) {
            try {
                // 등록을 먼저 지운다. 중간에 멈춰도 목록에는 남지 않고, 남은 저장소 폴더는 다시 받을 때 이어 쓴다.
                deleteTree(dir);
                deleteTree(repo);
            } catch (IOException e) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "IMPORT", "지우는 중 파일 오류: " + e.getMessage() + " (직접 지워도 됩니다: " + repo + ")");
            }
        }
    }

    private static void deleteTree(Path root) throws IOException {
        if (!Files.exists(root, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        Files.walkFileTree(root, new java.nio.file.SimpleFileVisitor<>() {
            @Override
            public java.nio.file.FileVisitResult visitFile(Path f, java.nio.file.attribute.BasicFileAttributes a) throws IOException {
                try {
                    Files.delete(f);
                } catch (java.nio.file.AccessDeniedException e) {
                    // 윈도우에서 git이 읽기 전용으로 둔 파일
                    f.toFile().setWritable(true);
                    Files.delete(f);
                }
                return java.nio.file.FileVisitResult.CONTINUE;
            }

            @Override
            public java.nio.file.FileVisitResult postVisitDirectory(Path d, IOException e) throws IOException {
                if (e != null) {
                    throw e;
                }
                Files.delete(d);
                return java.nio.file.FileVisitResult.CONTINUE;
            }
        });
    }

    /** 같은 저장소를 다시 받으면 같은 id. 이름이 겹치는 다른 저장소는 소유자를 붙인다. */
    private String idFor(String owner, String name, String origin) {
        String base = slug(name);
        String withOwner = slug(owner + "-" + name);
        List<String> tried = new ArrayList<>();
        for (String id : List.of(base, withOwner)) {
            if (!ProjectRegistry.ID.matcher(id).matches()) {
                continue;
            }
            tried.add(id);
            ProjectRegistry.Project p = registry.find(id).orElse(null);
            if (p == null ? !Files.exists(projectsDir.resolve(id)) : origin.equalsIgnoreCase(p.origin())) {
                return id;
            }
        }
        throw new ApiException(HttpStatus.CONFLICT, "IMPORT", "같은 이름의 프로젝트가 이미 있습니다: " + String.join(", ", tried)
                + " (그 프로젝트 폴더를 정리하거나, 직접 복제한 뒤 다른 id로 mergeguard register 하세요)");
    }

    private static String slug(String s) {
        String id = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^[^a-z]+|-+$", "");
        return id.length() > 40 ? id.substring(0, 40).replaceAll("-+$", "") : id;
    }

    static String sha(Path f) throws IOException {
        return RunService.sha256(Files.readAllBytes(f));
    }

    /** git을 부른다. 로그인 창과 훅을 끄고, 실패하면 사람이 읽을 이유를 붙여 던진다. */
    private String git(Path repo, int seconds, String... args) {
        List<String> cmd = new ArrayList<>(List.of("git", "-c", "core.hooksPath=/dev/null", "-c", "credential.interactive=false",
                "-c", "protocol.ext.allow=never"));
        if (repo != null) {
            cmd.add("-C");
            cmd.add(repo.toString());
        }
        cmd.addAll(List.of(args));
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
            pb.environment().put("GIT_TERMINAL_PROMPT", "0");
            pb.environment().put("GIT_ASKPASS", "true");
            pb.environment().put("GCM_INTERACTIVE", "never");
            // GitHub에 로그인했으면 그 토큰으로 받는다. 명령줄이나 저장소 설정에 남지 않게 환경 변수로만 넘긴다.
            token.get().ifPresent(t -> {
                pb.environment().put("GIT_CONFIG_COUNT", "1");
                pb.environment().put("GIT_CONFIG_KEY_0", "http.https://github.com/.extraheader");
                pb.environment().put("GIT_CONFIG_VALUE_0", "Authorization: Basic " + java.util.Base64.getEncoder()
                        .encodeToString(("x-access-token:" + t).getBytes(StandardCharsets.UTF_8)));
            });
            Process proc = pb.start();
            proc.getOutputStream().close();
            StringBuilder sb = new StringBuilder();
            Thread reader = Thread.ofVirtual().start(() -> {
                try {
                    sb.append(new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
                } catch (IOException ignored) {
                    // 프로세스를 끊으면 읽기도 끝난다.
                }
            });
            if (!proc.waitFor(seconds, TimeUnit.SECONDS)) {
                proc.destroyForcibly();
                throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "IMPORT", "저장소를 받는 데 " + seconds + "초가 넘어 멈췄습니다. 큰 저장소는 터미널에서 직접 복제한 뒤 mergeguard register로 등록하세요");
            }
            reader.join(5000);
            String outText = sb.toString();
            if (proc.exitValue() != 0 && !(args.length > 0 && args[0].equals("rev-parse"))) {
                throw explain(outText, token.get().isPresent());
            }
            return outText;
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "IMPORT", "git을 실행하지 못했습니다: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "IMPORT", "중단되었습니다");
        }
    }

    /** git이 남긴 글에서 사람이 읽을 원인 한 줄과 오류 코드를 고른다. 로그인으로 풀 수 있는 것은 IMPORT_AUTH. */
    static ApiException explain(String gitOutput, boolean loggedIn) {
        String o = gitOutput.toLowerCase(Locale.ROOT);
        if (o.contains("not found") || o.contains("could not read username") || o.contains("authentication failed") || o.contains("terminal prompts disabled")
                || o.contains("error: 403")) {
            return new ApiException(HttpStatus.BAD_GATEWAY, "IMPORT_AUTH", loggedIn
                    ? "저장소를 찾지 못했습니다. 주소가 틀렸거나, 로그인한 GitHub 계정이 볼 수 없는 저장소입니다. 조직의 비공개 저장소는 조직이 이 앱의 접근을 승인해야 보입니다"
                    : "저장소를 찾지 못했습니다. 주소가 틀렸거나 비공개 저장소입니다. 비공개 저장소는 GitHub에 로그인하면 받을 수 있습니다",
                    List.of(tail(gitOutput)));
        }
        if (o.contains("could not resolve host") || o.contains("unable to access") || o.contains("timed out")) {
            return new ApiException(HttpStatus.BAD_GATEWAY, "IMPORT", "GitHub에 연결하지 못했습니다. 인터넷 연결을 확인하세요", List.of(tail(gitOutput)));
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, "IMPORT", "저장소를 받지 못했습니다", List.of(tail(gitOutput)));
    }

    private static String tail(String s) {
        String t = s.strip();
        return t.length() > 600 ? t.substring(t.length() - 600) : t;
    }
}
