package mergeguard.server;

import java.net.URI;
import java.util.List;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 묶음 점검(입력 여러 개를 한 번에). 입력별 실행은 /api/runs의 것과 같은 기록이다. */
@RestController
@RequestMapping("/api")
class BatchController {
    private final BatchService batches;
    private final SameOrigin origin;
    private final ApprovalToken approval;

    private final ProjectRegistry projects;
    private final RunService runs;

    BatchController(BatchService batches, SameOrigin origin, ApprovalToken approval, ProjectRegistry projects, RunService runs) {
        this.projects = projects;
        this.runs = runs;
        this.batches = batches;
        this.origin = origin;
        this.approval = approval;
    }

    @PostMapping("/batches")
    ResponseEntity<Map<String, Object>> create(@RequestBody(required = false) BatchService.CreateBatch body) {
        GitCheck.require();
        BatchService.Batch b = batches.submit(body);
        return ResponseEntity.accepted().location(URI.create("/api/batches/" + b.batchId())).body(batches.detail(b));
    }

    @GetMapping("/batches")
    List<Map<String, Object>> list(@RequestParam(defaultValue = "50") int limit) {
        return batches.list(limit);
    }

    @GetMapping("/batches/{id}")
    Map<String, Object> get(@PathVariable String id) {
        return batches.detail(batches.get(id));
    }

    /** 끝나지 않은 입력을 모두 취소한다. 실행 하나를 취소할 때와 같이 화면에서 누른 것과 터미널의 check를 Ctrl+C로 멈춘 것만 받는다. */
    @PostMapping("/batches/{id}/cancel")
    ResponseEntity<Map<String, Object>> cancel(@PathVariable String id, HttpServletRequest req) {
        if (!approval.matches(req)) {
            origin.screenOnly(req);
        }
        return ResponseEntity.accepted().body(batches.detail(batches.cancel(id)));
    }

    // ---------------------------------------------------------------- 저장한 상황

    private ProjectRegistry.Project project(String id) {
        return projects.find(id).orElseThrow(() -> new ApiException(org.springframework.http.HttpStatus.NOT_FOUND, "UNKNOWN_PROJECT", "등록되지 않은 프로젝트입니다"));
    }

    @GetMapping("/projects/{id}/inputs")
    List<Map<String, Object>> savedInputs(@PathVariable String id) {
        return batches.saved().list(project(id)).stream().map(SavedInputs::view).toList();
    }

    /** @param runId 이 점검이 쓴 입력을 저장한다. input과 둘 중 하나만 준다 */
    record SaveInput(tools.jackson.databind.JsonNode input, String runId) {
    }

    /** 입력을 이 프로젝트의 "늘 돌릴 상황"으로 저장한다. 점검에 쓸 수 있는 입력만 받는다. 내용이 같은 것이 있으면 그것을 돌려준다. */
    @PostMapping(path = "/projects/{id}/inputs", consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    Map<String, Object> saveInput(@PathVariable String id, @RequestBody(required = false) SaveInput body) throws java.io.IOException {
        ProjectRegistry.Project p = project(id);
        if (body == null || (body.input() == null) == (body.runId() == null)) {
            throw ApiException.badRequest("INVALID_REQUEST", "input이나 runId 가운데 하나가 필요합니다");
        }
        tools.jackson.databind.JsonNode input = body.input();
        if (body.runId() != null) {
            RunJob job = runs.get(body.runId());
            if (!p.id().equals(job.projectId())) {
                throw ApiException.badRequest("INVALID_REQUEST", "이 프로젝트의 점검이 아닙니다: " + body.runId());
            }
            input = tools.jackson.databind.json.JsonMapper.builder().build().readTree(java.nio.file.Files.readAllBytes(runs.inputFile(job)));
        }
        InputValidator.Checked checked = runs.check(p, input);
        if (!checked.errors().isEmpty()) {
            throw new ApiException(org.springframework.http.HttpStatus.BAD_REQUEST, "INVALID_INPUT", "입력이 스키마 또는 판정 규칙의 입력 조건과 맞지 않아 저장하지 않았습니다", checked.errors());
        }
        return SavedInputs.view(batches.saved().save(p, input));
    }

    /** 저장한 상황을 지운다. 지우면 그 입력은 더 돌지 않으므로 사람이 화면에서 누른 것만 받는다. */
    @DeleteMapping("/projects/{id}/inputs/{name}")
    ResponseEntity<Void> removeInput(@PathVariable String id, @PathVariable String name, HttpServletRequest req) {
        origin.screenOnly(req);
        batches.saved().remove(project(id), name);
        return ResponseEntity.noContent().build();
    }

    /** 묶음과 그 안의 점검 기록을 모두 지운다. 되돌릴 수 없으므로 사람이 화면에서 누른 것만 받는다. */
    @DeleteMapping("/batches/{id}")
    ResponseEntity<Void> delete(@PathVariable String id, HttpServletRequest req) {
        origin.screenOnly(req);
        batches.delete(id);
        return ResponseEntity.noContent().build();
    }
}
