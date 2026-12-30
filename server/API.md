# MergeGuard 실행 서버 API (v1.17)

v1.17 (2026-12-30): `/adapter/scan`의 `hints`(앱을 띄우는 데 필요해 보이는 DB, 로그인, 환경 변수). 연결 파일의 `observe[].forEach`, `observe[].single`과 채우는 관측 주소. "연결 파일 양식이 쓰는 것" 참고. 모두 더한 것이라 예전 화면과 연결 파일은 그대로 동작한다.

v1.16 (2026-12-30): 묶음 점검(`/api/batches`, 입력 여러 개를 한 번에)과 저장한 상황(`/api/projects/{id}/inputs`). RunSummary에 `batch`. 맨 아래 "묶음 점검과 저장한 상황 (v1.16)" 참고. 입력 하나짜리 점검(`POST /api/runs`)은 그대로다.

v1.16에 함께 들어간 것: 화면에서 연결한 AI에게 수정안 받기(`POST /api/runs/{runId}/ai/fix`). "연결한 AI에게 묻기"의 "수정안 받기" 참고.

v1.16에 함께 들어간 것: 통과한 점검 가운데 초록 "문제 없음"으로 보이면 안 되는 것을 목록에서도 알 수 있게 했다. RunSummary에 `needsReview`, `untested`, RunDetail에 `untestedSteps`, Project에 `ready`. 판정(`outcome`)과 종료 코드는 바꾸지 않는다. 모두 더한 필드라 예전 화면은 그대로 동작한다.

v1.15 (2026-12-28): 화면에서 연결한 AI에게 위반의 원인을 묻기(`POST /api/runs/{runId}/ai/explain`)와 문장으로 규칙 초안 받기(`POST /api/projects/{id}/rules/from-sentence`). Analysis에 `requestedBy`. 맨 아래 "연결한 AI에게 묻기 (v1.15)" 참고.

v1.14 (2026-12-26): 실행 상세의 `record.refusedEverywhere`(그 요청을 받은 모든 버전이 똑같이 거절한 요청). 이런 요청 때문에 `ENVIRONMENT_ERROR`로 끝나던 점검이 끝까지 판정된다. 여러 모듈 프로젝트의 `teamTests`가 모듈 폴더의 보고서를 더한다.

v1.13 (2026-12-23): 실행 상세의 `pendingRules`(점검을 접수할 때 승인하지 않은 규칙 후보)와 `record.followOnRefusals`(앞 요청이 거절돼 뒤따라 거절된 요청). 자동으로 만든 상황의 제안 `title`이 상황마다 다르다.

v1.12 (2026-12-23): Docker 상태(`GET /api/system/docker`), 서버 끄기(`POST /api/system/stop`), `/api/system`의 `pid`, 새 오류 코드 `SERVER_STOPPED`. "화면 안내용"과 "점검 취소" 참고.

v1.11 (2026-12-23): 하위 폴더의 프로젝트 고르기(`/adapter/scan`의 `rootBuild`, `projectDirs`), 저장소의 규칙 파일을 초안으로 넣기(`POST /api/projects/{id}/rules/from-repo`). "연결 파일 양식이 쓰는 것"과 "저장소의 규칙 파일 (v1.11)" 참고.

v1.10 (2026-12-22): 끝난 점검 기록 지우기(`DELETE /api/runs/{runId}`)와 시작 전 분석 지우기(`DELETE /api/analyses/{id}`), 돌고 있는 점검 취소(`POST /api/runs/{runId}/cancel`). 맨 아래 "점검 기록 지우기 (v1.10)" 참고.

v1.9 (2026-12-22): AI 없이 화면에서 연결 파일 쓰기, 연결 시험, 규칙 넣기. 맨 아래 "AI 없이 화면에서 준비하기 (v1.9)" 참고.

v1.8 (2026-12-21): 앱 안의 자동 준비. 맨 아래 "자동 준비 (v1.8)" 참고.

v1.7 (2026-12-21): AI 연결과 GitHub 로그인. 맨 아래 "AI 연결과 GitHub 로그인 (v1.7)" 참고.

v1.6 (2026-12-21): AI 없이 시험 입력 만들기. 맨 아래 "AI 없이 시험 입력 만들기 (v1.6)" 참고.

v1.5 (2026-12-21): AI가 쓴 연결 파일 초안과 사람의 승인. 맨 아래 "AI 초안과 승인 (v1.5)" 참고.

v1.4 (2026-12-21): GitHub 저장소 받기(`POST /api/projects/import`, `POST /api/projects/{id}/refresh`)를 더했고, Project에 `example`, `origin`이 생겼다. 맨 아래 "저장소 받기 (v1.4)" 참고. v1.3 필드는 그대로다.

v1.3 (2026-12-19): `GET /api/system`을 더했고, 프로젝트 점검 항목에 `features`(기능 구분)가 생겼다. 서버가 빌드한 화면을 `/`에서 내보낸다(`/api`, `/mcp`는 그대로). v1.2 필드는 그대로다.

v1.2 (2026-12-18): AI 작업 기록(분석·제안·원인 설명·수정안)과 사람의 결정, 프로젝트 등록·규칙 승인을 더했다. 아래 "AI 작업"과 "프로젝트 등록과 규칙" 절. v1.1 필드는 그대로다. 예전 서버는 새 경로에 404를 준다.

v1.1 (2026-12-18): 화면 담당 요청으로 버전별 관측·로그 경로와 `progress` 필드를 더했다. v1 필드는 그대로다.

웹 화면이 이 문서를 기준으로 만든다. 모양을 바꾸면 이 문서와 `src/test/java/mergeguard/server/RunApiTest.java`를 같이 고치고 화면 담당에 알린다.
기본 주소 `http://127.0.0.1:8080`(서버는 이 PC에서만 열린다). CORS는 `http://localhost:5173`만 허용한다(application.yml `mergeguard.cors-origins`). 모든 본문은 UTF-8 JSON. 시각은 ISO-8601 UTC 문자열, 시간은 밀리초.

## 한눈에

| 메서드 | 경로 | 용도 | 성공 |
|---|---|---|---|
| GET | `/api/projects` | 등록된 실험 프로젝트와 브랜치 목록(실행 설정 화면) | 200 `Project[]` |
| POST | `/api/runs` | 새 실행(또는 수정본 재검증) 접수 | 202 `RunDetail` |
| GET | `/api/examples` | 실행 설정 화면의 예시 입력. 입력 스키마와 같은 폴더(`examples/`)의 공개 예시를 이름순으로. 화면은 이름이 프로젝트의 `domain`으로 시작하는 것을 그 프로젝트의 예시로 보여 준다 | 200 `[{name, input}]` |
| GET | `/api/runs?limit=50` | 실행 목록, 최신 순 | 200 `RunSummary[]` |
| GET | `/api/runs/{runId}` | 실행 상세 | 200 `RunDetail` |
| POST | `/api/runs/{runId}/replay` | 같은 입력·같은 커밋으로 재실행. 원본은 그대로, 새 실행 ID | 202 `RunDetail` |
| GET | `/api/runs/{runId}/input` | 고정된 입력 파일 그대로 다운로드 | 200 `application/json` 첨부 |
| GET | `/api/runs/{runId}/log` | 실행기 출력 끝 256KB(텍스트) | 200 `text/plain` |
| GET | `/api/runs/{runId}/versions/{version}/observation` | 그 버전의 실제 발송 기록(실행기 `<버전>/observation.json` 원문) | 200 `application/json` |
| GET | `/api/runs/{runId}/versions/{version}/log?name=build\|app\|container` | 그 버전의 빌드·앱·컨테이너 로그 끝 64KB | 200 `text/plain` |

`{version}`은 `BASE`, `A`, `B`, `MERGED`, `FIXED`. 다른 값이나 다른 `name`은 400 `INVALID_REQUEST`. 파일이 없으면(빌드 실패로 관측 없음, 실행 전 등) 404 `OBSERVATION_NOT_FOUND` / `LOG_NOT_FOUND`. 실행 중에도 이미 끝난 버전의 파일은 받을 수 있다.

실행은 오래 걸린다(도커에서 40초~2분). POST는 즉시 202와 `status: "queued"`를 돌려준다. 화면은 `GET /api/runs/{runId}`를 2초 간격으로 불러 `status`가 `done` 또는 `failed`가 될 때까지 기다린다. 한 번에 하나씩 실행하고 나머지는 줄을 선다.

## 상태(status)

| 값 | 뜻 | 화면 |
|---|---|---|
| `queued` | 접수됨, 앞 실행을 기다림 | 대기 중 |
| `running` | 실행기가 돌고 있음 | 실행 중 |
| `done` | 실행기가 끝까지 돌고 기록(run.json)을 남김. 결과는 `outcome`을 본다 | 결과 표시 |
| `failed` | 실행기 자체가 실패(프로세스 오류, 시간 초과, 기록 없음, 서버 재시작). `error`를 본다. 판정이 없다 | 실행 실패 |

`done`이어도 `outcome`이 `INCONCLUSIVE`(빌드 실패, 기능 불일치, 격리 불가 등)일 수 있다. 이것은 "문제 없음"이 아니다. `outcome` 값: `PASS`, `VIOLATION`, `TEXT_CONFLICT`, `INCONCLUSIVE`. 판정 전에는 `null`.

## POST /api/runs

```json
{
  "projectId": "notice-lab",
  "a": "feature/department",
  "b": "feature/keyword",
  "fixed": null,
  "parentRunId": null,
  "source": "example:notice-overlap",
  "input": { "caseId": "notice-overlap", "domain": "notice", "noticeId": "N01",
             "students": ["S01", "..."], "department": ["..."], "keyword": ["..."] }
}
```

- `projectId` — `GET /api/projects`의 id만 허용. 저장소 경로·URL은 받지 않는다.
- `a`, `b`, `fixed` — 그 프로젝트에 실제로 있는 로컬 브랜치 이름. `fixed`는 선택. 주면 수정본 재검증(`kind: "fixed-recheck"`)이다.
- `parentRunId` — 수정본 재검증일 때 원래 실행 ID(선택, 있으면 존재해야 함).
- `source` — 입력 출처 표시. 자유 문자열(최대 200자). 권장값 `manual`, `example:<이름>`, `claude-code:<파일명>`. 생략하면 `manual`.
- `input` — `examples/input.schema.json`을 만족하는 객체. 서버가 스키마 검사 후 판정 모듈의 파서(NoticeCaseParser/BookingCaseParser)로 한 번 더 검사한다. `input.domain`은 프로젝트의 `domain`과 같아야 한다.

서버는 `input`을 압축 JSON(공백 없음, 키 순서 유지)으로 저장하고, 그 바이트의 SHA-256이 `inputSha256`이다. 다운로드하면 같은 바이트가 나온다.

같은 내용이라도 **파일을 실행기에 직접 준 실행과는 해시가 다르다.** 실행기(`mergeguard-run`)는 받은 파일의 바이트를 그대로 해시하는데, `examples/`의 파일은 들여쓰기가 있고 서버는 공백을 뺀 바이트를 넘기기 때문이다. 예: `notice-overlap`은 명령줄 실행에서 `f7305d3b4680…`, 서버 실행에서 `1be1f5ffd1d2…`. 의도한 차이이고 판정에는 영향이 없다. 서버를 거친 실행끼리, 명령줄 실행끼리는 같은 입력이면 해시가 같다. 두 쪽을 견줄 때는 해시 대신 `caseId`와 입력 내용을 본다.

## 오류 응답 (모든 4xx)

```json
{ "error": "INVALID_INPUT", "message": "입력이 스키마와 맞지 않습니다", "details": ["$.students[0]: 패턴 ^S[0-9]{2,3}$ 불일치"] }
```

