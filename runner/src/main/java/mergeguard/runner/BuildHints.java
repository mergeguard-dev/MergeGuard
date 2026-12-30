package mergeguard.runner;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 빌드 로그와 앱 로그에서 흔한 실패를 알아보고, 사용자가 다음에 할 일을 한 줄씩 돌려준다.
 * 판정에는 쓰지 않는다. 연결 시험과 점검 기록의 설명에만 붙인다. 알아보지 못하면 빈 목록이다.
 */
final class BuildHints {
    private record Hint(Pattern when, String what) {
    }

    private static Hint hint(String regex, String what) {
        return new Hint(Pattern.compile(regex, Pattern.CASE_INSENSITIVE), what);
    }

    private static final List<Hint> BUILD = List.of(
            hint("invalid (source|target) release|release version \\d+ not supported|unsupported class file major version"
                    + "|cannot find a java installation|no matching toolchains|toolchain.*(could not|no) .*(found|matching)|requires java \\d+",
                    "이 저장소는 이 PC와 다른 Java 판을 요구합니다. build.gradle의 toolchain이나 pom.xml의 java.version에 적힌 판의 JDK를 설치한 뒤 다시 시험하세요"),
            hint("compilation error|compilation failed|compileJava FAILED|compileKotlin FAILED|error: cannot find symbol",
                    "그 브랜치의 코드가 컴파일되지 않습니다. IDE에서 그 브랜치를 열어 컴파일 오류부터 고치세요"),
            hint("there were failing tests|there are test failures|tests run: \\d+, failures: [1-9]|> task :\\S*test FAILED",
                    "팀 테스트가 실패했습니다. 테스트와 상관없이 동작만 보려면 연결 파일에 \"runTests\": false 를 적으세요"),
            hint("could not resolve|could not get '|could not transfer artifact|could not download|unknownhostexception"
                    + "|pkix path building failed|connection timed out|failed to read artifact descriptor",
                    "의존성을 받지 못했습니다. 인터넷 연결을 확인하고 한 번 더 시험하세요. 회사 프록시나 사내 저장소를 쓰면 ~/.gradle/gradle.properties 또는 ~/.m2/settings.xml에 그 설정을 적어 둡니다"),
            hint("mvn: (command )?not found|cannot run program \"mvn\"|'mvn' is not recognized|mvn: no such file",
                    "Maven Wrapper(mvnw)가 없어 이 PC의 mvn으로 빌드하려 했지만 mvn이 없습니다. Maven을 설치하거나 저장소에 Maven Wrapper를 더하세요(mvn wrapper:wrapper)"),
            hint("could not locate the maven launcher jar|maven distribution '[^']*' (contains too many|does not contain any)"
                    + "|at org\\.apache\\.maven\\.wrapper\\.Installer\\.(unzip|deleteDir)|cannot exec \\S*wrapper/dists/",
                    "mvnw가 이 PC에 받아 둔 Maven이 깨져 있습니다. 홈 폴더의 .m2/wrapper/dists에서 이 저장소가 쓰는 Maven 판의 폴더(이름이 apache-maven-으로 시작)를 지우고 다시 시험하세요. 지우면 다음 빌드 때 새로 받습니다"),
            hint("outofmemoryerror|java heap space|gc overhead limit exceeded",
                    "빌드하다 메모리가 모자랐습니다. 다른 프로그램을 닫고 다시 시험하거나, 저장소의 gradle.properties나 .mvn/jvm.config에 적힌 메모리 설정을 줄이세요"));

    private static final List<Hint> APP = List.of(
            hint("failed to configure a datasource|communications link failure|connection to \\S+ refused|could not connect to server"
                    + "|unable to obtain connection from database|hikaripool-\\d+ - exception during pool initialization",
                    "앱이 DB에 연결하지 못했습니다. 연결 파일의 services에 DB를 적거나(Docker 필요), 메모리 DB(H2)를 쓰는 시험용 프로필을 만들어 연결 파일의 profile에 적으세요"),
            hint("unsupportedclassversionerror|has been compiled by a more recent version of the java runtime",
                    "앱이 이 PC의 Java보다 새 판으로 빌드됐습니다. 그 판의 JDK를 설치하거나 저장소의 Java 판을 이 PC에 맞추세요"),
            hint("port \\d+ was already in use|address already in use",
                    "앱이 쓰려는 포트를 다른 프로그램이 쓰고 있습니다. application.properties에 server.port를 고정해 두었다면 지우거나, 그 포트를 쓰는 프로그램을 끄세요"),
            hint("no main manifest attribute|could not find or load main class",
                    "고른 jar가 실행용이 아닙니다. 연결 파일의 artifact에 실행할 jar의 경로(예: app/build/libs/app.jar)를 적으세요"),
            hint("required a bean of type|could not resolve placeholder|binding to target .* failed|application failed to start",
                    "앱이 켜지는 데 필요한 설정이 없습니다. 앱 로그의 Description과 Action을 보고, 외부 API 키 같은 값이 필요하면 가짜 값을 쓰는 시험용 프로필을 만들어 연결 파일의 profile에 적으세요"));

