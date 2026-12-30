package mergeguard.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * 화면의 연결 파일 양식이 고를 수 있게, 저장소의 모든 브랜치에서 JSON API 주소를 찾는다.
 * 소스를 글자로만 읽고(git으로 각 브랜치 끝의 파일을 읽는다) 체크아웃, 빌드, 실행은 하지 않는다.
 *
 * 지금 체크아웃된 브랜치만 읽으면 점검할 두 브랜치가 더한 주소가 빠진다. 충돌은 바로 그 주소에서 나므로 모든 브랜치를 본다.
 * 일부 브랜치에만 있는 주소에는 그 버전을 가려낼 기능 구분(파일, 또는 파일과 그 안의 글자)을 함께 제안한다.
 */
final class AdapterScan {
    static final int MAX_BRANCHES = 20;
    static final int MAX_FILES = 400;
    /** 여러 모듈이나 하위 폴더로 나뉜 저장소도 읽도록 어느 깊이의 src/main이든 본다 */
    private static final String SOURCES = ":(glob)**/src/main/**";
    private static final String MAPPING = "(Get|Post|Put|Patch|Delete)Mapping";

    /**
     * @param branches 이 주소가 있는 브랜치
     * @param body     요청 본문의 필드(읽어 낸 경우)
     * @param feature  일부 브랜치에만 있을 때의 기능 구분 제안. 모든 브랜치에 있으면 null
     * @param projectDir 이 주소가 있는 하위 프로젝트 폴더. 저장소 맨 위의 프로젝트면 null
     */
    record Found(String method, String path, String file, List<String> branches, List<AdapterScaffold.Field> body, Feature feature, String projectDir) {
    }

    record Feature(String whenFile, String whenText) {
    }

    /**
     * @param branches    실제로 읽은 브랜치. 너무 많으면 앞의 {@link #MAX_BRANCHES}개만 읽는다
     * @param rootBuild   저장소 맨 위에서 빌드할 수 있는지
     * @param projectDirs 따로 빌드할 수 있는 하위 폴더. 맨 위에서 빌드할 수 없으면 이 가운데 하나를 연결 파일의 projectDir에 적어야 한다
     * @param projectDir  이 저장소를 불러올 때 주소에 적혀 있던 하위 폴더(…/tree/main/complete). 없으면 null
     * @param hints       앱을 띄우는 데 필요해 보이는 것(DB, 로그인, 환경 변수). 프로젝트 폴더마다 하나이고, 단서가 없으면 비어 있다
     */
    record Result(List<String> branches, List<Found> endpoints, boolean truncated, boolean rootBuild, List<String> projectDirs, String projectDir,
            List<AdapterHints> hints) {
    }

    private AdapterScan() {
    }

