# UX-COPY-03 "병합본"과 "합친 버전"을 화면의 "합친 결과"로 맞추기

## AI_LOG.md에 추가

### 2026-12-22 UX-COPY-03 합친 버전을 부르는 말 통일 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 같은 MERGED 버전을 화면의 버전 이름은 "합친 결과"(RunCompare, MergeRail)로, 오류 안내는 "병합본"(2곳)과 "합친 버전"(4곳)으로, 화면의 다른 문장은 "병합본"(5곳)으로 불렀다. 처음 쓰는 사람은 셋이 같은 것인지 알기 어렵다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Opus 5.5), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 코디네이터는 화면 다수에 맞춰 "합친 버전"으로 통일하라고 정했다. 화면 소스를 세어 보니 "합친 버전"은 화면에 한 번도 없고 버전 이름표가 "합친 결과"여서, 같은 기준(화면에 맞춤)으로 "합친 결과"를 골랐다. guides.json 6문장, RunSetup의 통계 이름, run.ts·questions.ts·story.ts의 문장 4곳을 바꿨다. "병합 불가", "병합에서 새로 발생"처럼 합치는 행위를 가리키는 "병합"은 두었다. 서버 MCP 도구 설명과 소스 주석의 "병합본"도 화면에 나오지 않아 두었다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `web`: `tsc -b` 종료 0, `vitest run` 107건 통과. `server/gradlew test --no-daemon --tests mergeguard.server.GuidesTest` 8건 통과. 화면에서 눈으로 보지는 않았다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (문구 3: 합친 결과) / Claude Code(문구 점검 후속)

- 변경 파일 — `server/src/main/resources/guides.json`, `web/src/screens/RunSetup.tsx`, `web/src/model/run.ts`, `questions.ts`, `story.ts`.
- 한 것 — MERGED 버전을 부르는 말을 화면의 버전 이름 "합친 결과"로 맞췄다.
- 남은 것 — 없음.
