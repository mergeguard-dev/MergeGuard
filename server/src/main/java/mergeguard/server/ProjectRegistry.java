package mergeguard.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * 설정에 등록한 로컬 실험 저장소만 다룬다. 요청은 프로젝트 ID와 브랜치 이름만 줄 수 있고,
 * 저장소 경로·URL은 요청에서 받지 않는다. 저장소는 읽기만 한다.
 */
public final class ProjectRegistry {
    /** 옵션처럼 보이는 이름(-x), 상위 이동(..), 공백·셸 문자를 막는다. */
    static final Pattern BRANCH = Pattern.compile("^(?!.*\\.\\.)(?!.*//)(?!.*/$)[A-Za-z0-9][A-Za-z0-9._/-]{0,99}$");

    static final Pattern ID = Pattern.compile("^[a-z][a-z0-9-]{1,39}$");
    static final java.util.Set<String> DOMAINS = java.util.Set.of("notice", "booking", "custom");
    private static final tools.jackson.databind.json.JsonMapper JSON = tools.jackson.databind.json.JsonMapper.builder().build();

    /** @param dir 등록 폴더. application.yml에 적은 프로젝트는 null */
    /**
     * @param origin  GitHub에서 받아 온 프로젝트면 그 주소, 아니면 null
     * @param example 써 보기용 예제(설정에 적은 실험 저장소, example로 표시한 등록)
     */
    public record Project(String id, String domain, String title, Path repo, Path dir, List<String> pair, String origin, boolean example) {
        public boolean custom() {
            return "custom".equals(domain);
        }
    }

    private final Map<String, Project> projects = new LinkedHashMap<>();
    private final Path registered;

    public ProjectRegistry(List<MergeGuardProperties.Project> configured, Path registered) {
        this.registered = registered;
        for (MergeGuardProperties.Project p : configured) {
            if (p.id() == null || p.domain() == null || p.repo() == null) {
                throw new IllegalStateException("mergeguard.projects 항목에 id·domain·repo가 필요함: " + p);
            }
            projects.put(p.id(), new Project(p.id(), p.domain(), p.title() == null ? p.id() : p.title(),
                    Path.of(p.repo()).toAbsolutePath().normalize(), null, p.pair(), null, true));
        }
    }

    public List<Project> all() {
        Map<String, Project> all = new LinkedHashMap<>(projects);
        if (registered != null && Files.isDirectory(registered)) {
            try (java.util.stream.Stream<Path> dirs = Files.list(registered)) {
                for (Path d : dirs.sorted().toList()) {
                    Project p = read(d);
                    if (p != null) {
                        all.putIfAbsent(p.id(), p);
                    }
                }
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
        return List.copyOf(all.values());
    }

    /** 서버를 다시 켜지 않아도 새로 등록한 프로젝트가 보이도록 매번 폴더를 읽는다. 잘못된 폴더는 건너뛴다. */
    private static Project read(Path dir) {
        Path f = dir.resolve("project.json");
        if (!Files.isRegularFile(f)) {
            return null;
        }
        try {
            tools.jackson.databind.JsonNode n = JSON.readTree(f.toFile());
            String id = n.path("id").asString("");
            String domain = n.path("domain").asString("");
            if (!ID.matcher(id).matches() || !id.equals(dir.getFileName().toString()) || !DOMAINS.contains(domain)) {
                return null;
            }
            // 처음 골라 둘 브랜치 쌍(선택). 설치본의 예제가 적는다.
            List<String> pair = null;
            if (n.path("pair").isArray() && n.path("pair").size() == 2 && n.path("pair").get(0).isString() && n.path("pair").get(1).isString()) {
                pair = List.of(n.path("pair").get(0).asString(), n.path("pair").get(1).asString());
            }
            return new Project(id, domain, n.path("title").asString(id), Path.of(n.path("repo").asString()), dir, pair,
                    n.path("origin").isString() ? n.path("origin").asString() : null, n.path("example").asBoolean(false));
        } catch (RuntimeException e) {
            return null;
        }
    }

    public Optional<Project> find(String id) {
        return all().stream().filter(p -> p.id().equals(id)).findFirst();
    }

    public boolean available(Project p) {
        return Files.isDirectory(p.repo()) && !branches(p).isEmpty();
    }

    /** 화면이 처음 골라 둘 브랜치 쌍. */
    public record Pair(String a, String b) {
    }

    private static final Pattern NOT_FEATURE = Pattern.compile("^(main|master|develop|(fix|demo|mergeguard|hotfix|release)/.*)$");
    private static final int PAIR_CANDIDATES = 8;

    /**
     * 설정에 적은 쌍이 있으면 그것, 없으면 기능 브랜치 중 이름순으로 처음 나오는 "충돌 없이 합쳐지는" 두 개.
     * 고르는 데만 쓰고 실행과 판정에는 영향이 없다. 없으면 null.
     */
    public Pair suggested(Project p, List<String> branches) {
        if (p.pair() != null && p.pair().size() == 2 && branches.containsAll(p.pair())) {
            return new Pair(p.pair().get(0), p.pair().get(1));
        }
        List<String> c = branches.stream().filter(b -> !NOT_FEATURE.matcher(b).matches()).limit(PAIR_CANDIDATES).toList();
        if (c.size() < 2) {
            return null;
        }
        try (GitReader git = new GitReader(p.repo())) {
            for (int i = 0; i < c.size(); i++) {
                for (int j = i + 1; j < c.size(); j++) {
                    String a = git.commit("refs/heads/" + c.get(i)).orElse(null);
                    String b = git.commit("refs/heads/" + c.get(j)).orElse(null);
                    if (a == null || b == null) {
                        continue;
                    }
                    String base = git.base(a, b).orElse(null);
                    // 한쪽이 다른 쪽을 이미 포함하면 합칠 것이 없다.
                    if (base != null && !base.equals(a) && !base.equals(b) && git.merge(a, b).clean()) {
                        return new Pair(c.get(i), c.get(j));
                    }
                }
            }
        } catch (RuntimeException e) {
            return null; // 권장 쌍은 편의 기능이라 Git이 실패해도 목록은 보여 준다.
        }
        return null;
    }

    /** 로컬 브랜치 이름, 정렬됨. 저장소가 없거나 Git이 실패하면 빈 목록. */
    public List<String> branches(Project p) {
        if (!Files.isDirectory(p.repo()) || !GitCheck.available()) {
            return List.of();
        }
        try {
            Process proc = new ProcessBuilder("git", "-C", p.repo().toString(), "for-each-ref",
                    "--format=%(refname:short)", "refs/heads/").redirectErrorStream(false).start();
            String out = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!proc.waitFor(10, TimeUnit.SECONDS) || proc.exitValue() != 0) {
                return List.of();
            }
            return out.lines().map(String::strip).filter(s -> !s.isEmpty()).sorted().toList();
        } catch (IOException e) {
            return List.of();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        }
    }
}
