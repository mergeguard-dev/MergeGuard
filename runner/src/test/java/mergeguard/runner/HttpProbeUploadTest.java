package mergeguard.runner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import mergeguard.custom.Adapter;
import mergeguard.custom.CustomObservation;
import mergeguard.runner.probe.HttpProbe;
import tools.jackson.databind.json.JsonMapper;

/** 파일을 올리는 요청, 응답 머리글에서 저장하는 값, 버전마다 주소가 다른 단계. */
class HttpProbeUploadTest {
    private HttpServer server;
    private final List<String> seen = new ArrayList<>();

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private static void reply(HttpExchange x, int status, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        x.getResponseHeaders().add("Content-Type", "application/json");
        x.sendResponseHeaders(status, b.length);
        x.getResponseBody().write(b);
        x.close();
    }

    private static final String ADAPTER = """
            {"schemaVersion":1,"readyPath":"/ping",
             "features":[{"name":"v1","whenFile":"A.java"},{"name":"v2","whenFile":"B.java"}],
             "steps":[{"name":"import","method":"POST","path":"/v1/import","feature":"v1",
                       "body":{"owner":"$owner","tags":["a","b"]},
                       "files":{"file":{"filename":"rows.csv","text":"$csv","type":"text/csv"},
                                "logo":{"filename":"x.bin","base64":"AAEC/w=="}},
                       "saveHeader":{"job":"Location/last","raw":"X-Job"}},
                      {"name":"import2","method":"POST","path":"/v2/imports","feature":"v2","insteadOf":"import",
                       "body":{"owner":"$owner"},
                       "files":{"file":{"filename":"rows.csv","text":"$csv","type":"text/csv"}},
                       "saveHeader":{"job":"Location/last","raw":"X-Job"}},
                      {"name":"extra","method":"POST","path":"/v2/extra","feature":"v2"}],
             "observe":[{"name":"jobs","path":"/jobs/{saved.job}","single":true}],
             "inputSchema":{"type":"object"}}""";

    private HttpProbe.Result run(List<String> features) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ping", x -> reply(x, 200, "{}"));
        server.createContext("/", x -> {
            String body = new String(x.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1);
            seen.add(x.getRequestMethod() + " " + x.getRequestURI() + " " + x.getRequestHeaders().getFirst("Content-Type") + "\n" + body);
            if (x.getRequestMethod().equals("POST")) {
                x.getResponseHeaders().add("Location", "http://localhost/jobs/17/?from=import");
                x.getResponseHeaders().add("X-Job", "job 17");
                reply(x, 201, "");
            } else {
                reply(x, 200, "{\"id\":17,\"rows\":2}");
            }
        });
        server.start();
        Adapter a = Adapter.parse(ADAPTER).value();
        tools.jackson.databind.JsonNode v = JsonMapper.builder().build().readTree("{\"owner\":\"kim\",\"csv\":\"id,name\\n1,가\\n2,나\\n\"}");
        return HttpProbe.run("http://127.0.0.1:" + server.getAddress().getPort(), new HttpProbe.Input(5, null, null, null, a.calls(v).value(),
                a.observe(), features, a.readyProbePath(), a.headers(), List.of(), List.of(), true, a.reads(v).value()));
    }

    @Test
    void 파일과_폼의_칸을_multipart로_보내고_응답_머리글의_값을_저장해_읽는_주소에_쓴다() throws IOException {
        HttpProbe.Result r = run(List.of("v1"));
        assertEquals("OK", r.status(), r.detail());
        String post = seen.stream().filter(s -> s.startsWith("POST /v1/import ")).findFirst().orElseThrow();
        assertTrue(post.contains("multipart/form-data; boundary="), post);
        assertTrue(post.contains("Content-Disposition: form-data; name=\"owner\"\r\n\r\nkim\r\n"), post);
        assertTrue(post.contains("name=\"tags\"\r\nContent-Type: application/json\r\n\r\n[\"a\",\"b\"]\r\n"), post);
        String csv = new String("id,name\n1,가\n2,나\n".getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1);
        assertTrue(post.contains("name=\"file\"; filename=\"rows.csv\"\r\nContent-Type: text/csv\r\n\r\n" + csv + "\r\n"), post);
        assertTrue(post.contains("name=\"logo\"; filename=\"x.bin\"\r\nContent-Type: application/octet-stream\r\n\r\n\u0000\u0001\u0002\u00ff\r\n"), post);
        assertTrue(post.trim().endsWith("--"), post);
        // Location의 끝 조각만 저장한다. 물음표 뒤와 끝의 빗금은 뺀다
        assertTrue(seen.stream().anyMatch(s -> s.startsWith("GET /jobs/17 ")), seen.toString());
        assertEquals(1, r.tables().get("jobs").size());
    }

    @Test
    void 같은_일을_다른_주소로_보낸_단계가_있으면_건너뛴_단계로_남기지_않는다() throws IOException {
        HttpProbe.Result r = run(List.of("v2"));
        assertEquals("OK", r.status(), r.detail());
        // v2에서는 import2가 import를 대신했다. import는 건너뛴 것으로 남지 않는다
        assertFalse(r.responses().containsKey("import"), r.responses().toString());
        assertEquals("201", r.responses().get("import2"));
        assertTrue(r.steps().stream().anyMatch(s -> s.contains("\"import\" 보내지 않음") && s.contains("import2")), r.steps().toString());
        stop();
        seen.clear();
        // v1에서는 반대다. 묶이지 않은 extra는 전처럼 건너뛴 것으로 남는다
        r = run(List.of("v1"));
        assertFalse(r.responses().containsKey("import2"), r.responses().toString());
        assertEquals(CustomObservation.SKIPPED, r.responses().get("extra"));
        stop();
        // 둘 다 없는 버전에서는 둘 다 건너뛴 것으로 남는다(그 일을 아예 하지 못했다)
        r = run(List.of());
        assertEquals(CustomObservation.SKIPPED, r.responses().get("import"));
        assertEquals(CustomObservation.SKIPPED, r.responses().get("import2"));
    }
}
