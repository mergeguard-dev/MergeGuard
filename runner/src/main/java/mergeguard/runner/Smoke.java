package mergeguard.runner;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import mergeguard.runner.probe.HttpProbe;
import mergeguard.runner.probe.ProbeCall;
import mergeguard.verdict.Version;

/**
 * 연결 시험. 브랜치 하나만 빌드해 띄우고 연결 파일의 요청과 관측이 실제로 되는지 본다.
 * 네 버전 점검을 돌리기 전에 연결 파일의 잘못(없는 주소, 약속하지 않은 응답, 배열이 아닌 관측)을 먼저 찾기 위한 것이다.
 * 판정은 하지 않고 기록 폴더도 만들지 않는다. 원본 저장소는 읽기만 한다.
 */
final class Smoke {
    record Request(Path repo, String ref, Path inputFile, Path adapterFile, String isolation, String image) {
    }

    private Smoke() {
    }

    /** @return 0 연결 동작, 3 실패 */
    static int run(Request req, PrintStream out) throws IOException {
        Domain domain = Domain.forInput(Files.readAllBytes(req.inputFile()), Files.readString(req.adapterFile()), "[]");
        if (!(domain instanceof CustomDomain) || !domain.parse()) {
            out.println("결과: 실패. 입력 또는 연결 파일이 형식에 맞지 않습니다");
            domain.judge().verdict().reasons().forEach(r -> out.println("  - " + r));
            return 3;
        }
        Optional<String> commit = GitWorkspace.isRepository(req.repo()) ? GitWorkspace.resolveCommit(req.repo(), req.ref())
                : Optional.empty();
        if (commit.isEmpty()) {
            out.println("결과: 실패. 저장소에서 " + req.ref() + " 을(를) 찾지 못했습니다: " + req.repo());
            return 3;
        }
        out.println("연결 시험: " + req.ref() + " (" + commit.get().substring(0, 7) + ")");
        Path work = Files.createTempDirectory("mergeguard-try-");
        try {
            Path src = work.resolve("src");
            Exec.Result cloned = GitWorkspace.cloneAt(req.repo(), commit.get(), src);
            if (!cloned.ok()) {
                return fail(out, "복제 실패", List.of(), cloned.output(), null);
            }
            domain.source(Version.A, src);
            Path root = domain.projectRoot(src);
            List<String> build = domain.buildCommand(root);
            if (build == null) {
                return fail(out, root.equals(src)
                        ? "빌드 도구를 찾지 못했습니다. 저장소 최상위에 gradlew(Gradle Wrapper) 또는 pom.xml(Maven)이 있어야 합니다"
                        : "빌드 도구를 찾지 못했습니다. " + src.relativize(root) + " 폴더(연결 파일의 projectDir)에 gradlew(Gradle Wrapper) 또는 pom.xml(Maven)이 있어야 합니다",
                        root.equals(src) ? List.of("프로젝트가 하위 폴더에 있으면 연결 파일에 \"projectDir\": \"<폴더>\" 를 적습니다") : List.of(), null, null);
            }
            Path evidence = Files.createDirectories(work.resolve("evidence"));
            long t0 = System.nanoTime();
            Exec.Result built = FourVersionRunner.buildRetrying(build, root, domain.buildLimit(), evidence.resolve("build.log"));
            Path repaired = evidence.resolve(MavenWrapper.REPAIR_LOG);
            if (Files.isRegularFile(repaired)) {
                Files.readAllLines(repaired).forEach(line -> out.println("  Maven  " + line));
            }
            Path jar = domain.artifact(root);
            out.printf("  빌드   %s  %.1f초  %s%n", String.join(" ", build), (System.nanoTime() - t0) / 1e9,
                    built.timedOut() ? "시간 초과" : jar == null ? "실패" : "정상");
            if (built.timedOut()) {
                return fail(out, "빌드가 " + domain.buildLimit().toSeconds() + "초 안에 끝나지 않았습니다. 처음에는 의존성을 받느라 오래 걸리니 한 번 더 시험하고, "
                        + "그래도 넘으면 연결 파일의 buildSeconds를 늘리거나 runTests를 false로 두세요", List.of(), built.output(), null);
            }
            if (jar == null && !built.ok()) {
                List<String> hints = BuildHints.build(built.output());
                return fail(out, "빌드가 실패했습니다(종료 코드 " + built.exit() + ")"
                        + (hints.isEmpty() ? ". 아래 빌드 로그 끝부분의 첫 오류를 보세요" : ""), hints, built.output(), null);
            }
            if (jar == null) {
                return fail(out, noJar(root), List.of(), built.output(), null);
            }

            Isolation isolation;
            try {
                isolation = "docker".equals(req.isolation()) ? Isolation.Docker.prepare(req.image(), work)
                        : new Isolation.LocalProcess();
            } catch (Isolation.Docker.PrepareFailed e) {
                boolean image = Isolation.Docker.PrepareFailed.IMAGE.equals(e.code());
                return fail(out, (image ? "Docker는 켜져 있지만 실행 이미지를 준비하지 못했습니다: " : "Docker에 연결하지 못했습니다: ") + e.getMessage(),
                        image ? List.of("잠시 뒤 다시 시험하거나, 터미널에서 docker pull " + req.image() + " 로 이미지를 먼저 받아 둡니다")
                                : List.of("Docker를 켠 뒤 다시 시험합니다"),
                        null, null);
            } catch (IOException e) {
                return fail(out, "실행 환경을 준비하지 못했습니다: " + e.getMessage(), List.of(), null, null);
            }
            ((CustomDomain) domain).singleVersion();
            ProbeCall call = domain.probeCall(FourVersionRunner.READY_SECONDS, Version.A);
            long t1 = System.nanoTime();
            Isolation.Outcome o = isolation.execute("try-" + commit.get().substring(0, 7), jar, call, work.resolve("run"), evidence);
            out.printf("  실행   %s  %.1f초%n", isolation.name(), (System.nanoTime() - t1) / 1e9);
            String appLog = Files.isRegularFile(evidence.resolve("app.log")) ? Files.readString(evidence.resolve("app.log")) : null;
            if (o.timedOut() || o.probe() == null) {
                return fail(out, o.timedOut() ? "실행 제한 시간을 넘겼습니다" : o.environmentError(), BuildHints.app(appLog), null, appLog);
            }
            HttpProbe.Result r = (HttpProbe.Result) o.probe();
            out.println("  기능   " + (r.features() == null ? "(알 수 없음)" : r.features().isEmpty() ? "(없음)" : String.join(", ", r.features())));
            for (int i = 0; i < r.steps().size(); i++) {
                out.println((i == 0 ? "  요청   " : "         ") + r.steps().get(i));
            }
            if (!"OK".equals(r.status())) {
                if (r.answer() != null) {
                    out.println(ANSWER + (r.answer().isEmpty() ? "(본문 없음)" : r.answer()));
                }
                return fail(out, "NOT_READY".equals(r.status()) ? r.detail() + ". 앱이 켜지지 못했거나 준비 확인 주소가 틀렸습니다" : r.detail(),
                        Stream.concat(order(domain, r).stream(), BuildHints.app(appLog).stream()).toList(), null, appLog);
            }
            r.responses().forEach((step, status) -> {
                if ("SKIPPED".equals(status)) {
                    out.println("         (건너뜀) " + step + ": 이 브랜치에 없는 기능");
                }
            });
            r.tables().forEach((name, rows) -> {
                out.println("  관측   " + name + " " + rows.size() + "행");
                rows.stream().limit(3).forEach(row -> out.println("         " + row));
            });
            out.println("결과: 연결이 동작합니다.");
            return 0;
        } finally {
            try (Stream<Path> walk = Files.walk(work)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    p.toFile().setWritable(true);
                    p.toFile().delete();
                });
            }
        }
    }

    /** 빌드는 끝났는데 실행할 jar를 하나로 못 정했을 때. 찾은 후보를 적어 artifact에 바로 옮겨 적을 수 있게 한다. */
    static String noJar(Path src) throws IOException {
        List<Path> found = new java.util.ArrayList<>();
        for (String dir : List.of("build/libs", "target")) {
            Path libs = src.resolve(dir);
            if (Files.isDirectory(libs)) {
                try (Stream<Path> s = Files.list(libs)) {
                    s.filter(p -> p.getFileName().toString().endsWith(".jar")).sorted().forEach(found::add);
                }
            }
        }
        found.addAll(CustomDomain.candidates(src));
        if (found.isEmpty()) {
            return "빌드는 끝났지만 실행할 jar가 없습니다(build/libs, target, 모듈 폴더). Spring Boot 플러그인이 jar를 만드는지(bootJar, spring-boot-maven-plugin) 확인하세요";
        }
        return "빌드는 끝났지만 실행할 jar를 하나로 정하지 못했습니다. 찾은 jar: "
                + String.join(", ", found.stream().limit(6).map(p -> src.relativize(p).toString().replace('\\', '/')).toList())
                + ". 연결 파일의 artifact에 실행할 것 하나를 적으세요(예: \"artifact\": \"" + src.relativize(found.get(0)).toString().replace('\\', '/') + "\")";
    }

    /** 앱이 돌려준 본문을 적는 줄의 머리글. 서버의 AutoSetup은 이 글로 시작하는 줄을 바깥 AI에 보내지 않는다. */
    static final String ANSWER = "  앱의 답  ";

    /** 거절된 요청이 있을 때, 먼저 만들어야 하는 것을 빠뜨리지 않았는지 보게 한다. 401과 403은 순서가 아니라 로그인 문제일 때가 많아 뺀다. */
    private static List<String> order(Domain domain, HttpProbe.Result r) {
        if (r.unexpected() == null || r.unexpected().step() == null || r.unexpected().status() == 401 || r.unexpected().status() == 403) {
            return List.of();
        }
        List<String> names = ((CustomDomain) domain).stepNames();
        return List.of("이 요청보다 먼저 만들어야 하는 것이 있는지 보세요(예: 주문보다 상품이 먼저). 요청은 연결 파일의 steps에 적힌 순서로 보냅니다: "
                + String.join(" → ", names));
    }

    private static int fail(PrintStream out, String why, List<String> hints, String buildLog, String appLog) {
        out.println("결과: 실패. " + why);
        hints.forEach(h -> out.println("  할 일: " + h));
        tail(out, "빌드 로그 끝부분", buildLog);
        tail(out, "앱 로그 끝부분", appLog);
        return 3;
    }

    private static void tail(PrintStream out, String title, String log) {
        if (log == null || log.isBlank()) {
            return;
        }
        List<String> lines = log.strip().lines().toList();
        out.println("--- " + title + " ---");
        lines.subList(Math.max(0, lines.size() - 25), lines.size()).forEach(out::println);
    }
}
