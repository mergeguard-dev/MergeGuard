package mergeguard.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 다른 사이트의 페이지가 폼이나 스크립트로 이 PC의 서버에 실행, 결정, 등록을 시키지 못하게 한다.
 * 무언가를 바꾸는 요청(POST, PUT, PATCH, DELETE)은
 * <ul>
 * <li>본문이 있으면 Content-Type이 application/json이어야 한다. 폼이 보낼 수 있는 형식은 받지 않는다.</li>
 * <li>브라우저가 보낸 요청(Origin이 있음)이면 이 서버의 화면에서 온 것이어야 한다.</li>
 * </ul>
 * 터미널(CLI)과 플러그인(MCP)은 Origin 없이 JSON으로 보내므로 그대로 된다.
 */
@Component
class FormPostGuard extends OncePerRequestFilter {
    private static final Set<String> CHANGING = Set.of("POST", "PUT", "PATCH", "DELETE");
    private final Set<String> allowed;

    FormPostGuard(MergeGuardProperties props) {
        this.allowed = Set.copyOf(props.corsOrigins());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        if (CHANGING.contains(req.getMethod())) {
            String origin = req.getHeader("Origin");
            if (origin != null && !origin.equals(req.getScheme() + "://" + req.getHeader("Host")) && !allowed.contains(origin)) {
                refuse(res, HttpStatus.FORBIDDEN, "FORBIDDEN_ORIGIN", "이 서버의 화면에서 보낸 요청만 받습니다");
                return;
            }
            String type = req.getContentType();
            boolean json = type != null && type.strip().toLowerCase(java.util.Locale.ROOT).startsWith("application/json");
            boolean body = req.getContentLengthLong() > 0 || req.getHeader("Transfer-Encoding") != null;
            if (!json && (body || type != null)) {
                refuse(res, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "JSON_REQUIRED", "본문은 Content-Type: application/json 으로 보내야 합니다");
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private static void refuse(HttpServletResponse res, HttpStatus status, String code, String message) throws IOException {
        res.setStatus(status.value());
        res.setContentType("application/json;charset=UTF-8");
        res.getOutputStream().write(("{\"error\":\"" + code + "\",\"message\":\"" + message + "\",\"details\":[]}").getBytes(StandardCharsets.UTF_8));
    }
}
