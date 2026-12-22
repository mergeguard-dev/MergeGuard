package mergeguard.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

/**
 * 켜진 서버의 프로세스 번호와 포트를 데이터 폴더의 server.json에 적고, 꺼질 때 지운다.
 * 터미널의 `mergeguard status`와 `mergeguard stop`이 이 파일로 켜진 서버를 찾는다.
 */
@Component
class ServerInfoFile {
    static final String FILE = "server.json";
    private final Environment env;
    private final Path file;

    ServerInfoFile(Environment env, MergeGuardProperties props) {
        this.env = env;
        this.file = Path.of(props.dataDir() == null ? "data" : props.dataDir()).toAbsolutePath().normalize().resolve(FILE);
    }

    @EventListener(ApplicationReadyEvent.class)
    void write() {
        String port = env.getProperty("local.server.port");
        if (port == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, json(ProcessHandle.current().pid(), Integer.parseInt(port), Install.version(Install.app())) + "\n");
        } catch (IOException | RuntimeException e) {
            // 못 적어도 서버는 쓸 수 있다. stop과 status만 이 서버를 찾지 못한다
            System.err.println("켜진 서버 정보를 적지 못했습니다(" + file + "): " + e.getMessage());
        }
    }

    @EventListener(ContextClosedEvent.class)
    void remove() {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            // 꺼지는 중이다. 남은 파일은 status가 프로세스가 없는 것을 보고 지운다
        }
    }

    static String json(long pid, int port, String version) {
        return JsonMapper.builder().build().createObjectNode().put("pid", pid).put("port", port).put("url", "http://127.0.0.1:" + port)
                .put("version", version).toString();
    }

    Path file() {
        return file;
    }
}
