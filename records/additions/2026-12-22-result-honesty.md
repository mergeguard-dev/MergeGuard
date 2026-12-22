# AUDIT-52 점검 결과 화면과 실패 원인 안내 (사용성 점검 묶음 5, 2)

## AI_LOG.md에 추가

### 2026-12-22 AUDIT-52 결과 화면이 "문제 없음"을 잘못 말하던 곳과 실패 원인 안내 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 2026-12-22 사용성 점검의 5-1, 5-2, 5-7, 2-1, 2-3. (5-1) 합친 결과에서만 팀 테스트가 실패해도 화면은 초록 "문제 없음, 모든 버전이 기대대로 동작했습니다", 터미널은 "MERGED OK"와 "결과: 문제 없음"만 말했다. (5-2) 판단 보류인 실행의 버전 칸에 "규칙 충족", "이 버전은 승인한 규칙을 모두 지켰습니다"가 함께 나왔다. (5-7) 끝내지 못한 점검을 다시 돌려 성공하면 "원래 점검과 다른 점이 있습니다" 노란 띠가 떴다. (2-1) Docker는 켜져 있는데 실행 이미지를 받지 못한 것(Docker Hub 429 등)을 `ISOLATION_UNAVAILABLE` "Docker가 꺼져 있어…"로 안내했고, 실제 이유는 실행 기록 JSON에만 있었다. (2-3) 규칙의 필드 이름이 틀리면 같은 이유가 네 번 반복되고 안내는 "앱이 돌려준 결과가 판정할 수 있는 모양이 아닙니다"였다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(claude-fable-5-2), 클라우드 리눅스 컨테이너(JDK 21, Node). 김수빈의 PC에서는 돌리지 않았다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 —
  - runner: `Isolation.Docker.prepare`가 실패 이유를 `PrepareFailed(code)`로 나눈다. Docker 데몬에 닿지 못하면 `ISOLATION_UNAVAILABLE`(전과 같음), 이미지를 받거나 다이제스트를 확인하지 못하면 새 코드 `IMAGE_UNAVAILABLE`. `environmentError`에는 이미지 이름과 docker 출력의 마지막 줄을 남긴다. 연결 시험(`Smoke`)도 두 경우의 문장과 할 일을 나눴다.
  - backend: `RuleChecker`가 규칙을 적용하지 못한 이유에 규칙 id, 표 이름, 실제로 있는 필드(또는 표) 이름을 붙인다. 예: `MERGED:OBSERVATION_INVALID(규칙 POS, 표 t: pay 필드가 없음. 있는 필드: id, payment)`.
  - server: `guides.json`에 `IMAGE_UNAVAILABLE` 안내를 더하고 `OBSERVATION_INVALID` 안내를 규칙 쪽 원인부터 말하게 고쳤다. `Cli`의 check 결과 출력을 `report`로 떼어, 합친 결과에서만 팀 테스트가 실패하면 "결과: 규칙 위반 없음, 확인 필요"와 "주의:" 줄을 적고, 판정 보류면 이유를 겹치지 않게 묶어 적고 `environmentError`와 그 코드의 안내를 붙인다.
  - web: `storyOf`가 통과인데 합친 결과에서만 팀 테스트가 실패하면 노란 "규칙 위반 없음 · 확인 필요"로 말한다. 팀 테스트가 실패한 버전이 있으면 판정 문장 아래에 경고를 띄운다. "모든 버전이 기대대로 동작했습니다" 문장을 뺐다. 판단 보류면 이유를 묶어 말하고(`reasonSummary`), `environmentError` 원문과 그 코드의 안내를 맨 위에 보여 준다. 버전 칸은 판정하지 못했으면 "판정 못 함". 다시 돌린 점검의 띠는 원래 점검이 판단 보류나 실패였으면 "원래 점검은 끝내지 못했고, 이번에는 판정까지 갔습니다".
