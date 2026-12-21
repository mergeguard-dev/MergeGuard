package mergeguard.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 자동 준비 때 AI에게 보여 줄 소스를 고른다. 저장소를 읽기만 하고 실행하지 않는다.
 * 두 브랜치가 바꾼 파일, 컨트롤러, 그 파일들이 이름을 부르는 클래스, 설정 파일, 빌드 파일 순서로 한도까지 담는다.
 */
final class SetupSource {
    /** AI에 보내는 소스 전체 한도(글자). */
    static final int MAX_TOTAL = 150_000;
    /** 파일 하나의 한도. 넘으면 앞부분만 보낸다. */
    static final int MAX_FILE = 24_000;
    private static final int MAX_LISTED = 4000;
    private static final Pattern SECRET = Pattern.compile(
            "(?im)^(\\s*[\\w.\\-\\[\\]\"']*(?:password|passwd|secret|token|api[-_.]?key|credential|private[-_.]?key)[\\w.\\-\\[\\]\"']*\\s*[:=]\\s*)(\\S.*)$");
    private static final String CONTROLLER = "@RestController|@Controller|Mapping\\(";
    private static final Pattern WORD = Pattern.compile("[A-Z][A-Za-z0-9_]{2,}");
    /** 이름으로 따라가 담는 파일 수의 한도. */
    private static final int MAX_FILES = 120;
    private static final List<String> BUILD_FILES = List.of("build.gradle", "build.gradle.kts", "settings.gradle", "settings.gradle.kts", "pom.xml");

    /**
     * @param text      AI에 보낼 글
     * @param files     담은 파일 수
     * @param skipped   보내지 않은 소스 파일 수(변경, 컨트롤러와 이어지지 않았거나 한도를 넘음)
     * @param addedByA  A 브랜치가 새로 만든 파일
     * @param addedByB  B 브랜치가 새로 만든 파일
     */
    record Source(String text, int files, int skipped, List<String> addedByA, List<String> addedByB) {
    }

    private SetupSource() {
    }

