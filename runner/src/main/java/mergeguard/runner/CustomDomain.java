package mergeguard.runner;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BiPredicate;
import java.util.stream.Stream;

import mergeguard.custom.Adapter;
import mergeguard.custom.CustomCase;
import mergeguard.custom.CustomJudge;
import mergeguard.custom.CustomObservation;
import mergeguard.custom.Rule;
import mergeguard.runner.probe.HttpProbe;
import mergeguard.runner.probe.ProbeCall;
import mergeguard.runner.probe.ProbeResult;
import mergeguard.verdict.ObservationStatus;
import mergeguard.verdict.ParseResult;
import mergeguard.verdict.Version;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 직접 등록한 프로젝트. 요청은 연결 파일(adapter.json), 규칙은 사람이 승인한 규칙 파일(rules.json)에서 온다. */
final class CustomDomain extends Domain {
    private final String adapterJson;
    private final String rulesJson;
    private ParseResult<CustomCase> parsed;
    private Adapter adapter;
    private List<Rule> rules = List.of();
    private List<Adapter.Call> calls = List.of();
    private List<Adapter.Read> reads;
    private JsonNode resetBody;
    private final Map<Version, CustomObservation> observations = new EnumMap<>(Version.class);
    /** 버전별로 단계가 받은 응답(상태 코드). 관측이 중간에 멈춘 버전도 알게 된 만큼 남긴다. 알림에만 쓴다. */
    private final Map<Version, Map<String, String>> answers = new EnumMap<>(Version.class);
    /** 버전별로 앞 요청이 거절돼 뒤따라 거절된 요청. */
    private final Map<Version, Map<String, HttpProbe.FollowOn>> followOns = new EnumMap<>(Version.class);
    /** 버전별로 accept에 없는 거절에 앱이 돌려준 본문 앞부분(요청 이름 → 본문). 알림에만 쓴다. */
    private final Map<Version, Map<String, String>> refusalAnswers = new EnumMap<>(Version.class);
    /** 요청 이름 → 그 요청을 받은 모든 버전이 똑같이 받은 응답(보낸 순서대로). settle()이 채운다. */
    private final Map<String, List<Integer>> refusedEverywhere = new LinkedHashMap<>();
    /** 네 버전을 견주는 점검인지. 연결 시험은 한 버전만 보므로 거절에서 멈춘다. */
    private boolean compare = true;
    private String branchA;
    private String branchB;
    private Map<String, String> commits = Map.of();
    private BiPredicate<String, String> sameCode = (then, now) -> false;
    /** 소스 파일로 정한 버전별 기능. 앱에 묻는 연결(featuresPath)에서는 비어 있다. */
    private final Map<Version, List<String>> detected = new EnumMap<>(Version.class);

    CustomDomain(String inputJson, String adapterJson, String rulesJson) {
        super(inputJson);
        this.adapterJson = adapterJson;
        this.rulesJson = rulesJson;
    }

    @Override
    void branches(String a, String commitA, String b, String commitB, BiPredicate<String, String> sameCode) {
        this.sameCode = sameCode;
        branchA = a;
        branchB = b;
        commits = new LinkedHashMap<>();
        commits.put("A", commitA);
        commits.put("B", commitB);
    }

    @Override
    String name() {
        return "custom";
    }

    @Override
    String ruleVersion() {
        return "custom@" + (rulesJson == null ? "none"
                : FourVersionRunner.sha256(rulesJson.getBytes(StandardCharsets.UTF_8)).substring(0, 12));
    }

    @Override
    boolean parse() {
        parsed = CustomCase.parse(inputJson);
        if (!parsed.ok()) {
            return false;
        }
        if (adapterJson == null || rulesJson == null) {
            return invalid(List.of("custom 실행에는 --adapter와 --rules가 필요하다"));
        }
        ParseResult<Adapter> a = Adapter.parse(adapterJson);
        if (!a.ok()) {
            return invalid(a.errors());
        }
        adapter = a.value();
        ParseResult<List<Rule>> r;
        try {
            r = Rule.parseAll(JsonMapper.builder().build().readTree(rulesJson));
        } catch (JacksonException e) {
            return invalid(List.of("rules.json 문법 오류: " + e.getOriginalMessage()));
        }
        if (!r.ok()) {
            return invalid(r.errors());
        }
        rules = r.value();
        List<String> mismatch = rules.stream().flatMap(x -> x.against(adapter).stream()).toList();
        if (!mismatch.isEmpty()) {
            return invalid(mismatch);
        }
        ParseResult<List<Adapter.Call>> c = adapter.calls(parsed.value().values());
        ParseResult<JsonNode> body = adapter.resetBody(parsed.value().values());
        if (!c.ok() || !body.ok()) {
            return invalid(c.ok() ? body.errors() : c.errors());
        }
        ParseResult<List<Adapter.Read>> rd = adapter.reads(parsed.value().values());
        if (!rd.ok()) {
            return invalid(rd.errors());
        }
        reads = rd.value();
        calls = c.value();
        resetBody = body.value();
        return true;
    }

