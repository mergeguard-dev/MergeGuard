package mergeguard.server;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * 돌고 있는 점검이 이 PC에 띄운 것을 나중에 찾기 위한 표(runs/&lt;runId&gt;/leftover.json).
 * 서버가 갑자기 꺼지면 이 파일이 남고, 다음에 켤 때 그 실행의 것만 치운다.
 *
 * @param isolation 실행기에 넘긴 격리 방식
 * @param server    이 점검을 돌리던 서버
 * @param runner    실행기. 띄우기 전이면 null
 */
record Leftover(String isolation, Proc server, Proc runner) {
    static final String FILE = "leftover.json";

    static Leftover of(String isolation) {
        return new Leftover(isolation, Proc.of(ProcessHandle.current()), null);
    }

    Leftover runner(ProcessHandle p) {
        return new Leftover(isolation, server, Proc.of(p));
    }

    /** 프로세스 번호는 다시 쓰이므로 시작한 시각까지 같아야 같은 프로세스로 본다. */
    record Proc(long pid, Instant startedAt) {
        private static final Duration SAME = Duration.ofSeconds(2);

        static Proc of(ProcessHandle p) {
            return new Proc(p.pid(), p.info().startInstant().orElse(null));
        }

        Optional<ProcessHandle> alive() {
            return ProcessHandle.of(pid).filter(ProcessHandle::isAlive).filter(p -> startedAt != null && p.info().startInstant()
                    .map(t -> Duration.between(startedAt, t).abs().compareTo(SAME) <= 0).orElse(false));
        }
    }
}
