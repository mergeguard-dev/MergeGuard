package mergeguard.server;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Docker 없이 점검하는 "약한 격리"를 써도 되는지에 대한 사용자의 확인.
 *
 * <p>약한 격리에서는 점검하는 앱이 컨테이너 밖, 이 PC의 프로세스로 돈다. 네트워크, 파일, 자원에 제한이 없다.
 * 그래서 설정이 {@code confirm}이면 사람이 한 번 확인하기 전에는 점검하는 앱을 띄우지 않는다.
 * 확인은 터미널의 물음(시작 스크립트)이나 화면의 버튼으로 하고, 작업 폴더의 파일로 이 PC에 기억한다.
 *
 * <ul>
 * <li>{@code docker}: 컨테이너로 격리한다(기본).</li>
 * <li>{@code process}: 명시적으로 고른 약한 격리. 확인을 묻지 않는다(CI처럼 물을 사람이 없는 곳).</li>
 * <li>{@code confirm}: 확인이 기억돼 있으면 약한 격리, 없으면 점검을 거절한다.</li>
 * </ul>
 */
@Component
class WeakIsolation {
    static final String CODE = "WEAK_ISOLATION_NOT_CONFIRMED";
    static final String FILE = "weak-isolation.json";

    private final String configured;
    private final Path file;

    @Autowired
    WeakIsolation(MergeGuardProperties props) {
        this(props.isolation(), Path.of(props.dataDir()));
    }

    WeakIsolation(String configured, Path dataDir) {
        this.configured = configured;
        this.file = fileIn(dataDir);
    }

    /** 확인을 적어 두는 파일. 시작 스크립트도 같은 자리를 쓴다 */
    static Path fileIn(Path dataDir) {
        return dataDir.toAbsolutePath().normalize().resolve(FILE);
    }

    /** 확인을 물어야 하는 설정인가 */
    boolean asks() {
        return "confirm".equals(configured);
    }

    boolean confirmed() {
        return Files.isRegularFile(file);
    }

    /** 화면에 알릴 상태: docker, process, 또는 확인 전인 unconfirmed */
    String state() {
        if (!asks()) {
            return configured;
        }
        return confirmed() ? "process" : "unconfirmed";
    }

    /** 실행기에 넘길 격리 방식. 확인 전이면 점검하는 앱을 띄우지 않도록 여기서 거절한다 */
    String forRun() {
        String s = state();
        if ("unconfirmed".equals(s)) {
            throw new ApiException(HttpStatus.CONFLICT, CODE,
                    "Docker가 꺼져 있고 약한 격리로 점검해도 되는지 아직 확인하지 않았습니다. Docker를 켜고 MergeGuard를 다시 시작하거나, 화면 위의 알림에서 확인하세요");
        }
        return s;
    }

    /** @param via terminal 또는 screen */
    void confirm(String via) {
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "{\"confirmedAt\":\"" + Instant.now() + "\",\"via\":\"" + ("terminal".equals(via) ? "terminal" : "screen") + "\"}\n");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    void withdraw() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
