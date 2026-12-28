package mergeguard.inputgen;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import java.util.TreeSet;

import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 고정 시드 무작위 입력. AI 방식과 같은 범위(input.schema.json + examples/README.md 추가 검사가 허용하는 전체)에서
 * 고르게 뽑고, 규칙을 만족하도록 처음부터 그 범위 안에서만 뽑는다(버리고 다시 뽑지 않는다).
 * 경계 사례나 겹침을 일부러 노리지 않는다. 그것이 AI 방식과 비교할 기준선이다.
 * SplittableRandom의 알고리즘은 JDK 명세로 고정돼 있어 같은 시드면 어느 PC에서나 같은 결과가 나온다.
 */
public final class RandomInputGenerator {
    public static final String VERSION = "random-v1";
    static final int MAX_ROSTER = 100;
    static final int DAY = 1440;
    static final int MAX_EXTEND = 120;

    private RandomInputGenerator() {
    }

    public static String generate(Domain domain, int k, long seed) {
        SplittableRandom rng = new SplittableRandom(seed);
        ArrayNode arr = Json.MAPPER.createArrayNode();
        for (int i = 1; i <= k; i++) {
            String caseId = String.format(java.util.Locale.ROOT, "random-%02d", i);
            arr.add(domain == Domain.NOTICE ? notice(rng, caseId) : booking(rng, caseId));
        }
        return Json.PRETTY.writeValueAsString(arr) + "\n";
    }

    private static ObjectNode notice(SplittableRandom rng, String caseId) {
        // 학생 ID 후보 S100~S999(900개)에서 명단 1~100명을 고른다.
        List<String> pool = new ArrayList<>();
        for (int n = 100; n <= 999; n++) {
            pool.add("S" + n);
        }
        int size = 1 + rng.nextInt(MAX_ROSTER);
        List<String> roster = pick(rng, pool, size);
        List<String> department = pick(rng, roster, rng.nextInt(size + 1));
        List<String> keyword = pick(rng, roster, rng.nextInt(size + 1));
        ObjectNode o = Json.MAPPER.createObjectNode();
        o.put("caseId", caseId);
        o.put("domain", "notice");
        o.put("noticeId", "N" + (10 + rng.nextInt(990)));
        roster.forEach(o.putArray("students")::add);
        department.forEach(o.putArray("department")::add);
        keyword.forEach(o.putArray("keyword")::add);
        return o;
    }

    /** 부분 Fisher-Yates로 n개를 고르고 ID 순으로 정렬한다. */
    private static List<String> pick(SplittableRandom rng, List<String> from, int n) {
        List<String> copy = new ArrayList<>(from);
        for (int i = 0; i < n; i++) {
            int j = i + rng.nextInt(copy.size() - i);
            String t = copy.get(i);
            copy.set(i, copy.get(j));
            copy.set(j, t);
        }
        return new ArrayList<>(new TreeSet<>(copy.subList(0, n)));
    }

    private static ObjectNode booking(SplittableRandom rng, String caseId) {
        // 기존 예약: 시작 0~1438, 종료는 시작+1~1439 (연장 1분 이상이 들어갈 자리를 남긴다).
        int s = rng.nextInt(DAY - 1);
        int e = s + 1 + rng.nextInt(DAY - 1 - s);
        int ext = 1 + rng.nextInt(Math.min(MAX_EXTEND, DAY - e));
        // 새 예약: 기존 예약과 겹치지 않는 빈 시간([0,s) 또는 [e,1440))에서 시작을 고르고, 그 빈 시간 안에서 끝을 고른다.
        int free = s + (DAY - e);
        int r = rng.nextInt(free);
        int ns;
        int limit;
        if (r < s) {
            ns = r;
            limit = s;
        } else {
            ns = e + (r - s);
            limit = DAY;
        }
        int ne = ns + 1 + rng.nextInt(limit - ns);
        ObjectNode o = Json.MAPPER.createObjectNode();
        o.put("caseId", caseId);
        o.put("domain", "booking");
        o.put("room", "R" + (10 + rng.nextInt(90)));
        ObjectNode ex = o.putObject("existing");
        ex.put("start", s);
        ex.put("end", e);
        o.put("extendMinutes", ext);
        ObjectNode nb = o.putObject("newBooking");
        nb.put("start", ns);
        nb.put("end", ne);
        ArrayNode order = o.putArray("order");
        if (rng.nextBoolean()) {
            order.add("EXTEND").add("BOOK");
        } else {
            order.add("BOOK").add("EXTEND");
        }
        return o;
    }
}