    private boolean invalid(List<String> errors) {
        parsed = new ParseResult<>(null, errors);
        return false;
    }

    @Override
    String caseId() {
        return parsed != null && parsed.ok() ? parsed.value().caseId() : null;
    }

    /** 병합본과 수정본은 두 브랜치에서 관측한 기능의 합집합이어야 한다. 나머지 버전은 정해 둔 목록이 없다. */
    @Override
    List<String> expectedFeatures(Version v) {
        if (v != Version.MERGED && v != Version.FIXED) {
            return null;
        }
        TreeSet<String> all = new TreeSet<>();
        for (Version x : List.of(Version.A, Version.B)) {
            CustomObservation o = observations.get(x);
            if (o != null) {
                all.addAll(o.features());
            }
        }
        return List.copyOf(all);
    }

    @Override
    String featureProblem(Version v, List<String> actual) {
        if (actual == null) {
            return "기능 목록 없음";
        }
        // 주소를 옮긴 브랜치에서는 옛 주소의 기능이 사라지고 새 주소의 기능이 생긴다. 서로 대신하는 단계의 기능은 견주지 않는다
        java.util.Set<String> variants = adapter.variantFeatures();
        if (v == Version.A || v == Version.B) {
            CustomObservation base = observations.get(Version.BASE);
            return base == null || actual.containsAll(base.features().stream().filter(f -> !variants.contains(f)).toList()) ? null
                    : "BASE에 있던 기능 " + base.features() + " 중 일부가 없음, 켜진 기능 " + actual;
        }
        if (v == Version.BASE) {
            return null;
        }
        if (failed(Version.A) || failed(Version.B)) {
            return null; // 앞 버전의 관측 실패로 이미 판정 보류다. 이 버전에 잘못된 이유를 붙이지 않는다.
        }
        List<String> expected = expectedFeatures(v).stream().filter(f -> !variants.contains(f)).toList();
        return expected.equals(actual.stream().filter(f -> !variants.contains(f)).sorted().toList()) ? null
                : "이 버전에서 켜진 기능 " + actual + ", 실행 규격의 기대 " + expectedFeatures(v);
    }

    private boolean failed(Version v) {
        CustomObservation o = observations.get(v);
        return o == null || o.status() != ObservationStatus.OK;
    }

    @Override
    Path artifact(Path src) throws IOException {
        if (adapter.artifact() != null) {
            Path p = src.resolve(adapter.artifact());
            return Files.isRegularFile(p) ? p : null;
        }
        // Gradle은 build/libs, Maven은 target. 실행 jar가 아닌 것(plain, sources, javadoc)은 뺀다.
        List<Path> top = jars(src, "");
        if (!top.isEmpty()) {
            return top.size() == 1 ? top.get(0) : null;
        }
        // 여러 모듈 저장소: 맨 위에는 jar가 없고 모듈 폴더(app/, services/api/ 같은)에 있다.
        // 하나뿐이면 그것, 여럿이면 Spring Boot로 묶인 jar(BOOT-INF가 든 것)가 하나뿐일 때만 고른다.
        List<Path> found = candidates(src);
        if (found.size() == 1) {
            return found.get(0);
        }
        List<Path> boot = found.stream().filter(CustomDomain::springBootJar).toList();
        return boot.size() == 1 ? boot.get(0) : null;
    }

    private static final java.util.Set<String> SKIP_DIRS = java.util.Set.of(".git", ".gradle", ".mvn", "node_modules", "buildSrc", "build", "target",
            "src", ".idea");

