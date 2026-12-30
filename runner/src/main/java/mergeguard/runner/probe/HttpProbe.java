package mergeguard.runner.probe;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.fasterxml.jackson.annotation.JsonInclude;

import mergeguard.custom.Adapter;
import mergeguard.custom.CustomObservation;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * 직접 등록한 프로젝트용 관측 프로그램. 연결 파일에서 펼친 요청을 순서대로 보내고 관측 표를 읽는다.
 * 판정은 하지 않는다. 약속하지 않은 응답은 관측 실패다. 다만 네 버전을 견주는 점검(compare)에서는 거절(404를 뺀 4xx)의 응답을 남기고 이어 간다.
 * 모든 버전이 똑같이 거절한 요청인지는 네 버전을 다 본 뒤에야 알 수 있어서다. 그때도 404와 5xx 등은 관측 실패다.
 */
public final class HttpProbe {
    /**
     * @param featuresPath null이면 앱에 묻지 않고 features(소스 파일로 정한 기능)를 그대로 쓴다
     * @param resetPath    null이면 초기화 요청을 보내지 않는다
     * @param readyPath    featuresPath가 없을 때 앱이 켜졌는지 물어볼 주소
     * @param mustSucceed  사람이 승인한 "요청이 성공해야 함" 규칙이 보는 단계. 거절(404를 뺀 4xx)돼도 멈추지 않고 요청마다 응답을 남긴다
     * @param carryOn      합치기 전 브랜치에서 성공한 단계(합친 결과와 고친 브랜치에서만 있다). 거절돼도 멈추지 않고 남은 요청과 관측을 이어 간다.
     *                     거절은 statuses에 남으므로 판정하는 쪽이 통과로 세지 않는다. 그 응답이 돌려줬어야 할 값이 뒤에서 필요하면 거기서 멈춘다.
     * @param compare      네 버전을 견주는 점검이면 true. 위 둘에 없는 단계가 거절돼도 멈추지 않고, 그 응답의 값이 필요한 요청만 건너뛰고 끝까지 간다.
     *                     그 거절을 어떻게 볼지는 판정하는 쪽이 버전끼리 견줘 정한다. 연결 시험처럼 한 버전만 볼 때는 false나 null이고 거절에서 멈춘다
     * @param headers      모든 요청에 붙일 헤더. {saved.이름}은 앞 단계가 저장한 값으로 바뀌고, 아직 없으면 그 헤더를 뺀다
     * @param reads        관측 주소를 입력값으로 펼친 것. null이면 observe의 주소를 그대로 한 번씩 읽는다
     */
    public record Input(int readySeconds, String featuresPath, String resetPath, JsonNode resetBody,
            List<Adapter.Call> calls, List<Adapter.Observe> observe, List<String> features, String readyPath,
            Map<String, String> headers, List<String> mustSucceed, List<String> carryOn, Boolean compare, List<Adapter.Read> reads) {
        public Input(int readySeconds, String featuresPath, String resetPath, JsonNode resetBody,
                List<Adapter.Call> calls, List<Adapter.Observe> observe, List<String> features, String readyPath,
                Map<String, String> headers, List<String> mustSucceed, List<String> carryOn, Boolean compare) {
            this(readySeconds, featuresPath, resetPath, resetBody, calls, observe, features, readyPath, headers, mustSucceed, carryOn, compare, null);
        }

        public Input(int readySeconds, String featuresPath, String resetPath, JsonNode resetBody,
                List<Adapter.Call> calls, List<Adapter.Observe> observe, List<String> features, String readyPath,
                Map<String, String> headers, List<String> mustSucceed, List<String> carryOn) {
            this(readySeconds, featuresPath, resetPath, resetBody, calls, observe, features, readyPath, headers, mustSucceed, carryOn, false);
        }

        public Input(int readySeconds, String featuresPath, String resetPath, JsonNode resetBody,
                List<Adapter.Call> calls, List<Adapter.Observe> observe, List<String> features, String readyPath,
                Map<String, String> headers) {
            this(readySeconds, featuresPath, resetPath, resetBody, calls, observe, features, readyPath, headers, List.of(), List.of());
        }

        public Input(int readySeconds, String featuresPath, String resetPath, JsonNode resetBody,
                List<Adapter.Call> calls, List<Adapter.Observe> observe, List<String> features, String readyPath) {
            this(readySeconds, featuresPath, resetPath, resetBody, calls, observe, features, readyPath, Map.of());
        }
    }

    /** 저장한 값이 없어 요청을 만들 수 없을 때. */
    private static final class MissingSaved extends RuntimeException {
        MissingSaved(String name) {
            super(name);
        }
    }

