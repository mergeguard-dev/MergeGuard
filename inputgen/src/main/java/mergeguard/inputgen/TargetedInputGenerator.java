package mergeguard.inputgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * AI 없이 만드는 겨냥 입력. 유효한 입력 하나(base)에서 출발해 한 군데씩 바꾼 후보를 만든다.
 * 두 변경이 서로 부딪히는 일은 대개 "같은 대상을 함께 건드릴 때"와 "값이 서로 맞닿을 때" 드러나므로 그 둘을 먼저 만든다.
 * <ol>
 * <li>겹침: 같은 종류의 ID를 담는 목록 두 개가 같은 대상을 함께 가리키게 한다</li>
 * <li>맞닿음: 정수 두 개를 같게, 하나 크게, 하나 작게 맞춘다(셋이면 합과 맞춘다)</li>
 * <li>변경에 나온 숫자: 두 브랜치의 변경에 적힌 숫자와 그 앞뒤 값을 넣는다</li>
 * <li>경계: 정수의 최솟값과 최댓값, 빈 목록과 꽉 찬 목록</li>
 * </ol>
 * 변경과 이름이 닿는 입력 항목을 알려 주면(Hints) 한쪽은 A, 다른 쪽은 B의 변경에 닿는 짝을 먼저 고른다.
 * 같은 base, 같은 시드, 같은 지난 결과면 같은 결과가 나온다. 유효하지 않은 후보는 버리고 다음 후보를 쓴다.
 *
 * <p>v2에서 달라진 것은 앱이 통째로 거절해 아무것도 시험하지 못하는 입력을 줄이는 두 가지다.
 * <ul>
 * <li>값 하나만 옮기는 후보(변경에 나온 숫자, 경계)는 그 값과 다른 정수의 크기 순서가 뒤집히면 그 정수도 같은 만큼 옮긴 것을 먼저 쓴다.
 * 출발 입력은 연결 시험을 통과한 것이라, 재고가 수량보다 적어지는 것처럼 순서가 뒤집히면 요청이 거절되기 쉽다.
 * 순서를 일부러 뒤집는 것은 맞닿음 후보가 따로 한다.</li>
 * <li>지난 점검 결과(Tried)를 주면 이미 돌려 본 입력은 다시 내지 않고, 모든 버전이 거절한 입력에서만 본 크기 순서를 가진 후보는 뺀다.
 * 결과를 주지 않으면 실행 결과는 보지 않는다.</li>
 * </ul>
 */
public final class TargetedInputGenerator {
    public static final String VERSION = "targeted-v2";
    private static final int MAX_TRIPLES = 60;

    private TargetedInputGenerator() {
    }

    /** @param sideA A의 변경과 닿는 입력 항목 이름(경로의 마디 이름). sideB도 같다. constants는 변경에 적힌 숫자 */
    public record Hints(Set<String> sideA, Set<String> sideB, List<Long> constants) {
        public static final Hints NONE = new Hints(Set.of(), Set.of(), List.of());
    }

    /**
     * @param strategy overlap, touch, constant, bound 중 하나
     * @param title    목록에서 서로 구별되는 짧은 이름. 무엇을 어떤 값으로 맞췄는지 적는다(예: stock = orders[0].qty + 1 (7))
     */
    public record Candidate(ObjectNode values, String strategy, String title, String reason) {
    }

    /**
     * 이미 점검해 본 입력 하나.
     *
     * @param values  그 입력의 값(출발 입력과 같은 모양)
     * @param refused 보낸 요청이 모든 버전에서 거절돼 아무것도 시험하지 못했는지
     */
    public record Tried(JsonNode values, boolean refused) {
    }

    /**
     * @param avoided 지난 점검에서 거절된 입력에서만 본 크기 순서라서 뺀 후보 수
     * @param learned 그렇게 배운 순서(예: "qty > stock")
     */
    public record Outcome(List<Candidate> list, int avoided, List<String> learned) {
    }