| HTTP | error | 경우 |
|---|---|---|
| 400 | `INVALID_REQUEST` | 본문이 JSON이 아님, 필수 필드 없음, 브랜치 이름 형식 오류 |
| 400 | `INVALID_INPUT` | 스키마·파서 검사 실패(`details`에 항목별 이유) |
| 400 | `UNKNOWN_PROJECT` | 등록되지 않은 projectId |
| 400 | `UNKNOWN_BRANCH` | 프로젝트에 없는 브랜치 |
| 400 | `DOMAIN_MISMATCH` | 입력 domain과 프로젝트 domain이 다름 |
| 400 | `PROJECT_UNAVAILABLE` | 등록은 됐지만 저장소 폴더가 없음 |
| 404 | `RUN_NOT_FOUND` | 없는 runId(재실행·부모 지정 포함) |
| 404 | `OBSERVATION_NOT_FOUND`, `LOG_NOT_FOUND` | 버전별 파일 없음 |
| 409 | `NOT_REPLAYABLE` | 원본이 아직 `done`이 아니거나 커밋 ID가 기록되지 않음 |

`INVALID_INPUT`의 `details`는 입력의 `domain`에 맞는 스키마 가지 하나로만 검사한 이유다. 형식은 `"/students/0: does not match the regex pattern ^S[0-9]{2,3}$"`처럼 `JSON 위치: 이유`(스키마 검사기의 영어 문구). 스키마를 통과한 뒤 판정 모듈 파서가 거절하면 `"department: 명단(students)에 없는 ID S99"` 같은 한국어 문구가 온다.

## Project

```json
{ "id": "notice-lab", "domain": "notice", "title": "공지 알림 실험 저장소",
  "branches": ["demo/department-audit", "feature/department", "feature/keyword", "fix/dedupe-recipients", "main"],
  "available": true,
  "suggested": { "a": "feature/department", "b": "feature/keyword" } }
```

`suggested`는 화면이 처음 골라 둘 브랜치 쌍이다. 설정에 적은 쌍이 있으면 그것, 없으면 서버가 기능 브랜치 중 충돌 없이 합쳐지는 첫 쌍을 고른다(`main`, `fix/`, `demo/`, `mergeguard/` 등은 제외). 고를 수 없으면 `null`. 이름순 첫 두 개를 고르면 예약 저장소처럼 Git 충돌로 끝날 수 있으니 이 값을 쓴다.

`ready`(v1.16)는 지금 점검을 시작할 수 있는지다. 직접 등록하거나 불러온 프로젝트는 쓸 수 있는 연결 파일과 판정에 쓰는 승인된 규칙이 있어야 `true`이고, 예제는 늘 `true`다. 화면은 `false`면 "점검 시작" 대신 프로젝트 화면으로 보낸다.

`available: false`면 등록한 경로에 저장소가 없다(lab/build-notice-lab.sh 등을 먼저 실행). 프로젝트 목록은 요청마다 다시 읽으므로 저장소를 만들면 서버를 다시 켜지 않아도 `true`가 된다. 직접 등록한 프로젝트는 등록할 때의 절대 경로를 쓰므로, 폴더를 옮겼거나 다른 PC에서 가져왔으면 `server/bin/mergeguard register`를 다시 실행한다. 저장소 경로는 응답에 넣지 않는다.

## RunSummary (목록 한 줄)

```json
{
  "runId": "R20261218-071502-3fa1",
  "parentRunId": null,
  "kind": "run",
  "status": "done",
  "projectId": "notice-lab",
  "domain": "notice",
  "caseId": "notice-overlap",
  "source": "example:notice-overlap",
  "inputSha256": "1be1f5ff…",
  "refs": { "a": "feature/department", "b": "feature/keyword", "fixed": null },
  "createdAt": "2026-12-18T07:15:02Z",
  "startedAt": "2026-12-18T07:15:02Z",
  "finishedAt": "2026-12-18T07:15:44Z",
  "durationMs": 41870,
  "outcome": "VIOLATION",
  "violationCount": 8
}
```

v1.16부터 끝난 점검에는 두 값이 더 온다. 둘 다 판정을 바꾸지 않고, `outcome`이 `PASS`일 때만 `true`가 된다.

- `needsReview`: 규칙은 지켰지만 합친 결과에서만 팀 테스트가 깨졌거나, 브랜치에서 되던 요청이 합친 결과에서 성공하지 못했다(`failedAfterMerge` 가운데 기대한 거절로 적지 않은 것).
- `untested`: 보낸 요청이 거의 다 거절돼 시험이 되지 않았다. 받은 모든 버전에서 한 번도 성공하지 못한 요청이 성공한 요청보다 많거나 같고, 처음 거절된 요청 뒤로 성공한 요청이 없을 때다. RunDetail에는 그 요청들의 이름이 `untestedSteps`로 함께 온다. MCP `get_run`도 세 값을 준다.

`kind`: `run`, `replay`, `fixed-recheck`. `startedAt`·`finishedAt`·`durationMs`·`outcome`은 해당 시점 전에는 `null`. `violationCount`는 판정 전 `null`.

## RunDetail (상세)

RunSummary의 모든 필드에 다음이 붙는다.

```json
{
  "versions": { "BASE": "7e53e90…", "A": "b478457…", "B": "726f671…", "MERGED": "0337292…", "FIXED": null },
  "ruleVersion": "notice@mergeguard-backend-0.1.0-SNAPSHOT",
  "seed": null,
  "logPath": "runs/R20261218-071502-3fa1/runner.log",
  "runnerRunId": "R20261218-071503-9c2e",
  "error": null,
  "progress": null,
  "violations": [
    { "rule": "NOTICE_DUPLICATE", "subjectId": "S23", "classification": "MERGE_ONLY",
      "firstSeen": "MERGED", "violatedIn": ["MERGED"], "presentInMerged": true,
      "resolvedInFixed": null, "expected": "1회", "actual": "2회" }
  ],
  "reasons": [],
  "comparedToParent": null,
  "record": { "…": "실행기의 run.json 원문 그대로" }
}
```

- `versions` — 네 버전(+FIXED) 커밋 ID. 실행 전, 또는 버전 해석 전에 끝났으면 값이 `null`.
- `violations` — 판정 모듈의 findings 그대로(MERGED에서 처음 위반한 규칙과 근거). `reasons`는 INCONCLUSIVE 이유 코드(예 `BUILD_FAILED`, `FEATURE_MISMATCH`, `ISOLATION_UNAVAILABLE`, `IMAGE_UNAVAILABLE`). `ISOLATION_UNAVAILABLE`은 Docker 데몬에 닿지 못한 것이고, `IMAGE_UNAVAILABLE`은 Docker는 켜져 있는데 실행 이미지를 받거나 확인하지 못한 것이다(2026-12-22부터 나눔. 그 전 기록에는 둘 다 `ISOLATION_UNAVAILABLE`로 남아 있다). 두 경우 모두 원인 한 줄이 `record.environmentError`에 있다.
- `violations`·`reasons`·`record`·`ruleVersion`·`seed` — `done`이 되기 전에는 `null`.
- `progress` — `running`일 때만 값이 있다(그 외 `null`). 예 `{"BASE":"observed","A":"running","B":"pending","MERGED":"pending"}`. 값: `pending`(시작 전), `running`(빌드·실행 중), `observed`(관측 기록 남김), `finished`(관측 없이 끝남, 빌드 실패 등). 실행기의 버전 폴더와 observation.json 존재로 추정한 값이므로 최종 결과는 `record.executions`를 본다. 실행기가 병합 단계에 있을 때는 모두 `pending`이다.
- `comparedToParent` — 재실행일 때만: `{ "sameInput": true, "sameVersions": true, "sameObservations": true, "sameVerdict": true }`.
- `pendingRules` — 점검을 접수할 때 승인도 거절도 하지 않은 규칙 후보 `[{ "id", "title" }]`(v1.13). 판정에 쓰지 않았다. 나중에 승인해도 바뀌지 않는다. 예제와 이 기록이 없던 때의 점검은 `null`.
- `record.refusedEverywhere` — 그 요청을 받은 모든 버전이 같은 응답을 같은 순서로 받았고 그 안에 `accept`에 없는 거절(404를 뺀 4xx)이 있는 요청 `[{ "step", "responses": "409,201", "refused": 1, "sent": 2, "versions": ["BASE", "A", "B", "MERGED"], "answer": "…" }]`(v1.14). `refused`와 `sent`는 한 버전에서 보낸 횟수와 그중 거절된 횟수, `answer`는 합친 결과에서 앱이 처음 거절하며 돌려준 본문 앞부분(비밀 값은 가렸고, 비어 있으면 없다). 합쳐서 생긴 일이 아니므로 판정에는 쓰지 않는다. 버전마다 답이 달랐거나 401이면 이 항목은 없고 거절한 버전이 `ENVIRONMENT_ERROR`다. `succeeds` 규칙이 보는 요청은 들어가지 않는다. 있을 때만 있다.
- `record.followOnRefusals` — `accept`에 적은 거절 등으로 만들어지지 않은 대상을 가리켜 뒤따라 거절된 요청 `[{ "step", "cause", "versions": { "A": "400" } }]`(v1.13). 앞 응답의 값이 없어 보내지 못했으면 `NOT_SENT`. 있을 때만 있고, 판정에는 쓰지 않는다.
- `error` — `failed`일 때만: `{ "code": "RUNNER_EXIT" | "RUNNER_TIMEOUT" | "NO_RECORD" | "SERVER_STOPPED" | "SERVER_RESTARTED" | "LAUNCH_FAILED" | "RUN_CANCELLED", "message": "…" }`.
- `record` — 비교 화면용 원문. 버전별 실행 상태는 `record.executions.<버전>`(`status`, `buildMs`, `runMs`, `teamTests`, `deliveryCount`, `features`), 규칙별 기대·실제는 `record.checks.<버전>`, Git 병합 결과는 `record.merge`, 격리 환경은 `record.environment`. 필드 설명은 runner/README.md의 "기록" 절. 실행 전이면 `null`.
- `logPath` — 저장 폴더 기준 상대 경로. 내용은 `GET /api/runs/{runId}/log`.

`runId`는 서버가 접수 순간 정한 ID이고, `runnerRunId`는 실행기가 실제로 남긴 기록 폴더 이름이다. 화면은 `runId`만 쓰면 된다.

## 재실행

`POST /api/runs/{runId}/replay` (본문 없음). 원본 실행의 입력 파일 바이트와 커밋 ID를 그대로 쓰는 새 실행을 만든다(`kind: "replay"`, `parentRunId`=원본). 원본의 기록 파일은 읽기만 하고 고치지 않는다.

## 수정본 재검증 결과 읽기

`kind: "fixed-recheck"`의 `outcome`은 여전히 MERGED 기준이라 `VIOLATION`일 수 있다. 수정 여부는 `violations[].resolvedInFixed`(true면 FIXED에서 해결)와 `record.verdict.fixedOnlyViolations`(FIXED에서 새로 생긴 위반)로 판단한다. 실제 notice-lab 확인 결과: 위반 8건 모두 `resolvedInFixed: true`.

## 확인된 실제 응답

server/evidence/2026-12-18-server-e2e-docker.log — 실제 실행기·Docker로 실행→재실행→수정본 재검증→거절을 돌린 출력.

---

# AI 작업 (v1.2)

서버는 모델을 부르지 않는다. 화면에서 분석을 요청하면 `requested`로 기다리고, 개발자가 Claude Code에서 `/mergeguard:check <분석 ID>`를 실행하면 Claude가 이어받는다. Claude Code는 서버의 MCP 주소(`/mcp`)로 같은 기록에 쓴다.

**누가 만든 값인지 구분하는 규칙**

| 필드 | 만든 쪽 |
|---|---|
| `ai.*`, 제안의 `title`·`reason`·`input`·`explanation`·`fix.summary` | AI |
| `git.*`, `check.*`, 근거의 `verified`·`found`, `fix.diff`·`fix.commit` | 서버가 저장소·실행 기록에서 직접 확인한 값 |
| `decision.*` | 사람 |
| 실행의 `outcome`, `violations` | 실행기와 판정 모듈. AI 값은 판정에 들어가지 않는다 |

