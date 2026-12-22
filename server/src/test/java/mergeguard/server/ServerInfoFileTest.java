package mergeguard.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 켜진 서버는 status와 stop이 찾을 수 있게 프로세스 번호와 포트를 적는다. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ServerInfoFileTest {
    static final Path TMP;

    static {
        try {
            TMP = Files.createTempDirectory("mg-info-test");
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("mergeguard.data-dir", () -> TMP.resolve("data").toString());
        r.add("mergeguard.projects-dir", () -> TMP.resolve("projects").toString());
    }

    @Autowired
    Environment env;
    @Autowired
    ServerInfoFile info;

    @Test
    void 켜지면_프로세스_번호와_포트를_적고_꺼지면_지운다() throws Exception {
        Path f = TMP.resolve("data").resolve(ServerInfoFile.FILE);
        assertTrue(Files.isRegularFile(f));
        JsonNode n = JsonMapper.builder().build().readTree(Files.readString(f));
        assertEquals(ProcessHandle.current().pid(), n.path("pid").asLong());
        assertEquals(env.getProperty("local.server.port"), String.valueOf(n.path("port").asInt()));
        assertEquals("http://127.0.0.1:" + n.path("port").asInt(), n.path("url").asString());
        info.remove();
        assertFalse(Files.exists(f));
        info.write();
        assertTrue(Files.exists(f));
    }
}