    /** @param sign 두 값의 차의 부호(-1, 0, 1) */
    private record Order(List<Object> x, List<Object> y, int sign) {
        String text() {
            return name(x) + (sign == 0 ? " = " : sign > 0 ? " > " : " < ") + name(y);
        }
    }

    private record IntLeaf(List<Object> path, long min, long max) {
    }

    private record StrList(List<Object> path, String pattern, int max) {
    }

    private record EnumLeaf(List<Object> path, JsonNode options) {
    }

    /** @param key 같은 관계를 가리키는 후보끼리 같은 값. 한 관계에서는 유효한 후보 하나만 쓴다(null이면 제한 없음) */
    private record Draft(int tier, ObjectNode values, String strategy, String title, String reason, String key) {
        Draft(int tier, ObjectNode values, String strategy, String title, String reason) {
            this(tier, values, strategy, title, reason, null);
        }
    }

    public static List<Candidate> generate(JsonNode schema, ObjectNode base, Hints hints, int k, long seed,
            Predicate<ObjectNode> valid) {
        return generate(schema, base, hints, k, seed, valid, List.of()).list();
    }

    /** @param tried 이 프로젝트에서 이미 점검해 본 입력들. 없으면 빈 목록 */
    public static Outcome generate(JsonNode schema, ObjectNode base, Hints hints, int k, long seed,
            Predicate<ObjectNode> valid, List<Tried> tried) {
        List<IntLeaf> ints = new ArrayList<>();
        List<StrList> lists = new ArrayList<>();
        List<EnumLeaf> enums = new ArrayList<>();
        Map<String, Set<String>> ids = new LinkedHashMap<>();   // 객체 목록 안의 문자열(주문 번호 등). 패턴별로 모은다.
        walk(schema, base, new ArrayList<>(), false, ints, lists, enums, ids);
        Random rng = new Random(seed);
        List<Draft> drafts = new ArrayList<>();
        overlaps(base, lists, ids, hints, rng, drafts);
        touches(base, ints, hints, rng, drafts);
        constants(base, ints, hints, drafts);
        bounds(base, ints, lists, ids, drafts);

        // 겹침, 둘을 맞춘 것, 셋을 맞춘 것을 번갈아 먼저 쓰고(프로젝트마다 있는 것이 다르다), 그다음 단계 순서대로 쓴다.
        List<List<Draft>> first = List.of(
                drafts.stream().filter(d -> d.tier == 0 && d.strategy.equals("overlap")).toList(),
                // 한 묶음 안의 값끼리(가격과 할인액처럼) 맞춘 것은 묶음 사이를 맞춘 것 다음에 쓴다.
                java.util.stream.Stream.concat(drafts.stream().filter(d -> d.tier == 0 && d.strategy.equals("touch")),
                        drafts.stream().filter(d -> d.tier == 5)).toList(),
                java.util.stream.Stream.concat(drafts.stream().filter(d -> d.tier == 1), drafts.stream().filter(d -> d.tier == 6)).toList());
        List<Draft> rest = new ArrayList<>();
        for (int tier = 2; tier <= 4; tier++) {
            int want = tier;
            drafts.stream().filter(d -> d.tier == want).forEach(rest::add);
        }

        List<Candidate> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        seen.add(canonical(base));
        tried.forEach(t -> seen.add(canonical(t.values())));
        Set<Order> avoid = refusedOrders(base, ints, tried);
        int[] avoided = new int[1];
        Predicate<ObjectNode> usable = v -> {
            if (!valid.test(v)) {
                return false;
            }
            if (orders(v, ints).stream().anyMatch(avoid::contains)) {
                avoided[0]++;
                return false;
            }
            return true;
        };
        Set<String> usedKeys = new LinkedHashSet<>();
        int[] at = new int[first.size()];
        boolean more = true;
        while (out.size() < k && more) {
            more = false;
            for (int q = 0; q < first.size() && out.size() < k; q++) {
                // 이 줄에서 쓸 수 있는 후보가 나올 때까지 넘긴다.
                while (at[q] < first.get(q).size()) {
                    more = true;
                    if (take(first.get(q).get(at[q]++), enums, seed, seen, usedKeys, usable, out)) {
                        break;
                    }
                }
            }
        }
        for (Draft d : rest) {
            if (out.size() >= k) {
                break;
            }
            take(d, enums, seed, seen, usedKeys, usable, out);
        }
        return new Outcome(out, avoided[0], avoid.stream().map(Order::text).toList());
    }