| 메서드 | 경로 | 용도 | 성공 |
|---|---|---|---|
| POST | `/api/analyses` | 분석 요청. 본문 `{projectId, a, b}` | 202 `Analysis` |
| GET | `/api/analyses?limit=50` | 목록, 최신 순. 원소는 `Analysis`와 같은 모양 | 200 `Analysis[]` |
| GET | `/api/analyses/{id}` | 상세 | 200 `Analysis` |
| POST | `/api/analyses/{id}/proposals/{pid}/decision` | 사람의 결정. 본문 `{"decision":"adopted"\|"rejected","note":"…","by":"김수빈"}` | 200 `Analysis` |
| POST | `/api/analyses/{id}/proposals/{pid}/run` | 입력 제안을 실행하거나, 채택된 수정안을 재검증 | 202 `RunDetail` |
| GET | `/api/analyses/{id}/report` | AI 작업 기록을 Markdown으로(보고서 근거용) | 200 `text/markdown` |
| GET | `/api/runs/{runId}/ai` | 이 실행과 연결된 분석(재실행·재검증은 부모를 따라간다). AI 없이 시작한 실행은 본문 없는 **204**(오류 아님). 없는 runId는 404 `RUN_NOT_FOUND` | 200 `Analysis` 또는 204 |

`RunSummary`·`RunDetail`에 `analysisId`, `proposalId`가 붙는다(없으면 `null`). `POST /api/runs`도 선택 필드 `analysisId`, `proposalId`를 받는다. 화면에서 제안 입력을 고쳐 실행할 때 쓴다. 보낸 입력이 제안과 같으면 `adopted`, 다르면 `modified`로 서버가 기록한다.

## Analysis

```json
{
  "id": "A20261218-081502-3fa1",
  "status": "done",
  "error": null,
  "projectId": "notice-lab", "domain": "notice",
  "refs": { "a": "feature/department", "b": "feature/keyword" },
  "versions": { "BASE": "7e53e90…", "A": "b478457…", "B": "726f671…" },
  "requestedBy": "web",
  "engine": { "tool": "claude-code", "model": "claude-opus-5-5" },
  "createdAt": "…", "startedAt": "…", "finishedAt": "…", "durationMs": 48211,
  "git": {
    "merge": "clean",
    "conflictFiles": [],
    "changes": [ { "side": "A", "branch": "feature/department", "files": [ { "path": "src/…/DepartmentChannel.java", "added": 30, "removed": 0 } ] } ],
    "sharedFiles": []
  },
  "ai": {
    "summary": "두 기능이 같은 발송 목록에 각자 기록합니다…",
    "changes": [ { "side": "A", "summary": "…",
      "reads":  [ { "state": "학과 구독자 목록", "evidence": [ { "kind": "code", "version": "A", "path": "src/…", "line": 27, "quote": "…", "verified": true, "found": "27행" } ] } ],
      "writes": [ { "state": "발송 기록", "evidence": [] } ] } ],
    "interactions": [ { "id": "I1", "state": "발송 기록", "title": "두 경로에 모두 속한 학생", "reason": "…", "evidence": [] } ]
  },
  "proposals": [ "Proposal…" ],
  "counts": { "total": 5, "invalid": 1, "pending": 2, "adopted": 1, "modified": 1, "rejected": 0 }
}
```

| `status` | 뜻 | 화면 |
|---|---|---|
| `requested` | 접수됨. Claude Code가 아직 시작하지 않음 | "Claude Code에서 `/mergeguard:check <id>` 실행" 안내 |
| `in_progress` | Claude Code가 읽는 중 | 분석 중 |
| `done` | AI 요약이 들어옴. 제안은 그 뒤에도 더 붙을 수 있다 | 결과 |
| `failed` | Claude Code가 실패를 알림. `error: {code, message}` | 실패 이유 |

`engine`, `startedAt`은 시작 전, `ai`, `finishedAt`, `durationMs`는 `done` 전에 `null`. `git.merge`는 `clean` 또는 `conflict`. 서버가 원본 저장소를 건드리지 않고 계산한다.

## Proposal

```json
{
  "id": "P1", "type": "input",
  "title": "양쪽 구독이 한 명만 겹침", "reason": "…", "interactionId": "I1",
  "engine": { "tool": "claude-code", "model": null }, "createdAt": "…",
  "check": { "status": "valid", "reasons": [] },
  "decision": { "status": "pending", "by": null, "via": null, "note": null, "at": null },
  "revises": null, "supersededBy": null,
  "runIds": ["R20261218-…"],
  "input": { "caseId": "case-1", "…": "…" },
  "explanation": null,
  "fix": null
}
```

- `type` — `input`(교차 입력), `explanation`(원인 설명), `fix`(수정안). 해당하는 필드 하나만 값이 있고 나머지는 `null`.
- `check` — 서버의 기계 검사. 입력은 기존 스키마·파서·중복 검사, 원인 설명은 실제 위반인지와 근거 일치, 수정안은 적용 가능 여부. `invalid`이면 실행할 수 없고 `reasons`에 이유가 있다. 원인 설명의 `valid`는 근거가 기록과 일치한다는 뜻이지 원인이 맞다는 증명이 아니다.
- `decision.status` — `pending`, `adopted`, `modified`(사람의 요청으로 고친 제안 또는 고친 입력이 대신 쓰임), `rejected`. `via`는 `web`, `terminal`, `run`(실행 내용으로 정해짐).
- 입력 제안은 검토 전에도 실행할 수 있다(이미 있는 브랜치와 승인된 규칙만 쓰므로). 수정안은 **사람이 채택해야** 재검증할 수 있다. 채택 전 실행은 409 `REVIEW_REQUIRED`.

`explanation`:

```json
{ "runId": "R…", "rule": "NOTICE_DUPLICATE", "subjectId": "S23", "cause": "…",
  "evidence": [
    { "kind": "code", "version": "A", "path": "src/…", "line": 12, "quote": "…", "verified": true, "found": "12행" },
    { "kind": "observation", "version": "MERGED", "match": { "studentId": "S23" }, "count": 2, "verified": true, "found": "2건" } ] }
```

`fix`:

```json
{ "runId": "R…", "summary": "…", "files": ["src/…/NoticeService.java"], "diff": "diff --git …",
  "branch": "mergeguard/fix-3fa1-p4", "commit": "…40자", "branchCreated": false }
```

채택 전에는 브랜치가 없다. 채택하면 서버가 등록 저장소에 새 브랜치 하나만 만든다(체크아웃, 기존 브랜치 변경, 푸시는 하지 않는다). 재검증 실행은 `kind: "fixed-recheck"`이고 결과는 `violations[].resolvedInFixed`에서 읽는다.

## 바꾸는 요청의 공통 조건

POST, PUT, PATCH, DELETE는 `/api`와 `/mcp` 어디서나 아래를 지켜야 한다. 다른 사이트의 페이지가 폼이나 스크립트로 이 PC의 서버에 실행이나 결정을 시키지 못하게 하려는 것이다.

- 본문이 있으면 `Content-Type: application/json`. 아니면 415 `JSON_REQUIRED`. 본문이 없는 요청(재실행, 새로 고침)은 Content-Type 없이 보낸다.
- `Origin`이 있으면 이 서버의 주소이거나 `cors-origins`에 있어야 한다. 아니면 403 `FORBIDDEN_ORIGIN`. 터미널과 플러그인처럼 `Origin`이 없는 요청은 그대로 받는다.

### 승인과 거절은 사람에게서만

규칙 승인(`/api/projects/{id}/rules/{ruleId}/decision`), 연결 파일 초안 승인(`/api/projects/{id}/adapter/decision`), AI 제안 결정(`/api/analyses/{id}/proposals/{pid}/decision`)은 아래 둘 중 하나여야 한다. 아니면 403 `APPROVAL_NOT_FROM_PERSON`.

- 이 서버의 화면에서 보낸 요청(같은 출처의 `Origin`).
- `X-MergeGuard-Approval` 헤더에 승인용 값을 담은 요청. 서버는 켤 때마다 새 값을 만들어 작업 폴더의 `data/approval-token`(데이터 폴더 아래, POSIX에서는 소유자만 읽는 0600)에 둔다. 사람이 연 터미널의 `mergeguard approve`, `approve-rule`(콘솔이 있어야 함)과 GitHub Action의 규칙 적용 단계가 이 파일을 읽어 보낸다. MCP 도구는 이 값을 보내지 않고, 어떤 응답에도 이 값을 싣지 않는다.

한계: 이 파일은 사용자 권한으로 읽을 수 있다. 사용자의 파일을 읽을 수 있는 이 PC의 프로그램(셸을 쓰는 AI 도구 포함)은 이 값을 읽어 승인할 수 있다. 그래서 이것은 AI 도구가 실수로나 지름길로 승인을 건너뛰지 못하게 하는 턱이지, 이 PC의 다른 프로그램을 막는 격리가 아니다.

## 새 오류

| HTTP | error | 경우 |
|---|---|---|
| 404 | `ANALYSIS_NOT_FOUND`, `PROPOSAL_NOT_FOUND`, `RULE_NOT_FOUND` | 없음 |
| 409 | `REVIEW_REQUIRED` | 채택하지 않은 AI 수정안을 실행하려 함 |
| 409 | `ALREADY_DECIDED` | 이미 결정한 제안·규칙 |
| 409 | `PROPOSAL_INVALID` | 기계 검사를 통과하지 못한 제안 |
| 409 | `BRANCH_MOVED` | 분석 뒤 A 또는 B 브랜치가 바뀜. 새로 분석해야 한다 |
| 409 | `NO_APPROVED_RULES` | 직접 등록한 프로젝트에 승인된 규칙이 없음 |
| 400 | `NO_UNIQUE_MERGE_BASE` | 두 브랜치의 공통 조상이 하나가 아님 |
| 404 | `UNKNOWN_PROJECT` | `GET /api/projects/{id}` 계열에서 없는 프로젝트(요청 본문의 projectId가 틀리면 기존처럼 400) |

Claude Code(`/mcp`)에만 나가는 오류 코드: `INVALID_ANALYSIS`, `NOT_IN_PROGRESS`, `ALREADY_DONE`, `TOO_MANY_PROPOSALS`, `TEXT_CONFLICT`, `INVALID_FIX`, `INVALID_RULE`, `RULE_EXISTS`, `RULES_FIXED`, `TOO_MANY_RULES`, `FILE_NOT_FOUND`, `UNKNOWN_TOOL`.

---

# 프로젝트 등록과 규칙 (v1.2)

저장소 경로는 계속 HTTP로 받지 않는다. 등록은 이 PC의 터미널에서 `server/bin/mergeguard register`로 한다(docs/QUICKSTART.md). 직접 등록한 프로젝트의 `domain`은 `custom`이다.

| 메서드 | 경로 | 용도 | 성공 |
|---|---|---|---|
| GET | `/api/projects/{id}` | 프로젝트 하나 + `inputSchema`, `exampleInput`, `steps`(읽을 수 있는 문장), `checks` | 200 |
| GET | `/api/projects/{id}/rules` | 규칙 초안과 승인 상태 | 200 `RuleSet` |
| POST | `/api/projects/{id}/rules/{ruleId}/decision` | 사람의 승인·거절. 본문은 제안 결정과 같다. 화면이나 사람이 연 터미널만("승인과 거절은 사람에게서만") | 200 `RuleSet` |

`checks` — `[{ "name": "adapter", "ok": true, "message": "…" }]`. 등록 상태 점검 결과와 고치는 방법.

`RuleSet`:

```json
{ "projectId": "shop-lab", "editable": true, "ruleVersion": "custom:shop-lab@6c6fe4294645",
  "rules": [ { "id": "PAY_NOT_NEGATIVE", "requirement": "결제 금액은 0원보다 작으면 안 된다",
    "readable": "orders의 각 행에서 payable은 0 이상이어야 한다",
    "rule": { "type": "each", "…": "…" }, "draftedBy": { "tool": "claude-code", "model": null }, "createdAt": "…",
    "decision": { "status": "pending", "by": null, "via": null, "note": null, "at": null } } ] }
```

`rule.type`은 `each`, `unique`, `group`, `perInput`, `noOverlap`, `compare`, `succeeds`, `refusalExpected`다. 표를 보는 여섯 종류는 선택으로 `where: [{ "field", "op", "value" }]`(5개까지)를 받아 조건이 모두 맞는 행만 본다. `value`는 숫자, 문자열, `true`/`false`, `"$입력이름"`, `null`(`==`, `!=`만), `{"field": "같은 행의 다른 필드"}`다. 조건의 필드가 행에 없으면 그 버전은 `OBSERVATION_INVALID`다. `compare`는 `table`, 선택 `by`, `aggregate`(`count`, `sum`, `max`, `min`), `field`(count가 아닐 때), `op`, `other: { "table", "by", "aggregate", "field", "where" }`(또는 그 자리에 `right`: 숫자나 `"$입력이름"`), 선택 `plus`(`other`와 같은 모양, 왼쪽에 더한다)를 받아 두 표를 같은 대상끼리 견준다. 한쪽 표에 없는 대상의 값은 0이고, `by`를 모두 빼면 표 전체를 견준다. `succeeds`는 `table` 대신 `step`(연결 파일 `steps`의 `name`)을 받는다. 규칙과 관계없이, 브랜치에서 성공한 요청이 합친 결과에서 성공하지 못했으면 `record.failedAfterMerge`에 `[{ "step", "before": {"B": "200"}, "merged": "403", "rules": [그 요청을 보는 succeeds 규칙 id] }]`가 있다. 알림이고 이 필드가 판정(`outcome`)을 정하지는 않는다. 없으면 필드가 없다. 네 버전을 끝까지 관측했고 404나 5xx가 아니며 `succeeds` 규칙이 보지 않는 거절이면 `confirm`(이유인 `title`만 더하면 되는 `refusalExpected` 규칙)이 함께 있다. 같은 상황을 확인한 승인된 규칙이 있으면 `confirm` 대신 `expectedBy: [{ "id", "title", "changed": [확인한 뒤 코드가 바뀐 브랜치] }]`가 있다(`changed`는 없으면 빠진다).

`refusalExpected`는 `step`과 `seen: { "case", "setup", "a", "b", "responses": {"BASE", "A", "B", "MERGED"}, "commits": {"A", "B"} }`를 받는다. `commits`는 `changed`를 정하는 데만 쓰고, 같은 상황인지는 나머지로 본다. 위반을 찾는 데 쓰지 않으므로 승인된 규칙이 이것뿐이면 `NO_APPROVED_RULES`다.

`reasons`의 `MERGED:REFUSED_AFTER_MERGE(요청 "확정" 응답 409)`(고친 브랜치면 `FIXED:`)는 A나 B에서 성공한 요청을 합친 결과가 404를 뺀 4xx로 거절했고, 그 코드가 `accept`에 없고, `succeeds` 규칙이 보지 않고, 확인한 기록도 없다는 뜻이다. 남은 요청과 관측은 끝까지 했으므로 그 버전의 `executions` 상태는 `OK`다. 이미 찾은 위반이 있으면 `outcome`은 `VIOLATION`이고 이 이유는 없다. 거절 때문에 끝까지 관측하지 못했으면 괄호 없이 `MERGED:REFUSED_AFTER_MERGE`이고 `executions`의 상태도 `REFUSED_AFTER_MERGE`다. 이때는 `confirm`이 없다.

사람이 `adopted`로 정한 규칙만 판정에 쓴다. 공지·예약은 규칙이 판정 모듈에 고정되어 있어 `editable: false`이고 `rules`는 빈 목록이다.

`custom` 실행의 입력은 `{ "caseId": "…", "domain": "custom", "values": { … } }`이고 `values`는 프로젝트의 `inputSchema`로 검사한다. `record.checks.<버전>`은 `{ "passed", "features", "tables": {"orders": 3}, "violations": ["…"], "responses": {…} }`, `record.executions.<버전>`에는 단계 이름별 응답 `responses`(`"200"`, `"SKIPPED"`)와 표별 행 수 `rowCounts`가 있다. 실행 기록의 `ruleVersion`은 `custom@<승인 규칙 해시 12자>`이고 `RuleSet.ruleVersion`은 `custom:<프로젝트>@<같은 해시>`다. 승인된 규칙이 없으면 `RuleSet.ruleVersion`은 `null`. 승인한 규칙 사본은 실행 기록에 함께 저장되고 재실행도 그 사본을 쓴다.

# MCP (`/mcp`)

Claude Code 플러그인이 쓰는 주소(Streamable HTTP, 상태 없음, 도구 13개, `src/main/resources/mcp-tools.json`). 화면은 쓰지 않는다. 제안의 채택·기각과 규칙 승인 도구는 없다. `Origin`이 허용 목록에 없으면 403이다.

# 화면 안내용 (v1.3)

## GET /api/system

화면의 "프로젝트 추가" 안내가 이 PC에서 그대로 붙여 넣을 명령을 만들 때 쓴다. 서버는 127.0.0.1에서만 열린다.

```json
{"api": "1.3", "cli": "/…/MergeGuard/server/bin/mergeguard", "plugin": "/…/MergeGuard/plugin"}
```

`isolation`(`docker` 또는 `process`)도 함께 준다. `process`이면 각 버전을 컨테이너가 아니라 이 PC의 프로세스로 띄우고 있다는 뜻이고, 화면이 모든 화면 위에 격리가 약하다는 안내를 보여 준다. 설치본의 `mergeguard start`는 Docker가 꺼져 있으면 멈추지 않고 `process`로 켠다.

`pid`는 이 서버의 프로세스 번호다(v1.12). `mergeguard stop`이 끄려는 프로세스가 이 서버인지 확인할 때 쓴다.

`git`(참/거짓)도 준다. 거짓이면 이 서버는 Git 없이 켜졌다는 뜻이고, 화면이 모든 화면 위에 "Git이 필요합니다"를 보여 준다. 그때 저장소를 읽는 요청(`POST /api/projects/import`, `POST /api/runs`, `POST /api/analyses`, `POST /api/projects/{id}/trial`, `POST /api/projects/{id}/setup`, `POST /api/projects/{id}/refresh`)은 409 `GIT_MISSING`으로 거절하고, 프로젝트의 `branches`는 비어 있으며, 예제는 준비하지 않는다. Git이 있는지는 서버를 켤 때 한 번 정하므로, Git을 설치한 뒤에는 다시 켠다. 설치본의 `mergeguard start`는 Git을 찾지 못하면 멈추지 않고 이 상태로 켠다(그 밖의 명령은 Git이 없으면 켜지 않는다).

## GET /api/system/docker (v1.12)

`{"needed": true, "available": false}`. `needed`는 이 서버가 점검에 Docker를 쓰는지, `available`은 지금 Docker에 닿는지다(쓰지 않으면 `null`이고 Docker를 불러 보지 않는다). 서버를 켠 뒤에도 바뀌므로 점검을 시작할 수 있는 화면이 15초마다, 그리고 다른 창에서 돌아올 때 다시 묻는다. 3초 안에 다시 물으면 앞의 답을 준다.

## POST /api/system/stop (v1.12)

→ `202`. 서버를 끈다. 돌던 점검은 멈추고 치운다. 작업 폴더의 승인용 값(`X-MergeGuard-Approval`)을 보낸 터미널 명령만 받는다(그 밖에는 화면이라도 403 `APPROVAL_NOT_FROM_PERSON`). 윈도우의 `mergeguard stop`이 쓴다.

## 프로젝트 점검 항목 `features`

연결 파일이 기능을 소스 파일로 구분할 때(`features[].whenFile`) 나온다. 적힌 파일이 저장소의 어느 로컬 브랜치 기록에도 없으면 `ok: false`와 함께 해당 기능과 경로를 알려 준다.


# 저장소 받기 (v1.4)

화면에서 주소를 받는 유일한 곳이다. 그 밖의 요청은 지금처럼 프로젝트 ID와 브랜치 이름만 받는다.

## POST /api/projects/import

본문 `{"url": "https://github.com/소유자/저장소"}` (`Content-Type: application/json` 필수).

- 받는 곳은 github.com의 저장소뿐이다. 주소에서 소유자와 저장소 이름만 뽑아 `https://github.com/소유자/저장소`로 고쳐 받는다. `https://`가 없거나 `http://`, `www.`가 붙은 것, 끝의 `.git`과 `/`, 저장소 뒤의 경로(`/tree/main`, `/pull/12`)와 `?`, `#` 뒤, `git@github.com:소유자/저장소.git`, `ssh://git@github.com/소유자/저장소.git`, `소유자/저장소`를 받는다. 그렇게 읽을 수 없으면 400 `IMPORT_URL`.
- 서버의 `data/repos/<id>`로 받고(`git clone`, 훅과 하위 모듈 끔, 로그인 창 끔), 원격의 모든 브랜치를 같은 이름의 로컬 브랜치로 만든다. id는 저장소 이름에서 만들고, 겹치면 소유자를 붙인다. 같은 저장소를 다시 보내면 새로 받아 맞춘다.
- 받지 못하면 502. GitHub가 저장소를 보여 주지 않았으면(주소가 틀렸거나 비공개인데 로그인이 없거나 권한이 없음) `IMPORT_AUTH`이고, 문장은 로그인했는지에 따라 다르다. 그 밖(연결 실패 등)은 `IMPORT`. 10분이 넘으면 504, 받아 둔 폴더에 직접 고친 파일이 있으면 409.
- 요청에 `Origin`이 있으면 이 서버의 주소이거나 `cors-origins`에 있어야 한다. 아니면 403 `FORBIDDEN_ORIGIN`.

응답 200:

```json
{"id": "order-service", "created": true, "repoDir": "/…/server/data/repos/order-service",
 "adapter": "skeleton", "endpoints": 5, "adapterFile": "/…/server/projects/order-service/adapter.json",
 "unsupported": []}
```

`adapter`: `repo`(저장소의 `mergeguard/adapter.json`을 씀), `repo-invalid`(있지만 형식 오류), `skeleton`(소스에서 주소를 찾아 뼈대를 만듦. 아직 고치지 않은 뼈대도 이 값), `kept`(전에 고쳐 둔 파일을 그대로 둠), `none`(JSON API 주소를 찾지 못해 만들지 못함).

`unsupported`(2026-12-22 추가): 지금 점검할 수 없는 저장소로 보이면 그 이유 문장들, 아니면 빈 목록. 저장소 최상위에 `gradlew`도 `pom.xml`도 없을 때, 최상위에서 세 단계 안의 빌드 파일에 Spring Boot가 없을 때, 화면(HTML)을 그리는 주소만 찾았을 때 채운다. 파일을 읽기만 하고 판단하며, 이유가 있어도 등록은 된다. 화면은 이유를 보여 주고 사람이 열지 지울지 고른다.

## DELETE /api/projects/{id} (2026-12-22 추가)

받아 온 프로젝트를 이 PC에서 지운다: `data/repos/<id>`와 `projects/<id>`(연결 파일, 규칙). GitHub의 저장소와 지난 점검 기록은 건드리지 않는다. 응답 `{"id", "removed": true}`. 화면에서 받아 온 프로젝트가 아니면(직접 등록, 예제) 400 `IMPORT`. 승인과 같은 규칙으로, 이 서버의 화면에서 온 요청이나 승인 값이 있는 요청만 받는다(아니면 403).