    /** 거절돼서 값을 돌려주지 못한 요청. expected는 그 응답이 accept에 있는지(또는 그런 거절을 뒤따른 것인지)다. */
    private record Refused(String step, int status, boolean expected) {
    }

    /** 관측을 멈추게 한 응답. step은 단계 이름이고, 관측 주소였으면 null이다. */
    public record Unexpected(String step, int status) {
    }

    /**
     * 앞 요청이 거절돼 만들어지지 않은 대상을 가리켜 거절된 요청(재고가 모자라 거절된 주문을 확정하는 것 같은).
     *
     * @param cause  먼저 거절된 단계 이름
     * @param at     statuses에서 몇 번째 응답인지(0부터)
     * @param unsent 앞 응답이 돌려줬어야 할 값이 없어 보내지 못한 수
     */
    public record FollowOn(String cause, List<Integer> at, int unsent) {
    }

    /**
     * responses: 단계 이름 → 상태 코드(반복 단계에서 서로 다르면 쉼표로 이음) 또는 SKIPPED.
     * statuses: mustSucceed 단계와 거절이 있었던 단계 이름 → 보낸 순서대로의 상태 코드. 관측이 중간에 실패해도 그때까지의 것을 남긴다(판정에는 쓰지 않는다).
     * answer: 관측을 멈추게 한 응답의 본문 앞부분. 비밀 값은 가렸다. 본문이 비어 있었으면 빈 글이다.
     * followOns: 단계 이름 → 앞의 거절 때문에 뒤따라 거절된 응답. 하나도 보내지 못한 단계는 responses에 없다.
     * refusals: 단계 이름 → accept에 없는 거절 가운데 처음 것의 본문 앞부분(비밀 값은 가렸다). 관측을 끝까지 했을 때만 있다.
     * 뒤의 다섯은 있을 때만 기록 파일에 적는다.
     */
    public record Result(String status, String detail, List<String> features, Map<String, String> responses,
            Map<String, List<JsonNode>> tables, List<String> steps,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, List<Integer>> statuses,
            @JsonInclude(JsonInclude.Include.NON_NULL) Unexpected unexpected,
            @JsonInclude(JsonInclude.Include.NON_NULL) String answer,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, FollowOn> followOns,
            @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, String> refusals) implements ProbeResult {
        public Result {
            statuses = statuses == null ? Map.of() : statuses;
            followOns = followOns == null ? Map.of() : followOns;
            refusals = refusals == null ? Map.of() : refusals;
        }

        public Result(String status, String detail, List<String> features, Map<String, String> responses,
                Map<String, List<JsonNode>> tables, List<String> steps, Map<String, List<Integer>> statuses,
                Unexpected unexpected, String answer, Map<String, FollowOn> followOns) {
            this(status, detail, features, responses, tables, steps, statuses, unexpected, answer, followOns, Map.of());
        }

        Result(String status, String detail, List<String> features, Map<String, String> responses,
                Map<String, List<JsonNode>> tables, List<String> steps) {
            this(status, detail, features, responses, tables, steps, Map.of(), null, null, Map.of(), Map.of());
        }
    }

    private static final ObjectMapper JSON = JsonMapper.builder().build();
    private static final int MAX_ROWS = 10_000;

    private HttpProbe() {
    }

    public static void main(String[] args) {
        Input input = JSON.readValue(Path.of(args[1]).toFile(), Input.class);
        JSON.writerWithDefaultPrettyPrinter().writeValue(Path.of(args[2]).toFile(), run(args[0], input));
    }

    public static Result run(String base, Input in) {
        Map<String, List<Integer>> statuses = new LinkedHashMap<>();
        Map<String, FollowOn> followOns = new LinkedHashMap<>();
        Map<String, String> refusals = new LinkedHashMap<>();
        Result r = run(base, in, statuses, followOns, refusals);
        String detail = r.detail();
        List<String> watched = in.mustSucceed() == null ? List.of() : in.mustSucceed();
        // 규칙이 보지 않는 단계는 거절이 있었을 때만 남긴다. 몇 번째가 거절됐는지는 responses만으로 알 수 없다.
        statuses.entrySet().removeIf(e -> !watched.contains(e.getKey()) && e.getValue().stream().allMatch(s -> s / 100 == 2));
        if (!"OK".equals(r.status())) {
            // 거절된 요청이 돌려줬어야 할 값이 없어 뒤에서 멈추는 일이 많다. 먼저 있었던 거절을 원인 후보로 함께 알린다.
            for (Map.Entry<String, List<Integer>> e : statuses.entrySet()) {
                boolean must = watched.contains(e.getKey());
                if (!must && !refusals.containsKey(e.getKey())) {
                    continue;
                }
                List<Integer> refused = e.getValue().stream().filter(s -> s / 100 != 2).distinct().toList();
                if (!refused.isEmpty()) {
                    detail += ". 앞서 " + (must ? "성공해야 하는 " : "") + "단계 \"" + e.getKey() + "\"이(가) 거절됐다(응답 " + refused.get(0) + ")";
                }
            }
        }
        return new Result(r.status(), detail, r.features(), r.responses(), r.tables(), r.steps(), statuses, r.unexpected(), r.answer(), followOns,
                "OK".equals(r.status()) ? refusals : Map.of());
    }

