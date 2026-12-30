package mergeguard.runner;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import mergeguard.runner.probe.ProbeCall;
import mergeguard.runner.probe.ProbeResult;
import tools.jackson.databind.json.JsonMapper;

/** 빌드된 앱 하나를 새 환경에서 띄우고 관측값을 받아 온다. */
interface Isolation {
    /** 실행기 자체가 낸 결과. probe가 null이면 환경 문제로 관측을 얻지 못한 것이다. */
    record Outcome(ProbeResult probe, boolean timedOut, String environmentError) {
    }

    String name();

    /** 실행 환경 식별값(이미지 다이제스트 또는 JVM 버전). */
    String environmentId();

    Outcome execute(String label, Path jar, ProbeCall probe, Path workDir, Path evidenceDir);

    /** 같은 PC의 프로세스로 실행. 포트와 작업 폴더만 분리한다. Docker가 없을 때의 대안. */
    final class LocalProcess implements Isolation {
        @Override
        public String name() {
            return "process";
        }

        @Override
        public String environmentId() {
            return "host-jvm " + Runtime.version();
        }

        @Override
        public Outcome execute(String label, Path jar, ProbeCall probe, Path workDir, Path evidenceDir) {
            Process app = null;
            if (!probe.services().isEmpty()) {
                return new Outcome(null, false, "연결 파일의 services(함께 띄울 컨테이너)는 Docker 격리에서만 쓸 수 있음");
            }
            try {
                int port;
                try (ServerSocket s = new ServerSocket(0)) {
                    port = s.getLocalPort();
                }
                Files.createDirectories(workDir);
                List<String> cmd = new ArrayList<>(List.of("java", "-Duser.timezone=UTC", "-jar", jar.toString(),
                        "--server.port=" + port, "--server.address=127.0.0.1"));
                cmd.addAll(probe.appArgs());
                ProcessBuilder pb = new ProcessBuilder(cmd)
                        .directory(workDir.toFile())
                        .redirectErrorStream(true)
                        .redirectOutput(evidenceDir.resolve("app.log").toFile());
                pb.environment().putAll(probe.env());
                pb.environment().put("TZ", "UTC");
                app = pb.start();
                ProbeResult r = probe.inProcess().apply("http://127.0.0.1:" + port);
                return new Outcome(r, false, null);
            } catch (IOException e) {
                return new Outcome(null, false, "앱 프로세스를 시작하지 못함: " + e.getMessage());
            } finally {
                if (app != null) {
                    app.descendants().forEach(ProcessHandle::destroyForcibly);
                    app.destroyForcibly();
                    try {
                        app.waitFor(10, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }
    }

    /**
     * 버전마다 새 컨테이너. 네트워크 없음, 루트 파일시스템 읽기 전용, /tmp만 임시 메모리.
     * 앱과 관측 프로그램이 컨테이너 안 127.0.0.1로만 통신한다.
     */
    final class Docker implements Isolation {
        private static final Duration RUN_LIMIT = Duration.ofSeconds(120);
        /** 함께 띄운 서비스(DB 등)가 켜지기를 기다리는 시간. 실행 제한에 더한다. */
        private static final int SERVICE_SECONDS = 90;
        private final String imageRef;
        private final Path probeDir;
        private final String probeClasspath;

        private Docker(String imageRef, Path probeDir, String probeClasspath) {
            this.imageRef = imageRef;
            this.probeDir = probeDir;
            this.probeClasspath = probeClasspath;
        }

        /**
         * 준비하지 못한 이유를 나눠 알린다. Docker가 꺼진 것과 이미지를 받지 못한 것은 사용자가 할 일이 다르다.
         * code는 판정 보류 이유로 그대로 나간다.
         */
        static final class PrepareFailed extends IOException {
            /** Docker 데몬에 닿지 못함 */
            static final String DOCKER_OFF = "ISOLATION_UNAVAILABLE";
            /** Docker는 켜져 있으나 실행 이미지를 받거나 확인하지 못함(내려받기 한도, 오프라인, 프록시, 틀린 이미지 이름) */
            static final String IMAGE = "IMAGE_UNAVAILABLE";
            private final String code;

            PrepareFailed(String code, String message) {
                super(message);
                this.code = code;
            }

            String code() {
                return code;
            }
        }

        /**
         * @param image       태그 또는 다이제스트 참조
         * @param scratchRoot 관측 프로그램 사본을 둘 임시 폴더
         * @return 준비 실패 시 {@link PrepareFailed}에 이유 코드와 원인을 담는다
         */
        static Docker prepare(String image, Path scratchRoot) throws IOException {
            return prepare(image, scratchRoot, "docker");
        }

        /** @param docker 부를 docker 명령. 테스트에서 가짜 명령으로 바꾼다 */
        static Docker prepare(String image, Path scratchRoot, String docker) throws IOException {
            Exec.Result info = Exec.run(List.of(docker, "info", "--format", "{{.ServerVersion}}"), null,
                    Duration.ofSeconds(20));
            if (!info.ok()) {
                throw new PrepareFailed(PrepareFailed.DOCKER_OFF, "Docker 데몬에 연결하지 못함: " + info.output().strip());
            }
            Exec.Result inspect = inspectDigest(docker, image);
            if (!inspect.ok()) {
                Exec.Result pull = Exec.run(List.of(docker, "pull", "--quiet", image), null, Duration.ofMinutes(5));
                if (!pull.ok()) {
                    throw new PrepareFailed(PrepareFailed.IMAGE, "실행 이미지 " + image + "을(를) 받지 못함: "
                            + (pull.timedOut() ? "5분 안에 끝나지 않음" : lastLine(pull.output())));
                }
                inspect = inspectDigest(docker, image);
            }
            String digestRef = inspect.ok() ? inspect.output().strip() : "";
            if (digestRef.isEmpty()) {
                throw new PrepareFailed(PrepareFailed.IMAGE, "실행 이미지 " + image + "의 다이제스트를 확인하지 못함");
            }

            // 관측 프로그램(이 실행기의 클래스패스)을 컨테이너에 읽기 전용으로 넘길 사본
            Path dir = scratchRoot.resolve("probe");
            Path lib = Files.createDirectories(dir.resolve("lib"));
            List<String> cp = new ArrayList<>(List.of("/mg/lib/*"));
            int n = 0;
            for (String entry : System.getProperty("java.class.path").split(java.io.File.pathSeparator)) {
                Path p = Path.of(entry);
                if (Files.isRegularFile(p)) {
                    Files.copy(p, lib.resolve(p.getFileName()), StandardCopyOption.REPLACE_EXISTING);
                } else if (Files.isDirectory(p)) {
                    String name = "classes" + (n++);
                    copyTree(p, dir.resolve(name));
                    cp.add("/mg/" + name);
                }
            }
            readableByAll(dir);
            return new Docker(digestRef, dir, String.join(":", cp));
        }

        /** docker가 남긴 글의 마지막 줄. 원인(429, 연결 실패 등)은 보통 끝줄에 있다 */
        static String lastLine(String output) {
            String[] lines = output.strip().split("\\R");
            String last = lines[lines.length - 1].strip();
            return last.isEmpty() ? "원인을 알 수 없음" : last.length() > 300 ? last.substring(0, 300) + "…" : last;
        }

        private static Exec.Result inspectDigest(String docker, String image) {
            return Exec.run(List.of(docker, "image", "inspect", "--format", "{{index .RepoDigests 0}}", image),
                    null, Duration.ofSeconds(20));
        }

        private static void copyTree(Path from, Path to) throws IOException {
            try (Stream<Path> walk = Files.walk(from)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    Path target = to.resolve(from.relativize(p).toString());
                    if (Files.isDirectory(p)) {
                        Files.createDirectories(target);
                    } else {
                        Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }

        @Override
        public String name() {
            return "docker";
        }

        @Override
        public String environmentId() {
            return imageRef;
        }

        @Override
        public Outcome execute(String label, Path jar, ProbeCall probe, Path workDir, Path evidenceDir) {
            String container = "mergeguard-" + label.toLowerCase(java.util.Locale.ROOT);
            List<mergeguard.custom.Adapter.Service> services = probe.services();
            String network = services.isEmpty() ? "none" : container + "-net";
            List<String> started = new ArrayList<>();
            try {
                // 서비스가 있으면 바깥으로 나가지 못하는 전용 네트워크에 앱과 함께 둔다. 이미지는 내려받지 않는다.
                for (mergeguard.custom.Adapter.Service sv : services) {
                    if (!Exec.run(List.of("docker", "image", "inspect", "--format", "{{.Id}}", sv.image()), null,
                            Duration.ofSeconds(20)).ok()) {
                        return new Outcome(null, false, "서비스 이미지 " + sv.image() + "이(가) 이 PC에 없음. MergeGuard는 이미지를 "
                                + "내려받지 않는다. 터미널에서 docker pull " + sv.image() + " 을 직접 실행한 뒤 다시 시도");
                    }
                }
                if (!services.isEmpty()) {
                    Exec.Result net = Exec.run(List.of("docker", "network", "create", "--internal", network), null,
                            Duration.ofSeconds(30));
                    if (!net.ok()) {
                        return new Outcome(null, false, "격리 네트워크를 만들지 못함: " + tail(net.output()));
                    }
                }
                for (mergeguard.custom.Adapter.Service sv : services) {
                    String name = container + "-" + sv.name();
                    List<String> run = new ArrayList<>(List.of("docker", "run", "-d", "--rm", "--pull", "never", "--name", name,
                            "--network", network, "--network-alias", sv.name(), "--memory", "768m", "--cpus", "2",
                            "--pids-limit", "512"));
                    run.addAll(SERVICE_PRIVILEGES);
                    run.addAll(List.of("-e", "TZ=UTC"));
                    sv.env().forEach((k, v) -> run.addAll(List.of("-e", k + "=" + v)));
                    run.add(sv.image());
                    Exec.Result up = Exec.run(run, null, Duration.ofSeconds(60));
                    if (!up.ok()) {
                        return new Outcome(null, false, "서비스 " + sv.name() + "(" + sv.image() + ")를 켜지 못함: " + tail(up.output()));
                    }
                    started.add(name);
                }

                Path in = Files.createDirectories(workDir.resolve("in"));
                Path out = Files.createDirectories(workDir.resolve("out"));
                JsonMapper.builder().build().writeValue(in.resolve("probe-input.json").toFile(), probe.input());
                // 컨테이너 사용자와 무관하게 결과를 쓸 수 있게 한다(임시 폴더, 실행 후 삭제).
                out.toFile().setWritable(true, false);
                // 앱은 관리자가 아닌 계정으로 돈다. 넘겨주는 파일은 그 계정이 읽을 수 있어야 한다.
                readableByAll(in);
                readableByAll(jar);

                StringBuilder wait = new StringBuilder();
                for (mergeguard.custom.Adapter.Service sv : services) {
                    if (sv.port() > 0) {
                        wait.append("timeout ").append(SERVICE_SECONDS).append(" bash -c 'until (exec 3<>/dev/tcp/")
                                .append(sv.name()).append('/').append(sv.port()).append(") 2>/dev/null; do sleep 0.5; done' || { echo '서비스 ")
                                .append(sv.name()).append(':').append(sv.port()).append(" 이(가) ").append(SERVICE_SECONDS)
                                .append("초 안에 열리지 않음'; exit 70; }; ");
                    }
                }
                String script = wait + "java -Duser.timezone=UTC -jar /app/app.jar --server.port=8080 "
                        + String.join(" ", probe.appArgs()) + " >/out/app.log 2>&1 & "
                        + "java -cp '" + probeClasspath + "' " + probe.mainClass() + " "
                        + "http://127.0.0.1:8080 /in/probe-input.json /out/probe-result.json";
                List<String> cmd = new ArrayList<>(List.of("docker", "run", "--rm", "--name", container,
                        "--network", network, "--read-only", "--tmpfs", "/tmp",
                        // 상대 경로에 로그나 파일 DB를 쓰는 앱도 켜지게, 쓸 수 있는 /tmp에서 띄운다
                        "--workdir", "/tmp",
                        "--memory", "768m", "--cpus", "2", "--pids-limit", "512"));
                cmd.addAll(appPrivileges(containerUser(workDir)));
                cmd.addAll(List.of("-e", "TZ=UTC"));
                probe.env().forEach((k, v) -> cmd.addAll(List.of("-e", k + "=" + v)));
                cmd.addAll(List.of(
                        "-v", jar.toAbsolutePath() + ":/app/app.jar:ro",
                        "-v", probeDir.toAbsolutePath() + ":/mg:ro",
                        "-v", in.toAbsolutePath() + ":/in:ro",
                        "-v", out.toAbsolutePath() + ":/out",
                        imageRef, "sh", "-c", script));
                Exec.Result run = Exec.run(cmd, null, Map.of(),
                        services.isEmpty() ? RUN_LIMIT : RUN_LIMIT.plusSeconds(SERVICE_SECONDS), evidenceDir.resolve("container.log"));
                if (run.timedOut()) {
                    Exec.run(List.of("docker", "rm", "-f", container), null, Duration.ofSeconds(30));
                }
                Path appLog = out.resolve("app.log");
                if (Files.exists(appLog)) {
                    Files.copy(appLog, evidenceDir.resolve("app.log"), StandardCopyOption.REPLACE_EXISTING);
                }
                if (run.timedOut()) {
                    return new Outcome(null, true, null);
                }
                Path result = out.resolve("probe-result.json");
                if (!Files.exists(result)) {
                    return new Outcome(null, false,
                            "컨테이너가 관측 결과 없이 종료(exit " + run.exit() + "): " + tail(run.output()));
                }
                ProbeResult r = JsonMapper.builder().build().readValue(result.toFile(), probe.resultType());
                return new Outcome(r, false, null);
            } catch (IOException | RuntimeException e) {
                return new Outcome(null, false, "컨테이너 실행 준비 실패: " + e.getMessage());
            } finally {
                for (String name : started) {
                    Exec.run(List.of("docker", "logs", "--tail", "200", name), null, Map.of(), Duration.ofSeconds(20),
                            evidenceDir.resolve("service-" + name.substring(container.length() + 1) + ".log"));
                    Exec.run(List.of("docker", "rm", "-f", "-v", name), null, Duration.ofSeconds(30));
                }
                if (!services.isEmpty()) {
                    Exec.run(List.of("docker", "network", "rm", network), null, Duration.ofSeconds(30));
                }
            }
        }

        /** 폴더 주인이 관리자이거나 주인을 알 수 없을 때 쓰는 계정(nobody). 이미지에 계정이 없어도 번호로 실행된다. */
        static final String NOBODY = "65534:65534";

        /**
         * 함께 띄우는 서비스(DB 등)의 권한. 기본 권한을 모두 빼고, 공식 DB 이미지가 시작할 때 데이터 폴더의 주인을 바꾸고
         * 전용 계정으로 내려가는 데 쓰는 다섯 가지만 돌려준다. 실행 중에 권한을 새로 얻지 못하게 한다.
         */
        static final List<String> SERVICE_PRIVILEGES = List.of("--cap-drop", "ALL",
                "--cap-add", "CHOWN", "--cap-add", "DAC_OVERRIDE", "--cap-add", "FOWNER",
                "--cap-add", "SETGID", "--cap-add", "SETUID",
                "--security-opt", "no-new-privileges");

        /** 점검할 앱의 권한: 관리자가 아닌 계정, 리눅스 권한(capability) 없음, 실행 중 권한 상승 금지. */
        static List<String> appPrivileges(String user) {
            return List.of("--user", user, "--cap-drop", "ALL", "--security-opt", "no-new-privileges");
        }

        /**
         * 앱을 실행할 계정. 작업 폴더 주인의 번호를 쓰면 리눅스에서 넘겨준 파일을 읽고 결과를 쓸 수 있고, 남는 파일도 그 주인의 것이 된다.
         * 주인이 관리자(0)이거나 번호를 알 수 없으면(윈도우) nobody로 실행한다.
         */
        static String containerUser(Path workDir) {
            try {
                int uid = (Integer) Files.getAttribute(workDir, "unix:uid");
                int gid = (Integer) Files.getAttribute(workDir, "unix:gid");
                return uid > 0 ? uid + ":" + gid : NOBODY;
            } catch (IOException | RuntimeException e) {
                return NOBODY;
            }
        }

        /** 파일이나 폴더(아래 전부)를 누구나 읽을 수 있게 한다. 권한을 못 바꾸는 파일 시스템에서는 그대로 둔다. */
        static void readableByAll(Path root) throws IOException {
            if (!Files.exists(root)) {
                return;
            }
            try (Stream<Path> walk = Files.walk(root)) {
                for (Path p : (Iterable<Path>) walk::iterator) {
                    p.toFile().setReadable(true, false);
                    if (Files.isDirectory(p)) {
                        p.toFile().setExecutable(true, false);
                    }
                }
            }
        }

        private static String tail(String s) {
            String t = s.strip();
            return t.length() <= 300 ? t : t.substring(t.length() - 300);
        }
    }
}
