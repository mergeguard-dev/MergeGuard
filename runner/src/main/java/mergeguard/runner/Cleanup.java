package mergeguard.runner;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 도중에 멈춘 실행 하나가 남긴 것을 치운다: 약한 격리로 띄운 앱, 컨테이너, 전용 네트워크, 임시 복제본.
 * docker 명령을 강제로 끝내도 컨테이너는 따로 남으므로, 실행기를 끝낸 쪽이 이 명령을 한 번 더 부른다.
 * 이름에 그 실행의 ID가 들어간 것만 건드리고, 실행 기록 폴더(runs)는 지우지 않는다.
 */
final class Cleanup {
    static final Pattern RUN_ID = Pattern.compile("^R\\d{8}-\\d{6}-[0-9a-f]{4}$");
    private static final Duration LIMIT = Duration.ofSeconds(30);

    private Cleanup() {
    }

    /**
     * @param docker 부를 docker 명령. null이면 Docker를 쓰지 않은 실행이라 컨테이너를 보지 않는다
     * @param tmp    실행기가 임시 복제본을 만드는 폴더
     * @param pause  컨테이너를 다시 확인하기 전에 기다리는 시간. 끝내기 직전에 보낸 생성 요청은 조금 늦게 나타날 수 있다
     * @return 남은 것이 없음을 확인했으면 true
     */
    static boolean run(String runId, String docker, Path tmp, Duration pause, PrintStream out) {
        if (!RUN_ID.matcher(runId).matches()) {
            throw new IllegalArgumentException("실행 ID 형식이 아닙니다: " + runId);
        }
        boolean clean = true;
        int apps = endApps(runId, tmp);
        if (apps > 0) {
            out.println("정리: 앱 프로세스 " + apps + "개 끝냄");
        }
        if (docker != null) {
            String name = "name=mergeguard-" + runId.toLowerCase(Locale.ROOT) + "-";
            remove(docker, name, out);
            try {
                Thread.sleep(pause.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            remove(docker, name, out);
            List<String> containers = list(List.of(docker, "ps", "-aq", "--filter", name));
            List<String> networks = list(List.of(docker, "network", "ls", "-q", "--filter", name));
            if (containers == null || networks == null) {
                out.println("정리: Docker에 연결하지 못해 남은 컨테이너가 있는지 확인하지 못함");
                clean = false;
            } else if (!containers.isEmpty() || !networks.isEmpty()) {
                out.println("정리: 지우지 못한 컨테이너 " + containers + ", 네트워크 " + networks);
                clean = false;
            }
        }
        for (Path work : workDirs(runId, tmp)) {
            delete(work);
            if (Files.exists(work)) {
                out.println("정리: 임시 폴더를 다 지우지 못함 " + work);
                clean = false;
            } else {
                out.println("정리: 임시 폴더 지움 " + work);
            }
        }
        if (clean) {
            out.println("정리: 끝");
        }
        return clean;
    }

    /**
     * 약한 격리에서 실행기만 먼저 죽으면 앱이 이 PC의 프로세스로 남는다. 이 실행의 임시 폴더에 있는 jar를 띄운 java만 끝낸다.
     * 윈도우는 다른 프로세스의 인자를 알려 주지 않아 찾지 못한다. 그때는 임시 폴더가 지워지지 않아 남았다고 알리게 된다.
     */
    private static int endApps(String runId, Path tmp) {
        String mine = tmp.resolve("mergeguard-" + runId + "-").toString();
        List<ProcessHandle> found = ProcessHandle.allProcesses().filter(p -> jarOf(p).startsWith(mine)).toList();
        for (ProcessHandle p : found) {
            p.destroyForcibly();
            try {
                p.onExit().get(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                // 끝나지 않았으면 아래에서 임시 폴더를 지우다 드러난다
            }
        }
        return found.size();
    }

    /** java -jar로 띄운 프로세스면 그 jar의 경로, 아니면 빈 글자 */
    private static String jarOf(ProcessHandle p) {
        String command = p.info().command().orElse("");
        if (!command.endsWith("java")) {
            return "";
        }
        List<String> args = List.of(p.info().arguments().orElse(new String[0]));
        int i = args.indexOf("-jar");
        return i < 0 || i + 1 >= args.size() ? "" : args.get(i + 1);
    }

    private static void remove(String docker, String name, PrintStream out) {
        List<String> containers = list(List.of(docker, "ps", "-aq", "--filter", name));
        if (containers != null && !containers.isEmpty()) {
            List<String> rm = new ArrayList<>(List.of(docker, "rm", "-f", "-v"));
            rm.addAll(containers);
            Exec.run(rm, null, LIMIT);
            out.println("정리: 컨테이너 " + containers.size() + "개 지움");
        }
        List<String> networks = list(List.of(docker, "network", "ls", "-q", "--filter", name));
        if (networks != null && !networks.isEmpty()) {
            List<String> rm = new ArrayList<>(List.of(docker, "network", "rm"));
            rm.addAll(networks);
            Exec.run(rm, null, LIMIT);
            out.println("정리: 네트워크 " + networks.size() + "개 지움");
        }
    }

    /** @return 찾은 ID. 명령이 실패하면 null(없다는 뜻이 아니다) */
    private static List<String> list(List<String> cmd) {
        Exec.Result r = Exec.run(cmd, null, LIMIT);
        return r.ok() ? r.output().lines().map(String::strip).filter(s -> !s.isEmpty()).toList() : null;
    }

    private static List<Path> workDirs(String runId, Path tmp) {
        try (Stream<Path> s = Files.list(tmp)) {
            return s.filter(p -> p.getFileName().toString().startsWith("mergeguard-" + runId + "-")).filter(Files::isDirectory).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private static void delete(Path root) {
        // 방금 끝낸 빌드가 마지막으로 쓴 파일이 늦게 나타나거나 윈도우에서 잠겨 있을 수 있어 몇 번 되풀이한다
        for (int i = 0; i < 5 && Files.exists(root); i++) {
            try (Stream<Path> walk = Files.walk(root)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                    p.toFile().setWritable(true);
                    p.toFile().delete();
                });
            } catch (IOException | java.io.UncheckedIOException e) {
                // 훑는 사이에 파일이 바뀌었다. 다시 훑는다
            }
            if (Files.exists(root)) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
    }
}
