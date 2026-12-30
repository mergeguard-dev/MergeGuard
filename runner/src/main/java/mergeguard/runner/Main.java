package mergeguard.runner;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 사용법
 *   mergeguard-run run --repo <실험 저장소> --a <브랜치> --b <브랜치> --input <입력.json (공지 또는 예약)>
 *                      [--fixed <수정 브랜치>] [--parent <원래 실행 ID>]
 *                      [--isolation docker|process] [--image <이미지>] [--runs <기록 폴더>]
 *                      [--adapter <연결 파일> --rules <승인된 규칙>]  (직접 등록한 프로젝트)
 *                      [--build-cache <폴더>]  (같은 커밋을 이미 빌드해 둔 것이 이 폴더에 있으면 다시 빌드하지 않는다. 입력 여러 개를 한 번에 점검할 때)
 *                      [--pin-a <커밋> --pin-b <커밋> [--pin-fixed <커밋>]]  (브랜치 이름 대신 이 커밋으로 실행한다)
 *   mergeguard-run replay <실행 ID> [--runs <기록 폴더>]
 *   mergeguard-run try --repo <저장소> --ref <브랜치> --input <입력.json> --adapter <연결 파일>
 *                      [--isolation docker|process] [--image <이미지>]   (연결 시험: 브랜치 하나만 띄워 요청과 관측 확인)
 *   mergeguard-run cleanup <실행 ID> [--isolation docker|process]   (도중에 멈춘 실행이 남긴 컨테이너, 네트워크, 임시 폴더 치우기)
 *
 * 종료 코드(cleanup은 0 다 치움, 1 남았거나 확인 못 함): 0 PASS, 1 VIOLATION, 2 TEXT_CONFLICT, 3 INCONCLUSIVE, 4 INVALID_INPUT, 64 사용법 오류
 */
