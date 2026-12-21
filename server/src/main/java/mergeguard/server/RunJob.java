package mergeguard.server;

import java.time.Instant;

/**
 * 서버가 관리하는 실행 한 건(runs/&lt;runId&gt;/job.json). 판정 결과는 여기 복사하지 않고
 * 실행기가 남긴 run.json에서 읽는다.
 */
public record RunJob(String runId, String parentRunId, String kind, RunStatus status, String projectId,
        String domain, String caseId, String source, String inputSha256, Refs refs, Instant createdAt,
        Instant startedAt, Instant finishedAt, String runnerRunId, RunError error) {

    public record Refs(String a, String b, String fixed) {
    }

    public record RunError(String code, String message) {
    }

    RunJob running(Instant at) {
        return new RunJob(runId, parentRunId, kind, RunStatus.RUNNING, projectId, domain, caseId, source,
                inputSha256, refs, createdAt, at, null, null, null);
    }

    RunJob done(Instant at, String runnerId) {
        return new RunJob(runId, parentRunId, kind, RunStatus.DONE, projectId, domain, caseId, source,
                inputSha256, refs, createdAt, startedAt, at, runnerId, null);
    }

    RunJob failed(Instant at, String runnerId, String code, String message) {
        return new RunJob(runId, parentRunId, kind, RunStatus.FAILED, projectId, domain, caseId, source,
                inputSha256, refs, createdAt, startedAt, at, runnerId, new RunError(code, message));
    }
}
