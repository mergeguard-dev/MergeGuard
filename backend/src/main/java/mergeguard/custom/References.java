package mergeguard.custom;

import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;

/** 입력값 참조. "$orders", "$orders.0.id", 반복 중인 원소는 "$item", "$item.id". */
final class References {
    static final Pattern REF = Pattern.compile("^\\$[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)*$");

    private References() {
    }

    /** @return 없으면 null */
    static JsonNode resolve(String ref, JsonNode values, JsonNode item) {
        String[] parts = ref.substring(1).split("\\.");
        JsonNode n = item != null && parts[0].equals("item") ? item : values.get(parts[0]);
        for (int i = 1; i < parts.length && n != null; i++) {
            n = n.isArray() ? (parts[i].matches("\\d{1,6}") ? n.get(Integer.parseInt(parts[i])) : null) : n.get(parts[i]);
        }
        return n;
    }
}