    static Result scan(java.nio.file.Path repo, List<String> allBranches, String hint) {
        List<String> branches = allBranches.size() > MAX_BRANCHES ? allBranches.subList(0, MAX_BRANCHES) : allBranches;
        Map<String, Found> byKey = new LinkedHashMap<>();
        Map<String, AdapterScaffold.Endpoint> sample = new LinkedHashMap<>();
        // 같은 내용의 파일은 브랜치마다 다시 읽지 않는다(대부분의 파일은 브랜치 사이에 같다)
        Map<String, List<AdapterScaffold.Endpoint>> parsed = new java.util.HashMap<>();
        Map<String, List<AdapterScaffold.Field>> bodies = new java.util.HashMap<>();
        try (GitReader git = new GitReader(repo)) {
            // 빌드 파일은 한 브랜치에만 있을 수도 있어 읽은 브랜치를 모두 합쳐 본다
            TreeSet<String> tracked = new TreeSet<>();
            branches.forEach(b -> tracked.addAll(git.list("refs/heads/" + b, ".")));
            ProjectFolders folders = ProjectFolders.of(tracked);
            for (String b : branches) {
                String ref = "refs/heads/" + b;
                List<String> files = git.grep(ref, MAPPING, SOURCES).stream()
                        .filter(f -> f.endsWith(".java") || f.endsWith(".kt")).sorted().limit(MAX_FILES).toList();
                for (String f : files) {
                    Optional<String> src = git.file(ref, f);
                    if (src.isEmpty() || src.get().length() > 1_000_000) {
                        continue;
                    }
                    List<AdapterScaffold.Endpoint> eps = parsed.computeIfAbsent(f + "\n" + src.get().hashCode() + ":" + src.get().length(), k -> {
                        List<AdapterScaffold.Endpoint> l = new ArrayList<>();
                        AdapterScaffold.parse(f, src.get(), l);
                        return l;
                    });
                    String owner = folders.owner(f);
                    for (AdapterScaffold.Endpoint e : eps) {
                        // 하위 프로젝트마다 다른 앱이라 같은 주소라도 따로 센다
                        String key = owner + "\n" + e.method() + " " + e.path();
                        Found old = byKey.get(key);
                        List<String> in = old == null ? new ArrayList<>() : new ArrayList<>(old.branches());
                        if (!in.contains(b)) {
                            in.add(b);
                        }
                        List<AdapterScaffold.Field> body = old != null && !old.body().isEmpty() ? old.body()
                                : e.bodyType() == null ? List.of()
                                : bodies.computeIfAbsent(b + "\n" + f + "\n" + e.bodyType(), k -> bodyFields(git, ref, e.bodyType(), f, src.get()));
                        byKey.put(key, new Found(e.method(), e.path(), e.file(), in, body, null, owner));
                        sample.putIfAbsent(key, e);
                    }
                }
            }
            List<Found> out = new ArrayList<>();
            for (Map.Entry<String, Found> x : byKey.entrySet()) {
                Found f = x.getValue();
                Feature feature = null;
                if (f.branches().size() < branches.size()) {
                    // 이 주소가 없는 브랜치에도 그 파일이 있으면 파일만으로는 가려낼 수 없다. 주소 표시의 글자를 함께 쓴다
                    List<String> without = branches.stream().filter(b -> !f.branches().contains(b)).toList();
                    boolean fileElsewhere = without.stream().anyMatch(b -> git.file("refs/heads/" + b, f.file()).isPresent());
                    String literal = sample.get(x.getKey()).literal();
                    boolean literalElsewhere = literal != null && without.stream()
                            .anyMatch(b -> git.file("refs/heads/" + b, f.file()).map(s -> s.contains(literal)).orElse(false));
                    if (!fileElsewhere) {
                        feature = new Feature(f.file(), null);
                    } else if (literal != null && !literalElsewhere && literal.length() <= 200) {
                        feature = new Feature(f.file(), literal);
                    }
                }
                out.add(new Found(f.method(), f.path(), f.file(), List.copyOf(new TreeSet<>(f.branches())), f.body(), feature, f.projectDir()));
            }
            return new Result(List.copyOf(branches), out, allBranches.size() > branches.size(),
                    folders.root(), folders.sub(), folders.sub().contains(hint) ? hint : null,
                    AdapterHints.of(git, branches.stream().map(b -> "refs/heads/" + b).toList(), tracked, folders));
        }
    }

    /** 두 경로가 맨 위에서부터 함께 지나는 폴더 수 */
    private static int shared(String a, String b) {
        String[] x = a.split("/");
        String[] y = b.split("/");
        int n = 0;
        while (n < x.length && n < y.length && x[n].equals(y[n])) {
            n++;
        }
        return n;
    }

    /** 본문 타입이 선언된 곳을 찾아 필드를 읽는다: 같은 파일 먼저, 없으면 그 브랜치에서 선언을 찾는다 */
    private static List<AdapterScaffold.Field> bodyFields(GitReader git, String ref, String type, String file, String src) {
        List<AdapterScaffold.Field> here = AdapterScaffold.fields(type, src);
        if (!here.isEmpty()) {
            return here;
        }
        if (!type.matches("[A-Za-z_][A-Za-z0-9_]{0,80}")) {
            return List.of();
        }
        // 여러 모듈에 같은 이름의 타입이 있으면 이 컨트롤러와 가장 가까운 폴더의 것을 먼저 본다
        for (String f : git.grep(ref, "(record|class)[[:space:]]+" + type + "([^A-Za-z0-9_]|$)", SOURCES).stream()
                .sorted(java.util.Comparator.comparingInt((String f) -> shared(f, file)).reversed()).limit(5).toList()) {
            List<AdapterScaffold.Field> l = git.file(ref, f).map(s -> AdapterScaffold.fields(type, s)).orElse(List.of());
            if (!l.isEmpty()) {
                return l;
            }
        }
        return List.of();
    }
}
