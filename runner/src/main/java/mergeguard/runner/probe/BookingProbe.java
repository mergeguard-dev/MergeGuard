package mergeguard.runner.probe;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실행 중인 예약 실험 앱 하나에 고정된 순서로 요청을 보내고, 요청별 응답과 DB의 최종 예약을 읽어 온다.
 * 네 버전 모두 같은 입력을 받는다. 판정은 하지 않는다.
 *
 * 순서: 기능 목록 → 초기화(기존 예약 1건) → 입력 순서대로 EXTEND·BOOK → DB 예약 조회.
 * 앱이 켜졌다고 보고하지 않은 기능은 요청하지 않고 SKIPPED로 남긴다(명시적 건너뜀).
 * 켜졌다고 보고한 기능의 API가 없거나 오류를 내면 ERROR다. 기능 미지원으로 보지 않는다.
 *
 * 컨테이너 안에서는 main으로, 프로세스 격리에서는 run으로 호출한다.
 */
public final class BookingProbe {
    public record Span(int start, int end) {
    }

    /** order는 "EXTEND"·"BOOK"을 보내는 순서. */
    public record Input(String room, Span existing, int extendMinutes, Span newBooking, List<String> order,
            int readySeconds) {
    }

    /** outcome: ACCEPTED(2xx), REJECTED(409), SKIPPED(꺼진 기능, 요청 안 보냄), ERROR(그 밖). */
    public record Call(String request, String outcome, int httpStatus, String body) {
    }

    /** GET /api/lab/bookings 한 행. 값이 빠졌으면 null로 남겨 판정 모듈이 관측 오류로 처리하게 한다. */
    public record Row(String id, String room, Integer start, Integer end) {
    }

    public record Result(String status, String detail, List<String> features, List<Call> calls, List<Row> bookings,
            List<String> steps) implements ProbeResult {
    }

    /** 관측 기록에서 쓰는 예약 ID (판정 모듈 BookingIds와 같은 값). */
    static final String EXISTING_ID = "EXISTING";
    static final String NEW_ID = "NEW";
    private static final int BODY_LIMIT = 500;
    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private BookingProbe() {
    }

    public static void main(String[] args) {
        String baseUrl = args[0];
        Input input = JSON.readValue(Path.of(args[1]).toFile(), Input.class);
        Result result = run(baseUrl, input);
        JSON.writerWithDefaultPrettyPrinter().writeValue(Path.of(args[2]).toFile(), result);
    }

    public static Result run(String baseUrl, Input in) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        List<String> steps = new ArrayList<>();
        List<String> features = null;
        List<Call> calls = new ArrayList<>();
        try {
            long deadline = System.nanoTime() + Duration.ofSeconds(in.readySeconds()).toNanos();
            HttpResponse<String> ready = null;
            while (System.nanoTime() < deadline) {
                try {
                    ready = send(http, baseUrl + "/api/lab/features", null);
                    break;
                } catch (java.io.IOException notYet) {
                    Thread.sleep(250);
                }
            }
            if (ready == null) {
                return new Result("NOT_READY", in.readySeconds() + "초 안에 앱이 응답하지 않음", null, List.of(), List.of(),
                        steps);
            }
            steps.add("GET /api/lab/features -> " + ready.statusCode());
            if (ready.statusCode() != 200) {
                return failed("관측 API /api/lab/features 응답 " + ready.statusCode(), null, steps);
            }
            features = new ArrayList<>();
            for (JsonNode f : JSON.readTree(ready.body()).path("features")) {
                features.add(f.asString());
            }

            Map<String, Object> seed = booking(EXISTING_ID, in.room(), in.existing());
            HttpResponse<String> reset = send(http, baseUrl + "/api/lab/reset",
                    JSON.writeValueAsString(Map.of("bookings", List.of(seed))));
            steps.add("POST /api/lab/reset -> " + reset.statusCode());
            if (reset.statusCode() / 100 != 2) {
                return failed("초기화 응답 " + reset.statusCode(), features, steps);
            }

            for (String request : in.order()) {
                if (!features.contains(request)) {
                    calls.add(new Call(request, "SKIPPED", 0, ""));
                    steps.add(request + " 건너뜀 (꺼진 기능)");
                    continue;
                }
                String path;
                String body;
                switch (request) {
                    case "EXTEND" -> {
                        path = "/api/bookings/" + EXISTING_ID + "/extension";
                        body = JSON.writeValueAsString(Map.of("minutes", in.extendMinutes()));
                    }
                    case "BOOK" -> {
                        path = "/api/bookings";
                        body = JSON.writeValueAsString(booking(NEW_ID, in.room(), in.newBooking()));
                    }
                    default -> {
                        return failed("알 수 없는 요청 " + request, features, steps);
                    }
                }
                HttpResponse<String> r = send(http, baseUrl + path, body);
                steps.add("POST " + path + " -> " + r.statusCode());
                calls.add(new Call(request, classify(r.statusCode()), r.statusCode(), clip(r.body())));
            }

            HttpResponse<String> state = send(http, baseUrl + "/api/lab/bookings", null);
            steps.add("GET /api/lab/bookings -> " + state.statusCode());
            if (state.statusCode() != 200) {
                return new Result("PROBE_FAILED", "DB 예약 조회 응답 " + state.statusCode(), features, calls, List.of(),
                        steps);
            }
            JsonNode arr = JSON.readTree(state.body());
            if (!arr.isArray()) {
                return new Result("PROBE_FAILED", "DB 예약 조회 결과가 배열이 아님", features, calls, List.of(), steps);
            }
            List<Row> rows = new ArrayList<>();
            for (JsonNode b : arr) {
                rows.add(new Row(text(b, "id"), text(b, "room"), integer(b, "start"), integer(b, "end")));
            }
            return new Result("OK", "", features, calls, rows, steps);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failed("중단됨", features, steps);
        } catch (Exception e) {
            return failed(e.getClass().getSimpleName() + ": " + e.getMessage(), features, steps);
        }
    }

    static String classify(int status) {
        if (status / 100 == 2) {
            return "ACCEPTED";
        }
        return status == 409 ? "REJECTED" : "ERROR";
    }

    private static Map<String, Object> booking(String id, String room, Span span) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", id);
        m.put("room", room);
        m.put("start", span.start());
        m.put("end", span.end());
        return m;
    }

    private static String clip(String s) {
        if (s == null) {
            return "";
        }
        return s.length() <= BODY_LIMIT ? s : s.substring(0, BODY_LIMIT);
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v != null && v.isString() ? v.asString() : null;
    }

    private static Integer integer(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v != null && v.isIntegralNumber() && v.canConvertToInt() ? v.intValue() : null;
    }

    private static Result failed(String detail, List<String> features, List<String> steps) {
        return new Result("PROBE_FAILED", detail, features, List.of(), List.of(), steps);
    }

    private static HttpResponse<String> send(HttpClient http, String url, String body)
            throws java.io.IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10));
        if (body == null) {
            b.GET();
        } else {
            b.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