- 제안과 실제 변경의 차이 — 점검 문서는 2-1에서 "설치 뒤 첫 시작 때 이미지를 미리 받아 두는 것"도 방법으로 적었으나 넣지 않았다(시작이 느려지고 오프라인에서 시작을 막을 수 있어 따로 정할 일이다). 5-1에서 종료 코드는 바꾸지 않았다(아래 판정 영향 참고).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 클라우드 컨테이너에서 `backend/gradlew test` 통과, `runner/gradlew test` 통과(새 `DockerPrepareTest` 3건: 가짜 docker 명령으로 꺼짐과 429를 흉내), `server/gradlew test` 196건 중 실패 0, 건너뜀 2(새 `CliCheckReportTest` 5건, `GuidesTest` 포함), `web`: `tsc -b` 종료 0, `npm run fixtures` 뒤 `vitest run` 126건 통과(새 `result-honesty.test.tsx` 9건). 확인하지 못한 것: 진짜 Docker에서 429를 다시 내 보는 것, 실제 저장소로 화면을 눌러 보는 것, 윈도우와 맥. 화면 캡처 없음(필요한 화면: 재고 예제에서 합친 결과만 팀 테스트가 실패하는 점검의 결과 화면, 이미지가 없는 PC에서 인터넷을 끊고 돌린 점검의 결과 화면).
- 평가 스냅샷에 미치는 영향 — **판정 결과(outcome)와 위반 목록, 분류는 바꾸지 않았다.** 바뀐 것은 판정 보류의 이유 글자뿐이다. (1) runner: 이미지를 받지 못한 판정 보류의 이유가 `ISOLATION_UNAVAILABLE`에서 `IMAGE_UNAVAILABLE`로 바뀐다. 결과는 전과 같이 INCONCLUSIVE다. (2) backend: 직접 등록한 프로젝트(custom)의 `OBSERVATION_INVALID(...)` 괄호 안 설명이 길어진다. 공지(`NoticeJudge`)와 예약(`BookingJudge`) 판정 코드는 건드리지 않았다. 2026-12-18 평가 20건은 공지와 예약이고 판정 보류가 0건이었으므로 다시 돌려도 같은 표가 나와야 하지만, runner와 backend 소스가 바뀌었으므로 다시 돌려 확인한 것은 아니다. 팀 테스트 실패는 여전히 판정에 쓰지 않는다. 화면과 터미널의 문장만 달라지고 `check`의 종료 코드는 0 그대로다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## DECISIONS.md에 추가

- 2026-12-22 합친 결과에서만 팀 테스트가 실패한 통과를 판정으로 올리지 않고 문장과 경고로만 알린다. 이유: 팀 테스트를 판정에 넣으면 12/18 평가의 판정 기준이 달라진다. 판정은 사람이 승인한 규칙만 본다는 원칙을 지키되, 초록 "문제 없음"이 그 실패를 가리지 않게 한다. 터미널 `check`의 종료 코드도 0 그대로다(CI에서 이 경우를 실패로 다루고 싶다는 요구가 생기면 선택 옵션으로 더한다). 검토 대기(김수빈).
- 2026-12-22 판정 보류 이유 코드에 `IMAGE_UNAVAILABLE`을 더한다. Docker가 꺼진 것과 사용자가 할 일이 달라서다. 예전 기록의 `ISOLATION_UNAVAILABLE`은 그대로 읽힌다.

## STATUS.md에 추가

### 2026-12-22 (사용성 점검 묶음 5, 2: 결과 화면과 실패 원인) / Claude Code

- 변경 파일 — `runner/.../Isolation.java`, `FourVersionRunner.java`, `Smoke.java`, `DockerPrepareTest.java`, `backend/.../RuleChecker.java`, `CustomJudgeTest.java`, `server/.../Cli.java`, `guides.json`, `CliCheckReportTest.java`, `server/API.md`, `web/src/model/labels.ts`, `story.ts`, `questions.ts`, `web/src/api/types.ts`, `web/src/screens/RunCompare.tsx`, `custom.tsx`, `result-honesty.test.tsx`, `web/src/index.css`, `README.md`, `README.ko.md`.
- 한 것 — 5-1, 5-2, 5-7, 2-1, 2-3.
- 남은 것 — 묶음 5의 5-3(진행 단계와 취소), 5-4(모두 점검), 5-5(대기 항목 취소), 5-6(이력 지우기), 묶음 2의 2-2(하위 폴더 프로젝트). 진짜 Docker와 실제 저장소로 화면 확인.
