# NOAI-02 AI 없이 화면에서 연결 시험

## AI_LOG.md에 추가

### 2026-12-22 NOAI-02 프로젝트 화면의 "이 브랜치로 연결 시험" 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 연결 파일을 화면에서 쓸 수 있게 했지만(NOAI-01), 그 파일로 앱이 실제로 뜨고 요청이 통하는지는 AI 자동 준비 안에서만 시험할 수 있었다. AI가 없으면 터미널의 `mergeguard try`를 써야 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 서버: `AutoSetup.startTrial`/`trialView`가 자동 준비와 같은 `Trial`(실행기의 `try`)로 한 브랜치를 시험한다. AI를 부르지 않는다. `POST/GET /api/projects/{id}/trial`. 저장소의 빌드가 이 PC에서 돌기 때문에 자동 준비처럼 화면에서 누른 것만 받는다(`origin.screenOnly`). 뼈대 그대로면 409 `ADAPTER_NOT_READY`, 자동 준비나 다른 시험이 진행 중이면 409 `SETUP_RUNNING`(자동 준비도 시험이 진행 중이면 같은 오류로 막는다. 안내 문구를 "자동 준비나 연결 시험"으로 고쳤다). 화면: 1단계에 브랜치 고르기와 "이 브랜치로 연결 시험" 버튼, 진행·통과·실패 표시, 실패하면 펼쳐 둔 실행기 출력. API.md v1.9와 QUICKSTART에 적었다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `server/gradlew test --no-daemon --tests AutoSetupTest --tests GuidesTest --tests ImportTest` 19건 통과(새 테스트 1건: 처음엔 idle, 뼈대면 409, 화면 밖 403, 없는 브랜치 400, 실패 출력 남김, 통과, AI 호출 0번). 연결 시험은 가짜다. `web`: `tsc -b` 종료 0, `vitest run` 109건 통과(새 테스트 1건: 브랜치를 골라 시험, 진행 표시, 실패와 출력). 실제 실행기로 띄운 것과 서버 전체 테스트는 아직이다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (AI 없이 2: 화면에서 연결 시험) / Claude Code(새 사용자 점검 후속)

- 변경 파일 — `AutoSetup.java`, `AnalysisController.java`, `guides.json`, `AutoSetupTest.java`, `server/API.md`, `docs/QUICKSTART.md`, `web/src/api/types.ts`, `client.ts`, `http.ts`, `web/src/screens/ProjectScreen.tsx`, `home.test.tsx`.
- 한 것 — AI 없이 화면에서 한 브랜치를 띄워 연결을 시험한다.
- 남은 것 — 규칙 양식(NOAI-03), 실제 저장소로 끝까지 해 보기.
