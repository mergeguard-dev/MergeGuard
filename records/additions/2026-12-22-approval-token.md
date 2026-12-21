# SEC-APPROVE-01 승인과 거절은 화면이나 사람이 연 터미널에서만

## AI_LOG.md에 추가

### 2026-12-22 SEC-APPROVE-01 승인 요청에 화면의 Origin이나 승인용 값 요구 김수빈(요청, 설계는 코디네이터)

- 해결하려던 문제와 기존 동작 — 규칙 승인(`/rules/{ruleId}/decision`)은 Origin을 보지 않았고, 연결 파일 초안 승인과 AI 제안 결정은 다른 사이트만 막았다. 그래서 Origin이 없는 이 PC의 프로그램(MCP로 이어진 AI나 스크립트)이 HTTP로 직접 승인할 수 있었다. 터미널의 `mergeguard approve`도 같은 주소를 Origin 없이 부르기 때문에 그냥 `screenOnly`로 막을 수는 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `ApprovalToken`: 서버가 켤 때마다 무작위 32바이트 값을 만들어 데이터 폴더의 `approval-token`에 0600으로 쓴다. 세 승인 주소는 그 값을 담은 `X-MergeGuard-Approval` 헤더나 이 서버 화면의 Origin이 있어야 받는다. Origin도 값도 없으면 403 `APPROVAL_NOT_FROM_PERSON`(안내 추가), 다른 사이트면 지금처럼 `FORBIDDEN_ORIGIN`이다. 값은 일정 시간 비교로 본다. 터미널의 approve와 approve-rule(콘솔이 있을 때만)은 `projects` 옆 `data` 폴더에서 값을 읽어 보낸다. GitHub Action의 규칙 적용 단계도 `$MERGEGUARD_HOME/data/approval-token`을 읽어 보낸다(값이 없는 이전 서버면 헤더를 빼고 보낸다). MCP 도구는 값을 보내지 않고, 어떤 응답에도 싣지 않는다. API.md와 MCP-CLIENTS.md에 한계를 적었다. 사용자의 파일을 읽을 수 있는 프로그램은 이 값도 읽으므로 턱이지 격리가 아니다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥의 디스크 여유가 모자라 로컬 빌드는 하지 않았고 CI로 확인한다. `AiFlowTest`에 새 테스트 2건을 더했다. 첫째는 세 승인 주소에 Origin도 값도 없으면 403이고, 틀린 값도 403, 다른 사이트는 FORBIDDEN_ORIGIN, 그 사이 규칙은 pending 그대로인지 본다. 파일 권한 0600, 값이 /api/system과 프로젝트·규칙 응답, MCP list_projects에 실리지 않는 것, 맞는 값이면 승인되는 것도 본다. 둘째는 켤 때마다 값이 바뀌는 것을 본다. 기존 승인 호출은 화면 Origin을 붙이도록 고쳤다. 터미널 명령이 값을 실제로 보내는 경로는 `Console`을 흉내 낼 수 없어 단위 테스트가 없다. Action 경로는 action-selftest 워크플로가, Windows 설치 시험의 규칙 적용(같이 고침)은 windows 워크플로가 확인한다.
- 평가 스냅샷에 미치는 영향 — 없음. backend, runner, inputgen 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (보안: 승인은 사람에게서만) / Claude Code

- 변경 파일 — `ApprovalToken.java`(새 파일), `AnalysisController.java`, `Cli.java`, `guides.json`, `action.yml`, `.github/workflows/windows.yml`, `AiFlowTest.java`, `server/API.md`, `docs/MCP-CLIENTS.md`.
- 한 것 — 승인과 거절에 화면의 Origin이나 서버가 둔 승인용 값을 요구한다.
- 남은 것 — 없음.
