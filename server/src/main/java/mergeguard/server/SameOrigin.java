package mergeguard.server;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 다른 사이트의 페이지가 이 PC의 서버를 시켜 무언가를 바꾸지 못하게 한다.
 * 브라우저가 보낸 요청(Origin이 있음)이면 이 서버의 화면에서 온 것만 받는다. 터미널과 스크립트는 Origin이 없다.
 */
@Component
class SameOrigin {
    private final Set<String> allowed;

    SameOrigin(MergeGuardProperties props) {
        this.allowed = Set.copyOf(props.corsOrigins());
    }

    void check(HttpServletRequest req) {
        String origin = req.getHeader("Origin");
        if (origin == null) {
            return;
        }
        String self = req.getScheme() + "://" + req.getHeader("Host");
        if (!origin.equals(self) && !allowed.contains(origin)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ORIGIN", "이 서버의 화면에서 보낸 요청만 받습니다");
        }
    }
}
