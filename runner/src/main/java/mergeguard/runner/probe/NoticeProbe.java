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
 * 실행 중인 실험 앱 하나에 고정된 순서로 요청을 보내고 모의 발송 기록을 읽어 온다.
 * 네 버전 모두 같은 요청을 받는다. 판정은 하지 않는다.
 *
 * 컨테이너 안에서는 main으로, 프로세스 격리에서는 run으로 호출한다.
 */
public final class NoticeProbe {
    /** 공지 사례를 앱 요청으로 옮길 때 쓰는 고정 시나리오 값(합성). */
    public record Input(String noticeId, String department, String keyword, String title,
            List<String> departmentStudents, List<String> keywordStudents, int readySeconds) {
    }

    public record Sent(String noticeId, String studentId, String channel) {
    }

    /** status: OK, NOT_READY(제한 시간 안에 응답 없음), PROBE_FAILED(예기치 않은 응답·오류). */
    public record Result(String status, String detail, List<String> features, List<Sent> deliveries,
            List<String> steps) implements ProbeResult {
    }

    private static final ObjectMapper JSON = JsonMapper.builder().build();

    private NoticeProbe() {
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
        try {
            long deadline = System.nanoTime() + Duration.ofSeconds(in.readySeconds()).toNanos();
            HttpResponse<String> ready = null;
            while (System.nanoTime() < deadline) {
                try {
                    ready = send(http, "GET", baseUrl + "/api/lab/features", null);
                    break;
                } catch (java.io.IOException notYet) {
                    Thread.sleep(250);
                }
            }
            if (ready == null) {
                return new Result("NOT_READY", in.readySeconds() + "초 안에 앱이 응답하지 않음", null, List.of(), steps);
            }
            steps.add("GET /api/lab/features -> " + ready.statusCode());
            if (ready.statusCode() != 200) {
                return failed("관측 API /api/lab/features 응답 " + ready.statusCode(), null, steps);
            }
            features = new ArrayList<>();
            for (JsonNode f : JSON.readTree(ready.body()).path("features")) {
                features.add(f.asString());
            }

            HttpResponse<String> reset = send(http, "POST", baseUrl + "/api/lab/reset", "");
            steps.add("POST /api/lab/reset -> " + reset.statusCode());
            if (reset.statusCode() / 100 != 2) {
                return failed("초기화 응답 " + reset.statusCode(), features, steps);
            }

            String err = subscribeAll(http, baseUrl, "DEPARTMENT", in.department(), in.departmentStudents(), steps);
            if (err == null) {
                err = subscribeAll(http, baseUrl, "KEYWORD", in.keyword(), in.keywordStudents(), steps);
            }
            if (err != null) {
                return failed(err, features, steps);
            }

            Map<String, String> notice = new LinkedHashMap<>();
            notice.put("id", in.noticeId());
            notice.put("department", in.department());
            notice.put("title", in.title());
            HttpResponse<String> pub = send(http, "POST", baseUrl + "/api/notices", JSON.writeValueAsString(notice));
            steps.add("POST /api/notices -> " + pub.statusCode());
            if (pub.statusCode() / 100 != 2) {
                return failed("공지 발행 응답 " + pub.statusCode(), features, steps);
            }

            HttpResponse<String> log = send(http, "GET", baseUrl + "/api/lab/deliveries", null);
            steps.add("GET /api/lab/deliveries -> " + log.statusCode());
            if (log.statusCode() != 200) {
                return failed("발송 기록 응답 " + log.statusCode(), features, steps);
            }
            JsonNode arr = JSON.readTree(log.body());
            if (!arr.isArray()) {
                return failed("발송 기록이 배열이 아님", features, steps);
            }
            List<Sent> deliveries = new ArrayList<>();
            for (JsonNode d : arr) {
                deliveries.add(new Sent(text(d, "noticeId"), text(d, "studentId"), text(d, "channel")));
            }
            return new Result("OK", "", features, deliveries, steps);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failed("중단됨", features, steps);
        } catch (Exception e) {
            return failed(e.getClass().getSimpleName() + ": " + e.getMessage(), features, steps);
        }
    }

    private static String subscribeAll(HttpClient http, String baseUrl, String type, String value,
            List<String> students, List<String> steps) throws Exception {
        int ok = 0;
        for (String s : students) {
            Map<String, String> body = new LinkedHashMap<>();
            body.put("studentId", s);
            body.put("type", type);
            body.put("value", value);
            HttpResponse<String> r = send(http, "POST", baseUrl + "/api/subscriptions", JSON.writeValueAsString(body));
            if (r.statusCode() / 100 != 2) {
                steps.add("POST /api/subscriptions " + type + " " + s + " -> " + r.statusCode());
                return "구독 등록 응답 " + r.statusCode() + " (" + type + " " + s + ")";
            }
            ok++;
        }
        steps.add("POST /api/subscriptions " + type + " x" + ok + " -> 2xx");
        return null;
    }

    private static String text(JsonNode node, String field) {
        JsonNode v = node.get(field);
        return v != null && v.isString() ? v.asString() : null;
    }

    private static Result failed(String detail, List<String> features, List<String> steps) {
        return new Result("PROBE_FAILED", detail, features, List.of(), steps);
    }

    private static HttpResponse<String> send(HttpClient http, String method, String url, String body)
            throws java.io.IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10));
        if (body == null) {
            b.GET();
        } else {
            b.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