    /** 거절을 뜻하는 응답. 404와 5xx는 거절이 아니라 고장이나 없는 주소일 수 있어 넣지 않는다(accept와 같은 범위). */
    private static boolean refusal(int status) {
        return status / 100 == 4 && status != 404;
    }

    /** "그런 대상이 없다"는 뜻으로 쓰는 응답. 401과 403은 대상이 없어서가 아니라 권한 때문일 수 있어 넣지 않는다. */
    private static boolean noSuchThing(int status) {
        return List.of(400, 404, 409, 410, 422).contains(status);
    }

    private static String because(String cause) {
        return " (앞의 \"" + cause + "\"이(가) 거절돼 대상이 없음)";
    }

    private static String hint(int status) {
        return refusal(status) ? ". 성공해야 하는 요청이면 규칙(요청이 성공해야 함, succeeds)으로 정한다. 거절돼도 되는 요청일 때만 연결 파일의 accept에 적는다"
                : status == 404 ? ". 일부 버전에만 있는 주소면 연결 파일의 features와 이 단계의 feature로 그 버전에서만 부른다"
                : "";
    }

    private static Result run(String base, Input in, Map<String, List<Integer>> statuses, Map<String, FollowOn> followOns,
            Map<String, String> refusals) {
        List<String> mustSucceed = in.mustSucceed() == null ? List.of() : in.mustSucceed();
        List<String> carryOn = in.carryOn() == null ? List.of() : in.carryOn();
        boolean compare = Boolean.TRUE.equals(in.compare());
        // 세션 쿠키로 로그인하는 앱도 이어서 부를 수 있게 쿠키를 기억한다(이 실행 안에서만).
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2))
                .cookieHandler(new java.net.CookieManager()).build();
        Map<String, String> global = in.headers() == null ? Map.of() : in.headers();
        Map<String, String> saved = new LinkedHashMap<>();
        Map<String, Refused> notSaved = new LinkedHashMap<>(); // 거절돼서 저장하지 못한 값 → 거절된 요청
        Set<String> made = new HashSet<>();                 // 성공한 요청이 가리킨 대상. 이미 있는 것이다
        Map<String, String> notMade = new LinkedHashMap<>(); // 거절된 요청에서 처음 나온 대상 → 그 단계 이름
        List<String> steps = new ArrayList<>();
        List<String> features = null;
        try {
            String readyPath = in.featuresPath() != null ? in.featuresPath() : in.readyPath();
            HttpResponse<String> ready = null;
            long deadline = System.nanoTime() + Duration.ofSeconds(in.readySeconds()).toNanos();
            while (ready == null && System.nanoTime() < deadline) {
                try {
                    ready = send(http, "GET", base + readyPath, null, Map.of());
                } catch (java.io.IOException notYet) {
                    Thread.sleep(250);
                }
            }
            if (ready == null) {
                return new Result("NOT_READY", in.readySeconds() + "초 안에 앱이 응답하지 않음", null, Map.of(), Map.of(), steps);
            }
            steps.add("GET " + readyPath + " -> " + ready.statusCode());
            if (in.featuresPath() == null) {
                // 기능은 실행기가 이 버전의 소스 파일로 이미 정했다. 앱은 켜졌는지만 확인한다.
                features = new ArrayList<>(in.features() == null ? List.of() : in.features());
            } else {
                if (ready.statusCode() != 200) {
                    return failed("기능 목록 " + in.featuresPath() + " 응답 " + ready.statusCode(), null, steps, null, answer(ready, in, saved));
                }
                JsonNode list = JSON.readTree(ready.body()).path("features");
                if (!list.isArray()) {
                    return failed(in.featuresPath() + " 응답에 features 배열이 없음", null, steps);
                }
                features = new ArrayList<>();
                for (JsonNode f : list) {
                    features.add(f.asString());
                }
            }

            if (in.resetPath() != null) {
                boolean noBody = in.resetBody() == null || in.resetBody().isNull();
                HttpResponse<String> reset = send(http, "POST", base + in.resetPath(),
                        noBody ? "" : JSON.writeValueAsString(in.resetBody()), headers(global, Map.of(), saved));
                steps.add("POST " + in.resetPath() + " -> " + reset.statusCode());
                if (reset.statusCode() / 100 != 2) {
                    return failed("초기화 " + in.resetPath() + " 응답 " + reset.statusCode(), features, steps, null, answer(reset, in, saved));
                }
            }

            Map<String, String> responses = new LinkedHashMap<>();
            for (Adapter.Call c : in.calls()) {
                if (c.feature() != null && !features.contains(c.feature())) {
                    responses.put(c.step(), CustomObservation.SKIPPED);
                    continue;
                }
                HttpResponse<String> r;
                try {
                    JsonNode body = withSaved(c.body(), saved);
                    r = c.files().isEmpty()
                            ? send(http, c.method(), base + pathWithSaved(c.path(), saved),
                                    body == null || body.isNull() ? null : JSON.writeValueAsString(body),
                                    headers(global, c.headers(), saved))
                            : upload(http, c.method(), base + pathWithSaved(c.path(), saved), body, c.files(),
                                    headers(global, c.headers(), saved));
                } catch (MissingSaved e) {
                    Refused refused = notSaved.get(e.getMessage());
                    if (refused != null && refused.expected()) {
                        // 거절돼도 된다고 연결 파일에 적은 요청이다. 그 대상으로 이어 갈 수 없을 뿐 나머지는 볼 수 있다.
                        steps.add(c.method() + " " + c.path() + " -> 보내지 않음" + because(refused.step()));
                        followOns.merge(c.step(), new FollowOn(refused.step(), List.of(), 1),
                                (old, now) -> new FollowOn(old.cause(), old.at(), old.unsent() + 1));
                        c.names().stream().filter(n -> !made.contains(n)).forEach(n -> notMade.putIfAbsent(n, refused.step()));
                        if (c.save() != null) {
                            c.save().keySet().forEach(name -> notSaved.put(name, refused));
                        }
                        c.saveHeader().keySet().forEach(name -> notSaved.put(name, refused));
                        continue;
                    }
                    if (refused != null) {
                        return failed("단계 \"" + c.step() + "\"에 쓸 saved." + e.getMessage() + " 값이 없음. 그 값을 돌려줄 단계 \"" + refused.step()
                                + "\"이(가) 거절됐다(응답 " + refused.status() + ")", features, steps, new Unexpected(refused.step(), refused.status()), null);
                    }
                    return failed("단계 \"" + c.step() + "\"에 쓸 saved." + e.getMessage() + " 값이 없음. 그 값을 저장하는 단계가 이 버전에서 "
                            + "건너뛰어졌거나 거절됐는지 본다", features, steps);
                }
                int s = r.statusCode();
                boolean watched = mustSucceed.contains(c.step());
                // 앞에서 거절돼 만들어지지 않은 대상을 가리킨 요청은 거절되는 것이 당연하다. 멈추지 않고 이어 간다.
                // 같은 단계의 다른 요청은 저마다 만드는 것이라 뒤따른 것으로 보지 않고, 성공해야 한다는 규칙이 보는 요청의 404는 전처럼 멈춘다.
                String cause = !noSuchThing(s) || watched && s == 404 ? null : c.names().stream().map(notMade::get)
                        .filter(before -> before != null && !before.equals(c.step())).findFirst().orElse(null);
                steps.add(c.method() + " " + c.path() + " -> " + s + (cause == null ? "" : because(cause)));
                // 네 버전을 견줄 때는 거절에서 멈추지 않는다. 이 버전만 봐서는 입력이 원래 거절되는 것인지 알 수 없다(모든 버전이 똑같이 거절했으면 합쳐서 생긴 일이 아니다).
                if (s / 100 != 2 && cause == null && !c.accept().contains(s) && !(refusal(s) && (compare || watched || carryOn.contains(c.step())))) {
                    return failed("단계 \"" + c.step() + "\" " + c.method() + " " + c.path() + " 응답 " + s
                            + hint(s), features, steps, new Unexpected(c.step(), s), answer(r, in, saved));
                }
                // 규칙이 보는 요청과 브랜치에서 되던 요청의 거절은 전처럼 그 값이 필요한 곳에서 멈춘다. 그 밖의 거절은 값이 필요한 요청만 건너뛴다.
                boolean open = s / 100 != 2 && cause == null && !c.accept().contains(s);
                if (s / 100 != 2 && c.save() != null) {
                    java.util.stream.Stream.concat(c.save().keySet().stream(), c.saveHeader().keySet().stream())
                            .forEach(name -> notSaved.put(name, new Refused(cause == null ? c.step() : cause, s,
                                    !open || !watched && !carryOn.contains(c.step()))));
                }
                if (open) {
                    refusals.computeIfAbsent(c.step(), k -> answer(r, in, saved));
                }
                List<Integer> got = statuses.computeIfAbsent(c.step(), k -> new ArrayList<>());
                got.add(s);
                if (s / 100 == 2) {
                    made.addAll(c.names());
                    notMade.keySet().removeAll(c.names());
                } else {
                    c.names().stream().filter(n -> !made.contains(n)).forEach(n -> notMade.putIfAbsent(n, cause == null ? c.step() : cause));
                }
                if (cause != null) {
                    followOns.merge(c.step(), new FollowOn(cause, List.of(got.size() - 1), 0),
                            (old, now) -> new FollowOn(old.cause(), java.util.stream.Stream.concat(old.at().stream(), now.at().stream()).toList(), old.unsent()));
                }
                if (s / 100 == 2 && c.save() != null && !c.save().isEmpty()) {
                    JsonNode json;
                    try {
                        json = JSON.readTree(r.body());
                    } catch (RuntimeException notJson) {
                        return failed("단계 \"" + c.step() + "\" 응답이 JSON이 아니라 save로 값을 꺼낼 수 없음", features, steps);
                    }
                    for (Map.Entry<String, String> e : c.save().entrySet()) {
                        JsonNode v = json;
                        for (String f : e.getValue().split("\\.")) {
                            v = v == null ? null : v.get(f);
                        }
                        if (v == null || !v.isValueNode() || v.isNull()) {
                            return failed("단계 \"" + c.step() + "\" 응답에 " + e.getValue() + " 값이 없음 (응답의 필드: "
                                    + (json != null && json.isObject() ? String.join(", ", json.propertyNames()) : "객체 아님") + ")",
                                    features, steps);
                        }
                        saved.put(e.getKey(), v.asString());
                    }
                }
                if (s / 100 == 2) {
                    for (Map.Entry<String, String> e : c.saveHeader().entrySet()) {
                        boolean last = e.getValue().endsWith("/last");
                        String header = last ? e.getValue().substring(0, e.getValue().length() - 5) : e.getValue();
                        String v = r.headers().firstValue(header).orElse(null);
                        if (v != null && last) {
                            // Location: /orders/17 처럼 주소로 주는 번호. 물음표 뒤와 끝의 빗금은 뺀다
                            String path = v.replaceAll("[?#].*$", "").replaceAll("/+$", "");
                            v = path.substring(path.lastIndexOf('/') + 1);
                        }
                        if (v == null || v.isBlank()) {
                            return failed("단계 \"" + c.step() + "\" 응답에 " + header + " 머리글이 없음 (응답의 머리글: "
                                    + String.join(", ", r.headers().map().keySet()) + ")", features, steps);
                        }
                        saved.put(e.getKey(), v);
                    }
                }
                responses.merge(c.step(), String.valueOf(s),
                        (old, now) -> List.of(old.split(",")).contains(now) ? old : old + "," + now);
            }
            // 같은 일을 버전마다 다른 주소로 보내는 단계들(insteadOf)은 하나만 보냈으면 된다. 대신 보낸 것이 있는 단계는 건너뛴 것으로 남기지 않는다
            Map<String, String> sent = new LinkedHashMap<>();
            for (Adapter.Call c : in.calls()) {
                if (responses.containsKey(c.step()) && !CustomObservation.SKIPPED.equals(responses.get(c.step()))) {
                    sent.putIfAbsent(c.group(), c.step());
                }
            }
            for (Adapter.Call c : in.calls()) {
                if (CustomObservation.SKIPPED.equals(responses.get(c.step())) && sent.containsKey(c.group())) {
                    responses.remove(c.step());
                    steps.add("단계 \"" + c.step() + "\" 보내지 않음 (이 버전에서는 \"" + sent.get(c.group()) + "\"(으)로 대신 보냄)");
                }
            }

            Map<String, List<JsonNode>> tables = new LinkedHashMap<>();
            in.observe().forEach(o -> tables.put(o.name(), new ArrayList<>()));
            List<Adapter.Read> reads = in.reads() != null ? in.reads()
                    : in.observe().stream().map(o -> new Adapter.Read(o.name(), o.path(), o.rowsAt(), o.single(), false)).toList();
            Map<String, int[]> absent = new LinkedHashMap<>(); // 표 → {읽은 수, 그 가운데 대상이 없던 수}
            for (Adapter.Read o : reads) {
                List<JsonNode> out = tables.computeIfAbsent(o.name(), k -> new ArrayList<>());
                int[] seen = absent.computeIfAbsent(o.name(), k -> new int[2]);
                seen[0]++;
                // 기록과 안내에는 저장한 값을 채우기 전의 주소를 쓴다(요청과 같다). 저장한 값이 토큰일 수도 있다
                String path = o.path();
                String filled;
                try {
                    filled = pathWithSaved(path, saved);
                } catch (MissingSaved e) {
                    // 주소에 넣을 값을 돌려줄 요청이 건너뛰어졌거나 거절됐다. 읽을 대상이 없는 것이다
                    steps.add("GET " + path + " -> 읽지 않음 (saved." + e.getMessage() + " 값이 없음)");
                    seen[1]++;
                    continue;
                }
                HttpResponse<String> r = send(http, "GET", base + filled, null, headers(global, Map.of(), saved));
                if (r.statusCode() == 404 && o.perInput()) {
                    // 입력값으로 채운 주소의 404는 그 대상이 이 버전에 없다는 뜻이다. 행 없이 넘어가고, 버전끼리의 차이는 규칙이 본다
                    steps.add("GET " + path + " -> 404 (대상이 없어 행 없음)");
                    seen[1]++;
                    continue;
                }
                steps.add("GET " + path + " -> " + r.statusCode());
                if (r.statusCode() != 200) {
                    return failed("관측 " + path + " 응답 " + r.statusCode() + (r.statusCode() == 401 || r.statusCode() == 403
                            ? ". 로그인이 필요한 주소면 연결 파일의 headers와 로그인 단계의 save를 본다" : ""), features, steps, new Unexpected(null, r.statusCode()), answer(r, in, saved));
                }
                JsonNode rows = JSON.readTree(r.body());
                if (o.rowsAt() != null) {
                    for (String f : o.rowsAt().split("\\.")) {
                        rows = rows == null ? null : rows.get(f);
                    }
                    if (rows == null) {
                        return failed("관측 " + path + " 응답에 " + o.rowsAt() + " 필드가 없음", features, steps);
                    }
                }
                if (rows.isObject() && o.single()) {
                    out.add(rows);
                } else if (rows.isObject() && o.rowsAt() == null) {
                    return failed("관측 " + path + " 응답이 배열이 아니라 객체임. 행 배열이 들어 있는 필드를 연결 파일의 "
                            + "observe.rowsAt에 적는다. 이 객체 하나가 한 행이면 \"single\": true를 적는다 (응답의 필드: "
                            + String.join(", ", rows.propertyNames()) + ")", features, steps);
                } else if (!rows.isArray()) {
                    return failed("관측 " + path + (o.rowsAt() == null ? "" : "의 " + o.rowsAt()) + "은(는) 행의 배열"
                            + (o.single() ? "이나 객체 하나" : "") + "여야 함", features, steps);
                } else {
                    for (JsonNode row : rows) {
                        if (!row.isObject()) {
                            return failed("관측 " + path + "의 원소가 객체가 아님", features, steps);
                        }
                        out.add(row);
                    }
                }
                if (out.size() > MAX_ROWS) {
                    return failed("관측 " + o.name() + "은 행 " + MAX_ROWS + "개 이하여야 함", features, steps);
                }
            }
            if (!compare) {
                // 한 버전만 보는 연결 시험에서 하나도 읽지 못한 표는 주소를 잘못 적었을 가능성이 크다. 견줄 때는 버전마다 다를 수 있어 그대로 둔다
                for (Map.Entry<String, int[]> e : absent.entrySet()) {
                    if (e.getValue()[1] > 0 && e.getValue()[0] == e.getValue()[1]) {
                        return failed("관측 " + e.getKey() + ": 읽은 주소 " + e.getValue()[0] + "개에 모두 대상이 없음(404이거나 저장한 값이 없음). "
                                + "주소와 채우는 입력값이 앞의 요청이 만든 것을 가리키는지 본다", features, steps);
                    }
                }
            }
            return new Result("OK", "", features, responses, tables, steps);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return failed("중단됨", features, steps);
        } catch (Exception e) {
            return failed(e.getClass().getSimpleName() + ": " + e.getMessage(), features, steps);
        }
    }

    private static Result failed(String detail, List<String> features, List<String> steps) {
        return failed(detail, features, steps, null, null);
    }

    private static Result failed(String detail, List<String> features, List<String> steps, Unexpected unexpected, String answer) {
        return new Result("PROBE_FAILED", detail, features, Map.of(), Map.of(), steps, Map.of(), unexpected, answer, Map.of());
    }

    // 아래 정규식은 앱이 돌려준 아무 글에나 돈다. 되돌아가지 않는 수량자(++, *+)를 써서 긴 글에서도 멈추거나 스택이 넘치지 않게 한다.
    /** 이 말이 들어간 이름의 값은 보여 주지 않는다. */
    private static final Pattern SECRET_WORD = Pattern.compile("(?i)passw|passcode|passphrase|pwd|secret|token|authorization|api[-_]?key|credential|session|cookie|jwt|signature|private[-_]?key");
    private static final Pattern NAME = Pattern.compile("[\\w.-]++");
    /** 글 속의 이름=값, 이름: 값, "이름":"값"에서 값 앞까지. */
    private static final Pattern NAME_BEFORE_VALUE = Pattern.compile("(?<![\\w.-])([\\w.-]++)\"?+\\s*+[:=]\\s*+");
    /** 닫는 따옴표가 없어도(잘린 JSON) 끝까지 값으로 본다. */
    private static final Pattern VALUE = Pattern.compile("(?is)(?:(?:Bearer|Basic)\\s++)?(?:\"[^\"\\\\]*+(?:\\\\.[^\"\\\\]*+)*+\"?+|[^\\s,;&}<]++)");
    private static final Pattern CREDENTIAL = Pattern.compile("(?i)\\b(?:Bearer|Basic)\\s++[\\w.~+/=-]++|\\beyJ[\\w-]++\\.[\\w-]++(?:\\.[\\w-]*+)?+");
    private static final String HIDDEN = "***";
    private static final int ANSWER_READ = 20_000;
    private static final int ANSWER_SHOWN = 300;

    /**
     * 앱이 왜 거절했는지 사람이 읽을 응답 본문의 앞부분. 이 실행에서 저장한 값과 보낸 인증 헤더의 값, 이름이 비밀 값처럼 보이는 필드는 가린다.
     */
    private static String answer(HttpResponse<String> r, Input in, Map<String, String> saved) {
        String body = r.body() == null ? "" : r.body();
        String text = body.substring(0, Math.min(body.length(), ANSWER_READ));
        try {
            JsonNode json = JSON.readTree(text);
            text = json == null || json.isMissingNode() ? "" : json.isString() ? hidePairs(json.asString()) : JSON.writeValueAsString(hide(json));
        } catch (RuntimeException notJson) {
            text = text.replaceAll("(?is)<(script|style)\\b.*?</\\1>", " ");
            // 닫히지 않은 "<"가 아주 많으면 글 끝까지 거듭 훑으므로 마지막 ">"까지만 본다.
            int tags = text.lastIndexOf('>') + 1;
            text = hidePairs(text.substring(0, tags).replaceAll("<[^>]*>", " ") + text.substring(tags));
        }
        List<String> known = new ArrayList<>(saved.values());
        List<Map<String, String>> sent = new ArrayList<>();
        sent.add(in.headers() == null ? Map.of() : in.headers());
        in.calls().forEach(c -> sent.add(c.headers() == null ? Map.of() : c.headers()));
        sent.forEach(h -> h.forEach((name, value) -> {
            if (secretName(name)) {
                known.add(value);
                known.add(value.substring(value.lastIndexOf(' ') + 1));
            }
        }));
        // 긴 것부터 가려야 짧은 값이 긴 값의 일부만 가리고 나머지를 남기지 않는다. 아주 짧은 값은 다른 글까지 가리므로 뺀다.
        for (String k : known.stream().filter(k -> k.length() >= 4).distinct().sorted(Comparator.comparingInt(String::length).reversed()).toList()) {
            text = text.replace(k, HIDDEN);
        }
        text = text.replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
        return text.length() <= ANSWER_SHOWN ? text : text.substring(0, ANSWER_SHOWN) + "…";
    }

    private static boolean secretName(String name) {
        return NAME.matcher(name).matches() && SECRET_WORD.matcher(name).find();
    }

    private static String hidePairs(String text) {
        StringBuilder out = new StringBuilder();
        java.util.regex.Matcher name = NAME_BEFORE_VALUE.matcher(text);
        java.util.regex.Matcher value = VALUE.matcher(text);
        int shown = 0;
        int from = 0;
        while (from <= text.length() && name.find(from)) {
            from = name.end();
            if (SECRET_WORD.matcher(name.group(1)).find() && value.region(from, text.length()).lookingAt()) {
                out.append(text, shown, from).append(HIDDEN);
                shown = from = value.end();
            }
        }
        return CREDENTIAL.matcher(out.append(text, shown, text.length())).replaceAll(HIDDEN);
    }

    private static JsonNode hide(JsonNode n) {
        if (n.isObject()) {
            tools.jackson.databind.node.ObjectNode o = JSON.createObjectNode();
            n.properties().forEach(e -> o.set(e.getKey(), secretName(e.getKey())
                    ? JSON.getNodeFactory().stringNode(HIDDEN) : hide(e.getValue())));
            return o;
        }
        if (n.isArray()) {
            tools.jackson.databind.node.ArrayNode a = JSON.createArrayNode();
            n.forEach(x -> a.add(hide(x)));
            return a;
        }
        return n.isString() ? JSON.getNodeFactory().stringNode(hidePairs(n.asString())) : n;
    }

    /** 공통 헤더 위에 단계 헤더를 덮는다. 공통 헤더는 저장한 값이 아직 없으면 빼고, 단계 헤더는 없으면 실패다. */
    private static Map<String, String> headers(Map<String, String> global, Map<String, String> step, Map<String, String> saved) {
        Map<String, String> out = new LinkedHashMap<>();
        global.forEach((k, v) -> {
            try {
                out.put(k, textWithSaved(v, saved, false));
            } catch (MissingSaved notYet) {
                // 로그인 전 요청이다. 이 헤더 없이 보낸다.
            }
        });
        if (step != null) {
            step.forEach((k, v) -> out.put(k, textWithSaved(v, saved, false)));
        }
        return out;
    }

    private static String pathWithSaved(String path, Map<String, String> saved) {
        return textWithSaved(path, saved, true);
    }

    private static String textWithSaved(String text, Map<String, String> saved, boolean encode) {
        java.util.regex.Matcher m = Adapter.SAVED_REF.matcher(text);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = saved.get(m.group(1));
            if (v == null) {
                throw new MissingSaved(m.group(1));
            }
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(encode
                    ? java.net.URLEncoder.encode(v, StandardCharsets.UTF_8).replace("+", "%20") : v));
        }
        return m.appendTail(sb).toString();
    }

    /** 본문의 "$saved.이름" 문자열을 저장한 값으로 바꾼 사본. */
    private static JsonNode withSaved(JsonNode t, Map<String, String> saved) {
        if (t == null) {
            return null;
        }
        if (t.isString() && t.asString().startsWith("$" + Adapter.SAVED + ".")) {
            String name = t.asString().substring(Adapter.SAVED.length() + 2);
            String v = saved.get(name);
            if (v == null) {
                throw new MissingSaved(name);
            }
            return JSON.getNodeFactory().stringNode(v);
        }
        if (t.isObject()) {
            tools.jackson.databind.node.ObjectNode o = JSON.createObjectNode();
            t.properties().forEach(e -> o.set(e.getKey(), withSaved(e.getValue(), saved)));
            return o;
        }
        if (t.isArray()) {
            tools.jackson.databind.node.ArrayNode a = JSON.createArrayNode();
            t.forEach(x -> a.add(withSaved(x, saved)));
            return a;
        }
        return t;
    }

    /** 파일을 붙인 요청. 본문의 필드는 폼의 칸으로, 객체나 배열인 필드는 JSON 부분으로 보낸다. */
    private static HttpResponse<String> upload(HttpClient http, String method, String url, JsonNode fields,
            Map<String, Adapter.Upload> files, Map<String, String> headers) throws java.io.IOException, InterruptedException {
        String boundary = "mergeguard" + java.util.UUID.randomUUID().toString().replace("-", "");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        if (fields != null && fields.isObject()) {
            for (Map.Entry<String, JsonNode> e : fields.properties()) {
                JsonNode v = e.getValue();
                if (v.isNull()) {
                    continue;
                }
                String head = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + quoted(e.getKey()) + "\"\r\n"
                        + (v.isValueNode() ? "" : "Content-Type: application/json\r\n") + "\r\n";
                out.write(head.getBytes(StandardCharsets.UTF_8));
                out.write((v.isValueNode() ? v.asString() : JSON.writeValueAsString(v)).getBytes(StandardCharsets.UTF_8));
                out.write("\r\n".getBytes(StandardCharsets.UTF_8));
            }
        }
        for (Map.Entry<String, Adapter.Upload> e : files.entrySet()) {
            Adapter.Upload u = e.getValue();
            String head = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + quoted(e.getKey()) + "\"; filename=\""
                    + quoted(u.filename()) + "\"\r\nContent-Type: " + u.type() + "\r\n\r\n";
            out.write(head.getBytes(StandardCharsets.UTF_8));
            out.write(u.bytes());
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10));
        headers.forEach(b::header);
        b.header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .method(method, HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static String quoted(String name) {
        return name.replace("\\", "\\\\").replace("\"", "%22").replace("\r", "").replace("\n", "");
    }

    private static HttpResponse<String> send(HttpClient http, String method, String url, String body,
            Map<String, String> headers) throws java.io.IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10));
        headers.forEach(b::header);
        if (body == null) {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            b.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
