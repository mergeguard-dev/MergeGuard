package mergeguard.custom;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mergeguard.verdict.ParseResult;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 연결 파일(adapter.json). 네 버전에 똑같이 보낼 요청과 읽을 관측 주소를 적는다. 규칙과 기대값은 여기 없다.
 * 주소는 앱 안의 경로만 허용한다.
 *
 * 기능을 알아내는 방법은 둘 중 하나다. featuresPath는 앱에 넣어 둔 연결 코드에 묻고,
 * features는 그 버전의 소스에 파일이 있는지로 정한다(저장소에 코드를 더하지 않아도 된다).
 *
 * @param artifact      빌드 산출물 경로. null이면 build/libs(Maven은 target)의 실행 jar 하나를 찾는다
 * @param featuresPath  null이면 features의 파일 유무로 기능을 정한다
 * @param resetPath     null이면 초기화 요청을 보내지 않는다(버전마다 새 환경에서 시작하므로 내장 DB면 비어 있다)
 * @param readyPath     featuresPath가 없을 때 앱이 켜졌는지 물어볼 주소. null이면 첫 관측 주소
 * @param runTests      빌드할 때 저장소의 테스트도 돌릴지. 결과는 기록만 하고 판정에 쓰지 않는다
 * @param buildSeconds  버전 하나의 빌드 제한 시간. 0이면 기본값
 * @param headers       모든 요청에 붙일 헤더. 값의 {saved.이름}은 앞 단계가 저장한 값으로 바뀐다(아직 없으면 그 헤더를 뺀다)
 * @param env           앱을 켤 때 줄 환경변수(시험용 값만)
 * @param services      앱과 같은 격리 네트워크에 함께 띄울 컨테이너(DB 등). 이 PC에 이미 있는 이미지여야 한다
 * @param buildParallel 함께 빌드할 버전 수(1~4). 0이면 기본값. 실행과 관측은 언제나 한 번에 하나다
 * @param skipTasks     Gradle 빌드에서 돌리지 않을 작업 이름(-x). bootJar가 문서나 테스트 작업에 걸려 있는 프로젝트에서 쓴다
 * @param projectDir    빌드할 프로젝트가 저장소의 하위 폴더에 있을 때 그 폴더(예 complete, services/order). null이면 저장소 맨 위.
 *                      빌드 명령, 실행 jar 찾기(artifact도 이 폴더 기준), 팀 테스트 결과 읽기를 이 폴더에서 한다.
 *                      features의 whenFile은 지금처럼 저장소 맨 위 기준이다
 */
