package mergeguard.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 앱을 띄우는 데 무엇이 필요한지 저장소의 빌드 파일과 설정 파일에서 읽어 낸 단서. 연결 파일 양식이 "함께 띄울 DB"와 "환경 변수"를
 * 미리 권하는 데 쓴다. 글자로만 읽고 실행하지 않으며, 권할 뿐 연결 파일에 넣는 것은 사람이 한다.
 *
 * @param projectDir 이 단서가 나온 하위 프로젝트 폴더. 저장소 맨 위의 프로젝트면 null
 * @param databases  빌드 파일에 드라이버가 적힌 DB(postgres, mysql, mariadb, mongodb, redis)
 * @param embedded   메모리 DB(H2 등)의 드라이버도 있는지. 있으면 DB 없이 뜰 수도 있다
 * @param security   Spring Security를 쓰는지. 쓰면 로그인이 필요할 가능성이 크다
 * @param env        설정 파일이 ${이름}으로 읽는 환경 변수
 */
record AdapterHints(String projectDir, List<String> databases, boolean embedded, boolean security, List<Env> env) {

    /** @param fallback 설정 파일에 적힌 기본값(${이름:기본값}). 없으면 null이고, 그러면 주지 않을 때 앱이 뜨지 못할 수 있다 */
    record Env(String name, String fallback, String file) {
    }

    private static final Pattern BUILD_FILE = Pattern.compile("(^|/)(build\\.gradle(\\.kts)?|pom\\.xml)$");
    private static final Pattern CONFIG_FILE = Pattern.compile("(^|/)src/main/resources/(config/)?(application|bootstrap)[A-Za-z0-9_.-]*\\.(properties|ya?ml)$");
    /** 드라이버나 스타터의 이름 → DB 종류. 빌드 파일에 이 글자가 있으면 그 DB를 쓰는 것으로 본다 */
    private static final Map<String, String> DRIVERS = new LinkedHashMap<>();
    static {
        DRIVERS.put("org.postgresql", "postgres");
        DRIVERS.put("mysql-connector", "mysql");
        DRIVERS.put("com.mysql", "mysql");
        DRIVERS.put("mariadb-java-client", "mariadb");
        DRIVERS.put("data-mongodb", "mongodb");
        DRIVERS.put("mongodb-driver", "mongodb");
        DRIVERS.put("data-redis", "redis");
    }
    private static final List<String> EMBEDDED = List.of("com.h2database", "org.hsqldb", "org.apache.derby", "sqlite-jdbc");
    /** ${NAME} 또는 ${NAME:기본값}. 대문자 이름만 환경 변수로 본다(소문자 점 이름은 다른 설정 값을 가리킨다) */
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([A-Z][A-Z0-9_]{0,60})(?::([^}\\n]{0,200}))?}");
    private static final int MAX_ENV = 40;
    private static final int MAX_FILE = 300_000;

    /**
     * @param tracked 읽은 브랜치들에 있는 파일 경로
     * @param refs    읽을 브랜치(refs/heads/…)
     */
    static List<AdapterHints> of(GitReader git, List<String> refs, TreeSet<String> tracked, ProjectFolders folders) {
        Map<String, TreeSet<String>> dbs = new TreeMap<>();
        Map<String, boolean[]> flags = new TreeMap<>();
        Map<String, Map<String, Env>> envs = new TreeMap<>();
        List<String> files = tracked.stream().filter(f -> !("/" + f).contains("/src/test/")
                && (BUILD_FILE.matcher(f).find() && !("/" + f).contains("/src/") || CONFIG_FILE.matcher(f).find())).limit(200).toList();
        for (String f : files) {
            String owner = folders.owner(f);
            String key = owner == null ? "" : owner;
            for (String ref : refs) {
                String text = git.file(ref, f).orElse(null);
                if (text == null || text.length() > MAX_FILE) {
                    continue;
                }
                if (BUILD_FILE.matcher(f).find()) {
                    DRIVERS.forEach((word, db) -> {
                        if (text.contains(word)) {
                            dbs.computeIfAbsent(key, k -> new TreeSet<>()).add(db);
                        }
                    });
                    boolean[] flag = flags.computeIfAbsent(key, k -> new boolean[2]);
                    flag[0] |= EMBEDDED.stream().anyMatch(text::contains);
                    flag[1] |= text.contains("spring-boot-starter-security") || text.contains("spring-security-");
                } else {
                    Map<String, Env> found = envs.computeIfAbsent(key, k -> new LinkedHashMap<>());
                    Matcher m = PLACEHOLDER.matcher(text);
                    while (m.find() && found.size() < MAX_ENV) {
                        Env old = found.get(m.group(1));
                        // 한 곳에서라도 기본값 없이 읽으면 꼭 줘야 하는 값이다
                        if (old == null || old.fallback() != null && m.group(2) == null) {
                            found.put(m.group(1), new Env(m.group(1), m.group(2), f));
                        }
                    }
                }
            }
        }
        TreeSet<String> keys = new TreeSet<>(dbs.keySet());
        keys.addAll(flags.keySet());
        keys.addAll(envs.keySet());
        List<AdapterHints> out = new ArrayList<>();
        for (String k : keys) {
            boolean[] flag = flags.getOrDefault(k, new boolean[2]);
            AdapterHints h = new AdapterHints(k.isEmpty() ? null : k, List.copyOf(dbs.getOrDefault(k, new TreeSet<>())), flag[0], flag[1],
                    List.copyOf(envs.getOrDefault(k, Map.of()).values()));
            if (!h.databases().isEmpty() || h.security() || !h.env().isEmpty()) {
                out.add(h);
            }
        }
        return out;
    }
}