    /** 같은 단위의 정수 둘씩의 크기 순서. 값이 없는 자리(모양이 다른 입력)는 건너뛴다. */
    private static List<Order> orders(JsonNode values, List<IntLeaf> ints) {
        List<Order> out = new ArrayList<>();
        for (int i = 0; i < ints.size(); i++) {
            for (int j = i + 1; j < ints.size(); j++) {
                JsonNode x = find(values, ints.get(i).path);
                JsonNode y = find(values, ints.get(j).path);
                if (x != null && y != null && x.isIntegralNumber() && y.isIntegralNumber() && sameUnit(ints.get(i), ints.get(j))) {
                    out.add(new Order(ints.get(i).path, ints.get(j).path, Long.compare(x.asLong(), y.asLong())));
                }
            }
        }
        return out;
    }

    /**
     * 거절된 입력이 출발 입력과 달랐던 크기 순서 가운데, 거절되지 않은 입력에서는 한 번도 보지 못한 것.
     * 거절의 까닭이 다른 데 있었을 수도 있다. 그 순서로 거절되지 않은 입력이 하나라도 생기면 다시 쓴다.
     */
    private static Set<Order> refusedOrders(ObjectNode base, List<IntLeaf> ints, List<Tried> tried) {
        Set<Order> fine = new LinkedHashSet<>(orders(base, ints));
        tried.stream().filter(t -> !t.refused()).forEach(t -> fine.addAll(orders(t.values(), ints)));
        Set<Order> out = new LinkedHashSet<>();
        tried.stream().filter(Tried::refused).forEach(t -> out.addAll(orders(t.values(), ints)));
        out.removeAll(fine);
        return out;
    }

