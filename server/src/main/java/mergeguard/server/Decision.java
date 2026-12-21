package mergeguard.server;

import java.time.Instant;
import java.util.Set;

import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** 사람이 내린 결정 하나. AI가 쓰는 MCP 도구에는 결정 기능이 없다. */
record Decision(String status, String by, String via, String note) {
    /** 요청 본문. */
    record Body(String decision, String note, String by, String via) {
        Decision checked() {
            if (!"adopted".equals(decision) && !"rejected".equals(decision)) {
                throw ApiException.badRequest("INVALID_REQUEST", "decision은 adopted 또는 rejected");
            }
            for (String s : new String[] {note, by}) {
                if (s != null && s.length() > 500) {
                    throw ApiException.badRequest("INVALID_REQUEST", "note와 by는 500자 이하");
                }
            }
            return new Decision(decision, by, Set.of("web", "terminal").contains(String.valueOf(via)) ? via : "web", note);
        }
    }

    ObjectNode toJson() {
        ObjectNode n = JsonMapper.builder().build().createObjectNode();
        return n.put("status", status).put("by", by).put("via", via).put("note", note).put("at", Instant.now().toString());
    }
}
