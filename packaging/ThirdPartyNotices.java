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
 * jar에 든 LICENSE와 NOTICE 파일의 원문은 같은 글을 한 번씩만 뒤에 붙인다.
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
            for (Map.Entry<String, String> t : f.texts().entrySet()) {
                String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                        .digest(t.getValue().replaceAll("\\s+", " ").trim().getBytes(StandardCharsets.UTF_8)));
                textByHash.putIfAbsent(hash, t.getValue());
                usersByHash.computeIfAbsent(hash, k -> new ArrayList<>()).add(jar.getKey() + ":" + t.getKey());
            }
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
    static final Map<String, Checked> CHECKED = Map.ofEntries(
            Map.entry("jsonschema-generator-4.38.0.jar", new Checked("ade4aeb301db4028ac6bcba016c31405677e37aae6eebaf13c99de3fdb3531b4", "The Apache License, Version 2.0")),
            Map.entry("jsonschema-module-jackson-4.38.0.jar", new Checked("36fbd3f1c27379c3ba8420ac2cb0b42411f7bc3b3df8bdd11d8d7e024a1c28ca", "The Apache License, Version 2.0")),
            Map.entry("jsonschema-module-swagger-2-4.38.0.jar", new Checked("b76c0df657bcf88cca46d7ad540938552e10127a7c28d2136f62b631666997c1", "The Apache License, Version 2.0")),
            Map.entry("kotlin-reflect-2.4.21.jar", new Checked("7c9e8bda3cafa85b65692065acd22578b2843292b4e4baa8361bdc9175746e88", "Apache-2.0")),
            Map.entry("kotlin-stdlib-2.4.21.jar", new Checked("bd8250210584cb659847dce9cda660f8e9906e5def7fbebcea93dc6dcb6a88a3", "Apache-2.0")),
            Map.entry("kotlin-stdlib-jdk7-2.4.21.jar", new Checked("6fce867d4c24c92a8b64c966317d3ac1d4b787a00e1aa6d2b76b1cedd3a0c082", "Apache-2.0")),
            Map.entry("kotlin-stdlib-jdk8-2.4.21.jar", new Checked("eb83cbc07ee68fcd5f229b2ed1d66c7a0175c56ac1dca1457cce4b1702004259", "Apache-2.0")),
            Map.entry("okhttp-4.12.0.jar", new Checked("b1050081b14bb7a3a7e55a4d3ef01b5dcfabc453b4573a4fc019767191d5f4e0", "The Apache Software License, Version 2.0")),
            Map.entry("okio-jvm-3.6.0.jar", new Checked("67543f0736fc422ae927ed0e504b98bc5e269fda0d3500579337cb713da28412", "The Apache Software License, Version 2.0")),
            Map.entry("opentelemetry-api-1.68.0.jar", new Checked("921398d19e2723a356a4e86442daa8e7cb3d8edd84e97e44f5e34807e9b46c2a", "The Apache License, Version 2.0")),
            Map.entry("opentelemetry-common-1.68.0.jar", new Checked("c69addeb5de9c96c4ca036ed6935f21c12949032d2798698d76c5931f2b4bc2a", "The Apache License, Version 2.0")),
            Map.entry("opentelemetry-context-1.68.0.jar", new Checked("9ca2a322fbe6736c610086e2fecec8d292daca6fd755bd5670f751bb373c2b70", "The Apache License, Version 2.0")));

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
                        && (base.startsWith("LICENSE") || base.startsWith("LICENCE") || base.startsWith("NOTICE")
                                || base.startsWith("COPYING") || upper.startsWith("META-INF/LICENSES/"))
                        && !base.endsWith(".CLASS")) {
                    String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                    texts.put(name, text);
                    if (byText == null && !base.startsWith("NOTICE")) {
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