## POST /api/projects/{id}/refresh

받아 온 프로젝트를 GitHub의 지금 상태로 맞춘다. 응답 `{"id", "branches"}`. 받아 온 프로젝트가 아니면 400 `IMPORT`.

## Project에 더한 필드

- `example` (boolean): 써 보기용 예제. 설정(application.yml)에 적은 저장소와 `register --example`로 등록한 것.
- `origin` (string|null): 받아 온 주소.
- `GET /api/projects/{id}`는 받아 온 프로젝트에 한해 `repoDir`, `adapterFile`(이 PC의 경로)을 더한다. 그 밖의 프로젝트는 지금처럼 경로를 내보내지 않는다.
- 점검 항목 `adapter`: 뼈대를 고치지 않았으면 `ok: false`이고 채울 파일의 경로를 알려 준다.


# AI 초안과 승인 (v1.5)

- `GET /api/projects/{id}`에 `adapterState`(`source`: `none`, `skeleton`, `ai-draft`, `ai-rejected`, `ai-approved`, `human`, 그리고 AI 초안이면 `draftedBy`, `at`, `note`), `observe`, `features`가 생겼다.
- `POST /api/projects/{id}/adapter/decision` 본문 `{"decision": "adopted" | "rejected" | "pending"}`: 사람이 AI 초안을 승인, 거절, 승인 취소한다. 응답은 프로젝트 상세. AI 초안이 없으면 409 `NO_ADAPTER_DRAFT`. 화면에서만 받는다(위 "승인과 거절은 사람에게서만").
- `POST /api/runs`: 연결 파일이 뼈대 그대로이거나 승인 전 AI 초안이면 409 `ADAPTER_NOT_READY`.
- MCP 도구 `propose_adapter {projectId, adapter, model?, note?}`: 연결 파일 초안을 낸다. 형식 오류는 `INVALID_ADAPTER`, 사람이 쓰거나 승인한 파일이 있으면 `ADAPTER_EXISTS`. MCP에는 승인 도구가 없다.
- MCP 도구 `draft_rules`의 규칙 항목에 `inferred`, `basis`: 사람의 요구사항이 아니라 AI가 코드를 읽고 제안한 후보임을 적는다. 규칙의 `draftedBy`에 그대로 남는다.


# AI 없이 시험 입력 만들기 (v1.6)

- `POST /api/analyses`의 본문에 `"engine": "builtin"`을 넣으면 Claude Code를 기다리지 않고 서버가 바로 시험 입력을 만들어 `status: "done"`인 분석을 돌려준다. 선택 필드 `k`(만들 수, 기본 5, 1~20), `seed`(빼면 두 브랜치의 커밋에서 정해 같은 커밋이면 같은 결과).
- 분석과 각 제안의 `engine`은 `{"tool": "mergeguard", "model": "targeted-v2"}`이다(2026-12-30 전에 만든 분석은 `targeted-v1`). AI가 만든 것이 아니다. `ai.summary`에 무엇을 보고 만들었는지 적고 `ai.changes`, `ai.interactions`는 빈 배열이다.
- 제안은 `type: "input"`이고 `reason`에 만든 방법이 한 줄로 들어간다. 실행(`POST /api/analyses/{id}/proposals/{pid}/run`)과 판정은 다른 제안과 같다.
- 직접 등록 프로젝트는 연결 파일의 `inputSchema`와 `exampleInput`에서 출발한다. 연결 파일이 준비되지 않았으면 409 `ADAPTER_NOT_READY`.
- `targeted-v2`는 직접 등록 프로젝트에서 이 프로젝트의 지난 점검(최근 200건 가운데 판정이 통과나 위반인 것)을 본다. 이미 점검한 입력은 다시 내지 않고, 보낸 요청이 모든 버전에서 거절된 점검에서만 본 정수끼리의 크기 순서는 만들지 않는다. 그래서 같은 커밋과 같은 `seed`여도 그 사이에 점검을 했으면 결과가 달라진다. 뺀 것이 있으면 `ai.summary`에 적고, 만들 수 있는 것이 `k`보다 적으면 그만큼만 돌려준다.

# AI 연결과 GitHub 로그인 (v1.7)

둘 다 선택이다. 이 절의 바꾸는 요청(PUT, POST, DELETE)과 `engine: "connected"` 분석은 이 서버의 화면에서 온 것만 받는다. Origin이 없거나 다르면 `403 FORBIDDEN_ORIGIN`이다(스크립트와 다른 프로그램도 거절). 키와 토큰은 어떤 응답에도 넣지 않는다.

모든 요청은 Host가 이 PC의 이름(`localhost`, `127.0.0.1`, `[::1]`)이거나 설정 `cors-origins`에 적은 주소의 호스트여야 한다. 아니면 `403 FORBIDDEN_HOST`다. 바깥 도메인 이름을 이 PC 주소로 돌려 같은 출처인 척하는 공격을 막는다.

## AI 연결

| 요청 | 설명 |
|---|---|
| `GET /api/ai` | `{connected, provider, title, model, baseUrl, keySet, providers[]}`. `providers[]`는 고를 수 있는 서비스(`id, title, baseUrl, defaultModel, keyRequired, keyPage`) |
| `PUT /api/ai` | `{provider, model?, baseUrl?, apiKey?}`. `provider`는 `openrouter`, `anthropic`, `openai`, `gemini`, `local`, `compatible`. 키를 비우면 같은 서비스의 같은 주소에 저장된 키를 그대로 쓴다. 서비스나 주소가 바뀌면 저장된 키는 버린다. 주소는 `local`(이 PC 안의 주소만), `compatible`(https, 이 PC 안의 주소는 http 가능)만 받는다. `local`이 아닌 서비스로 바꾸면 이 서버가 직접 켠 Ollama를 끈다 |
| `DELETE /api/ai` | 연결을 끊고 키 파일을 지운다. 이 서버가 직접 켠 Ollama도 끈다(받거나 켜는 중이면 그대로 둔다). 사용자가 따로 켠 Ollama는 건드리지 않는다 |
| `POST /api/ai/test` | 연결한 서비스에 짧은 글 하나를 보내 본다. `{ok, provider, model}` |
| `GET /api/ai/local` | 이 PC의 무료 모델(Ollama) 상태. `{state, model, server, runtime, status?, completed?, total?, error?}`. `state`는 `not_running`(Ollama가 꺼져 있음), `no_model`, `installing`(모델 실행기 받는 중), `starting`(실행기 켜는 중), `pulling`(모델 받는 중), `ready`. `runtime`은 `{installed, canInstall, bytes, missing?}`: `canInstall`이 true면 Ollama가 없어도 아래 요청 한 번으로 실행기까지 받아 켠다(설치본, 윈도우와 맥, zstd가 있는 리눅스). `bytes`는 그때 받을 실행기 크기. 받을 파일은 있는데 풀 도구가 없어서 `canInstall`이 false면 `missing`에 그 도구 이름(지금은 `zstd`뿐)이 온다. 설치하면 서버를 다시 켜지 않아도 다음 요청부터 `canInstall`이 true다 |
| `POST /api/ai/local/setup` | 모델을 받고(이미 있으면 바로) `local`로 연결한다. 받는 일은 뒤에서 하고 진행은 `GET /api/ai/local`로 본다. Ollama가 꺼져 있으면, 설치본(윈도우와 맥, zstd가 있는 리눅스)에서는 판과 sha256을 정해 둔 Ollama 릴리스 파일을 데이터 폴더의 `ollama/`로 받아 풀고 이 PC 안의 주소로만 듣게 켠 뒤 이어 간다(해시가 다르면 풀지 않는다, 공간이 모자라면 `409 LOCAL_MODEL_NO_SPACE`, 받다가 끊기면 한 번 누름 안에서 세 번까지 이어 받고 그래도 안 되면 받은 데까지 남겨 두어 다음 요청에서 잇는다). 직접 켠 실행기는 서버를 끌 때 함께 끄고, `local`로 연결돼 있으면 다음에 켤 때 다시 켠다. 그 밖의 PC에서는 `409 LOCAL_MODEL_NOT_RUNNING`. 다른 AI가 연결돼 있으면 `409 AI_ALREADY_CONNECTED`로 묻고, 본문 `{"replace": true}`를 보내면 있던 연결과 저장된 키를 지우고 바꾼다. 받는 동안 연결이 달라졌으면 받기가 끝나도 덮어쓰지 않고 `GET /api/ai/local`의 `error`에 그 사실을 적는다(다시 요청하면 위와 같이 묻는다). `local`로 연결한 모델이 5xx를 돌려주면 한 번 더 묻는다(바깥 서비스는 다시 묻지 않는다). 설치본에서 이 동작을 끄려면 `--mergeguard.local-runtime=off`나 환경 변수 `MERGEGUARD_LOCAL_RUNTIME=off`로 켠다(그러면 Ollama가 꺼져 있을 때 `409 LOCAL_MODEL_NOT_RUNNING`) |
| `GET /api/ai/claude-code` | 이 PC에 Claude Code가 있는지. `{installed, version?, os, install, start, check}`. `claude --version`만 불러 보고 로그인 정보는 읽지 않는다. `install`은 설치 명령, `start`는 플러그인을 넣어 여는 명령, `check`는 그 안에서 칠 명령. 서버는 Claude Code의 로그인으로 AI를 부르지 않는다 |
| `POST /api/ai/openrouter/login` | OpenRouter 로그인(OAuth PKCE)을 시작한다. `{url}`로 브라우저를 옮긴다 |
| `GET /api/ai/openrouter/callback` | OpenRouter가 돌려보내는 주소. 코드를 키로 바꿔 저장하고 `/#/settings?ai=connected` 또는 `ai=failed`로 보낸다 |

키는 데이터 폴더의 `ai.json`(권한 rw-------)에만 둔다.

## 연결한 AI로 시험 입력 만들기

`POST /api/analyses`에 `"engine": "connected"`(선택 `k` 1~20, 기본 5)를 넣으면 분석을 `in_progress`로 만들어 바로 돌려주고, 뒤에서 연결한 AI를 부른다. 보내는 것은 입력 형식, 예시 입력, 승인한 규칙, 두 브랜치의 변경(diff)이다. 비밀로 보이는 값은 가린다(아래 "비밀 값 가리기"). 변경이 30만 자를 넘으면 잘라 보내지 않고 실패(`DIFF_TOO_LARGE`)로 남긴다. 답이 오면 입력마다 형식 검사를 해 제안으로 붙이고 `done`이 된다(`engine.tool`은 서비스 id, `engine.model`은 모델 이름. `ai.changes`, `ai.interactions`는 빈 배열). 틀린 입력은 `check.status: invalid`로 남고 실행되지 않는다. AI가 실패하면 분석은 `failed`, `error.code`는 `AI_FAILED`다.

새 오류: `409 AI_NOT_CONNECTED`(연결 없음), `502 AI_FAILED`(연결 시험 실패).

제안을 실행한 기록의 `source`는 `<제안을 만든 도구>:<분석 id>/<제안 id>`다(`claude-code`, `mergeguard`, 또는 서비스 id).

### 비밀 값 가리기

연결한 AI에 보내는 글(시험 입력 만들기, 자동 준비)과 `/mcp` 도구가 돌려주는 코드, 변경, 관측 기록, 실행 실패 이유에서 비밀번호, 토큰, 키로 보이는 값을 `[MASKED-번호]`로 바꾼다(`Masker.java`). 이름(`password`, `secret`, `token`, `api-key` 등)에 붙은 값과 널리 쓰이는 키의 모양을 본다. 모든 비밀 값을 찾지는 못한다.