    /** 객체의 키 순서를 맞춘 글. 같은 입력인지 볼 때 쓴다(목록의 순서는 요청 순서라 그대로 둔다). */
    private static String canonical(JsonNode n) {
        if (n.isObject()) {
            StringBuilder sb = new StringBuilder("{");
            new java.util.TreeMap<>(n.properties().stream().collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)))
                    .forEach((k, v) -> sb.append(Json.MAPPER.writeValueAsString(k)).append(':').append(canonical(v)).append(','));
            return sb.append('}').toString();
        }
        if (n.isArray()) {
            StringBuilder sb = new StringBuilder("[");
            n.forEach(x -> sb.append(canonical(x)).append(','));
            return sb.append(']').toString();
        }
        return n.toString();
    }

    private static JsonNode find(JsonNode root, List<Object> path) {
        JsonNode n = root;
        for (Object o : path) {
            n = n == null ? null : o instanceof Integer i ? n.get(i) : n.get((String) o);
        }
        return n;
    }

    private static boolean take(Draft d, List<EnumLeaf> enums, long seed, Set<String> seen, Set<String> usedKeys,
            Predicate<ObjectNode> valid, List<Candidate> out) {
        if (d.key != null && usedKeys.contains(d.key)) {
            return false;
        }
        ObjectNode v = d.values;
        String note = "";
        // 순서 같은 선택지는 후보마다 돌아가며 쓴다.
        for (EnumLeaf e : enums) {
            if (e.options.size() > 1) {
                JsonNode pick = e.options.get((int) Math.floorMod(out.size() + seed, e.options.size()));
                if (!pick.equals(get(v, e.path))) {
                    set(v, e.path, pick.deepCopy());
                    note = " " + name(e.path) + "은(는) " + pick + ".";
                }
            }
        }
        if (!seen.add(canonical(v)) || !valid.test(v)) {
            return false;
        }
        if (d.key != null) {
            usedKeys.add(d.key);
        }
        String title = d.title;
        for (int n = 2; used(out, title); n++) {
            title = d.title + " #" + n;
        }
        out.add(new Candidate(v, d.strategy, title, d.reason + note));
        return true;
    }

    private static boolean used(List<Candidate> out, String title) {
        return out.stream().anyMatch(c -> c.title.equals(title));
    }

    /**
     * 공지, 예약 형식(input.schema.json)의 겨냥 입력 K개를 JSON 배열로 낸다. 출발점은 같은 시드의 무작위 입력 하나다.
     *
     * @param schemaRoot input.schema.json 전체(oneOf)
     */
    public static String generate(Domain domain, JsonNode schemaRoot, Hints hints, int k, long seed) {
        ArrayNode arr = Json.MAPPER.createArrayNode();
        candidates(domain, schemaRoot, hints, k, seed).forEach(c -> arr.add(c.values()));
        return Json.PRETTY.writeValueAsString(arr) + "\n";
    }

    /** 공지, 예약 형식의 출발 입력: 같은 시드의 무작위 입력 하나. 변경 단서를 뽑을 때 항목 이름을 여기서 읽는다. */
    public static ObjectNode base(Domain domain, long seed) {
        return (ObjectNode) Json.MAPPER.readTree(RandomInputGenerator.generate(domain, 1, seed)).get(0);
    }

    /** 위와 같되 후보마다 만든 이유를 함께 준다. caseId는 targeted-01부터 붙인다. */
    public static List<Candidate> candidates(Domain domain, JsonNode schemaRoot, Hints hints, int k, long seed) {
        ObjectNode base = base(domain, seed);
        JsonNode schema = schemaRoot;
        for (JsonNode s : schemaRoot.path("oneOf")) {
            if (domain.id().equals(s.path("properties").path("domain").path("const").asString(""))) {
                schema = s;
            }
        }
        List<Candidate> list = generate(schema, base, hints, k, seed,
                v -> domain.check(v, Json.MAPPER.writeValueAsString(v)).ok());
        for (int i = 0; i < list.size(); i++) {
            list.get(i).values().put("caseId", String.format(java.util.Locale.ROOT, "targeted-%02d", i + 1));
        }
        return list;
    }

    // ------------------------------------------------------------------ 입력 읽기

    private static void walk(JsonNode schema, JsonNode node, List<Object> path, boolean inObjectList, List<IntLeaf> ints,
            List<StrList> lists, List<EnumLeaf> enums, Map<String, Set<String>> ids) {
        if (schema == null || node == null) {
            return;
        }
        if (schema.has("enum") && !path.isEmpty()) {
            enums.add(new EnumLeaf(List.copyOf(path), schema.get("enum")));
            return;
        }
        if (node.isObject()) {
            for (Map.Entry<String, JsonNode> e : node.properties()) {
                path.add(e.getKey());
                walk(schema.path("properties").get(e.getKey()), e.getValue(), path, inObjectList, ints, lists, enums, ids);
                path.remove(path.size() - 1);
            }
        } else if (node.isArray()) {
            JsonNode items = schema.get("items");
            if (items != null && "string".equals(items.path("type").asString(""))) {
                lists.add(new StrList(List.copyOf(path), items.path("pattern").asString(""), schema.path("maxItems").asInt(1000)));
            } else if (items != null) {
                for (int i = 0; i < node.size(); i++) {
                    path.add(i);
                    walk(items, node.get(i), path, true, ints, lists, enums, ids);
                    path.remove(path.size() - 1);
                }
            }
        } else if (node.isIntegralNumber()) {
            ints.add(new IntLeaf(List.copyOf(path), schema.path("minimum").asLong(Long.MIN_VALUE / 4),
                    schema.path("maximum").asLong(Long.MAX_VALUE / 4)));
        } else if (node.isString() && inObjectList) {
            ids.computeIfAbsent(schema.path("pattern").asString(""), p -> new LinkedHashSet<>()).add(node.asString());
        }
    }

    // ------------------------------------------------------------------ 겹침

    private static void overlaps(ObjectNode base, List<StrList> lists, Map<String, Set<String>> ids, Hints h, Random rng,
            List<Draft> out) {
        List<StrList[]> pairs = new ArrayList<>();
        for (int i = 0; i < lists.size(); i++) {
            for (int j = i + 1; j < lists.size(); j++) {
                if (lists.get(i).pattern.equals(lists.get(j).pattern)) {
                    pairs.add(new StrList[] {lists.get(i), lists.get(j)});
                }
            }
        }
        // 같은 종류의 목록이 셋 이상이면 가장 큰 것은 전체 명단으로 보고 짝에서 뺀다(나머지가 그 안에서 고른다).
        pairs.removeIf(p -> {
            List<StrList> group = lists.stream().filter(l -> l.pattern.equals(p[0].pattern)).toList();
            if (group.size() < 3 || ids.containsKey(p[0].pattern)) {
                return false;
            }
            StrList roster = group.stream().max((x, y) -> Integer.compare(get(base, x.path).size(), get(base, y.path).size())).orElseThrow();
            return p[0] == roster || p[1] == roster;
        });
        Collections.shuffle(pairs, rng);
        for (StrList[] p : pairs) {
            List<String> pool = pool(base, p[0].pattern, lists, ids, p);
            if (pool.isEmpty()) {
                continue;
            }
            int tier = cross(h, p[0].path, p[1].path) ? 0 : 3;
            String a = name(p[0].path);
            String b = name(p[1].path);
            String x = pool.get(0);
            out.add(new Draft(tier, with(base, p[0].path, strings(List.of(x)), p[1].path, strings(List.of(x))), "overlap",
                    a + ", " + b + " 모두 " + x,
                    a + "와(과) " + b + "가 같은 대상 " + x + " 하나를 함께 가리키게 했습니다."));
            if (pool.size() >= 3) {
                out.add(new Draft(tier, with(base, p[0].path, strings(pool.subList(0, 2)), p[1].path, strings(pool.subList(1, 3))),
                        "overlap", a + ", " + b + " 일부만 겹침 (" + pool.get(1) + ")", a + "와(과) " + b + "가 일부만 겹치게 했습니다(" + pool.get(1) + ")."));
            }
            if (pool.size() >= 2) {
                List<String> all = pool.subList(0, Math.min(pool.size(), Math.min(p[0].max, p[1].max)));
                out.add(new Draft(tier, with(base, p[0].path, strings(all), p[1].path, strings(all)), "overlap",
                        a + ", " + b + " 전부 겹침 (" + all.size() + "개)",
                        a + "와(과) " + b + "가 전부 겹치게 했습니다(" + all.size() + "개)."));
            }
            out.add(new Draft(4, with(base, p[0].path, strings(List.of(x)), p[1].path, strings(List.of())), "bound",
                    a + "만 " + x + ", " + b + " 비움",
                    a + "에만 " + x + "를 넣고 " + b + "는 비웠습니다(겹치지 않는 대조)."));
        }
    }

    /**
     * 목록에 넣을 수 있는 대상들. 객체 목록에 같은 패턴의 ID가 있으면 그것(주문 목록의 주문 번호 등),
     * 아니면 같은 패턴의 다른 목록 가운데 가장 큰 것(전체 명단), 그것도 없으면 두 목록에 지금 든 값.
     */
    private static List<String> pool(ObjectNode base, String pattern, List<StrList> lists, Map<String, Set<String>> ids,
            StrList[] pair) {
        if (ids.containsKey(pattern)) {
            return List.copyOf(ids.get(pattern));
        }
        List<String> best = List.of();
        for (StrList l : lists) {
            if (l.pattern.equals(pattern) && l != pair[0] && l != pair[1]) {
                List<String> v = values(get(base, l.path));
                best = v.size() > best.size() ? v : best;
            }
        }
        if (!best.isEmpty()) {
            return best;
        }
        Set<String> both = new LinkedHashSet<>(values(get(base, pair[0].path)));
        both.addAll(values(get(base, pair[1].path)));
        return List.copyOf(both);
    }

    // ------------------------------------------------------------------ 맞닿음

    private static void touches(ObjectNode base, List<IntLeaf> ints, Hints h, Random rng, List<Draft> out) {
        List<IntLeaf[]> pairs = new ArrayList<>();
        for (IntLeaf i : ints) {
            for (IntLeaf j : ints) {
                if (i != j) {
                    pairs.add(new IntLeaf[] {i, j});
                }
            }
        }
        Collections.shuffle(pairs, rng);
        // 한쪽은 A, 다른 쪽은 B의 변경에 닿는 짝부터. 같은 묶음 안의 짝(시작과 끝, 가격과 할인액)은 그다음이다.
        for (int delta : new int[] {0, 1, -1}) {
            for (IntLeaf[] p : pairs) {
                boolean siblings = parent(p[0].path).equals(parent(p[1].path));
                int tier = !cross(h, p[0].path, p[1].path) || !sameUnit(p[0], p[1]) ? 3 : siblings ? 5 : 0;
                long target = get(base, p[1].path).asLong() + delta;
                String a = name(p[0].path);
                String b = name(p[1].path);
                // a = b + 1 과 b = a - 1 은 같은 관계다.
                String key = a.compareTo(b) < 0 ? a + "|" + b + "|" + delta : b + "|" + a + "|" + -delta;
                String why = name(p[0].path) + "을(를) " + name(p[1].path) + (delta == 0 ? "와(과) 같게" : delta > 0 ? "보다 1 크게" : "보다 1 작게")
                        + " 맞췄습니다(" + target + ").";
                move(base, ints, p[0], target, tier, "touch", a + " = " + b + step(delta) + " (" + target + ")", why, key, !siblings, out);
            }
        }
        List<IntLeaf[]> triples = new ArrayList<>();
        for (IntLeaf i : ints) {
            for (int a = 0; a < ints.size(); a++) {
                for (int b = a + 1; b < ints.size(); b++) {
                    IntLeaf j = ints.get(a);
                    IntLeaf l = ints.get(b);
                    // 같은 단위의 둘(시각과 시각)에 다른 하나(길이)를 더한 꼴만 본다: i = j + l
                    // 또는 한 묶음 안의 같은 단위 셋(가격 = 쿠폰 + 포인트).
                    boolean mixed = !parent(i.path).equals(parent(j.path)) && !parent(i.path).equals(parent(l.path))
                            && sameUnit(i, j) != sameUnit(i, l);
                    if (i != j && i != l && (mixed || oneGroup(i, j, l))) {
                        triples.add(new IntLeaf[] {i, j, l});
                    }
                }
            }
        }
        Collections.shuffle(triples, rng);
        triples.sort((x, y) -> Boolean.compare(!(cross(h, x[0].path, x[1].path) || cross(h, x[0].path, x[2].path)),
                !(cross(h, y[0].path, y[1].path) || cross(h, y[0].path, y[2].path))));
        triples.sort((x, y) -> Boolean.compare(oneGroup(x[0], x[1], x[2]), oneGroup(y[0], y[1], y[2])));
        for (int delta : new int[] {-1, 0, 1}) {
            for (IntLeaf[] p : triples.subList(0, Math.min(MAX_TRIPLES, triples.size()))) {
                boolean group = oneGroup(p[0], p[1], p[2]);
                int tier = !(cross(h, p[0].path, p[1].path) || cross(h, p[0].path, p[2].path)) ? 3 : group ? 6 : 1;
                long target = get(base, p[1].path).asLong() + get(base, p[2].path).asLong() + delta;
                String why = name(p[0].path) + "을(를) " + name(p[1].path) + " + " + name(p[2].path)
                        + (delta == 0 ? "와(과) 같게" : delta > 0 ? "보다 1 크게" : "보다 1 작게") + " 맞췄습니다(" + target + ").";
                String title = name(p[0].path) + " = " + name(p[1].path) + " + " + name(p[2].path) + step(delta) + " (" + target + ")";
                move(base, ints, p[0], target, tier, "touch", title, why, name(p[0].path) + "=" + name(p[1].path) + "+" + name(p[2].path) + "|" + delta, !group, out);
            }
        }
    }

    private static String step(long delta) {
        return delta == 0 ? "" : delta > 0 ? " + " + delta : " - " + -delta;
    }

    private static boolean oneGroup(IntLeaf i, IntLeaf j, IntLeaf l) {
        return parent(i.path).equals(parent(j.path)) && parent(i.path).equals(parent(l.path)) && sameUnit(i, j) && sameUnit(i, l);
    }

    /** 값의 범위가 절반 이상 겹치면 같은 단위(시각과 시각, 수량과 수량)로 본다. */
    private static boolean sameUnit(IntLeaf x, IntLeaf y) {
        double inter = Math.min(x.max, y.max) - Math.max(x.min, y.min);
        double union = Math.max(x.max, y.max) - Math.min(x.min, y.min);
        return union <= 0 || inter / union >= 0.5;
    }

    /** 정수 하나를 옮긴다. 같은 묶음에 다른 정수가 있으면(시작과 끝처럼) 간격을 지키도록 함께 옮긴 후보를 먼저 낸다. */
    private static void move(ObjectNode base, List<IntLeaf> ints, IntLeaf leaf, long target, int tier, String strategy,
            String title, String why, String key, boolean shift, List<Draft> out) {
        if (target < leaf.min || target > leaf.max) {
            return;
        }
        long delta = target - get(base, leaf.path).asLong();
        if (delta == 0) {
            return;
        }
        // 값 하나만 옮기는 후보: 크기 순서가 뒤집히는 다른 정수를 같은 만큼 옮긴 것을 먼저 낸다. 그것을 쓰면 값 하나만 옮긴 것은 쓰지 않는다.
        if (key == null && (strategy.equals("constant") || strategy.equals("bound"))) {
            ObjectNode kept = base.deepCopy();
            List<String> with = new ArrayList<>();
            boolean ok = true;
            long from = get(base, leaf.path).asLong();
            for (IntLeaf s : ints) {
                long v = get(base, s.path).asLong();
                if (s != leaf && sameUnit(s, leaf) && Long.compare(v, from) != Long.compare(v, target)) {
                    ok &= v + delta >= s.min && v + delta <= s.max;
                    set(kept, s.path, Json.MAPPER.getNodeFactory().numberNode(v + delta));
                    with.add(name(s.path));
                }
            }
            if (ok && !with.isEmpty()) {
                key = "keep|" + title;
                set(kept, leaf.path, Json.MAPPER.getNodeFactory().numberNode(target));
                out.add(new Draft(tier, kept, strategy, title + ", " + String.join(", ", with) + "도 함께",
                        why + " 크기 순서가 뒤집히지 않게 " + String.join(", ", with) + "도 같은 만큼 옮겼습니다.", key));
            }
        }
        ObjectNode shifted = base.deepCopy();
        boolean moved = false;
        boolean fits = true;
        for (IntLeaf s : ints) {
            if (shift && s != leaf && parent(s.path).equals(parent(leaf.path)) && !parent(leaf.path).isEmpty()) {
                long v = get(base, s.path).asLong() + delta;
                fits &= v >= s.min && v <= s.max;
                set(shifted, s.path, Json.MAPPER.getNodeFactory().numberNode(v));
                moved = true;
            }
        }
        if (moved && fits) {
            set(shifted, leaf.path, Json.MAPPER.getNodeFactory().numberNode(target));
            out.add(new Draft(tier, shifted, strategy, title, why + " 같은 묶음의 값도 간격을 지켜 함께 옮겼습니다.", key));
        }
        ObjectNode plain = base.deepCopy();
        set(plain, leaf.path, Json.MAPPER.getNodeFactory().numberNode(target));
        out.add(new Draft(tier, plain, strategy, title, why, key));
    }

    // ------------------------------------------------------------------ 변경에 나온 숫자, 경계

    private static void constants(ObjectNode base, List<IntLeaf> ints, Hints h, List<Draft> out) {
        for (long c : h.constants) {
            for (IntLeaf i : ints) {
                if (!side(h.sideA, i.path) && !side(h.sideB, i.path)) {
                    continue;
                }
                for (long v : new long[] {c, c + 1, c - 1}) {
                    move(base, ints, i, v, 2, "constant", name(i.path) + " = 변경에 적힌 " + c + step(v - c) + (v == c ? "" : " (" + v + ")"), name(i.path) + "에 변경에 적힌 숫자 " + c + (v == c ? "" : v > c ? "보다 1 큰 값" : "보다 1 작은 값")
                            + "을 넣었습니다(" + v + ").", null, true, out);
                }
            }
        }
    }

    private static void bounds(ObjectNode base, List<IntLeaf> ints, List<StrList> lists, Map<String, Set<String>> ids,
            List<Draft> out) {
        for (IntLeaf i : ints) {
            if (i.min > Long.MIN_VALUE / 8) {
                move(base, ints, i, i.min, 4, "bound", name(i.path) + " 가장 작은 값 (" + i.min + ")", name(i.path) + "을(를) 가장 작은 값으로 했습니다(" + i.min + ").", null, false, out);
            }
            if (i.max < Long.MAX_VALUE / 8) {
                move(base, ints, i, i.max, 4, "bound", name(i.path) + " 가장 큰 값 (" + i.max + ")", name(i.path) + "을(를) 가장 큰 값으로 했습니다(" + i.max + ").", null, false, out);
            }
        }
        for (StrList l : lists) {
            out.add(new Draft(4, with(base, l.path, strings(List.of()), null, null), "bound", name(l.path) + " 비움", name(l.path) + "을(를) 비웠습니다."));
            List<String> pool = pool(base, l.pattern, lists, ids, new StrList[] {l, l});
            List<String> all = pool.subList(0, Math.min(pool.size(), l.max));
            out.add(new Draft(4, with(base, l.path, strings(all), null, null), "bound",
                    name(l.path) + "에 가능한 대상 모두 (" + all.size() + "개)",
                    name(l.path) + "에 넣을 수 있는 대상을 모두 넣었습니다(" + all.size() + "개)."));
        }
    }

    // ------------------------------------------------------------------ 도움 함수

    private static boolean cross(Hints h, List<Object> x, List<Object> y) {
        if (h.sideA.isEmpty() && h.sideB.isEmpty()) {
            return true;   // 단서가 없으면 모든 짝을 같은 순위로 본다.
        }
        return side(h.sideA, x) && side(h.sideB, y) || side(h.sideB, x) && side(h.sideA, y);
    }

    private static boolean side(Set<String> names, List<Object> path) {
        return path.stream().anyMatch(names::contains);
    }

    private static List<Object> parent(List<Object> path) {
        return path.subList(0, path.size() - 1);
    }

    static String name(List<Object> path) {
        StringBuilder sb = new StringBuilder();
        for (Object o : path) {
            sb.append(o instanceof Integer i ? "[" + i + "]" : (sb.isEmpty() ? "" : ".") + o);
        }
        return sb.toString();
    }

    private static List<String> values(JsonNode array) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.asString()));
        return out;
    }

    private static ArrayNode strings(List<String> values) {
        ArrayNode a = Json.MAPPER.createArrayNode();
        values.forEach(a::add);
        return a;
    }

    private static ObjectNode with(ObjectNode base, List<Object> p1, JsonNode v1, List<Object> p2, JsonNode v2) {
        ObjectNode copy = base.deepCopy();
        set(copy, p1, v1);
        if (p2 != null) {
            set(copy, p2, v2);
        }
        return copy;
    }

    private static JsonNode get(JsonNode root, List<Object> path) {
        JsonNode n = root;
        for (Object o : path) {
            n = o instanceof Integer i ? n.get(i) : n.get((String) o);
        }
        return n;
    }

    private static void set(JsonNode root, List<Object> path, JsonNode value) {
        JsonNode n = get(root, parent(path));
        Object last = path.get(path.size() - 1);
        if (last instanceof Integer i) {
            ((ArrayNode) n).set(i, value);
        } else {
            ((ObjectNode) n).set((String) last, value);
        }
    }
}