    /** 이 폴더의 build/libs와 target에 있는 실행 jar 후보. */
    private static List<Path> jars(Path src, String module) throws IOException {
        List<Path> out = new ArrayList<>();
        for (String dir : List.of("build/libs", "target")) {
            Path libs = src.resolve(module).resolve(dir);
            if (!Files.isDirectory(libs)) {
                continue;
            }
            try (Stream<Path> s = Files.list(libs)) {
                s.filter(p -> {
                    String n = p.getFileName().toString();
                    return Files.isRegularFile(p) && n.endsWith(".jar") && !n.endsWith("-plain.jar") && !n.endsWith("-sources.jar")
                            && !n.endsWith("-javadoc.jar") && !n.endsWith("-tests.jar");
                }).sorted().forEach(out::add);
            }
            if (!out.isEmpty()) {
                return out;
            }
        }
        return out;
    }

    /** 모듈 폴더(두 단계까지)에서 찾은 실행 jar 후보. 맨 위의 것은 넣지 않는다. 오류 문구에도 쓴다. */
    static List<Path> candidates(Path src) throws IOException {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> s = Files.walk(src, 2)) {
            for (Path d : s.filter(Files::isDirectory).filter(d -> !d.equals(src)).sorted().toList()) {
                boolean skip = false;
                for (Path part : src.relativize(d)) {
                    if (SKIP_DIRS.contains(part.toString())) {
                        skip = true;
                    }
                }
                if (!skip) {
                    out.addAll(jars(src, src.relativize(d).toString()));
                }
            }
        }
        return out;
    }

    /** Spring Boot가 묶은 실행 jar인지(BOOT-INF/ 항목이 있다). 읽지 못하면 아니라고 본다. */
    static boolean springBootJar(Path jar) {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(jar.toFile())) {
            return z.stream().anyMatch(e -> e.getName().startsWith("BOOT-INF/"));
        } catch (IOException e) {
            return false;
        }
    }

    /** 팀 테스트가 실패해도 jar는 만든다(Gradle의 --continue와 같은 뜻). 실패는 surefire 보고서로 남는다. */
    static final List<String> MAVEN_ARGS = List.of("-q", "-B", "-Dmaven.test.failure.ignore=true", "package");

    /** Gradle Wrapper가 있으면 그것, 없으면 Maven(mvnw, 그다음 PC의 mvn). 둘 다 없으면 null. */
    @Override
    List<String> buildCommand(Path src) {
        boolean tests = adapter.runTests();
        if (Files.isRegularFile(src.resolve("gradlew"))) {
            List<String> cmd = new ArrayList<>(FourVersionRunner.BUILD_COMMAND);
            if (!tests) {
                cmd.remove("test");
            }
            // bootJar가 테스트나 문서 작업에 걸려 있는 프로젝트는 연결 파일에 적은 작업을 빼고 빌드한다
            adapter.skipTasks().forEach(t -> cmd.addAll(List.of("-x", t)));
            return List.copyOf(cmd);
        }
        if (!Files.isRegularFile(src.resolve("pom.xml"))) {
            return null;
        }
        List<String> cmd = new ArrayList<>(Files.isRegularFile(src.resolve("mvnw")) ? List.of("sh", "mvnw") : List.of("mvn"));
        cmd.addAll(MAVEN_ARGS);
        if (!tests) {
            cmd.add("-DskipTests");
        }
        return List.copyOf(cmd);
    }

    /** 요청의 이름을 보내는 순서대로. */
    List<String> stepNames() {
        return adapter.steps().stream().map(Adapter.Step::name).toList();
    }

    @Override
    Path projectRoot(Path src) {
        return adapter.projectRoot(src);
    }

    @Override
    int buildParallelism() {
        return adapter.buildParallel() > 0 ? adapter.buildParallel() : 2;
    }

    @Override
    java.time.Duration buildLimit() {
        return adapter.buildSeconds() > 0 ? java.time.Duration.ofSeconds(adapter.buildSeconds()) : super.buildLimit();
    }

    @Override
    void source(Version v, Path src) {
        if (adapter.fileFeatures()) {
            detected.put(v, adapter.detectFeatures(src));
        }
    }

    @Override
    ProbeCall probeCall(int readySeconds) {
        return probeCall(readySeconds, null);
    }

    /** 한 버전만 띄워 보는 연결 시험. 견줄 버전이 없으므로 약속하지 않은 거절에서 바로 멈추고 앱의 답을 보여 준다. */
    void singleVersion() {
        compare = false;
    }

    @Override
    ProbeCall probeCall(int readySeconds, Version v) {
        List<String> features = adapter.fileFeatures() ? detected.getOrDefault(v, List.of()) : null;
        HttpProbe.Input in = new HttpProbe.Input(readySeconds, adapter.featuresPath(), adapter.resetPath(), resetBody,
                calls, adapter.observe(), features, adapter.readyProbePath(), adapter.headers(),
                rules.stream().filter(r -> r.type() == Rule.Type.succeeds).map(Rule::step).distinct().toList(),
                v == Version.MERGED || v == Version.FIXED
                        ? adapter.steps().stream().map(Adapter.Step::name).filter(this::workedBefore).toList() : List.of(),
                compare, reads);
        return new ProbeCall(HttpProbe.class.getName(), in, HttpProbe.Result.class, url -> HttpProbe.run(url, in),
                adapter.profile() == null ? List.of() : List.of("--spring.profiles.active=" + adapter.profile()),
                adapter.env(), adapter.services());
    }

    @Override
    Observed accept(Version v, ProbeResult result) {
        HttpProbe.Result p = (HttpProbe.Result) result;
        observations.put(v, new CustomObservation(ObservationStatus.OK, List.copyOf(p.features()), p.responses(), p.tables(), p.statuses()));
        answers.put(v, p.responses());
        followOns.put(v, p.followOns());
        refusalAnswers.put(v, p.refusals());
        List<String> lines = new ArrayList<>();
        p.responses().forEach((k, r) -> lines.add("response\t" + k + "\t" + r));
        Map<String, Integer> rows = new LinkedHashMap<>();
        p.tables().forEach((t, list) -> {
            rows.put(t, list.size());
            list.forEach(row -> lines.add("row\t" + t + "\t" + row));
        });
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("responses", p.responses());
        summary.put("rowCounts", rows);
        return new Observed(sha256Lines(lines), summary);
    }

    @Override
    ObservationStatus incomplete(Version v, ProbeResult result) {
        HttpProbe.Result p = (HttpProbe.Result) result;
        Map<String, String> known = new LinkedHashMap<>();
        p.statuses().forEach((step, list) -> known.put(step, String.join(",", list.stream().map(String::valueOf).distinct().toList())));
        HttpProbe.Unexpected stopped = p.unexpected();
        if (stopped != null && stopped.step() != null) {
            known.merge(stopped.step(), String.valueOf(stopped.status()),
                    (old, now) -> List.of(old.split(",")).contains(now) ? old : old + "," + now);
        }
        answers.put(v, known);
        boolean merged = v == Version.MERGED || v == Version.FIXED;
        // 관측 주소의 거절은 A나 B를 끝까지 관측했을 때만 합친 뒤에 생겼다고 말할 수 있다
        return merged && stopped != null && Rule.refusal(String.valueOf(stopped.status()))
                && (stopped.step() == null ? !failed(Version.A) || !failed(Version.B) : workedBefore(stopped.step()))
                        ? ObservationStatus.REFUSED_AFTER_MERGE : ObservationStatus.ENVIRONMENT_ERROR;
    }

    /**
     * 거절된 요청을 네 버전을 다 본 뒤에 가린다. 그 요청을 받은 버전이 모두 똑같이 거절했으면 입력이 원래 거절되는 것이지 합쳐서 생긴 일이 아니므로
     * 관측을 그대로 쓰고 알림(refusedEverywhere)만 남긴다. 버전마다 답이 달랐거나 로그인이 안 된 응답(401)이면 전처럼 그 버전의 관측을 쓰지 않는다. 합치기 전 브랜치에서 되던 요청이
     * 합친 뒤에 거절된 것은 여기서 다루지 않는다(unexplained가 판정에 넘긴다). succeeds 규칙이 보는 요청은 규칙이 판정한다.
     */
    @Override
    Map<Version, String> settle() {
        Map<Version, String> late = new EnumMap<>(Version.class);
        refusedEverywhere.clear();
        if (adapter == null) {
            return late;
        }
        Map<String, List<Integer>> everywhere = new LinkedHashMap<>();
        for (Adapter.Step s : adapter.steps()) {
            if (watched(s.name())) {
                continue;
            }
            List<Integer> same = sameEverywhere(s);
            if (same != null) {
                everywhere.put(s.name(), same);
            }
            for (Version v : Version.values()) {
                if (failed(v) || late.containsKey(v) || open(v, s).isEmpty()) {
                    continue;
                }
                boolean afterMerge = v == Version.MERGED || v == Version.FIXED;
                if (same != null ? !afterMerge || same.equals(observations.get(v).statuses().get(s.name())) : afterMerge && workedBefore(s.name())) {
                    continue;
                }
                if (open(v, s).contains(UNAUTHENTICATED)) {
                    late.put(v, "단계 \"" + s.name() + "\" 응답 " + join(open(v, s)) + ". 로그인이 되지 않은 요청이다. 모든 버전이 똑같이 답해도 입력이 거절된 것으로 "
                            + "보지 않는다. 연결 파일의 로그인 단계와 save, headers를 본다");
                    continue;
                }
                late.put(v, "단계 \"" + s.name() + "\" 응답 " + join(open(v, s)) + ". 이 요청을 받은 버전이 모두 똑같이 거절했을 때만 입력이 거절된 것으로 보고 "
                        + "이어서 판정한다. 버전마다 답이 달랐다(" + elsewhere(s.name()) + "). 성공해야 하는 요청이면 규칙(요청이 성공해야 함, succeeds)으로 정하고, "
                        + "거절돼도 되는 요청일 때만 연결 파일의 accept에 적는다");
            }
        }
        // 네 버전 가운데 관측을 쓰지 못하는 것이 있으면 어차피 판정을 미룬다. 그때는 "모두 똑같이 거절했다"고 말하지 않는다.
        if (Version.REQUIRED.stream().noneMatch(late::containsKey)) {
            refusedEverywhere.putAll(everywhere);
        }
        return late;
    }

    /** 로그인이 안 됐다는 응답. 입력 값 때문이 아니라 연결 파일의 로그인 설정이 틀렸을 때 모든 버전에서 똑같이 나오므로, 입력이 거절된 것으로 보지 않는다. */
    private static final int UNAUTHENTICATED = 401;

    private boolean watched(String step) {
        return rules.stream().anyMatch(r -> r.type() == Rule.Type.succeeds && r.step().equals(step));
    }

    /** 이 버전에서 이 요청이 받은 거절 가운데 accept에도 없고 앞의 거절을 뒤따른 것도 아닌 것. */
    private List<Integer> open(Version v, Adapter.Step s) {
        return ownStatuses(v, s.name()).stream().filter(c -> c / 100 != 2 && !s.accept().contains(c)).distinct().toList();
    }

    /** 네 버전을 모두 끝까지 관측했고, 이 요청을 받은 버전이 모두 같은 응답을 같은 순서로 받았고, 그 안에 설명되지 않은 거절이 있으면 그 응답. 아니면 null. */
    private List<Integer> sameEverywhere(Adapter.Step s) {
        List<Integer> same = null;
        for (Version v : Version.REQUIRED) {
            if (failed(v)) {
                return null;
            }
            String response = observations.get(v).responses().get(s.name());
            if (CustomObservation.SKIPPED.equals(response)) {
                continue; // 이 버전에는 없는 기능의 요청이라 받지 않았다
            }
            List<Integer> got = observations.get(v).statuses().get(s.name());
            if (response == null || got == null || same != null && !same.equals(got)) {
                return null;
            }
            same = got;
        }
        return same != null && Version.REQUIRED.stream().anyMatch(v -> !open(v, s).isEmpty())
                && Version.REQUIRED.stream().noneMatch(v -> open(v, s).contains(UNAUTHENTICATED)) ? same : null;
    }

    private String elsewhere(String step) {
        List<String> parts = new ArrayList<>();
        for (Version v : Version.values()) {
            CustomObservation o = observations.get(v);
            if (o == null) {
                continue;
            }
            String r = answer(v, step);
            parts.add(v + " " + (o.status() != ObservationStatus.OK ? "관측 실패" : r == null ? "보내지 않음" : CustomObservation.SKIPPED.equals(r) ? "없는 기능" : r));
        }
        return String.join(", ", parts);
    }

    private static String join(List<Integer> codes) {
        return String.join(",", codes.stream().map(String::valueOf).toList());
    }

    /**
     * 그 요청을 받은 모든 버전이 똑같이 거절한 요청. 합쳐서 생긴 일이 아니므로 판정은 그대로다. 다만 이 입력으로는 그 요청이 성공했을 때의 결과를
     * 보지 못했다는 것을 알린다. answer는 앱이 거절하며 돌려준 본문 앞부분이다(비밀 값은 가렸다).
     */
    private List<Map<String, Object>> refusedEverywhere() {
        List<Map<String, Object>> out = new ArrayList<>();
        refusedEverywhere.forEach((step, codes) -> {
            List<Integer> accept = adapter.steps().stream().filter(x -> x.name().equals(step)).findFirst().map(Adapter.Step::accept).orElse(List.of());
            List<String> versions = Version.REQUIRED.stream().filter(v -> !failed(v) && codes.equals(observations.get(v).statuses().get(step)))
                    .map(Enum::name).toList();
            if (versions.isEmpty()) {
                return;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("step", step);
            m.put("responses", join(codes.stream().distinct().toList()));
            m.put("refused", codes.stream().filter(c -> c / 100 != 2 && !accept.contains(c)).count());
            m.put("sent", codes.size());
            m.put("versions", versions);
            String answer = refusalAnswers.getOrDefault(Version.MERGED, Map.of()).get(step);
            if (answer != null && !answer.isEmpty()) {
                m.put("answer", answer);
            }
            out.add(m);
        });
        return out;
    }

    /** 이 요청이 합치기 전 브랜치에서는 성공했는지. BASE에서 되던 것을 한 브랜치가 혼자 막은 요청은 아니라고 본다. */
    private boolean workedBefore(String step) {
        String base = answer(Version.BASE, step);
        String a = answer(Version.A, step);
        String b = answer(Version.B, step);
        return (succeeded(a) || succeeded(b)) && !(succeeded(base) && (refused(a) || refused(b)));
    }

    private String answer(Version v, String step) {
        return answers.getOrDefault(v, Map.of()).get(step);
    }

    /**
     * 브랜치에서는 성공했는데 합친 결과에서는 성공하지 못한 요청. 규칙이 없거나 accept에 적어 둔 거절이라 판정에 나오지 않아도 알린다.
     * 이 알림이 판정을 바꾸지는 않는다(재고가 먼저 동나는 것처럼 정상일 수도 있다). BASE에서 되던 요청을 한 브랜치가 혼자 막은 것은 뺀다.
     * 사람이 똑같은 상황을 정상이라고 확인해 두었으면 expectedBy에 그 기록을, 그 뒤 코드가 바뀐 브랜치가 있으면 changed에 그 이름을 적는다. 알림 자체는 지우지 않는다.
     * 아직 확인하지 않았고 확인할 수 있는 거절이면 confirm에 승인할 내용을 그대로 준다.
     */
    @Override
    Map<String, Object> notes() {
        Map<String, Object> notes = new LinkedHashMap<>();
        List<Map<String, Object>> refused = failedAfterMerge();
        if (!refused.isEmpty()) {
            notes.put("failedAfterMerge", refused);
        }
        List<Map<String, Object>> everywhere = refusedEverywhere();
        if (!everywhere.isEmpty()) {
            notes.put("refusedEverywhere", everywhere);
        }
        List<Map<String, Object>> after = followOnRefusals();
        if (!after.isEmpty()) {
            notes.put("followOnRefusals", after);
        }
        return notes;
    }

    /** 앞 요청이 거절돼 뒤따라 거절되거나 보내지 못한 요청. 이 상황으로는 그 요청이 된 결과를 보지 못했다는 것을 알린다. */
    private List<Map<String, Object>> followOnRefusals() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Adapter.Step s : adapter == null ? List.<Adapter.Step>of() : adapter.steps()) {
            Map<String, String> versions = new LinkedHashMap<>();
            String cause = null;
            for (Version v : Version.values()) {
                HttpProbe.FollowOn f = failed(v) ? null : followOns.getOrDefault(v, Map.of()).get(s.name());
                if (f != null) {
                    cause = cause == null ? f.cause() : cause;
                    List<Integer> all = observations.get(v).statuses().getOrDefault(s.name(), List.of());
                    versions.put(v.name(), f.at().isEmpty() ? "NOT_SENT"
                            : String.join(",", f.at().stream().map(i -> String.valueOf(all.get(i))).distinct().toList()));
                }
            }
            if (cause != null) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("step", s.name());
                m.put("cause", cause);
                m.put("versions", versions);
                out.add(m);
            }
        }
        return out;
    }

    /** 이 버전에서 이 요청이 받은 응답 가운데 앞의 거절을 뒤따른 것을 뺀 나머지. */
    private List<Integer> ownStatuses(Version v, String step) {
        List<Integer> all = observations.get(v).statuses().getOrDefault(step, List.of());
        HttpProbe.FollowOn f = followOns.getOrDefault(v, Map.of()).get(step);
        return f == null ? all : java.util.stream.IntStream.range(0, all.size()).filter(i -> !f.at().contains(i)).mapToObj(all::get).toList();
    }

    private List<Map<String, Object>> failedAfterMerge() {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, String> merged = answers.getOrDefault(Version.MERGED, Map.of());
        for (Adapter.Step s : adapter.steps()) {
            if (!refused(merged.get(s.name())) || !workedBefore(s.name())) {
                continue;
            }
            // 앞의 거절을 뒤따른 거절뿐이면 앞의 요청 하나만 알린다
            if (!failed(Version.MERGED) && followOns.getOrDefault(Version.MERGED, Map.of()).containsKey(s.name())
                    && ownStatuses(Version.MERGED, s.name()).stream().allMatch(c -> c / 100 == 2)) {
                continue;
            }
            Map<String, String> before = new LinkedHashMap<>();
            for (Version v : List.of(Version.BASE, Version.A, Version.B)) {
                String r = answer(v, s.name());
                if (r != null) {
                    before.put(v.name(), r);
                }
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("step", s.name());
            m.put("before", before);
            m.put("merged", merged.get(s.name()));
            m.put("rules", rules.stream().filter(r -> r.type() == Rule.Type.succeeds && r.step().equals(s.name())).map(Rule::id).toList());
            Rule.Seen seen = seen(s.name());
            // 성공해야 한다는 규칙이 있는 요청은 거절을 정상으로 확인할 수 없다
            if (seen != null && ((List<?>) m.get("rules")).isEmpty()) {
                List<Map<String, Object>> by = rules.stream()
                        .filter(r -> r.type() == Rule.Type.refusalExpected && r.step().equals(s.name()) && r.seen().same(seen))
                        .map(r -> confirmedBy(r, seen)).toList();
                m.put(by.isEmpty() ? "confirm" : "expectedBy", by.isEmpty() ? confirm(s.name(), seen) : by);
            }
            out.add(m);
        }
        return out;
    }

    /**
     * 합치기 전 브랜치에서는 되던 요청이 거절된 것 가운데 아무도 설명하지 않은 것. accept에 적은 응답, succeeds 규칙이 보는 요청,
     * 사람이 정상이라고 확인한 요청, 그 요청을 받은 모든 버전이 똑같이 거절한 요청은 뺀다. 고친 브랜치의 거절은 합친 결과와 응답이 같을 때만 그 확인을 따른다.
     */
    private Map<Version, List<String>> unexplained() {
        List<Object> confirmed = failedAfterMerge().stream().filter(m -> m.containsKey("expectedBy")).map(m -> m.get("step")).toList();
        Map<Version, List<String>> out = new EnumMap<>(Version.class);
        for (Version v : List.of(Version.MERGED, Version.FIXED)) {
            if (failed(v)) {
                continue;
            }
            List<String> list = new ArrayList<>();
            for (Adapter.Step s : adapter.steps()) {
                List<Integer> got = observations.get(v).statuses().getOrDefault(s.name(), List.of());
                List<Integer> codes = ownStatuses(v, s.name()).stream().filter(c -> c / 100 != 2 && !s.accept().contains(c)).distinct().toList();
                boolean known = watched(s.name()) || refusedEverywhere.containsKey(s.name())
                        || confirmed.contains(s.name()) && got.equals(observations.get(Version.MERGED).statuses().get(s.name()));
                if (!codes.isEmpty() && !known) {
                    list.add("요청 \"" + s.name() + "\" 응답 " + String.join(",", codes.stream().map(String::valueOf).toList()));
                }
            }
            out.put(v, list);
        }
        return out;
    }

    /** 이 요청에서 본 상황 전체. 네 버전을 끝까지 관측하지 못했거나 404, 5xx가 섞였으면 null(정상이라고 확인할 수 없다). */
    private Rule.Seen seen(String step) {
        Map<String, String> responses = new LinkedHashMap<>();
        for (Version v : Version.REQUIRED) {
            CustomObservation o = observations.get(v);
            if (o == null || o.status() != ObservationStatus.OK || o.responses().get(step) == null) {
                return null;
            }
            List<Integer> each = o.statuses().get(step);
            responses.put(v.name(), each == null ? o.responses().get(step) : String.join(",", each.stream().map(String::valueOf).toList()));
        }
        return branchA == null || branchB == null || !Rule.refusal(responses.get("MERGED")) ? null
                : new Rule.Seen(caseId(), setup(), branchA, branchB, responses, commits);
    }

    /** 연결 파일과 입력 값의 지문. 띄어쓰기나 필드 순서가 달라도 같다. */
    private String setup() {
        JsonMapper sorted = JsonMapper.builder().enable(tools.jackson.databind.cfg.JsonNodeFeature.WRITE_PROPERTIES_SORTED).build();
        String all = sorted.writeValueAsString(sorted.readTree(adapterJson)) + "\n" + sorted.writeValueAsString(parsed.value().values());
        return FourVersionRunner.sha256(all.getBytes(StandardCharsets.UTF_8)).substring(0, 16);
    }

    private Map<String, Object> confirmedBy(Rule r, Rule.Seen now) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id());
        m.put("title", r.title());
        List<String> changed = r.seen().changedSince(now, sameCode);
        if (!changed.isEmpty()) {
            m.put("changed", changed);
        }
        return m;
    }

    /** 사람이 이유(title)만 더해 승인하면 되는 규칙. id는 상황마다 다르고 같은 상황이면 늘 같다. */
    private static Map<String, Object> confirm(String step, Rule.Seen seen) {
        Map<String, Object> what = new LinkedHashMap<>();
        what.put("case", seen.caseId());
        what.put("setup", seen.setup());
        what.put("a", seen.a());
        what.put("b", seen.b());
        what.put("responses", seen.responses());
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("id", "REFUSAL_OK_" + FourVersionRunner.sha256((step + "\n" + what).getBytes(StandardCharsets.UTF_8)).substring(0, 8).toUpperCase(java.util.Locale.ROOT));
        what.put("commits", seen.commits()); // id를 정한 뒤에 넣는다. 커밋이 달라도 같은 상황이면 id가 같다
        rule.put("type", Rule.Type.refusalExpected.name());
        rule.put("step", step);
        rule.put("seen", what);
        return rule;
    }

    private static boolean succeeded(String response) {
        return response != null && !CustomObservation.SKIPPED.equals(response) && !refused(response);
    }

    private static boolean refused(String response) {
        return response != null && !CustomObservation.SKIPPED.equals(response)
                && Stream.of(response.split(",")).anyMatch(c -> !c.startsWith("2"));
    }

    @Override
    void fail(Version v, ObservationStatus status) {
        observations.put(v, CustomObservation.failed(status));
    }

    @Override
    Judged judge() {
        CustomJudge.Judgement j = CustomJudge.judge(parsed, rules, observations, parsed.ok() ? unexplained() : Map.of());
        Map<String, Object> checks = new LinkedHashMap<>();
        j.violations().forEach((v, list) -> {
            CustomObservation o = observations.get(v);
            Map<String, Object> c = new LinkedHashMap<>();
            c.put("passed", list.isEmpty());
            c.put("features", o.features());
            c.put("responses", o.responses());
            Map<String, Integer> tables = new LinkedHashMap<>();
            o.tables().forEach((t, rows) -> tables.put(t, rows.size()));
            c.put("tables", tables);
            c.put("violations", list.stream()
                    .map(x -> x.rule() + " " + x.subjectId() + ": 기대 " + x.expected() + ", 실제 " + x.actual()).toList());
            checks.put(v.name(), c);
        });
        return new Judged(j.verdict(), checks);
    }
}