    static Source read(GitReader git, String a, String b) {
        String ca = git.commit(a).orElseThrow(() -> ApiException.badRequest("UNKNOWN_BRANCH", "브랜치를 찾지 못했습니다: " + a));
        String cb = git.commit(b).orElseThrow(() -> ApiException.badRequest("UNKNOWN_BRANCH", "브랜치를 찾지 못했습니다: " + b));
        String base = git.base(ca, cb).orElseThrow(() -> ApiException.badRequest("NO_UNIQUE_MERGE_BASE", "두 브랜치의 공통 조상이 하나가 아닙니다"));
        List<String> changedA = git.files(base, ca).stream().map(GitReader.FileStat::path).toList();
        List<String> changedB = git.files(base, cb).stream().map(GitReader.FileStat::path).toList();
        List<String> addedA = changedA.stream().filter(f -> git.file(base, f).isEmpty() && git.file(ca, f).isPresent()).toList();
        List<String> addedB = changedB.stream().filter(f -> git.file(base, f).isEmpty() && git.file(cb, f).isPresent()).toList();

        // 파일 내용은 고른 것만 읽는다(파일마다 git을 한 번씩 부르므로).
        Set<String> inA = new LinkedHashSet<>(git.list(ca, ".").stream().filter(SetupSource::main).limit(MAX_LISTED).toList());
        Set<String> inB = new LinkedHashSet<>(git.list(cb, ".").stream().filter(SetupSource::main).limit(MAX_LISTED).toList());
        Set<String> all = new LinkedHashSet<>(inA);
        all.addAll(inB);
        Map<String, String> content = new LinkedHashMap<>();
        List<String> order = new ArrayList<>();
        // 1. 두 브랜치가 바꾼 소스. 둘 다 바꾼 파일은 양쪽을 모두 보여 준다.
        for (String path : all) {
            if (!source(path)) {
                continue;
            }
            if (changedA.contains(path)) {
                git.file(ca, path).ifPresent(t -> content.put(path + "\u0000A", t));
            }
            if (changedB.contains(path)) {
                git.file(cb, path).ifPresent(t -> content.put(path + "\u0000B", t));
            }
        }
        order.addAll(content.keySet());
        // 2. 컨트롤러
        Set<String> controllers = new LinkedHashSet<>(git.grep(ca, CONTROLLER, "."));
        controllers.addAll(git.grep(cb, CONTROLLER, "."));
        for (String path : controllers) {
            if (main(path) && source(path) && !changedA.contains(path) && !changedB.contains(path)) {
                take(git, inA.contains(path) ? ca : cb, path, content, order);
            }
        }
        // 3. 위 파일들이 이름을 부르는 클래스(요청과 응답의 모양)
        Set<String> words = new LinkedHashSet<>();
        for (String k : order) {
            java.util.regex.Matcher m = WORD.matcher(content.get(k));
            while (m.find()) {
                words.add(m.group());
            }
        }
        int unsent = 0;
        for (String path : all) {
            if (!source(path) || content.containsKey(path + "\u0000") || changedA.contains(path) || changedB.contains(path)) {
                continue;
            }
            if (words.contains(stem(path)) && order.size() < MAX_FILES) {
                take(git, inA.contains(path) ? ca : cb, path, content, order);
            } else {
                unsent++;
            }
        }
        // 4. 설정
        for (String path : all) {
            if (config(path)) {
                take(git, inA.contains(path) ? ca : cb, path, content, order);
            }
        }

        StringBuilder out = new StringBuilder();
        out.append("<branches>\nA = ").append(a).append("\nB = ").append(b).append("\nFiles that exist only on A (new in A): ").append(addedA)
                .append("\nFiles that exist only on B (new in B): ").append(addedB)
                .append("\nFiles A changed: ").append(changedA).append("\nFiles B changed: ").append(changedB).append("\n</branches>\n");
        int files = 0;
        int dropped = 0;
        for (String k : order) {
            String body = content.get(k);
            if (config(path(k))) {
                body = SECRET.matcher(body).replaceAll("$1***");
            }
            if (body.length() > MAX_FILE) {
                body = body.substring(0, MAX_FILE) + "\n... (truncated)";
            }
            if (out.length() + body.length() > MAX_TOTAL) {
                dropped++;
                continue;
            }
            String branch = k.endsWith("\u0000A") ? "A" : k.endsWith("\u0000B") ? "B" : "both";
            out.append("\n<file path=\"").append(path(k)).append("\" from=\"").append(branch).append("\">\n").append(body).append("\n</file>\n");
            files++;
        }
        for (String f : BUILD_FILES) {
            String body = git.file(ca, f).orElse(null);
            if (body != null && out.length() + Math.min(body.length(), MAX_FILE) <= MAX_TOTAL) {
                out.append("\n<file path=\"").append(f).append("\" from=\"both\">\n").append(body.length() > MAX_FILE ? body.substring(0, MAX_FILE) : body)
                        .append("\n</file>\n");
                files++;
            }
        }
        return new Source(out.toString(), files, unsent + dropped, addedA, addedB);
    }

    private static void take(GitReader git, String commit, String path, Map<String, String> content, List<String> order) {
        git.file(commit, path).ifPresent(t -> {
            content.put(path + "\u0000", t);
            order.add(path + "\u0000");
        });
    }

    private static String path(String key) {
        return key.substring(0, key.indexOf('\u0000'));
    }

    /** 여러 모듈로 나뉜 저장소도 읽도록 어느 깊이의 src/main이든 받는다. */
    private static boolean main(String path) {
        return ("/" + path).contains("/src/main/");
    }

    private static boolean source(String path) {
        return path.endsWith(".java") || path.endsWith(".kt");
    }

    private static boolean config(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return path.contains("/resources/") && name.startsWith("application")
                && (name.endsWith(".yml") || name.endsWith(".yaml") || name.endsWith(".properties"));
    }

    private static String stem(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        return name.substring(0, name.lastIndexOf('.'));
    }
}
