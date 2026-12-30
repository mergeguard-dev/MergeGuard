package mergeguard.server;

import java.util.Map;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import tools.jackson.databind.JsonNode;

/**
 * 화면에서 연결한 AI에게 묻는 두 가지: 위반의 원인, 문장으로 적은 규칙의 초안.
 * 둘 다 저장된 키로 바깥 서비스를 부르고 이 PC의 자료를 보내는 일이라 이 서버의 화면에서 누른 것만 받는다.
 * 사람의 결정(규칙 승인, 제안 채택)은 여기에 없다.
 */
@RestController
@RequestMapping("/api")
class AiHelpController {
    private final AiExplain explain;
    private final AiRules rules;
    private final AiFix fix;
    private final SameOrigin origin;

    AiHelpController(AiExplain explain, AiRules rules, AiFix fix, SameOrigin origin) {
        this.explain = explain;
        this.rules = rules;
        this.fix = fix;
        this.origin = origin;
    }

    /** 본문 {"rule", "subjectId"}는 물을 위반. 빼면 첫 위반. 답이 올 때까지 기다린다. */
    @PostMapping(path = "/runs/{runId}/ai/explain", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    JsonNode explain(@PathVariable String runId, @RequestBody(required = false) Map<String, String> body, jakarta.servlet.http.HttpServletRequest req) {
        GitCheck.require();
        origin.screenOnly(req);
        return explain.explain(runId, body == null ? null : body.get("rule"), body == null ? null : body.get("subjectId"));
    }

    /**
     * 본문 {"rule", "subjectId"}는 고칠 위반. 빼면 첫 위반. 수정안은 제안으로만 붙는다.
     * 브랜치를 만들고 고친 코드를 실행하는 것은 사람이 수정안을 읽고 채택한 뒤다.
     */
    @PostMapping(path = "/runs/{runId}/ai/fix", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    JsonNode fix(@PathVariable String runId, @RequestBody(required = false) Map<String, String> body, jakarta.servlet.http.HttpServletRequest req) {
        GitCheck.require();
        origin.screenOnly(req);
        return fix.fix(runId, body == null ? null : body.get("rule"), body == null ? null : body.get("subjectId"));
    }

    /** 본문 {"requirement": 문장}. 초안만 넣는다. 승인은 규칙 목록에서 사람이 한다. */
    @PostMapping(path = "/projects/{id}/rules/from-sentence", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    AiRules.Result fromSentence(@PathVariable String id, @RequestBody(required = false) Map<String, String> body, jakarta.servlet.http.HttpServletRequest req) {
        origin.screenOnly(req);
        return rules.draft(id, body == null ? null : body.get("requirement"));
    }
}
