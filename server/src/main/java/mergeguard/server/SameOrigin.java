package mergeguard.server;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 다른 사이트의 페이지가 이 PC의 서버를 읽거나 시키지 못하게 한다.
 * <ul>
 * <li>모든 요청: Host가 이 PC를 가리키는 이름(localhost, 127.0.0.1, [::1])이어야 한다. 바깥 도메인 이름을 이 PC 주소로 돌려
 * 같은 출처인 척하는 공격(DNS 리바인딩)을 막는다.</li>
 * <li>{@link #check}: 브라우저가 보낸 요청(Origin이 있음)이면 이 서버의 화면에서 온 것만 받는다. 터미널과 스크립트는 Origin이 없다.</li>
 * <li>{@link #screenOnly}: 키와 토큰을 다루는 요청은 이 서버의 화면에서 온 것만 받는다. Origin이 없어도 거절한다.</li>
 * </ul>
 */
@Component
class SameOrigin extends OncePerRequestFilter {
    private static final Set<String> LOCAL = Set.of("localhost", "127.0.0.1", "[::1]");
    private final Set<String> allowed;
    private final Set<String> hosts = new HashSet<>(LOCAL);

    SameOrigin(MergeGuardProperties props) {
        this.allowed = Set.copyOf(props.corsOrigins());
        for (String o : allowed) {
            try {
                String h = URI.create(o).getHost();
                if (h != null) {
                    hosts.add(h.toLowerCase(java.util.Locale.ROOT));
                }
            } catch (IllegalArgumentException e) {
                // 주소가 아닌 값은 건너뛴다
            }
        }
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        if (!hosts.contains(hostName(req.getHeader("Host")))) {
            res.setStatus(HttpStatus.FORBIDDEN.value());
            res.setContentType("application/json;charset=UTF-8");
            res.getOutputStream().write("{\"error\":\"FORBIDDEN_HOST\",\"message\":\"이 PC의 주소(localhost, 127.0.0.1)로 연 요청만 받습니다\",\"details\":[]}".getBytes(StandardCharsets.UTF_8));
            return;
        }
        chain.doFilter(req, res);
    }

    /** Host 헤더에서 포트를 뗀 이름. 읽을 수 없으면 빈 글자. */
    static String hostName(String host) {
        if (host == null) {
            return "";
        }
        String h = host.strip().toLowerCase(java.util.Locale.ROOT);
        if (h.startsWith("[")) {
            int end = h.indexOf(']');
            return end < 0 ? "" : h.substring(0, end + 1);
        }
        int colon = h.indexOf(':');
        return colon < 0 ? h : h.substring(0, colon);
    }

    void check(HttpServletRequest req) {
        String origin = req.getHeader("Origin");
        if (origin != null) {
            match(req, origin);
        }
    }

    void screenOnly(HttpServletRequest req) {
        String origin = req.getHeader("Origin");
        if (origin == null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ORIGIN", "이 요청은 MergeGuard 화면에서만 할 수 있습니다");
        }
        match(req, origin);
    }

    private void match(HttpServletRequest req, String origin) {
        String self = req.getScheme() + "://" + req.getHeader("Host");
        if (!origin.equals(self) && !allowed.contains(origin)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ORIGIN", "이 서버의 화면에서 보낸 요청만 받습니다");
        }
    }
}