    /** 저장소 서버가 잠깐 거절했거나 연결이 끊겨 의존성을 받지 못한 것. 다시 하면 될 수 있고, 코드가 틀려서 생긴 실패가 아니다. */
    private static final Pattern TRANSIENT = Pattern.compile("status code:? ?(429|50[0234])\\b|\\b(429|503) (too many requests|service unavailable)"
            + "|too many requests|unknownhostexception|connection (timed out|reset)|read timed out|connect timed out"
            + "|temporary failure in name resolution|premature end of|remote host terminated the handshake", Pattern.CASE_INSENSITIVE);
    /** 내려받기 줄에서만 찾는다. 테스트가 찍은 "connection reset" 같은 글을 내려받기 실패로 읽지 않게 한다. */
    private static final Pattern DOWNLOAD = Pattern.compile("could not (resolve|get|transfer|download|head)|failed to (read artifact descriptor|collect dependencies)"
            + "|could not (find|determine) artifact|resolving dependencies|\\.(pom|jar|module|zip)\\b|https?://", Pattern.CASE_INSENSITIVE);
    private static final Pattern PLACEHOLDER = Pattern.compile("Could not resolve placeholder '([^']{1,120})'");
    private static final Pattern PROPERTY = Pattern.compile("^\\s*Property: ([A-Za-z0-9_.\\[\\]-]{1,120})\\s*$", Pattern.MULTILINE);
    private static final Pattern ENV = Pattern.compile("(?:environment variable|env(?:ironment)? var)[ :'\"]+([A-Z][A-Z0-9_]{1,60})\\b[^\\n]{0,40}(?:not set|missing|required|is not defined)"
            + "|(?:missing|required) environment variable[ :'\"]+([A-Z][A-Z0-9_]{1,60})", Pattern.CASE_INSENSITIVE);

    private BuildHints() {
    }

    /** 빌드가 내려받기 거절(429)이나 끊긴 연결처럼 잠깐의 일로 실패했는지. */
    static boolean transientDownload(String log) {
        if (log == null) {
            return false;
        }
        String[] lines = log.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            if (TRANSIENT.matcher(lines[i]).find()) {
                // Gradle과 Maven은 주소와 원인을 서로 다른 줄에 찍는다. 앞뒤 몇 줄 안에 내려받기 줄이 있어야 한다
                for (int j = Math.max(0, i - 4); j <= Math.min(lines.length - 1, i + 2); j++) {
                    if (DOWNLOAD.matcher(lines[j]).find()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** 앱 로그에 이름이 찍힌, 없어서 켜지지 못한 설정. 찾지 못하면 빈 목록이다. */
    static List<String> missingSettings(String log) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        if (log != null) {
            for (Pattern p : List.of(PLACEHOLDER, PROPERTY, ENV)) {
                java.util.regex.Matcher m = p.matcher(log);
                while (m.find() && out.size() < 8) {
                    String name = m.group(1) != null ? m.group(1) : m.group(2);
                    // ${app.key:기본값}의 기본값은 뺀다
                    out.add(name.replaceAll(":.*$", ""));
                }
            }
        }
        return List.copyOf(out);
    }

    /** Spring Boot가 설정 이름을 읽는 환경 변수 이름(app.api-key → APP_APIKEY). 이미 환경 변수 이름이면 그대로다. */
    static String envName(String setting) {
        return setting.replaceAll("[-\\[\\]]", "").replace('.', '_').toUpperCase(java.util.Locale.ROOT);
    }

    /** 빌드 로그에서 알아본 다음 할 일. */
    static List<String> build(String log) {
        return match(BUILD, log);
    }

    /** 앱 로그에서 알아본 다음 할 일. */
    static List<String> app(String log) {
        List<String> out = match(APP, log);
        List<String> missing = missingSettings(log);
        if (!missing.isEmpty()) {
            out.add(0, "앱 로그에 따르면 설정 " + String.join(", ", missing) + "이(가) 없어 앱이 켜지지 못했습니다. 연결 파일의 env에 환경 변수 "
                    + String.join(", ", missing.stream().map(BuildHints::envName).distinct().toList()) + "(으)로 시험용 값을 넣으세요");
        }
        // 마지막 것은 Spring Boot가 켜지다 멈추면 늘 찍는 문장이라, 더 구체적인 것을 찾았으면 뺀다.
        String generic = APP.get(APP.size() - 1).what();
        if (out.size() > 1) {
            out.remove(generic);
        }
        return out;
    }

    private static List<String> match(List<Hint> hints, String log) {
        List<String> out = new ArrayList<>();
        if (log == null || log.isBlank()) {
            return out;
        }
        for (Hint h : hints) {
            if (h.when().matcher(log).find()) {
                out.add(h.what());
            }
        }
        return out;
    }
}
