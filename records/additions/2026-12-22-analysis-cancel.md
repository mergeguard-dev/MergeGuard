# AUDIT-55 변경 분석 대기 항목 취소 (사용성 점검 5-5)

## AI_LOG.md에 추가

### 2026-12-22 AUDIT-55 시작 전 분석 지우기와 제목 김수빈(요청)

- 해결하려던 문제와 기존 동작 — "Claude에게 변경 분석 맡기기"를 눌러만 봐도 "Claude Code 실행 대기" 항목이 첫 화면에 남아 지울 수 없었다. AI 없이 만든 시험 상황도 "Claude 변경 분석" 제목 아래에 나왔다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(claude-fable-5-2), 클라우드 리눅스 컨테이너.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 서버: `DELETE /api/analyses/{id}`. 시작 전(`requested`)이거나 제안 없이 실패한 분석만 지운다. 화면에서 누른 것만 받는다. 그 밖에는 409 `ANALYSIS_NOT_CANCELLABLE`(안내 추가). 화면: 첫 화면 목록의 "대기 취소", 분석 화면의 "대기 취소하고 지우기". 목록 제목을 "변경 분석"으로 바꿨다.
- 제안과 실제 변경의 차이 — 제안이 있는 분석(끝난 분석)은 지우지 못한다. 사람의 결정과 점검 기록이 걸려 있어서다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `server/gradlew test` 전체 통과(새 테스트 1건: 화면 밖 403, 지운 뒤 404, 시작한 분석은 409). `web`: `tsc -b` 종료 0, `vitest run` 130건 통과(새 테스트 1건), `vite build`. 실제 서버와 Claude Code 플러그인으로 이어받기를 해 보지는 않았다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (사용성 점검 5-5: 분석 대기 항목 취소) / Claude Code

- 변경 파일 — `AnalysisController.java`, `AnalysisService.java`, `AnalysisStore.java`, `guides.json`, `AiFlowTest.java`, `server/API.md`, `web/src/api/client.ts`, `http.ts`, `web/src/screens/RunList.tsx`, `AnalysisScreen.tsx`, `result-honesty.test.tsx`.
- 한 것 — 시작 전 분석을 화면에서 지운다. 목록 제목 "변경 분석".
- 남은 것 — 끝난 분석 지우기.
