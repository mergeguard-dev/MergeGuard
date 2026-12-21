package mergeguard.runner.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** 가짜 실험 앱(HTTP)으로 관측 프로그램의 요청 순서와 응답 분류만 확인한다. 판정은 하지 않는다. */
class BookingProbeTest {
    private HttpServer server;
    private final List<String> received = new ArrayList<>();
    private final Map<String, String> bodies = new ConcurrentHashMap<>();

    private static final BookingProbe.Input OVERLAP_EXTEND_FIRST = new BookingProbe.Input("R01",
            new BookingProbe.Span(540, 600), 10, new BookingProbe.Span(600, 660), List.of("EXTEND", "BOOK"), 2);

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    /** routes: "METHOD path" → {status, body}. 없는 경로는 404. */
    private String start(Map<String, Object[]> routes) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            String key = ex.getRequestMethod() + " " + ex.getRequestURI().getPath();
            synchronized (received) {
                received.add(key);
            }
            bodies.put(key, new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Object[] r = routes.get(key);
            int status = r == null ? 404 : (int) r[0];
            byte[] body = (r == null || r[1] == null ? "" : (String) r[1]).getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) {
                ex.getResponseBody().write(body);
            }
            ex.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static Map<String, Object[]> app(String features, int extendStatus, int bookStatus, String bookings) {
        return Map.of(
                "GET /api/lab/features", new Object[] {200, "{\"features\":" + features + "}"},
                "POST /api/lab/reset", new Object[] {204, null},
                "POST /api/bookings/EXISTING/extension", new Object[] {extendStatus, null},
                "POST /api/bookings", new Object[] {bookStatus, null},
                "GET /api/lab/bookings", new Object[] {200, bookings});
    }

    @Test
    void 켜진_기능은_입력_순서대로_보내고_200은_수락_409는_거절로_기록한다() throws IOException {
        String url = start(app("[\"BOOK\",\"EXTEND\"]", 200, 409,
                "[{\"id\":\"EXISTING\",\"room\":\"R01\",\"start\":540,\"end\":610}]"));

        BookingProbe.Result r = BookingProbe.run(url, OVERLAP_EXTEND_FIRST);

        assertEquals("OK", r.status(), r.detail());
        assertEquals(List.of("EXTEND", "BOOK"), r.calls().stream().map(BookingProbe.Call::request).toList());
        assertEquals(List.of("ACCEPTED", "REJECTED"), r.calls().stream().map(BookingProbe.Call::outcome).toList());
        assertEquals(List.of(200, 409), r.calls().stream().map(BookingProbe.Call::httpStatus).toList());
        assertEquals(List.of(new BookingProbe.Row("EXISTING", "R01", 540, 610)), r.bookings());
        assertEquals(List.of("GET /api/lab/features", "POST /api/lab/reset", "POST /api/bookings/EXISTING/extension",
                "POST /api/bookings", "GET /api/lab/bookings"), received);
    }

    @Test
    void 초기화와_요청_본문에_입력값을_그대로_싣는다() throws IOException {
        String url = start(app("[\"BOOK\",\"EXTEND\"]", 200, 201, "[]"));

        BookingProbe.run(url, OVERLAP_EXTEND_FIRST);

        String reset = bodies.get("POST /api/lab/reset").replace(" ", "");
        assertTrue(reset.contains("\"id\":\"EXISTING\"") && reset.contains("\"room\":\"R01\"")
                && reset.contains("\"start\":540") && reset.contains("\"end\":600"), reset);
        assertTrue(bodies.get("POST /api/bookings/EXISTING/extension").replace(" ", "").contains("\"minutes\":10"));
        String book = bodies.get("POST /api/bookings").replace(" ", "");
        assertTrue(book.contains("\"id\":\"NEW\"") && book.contains("\"start\":600") && book.contains("\"end\":660"),
                book);
    }

    @Test
    void 순서를_바꾸면_요청도_바뀐_순서로_보낸다() throws IOException {
        String url = start(app("[\"BOOK\",\"EXTEND\"]", 409, 201, "[]"));
        BookingProbe.Input reversed = new BookingProbe.Input("R01", new BookingProbe.Span(540, 600), 10,
                new BookingProbe.Span(600, 660), List.of("BOOK", "EXTEND"), 2);

        BookingProbe.Result r = BookingProbe.run(url, reversed);

        assertEquals(List.of("BOOK", "EXTEND"), r.calls().stream().map(BookingProbe.Call::request).toList());
        assertEquals(List.of("ACCEPTED", "REJECTED"), r.calls().stream().map(BookingProbe.Call::outcome).toList());
    }

    @Test
    void 꺼진_기능은_보내지_않고_SKIPPED로_남긴다() throws IOException {
        String url = start(app("[\"EXTEND\"]", 200, 201, "[]"));

        BookingProbe.Result r = BookingProbe.run(url, OVERLAP_EXTEND_FIRST);

        assertEquals("OK", r.status());
        assertEquals(List.of("ACCEPTED", "SKIPPED"), r.calls().stream().map(BookingProbe.Call::outcome).toList());
        assertFalse(received.contains("POST /api/bookings"), "꺼진 기능의 API를 부르면 안 된다");
    }

    @Test
    void 켜졌다고_보고한_기능의_API가_없으면_건너뜀이_아니라_ERROR다() throws IOException {
        Map<String, Object[]> routes = new java.util.HashMap<>(app("[\"BOOK\",\"EXTEND\"]", 200, 201, "[]"));
        routes.remove("POST /api/bookings");
        String url = start(routes);

        BookingProbe.Result r = BookingProbe.run(url, OVERLAP_EXTEND_FIRST);

        assertEquals("OK", r.status());
        BookingProbe.Call book = r.calls().get(1);
        assertEquals("ERROR", book.outcome());
        assertEquals(404, book.httpStatus());
    }

    @Test
    void 서버_오류도_ERROR로_남긴다() throws IOException {
        String url = start(app("[\"BOOK\",\"EXTEND\"]", 500, 201, "[]"));

        assertEquals("ERROR", BookingProbe.run(url, OVERLAP_EXTEND_FIRST).calls().get(0).outcome());
    }

    @Test
    void 초기화가_실패하면_관측_실패다() throws IOException {
        Map<String, Object[]> routes = new java.util.HashMap<>(app("[]", 200, 201, "[]"));
        routes.put("POST /api/lab/reset", new Object[] {500, null});
        String url = start(routes);

        BookingProbe.Result r = BookingProbe.run(url, OVERLAP_EXTEND_FIRST);

        assertEquals("PROBE_FAILED", r.status());
        assertTrue(r.calls().isEmpty());
    }

    @Test
    void 앱이_뜨지_않으면_NOT_READY다() {
        BookingProbe.Input in = new BookingProbe.Input("R01", new BookingProbe.Span(540, 600), 10,
                new BookingProbe.Span(600, 660), List.of("EXTEND", "BOOK"), 1);
        assertEquals("NOT_READY", BookingProbe.run("http://127.0.0.1:1", in).status());
    }
}