public final class Main {
    /**
     * 각 버전을 띄울 실행 이미지. 태그만 쓰면 같은 이름으로 다른 이미지가 올라올 수 있어 다이제스트로 고정한다(태그는 사람이 읽으라고 남겼고, Docker는 다이제스트만 본다).
     * 여러 플랫폼을 묶은 목록의 다이제스트라 Intel(linux/amd64)과 Apple Silicon(linux/arm64) 모두 같은 값으로 받는다. 2026-12-26에 Docker Hub에서 확인했다.
     * 바꿀 때는 docker buildx imagetools inspect eclipse-temurin:21-jre 의 Digest를 적고 두 플랫폼이 들어 있는지 본다.
     */
    static final String DEFAULT_IMAGE = "eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b";

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 0) {
            usage();
            return;
        }
        Map<String, String> opt = new LinkedHashMap<>();
        List<String> positional = new ArrayList<>();
        for (int i = 1; i < args.length; i++) {
            if (args[i].startsWith("--")) {
                if (i + 1 >= args.length) {
                    usage();
                    return;
                }
                opt.put(args[i].substring(2), args[++i]);
            } else {
                positional.add(args[i]);
            }
        }
        if (!knownIsolation(opt.get("isolation"))) {
            new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err), true,
                    java.nio.charset.StandardCharsets.UTF_8)
                    .println("알 수 없는 격리 방식입니다: " + opt.get("isolation") + " (docker 또는 process)");
            System.exit(64);
            return;
        }
        if (args[0].equals("try")) {
            for (String k : List.of("repo", "ref", "input", "adapter")) {
                if (!opt.containsKey(k)) {
                    usage();
                    return;
                }
            }
            System.exit(Smoke.run(new Smoke.Request(Path.of(opt.get("repo")), opt.get("ref"), Path.of(opt.get("input")),
                    Path.of(opt.get("adapter")), opt.getOrDefault("isolation", "docker"),
                    opt.getOrDefault("image", DEFAULT_IMAGE)),
                    new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true,
                            java.nio.charset.StandardCharsets.UTF_8)));
            return;
        }
        if (args[0].equals("cleanup")) {
            if (positional.size() != 1 || !Cleanup.RUN_ID.matcher(positional.get(0)).matches()) {
                usage();
                return;
            }
            System.exit(Cleanup.run(positional.get(0), "process".equals(opt.get("isolation")) ? null : "docker",
                    Path.of(System.getProperty("java.io.tmpdir")), java.time.Duration.ofSeconds(1),
                    new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), true,
                            java.nio.charset.StandardCharsets.UTF_8)) ? 0 : 1);
            return;
        }
        Path runs = Path.of(opt.getOrDefault("runs", "runs"));
        FourVersionRunner.Request req;
        JsonNode parent = null;
        switch (args[0]) {
            case "run" -> {
                for (String k : List.of("repo", "a", "b", "input")) {
                    if (!opt.containsKey(k)) {
                        usage();
                        return;
                    }
                }
                // --pin-*과 --build-cache는 입력 여러 개를 한 번에 점검할 때 서버가 준다. 모든 입력을 같은 커밋에서 돌리고 빌드를 한 번만 하려는 것이다
                req = new FourVersionRunner.Request(Path.of(opt.get("repo")), opt.get("a"), opt.get("b"),
                        opt.get("fixed"), opt.get("pin-a"), opt.get("pin-b"), opt.containsKey("fixed") ? opt.get("pin-fixed") : null,
                        Path.of(opt.get("input")),
                        opt.getOrDefault("isolation", "docker"), opt.getOrDefault("image", DEFAULT_IMAGE), runs,
                        opt.get("parent"), opt.containsKey("fixed") ? "fixed-recheck" : "run",
                        path(opt.get("adapter")), path(opt.get("rules")), path(opt.get("build-cache")));
            }
            case "replay" -> {
                if (positional.size() != 1) {
                    usage();
                    return;
                }
                Path parentDir = runs.resolve(positional.get(0));
                parent = JsonMapper.builder().build().readTree(parentDir.resolve("run.json").toFile());
                JsonNode versions = parent.path("versions");
                if (!versions.has("A") || !versions.has("B")) {
                    System.err.println("no version ids in parent run, cannot replay: " + positional.get(0));
                    System.exit(64);
                    return;
                }
                JsonNode project = parent.path("project");
                String fixedRef = project.path("refFixed").isString() ? project.path("refFixed").asString() : null;
                String image = parent.path("environment").path("id").asString();
                String isolation = parent.path("environment").path("isolation").asString();
                // 입력은 원래 실행에 고정해 둔 사본을, 버전은 저장된 커밋 ID를 쓴다.
                req = new FourVersionRunner.Request(Path.of(project.path("repo").asString()),
                        project.path("refA").asString(), project.path("refB").asString(), fixedRef,
                        versions.path("A").asString(), versions.path("B").asString(),
                        fixedRef == null ? null : versions.path("FIXED").asString(),
                        parentDir.resolve("input.json"), isolation, "docker".equals(isolation) ? image : DEFAULT_IMAGE,
                        runs, positional.get(0), "replay", existing(parentDir.resolve("adapter.json")),
                        existing(parentDir.resolve("rules.json")));
            }
            default -> {
                usage();
                return;
            }
        }

        FourVersionRunner runner = new FourVersionRunner(req);
        Map<String, Object> rec = runner.run();
        if (parent != null) {
            Map<String, Object> cmp = new LinkedHashMap<>();
            cmp.put("sameInput", Objects.equals(parent.path("inputSha256").asString(), rec.get("inputSha256")));
            cmp.put("sameVersions", JsonMapper.builder().build().valueToTree(rec.get("versions"))
                    .equals(parent.path("versions")));
            cmp.put("sameObservations", JsonMapper.builder().build().valueToTree(rec.get("observationSha256"))
                    .equals(parent.path("observationSha256")));
            cmp.put("sameVerdict", Objects.equals(parent.path("verdictSha256").asString(), rec.get("verdictSha256")));
            rec.put("comparedToParent", cmp);
        }
        runner.write();
        Report.print(rec, runs.resolve(runner.runId()));
        System.exit(switch (String.valueOf(((Map<?, ?>) rec.get("verdict")).get("outcome"))) {
            case "PASS" -> 0;
            case "VIOLATION" -> 1;
            case "TEXT_CONFLICT" -> 2;
            case "INCONCLUSIVE" -> 3;
            default -> 4;
        });
    }

    private static Path path(String s) {
        return s == null ? null : Path.of(s);
    }

    /**
     * 격리 방식은 docker와 process뿐이다. 아래 코드는 docker가 아니면 process(컨테이너 없이 이 PC의 프로세스)로 띄우므로,
     * 모르는 값을 그대로 두면 약한 격리로 실행된다. 그래서 모르는 값은 실행 전에 거절한다. 값이 없으면 기본값 docker다.
     */
    static boolean knownIsolation(String value) {
        return value == null || value.equals("docker") || value.equals("process");
    }

    private static Path existing(Path p) {
        return java.nio.file.Files.isRegularFile(p) ? p : null;
    }

    private static void usage() {
        new java.io.PrintStream(new java.io.FileOutputStream(java.io.FileDescriptor.err), true,
                java.nio.charset.StandardCharsets.UTF_8).println("""
                mergeguard-run run --repo <실험 저장소> --a <브랜치> --b <브랜치> --input <입력.json (공지 또는 예약)>
                                   [--fixed <수정 브랜치>] [--parent <원래 실행 ID>]
                                   [--isolation docker|process] [--image <이미지>] [--runs <기록 폴더>]
                                   [--adapter <연결 파일> --rules <승인된 규칙>]
                                   [--build-cache <폴더>] [--pin-a <커밋> --pin-b <커밋> [--pin-fixed <커밋>]]
                mergeguard-run replay <실행 ID> [--runs <기록 폴더>]
                mergeguard-run try --repo <저장소> --ref <브랜치> --input <입력.json> --adapter <연결 파일>
                                   [--isolation docker|process] [--image <이미지>]
                mergeguard-run cleanup <실행 ID> [--isolation docker|process]""");
        System.exit(64);
    }
}
