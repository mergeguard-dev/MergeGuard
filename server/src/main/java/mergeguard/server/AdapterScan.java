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
    private static final String ROOT = "src/main";

    /**
     * @param branches 이 주소가 있는 브랜치
     * @param body     요청 본문의 필드(읽어 낸 경우)
     * @param feature  일부 브랜치에만 있을 때의 기능 구분 제안. 모든 브랜치에 있으면 null
     */
    record Found(String method, String path, String file, List<String> branches, List<AdapterScaffold.Field> body, Feature feature) {
    }

    record Feature(String whenFile, String whenText) {
    }

    /** @param branches 실제로 읽은 브랜치. 너무 많으면 앞의 {@link #MAX_BRANCHES}개만 읽는다 */
    record Result(List<String> branches, List<Found> endpoints, boolean truncated) {
    }

    private AdapterScan() {
    }

    static Result scan(java.nio.file.Path repo, List<String> allBranches) {
        List<String> branches = allBranches.size() > MAX_BRANCHES ? allBranches.subList(0, MAX_BRANCHES) : allBranches;
        Map<String, Found> byKey = new LinkedHashMap<>();
        Map<String, AdapterScaffold.Endpoint> sample = new LinkedHashMap<>();
        // 같은 내용의 파일은 브랜치마다 다시 읽지 않는다(대부분의 파일은 브랜치 사이에 같다)
        Map<String, List<AdapterScaffold.Endpoint>> parsed = new java.util.HashMap<>();
        Map<String, List<AdapterScaffold.Field>> bodies = new java.util.HashMap<>();
        try (GitReader git = new GitReader(repo)) {
            for (String b : branches) {
                String ref = "refs/heads/" + b;
                List<String> files = git.grep(ref, "Mapping", ROOT).stream()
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
                    for (AdapterScaffold.Endpoint e : eps) {
                        String key = e.method() + " " + e.path();
                        Found old = byKey.get(key);
                        List<String> in = old == null ? new ArrayList<>() : new ArrayList<>(old.branches());
                        if (!in.contains(b)) {
                            in.add(b);
                        }
                        List<AdapterScaffold.Field> body = old != null && !old.body().isEmpty() ? old.body()
                                : e.bodyType() == null ? List.of()
                                : bodies.computeIfAbsent(b + "\n" + e.bodyType(), k -> bodyFields(git, ref, e.bodyType(), f, src.get()));
                        byKey.put(key, new Found(e.method(), e.path(), e.file(), in, body, null));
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
                out.add(new Found(f.method(), f.path(), f.file(), List.copyOf(new TreeSet<>(f.branches())), f.body(), feature));
            }
            return new Result(List.copyOf(branches), out, allBranches.size() > branches.size());
        }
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
        for (String f : git.grep(ref, "(record|class)[[:space:]]+" + type + "([^A-Za-z0-9_]|$)", ROOT).stream().limit(5).toList()) {
            List<AdapterScaffold.Field> l = git.file(ref, f).map(s -> AdapterScaffold.fields(type, s)).orElse(List.of());
            if (!l.isEmpty()) {
                return l;
            }
        }
        return List.of();
    }
}