public record Adapter(String profile, String artifact, String featuresPath, String resetPath, JsonNode resetBody,
        List<Step> steps, List<Observe> observe, JsonNode inputSchema, JsonNode exampleInput, List<Feature> features,
        String readyPath, boolean runTests, int buildSeconds, Map<String, String> headers, Map<String, String> env,
        List<Service> services, int buildParallel, String projectDir, List<String> skipTasks) {

    /**
     * 소스에 whenFile이 있는 버전에서 켜진 것으로 보는 기능. whenText가 있으면 그 파일에 그 글자가 있어야 켜진 것으로 본다
     * (새 파일 없이 기존 파일에 메서드나 주소를 더하는 기능 브랜치용).
     */
    public record Feature(String name, String whenFile, String whenText) {
    }

    /**
     * @param headers 이 요청에만 붙일 헤더
     * @param save    응답 JSON에서 꺼내 둘 값(이름 → 필드 경로). 뒤 단계가 {saved.이름}, "$saved.이름"으로 쓴다
     * @param saveKey 반복 단계에서 항목마다 따로 저장할 때의 열쇠(예 "$item.id"). 뒤 단계는 {saved.이름[item.id]}로 쓴다
     */
    public record Step(String name, String feature, String method, String path, JsonNode body, String forEach,
            List<Integer> accept, Map<String, String> headers, Map<String, String> save, String saveKey,
            Map<String, Upload> files, Map<String, String> saveHeader, String insteadOf) {
    }

    /**
     * 요청에 붙여 올리는 파일 하나. 이 값이 있으면 요청을 multipart/form-data로 보낸다.
     *
     * @param filename 파일 이름
     * @param text     글자로 적은 내용. base64와 둘 중 하나만 쓴다. "$입력이름"이면 입력의 글자를 넣는다
     * @param base64   글자가 아닌 내용
     * @param type     Content-Type
     */
    public record Upload(String filename, String text, String base64, String type) {
        public byte[] bytes() {
            return base64 != null ? java.util.Base64.getDecoder().decode(base64) : text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /** @param port 0보다 크면 앱을 켜기 전에 이 포트가 열릴 때까지 기다린다 */
    public record Service(String name, String image, Map<String, String> env, int port) {
    }

    /**
     * @param path    읽을 GET 주소. {이름}은 입력값, {saved.이름}은 앞 단계가 저장한 값으로 채운다(단계의 주소와 같다)
     * @param rowsAt  응답이 객체일 때 행 배열이 들어 있는 필드(예 content, data.items). null이면 응답 자체가 배열
     * @param forEach 입력의 목록("$accounts"). 항목마다 한 번씩 읽어 한 표에 모은다. 주소에서 항목은 {item.id}로 쓴다
     * @param single  응답(rowsAt이 있으면 그 필드)이 객체 하나일 때 그것을 한 행으로 읽는다(예 GET /accounts/{id})
     */
    public record Observe(String name, String path, String rowsAt, String forEach, boolean single) {
        public Observe(String name, String path, String rowsAt) {
            this(name, path, rowsAt, null, false);
        }

        public Observe(String name, String path) {
            this(name, path, null);
        }
    }

    /**
     * 입력값을 채운 실제 읽기 하나. 같은 표의 읽기가 여럿이면 행을 차례로 모은다.
     *
     * @param path     입력값을 채운 주소. {saved.이름}은 실행 중에 채운다
     * @param perInput 주소를 입력값이나 저장한 값으로 채웠는지. 그런 주소의 404는 "그 대상이 없다"로 읽어 행 없이 넘어간다
     */
    public record Read(String name, String path, String rowsAt, boolean single, boolean perInput) {
    }

    /**
     * 입력값을 채운 실제 요청 하나. feature가 꺼진 버전에서는 보내지 않는다.
     *
     * @param names 이 요청이 가리키는 대상의 이름(주문 번호 같은 입력값). 앞에서 거절돼 만들어지지 않은 대상을 뒤 요청이 가리키는지 알아보는 데 쓴다
     */
    public record Call(String step, String feature, String method, String path, JsonNode body, List<Integer> accept,
            Map<String, String> headers, Map<String, String> save, Set<String> names, Map<String, Upload> files,
            Map<String, String> saveHeader, String group) {
        public Call {
            names = names == null ? Set.of() : names;
            files = files == null ? Map.of() : files;
            saveHeader = saveHeader == null ? Map.of() : saveHeader;
            group = group == null ? step : group;
        }

        public Call(String step, String feature, String method, String path, JsonNode body, List<Integer> accept,
                Map<String, String> headers, Map<String, String> save, Set<String> names) {
            this(step, feature, method, path, body, accept, headers, save, names, Map.of(), Map.of(), null);
        }

        public Call(String step, String feature, String method, String path, JsonNode body, List<Integer> accept) {
            this(step, feature, method, path, body, accept, Map.of(), Map.of(), Set.of());
        }
    }

    static final Pattern NAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,39}$");
    private static final Pattern PROFILE = Pattern.compile("^[A-Za-z0-9_-]{1,40}$");
    private static final Pattern PATH = Pattern.compile("^/(?!/)(?!.*\\.\\.)[A-Za-z0-9/_.?=&{}\\[\\]-]{0,200}$");
    private static final Pattern ARTIFACT = Pattern.compile("^(?!.*\\.\\.)[A-Za-z0-9_][A-Za-z0-9/_.-]{0,150}\\.jar$");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([^{}]*)}");
    private static final Pattern SOURCE_FILE = Pattern.compile("^(?!.*\\.\\.)[A-Za-z0-9_][A-Za-z0-9/_.$-]{0,250}$");
    private static final Pattern ROWS_AT = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]{0,59}(\\.[A-Za-z_][A-Za-z0-9_]{0,59}){0,5}$");
    private static final Set<String> FIELDS = Set.of("schemaVersion", "profile", "artifact", "featuresPath", "features",
            "resetPath", "resetBody", "readyPath", "runTests", "buildSeconds", "steps", "observe", "inputSchema",
            "exampleInput", "headers", "env", "services", "buildParallel", "projectDir", "skipTasks");
    private static final Pattern TASK_NAME = Pattern.compile("^:?[A-Za-z][A-Za-z0-9_-]{0,60}(:[A-Za-z][A-Za-z0-9_-]{0,60}){0,5}$");
    private static final int MAX_SKIP_TASKS = 10;
    /** 저장소 안의 하위 폴더. 위로 올라가는 경로(..)와 절대 경로, 역슬래시는 받지 않는다 */
    private static final Pattern PROJECT_DIR = Pattern.compile("^(?!.*\\.\\.)[A-Za-z0-9_][A-Za-z0-9_.-]{0,60}(/[A-Za-z0-9_][A-Za-z0-9_.-]{0,60}){0,5}$");
    /** 앞 단계가 저장한 값을 가리키는 이름. 입력값 이름으로는 쓸 수 없다. */
    public static final String SAVED = "saved";
    /** 실행 중에 채울 자리. 이름 뒤의 [열쇠]는 반복 항목마다 따로 저장한 값을 가리킨다. */
    public static final Pattern SAVED_REF = Pattern.compile("\\{saved\\.([A-Za-z][A-Za-z0-9_]{0,39}(?:\\[[A-Za-z0-9_.-]{1,64}])?)}");
    private static final Pattern SAVED_BODY = Pattern.compile("^\\$saved\\.([A-Za-z][A-Za-z0-9_]{0,39}(?:\\[[A-Za-z0-9_.-]{1,64}])?)$");
    private static final Pattern SAVED_KEY = Pattern.compile("^[A-Za-z0-9_.-]{1,64}$");
    private static final Pattern HEADER_NAME = Pattern.compile("^[A-Za-z][A-Za-z0-9-]{0,59}$");
    private static final Pattern HEADER_VALUE = Pattern.compile("^[\\x20-\\x7E]{1,1000}$");
    private static final Set<String> NO_HEADERS = Set.of("host", "content-length", "content-type", "connection", "upgrade",
            "expect", "transfer-encoding");
    private static final Pattern ENV_NAME = Pattern.compile("^[A-Z][A-Z0-9_]{0,60}$");
    private static final Pattern ENV_VALUE = Pattern.compile("^[\\x20-\\x7E]{0,2000}$");
    private static final Set<String> NO_ENV = Set.of("JAVA_TOOL_OPTIONS", "JDK_JAVA_OPTIONS", "_JAVA_OPTIONS", "PATH",
            "LD_PRELOAD", "LD_LIBRARY_PATH", "CLASSPATH", "HOME", "TZ");
    private static final Pattern SERVICE_NAME = Pattern.compile("^[a-z][a-z0-9-]{0,30}$");
    private static final Pattern IMAGE = Pattern.compile("^[a-z0-9][a-z0-9._/:@-]{0,200}$");
    private static final int MAX_SERVICES = 3;
    public static final int MIN_BUILD_SECONDS = 60;
    public static final int MAX_BUILD_SECONDS = 1800;
    private static final Set<String> STEP_FIELDS = Set.of("name", "feature", "method", "path", "body", "forEach", "accept",
            "headers", "save", "saveKey", "files", "saveHeader", "insteadOf");
    private static final Pattern PART_NAME = Pattern.compile("^[A-Za-z][A-Za-z0-9_.\\[\\]-]{0,59}$");
    private static final Pattern FILE_NAME = Pattern.compile("^[A-Za-z0-9_][A-Za-z0-9_. -]{0,99}$");
    private static final Pattern MEDIA_TYPE = Pattern.compile("^[a-z0-9.+-]{1,60}/[a-z0-9.+-]{1,60}$");
    private static final Pattern SAVE_HEADER = Pattern.compile("^[A-Za-z][A-Za-z0-9-]{0,59}(/last)?$");
    private static final Set<String> UPLOAD_FIELDS = Set.of("filename", "text", "base64", "type");
    private static final int MAX_FILE_TEXT = 20_000;
    private static final int MAX_FILE_BASE64 = 100_000;
    private static final int MAX_FILES = 5;
    private static final int MAX_CALLS = 1000;
    /** 대상의 번호를 담는 필드 이름(id, orderId, order_ids). */
    private static final Pattern ID_FIELD = Pattern.compile("(?:^|_)[iI][dD]s?$|I[dD]s?$");

    public static ParseResult<Adapter> parse(String json) {
        JsonNode r;
        try {
            r = JsonMapper.builder().build().readTree(json);
        } catch (JacksonException e) {
            return new ParseResult<>(null, List.of("adapter.json 문법 오류: " + e.getOriginalMessage()));
        }
        if (r == null || !r.isObject()) {
            return new ParseResult<>(null, List.of("adapter.json은 객체여야 한다"));
        }
        List<String> err = new ArrayList<>();
        unknown(r, FIELDS, "", err);
        if (!r.path("schemaVersion").isInt() || r.path("schemaVersion").asInt() != 1) {
            err.add("schemaVersion: 1이어야 한다");
        }
        String profile = text(r, "profile");
        if (r.has("profile") && (profile == null || !PROFILE.matcher(profile).matches())) {
            err.add("profile: 영문·숫자·_·- 40자 이하");
        }
        String artifact = text(r, "artifact");
        if (r.has("artifact") && (artifact == null || !ARTIFACT.matcher(artifact).matches())) {
            err.add("artifact: 프로젝트 안의 .jar 상대 경로여야 한다 (예 build/libs/app.jar)");
        }
        List<String> skipTasks = new ArrayList<>();
        JsonNode skip = r.get("skipTasks");
        if (skip != null && (!skip.isArray() || skip.size() > MAX_SKIP_TASKS)) {
            err.add("skipTasks: Gradle 작업 이름의 배열(" + MAX_SKIP_TASKS + "개까지). 예 [\"test\", \"asciidoctor\"]");
        } else if (skip != null) {
            for (JsonNode t : skip) {
                if (!t.isString() || !TASK_NAME.matcher(t.asString()).matches()) {
                    err.add("skipTasks: 작업 이름은 영문으로 시작하고 영문, 숫자, 밑줄, 붙임표, 쌍점만 쓴다. 예 \"test\", \":docs:asciidoctor\"");
                } else {
                    skipTasks.add(t.asString());
                }
            }
        }
        String projectDir = text(r, "projectDir");
        if (r.has("projectDir") && (projectDir == null || !PROJECT_DIR.matcher(projectDir).matches())) {
            err.add("projectDir: 저장소 안의 하위 폴더 상대 경로여야 한다 (예 complete 또는 services/order). 맨 위면 이 항목을 뺀다");
        }
        String featuresPath = r.has("featuresPath") ? fixedPath(r, "featuresPath", "", err) : null;
        String reset = r.has("resetPath") ? fixedPath(r, "resetPath", "", err) : null;
        String ready = r.has("readyPath") ? fixedPath(r, "readyPath", "", err) : null;
        checkRefs(r.get("resetBody"), "resetBody", err);
        if (r.has("resetBody") && reset == null) {
            err.add("resetBody: resetPath가 있을 때만 쓴다");
        }
        if (r.has("runTests") && !r.get("runTests").isBoolean()) {
            err.add("runTests: true 또는 false");
        }
        int buildSeconds = 0;
        if (r.has("buildSeconds")) {
            buildSeconds = r.get("buildSeconds").isInt() ? r.get("buildSeconds").asInt() : -1;
            if (buildSeconds < MIN_BUILD_SECONDS || buildSeconds > MAX_BUILD_SECONDS) {
                err.add("buildSeconds: " + MIN_BUILD_SECONDS + "~" + MAX_BUILD_SECONDS + " 사이의 정수(초)");
            }
        }

        int buildParallel = 0;
        if (r.has("buildParallel")) {
            buildParallel = r.get("buildParallel").isInt() ? r.get("buildParallel").asInt() : -1;
            if (buildParallel < 1 || buildParallel > 4) {
                err.add("buildParallel: 1~4 사이의 정수(함께 빌드할 버전 수)");
            }
        }

        List<Feature> features = new ArrayList<>();
        Set<String> featureNames = new HashSet<>();
        if (r.has("features") && !r.get("features").isArray()) {
            err.add("features: [{\"name\": 기능 이름, \"whenFile\": 그 기능에만 있는 소스 파일}] 배열이어야 한다");
        }
        for (JsonNode f : r.path("features")) {
            String at = "features[" + features.size() + "].";
            unknown(f, Set.of("name", "whenFile", "whenText"), at, err);
            String name = text(f, "name");
            if (name == null || !NAME.matcher(name).matches() || !featureNames.add(name)) {
                err.add(at + "name: 겹치지 않는 영문 기능 이름");
            }
            String file = text(f, "whenFile");
            if (file == null || !SOURCE_FILE.matcher(file).matches()) {
                err.add(at + "whenFile: 저장소 안의 상대 경로여야 한다 (예 src/main/java/shop/CouponService.java)");
            }
            String whenText = text(f, "whenText");
            if (f.has("whenText") && (whenText == null || whenText.isBlank() || whenText.length() > 200 || whenText.contains("\n"))) {
                err.add(at + "whenText: 그 기능이 있는 버전의 파일에만 나오는 글자 한 줄(200자 이하). 예 \"/{id}/cancel\"");
            }
            features.add(new Feature(name, file, whenText));
        }
        if (featuresPath != null && !features.isEmpty()) {
            err.add("features: featuresPath와 함께 쓸 수 없다. 앱에 묻거나(featuresPath) 파일로 정하거나(features) 하나만 고른다");
        }

        Map<String, String> headers = strings(r, "headers", "", HEADER_NAME, HEADER_VALUE, NO_HEADERS, "헤더", err);
        Map<String, String> env = strings(r, "env", "", ENV_NAME, ENV_VALUE, NO_ENV, "환경변수", err);
        List<Service> services = new ArrayList<>();
        Set<String> serviceNames = new HashSet<>();
        if (r.has("services") && !r.get("services").isArray()) {
            err.add("services: [{\"name\": 앱이 부를 호스트 이름, \"image\": 이미지, \"env\": {…}, \"port\": 포트}] 배열이어야 한다");
        }
        for (JsonNode sv : r.path("services")) {
            String at = "services[" + services.size() + "].";
            unknown(sv, Set.of("name", "image", "env", "port"), at, err);
            String name = text(sv, "name");
            if (name == null || !SERVICE_NAME.matcher(name).matches() || !serviceNames.add(name)) {
                err.add(at + "name: 겹치지 않는 소문자 호스트 이름 (예 db). 앱은 이 이름으로 접속한다");
            }
            String image = text(sv, "image");
            if (image == null || !IMAGE.matcher(image).matches()) {
                err.add(at + "image: 컨테이너 이미지 이름 (예 postgres:16-alpine)");
            }
            int port = 0;
            if (sv.has("port")) {
                port = sv.get("port").isInt() ? sv.get("port").asInt() : -1;
                if (port < 1 || port > 65535) {
                    err.add(at + "port: 1~65535");
                }
            }
            services.add(new Service(name, image, strings(sv, "env", at, ENV_NAME, ENV_VALUE, NO_ENV, "환경변수", err), port));
        }
        if (services.size() > MAX_SERVICES) {
            err.add("services: " + MAX_SERVICES + "개 이하");
        }
        if (r.path("inputSchema").path("properties").has(SAVED)) {
            err.add("inputSchema: 입력 이름으로 " + SAVED + "는 쓸 수 없다(앞 단계가 저장한 값을 가리키는 이름이다)");
        }

        List<Step> steps = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Set<String> savedSoFar = new HashSet<>(); // 열쇠로 나눠 저장한 이름은 뒤에 []를 붙여 구분한다
        for (JsonNode s : r.path("steps")) {
            String at = "steps[" + steps.size() + "].";
            unknown(s, STEP_FIELDS, at, err);
            String name = text(s, "name");
            if (name == null || name.isBlank() || name.length() > 60 || !names.add(name)) {
                err.add(at + "name: 겹치지 않는 60자 이하 이름이 필요하다");
            }
            String feature = text(s, "feature");
            if (s.has("feature") && (feature == null || !NAME.matcher(feature).matches())) {
                err.add(at + "feature: 영문으로 시작하는 기능 이름");
            } else if (feature != null && featuresPath == null && !featureNames.contains(feature)) {
                err.add(at + "feature: " + feature + "이(가) features에 없다. 어느 버전에 이 기능이 있는지 알 수 있게 "
                        + "features에 {\"name\": \"" + feature + "\", \"whenFile\": 그 기능에만 있는 소스 파일}을 적는다"
                        + "(새 파일이 없는 기능이면 바뀐 파일과 \"whenText\": 그 기능에만 나오는 글자)");
            }
            String method = text(s, "method");
            if (method == null || !Set.of("GET", "POST", "PUT", "PATCH", "DELETE").contains(method)) {
                err.add(at + "method: GET, POST, PUT, PATCH, DELETE 중 하나");
            }
            String p = path(s, "path", at, err);
            checkRefs(s.get("body"), at + "body", err);
            String each = text(s, "forEach");
            if (s.has("forEach") && (each == null || !References.REF.matcher(each).matches())) {
                err.add(at + "forEach: \"$입력이름\" 형식");
            }
            List<Integer> accept = new ArrayList<>();
            for (JsonNode c : s.path("accept")) {
                // 404와 5xx는 "거절"이 아니라 고장일 수 있으므로 정상 응답으로 받아들이지 않는다.
                if (!c.isInt() || c.asInt() < 400 || c.asInt() > 499 || c.asInt() == 404) {
                    err.add(at + "accept: 404를 뺀 4xx 상태 코드만 적는다 (2xx는 항상 정상). 일부 버전에만 있는 주소라면 404를 받지 말고 "
                            + "features와 이 단계의 feature로 그 버전에서만 부르게 한다");
                } else {
                    accept.add(c.asInt());
                }
            }
            Map<String, String> stepHeaders = strings(s, "headers", at, HEADER_NAME, HEADER_VALUE, NO_HEADERS, "헤더", err);
            Map<String, String> save = strings(s, "save", at, NAME, ROWS_AT, Set.of(), "저장할 값", err);
            Map<String, String> saveHeader = strings(s, "saveHeader", at, NAME, SAVE_HEADER, Set.of(), "응답 머리글에서 저장할 값", err);
            saveHeader.keySet().stream().filter(save::containsKey)
                    .forEach(k -> err.add(at + "saveHeader." + k + ": save에도 같은 이름이 있다. 이름을 다르게 적는다"));
            Map<String, Upload> files = uploads(s, at, method, err);
            String insteadOf = text(s, "insteadOf");
            if (s.has("insteadOf")) {
                Step other = steps.stream().filter(x -> x.name().equals(insteadOf)).findFirst().orElse(null);
                if (other == null || other.insteadOf() != null) {
                    err.add(at + "insteadOf: 앞에 적은 단계의 이름을 적는다(그 단계가 다시 다른 단계를 가리키면 안 된다). "
                            + "같은 일을 버전마다 다른 주소로 보낼 때, 나중 주소의 단계에 처음 단계의 이름을 적는다");
                } else if (feature == null || other.feature() == null) {
                    err.add(at + "insteadOf: 이 단계와 \"" + insteadOf + "\" 모두 feature가 있어야 한다. 버전마다 둘 중 하나만 보내려는 것이다");
                }
            }
            String saveKey = text(s, "saveKey");
            if (s.has("saveKey") && (saveKey == null || !References.REF.matcher(saveKey).matches() || save.isEmpty() && saveHeader.isEmpty())) {
                err.add(at + "saveKey: save와 함께 쓰는 \"$item.id\" 같은 입력 참조. 항목마다 값을 따로 저장한다");
            }
            Set<String> used = new HashSet<>();
            savedIn(p, used);
            stepHeaders.values().forEach(v -> savedIn(v, used));
            savedInBody(s.get("body"), used);
            for (String u : used) {
                if (!savedSoFar.contains(u)) {
                    String n = u.replace("[]", "");
                    err.add(at + "saved." + n + ": " + (savedSoFar.contains(n) ? "항목마다 따로 저장한 적이 없다. 저장하는 단계에 \"saveKey\"를 적는다"
                            : savedSoFar.contains(n + "[]") ? "항목마다 따로 저장한 값이다. {saved." + n + "[item.id]}처럼 열쇠를 붙여 쓴다"
                            : "앞 단계에서 저장한 적이 없다. 값을 돌려주는 단계에 \"save\": {\"" + n + "\": 응답 필드}를 적는다"));
                }
            }
            for (String k : java.util.stream.Stream.concat(save.keySet().stream(), saveHeader.keySet().stream()).toList()) {
                savedSoFar.add(saveKey == null ? k : k + "[]");
            }
            steps.add(new Step(name, feature, method, p, s.get("body"), each, List.copyOf(accept), stepHeaders, save, saveKey,
                    files, saveHeader, s.has("insteadOf") ? insteadOf : null));
        }
        Set<String> usedInHeaders = new HashSet<>();
        headers.values().forEach(v -> savedIn(v, usedInHeaders));
        for (String u : usedInHeaders) {
            if (!savedSoFar.contains(u)) {
                err.add("headers: saved." + u + "을(를) 저장하는 단계가 없다");
            }
        }
        if (steps.isEmpty()) {
            err.add("steps: 요청이 하나 이상 필요하다");
        }
        List<Observe> observe = new ArrayList<>();
        Set<String> tables = new HashSet<>();
        for (JsonNode o : r.path("observe")) {
            String at = "observe[" + observe.size() + "].";
            unknown(o, Set.of("name", "path", "rowsAt", "forEach", "single"), at, err);
            String rowsAt = text(o, "rowsAt");
            if (o.has("rowsAt") && (rowsAt == null || !ROWS_AT.matcher(rowsAt).matches())) {
                err.add(at + "rowsAt: 행 배열이 들어 있는 필드 이름 (예 content, data.items)");
            }
            String name = text(o, "name");
            if (name == null || !NAME.matcher(name).matches() || !tables.add(name)) {
                err.add(at + "name: 겹치지 않는 영문 이름");
            }
            String each = text(o, "forEach");
            if (o.has("forEach") && (each == null || !References.REF.matcher(each).matches())) {
                err.add(at + "forEach: \"$입력이름\" 형식");
            }
            if (o.has("single") && !o.get("single").isBoolean()) {
                err.add(at + "single: true 또는 false");
            }
            String p = path(o, "path", at, err);
            if (p != null && each == null && PLACEHOLDER.matcher(p).results().map(m -> m.group(1))
                    .anyMatch(x -> x.equals("item") || x.startsWith("item.") || x.contains("[item]") || x.contains("[item."))) {
                err.add(at + "path: {item…}은 forEach와 함께 쓴다. 목록 입력의 항목마다 읽으려면 \"forEach\": \"$목록이름\"을 적는다");
            }
            Set<String> used = new HashSet<>();
            savedIn(p, used);
            for (String u : used) {
                if (!savedSoFar.contains(u)) {
                    err.add(at + "path: saved." + u.replace("[]", "") + "을(를) 저장하는 단계가 없다" + (savedSoFar.contains(u.replace("[]", "") + "[]")
                            ? ". 항목마다 따로 저장한 값이면 {saved." + u + "[item.id]}처럼 열쇠를 붙여 쓴다" : ""));
                }
            }
            observe.add(new Observe(name, p, rowsAt, each, o.path("single").asBoolean(false)));
        }
        if (observe.isEmpty()) {
            err.add("observe: 관측 주소가 하나 이상 필요하다");
        }
        if (!r.path("inputSchema").isObject()) {
            err.add("inputSchema: values를 검사할 JSON Schema 객체가 필요하다");
        }
        return err.isEmpty()
                ? new ParseResult<>(new Adapter(profile, artifact, featuresPath, reset, r.get("resetBody"), List.copyOf(steps),
                        List.copyOf(observe), r.get("inputSchema"), r.get("exampleInput"), List.copyOf(features), ready,
                        !r.has("runTests") || r.get("runTests").asBoolean(), buildSeconds, headers, env,
                        List.copyOf(services), buildParallel, projectDir, List.copyOf(skipTasks)), List.of())
                : new ParseResult<>(null, List.copyOf(err));
    }

    /**
     * 같은 일을 버전마다 다른 주소로 보내는 단계(insteadOf)들의 기능 이름. 주소를 옮긴 브랜치에서는 옛 주소의 기능이 사라지는 것이 정상이라,
     * 기능이 버전 사이에 그대로 이어지는지 볼 때 이 이름들은 뺀다.
     */
    public Set<String> variantFeatures() {
        Set<String> targets = new HashSet<>();
        steps.stream().filter(s -> s.insteadOf() != null).forEach(s -> targets.add(s.insteadOf()));
        Set<String> out = new java.util.TreeSet<>();
        steps.stream().filter(s -> s.insteadOf() != null || targets.contains(s.name())).forEach(s -> out.add(s.feature()));
        return out;
    }

    /** 빌드할 프로젝트 폴더. projectDir이 없으면 저장소 맨 위 그대로다. */
    public java.nio.file.Path projectRoot(java.nio.file.Path repo) {
        return projectDir == null ? repo : repo.resolve(projectDir);
    }

    /** 앱에 묻지 않고 소스 파일로 기능을 정하는 연결인지. */
    public boolean fileFeatures() {
        return featuresPath == null;
    }

    /** 이 소스 폴더에서 켜진 기능(이름순). 파일로 정하는 연결에서만 뜻이 있다. */
    public List<String> detectFeatures(java.nio.file.Path src) {
        java.nio.file.Path root = src.toAbsolutePath().normalize();
        return features.stream().filter(f -> {
            java.nio.file.Path p = root.resolve(f.whenFile()).normalize();
            if (!p.startsWith(root) || !java.nio.file.Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                return false;
            }
            if (f.whenText() == null) {
                return true;
            }
            try {
                // 소스 파일 하나를 글자로만 읽는다(실행하지 않는다). 너무 큰 파일은 읽지 않고 꺼진 것으로 본다.
                return java.nio.file.Files.size(p) <= 2_000_000
                        && new String(java.nio.file.Files.readAllBytes(p), java.nio.charset.StandardCharsets.UTF_8).contains(f.whenText());
            } catch (java.io.IOException e) {
                return false;
            }
        }).map(Feature::name).sorted().toList();
    }

    /** 앱이 켜졌는지 물어볼 주소. */
    public String readyProbePath() {
        // 채워야 하는 주소는 앱이 켜졌는지 묻는 데 쓸 수 없다. 그런 주소뿐이면 맨 위 주소로 묻는다(어떤 응답이든 켜진 것으로 본다)
        return featuresPath != null ? featuresPath : readyPath != null ? readyPath
                : observe.stream().map(Observe::path).filter(p -> !PLACEHOLDER.matcher(p).find()).findFirst().orElse("/");
    }

    /** 관측 주소를 입력값으로 펼친다. 자리표시가 없는 주소는 그대로 하나다. */
    public ParseResult<List<Read>> reads(JsonNode values) {
        List<String> err = new ArrayList<>();
        List<Read> out = new ArrayList<>();
        for (Observe o : observe) {
            boolean perInput = PLACEHOLDER.matcher(o.path()).find();
            List<JsonNode> items = new ArrayList<>();
            if (o.forEach() == null) {
                items.add(null);
            } else {
                JsonNode arr = References.resolve(o.forEach(), values, null);
                if (arr == null || !arr.isArray()) {
                    err.add("observe " + o.name() + ": " + o.forEach() + "이(가) 입력에 없거나 배열이 아니다");
                    continue;
                }
                arr.forEach(items::add);
            }
            for (JsonNode item : items) {
                out.add(new Read(o.name(), fillPath(o.path(), "observe " + o.name(), values, item, err), o.rowsAt(), o.single(), perInput));
            }
        }
        if (out.size() > MAX_CALLS) {
            err.add("관측 요청이 " + MAX_CALLS + "건을 넘는다: " + out.size());
        }
        return err.isEmpty() ? new ParseResult<>(List.copyOf(out), List.of()) : new ParseResult<>(null, List.copyOf(err));
    }

    /** 모든 단계를 입력값으로 펼친다. 입력에 없는 이름을 가리키면 오류다. */
    public ParseResult<List<Call>> calls(JsonNode values) {
        List<String> err = new ArrayList<>();
        List<Call> out = new ArrayList<>();
        Set<String> choices = new HashSet<>();
        choices(inputSchema, choices);
        for (Step s : steps) {
            List<JsonNode> items = new ArrayList<>();
            if (s.forEach() == null) {
                items.add(null);
            } else {
                JsonNode arr = References.resolve(s.forEach(), values, null);
                if (arr == null || !arr.isArray()) {
                    err.add(s.name() + ": " + s.forEach() + "이(가) 입력에 없거나 배열이 아니다");
                    continue;
                }
                arr.forEach(items::add);
            }
            for (JsonNode item : items) {
                Map<String, String> headers = new java.util.LinkedHashMap<>();
                s.headers().forEach((k, v) -> headers.put(k, fillSaved(v, values, item, s.name(), err)));
                Map<String, String> save = s.save();
                Map<String, String> saveHeader = s.saveHeader();
                if (s.saveKey() != null) {
                    String key = key(s.saveKey().substring(1), values, item, s.name(), err);
                    save = new java.util.LinkedHashMap<>();
                    for (Map.Entry<String, String> e : s.save().entrySet()) {
                        save.put(e.getKey() + "[" + key + "]", e.getValue());
                    }
                    saveHeader = new java.util.LinkedHashMap<>();
                    for (Map.Entry<String, String> e : s.saveHeader().entrySet()) {
                        saveHeader.put(e.getKey() + "[" + key + "]", e.getValue());
                    }
                }
                Map<String, Upload> files = new java.util.LinkedHashMap<>();
                for (Map.Entry<String, Upload> e : s.files().entrySet()) {
                    Upload u = e.getValue();
                    if (u.text() != null && References.REF.matcher(u.text()).matches()) {
                        JsonNode v = References.resolve(u.text(), values, item);
                        if (v == null || !v.isValueNode() || v.isNull()) {
                            err.add(s.name() + ": files." + e.getKey() + ".text의 " + u.text() + "이(가) 입력에 없거나 글자가 아니다");
                            continue;
                        }
                        u = new Upload(u.filename(), v.asString(), null, u.type());
                    }
                    files.put(e.getKey(), u);
                }
                Set<String> names = new java.util.TreeSet<>();
                Matcher inPath = PLACEHOLDER.matcher(s.path());
                while (inPath.find()) {
                    names(inPath.group(1).startsWith(SAVED + ".") ? null : References.resolve("$" + inPath.group(1), values, item), true, names);
                }
                namesInBody(s.body(), values, item, false, names);
                names.removeAll(choices);
                out.add(new Call(s.name(), s.feature(), s.method(), fillPath(s.path(), s.name(), values, item, err),
                        fill(s.body(), values, item, s.name(), err), s.accept(), headers, save, names, files, saveHeader,
                        s.insteadOf()));
            }
        }
        if (out.size() > MAX_CALLS) {
            err.add("요청이 " + MAX_CALLS + "건을 넘는다: " + out.size());
        }
        return err.isEmpty() ? new ParseResult<>(List.copyOf(out), List.of()) : new ParseResult<>(null, List.copyOf(err));
    }

    /** 초기화 요청 본문. 없으면 null. */
    public ParseResult<JsonNode> resetBody(JsonNode values) {
        List<String> err = new ArrayList<>();
        JsonNode body = fill(resetBody, values, null, "resetBody", err);
        return err.isEmpty() ? new ParseResult<>(body == null ? tools.jackson.databind.node.NullNode.getInstance() : body,
                List.of()) : new ParseResult<>(null, err);
    }

    /**
     * 입력 형식이 고를 수 있게 정해 둔 글자(enum, const). 등급이나 상태처럼 여러 요청이 함께 쓰는 값이라 대상의 이름으로 보지 않는다.
     * 고를 값이 객체나 배열일 수도 있고, 입력 필드의 이름이 enum이나 const일 수도 있다. 글자나 숫자인 값만 모은다.
     */
    private static void choices(JsonNode schema, Set<String> out) {
        if (schema == null) {
            return;
        }
        if (schema.path("enum").isArray()) {
            schema.get("enum").forEach(v -> {
                if (v.isValueNode()) {
                    out.add(v.asString());
                }
            });
        }
        if (schema.path("const").isValueNode()) {
            out.add(schema.get("const").asString());
        }
        schema.forEach(x -> choices(x, out));
    }

    /** 본문에서 입력값으로 채운 자리의 이름들. 연결 파일에 그대로 적어 둔 글자는 넣지 않는다. */
    private static void namesInBody(JsonNode t, JsonNode values, JsonNode item, boolean id, Set<String> out) {
        if (t == null) {
            return;
        }
        if (t.isString()) {
            if (t.asString().startsWith("$") && !t.asString().startsWith("$" + SAVED + ".")) {
                names(References.resolve(t.asString(), values, item), id, out);
            }
        } else if (t.isObject()) {
            t.properties().forEach(e -> namesInBody(e.getValue(), values, item, ID_FIELD.matcher(e.getKey()).find(), out));
        } else {
            t.forEach(x -> namesInBody(x, values, item, id, out));
        }
    }

    /** @param id 주소에 넣는 값이거나 id로 끝나는 필드의 값인지. 숫자는 그때만 이름으로 본다(수량이나 금액이 이름과 우연히 같을 수 있다) */
    private static void names(JsonNode v, boolean id, Set<String> out) {
        if (v == null) {
            return;
        }
        if (v.isObject()) {
            v.properties().forEach(e -> names(e.getValue(), ID_FIELD.matcher(e.getKey()).find(), out));
        } else if (v.isArray()) {
            v.forEach(x -> names(x, id, out));
        } else if (v.isString() ? !v.asString().isBlank() : id && v.isIntegralNumber()) {
            out.add(v.asString());
        }
    }

    private static String fillPath(String path, String at, JsonNode values, JsonNode item, List<String> err) {
        Matcher m = PLACEHOLDER.matcher(path);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            if (m.group(1).startsWith(SAVED + ".")) {
                // 값은 실행 중에 앞 단계의 응답으로 채운다. 열쇠만 지금 입력값으로 정한다.
                m.appendReplacement(sb, Matcher.quoteReplacement("{" + savedName(m.group(1), values, item, at, err) + "}"));
                continue;
            }
            JsonNode v = References.resolve("$" + m.group(1), values, item);
            if (v == null || !v.isValueNode() || v.isNull()) {
                err.add(at + ": 경로의 {" + m.group(1) + "}에 넣을 값이 입력에 없다");
                continue;
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(
                    URLEncoder.encode(v.asString(), StandardCharsets.UTF_8).replace("+", "%20")));
        }
        return m.appendTail(sb).toString();
    }

    private static JsonNode fill(JsonNode t, JsonNode values, JsonNode item, String at, List<String> err) {
        if (t == null) {
            return null;
        }
        if (t.isString() && t.asString().startsWith("$" + SAVED + ".")) {
            // 값은 실행 중에 앞 단계의 응답으로 채운다. 열쇠만 지금 입력값으로 정한다.
            return JsonMapper.builder().build().getNodeFactory()
                    .stringNode("$" + savedName(t.asString().substring(1), values, item, at, err));
        }
        if (t.isString() && t.asString().startsWith("$")) {
            JsonNode v = References.resolve(t.asString(), values, item);
            if (v == null) {
                err.add(at + ": " + t.asString() + "이(가) 입력에 없다");
            }
            return v;
        }
        if (t.isObject()) {
            ObjectNode o = JsonMapper.builder().build().createObjectNode();
            for (Map.Entry<String, JsonNode> e : t.properties()) {
                o.set(e.getKey(), fill(e.getValue(), values, item, at, err));
            }
            return o;
        }
        if (t.isArray()) {
            ArrayNode a = JsonMapper.builder().build().createArrayNode();
            t.forEach(x -> a.add(fill(x, values, item, at, err)));
            return a;
        }
        return t;
    }

    private static void checkRefs(JsonNode t, String at, List<String> err) {
        if (t == null) {
            return;
        }
        if (t.isString() && t.asString().startsWith("$") && !References.REF.matcher(t.asString()).matches()
                && !SAVED_BODY.matcher(t.asString()).matches()) {
            err.add(at + ": 잘못된 입력 참조 " + t.asString());
        }
        t.forEach(x -> checkRefs(x, at, err));
    }

    /**
     * 자리표시를 채우지 않고 그대로 보내는 주소(준비 확인, 초기화, 기능 묻기). 단계와 관측의 주소만 입력과 저장한 값으로 채운다.
     * 여기에 {id} 같은 자리표시가 있으면 형식 검사는 지나도 실행할 때 주소가 깨지므로 미리 막는다.
     */
    private static String fixedPath(JsonNode n, String field, String at, List<String> err) {
        String p = path(n, field, at, err);
        if (p != null && PATH.matcher(p).matches() && PLACEHOLDER.matcher(p).find()) {
            err.add(at + field + ": 이 주소에는 자리표시({...})를 쓸 수 없다. 채우지 않고 그대로 보낸다. 고정 주소(예 /api/orders)를 쓴다");
        }
        return p;
    }

    private static String path(JsonNode n, String field, String at, List<String> err) {
        String p = text(n, field);
        if (p == null || !PATH.matcher(p).matches()) {
            err.add(at + field + ": /로 시작하는 앱 안의 경로여야 한다 (외부 주소 불가)");
            return p;
        }
        Matcher m = PLACEHOLDER.matcher(p);
        while (m.find()) {
            boolean ok = m.group(1).startsWith(SAVED + ".") ? SAVED_REF.matcher(m.group()).matches()
                    : References.REF.matcher("$" + m.group(1)).matches();
            if (!ok) {
                err.add(at + field + ": 잘못된 자리표시 {" + m.group(1) + "}");
            }
        }
        return p;
    }

    /** "saved.이름" 또는 "saved.이름[입력 참조]"를 "saved.이름[열쇠 값]"으로 바꾼다. */
    private static String savedName(String ref, JsonNode values, JsonNode item, String at, List<String> err) {
        int open = ref.indexOf('[');
        if (open < 0 || !ref.endsWith("]")) {
            return ref;
        }
        return ref.substring(0, open) + "[" + key(ref.substring(open + 1, ref.length() - 1), values, item, at, err) + "]";
    }

    private static String key(String ref, JsonNode values, JsonNode item, String at, List<String> err) {
        JsonNode v = References.REF.matcher("$" + ref).matches() ? References.resolve("$" + ref, values, item) : null;
        if (v == null || !v.isValueNode() || v.isNull() || !SAVED_KEY.matcher(v.asString()).matches()) {
            err.add(at + ": 저장 열쇠 " + ref + "의 값이 입력에 없거나 영문·숫자·_.- 64자 이하가 아니다");
            return "_";
        }
        return v.asString();
    }

    /** 헤더 값 안의 {saved.이름[입력 참조]}에서 열쇠를 입력값으로 정한다. */
    private static String fillSaved(String text, JsonNode values, JsonNode item, String at, List<String> err) {
        Matcher m = SAVED_REF.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(sb, Matcher.quoteReplacement("{" + savedName(SAVED + "." + m.group(1), values, item, at, err) + "}"));
        }
        return m.appendTail(sb).toString();
    }

    /** 쓰인 저장 이름을 모은다. 열쇠가 붙은 것은 이름 뒤에 []를 붙인다. */
    private static void savedIn(String text, Set<String> out) {
        if (text != null) {
            Matcher m = SAVED_REF.matcher(text);
            while (m.find()) {
                out.add(m.group(1).replaceAll("\\[.*", "[]"));
            }
        }
    }

    private static void savedInBody(JsonNode t, Set<String> out) {
        if (t == null) {
            return;
        }
        if (t.isString()) {
            Matcher m = SAVED_BODY.matcher(t.asString());
            if (m.matches()) {
                out.add(m.group(1).replaceAll("\\[.*", "[]"));
            }
        }
        t.forEach(x -> savedInBody(x, out));
    }

    /** 이름 → 문자열 값 객체를 읽는다. 없으면 빈 맵. */
    private static Map<String, String> strings(JsonNode n, String field, String at, Pattern name, Pattern value,
            Set<String> forbidden, String what, List<String> err) {
        JsonNode o = n.get(field);
        if (o == null) {
            return Map.of();
        }
        if (!o.isObject() || o.size() > 30) {
            err.add(at + field + ": {이름: 값} 객체여야 한다(30개 이하)");
            return Map.of();
        }
        Map<String, String> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> e : o.properties()) {
            String k = e.getKey();
            String v = e.getValue().isString() ? e.getValue().asString() : null;
            if (!name.matcher(k).matches() || forbidden.contains(k) || forbidden.contains(k.toLowerCase(java.util.Locale.ROOT))) {
                err.add(at + field + "." + k + ": 쓸 수 없는 " + what + " 이름");
            } else if (v == null || !value.matcher(v).matches()) {
                err.add(at + field + "." + k + ": " + what + " 값은 한 줄짜리 영문·숫자·기호 문자열이어야 한다");
            } else {
                out.put(k, v);
            }
        }
        return java.util.Collections.unmodifiableMap(out);
    }

    static void unknown(JsonNode n, Set<String> allowed, String at, List<String> err) {
        n.propertyNames().forEach(f -> {
            if (!allowed.contains(f)) {
                err.add(at + f + ": 허용하지 않은 필드");
            }
        });
    }

    private static Map<String, Upload> uploads(JsonNode s, String at, String method, List<String> err) {
        Map<String, Upload> out = new java.util.LinkedHashMap<>();
        if (!s.has("files")) {
            return out;
        }
        JsonNode files = s.get("files");
        if (!files.isObject() || files.isEmpty() || files.size() > MAX_FILES) {
            err.add(at + "files: {\"부분 이름\": {\"filename\": \"a.csv\", \"text\": \"내용\"}} 형식으로 " + MAX_FILES + "개까지 적는다");
            return out;
        }
        if ("GET".equals(method)) {
            err.add(at + "files: GET 요청에는 파일을 붙일 수 없다");
        }
        JsonNode body = s.get("body");
        if (body != null && !body.isNull() && !body.isObject()) {
            err.add(at + "body: files와 함께 쓸 때는 객체로 적는다. 필드 하나가 폼의 한 칸이 된다");
        }
        for (Map.Entry<String, JsonNode> e : files.properties()) {
            String f = at + "files." + e.getKey();
            JsonNode u = e.getValue();
            if (!PART_NAME.matcher(e.getKey()).matches() || !u.isObject()) {
                err.add(f + ": 부분 이름은 영문으로 시작하고, 값은 {\"filename\", \"text\" 또는 \"base64\", \"type\"} 객체다");
                continue;
            }
            unknown(u, UPLOAD_FIELDS, f + ".", err);
            String filename = text(u, "filename");
            if (filename == null || !FILE_NAME.matcher(filename).matches()) {
                err.add(f + ".filename: 영문, 숫자, 점, 밑줄, 빈칸, 붙임표로 된 100자 이하 파일 이름");
            }
            String text = text(u, "text");
            String base64 = text(u, "base64");
            if (text == null == (base64 == null)) {
                err.add(f + ": text(글자 내용)와 base64 가운데 하나만 적는다");
            } else if (text != null && text.length() > MAX_FILE_TEXT) {
                err.add(f + ".text: " + MAX_FILE_TEXT + "자 이하");
            } else if (base64 != null) {
                try {
                    if (base64.length() > MAX_FILE_BASE64) {
                        throw new IllegalArgumentException();
                    }
                    java.util.Base64.getDecoder().decode(base64);
                } catch (IllegalArgumentException bad) {
                    err.add(f + ".base64: " + MAX_FILE_BASE64 + "자 이하의 base64 글자");
                }
            }
            String type = text(u, "type");
            if (u.has("type") && (type == null || !MEDIA_TYPE.matcher(type).matches())) {
                err.add(f + ".type: \"text/csv\" 같은 형식");
            }
            out.put(e.getKey(), new Upload(filename, text, base64, type != null ? type : text != null ? "text/plain" : "application/octet-stream"));
        }
        return out;
    }

    static String text(JsonNode n, String f) {
        JsonNode v = n.get(f);
        return v != null && v.isString() ? v.asString() : null;
    }
}
