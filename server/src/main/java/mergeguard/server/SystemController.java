package mergeguard.server;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 이 PC의 Docker 상태와 서버 끄기. */
@RestController
@RequestMapping("/api/system")
class SystemController {
    private final WeakIsolation weak;
    private final ApprovalToken approval;
    private final DockerCheck docker = new DockerCheck("docker");
    /** 테스트에서 바꾼다 */
    Runnable exit = () -> System.exit(0);

    SystemController(WeakIsolation weak, ApprovalToken approval) {
        this.weak = weak;
        this.approval = approval;
    }

    /**
     * 점검에 Docker가 필요한지, 지금 닿는지. 서버를 켠 뒤에도 Docker는 꺼지고 켜지므로 화면이 되풀이해 묻는다.
     * docker 명령이 느릴 수 있어 /api/system과 나눴다. 약한 격리면 Docker를 불러 보지 않는다.
     */
    @GetMapping("/docker")
    Map<String, Object> docker() {
        boolean needed = "docker".equals(weak.state());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("needed", needed);
        m.put("available", needed ? docker.available() : null);
        return m;
    }

    /**
     * 서버를 끈다. 윈도우에는 프로세스에 끝내 달라고 알리는 신호가 없어 mergeguard stop이 이것을 부른다.
     * 작업 폴더의 승인용 값을 읽을 수 있는 터미널 명령만 받는다.
     */
    @PostMapping("/stop")
    ResponseEntity<Map<String, Object>> stop(HttpServletRequest req) {
        if (!approval.matches(req)) {
            throw new ApiException(HttpStatus.FORBIDDEN, ApprovalToken.CODE, "서버 끄기는 터미널의 mergeguard stop만 할 수 있습니다");
        }
        // 이 응답이 나간 뒤에 꺼지기 시작한다(웹 서버가 진행 중인 요청을 마저 보낸다)
        new Thread(exit, "mergeguard-stop").start();
        return ResponseEntity.accepted().body(Map.of("stopping", true));
    }
}
