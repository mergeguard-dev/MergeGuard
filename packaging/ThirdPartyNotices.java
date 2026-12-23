import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * 설치 묶음에 함께 들어가는 Java 라이브러리의 목록과 라이선스 표시를 적는다.
 *   java packaging/ThirdPartyNotices.java <서버 jar> <실행기 lib 폴더>
 * 라이선스 이름은 추측하지 않고 각 jar 안에 든 표시에서만 읽는다(MANIFEST의 Bundle-License, pom.xml의 licenses,
 * LICENSE 파일의 첫머리). 어느 것도 없으면 "jar 안에 표시 없음"이라고 적고 종료 코드 2로 끝낸다(묶음을 만들지 않게).
 * jar에 든 LICENSE와 NOTICE 파일의 원문은 같은 글을 한 번씩만 뒤에 붙인다. jar 안에 또 묶인 라이브러리의 것
 * (예: jackson-core의 FastDoubleParser-LICENSE)도 넣는다.
 * EPL처럼 소스를 받는 곳을 알려야 하는 라이선스는 그 주소도 적는다. 주소를 모르면 마찬가지로 종료 코드 2로 끝낸다.
 */
public class ThirdPartyNotices {
    record Found(String license, String from, Map<String, String> texts) {
    }

    public static void main(String[] args) throws Exception {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        Map<String, byte[]> jars = new TreeMap<>();
        try (ZipFile fat = new ZipFile(args[0])) {
            for (ZipEntry e : java.util.Collections.list(fat.entries())) {
                if (e.getName().startsWith("BOOT-INF/lib/") && e.getName().endsWith(".jar")) {
                    jars.put(e.getName().substring("BOOT-INF/lib/".length()), fat.getInputStream(e).readAllBytes());
                }
            }
        }
        try (Stream<Path> lib = Files.list(Path.of(args[1]))) {
            for (Path p : (Iterable<Path>) lib.filter(f -> f.toString().endsWith(".jar"))::iterator) {
                jars.putIfAbsent(p.getFileName().toString(), Files.readAllBytes(p));
            }
        }
        // 이 프로젝트가 만든 jar는 뺀다.
        jars.keySet().removeIf(n -> n.startsWith("mergeguard-"));

        Map<String, String> textByHash = new LinkedHashMap<>();
        Map<String, List<String>> usersByHash = new LinkedHashMap<>();
        List<String> missing = new ArrayList<>();
        List<String> sources = new ArrayList<>();
        out.println("== Java 라이브러리 (lib/mergeguard-server.jar 안의 BOOT-INF/lib, runner/lib)");
        out.println();
        for (Map.Entry<String, byte[]> jar : jars.entrySet()) {
            Found f = read(jar.getValue());
            if (f.license() == null) {
                Checked known = CHECKED.get(jar.getKey());
                String sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(jar.getValue()));
                if (known != null && known.sha256().equals(sha)) {
                    f = new Found(known.license(), CHECKED_FROM, f.texts());
                } else {
                    missing.add(jar.getKey() + (known == null ? " (확인한 표에 없는 판)" : " (확인한 파일과 sha256이 다름: " + sha + ")"));
                }
            }
            out.println(jar.getKey() + " | " + (f.license() == null ? "jar 안에 표시 없음" : f.license() + " (" + f.from() + ")"));
            if (f.license() != null && NEEDS_SOURCE.matcher(f.license()).find()) {
                String url = source(jar.getKey());
                if (url == null) {
                    missing.add(jar.getKey() + " (소스를 받는 곳을 SOURCES 표에 적어야 함: " + f.license() + ")");
                } else {
                    sources.add(jar.getKey() + " | " + url);
                }
            }
            for (Map.Entry<String, String> t : f.texts().entrySet()) {
                String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(t.getValue().replaceAll("\\s+", " ").trim().getBytes(StandardCharsets.UTF_8)));
                textByHash.putIfAbsent(hash, t.getValue());
                usersByHash.computeIfAbsent(hash, k -> new ArrayList<>()).add(jar.getKey() + ":" + t.getKey());
            }
        }
        if (!sources.isEmpty()) {
            out.println();
            out.println("== 소스 코드를 받는 곳");
            out.println("아래 라이브러리는 Eclipse Public License 2.0에 따라 고치지 않은 채로 배포한다. 소스 코드도 같은 라이선스로 아래 주소에서 받을 수 있다.");
            out.println("(The libraries below are distributed unmodified under the Eclipse Public License 2.0. Their source code is available under the same license at these addresses.)");
            out.println();
            sources.forEach(out::println);
        }
        out.println();
        out.println("== 위 jar들에 든 LICENSE, NOTICE 파일의 원문 (같은 글은 한 번만)");
        for (Map.Entry<String, String> t : textByHash.entrySet()) {
            out.println();
            out.println("---- " + String.join(", ", usersByHash.get(t.getKey())));
            out.println(t.getValue().strip());
        }
        if (!missing.isEmpty()) {
            System.err.println("라이선스 표시를 찾지 못한 jar: " + missing);
            System.exit(2);
        }
    }

    /**
     * jar 안에 라이선스 표시가 없는 라이브러리. Maven Central에 올라온 각 라이브러리의 pom.xml(또는 그 상위 pom)의
     * licenses 항목을 보고 적었다. 확인한 것은 그 판의 그 파일이므로 파일 이름(판 포함)과 sha256이 모두 같을 때만 쓴다.
     * 판이 바뀌거나 파일이 달라지면 "표시 없음"으로 남아 묶음을 만들지 않는다. 그때 새 판의 pom을 확인하고 이 표를 고친다.
     */
    record Checked(String sha256, String license) {
    }

    static final String CHECKED_FROM = "Maven Central의 pom.xml에서 확인, 2026-12-21";
    // 2026-12-22: 이 표에 있던 라이브러리(Kotlin, OkHttp, Okio, OpenTelemetry, victools)는 모두 Anthropic SDK가 끌어오던 것이라
    // SDK를 빼면서 함께 지웠다. 표시 없는 jar가 다시 들어오면 위 설명대로 확인해 여기에 적는다.
    static final Map<String, Checked> CHECKED = Map.of();

    /** 실행 파일을 나눠 줄 때 소스를 받는 곳을 함께 알리라고 하는 라이선스 */
    static final Pattern NEEDS_SOURCE = Pattern.compile("(?i)epl|eclipse|gpl|gnu\\.org|mozilla|mpl|cddl");
    /** 위 라이선스를 쓰는 라이브러리(판을 뺀 이름)의 소스 주소. %s에는 묶음에 든 판이 들어간다. 태그가 있는 것을 확인하고 적는다. */
    static final Map<String, String> SOURCES = Map.of(
            "logback-classic", "https://github.com/qos-ch/logback/tree/v_%s",
            "logback-core", "https://github.com/qos-ch/logback/tree/v_%s",
            "jakarta.annotation-api", "https://github.com/jakartaee/common-annotations-api/tree/%s");
    static final Pattern JAR_NAME = Pattern.compile("(.+?)-(\\d.*)\\.jar");

    static String source(String jarName) {
        Matcher m = JAR_NAME.matcher(jarName);
        String at = m.matches() ? SOURCES.get(m.group(1)) : null;
        return at == null ? null : at.formatted(m.group(2));
    }

    static final Pattern POM_LICENSES = Pattern.compile("<licenses>(.*?)</licenses>", Pattern.DOTALL);
    static final Pattern POM_NAME = Pattern.compile("<name>\\s*(.*?)\\s*</name>", Pattern.DOTALL);

    static Found read(byte[] jar) throws IOException {
        String bundle = null;
        String pom = null;
        String byText = null;
        String byTextFile = null;
        Map<String, String> texts = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                String name = e.getName();
                String upper = name.toUpperCase(Locale.ROOT);
                String base = upper.substring(upper.lastIndexOf('/') + 1);
                boolean top = !name.contains("/") || (upper.startsWith("META-INF/") && upper.indexOf('/', 9) < 0);
                if (name.equals("META-INF/MANIFEST.MF")) {
                    String mf = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n ", "").replace("\n ", "");
                    Matcher m = Pattern.compile("(?m)^Bundle-License:\\s*(.+)$").matcher(mf);
                    if (m.find()) {
                        bundle = m.group(1).trim();
                    }
                } else if (upper.startsWith("META-INF/MAVEN/") && base.equals("POM.XML")) {
                    Matcher l = POM_LICENSES.matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                    if (l.find()) {
                        List<String> names = new ArrayList<>();
                        Matcher n = POM_NAME.matcher(l.group(1));
                        while (n.find()) {
                            names.add(n.group(1));
                        }
                        if (!names.isEmpty()) {
                            pom = String.join(" 또는 ", names);
                        }
                    }
                } else if (!e.isDirectory() && (top || upper.startsWith("META-INF/LICENSES/"))
                        && (base.contains("LICENSE") || base.contains("LICENCE") || base.contains("NOTICE")
                                || base.startsWith("COPYING") || upper.startsWith("META-INF/LICENSES/"))
                        && !base.endsWith(".CLASS")) {
                    String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    texts.put(name, text);
                    // "무엇-LICENSE"는 jar 안에 또 묶인 라이브러리의 것이라 이 jar의 라이선스 이름으로 쓰지 않는다.
                    if (byText == null && (base.startsWith("LICENSE") || base.startsWith("LICENCE") || base.startsWith("COPYING")
                            || upper.startsWith("META-INF/LICENSES/"))) {
                        byText = kind(text);
                        byTextFile = name;
                    }
                }
            }
        }
        if (bundle != null) {
            return new Found(bundle, "MANIFEST의 Bundle-License", texts);
        }
        if (pom != null) {
            return new Found(pom, "jar 안의 pom.xml", texts);
        }
        return new Found(byText, byTextFile, texts);
    }

    /** LICENSE 파일의 첫머리로 어떤 라이선스인지 본다. 알아보지 못하면 null */
    static String kind(String text) {
        String t = text.replaceAll("\\s+", " ");
        String head = t.substring(0, Math.min(t.length(), 600));
        if (head.contains("Apache License") && head.contains("Version 2.0")) {
            return "Apache License 2.0";
        }
        if (head.contains("Eclipse Public License") && head.contains("2.0")) {
            return "Eclipse Public License 2.0";
        }
        if (head.contains("Eclipse Public License")) {
            return "Eclipse Public License";
        }
        if (head.contains("MIT License") || t.contains("Permission is hereby granted, free of charge")) {
            return "MIT License";
        }
        if (t.contains("Redistribution and use in source and binary forms")) {
            return "BSD License";
        }
        return null;
    }
}
