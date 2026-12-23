package mergeguard.server;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 저장소에 들어 있는 규칙 파일(mergeguard/rules.json, GitHub Action이 읽는 파일). 작업 폴더의 것을 읽기만 한다.
 * 이 PC에서는 사람이 승인한 규칙만 판정에 쓰므로, 여기서 읽은 것도 초안으로 넣어 승인을 받는다.
 *
 * @param total   파일에 적힌 규칙 수
 * @param fresh   아직 이 프로젝트에 없는 규칙. {requirement, rule} 모양 그대로
 * @param problem 파일이 있는데 읽지 못한 이유. 없으면 null
 */
record RepoRules(int total, List<JsonNode> fresh, String problem) {
    /** 넣지 못한 규칙 하나 */
    record Refused(String id, String reason) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final long MAX_BYTES = 1_000_000;
    private static final RepoRules NONE = new RepoRules(0, List.of(), null);

    /** @param have 이 프로젝트에 이미 있는 규칙 id */
    static RepoRules read(Path repo, Set<String> have) {
        Path file = repo.resolve(CiExport.RULES);
        JsonNode all;
        try {
            // 받아 온 저장소의 링크가 저장소 밖의 파일을 가리킬 수 있으므로 따라가지 않는다
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(file.getParent())) {
                return NONE;
            }
            if (Files.size(file) > MAX_BYTES) {
                return new RepoRules(0, List.of(), "저장소의 " + CiExport.RULES + "이 너무 큽니다");
            }
            all = JSON.readTree(Files.readString(file));
        } catch (IOException | tools.jackson.core.JacksonException e) {
            return new RepoRules(0, List.of(), "저장소의 " + CiExport.RULES + "을 JSON으로 읽지 못했습니다");
        }
        int total = 0;
        List<JsonNode> fresh = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>(have);
        for (JsonNode r : all.isArray() ? all : List.of(all)) {
            if (!r.path("rule").isObject()) {
                return new RepoRules(0, List.of(), "저장소의 " + CiExport.RULES + "이 규칙 파일의 모양이 아닙니다({\"requirement\": 문장, \"rule\": {…}} 하나 또는 그 배열)");
            }
            total++;
            String id = id(r);
            if (id == null || seen.add(id)) {
                fresh.add(r);
            }
        }
        return new RepoRules(total, fresh, null);
    }

    static String id(JsonNode entry) {
        return entry.path("rule").path("id").asString(null);
    }

    /** 화면에 보일 것. 규칙 파일이 없으면 null */
    Map<String, Object> view() {
        if (total == 0 && problem == null) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("file", CiExport.RULES);
        m.put("total", total);
        m.put("fresh", fresh.stream().map(r -> r.path("requirement").asString(id(r))).toList());
        m.put("problem", problem);
        return m;
    }
}
