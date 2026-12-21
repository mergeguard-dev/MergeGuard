# SEC-NOAI-01 사람의 것으로 저장하는 두 요청은 화면에서만 받기

## AI_LOG.md에 추가

### 2026-12-22 SEC-NOAI-01 연결 파일 저장과 화면 규칙 초안을 screenOnly로 김수빈(요청)

- 해결하려던 문제와 기존 동작 — `POST /api/projects/{id}/adapter`(NOAI-01)는 다른 사이트만 막고(`origin.check`) `Origin`이 없는 요청은 받았다. 그런데 저장하면 출처가 `human`이 되어 승인 없이 점검에 쓴다. 그래서 MCP로 이어진 AI 같은 이 PC의 프로그램이 이 주소를 직접 부르면, AI가 쓴 파일이 사람의 것으로 저장되어 승인을 건너뛸 수 있었다. `POST /api/projects/{id}/rules`(NOAI-03)도 같은 틈이 있었다. 승인은 따로 하므로 규칙이 바로 쓰이지는 않지만, AI가 넣은 초안의 출처가 "직접 작성(화면에서 넣음)"으로 잘못 보였다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 두 요청 모두 연결 시험·자동 준비와 같이 `origin.screenOnly`로 바꿨다. `Origin`이 없으면 403 `FORBIDDEN_ORIGIN`이다. AI는 지금처럼 MCP `propose_adapter`와 `draft_rules`로 초안을 올리고, 터미널은 `mergeguard draft-rule`을 쓴다. 화면은 브라우저가 POST에 `Origin`을 붙이므로 그대로 동작한다. API.md와 코드 설명을 고쳤다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥의 디스크 여유가 모자라 로컬 빌드는 하지 않고 CI의 server 테스트로 확인한다. `ImportTest`에 `Origin`이 없는 요청이 403이고, 연결 파일이 뼈대 그대로 남는지, 규칙 초안이 생기지 않는지를 더했다.
- 평가 스냅샷에 미치는 영향 — 없음. backend, runner, inputgen 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (보안: 사람의 것으로 저장하는 요청) / Claude Code

- 변경 파일 — `AnalysisController.java`, `ImportTest.java`, `server/API.md`.
- 한 것 — 연결 파일 저장과 화면 규칙 초안을 이 서버의 화면에서 보낸 요청만 받게 했다.
- 남은 것 — 없음.
