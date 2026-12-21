# NOAI-01 AI 없이 화면에서 연결 파일 쓰기

## AI_LOG.md에 추가

### 2026-12-22 NOAI-01 프로젝트 화면의 연결 파일 편집기와 저장 API 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 새 사용자 입장으로 GitHub 저장소를 불러와 보니, AI를 연결하지 않으면 1단계(연결 파일)를 화면 안에서 할 방법이 없었다. 화면은 Claude Code 명령과 "이 경로의 파일을 직접 채우라"는 안내만 주었다. 첫 실행 안내는 "AI를 연결하지 않아도 끝까지 쓸 수 있다"고 했고, AI가 없는 사용자도 모든 기능을 쓸 수 있어야 한다는 것이 김수빈의 원칙이다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 서버: `GET /api/projects/{id}/adapter`(지금 파일의 글과 출처), `POST /api/projects/{id}/adapter`(사람이 쓴 파일로 저장). `propose_adapter`의 검사를 `CustomProjects.validated`로 떼어 함께 쓴다. 저장하면 메타의 뼈대·초안·승인 기록을 지워 출처가 `human`이 되고, 파일을 직접 고친 것과 같이 승인 없이 점검에 쓴다. 뼈대와 다를 바 없는 내용은 저장하지 않는다(그대로 두면 뼈대로 보여 점검에 쓰지 않으므로). 다른 사이트의 요청은 `origin.check`로 막는다. API를 v1.9로 올리고 `server/API.md`에 적었다. 화면: 프로젝트 화면 1단계에 "화면에서 직접 쓰기" 접이 칸을 두었다. 뼈대이거나 초안을 거절한 상태면 펼쳐 둔다. 주요 항목 네 가지의 짧은 설명, 지금 파일을 채운 글상자, 저장 버튼이 있고, JSON 문법이 틀리면 서버에 보내지 않고, 서버가 거절하면 틀린 곳을 하나씩 보여 준다. README 두 개와 QUICKSTART에 AI 없이 쓰는 길로 적었다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `server/gradlew test --no-daemon --tests mergeguard.server.ImportTest` 7건 통과(새 테스트 1건: 뼈대 글 읽기, 다른 사이트 403, 형식 오류 400과 항목 목록, 뼈대 그대로 400, AI 초안 위에 사람이 저장하면 human이 되고 점검을 막지 않음). 처음에는 오류 본문의 키를 `code`로 잘못 읽어 실패했고 `error`로 고쳤다. `web`: `tsc -b` 종료 0, `vitest run` 108건 통과(새 테스트 1건: 문법 오류는 보내지 않음, 서버 거절 항목 표시, 저장하면 "직접 쓴 파일"). 서버 전체 테스트와 실제 화면에서 눈으로 본 것은 아직이다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (AI 없이 1: 연결 파일 편집기) / Claude Code(새 사용자 점검 후속)

- 변경 파일 — `CustomProjects.java`, `AnalysisController.java`, `RunController.java`, `ImportTest.java`, `server/API.md`, `web/src/api/client.ts`, `http.ts`, `web/src/screens/ProjectScreen.tsx`, `home.test.tsx`, `README.md`, `README.ko.md`, `docs/QUICKSTART.md`.
- 한 것 — AI 없이 화면에서 연결 파일을 쓰고 저장한다.
- 남은 것 — 화면에서 연결 시험(NOAI-02), 규칙 양식(NOAI-03).
