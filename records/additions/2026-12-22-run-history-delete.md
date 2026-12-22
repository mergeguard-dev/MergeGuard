# AUDIT-56 점검 이력 지우기 (사용성 점검 5-6)

## AI_LOG.md에 추가

### 2026-12-22 AUDIT-56 끝난 점검 기록 지우기 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 실패한 연습 점검이 이력에 계속 쌓이고 지울 방법이 없었다(서버에 지우는 API가 없었다).
- 도구 및 확인 가능한 모델·버전 — Claude Code(claude-fable-5-2), 클라우드 리눅스 컨테이너.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 서버: `DELETE /api/runs/{runId}`(API v1.10). 끝난 점검만 지우고, 다시 돌린 기록이나 변경 분석이 가리키는 점검은 409 `RUN_IN_USE`로 거절한다. 되돌릴 수 없는 일이라 화면에서 누른 것만 받는다(`origin.screenOnly`). 안내 3개(`RUN_NOT_FINISHED`, `RUN_IN_USE`, `RUN_DELETE_FAILED`). 화면: 결과 화면 위쪽 "기록 지우기"와 첫 화면 이력 줄의 "지우기". 한 번 더 묻고, 거절되면 이유를 보여 준다.
- 제안과 실제 변경의 차이 — 여러 건을 한꺼번에 지우는 단추는 넣지 않았다. 변경 분석이 가리키는 점검은 지울 수 없게 했다(분석 지우기가 아직 없다. 5-5에서 다룬다).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `server/gradlew test --tests '*RunApiTest' --tests '*GuidesTest'` 통과(새 테스트 2건: 화면 밖 403, 다시 돌린 기록이 있으면 409, 지운 뒤 404와 폴더 없음, 실행 중 409). `web`: `tsc -b` 종료 0, `vitest run` 129건 통과(새 테스트 3건). 실제 서버를 띄워 화면에서 눌러 보지는 않았다. 윈도우에서 열린 로그 파일 때문에 폴더를 못 지우는 경우는 안내만 적었고 시험하지 않았다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음. 기록을 지우는 기능이므로 평가 근거로 쓰는 실행 기록은 지우지 않도록 주의한다(저장소의 `runs/` 사본은 이 API와 무관하다).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (사용성 점검 5-6: 점검 이력 지우기) / Claude Code

- 변경 파일 — `RunController.java`, `RunService.java`, `RunStore.java`, `AnalysisStore.java`, `guides.json`, `RunApiTest.java`, `server/API.md`, `web/src/api/client.ts`, `http.ts`, `web/src/components/DeleteRun.tsx`, `web/src/screens/RunCompare.tsx`, `RunList.tsx`, `result-honesty.test.tsx`, `web/src/index.css`.
- 한 것 — 끝난 점검 기록을 화면에서 지운다.
- 남은 것 — 여러 건 한꺼번에 지우기, 변경 분석 지우기.
