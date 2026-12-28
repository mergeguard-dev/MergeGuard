package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/**
 * 오류 안내가 빠지지 않게 지킨다.
 * 서버, 실행기, 판정기, 입력 생성기의 소스에서 대문자 글자 상수를 모두 모아,
 * 안내(guides.json)에도 없고 "오류 코드가 아님" 목록에도 없는 것이 하나라도 있으면 실패한다.
 */
class GuidesTest {
    static final List<Path> SOURCES = List.of(Path.of("src/main/java"), Path.of("../runner/src/main/java"),
            Path.of("../backend/src/main/java"), Path.of("../inputgen/src/main/java"));

    /** "CODE" 또는 "CODE: " 꼴의 글자 상수. JSON 글 안에 \\"CODE\\"로 적은 것도 센다 */
    static final Pattern LITERAL = Pattern.compile("(?<![\\w$])\\\\?\"([A-Z][A-Z0-9]*(?:_[A-Z0-9]+)*)(?::\\s?)?\\\\?\"");

    /** 대문자로 쓰지만 사용자가 만나는 오류가 아닌 것. 새 대문자 상수가 오류 코드가 아니라면 여기에 이유와 함께 넣는다 */
    static final Set<String> NOT_ERRORS = Set.of(
            // HTTP 메서드, 표준 이름
            "GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "UTC", "S256",
            // 직접 켜는 모델 실행기에 넘기는 환경 변수 이름
            "OLLAMA_HOST",
            // 점검 컨테이너에서 빼거나 남기는 리눅스 권한(capability) 이름 (runner Isolation)
            "ALL", "CHOWN", "DAC_OVERRIDE", "FOWNER", "SETGID", "SETUID",
            // mvnw가 Maven을 받아 두는 폴더를 바꾸는 환경 변수 이름
            "MAVEN_USER_HOME",
            // 켜려던 포트를 읽는 Spring의 환경 변수 이름
            "SERVER_PORT",
            // 서버가 내는 규칙 후보의 id 끝부분(RuleOptions)
            "NOT_ABOVE_INITIAL", "NOT_NEGATIVE",
            // 네 버전과 판정 결과, 실행 상태 (오류가 아니라 결과다)
            "BASE", "MERGED", "FIXED", "PASS", "PASSED", "VIOLATION", "INCONCLUSIVE", "MERGE_ONLY", "FAILED", "NOT_RUN", "SKIPPED", "NOT_SENT", "VALID",
            // 재실행 비교에 쓰는 표식
            "FIXED_ONLY",
            // 예제 도메인의 요청 종류와 응답, 입력 생성기의 분류
            "BOOK", "EXTEND", "CANCEL", "RETURN", "LOST", "ACCEPTED", "REJECTED", "ERROR", "EXISTING", "NEW", "DEPARTMENT", "KEYWORD",
            "POSITIVE", "NEGATIVE", "NORMAL", "CONFLICT",
            // 규칙 id (위반은 오류가 아니라 찾으려던 결과다)
            "NOTICE_DUPLICATE", "NOTICE_MISSING", "NOTICE_NON_TARGET", "BOOKING_OVERLAP", "BOOKING_RESPONSE", "BOOKING_STATE",
            "COPIES_NOT_ABOVE_INITIAL", "N01", "R01", "S01",
            // 환경 변수와 파일 이름
            "PATH", "HOME", "CLASSPATH", "LC_ALL", "LD_PRELOAD", "LD_LIBRARY_PATH", "JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "GCM_INTERACTIVE", "VERSION");
    static final List<String> NOT_ERROR_PREFIXES = List.of("GIT_", "MERGEGUARD_");

    static Set<String> literals() throws IOException {
        Set<String> found = new TreeSet<>();
        for (Path root : SOURCES) {
            assertTrue(Files.isDirectory(root), "소스 폴더가 없습니다: " + root.toAbsolutePath());
            try (Stream<Path> files = Files.walk(root)) {
                for (Path f : (Iterable<Path>) files.filter(p -> p.toString().endsWith(".java"))::iterator) {
                    Matcher m = LITERAL.matcher(Files.readString(f));
                    while (m.find()) {
                        if (m.group(1).length() >= 3) {
                            found.add(m.group(1));
                        }
                    }
                }
            }
        }
        // 글자 상수가 아니라 열거형 이름으로 나가는 관측 상태
        for (mergeguard.verdict.ObservationStatus s : mergeguard.verdict.ObservationStatus.values()) {
            if (s != mergeguard.verdict.ObservationStatus.OK) {
                found.add(s.name());
            }
        }
        return found;
    }

    static boolean notError(String code) {
        return NOT_ERRORS.contains(code) || NOT_ERROR_PREFIXES.stream().anyMatch(code::startsWith);
    }

    @Test
    void 소스에_있는_오류_코드에는_안내가_빠짐없이_있다() throws IOException {
        Set<String> missing = new TreeSet<>();
        for (String code : literals()) {
            if (!notError(code) && Guides.find(code) == null) {
                missing.add(code);
            }
        }
        assertEquals(Set.of(), missing, "안내가 없는 코드가 있습니다. server/src/main/resources/guides.json에 원인과 할 일을 적으세요. "
                + "오류 코드가 아니라면 GuidesTest.NOT_ERRORS에 넣으세요");
    }

    @Test
    void 안내만_남고_코드는_사라진_것이_없다() throws IOException {
        Set<String> used = literals();
        Set<String> stale = new TreeSet<>();
        for (String code : Guides.codes()) {
            String kind = Guides.find(code).path("kind").asString();
            // start와 web 안내는 시작 스크립트와 화면에서 쓴다. 아래 테스트가 따로 대조한다
            if ((kind.equals("api") || kind.equals("run")) && !used.contains(code)) {
                stale.add(code);
            }
        }
        assertEquals(Set.of(), stale, "소스에서 더는 쓰지 않는 코드의 안내입니다. guides.json에서 지우세요");
    }

    /** 화면 소스(테스트 파일 제외)를 이어 붙인 글 */
    static String webSources() throws IOException {
        Path root = Path.of("../web/src");
        assertTrue(Files.isDirectory(root), "화면 소스 폴더가 없습니다: " + root.toAbsolutePath());
        StringBuilder all = new StringBuilder();
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : (Iterable<Path>) files.filter(p -> p.toString().matches(".*\\.tsx?$") && !p.toString().contains(".test."))::iterator) {
                all.append(Files.readString(f)).append('\n');
            }
        }
        return all.toString();
    }

    static boolean names(String text, String code) {
        return Pattern.compile("(?<![A-Z0-9_])" + Pattern.quote(code) + "(?![A-Z0-9_])").matcher(text).find();
    }

    @Test
    void 화면과_시작용_안내도_쓰는_곳이_있다() throws IOException {
        // web 안내는 화면 소스가, start 안내는 서버 소스나 두 시작 스크립트(맥·리눅스용과 윈도우용) 모두가 그 코드를 적고 있어야 한다.
        String web = webSources();
        Set<String> server = literals();
        String sh = Files.readString(Path.of("../packaging/mergeguard"));
        String ps1 = Files.readString(Path.of("../packaging/mergeguard.ps1"));
        Set<String> stale = new TreeSet<>();
        int checked = 0;
        for (String code : Guides.codes()) {
            String kind = Guides.find(code).path("kind").asString();
            if (kind.equals("web")) {
                checked++;
                if (!names(web, code)) {
                    stale.add(code + " (화면 소스에 없음)");
                }
            } else if (kind.equals("start")) {
                checked++;
                if (!server.contains(code) && !(names(sh, code) && names(ps1, code))) {
                    stale.add(code + " (서버 소스에도, 두 시작 스크립트 모두에도 없음)");
                }
            }
        }
        assertTrue(checked > 0, "화면과 시작용 안내가 하나도 없습니다. 종류 이름이 바뀌었는지 보세요");
        assertEquals(Set.of(), stale, "쓰는 곳이 없는 안내입니다. guides.json에서 지우거나, 그 상황에서 코드를 적도록 고치세요");
    }

    @Test
    void 안내의_종류는_네_가지이고_모든_안내가_어느_대조에든_들어간다() {
        // 종류가 늘면 위 두 대조 가운데 하나에 넣어야 한다. 빠진 채로 두지 않도록 여기서 막는다
        for (String code : Guides.codes()) {
            assertTrue(Set.of("api", "run", "web", "start").contains(Guides.find(code).path("kind").asString()), code);
        }
    }

    @Test
    void 안내는_코드마다_원인과_할_일을_갖추고_바로_가기는_정해진_곳만_가리킨다() {
        assertTrue(Guides.codes().size() > 70, "안내 수: " + Guides.codes().size());
        Set<String> targets = Set.of("settings", "home", "project", "new", "retry");
        for (String code : Guides.codes()) {
            JsonNode g = Guides.find(code);
            assertTrue(code.matches("[A-Z][A-Z0-9_]+"), code);
            assertTrue(Set.of("api", "run", "start", "web").contains(g.path("kind").asString()), code);
            assertTrue(g.path("cause").asString().length() > 10, code);
            assertTrue(g.path("steps").size() > 0, code);
            g.path("steps").forEach(s -> assertFalse(s.asString().isBlank(), code));
            g.path("stepsByOs").propertyNames().forEach(os -> assertTrue(Set.of("mac", "windows", "linux").contains(os), code + " " + os));
            if (g.has("action")) {
                JsonNode a = g.path("action");
                assertFalse(a.path("label").asString().isBlank(), code);
                assertTrue(a.has("href") ? a.path("href").asString().startsWith("https://") : targets.contains(a.path("to").asString()), code);
            }
        }
        // 켜기 전에 만나는 것들은 화면이 없을 때도 읽을 수 있어야 한다
        for (String code : List.of("START_JAVA_MISSING", "START_PORT_IN_USE", "START_DOCKER_OFF", "START_SERVER_UNREACHABLE")) {
            assertTrue(Guides.find(code) != null, code);
        }
    }

    @Test
    void 운영체제에_맞는_할_일을_골라_터미널에_적는다() {
        List<String> win = Guides.lines("START_PORT_IN_USE", "windows");
        List<String> mac = Guides.lines("START_PORT_IN_USE", "mac");
        assertTrue(win.get(0).startsWith("왜 생겼나: "), win.toString());
        assertTrue(win.stream().anyMatch(l -> l.contains("netstat -ano")), win.toString());
        assertTrue(mac.stream().anyMatch(l -> l.contains("lsof")), mac.toString());
        assertFalse(mac.stream().anyMatch(l -> l.contains("netstat")), mac.toString());
        assertTrue(Guides.lines("ISOLATION_UNAVAILABLE", "linux").stream().anyMatch(l -> l.contains("https://www.docker.com/")));
        assertEquals(List.of(), Guides.lines("NEVER_SEEN", "mac"));
    }

    @Test
    void 터미널_명령은_오류_아래에_그_코드의_안내를_붙인다(@org.junit.jupiter.api.io.TempDir Path tmp) {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        Cli cli = new Cli(tmp, tmp, "http://127.0.0.1:1", new PrintStream(buf, true, StandardCharsets.UTF_8));
        String out;
        // 저장소가 아닌 폴더를 등록하려 하면 등록 오류의 안내가 붙는다
        int reg = cli.run(new String[] {"register", "shop", "nowhere"}, null);
        out = buf.toString(StandardCharsets.UTF_8);
        assertEquals(1, reg, out);
        assertTrue(out.contains("왜 생겼나: 터미널에서 저장소를 등록하지 못했습니다"), out);
        assertTrue(out.contains("http://127.0.0.1:1/#/help/errors/REGISTER"), out);
    }

    @Test
    void 안내의_포트는_켜려던_포트로_채운다() {
        List<String> busy = Guides.lines("START_PORT_IN_USE", "mac", "8090");
        assertTrue(busy.get(0).contains("8090 포트를"), busy.toString());
        assertTrue(busy.stream().anyMatch(l -> l.contains("http://127.0.0.1:8090")), busy.toString());
        assertTrue(busy.stream().anyMatch(l -> l.contains("--server.port=8091")), busy.toString());
        assertTrue(busy.stream().anyMatch(l -> l.contains("-iTCP:8090")), busy.toString());
        assertFalse(String.join("\n", busy).contains("{"), busy.toString());
        // 포트를 정하지 않으면 기본 포트
        assertTrue(Guides.lines("START_PORT_IN_USE", "windows").stream().anyMatch(l -> l.contains("findstr :8080")));
        assertEquals("8081", Guides.portOf("http://127.0.0.1:8081"));
        assertEquals("8080", Guides.portOf("http://localhost"));
        assertEquals("9000", ServerApplication.requestedPort(new String[] {"--server.port=9000"}, "7000"));
        assertEquals("7000", ServerApplication.requestedPort(new String[] {}, "7000"));
        assertEquals("8080", ServerApplication.requestedPort(new String[] {}, null));
        assertEquals("8080", ServerApplication.requestedPort(new String[] {"--server.port=${PORT}"}, null));
    }

    @Test
    void 포트_충돌은_원인_사슬_어디에_있어도_알아본다() {
        assertTrue(ServerApplication.portInUse(new IllegalStateException("x", new RuntimeException(new java.net.BindException("Address already in use")))));
        assertFalse(ServerApplication.portInUse(new IllegalStateException("x", new RuntimeException("y"))));
    }
}