- 같은 값은 같은 번호다. 번호는 AI에 한 번 맡길 때마다, `/mcp`에서는 프로젝트마다 서버를 켤 때 새로 매긴다. 다른 프로젝트의 표시는 되돌리지 않는다. 원래 값과 번호의 짝은 메모리에만 둔다.
- AI가 표시를 적으면 그 값이 있어야 동작하는 자리에서만 되돌린다: 연결 파일의 `body`, `headers`, `env`, `path`, `exampleInput` 등, 시험 입력의 값, 수정안의 `files`. 제목, 이유, 메모, 규칙에는 표시가 남는다. 인용(`quote`, `match`)은 확인할 때만 되돌리고 표시로 저장한다.
- 연결 파일과 시험 입력에는 소스 코드(또는 예시 입력)에 있던 값만 되돌린다. 설정 파일이나 로그에만 있던 값은 넣지 않고 돌려보낸다. 연결 파일은 내보내면 저장소에 실리므로, 거기 없던 비밀 값이 새로 적히지 않게 하기 위해서다.
- 되돌린 값은 다시 AI로 가는 글(고쳐 달라는 요청, 도구의 답과 오류)에서 짧은 값도 다시 가린다. 서버를 다시 켜면 되돌린 값의 기억이 사라져, 저장된 연결 파일과 입력에서는 이름이나 모양으로 아는 값만 가린다.
- 가린 값과 비교하는 규칙 후보는 받지 않는다.
- `propose_fix`, `propose_inputs`, `propose_adapter`에 되돌릴 수 없는 표시가 있으면 `INVALID_REQUEST`로 거절한다.
- 화면이 쓰는 `/api` 응답은 이 PC 안에서만 쓰므로 가리지 않는다.

## GitHub 로그인

기기 인증 방식이다. 앱 비밀 값을 쓰지 않는다.

| 요청 | 설명 |
|---|---|
| `GET /api/github` | `{connected, login?, pending?: {userCode, verificationUri, expiresAt}, error?}` |
| `POST /api/github/login` | 코드를 받아 `pending`에 넣어 돌려준다. 사용자가 `verificationUri`에서 코드를 넣고 허락하면 서버가 토큰을 받아 `connected`가 된다. 실패는 `502 GITHUB_LOGIN` |
| `DELETE /api/github` | 기다리던 로그인을 취소하고 이 PC의 토큰을 지운다 |

토큰은 데이터 폴더의 `github.json`(권한 rw-------)에만 두고, `POST /api/projects/import`와 `refresh`에서 저장소를 받을 때만 쓴다. 만료되는 토큰은 쓸 때 새로 받는다.

## 자동 준비 (v1.8)

연결한 AI로 연결 파일 초안과 규칙 후보를 만들고 두 브랜치를 실제로 띄워 시험한다. Claude Code의 `/mergeguard:setup`이 하던 일을 서버가 한다. 승인은 하지 않는다. 연결한 것이 이 PC의 모델(`local`)이면 서버가 소스에서 읽은 주소와 필드로 초안을 먼저 만들고(`adapterState.draftedBy.tool`이 `source`), 그 초안이 시험을 통과하면 두 브랜치의 시험에서 지켜진 조건을 규칙 후보로 낸다(`draftedBy.tool`이 `source`). 이때 모델은 부르지 않는다(`aiCalls`가 없다). 만들지 못하거나 시험에서 떨어지면 모델이 연결 파일을 쓴다.

| 요청 | 설명 |
|---|---|
| `GET /api/projects/{id}/setup` | 마지막 자동 준비의 상태. 한 적이 없으면 `status`가 `idle`. 어느 상태든 `maxAiCalls`(한 번 맡기면 AI를 부르는 최대 횟수, 지금 4)가 들어 있어 화면이 누르기 전에 알려 준다. 서버를 다시 켜면 지워진다 |
| `POST /api/projects/{id}/setup` | 본문 `{"a": "<브랜치>", "b": "<브랜치>", "requirement": "<선택, 500자 이하>"}`. 바로 `running` 상태를 돌려주고 뒤에서 일한다. 화면에서 보낸 요청만 받는다(Origin 필수) |

상태의 필드: `status`(`idle`, `running`, `done`, `failed`), `a`, `b`, `engine{tool, model}`, `log[{at, text}]`, `aiCalls`, `filesSent`, `charsSent`, `filesNotSent`, `trials[{branch, ok, output}]`(마지막 초안으로 한 연결 시험), `trialPassed`, `rules[{id, readable, status: "pending" | "refused", reason}]`, `error{code, message}`.

순서

1. 저장소를 읽는다(실행하지 않음). AI에 보내는 것은 두 브랜치가 바꾼 소스, 컨트롤러와 거기서 이름을 부르는 클래스, `application*` 설정, 빌드 파일이다. 비밀로 보이는 값은 `[MASKED-번호]`로 가리고, AI가 요청 본문 같은 값 자리에 그 표시를 적으면 서버가 원래 값으로 되돌린다(아래 "비밀 값 가리기"). 합쳐 15만 자, 파일 하나 2만 4천 자까지.
2. AI의 답에서 연결 파일을 꺼내 형식 검사를 한다(`PUT`으로 초안을 넣을 때와 같은 검사). 틀리면 이유를 AI에게 돌려준다.
3. 형식이 맞으면 초안(`ai-draft`)으로 저장하고, 두 브랜치를 각각 빌드해 띄워 예시 입력을 보낸다(`mergeguard try`와 같다. 격리는 서버 설정 `mergeguard.isolation`을 따라 점검과 같은 방식으로 한다). 실패하면 출력을 AI에게 돌려준다.
4. AI 호출은 모두 합쳐 네 번까지다. 시험을 끝내 통과하지 못해도 형식이 맞는 초안은 남기고 `trialPassed: false`로 알린다. 형식이 맞는 초안을 한 번도 받지 못하면 `failed`(`AI_FAILED`)이고 있던 파일은 그대로다.
5. 규칙 후보를 세 개까지 초안으로 넣는다. `requirement`를 주면 그 문장이 첫 규칙의 요구사항이 되고, 나머지는 `draftedBy.inferred: true`(AI가 코드를 읽고 낸 후보)로 표시한다. 연결 파일과 맞지 않는 후보는 넣지 않고 이유를 `rules[].reason`에 적는다.

오류: `409 AI_NOT_CONNECTED`, `409 SETUP_RUNNING`(이 프로젝트의 자동 준비가 진행 중), `409 ADAPTER_EXISTS`(사람이 쓰거나 승인한 연결 파일이 있음), `409 ADAPTER_FIXED`(연결 파일을 쓰지 않는 프로젝트), `400 INVALID_REQUEST`(브랜치가 없거나 같음), `403`(화면이 아닌 곳에서 온 요청).

연결 파일 승인(`POST /api/projects/{id}/adapter/decision`)과 규칙 승인은 지금까지와 같이 사람이 한다. 자동 준비는 이 둘을 부르지 않는다.


## AI 없이 화면에서 준비하기 (v1.9)

AI를 연결하지 않은 사람도 화면 안에서 연결 파일을 쓸 수 있다.

- `GET /api/projects/{id}/adapter` → `{"text": "<지금 adapter.json의 글, 없으면 null>", "adapterState": {...}}`. 형식이 틀린 파일도 글 그대로 돌려준다. 연결 파일을 쓰지 않는 예제 프로젝트는 409 `ADAPTER_FIXED`.
- `POST /api/projects/{id}/adapter` 본문 `{"adapter": {연결 파일 내용}}`: 사람이 쓴 연결 파일로 저장한다. 파일을 직접 고친 것과 같아서 `adapterState.source`가 `human`이 되고 따로 승인하지 않아도 점검에 쓴다. AI 초안이나 승인한 파일 위에도 쓸 수 있다. 응답은 프로젝트 상세.
  - 형식이 틀리면 저장하지 않고 400 `INVALID_ADAPTER`, `details`에 틀린 곳을 하나씩 준다(MCP `propose_adapter`와 같은 검사: 형식, `exampleInput`이 입력 형식에 맞는지).
  - 요청 본문도 입력 형식도 없이 자동 뼈대와 다를 바 없으면 400 `INVALID_ADAPTER`로 저장하지 않는다(그대로 두면 뼈대로 보여 점검에 쓰지 않기 때문이다).
  - 이 서버의 화면에서 보낸 것만 받는다. 다른 사이트와 `Origin`이 없는 요청(이 PC의 AI나 스크립트)은 403 `FORBIDDEN_ORIGIN`이다. 저장하면 승인 없이 점검에 쓰이므로, AI는 MCP `propose_adapter`로 초안을 올리고 사람이 승인한다.
- `POST /api/projects/{id}/trial` 본문 `{"branch": "<브랜치>"}`: 지금 연결 파일로 그 브랜치를 이 PC에서 빌드해 띄우고 예시 입력을 보내 본다(터미널의 `mergeguard try`와 같다). AI를 부르지 않는다. 바로 `{"status": "running", "branch", "startedAt"}`를 돌려주고, 화면은 아래 GET을 다시 읽는다. 저장소의 빌드와 앱이 이 PC에서 돌기 때문에 자동 준비처럼 화면에서 누른 것만 받는다(그 밖은 403).
  - 오류: 400 `UNKNOWN_BRANCH`, 400 `INVALID_ADAPTER`(형식 오류, `details`에 항목), 409 `ADAPTER_NOT_READY`(뼈대 그대로), 409 `SETUP_RUNNING`(이 프로젝트의 자동 준비나 연결 시험이 진행 중), 409 `ADAPTER_FIXED`, 409 `WEAK_ISOLATION_NOT_CONFIRMED`.
- `GET /api/projects/{id}/trial` → `{"status": "idle" | "running" | "passed" | "failed", "branch", "startedAt", "finishedAt", "output"}`. `output`은 실행기가 쓴 글의 끝 6000자(요청별 응답, 관측한 행, 실패 이유와 로그 끝부분). 서버를 다시 켜면 `idle`로 돌아간다.
- `POST /api/projects/{id}/rules` 본문 `{"requirement": "<지켜야 할 것 한 문장>", "rule": {id, title, type, …}}`: 사람이 화면의 양식으로 쓴 규칙을 초안(`pending`)으로 넣는다. `draftedBy`는 `{"tool": "screen", "model": null}`. 승인은 지금처럼 `POST /api/projects/{id}/rules/{ruleId}/decision`으로 따로 한다. 응답은 규칙 목록(`GET /api/projects/{id}/rules`와 같다).
  - 오류: 400 `INVALID_RULE`(형식이 틀리거나 연결 파일의 표와 맞지 않음, `details`에 항목), 409 `RULE_EXISTS`, 409 `TOO_MANY_RULES`, 409 `RULES_FIXED`(예제 프로젝트). 출처를 "화면에서 넣음"으로 적으므로 이 서버의 화면에서 보낸 것만 받는다(`Origin`이 없으면 403 `FORBIDDEN_ORIGIN`). AI는 MCP `draft_rules`, 터미널은 `mergeguard draft-rule`로 넣는다.

## CI용 파일 내보내기

- `GET /api/projects/{id}/export`: 화면이나 터미널에서 만든 연결 파일과 **승인한 규칙만**을 GitHub Action이 읽는 저장소 파일의 모양으로 돌려준다. 읽기만 하고 이 PC의 어디에도 쓰지 않는다. 응답 `{"files": [{"path": "mergeguard/adapter.json", "content": "…"}, {"path": "mergeguard/rules.json", "content": "…"}, {"path": ".github/workflows/mergeguard.yml", "content": "…"}], "approved": 1, "pending": 0}`. `rules.json`은 `{"requirement", "rule"}`의 배열이고 결정 기록은 붙지 않는다. `pending`은 승인을 기다려서 넣지 않은 초안의 수다. 워크플로 예시는 이 서버가 릴리스한 판이면 그 태그(`@v0.11.0`)로, 아니면 `@main`으로 적는다.
- 연결 파일이 없거나 뼈대·AI 초안(승인 전)이거나, 승인한 규칙이 하나도 없으면 409 `EXPORT_NOT_READY`와 `details`에 이유. 공지·예약 예제처럼 규칙이 고정된 프로젝트도 같다.
- 저장소 폴더에 직접 쓰는 것은 터미널의 `mergeguard export <id> [저장소 폴더] [--workflow] [--force]`가 한다. 화면의 GitHub 불러오기로 받아 온 저장소 폴더에는 쓰지 않는다.

