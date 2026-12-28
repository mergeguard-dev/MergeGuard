package mergeguard.inputgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * 연결 파일의 inputSchema만 보고 만드는 고정 시드 무작위 입력. 공지·예약의 RandomInputGenerator와 같은 자리에 쓰는 기준선이다.
 * 정수는 범위 안에서, 목록 길이는 minItems~maxItems 안에서 고르게 뽑는다. 경계나 겹침을 일부러 노리지 않고, 두 브랜치의 변경도 보지 않는다.
 * <p>
 * 문자열은 입력 하나마다 패턴별 후보(1~{@value #MAX_POOL}개)를 먼저 뽑아 두고 그 안에서 고른다. 주문 번호와 취소할 번호처럼
 * 같은 패턴을 쓰는 항목이 같은 대상을 가리킬 수 있어야 요청이 의미를 갖기 때문이다(공지 생성기가 명단 안에서 구독자를 고르는 것과 같다).
 * 서로 달라야 하는 목록(uniqueItems)이 후보보다 길면 그 길이만큼 후보를 더 뽑는다.
 * 후보 크기의 범위(1~{@value #MAX_POOL})는 평가를 한 번도 돌리기 전에 정했다. 결과가 생긴 뒤에는 바꾸지 않는다(바꾸면 이름의 v1을 올린다).
 * <p>
 * 읽는 키워드: type, enum, const, properties, required, items, minItems, maxItems, uniqueItems, minimum, maximum,
 * exclusiveMinimum, exclusiveMaximum, multipleOf, pattern, minLength, maxLength, oneOf, anyOf, $ref(#/...).
 * 그 밖의 조건(allOf, if, format 등)은 반영하지 않는다. 만든 입력은 AI 제안과 같은 가져오기 검사를 거치고, 통과하지 못하면
 * 형식 오류로 센다(다시 뽑지 않는다). 읽을 수 없는 패턴은 IllegalArgumentException.
 */
public final class SchemaRandomGenerator {
    public static final String VERSION = "random-schema-v1";
    static final int MAX_POOL = 20;
    private static final int DEFAULT_INT_SPAN = 1000;
    private static final int DEFAULT_EXTRA_ITEMS = 5;
    private static final int MAX_DEPTH = 24;

    private final JsonNode root;
    private final SplittableRandom rng;
    private final Map<String, List<String>> pools = new HashMap<>();

    private SchemaRandomGenerator(JsonNode root, SplittableRandom rng) {
        this.root = root;
        this.rng = rng;
    }

    /** {"caseId":"random-NN","domain":"custom","values":{...}} K개를 담은 JSON 배열. */
    public static String generate(JsonNode inputSchema, int k, long seed) {
        SplittableRandom rng = new SplittableRandom(seed);
        ArrayNode arr = Json.MAPPER.createArrayNode();
        for (int i = 1; i <= k; i++) {
            ObjectNode o = arr.addObject();
            o.put("caseId", String.format(java.util.Locale.ROOT, "random-%02d", i));
            o.put("domain", "custom");
            o.set("values", new SchemaRandomGenerator(inputSchema, rng).value(inputSchema, 0));
        }
        return Json.PRETTY.writeValueAsString(arr) + "\n";
    }

    private JsonNode value(JsonNode schema, int depth) {
        if (depth > MAX_DEPTH) {
            throw new IllegalArgumentException("inputSchema가 너무 깊다($ref가 자신을 가리키는지 확인)");
        }
        if (schema == null || !schema.isObject()) {
            return Json.MAPPER.nullNode();
        }
        if (schema.has("$ref")) {
            return value(resolve(schema.get("$ref").asString("")), depth + 1);
        }
        if (schema.has("const")) {
            return schema.get("const").deepCopy();
        }
        if (schema.path("enum").isArray() && !schema.get("enum").isEmpty()) {
            return schema.get("enum").get(rng.nextInt(schema.get("enum").size())).deepCopy();
        }
        for (String alt : List.of("oneOf", "anyOf")) {
            if (schema.path(alt).isArray() && !schema.get(alt).isEmpty()) {
                return value(schema.get(alt).get(rng.nextInt(schema.get(alt).size())), depth + 1);
            }
        }
        return switch (type(schema)) {
            case "object" -> object(schema, depth);
            case "array" -> array(schema, depth);
            case "integer", "number" -> Json.MAPPER.getNodeFactory().numberNode(integer(schema));
            case "boolean" -> Json.MAPPER.getNodeFactory().booleanNode(rng.nextBoolean());
            case "string" -> Json.MAPPER.getNodeFactory().stringNode(string(schema));
            default -> Json.MAPPER.nullNode();
        };
    }

    private JsonNode resolve(String ref) {
        if (!ref.startsWith("#/")) {
            throw new IllegalArgumentException("$ref는 같은 문서 안(#/...)만 읽는다: " + ref);
        }
        JsonNode at = root;
        for (String part : ref.substring(2).split("/")) {
            at = at.path(part.replace("~1", "/").replace("~0", "~"));
        }
        if (!at.isObject()) {
            throw new IllegalArgumentException("$ref가 가리키는 곳이 없다: " + ref);
        }
        return at;
    }

    private static String type(JsonNode schema) {
        JsonNode t = schema.path("type");
        if (t.isString()) {
            return t.asString();
        }
        if (t.isArray()) {
            for (JsonNode x : t) {
                if (!"null".equals(x.asString(""))) {
                    return x.asString("");
                }
            }
            return "null";
        }
        if (schema.has("properties")) {
            return "object";
        }
        if (schema.has("items")) {
            return "array";
        }
        if (schema.has("pattern") || schema.has("minLength") || schema.has("maxLength")) {
            return "string";
        }
        if (schema.has("minimum") || schema.has("maximum")) {
            return "integer";
        }
        return "null";
    }

    private ObjectNode object(JsonNode schema, int depth) {
        Set<String> required = new LinkedHashSet<>();
        schema.path("required").forEach(r -> required.add(r.asString("")));
        ObjectNode o = Json.MAPPER.createObjectNode();
        for (Map.Entry<String, JsonNode> e : schema.path("properties").properties()) {
            // 필수가 아닌 항목은 반반으로 넣는다.
            if (required.contains(e.getKey()) || rng.nextBoolean()) {
                o.set(e.getKey(), value(e.getValue(), depth + 1));
            }
        }
        return o;
    }

    private ArrayNode array(JsonNode schema, int depth) {
        int min = Math.max(0, schema.path("minItems").asInt(0));
        int max = schema.has("maxItems") ? Math.max(min, schema.get("maxItems").asInt(min)) : min + DEFAULT_EXTRA_ITEMS;
        int n = min + rng.nextInt(max - min + 1);
        boolean unique = schema.path("uniqueItems").asBoolean(false);
        if (unique) {
            growPool(schema.get("items"), n, depth);
        }
        ArrayNode a = Json.MAPPER.createArrayNode();
        Set<JsonNode> seen = new LinkedHashSet<>();
        // 서로 달라야 하는 목록은 같은 값이 나오면 건너뛴다. 값의 종류가 모자라면 짧게 끝난다(채우려고 범위를 벗어나지 않는다).
        for (int i = 0, tries = 0; i < n && tries < n * 20 + 20; tries++) {
            JsonNode v = value(schema.get("items"), depth + 1);
            if (unique && !seen.add(v)) {
                continue;
            }
            a.add(v);
            i++;
        }
        return a;
    }

    private long integer(JsonNode schema) {
        long min = schema.has("exclusiveMinimum") && schema.get("exclusiveMinimum").isNumber()
                ? (long) Math.floor(schema.get("exclusiveMinimum").asDouble()) + 1
                : schema.has("minimum") ? (long) Math.ceil(schema.get("minimum").asDouble()) : 0;
        long max = schema.has("exclusiveMaximum") && schema.get("exclusiveMaximum").isNumber()
                ? (long) Math.ceil(schema.get("exclusiveMaximum").asDouble()) - 1
                : schema.has("maximum") ? (long) Math.floor(schema.get("maximum").asDouble())
                        : Math.addExact(Math.max(min, 0), DEFAULT_INT_SPAN);
        if (!schema.has("minimum") && !schema.has("exclusiveMinimum") && max < 0) {
            min = max - DEFAULT_INT_SPAN;
        }
        long step = schema.path("multipleOf").isIntegralNumber() ? Math.max(1, schema.get("multipleOf").asLong()) : 1;
        long lo = Math.ceilDiv(min, step);
        long hi = Math.floorDiv(max, step);
        if (hi < lo) {
            return min;
        }
        return (lo + rng.nextLong(hi - lo + 1)) * step;
    }

    private String string(JsonNode schema) {
        List<String> pool = pool(schema);
        return pool.get(rng.nextInt(pool.size()));
    }

    /** 이 문자열 항목이 쓰는 후보. 처음 쓰일 때 1~MAX_POOL번 뽑아 만든다(같은 값이 나오면 그만큼 적다). */
    private List<String> pool(JsonNode schema) {
        String pattern = schema.path("pattern").asString(null);
        int minLen = Math.max(0, schema.path("minLength").asInt(pattern == null ? 1 : 0));
        int maxLen = schema.has("maxLength") ? Math.max(minLen, schema.get("maxLength").asInt(minLen))
                : Math.max(minLen, pattern == null ? 8 : Integer.MAX_VALUE);
        String key = pattern + "|" + minLen + "|" + maxLen;
        List<String> pool = pools.get(key);
        if (pool == null) {
            int size = 1 + rng.nextInt(MAX_POOL);
            Set<String> made = new LinkedHashSet<>();
            for (int i = 0; i < size; i++) {
                made.add(one(pattern, minLen, maxLen));
            }
            pool = new ArrayList<>(made);
            pools.put(key, pool);
        }
        return pool;
    }

    private String one(String pattern, int minLen, int maxLen) {
        return pattern == null ? letters(minLen, maxLen) : PatternSampler.sample(pattern, rng);
    }

    /**
     * 서로 다른 값 n개가 필요한 목록(uniqueItems)의 항목이 문자열이면, 후보가 n개가 될 때까지 더 뽑아 둔다.
     * 후보가 모자라 목록이 minItems보다 짧아지면 그 입력은 형식 오류로 세는데, 그것은 후보 크기 때문이지 무작위 때문이 아니다.
     * 패턴이 만들 수 있는 값 자체가 n개보다 적으면 채우지 못하고 끝난다.
     */
    private void growPool(JsonNode items, int n, int depth) {
        JsonNode s = items;
        for (int hops = 0; s != null && s.isObject() && s.has("$ref") && hops <= MAX_DEPTH - depth; hops++) {
            s = resolve(s.get("$ref").asString(""));
        }
        if (s == null || !s.isObject() || s.has("const") || s.has("enum") || s.has("oneOf") || s.has("anyOf")
                || !"string".equals(type(s))) {
            return;
        }
        List<String> pool = pool(s);
        String pattern = s.path("pattern").asString(null);
        int minLen = Math.max(0, s.path("minLength").asInt(pattern == null ? 1 : 0));
        int maxLen = s.has("maxLength") ? Math.max(minLen, s.get("maxLength").asInt(minLen))
                : Math.max(minLen, pattern == null ? 8 : Integer.MAX_VALUE);
        for (int tries = 0; pool.size() < n && tries < n * 20 + 20; tries++) {
            String v = one(pattern, minLen, maxLen);
            if (!pool.contains(v)) {
                pool.add(v);
            }
        }
    }

    private String letters(int minLen, int maxLen) {
        int n = minLen + rng.nextInt(maxLen - minLen + 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            sb.append((char) ('a' + rng.nextInt(26)));
        }
        return sb.toString();
    }
}
