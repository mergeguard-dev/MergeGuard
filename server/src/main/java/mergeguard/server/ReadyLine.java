package mergeguard.server;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** 서버가 요청을 받을 준비가 되면 어디로 가면 되는지 한 줄로 알린다. 로그가 많아도 이 줄을 찾으면 된다. */
@Component
class ReadyLine {
    private final Environment env;

    ReadyLine(Environment env) {
        this.env = env;
    }

    @EventListener(ApplicationReadyEvent.class)
    void ready() {
        String port = env.getProperty("local.server.port");
        if (port != null) {
            System.out.println(line(port));
        }
    }

    static String line(String port) {
        return "MergeGuard가 켜졌습니다: http://127.0.0.1:" + port + "   (끄려면 이 창에서 Ctrl+C)";
    }
}
