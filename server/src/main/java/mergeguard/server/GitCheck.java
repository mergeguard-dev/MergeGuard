package mergeguard.server;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import org.springframework.http.HttpStatus;

/**
 * 이 서버가 Git을 쓸 수 있는지. 처음 물을 때 한 번 정하고 서버가 꺼질 때까지 그대로 둔다(Git을 새로 설치하면 다시 켠다).
 * Git이 없어도 서버는 켜진다. 화면, 설정, AI 연결은 그대로 쓰고, 저장소를 읽는 일(불러오기, 점검, 예제)만 GIT_MISSING으로 막는다.
 * mergeguard 명령은 Git을 찾지 못하면 MERGEGUARD_GIT_MISSING=1을 넘긴다. 맥에서 개발 도구 없이 /usr/bin/git을 부르면
 * 설치 창이 뜨므로, 그때는 git을 불러 보지 않는다.
 */
final class GitCheck {
    static final String ENV = "MERGEGUARD_GIT_MISSING";
    static final String CODE = "GIT_MISSING";
    static final String MESSAGE = "Git이 필요합니다. MergeGuard는 저장소를 읽고 두 브랜치를 합쳐 볼 때 Git을 씁니다. Git을 설치한 뒤 MergeGuard를 다시 시작하세요";
    private static volatile Boolean available;

    private GitCheck() {
    }

    static boolean available() {
        Boolean a = available;
        if (a == null) {
            a = probe(System.getenv(ENV), "git");
            available = a;
        }
        return a;
    }

    /** missing이 "1"이면 불러 보지 않고 없다고 본다. 아니면 git --version이 10초 안에 0으로 끝나는지 본다. */
    static boolean probe(String missing, String git) {
        if ("1".equals(missing)) {
            return false;
        }
        try {
            Process p = new ProcessBuilder(git, "--version").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            if (!p.waitFor(10, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** 테스트만 쓴다. null이면 다음에 물을 때 다시 정한다. */
    static void set(Boolean v) {
        available = v;
    }

    /** Git이 없으면 GIT_MISSING으로 거절한다. 저장소를 읽는 요청의 맨 앞에서 부른다. */
    static void require() {
        if (!available()) {
            throw new ApiException(HttpStatus.CONFLICT, CODE, MESSAGE);
        }
    }
}