## 규칙 고치기와 지우기 (v1.10)

승인하거나 거절한 규칙도 되돌리고, 고치고, 지울 수 있다. 오타 난 규칙을 승인하면 그 프로젝트의 점검이 모두 판단 보류가 되는데, 전에는 `rules.json`을 손으로 고쳐야 했다.

- `POST /api/projects/{id}/rules/{ruleId}/decision` 본문 `{"decision": "pending"}`: 내린 결정(승인, 거절)을 취소해 초안으로 되돌린다. 승인했던 규칙은 판정에서 빠진다. 아직 결정하지 않은 초안이면 409 `NOT_DECIDED`. 승인과 같은 문을 지난다("승인과 거절은 사람에게서만").
- `DELETE /api/projects/{id}/rules/{ruleId}`: 규칙을 지운다. 어떤 상태든 지울 수 있다. 응답은 규칙 목록. 없으면 404 `RULE_NOT_FOUND`. 승인한 규칙을 지우면 판정에 쓰는 규칙이 바뀌므로 승인과 같은 문을 지난다(403 `APPROVAL_NOT_FROM_PERSON`). 지운 규칙의 내용과 결정은 프로젝트 폴더의 `rules-removed.json`에 `removedAt`과 함께 남는다. 판정도 화면도 이 파일을 읽지 않는다.
- `POST /api/projects/{id}/rules` 본문에 `"replace": true`: 같은 id의 규칙을 이 내용의 새 초안으로 바꾼다(화면의 "고치기"). 승인했던 규칙도 초안으로 돌아가므로 다시 승인해야 판정에 쓰인다. `replace`가 없으면 전과 같이 409 `RULE_EXISTS`. 화면에서 보낸 것만 받는 요청이라 AI(MCP `draft_rules`)와 터미널(`draft-rule`)은 사람이 승인한 규칙을 바꿔 끼울 수 없다.
- 규칙 항목에 `history`가 생긴다: `[{"event": "reopened" | "replaced", "at", "decision", "requirement", "readable", "rule"}]`. 취소한 결정과 고치기 전 내용이고, 규칙마다 최근 20건까지 둔다. 판정은 `decision`만 본다.

## 연결 파일 양식이 쓰는 것 (v1.10)

- `GET /api/projects/{id}/adapter/scan` → `{"branches": [읽은 브랜치], "truncated": false, "endpoints": [{"method", "path", "file", "branches": [이 주소가 있는 브랜치], "body": [{"name", "kind"}], "feature": {"whenFile", "whenText"} | null}]}`. 저장소의 모든 로컬 브랜치(20개까지, 넘으면 `truncated`)에서 JSON API 주소를 찾는다. git으로 각 브랜치 끝의 소스를 글자로만 읽고 체크아웃, 빌드, 실행은 하지 않는다. `body`는 `@RequestBody` 타입의 필드(record, 클래스의 인스턴스 필드, 코틀린 data class)이고 `kind`는 `integer`, `number`, `boolean`, `string`, `array`, `object` 가운데 하나다. 읽지 못하면 빈 목록이다. `feature`는 일부 브랜치에만 있는 주소에 붙는 기능 구분 제안으로, 그 주소가 없는 브랜치에 그 파일이 없으면 `whenFile`만, 있으면 주소 표시의 글자를 `whenText`로 함께 준다. 연결 파일을 쓰지 않는 예제 프로젝트는 409 `ADAPTER_FIXED`.
  - v1.11: 어느 깊이의 `src/main`이든 읽는다(여러 모듈, 하위 폴더). `rootBuild`는 저장소 맨 위에서 빌드할 수 있는지(gradlew나 pom.xml), `projectDirs`는 따로 빌드하는 하위 폴더(gradlew가 있는 폴더, 위쪽에 pom.xml이 없는 pom.xml 폴더. 최대 50개)다. `endpoints[].projectDir`은 그 주소가 속한 하위 폴더이고 맨 위의 것이면 `null`이다. 앱이 다르므로 같은 주소라도 폴더마다 따로 나온다. 맨 위의 `projectDir`은 불러올 때 주소에 적혀 있던 폴더(`…/tree/main/complete`), 없으면 `null`.
  - v1.17: `hints`는 `[{"projectDir": 하위 폴더 | null, "databases": ["postgres" | "mysql" | "mariadb" | "mongodb" | "redis"], "embedded": 메모리 DB 드라이버도 있는지, "security": Spring Security를 쓰는지, "env": [{"name", "fallback": 기본값 | null, "file"}]}]`. 읽은 브랜치들의 빌드 파일(`build.gradle`, `build.gradle.kts`, `pom.xml`)에 적힌 드라이버 이름과, `src/main/resources`의 `application*`, `bootstrap*` 설정 파일이 `${대문자_이름}`이나 `${이름:기본값}`으로 읽는 환경 변수다(프로젝트마다 40개까지). 글자로만 읽은 단서이고, 연결 파일에 넣는 것은 양식에서 사람이 한다. 단서가 없는 프로젝트는 목록에 없다.
  - v1.17: 연결 파일의 `observe[].path`에 `{입력 이름}`, `{saved.이름}`, `{item.필드}`(`forEach`와 함께)를 쓸 수 있고, `"single": true`면 객체 하나를 한 행으로 읽는다. 입력으로 채울 수 없는 주소는 점검을 접수할 때 입력 오류로 알린다.
- `GET /api/projects/{id}/trial`의 응답에 `observed`: `[{"table", "count", "fields": [필드 이름], "rows": [행]}]`. 연결 시험이 읽은 표다. `rows`는 실행기가 알려 준 앞의 몇 행(지금은 3행까지)이고 `count`가 전체 행 수다. `output`에서는 JVM이 켜질 때 쓰는 줄(`Picked up …`)을 뺀다.

## 저장소의 규칙 파일 (v1.11)

- `GET /api/projects/{id}`의 `repoRules`: 저장소 작업 폴더의 `mergeguard/rules.json`(GitHub Action이 읽는 파일). `{"file", "total": 적힌 규칙 수, "fresh": [아직 이 프로젝트에 없는 규칙의 요구사항], "problem": 읽지 못한 이유 | null}`. 파일이 없으면 `null`. 저장소 밖을 가리키는 링크는 따라가지 않는다.
- `POST /api/projects/{id}/rules/from-repo` 본문 `{}`: `fresh`의 규칙을 초안(`pending`)으로 넣는다. `draftedBy`는 `{"tool": "repo", "model": null}`. 승인은 지금처럼 사람이 따로 한다. 같은 id의 규칙이 이미 있으면 어떤 상태든 건드리지 않는다. 응답 `{"rules": 규칙 목록, "refused": [{"id", "reason"}]}`. 화면에서 보낸 것만 받는다(403 `FORBIDDEN_ORIGIN`).
  - 오류: 409 `ADAPTER_NOT_READY`(규칙은 연결 파일의 표를 가리키므로 연결 파일이 먼저다), 409 `NO_REPO_RULES`.

## 점검 기록 지우기 (v1.10)

`DELETE /api/runs/{runId}` → `204`. 끝난 점검(`done`, `failed`)의 기록 폴더(입력 사본, 실행기 기록, 로그)를 통째로 지운다. 되돌릴 수 없다.

- 이 서버의 화면에서 보낸 것만 받는다. `Origin`이 없는 요청(스크립트, AI 도구)은 403 `FORBIDDEN_ORIGIN`이다.
- 409 `RUN_NOT_FINISHED`: 대기 중이거나 실행 중인 점검.
- 409 `RUN_IN_USE`: 이 점검을 다시 돌린 기록(`parentRunId`가 이 점검)이 있거나, 변경 분석이 이 점검을 가리킨다. 다시 돌린 기록은 그것부터 지우면 된다(오류 문장에 번호가 나온다). 분석이 가리키는 점검은 지울 수 없다.
- 404 `RUN_NOT_FOUND`, 500 `RUN_DELETE_FAILED`(폴더를 지우지 못함).
- 화면: 결과 화면 위쪽의 "기록 지우기", 첫 화면 이력 줄의 "지우기". 둘 다 한 번 더 묻는다.

### 점검 취소

`POST /api/runs/{runId}/cancel`(본문 없음) → `202`와 RunDetail. 기다리거나(`queued`) 돌고 있는(`running`) 점검을 멈춘다. 화면에서 보낸 것과, 작업 폴더의 승인용 값(`X-MergeGuard-Approval`)을 보낸 터미널 명령만 받는다(그 밖에는 403 `FORBIDDEN_ORIGIN`). 터미널의 `mergeguard check`를 Ctrl+C로 멈추면 이것을 부른다.

- 기다리던 점검은 바로 `failed`가 된다. 돌던 점검은 실행기와 그가 띄운 빌드·앱 프로세스를 끝내고, 그 실행의 컨테이너·전용 네트워크·임시 폴더를 치운 뒤에 `failed`가 된다. 그동안 `status`는 `running`이고 RunDetail의 `cancelling`이 `true`다. 다음 점검은 뒷정리가 끝난 뒤에 시작한다.
- 취소한 점검은 `error.code`가 `RUN_CANCELLED`, RunSummary의 `cancelled`가 `true`다. 판정(`outcome`)은 `null`이다.
- 치운 것을 확인하지 못하면(Docker에 닿지 않는 등) `error.message`에 남아 있을 수 있다고 적는다. 내용은 runner.log 끝부분에 있다.
- 409 `RUN_NOT_CANCELLABLE`: 이미 끝난 점검. 404 `RUN_NOT_FOUND`.
- 제한 시간(`RUNNER_TIMEOUT`)을 넘겨 끝낸 점검도 같은 뒷정리를 한다.
- 서버를 끄면(`mergeguard stop`, Ctrl+C) 돌던 점검을 같은 방법으로 멈추고 `SERVER_STOPPED`로 적는다. 기다리던 점검도 `SERVER_STOPPED`다. 뒷정리는 20초까지 기다린다.
- 서버가 갑자기 꺼졌거나 뒷정리를 마치지 못했으면 실행 폴더에 `leftover.json`이 남는다. 다음에 켤 때 그 실행의 실행기, 앱, 컨테이너, 전용 네트워크, 임시 폴더만 치운다. 서버가 갑자기 꺼진 점검은 `SERVER_RESTARTED`다. 같은 작업 폴더로 켠 다른 서버가 돌리고 있는 점검은 건드리지 않는다.

### 시작 전 분석 지우기

`DELETE /api/analyses/{id}` → `204`. Claude Code 실행을 기다리는 분석(`requested`)과 제안 없이 실패한 분석(`failed`, 제안 0개)을 지운다. 화면에서 보낸 것만 받는다(403 `FORBIDDEN_ORIGIN`). 진행 중이거나 제안이 있는 분석은 409 `ANALYSIS_NOT_CANCELLABLE`. 지운 뒤 Claude Code가 그 id로 이어받으려 하면 `ANALYSIS_NOT_FOUND`다.

### 돌고 있는 버전의 단계 `progressStage`

RunDetail에 `progressStage`가 생겼다. `running`일 때만 값이 있고(그 외 `null`), `progress`가 `running`인 버전만 담는다. 예 `{"A":"build"}`. 값: `build`(빌드와 팀 테스트 중), `run`(앱을 띄워 요청을 보내고 관측하는 중). 그 버전 폴더에 `app.log`나 `container.log`가 생겼는지로 추정한 값이다.

## 연결한 AI에게 묻기 (v1.15)

