package mergeguard.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 설치본에 든 예제 저장소를 "예제로 써 보기"에 나오게 한다.
 * 설치 묶음에는 예제 저장소가 Git 묶음 파일(git bundle)로 들어 있다. 서버를 켤 때 아직 없는 예제만
 * 작업 폴더의 {@code data/examples/<id>}로 풀고 {@code projects/<id>/project.json}에 예제로 등록한다.
 * 네트워크를 쓰지 않고, 이미 있는 프로젝트나 폴더는 건드리지 않는다. 실패해도 서버는 그대로 켜진다.
 * 서버가 요청을 받기 전에 끝낸다. 포트가 열린 뒤에 풀면 처음 연 화면이나 첫 요청이 빈 목록을 볼 수 있다.
 * 소스 폴더에서 켤 때는 묶음 폴더 설정이 없어 아무 일도 하지 않는다(설정에 적은 실험 저장소를 쓴다).
 */
@Component
class Examples implements SmartInitializingSingleton {
    private static final JsonMapper JSON = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();
    /** 예제 풀기는 포트를 열기 전에 돈다. git이 응답하지 않아도 서버 시작을 이보다 오래 붙잡지 않는다. */
    static final long BUDGET_SECONDS = 30;
    /** 테스트가 멈춘 git을 흉내 낼 때만 바꾼다. */
    static String GIT = "git";
    private final String bundles;
    private final MergeGuardProperties props;

    Examples(@Value("${mergeguard.example-bundles:}") String bundles, MergeGuardProperties props) {
        this.bundles = bundles;
        this.props = props;
    }

    /** 모든 빈이 만들어진 뒤, 웹 서버가 포트를 열기 전에 불린다. */
    @Override
    public void afterSingletonsInstantiated() {
        if (bundles == null || bundles.isBlank()) {
            return;
        }
        if (!GitCheck.available()) {
            // Git 없이 켠 서버. 예제는 Git 저장소라 풀지 못한다. 화면이 Git이 필요하다고 알린다
            System.err.println("Git이 없어 예제를 준비하지 않았습니다. Git을 설치한 뒤 MergeGuard를 다시 시작하면 준비합니다.");
            return;
        }
        try {
            Path data = Path.of(props.dataDir() == null ? "data" : props.dataDir()).toAbsolutePath().normalize();
            Path projects = Path.of(props.projectsDir() == null ? "projects" : props.projectsDir()).toAbsolutePath().normalize();
            for (String line : install(Path.of(bundles), data.resolve("examples"), projects)) {
                System.err.println(line);
            }
        } catch (RuntimeException e) {
            // 여기서 던지면 서버가 켜지지 않는다. 예제가 없어도 서버는 쓸 수 있어야 한다.
            System.err.println("예제를 준비하지 못했습니다: " + e);
        }
    }

    /**
     * @param bundles  examples.json과 {@code <id>.bundle} 파일이 든 폴더
     * @param repos    예제 저장소를 풀 폴더
     * @param projects 프로젝트 등록 폴더
     * @return 사람이 읽을 결과 줄. 새로 한 일이나 못 한 일이 없으면 빈 목록
     */
    static List<String> install(Path bundles, Path repos, Path projects) {
        return install(bundles, repos, projects, BUDGET_SECONDS);
    }

