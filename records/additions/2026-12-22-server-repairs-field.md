# FEAT-AI-12 서버가 고친 것을 AI의 메모와 다른 필드로

## AI_LOG.md에 추가

### 2026-12-22 FEAT-AI-12 serverRepairs 김수빈(요청, 지시는 코디네이터)

- 해결하려던 문제와 기존 동작 — PR 29는 서버가 AI 초안에서 자동으로 고친 것(`AutoSetup.repair`)을 초안 메모 맨 앞에 "AI 초안에서 자동으로 고친 것: …"으로 붙였고, 화면은 메모가 그 말로 시작하는지로 서버가 고친 것을 가렸다. 메모는 AI가 쓴 글이라 AI가 같은 말로 시작하면 서버가 고친 것처럼 보였다(통합 검토).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 고친 것을 초안의 다른 필드 `serverRepairs`(글 목록)에 저장하고 `adapterState.serverRepairs`로 보낸다. 이 필드는 자동 준비만 채우고 MCP의 `propose_adapter`로는 채울 수 없다. 화면은 이 필드만 "서버가 AI 초안에서 자동으로 고친 것" 목록으로 보이고, 메모는 언제나 "AI의 메모"로 보인다. 메모가 그 머리말("서버가"가 붙은 것 포함)로 시작하면 저장할 때 떼어 낸다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `ImportTest`(고친 것이 없으면 빈 목록, 자동 준비 경로로 넣은 고친 것은 그 필드에, MCP로 머리말을 흉내 낸 메모는 머리말을 떼고 serverRepairs는 비어 있음), `home.test.tsx`(필드만 목록으로 보이고 메모의 흉내는 메모로만 보임, 고친 것이 없으면 칸이 없음). 맥 디스크가 모자라 로컬에서 돌리지 않고 CI로 본다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (serverRepairs) / Claude Code

- 변경 파일 — `server/src/main/java/mergeguard/server/CustomProjects.java`, `AutoSetup.java`, `ImportTest.java`, `web/src/screens/ProjectScreen.tsx`, `web/src/api/types.ts`, `home.test.tsx`.
- 한 것 — 서버가 고친 것을 메모와 다른 필드로 보내고 보인다.