Claude Code 플러그인의 `explain_result`, `draft_rules`와 같은 일을 화면에서 연결한 AI(키, 이 PC의 모델)로 한다. 둘 다 저장된 키로 바깥 서비스를 부르므로 이 서버의 화면에서 보낸 것만 받는다(`Origin`이 없으면 403 `FORBIDDEN_ORIGIN`). AI를 연결하지 않았으면 409 `AI_NOT_CONNECTED`. 답이 올 때까지 응답을 붙잡는다(이 PC의 모델은 몇 분, 끝은 `mergeguard.ai-timeout`). 보내기 전에 비밀 값으로 보이는 것을 가린다. 무엇이 나가는지는 `docs/PRIVACY.md`.

### 위반의 원인 묻기

`POST /api/runs/{runId}/ai/explain` 본문 `{}` 또는 `{"rule", "subjectId"}` → 200 `Analysis`.

- 끝난 점검(`done`)의 위반 하나를 묻는다. 본문을 비우면 첫 위반이다. 어느 위반인지는 AI의 답이 아니라 실행 기록에서 정한다.
- AI의 답 `{cause, evidence}`는 `type: "explanation"` 제안으로 붙는다. 근거는 Claude Code가 낸 설명과 같은 검사를 거친다: 코드 인용은 고정된 커밋의 그 파일에서, 행 수는 그 버전의 실행 기록에서 서버가 직접 찾고 `verified`, `found`를 적는다. 하나라도 다르거나 근거가 없으면 제안의 `check.status`가 `invalid`다. 판정(`outcome`, `violations`)은 바뀌지 않는다.
- 같은 위반을 다시 물으면 새 제안의 `revises`가 앞의 설명을 가리키고 앞의 설명에는 `supersededBy`가 적힌다.
- 분석과 이어지지 않은 점검(사람이 고른 입력)은 그 점검의 A, B 커밋으로 분석을 새로 만들어 잇는다. 그 분석은 `requestedBy: "explain"`, `status: "done"`이고 첫 제안은 그 점검의 입력(`engine.tool: "screen"`, `decision.status: "adopted"`)이다. 그 뒤로 `GET /api/runs/{runId}/ai`가 이 분석을 돌려준다.
- 오류: 404 `RUN_NOT_FOUND`, 409 `RUN_NOT_DONE`, 409 `NO_VIOLATION`(위반이 없거나 본문의 위반이 그 점검에 없음), 409 `BRANCH_MOVED`(분석과 이어지지 않은 점검인데 그 뒤 브랜치가 바뀜. 아무것도 보내지 않고 기록도 만들지 않는다), 409 `EXPLAIN_RUNNING`(같은 점검을 이미 묻는 중), 400 `DIFF_TOO_LARGE`(두 변경이 30만 자를 넘음. 보내지 않는다), 502 `AI_FAILED`(답이 JSON이 아니거나 `cause`가 없음. JSON이 아닌 답은 한 번만 다시 묻는다. 실패하면 아무것도 붙이지 않는다).

### 수정안 받기 (v1.16)

`POST /api/runs/{runId}/ai/fix` 본문 `{}` 또는 `{"rule", "subjectId"}` → 200 `Analysis`.

- Claude Code 플러그인의 `propose_fix`와 같은 일이다. 끝난 점검의 위반 하나를 고칠 코드를 묻는다. 원인을 물을 때 보내는 것에 더해 두 브랜치가 바꾼 소스 파일의 병합본 내용(파일 하나 2만 자, 모두 8만 자까지)과, 그 위반에 대해 앞서 받은 원인 설명(사람이 채택한 것, 없으면 가장 최근 것)을 보낸다. 원인 설명이 없어도 된다.
- AI의 답 `{summary, files: [{path, find, replace} | {path, content}]}`는 `type: "fix"` 제안으로 붙는다. `propose_fix`와 같은 검사를 거친다: `src/main`, `src/test` 아래 파일만, `find`는 병합본 파일에 정확히 한 번, 병합본과 달라야 한다. 답에 든 가린 표시는 이 PC에서 원래 값으로 바꿔 넣고, 서버가 주지 않은 표시가 남으면 받지 않는다.
- 여기서는 저장소에 아무것도 만들지 않고 아무것도 실행하지 않는다(`fix.branchCreated: false`). 사람이 `POST /api/analyses/{id}/proposals/{pid}/decision`으로 채택해야 브랜치가 생기고, 그 뒤에야 `POST …/proposals/{pid}/run`으로 같은 입력의 재검증을 돌릴 수 있다(채택 전에는 409 `REVIEW_REQUIRED`). 고쳐졌는지는 그 재검증의 판정으로만 말한다.
- 같은 점검에 화면에서 받은, 아직 결정하지 않은 수정안이 있으면 새 제안의 `revises`가 그것을 가리킨다.
- 적용할 수 없는 답(`INVALID_FIX`에 해당)과 JSON이 아닌 답은 이유를 알려 한 번만 다시 묻는다. `files`가 빈 답(고칠 수 없다는 답)은 다시 묻지 않는다. 실패하면 아무것도 붙이지 않고 502 `AI_FAILED`.
- 그 밖의 오류는 원인 묻기와 같다. 같은 점검을 이미 묻는 중이면 409 `FIX_RUNNING`.

### 문장으로 규칙 초안 받기

`POST /api/projects/{id}/rules/from-sentence` 본문 `{"requirement": "500자 이하 문장"}` → 200 `{"rules": 규칙 목록, "drafted": {"id", "readable"} | null, "note": AI의 메모 | null, "warnings": [문장]}`.

- AI가 쓴 규칙은 양식으로 넣은 규칙과 같은 검사(`Rule` 형식, 연결 파일의 표와 요청 이름)를 거쳐 초안(`pending`)으로만 들어간다. `requirement`는 사람이 적은 문장 그대로이고 `draftedBy`는 `{"tool": 연결한 서비스, "model"}`이다. 승인은 지금처럼 `POST …/rules/{ruleId}/decision`으로 사람이 한다.
- `drafted`가 `null`이면 AI가 이 문장을 규칙으로 옮길 수 없다고 답한 것이다(`note`에 이유). 규칙은 들어가지 않는다.
- 같은 id의 규칙이 이미 있으면 그 규칙을 건드리지 않고 `_2`, `_3`을 붙인 id로 넣는다.
- `warnings`: 규칙이 가리키는 필드가 마지막으로 통과한 연결 시험(없으면 가장 최근에 끝난 점검)에서 본 그 표에 없을 때. 초안은 들어가 있으므로 승인 전에 고치거나 거절한다.
- 형식 검사에서 떨어진 규칙은 틀린 곳을 알려 한 번만 다시 묻는다. 그래도 틀리면 넣지 않고 502 `AI_FAILED`(`details`에 틀린 곳).
- 오류: 404 `UNKNOWN_PROJECT`, 409 `RULES_FIXED`(공지·예약 프로젝트), 409 `ADAPTER_NOT_READY`(연결 파일이 없거나 형식이 틀림), 400 `INVALID_RULE`(문장이 비었거나 500자를 넘음, AI가 가린 비밀 값과 비교하는 규칙을 씀), 409 `TOO_MANY_RULES`.

## 묶음 점검과 저장한 상황 (v1.16)

두 브랜치를 입력 여러 개로 한 번에 점검한다. 입력마다 `POST /api/runs`와 똑같은 실행이 하나씩 생기고(같은 검사, 같은 실행기, 같은 판정), 묶음은 그 실행들을 모아 전체 결과를 낸다. 전체 결과는 입력별 판정을 센 것이고 새로 판정하지 않는다.

| 메서드 | 경로 | 용도 | 성공 |
|---|---|---|---|
| POST | `/api/batches` | 묶음 점검 접수 | 202 `Batch` |
| GET | `/api/batches?limit=50` | 묶음 목록, 최신 순(`runs` 대신 `runIds`) | 200 |
| GET | `/api/batches/{id}` | 묶음 상세 | 200 `Batch` |
| POST | `/api/batches/{id}/cancel` | 끝나지 않은 입력을 모두 취소. 조건은 "점검 취소"와 같다 | 202 `Batch` |
| DELETE | `/api/batches/{id}` | 묶음과 그 안의 실행 기록을 모두 지운다. 화면에서 보낸 것만 | 204 |
| GET | `/api/projects/{id}/inputs` | 저장한 상황 목록 `[{name, caseId, sha256, savedAt, input}]` | 200 |
| POST | `/api/projects/{id}/inputs` | 본문 `{"input": …}` 또는 `{"runId": …}`(그 점검이 쓴 입력). 점검에 쓸 수 있는 입력만 저장한다. 내용이 같은 것이 있으면 그것을 돌려준다 | 200 |
| DELETE | `/api/projects/{id}/inputs/{name}` | 저장한 상황 지우기. 화면에서 보낸 것만 | 204 |

`POST /api/batches` 본문: `{"projectId", "a", "b", "fixed"?, "inputs": [{"input": …, "source"?: …}, …]}` 또는 `inputs` 대신 `"saved": true`(저장한 상황 전부). 입력은 1개에서 20개까지다.

- 틀린 입력이 하나라도 있으면 400 `INVALID_INPUT`이고 아무것도 접수하지 않는다. `details`의 각 줄이 "2번째 입력: …"으로 시작한다. 내용이 같은 입력이 두 번 들어와도 같다.
- 20개를 넘으면 400 `TOO_MANY_INPUTS`, `saved`인데 저장한 것이 없으면 409 `NO_SAVED_INPUTS`. 브랜치, 규칙, 격리 확인의 오류는 `POST /api/runs`와 같은 코드다.
- 접수한 순간의 A, B(, FIXED) 커밋을 적어 두고(`commits`) 모든 입력을 그 커밋에서 돌린다. 같은 커밋의 빌드는 한 번만 하고 다시 쓴다(실행 기록의 `executions.<버전>.buildReused`). 앱을 띄워 요청을 보내고 관측하는 일은 입력마다 새로 한다. 함께 쓰던 빌드는 마지막 입력이 끝나면 지운다.

`Batch`: `batchId`(`B`로 시작), `projectId`, `domain`, `refs`, `commits`, `createdAt`, `startedAt`, `finishedAt`, `durationMs`, `status`(`queued`, `running`, `done`), `total`, `finished`, `outcome`, `counts`, `violationCount`, `buildsReused`, `runs`.

- `runs`는 넣은 순서의 RunSummary이고 `reasons`, `error`, `progress`, `buildsReused`(빌드를 다시 쓴 버전 이름)가 붙는다. 입력별 자세한 결과는 `GET /api/runs/{runId}`다.
- `counts`: `PASS`, `VIOLATION`, `TEXT_CONFLICT`, `INCONCLUSIVE`, `INVALID_INPUT`, `failed`, `cancelled`, `unfinished`의 입력 수.
- `outcome`은 모든 입력이 끝나기 전에는 `null`이다. 끝난 뒤에는 하나라도 `VIOLATION`이면 `VIOLATION`, 아니고 `TEXT_CONFLICT`가 있으면 `TEXT_CONFLICT`, 모든 입력이 `PASS`일 때만 `PASS`, 그 밖에는(보류, 입력 오류, 실패, 취소가 하나라도 있으면) `INCONCLUSIVE`다. 판정하지 못한 입력을 통과로 세지 않는다.

묶음에 든 실행의 RunSummary에는 `batch: {batchId, index, total}`이 있다(아니면 `null`). 그런 실행은 `DELETE /api/runs/{runId}`로 따로 지우지 못한다(409 `RUN_IN_USE`). 묶음을 지운다.

저장한 상황은 등록 폴더의 `projects/<id>/inputs/<이름>.json`에 둔다(설정에 적은 예제 프로젝트는 `data/saved-inputs/<id>/`). `mergeguard export`와 `GET /api/projects/{id}/export`는 이것을 `mergeguard/inputs/<이름>.json`으로 함께 내보낸다. 저장한 상황은 입력일 뿐이라 판정에 쓰는 규칙을 바꾸지 않는다.