    /** @param budgetSeconds 예제 전체에 쓸 시간. 넘으면 남은 예제는 다음에 켤 때 다시 한다. */
    static List<String> install(Path bundles, Path repos, Path projects, long budgetSeconds) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(budgetSeconds);
        List<String> out = new ArrayList<>();
        Path manifest = bundles.resolve("examples.json");
        if (!Files.isRegularFile(manifest)) {
            return out;
        }
        JsonNode list;
        try {
            list = JSON.readTree(manifest.toFile());
        } catch (RuntimeException e) {
            out.add("예제 목록을 읽지 못해 예제를 준비하지 않았습니다: " + manifest);
            return out;
        }
        for (JsonNode e : list) {
            String id = e.path("id").asString("");
            String domain = e.path("domain").asString("");
            Path bundle = bundles.resolve(id + ".bundle");
            if (!ProjectRegistry.ID.matcher(id).matches() || !ProjectRegistry.DOMAINS.contains(domain) || !Files.isRegularFile(bundle)) {
                continue;
            }
            Path dir = projects.resolve(id);
            Path repo = repos.resolve(id);
            // 같은 이름의 프로젝트나 폴더가 이미 있으면 사용자의 것일 수 있다. 덮어쓰지 않는다.
            if (Files.exists(dir) || Files.exists(repo)) {
                continue;
            }
            Path tmp = repos.resolve(id + ".tmp-" + Long.toHexString(System.nanoTime()));
            try {
                Files.createDirectories(repos);
                unpack(bundle, tmp, deadline);
                Files.move(tmp, repo);
                Files.createDirectories(dir);
                ObjectNode n = JSON.createObjectNode().put("id", id).put("domain", domain)
                        .put("title", e.path("title").asString(id)).put("repo", repo.toString()).put("example", true);
                if (e.path("pair").isArray() && e.path("pair").size() == 2) {
                    n.set("pair", e.path("pair"));
                }
                CustomProjects.replace(dir.resolve("project.json"), JSON.writeValueAsBytes(n));
                out.add("예제를 준비했습니다: " + id + " (" + repo + ")");
            } catch (TimedOut ex) {
                deleteQuietly(tmp);
                out.add("예제 " + id + "을(를) 준비하지 못했습니다: " + ex.getMessage() + " 남은 예제는 다음에 켤 때 다시 준비합니다.");
                return out;
            } catch (IOException | RuntimeException ex) {
                deleteQuietly(tmp);
                out.add("예제 " + id + "을(를) 준비하지 못했습니다: " + ex.getMessage());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                deleteQuietly(tmp);
                return out;
            }
        }
        return out;
    }

    /** 묶음 파일을 저장소로 풀고, 묶음에 든 모든 브랜치를 같은 이름의 로컬 브랜치로 만든다. 묶음 파일을 가리키는 원격은 지운다. */
    private static void unpack(Path bundle, Path target, long deadline) throws IOException, InterruptedException {
        git(deadline, null, "clone", "-q", "--no-hardlinks", bundle.toString(), target.toString());
        for (String ref : git(deadline, target, "for-each-ref", "--format=%(refname:short)", "refs/remotes/origin").split("\\R")) {
            String name = ref.startsWith("origin/") ? ref.substring("origin/".length()) : "";
            if (name.isEmpty() || name.equals("HEAD") || !ProjectRegistry.BRANCH.matcher(name).matches()) {
                continue;
            }
            if (git(deadline, target, "branch", "--list", name).isBlank()) {
                git(deadline, target, "branch", "-q", "--no-track", name, ref);
            }
        }
        git(deadline, target, "remote", "remove", "origin");
    }

    /** 시간 안에 끝나지 않은 git. 뒤의 예제도 같을 것이므로 더 시도하지 않는다. */
    static final class TimedOut extends IOException {
        TimedOut(String message) {
            super(message);
        }
    }

    private static String git(long deadline, Path repo, String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of(GIT, "-c", "core.hooksPath=/dev/null", "-c", "protocol.ext.allow=never",
                "-c", "core.autocrlf=false"));
        if (repo != null) {
            cmd.add("-C");
            cmd.add(repo.toString());
        }
        cmd.addAll(List.of(args));
        // 출력은 파일로 받는다. 파이프로 읽으면 git이 멈췄을 때 읽기에서 막혀 시간 제한이 듣지 않는다.
        Path log = Files.createTempFile("mg-example-git", ".log");
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(log.toFile());
            pb.environment().put("GIT_TERMINAL_PROMPT", "0");
            Process p = pb.start();
            p.getOutputStream().close();
            long left = deadline - System.nanoTime();
            if (left <= 0 || !p.waitFor(left, TimeUnit.NANOSECONDS)) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
                throw new TimedOut("git이 제한 시간 안에 끝나지 않았습니다.");
            }
            String text = Files.readString(log, StandardCharsets.UTF_8);
            if (p.exitValue() != 0) {
                String t = text.strip();
                throw new IOException("git " + args[0] + " 실패: " + (t.length() > 300 ? t.substring(t.length() - 300) : t));
            }
            return text;
        } finally {
            Files.deleteIfExists(log);
        }
    }

    private static void deleteQuietly(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (java.util.stream.Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                p.toFile().setWritable(true);
                Files.deleteIfExists(p);
            }
        } catch (IOException ignored) {
            // 임시 폴더가 남아도 다음에 켤 때 다른 이름으로 다시 한다.
        }
    }
}
