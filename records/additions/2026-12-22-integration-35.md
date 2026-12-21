# 통합 35차: 공개 저장소의 PR #2~#7 병합과 8080 데모 재빌드 (2026-12-22, INTEG-30)

## STATUS.md에 추가

### 2026-12-22 통합 35차 (INTEG-30) / Claude Code, 조율 담당 전달 / 기준: main `902c213`(PR #7 병합)

공개 저장소로 옮긴 뒤 처음 통합한 차례다. CI가 다시 돌아서 PR마다 CI 통과를 확인하고 병합했다. 실패해 다시 돌린 작업은 없다. 각 PR head에서 `tools/check_public.sh` 종료 0.

| PR | 내용 | 병합 커밋 |
|---|---|---|
| #4 | 첫 실행 안내의 로그인 문구와 무료 모델 예외 | `e7a6c6c` |
| #2 | 오류 안내의 포트를 켜려던 포트·화면이 열린 포트로 채움 | `080e87c` |
| #3 | 합친 버전을 "합친 결과"로 부름 | `7f92f31` |
| #5 | AI 없이 화면에서 연결 파일 쓰기 | `df7f770` |
| #6 | AI 없이 화면에서 한 브랜치로 연결 시험 | `87fe796` |
| #7 | AI 없이 양식으로 규칙 초안 넣기 | `902c213` |

- #5 → #6 → #7은 쌓인 PR이라 하나를 넣을 때마다 다음 PR의 기준을 main으로 바꿨다. 충돌은 없었다. 병합 뒤 main `902c213`의 ci, pages, main 직접 푸시 감시 모두 통과.
- 검토 메모
  - #2: 포트는 터미널 오류에서 `--server.port`, 시스템 속성, `SERVER_PORT` 순서로, 화면에서는 열린 주소의 포트로 채운다. 숫자가 아니면 8080. 채우지 않은 `{port}`가 화면에 남지 않는 테스트가 있다.
  - #6: `POST /api/projects/{id}/trial`은 `screenOnly`(Origin이 없어도 거절)이고 약한 격리 확인, 브랜치 목록 확인, 뼈대·형식 검사를 거친다. 지금 연결 파일이 승인 전 AI 초안이어도 사람이 화면에서 누르면 그 파일로 한 브랜치를 띄운다. 자동 준비, `mergeguard try`와 같은 동작이고 네 버전 점검에는 쓰이지 않는다.
  - #7: 양식으로 넣은 규칙은 `pending` 초안이고 승인은 따로 한다.
- #5 검토 의견(후속) — `POST /api/projects/{id}/adapter`는 `SameOrigin.check`를 써서 다른 사이트의 Origin은 403이지만 Origin이 없는 요청은 통과시키고, 저장한 파일을 `source: human`으로 둔다. 확인한 것:
  - MCP 도구(`propose_adapter` 등)와 연결한 AI의 자동 준비에는 이 주소나 `CustomProjects.saveAdapter`를 부르는 경로가 없다. `saveAdapter`를 부르는 곳은 이 컨트롤러뿐이다. AI 쪽 초안은 지금처럼 `propose_adapter` → 사람 승인을 거친다.
  - 다만 셸이나 HTTP를 직접 부를 수 있는 로컬 프로세스(예: 명령 실행 권한을 받은 AI 도구)는 Origin 없이 이 주소를 불러 "사람이 쓴 것"으로 저장할 수 있다. 이것은 이 PR이 새로 연 길이 아니다. 같은 프로세스는 이미 `adapter.json`을 직접 고칠 수 있고(그것도 human), 연결 파일 승인(`adapter/decision`)은 같은 `check`, 규칙 승인(`rules/{ruleId}/decision`)은 Origin 검사가 없다. 규칙 승인은 터미널의 `mergeguard approve-rule`이 Origin 없이 부르는 것이 정상 경로다. 지금 구조에서 "사람"의 경계는 서버가 아니라 AI 도구의 명령 실행 승인에 있다.
  - 판단: 이 주소를 부르는 터미널 명령이 없고 화면의 fetch POST는 늘 Origin을 보내므로, #6처럼 `screenOnly`로 바꿔도 깨지는 사용처가 없고 "화면에서 쓴 것"이라는 뜻과도 맞는다. 막는 점은 아니어서 병합했고, `screenOnly`로 바꾸는 것은 후속 PR로 맡긴다(조율 담당 전달).
- 8080 데모 재빌드 — 소스 폴더를 새 히스토리의 main `902c213`으로 fast-forward(추적 파일 변경 없음) → 돌던 서버를 정상 종료(2초 만에 포트가 빔) → 다른 Gradle 빌드가 없는 것을 확인하고 `./gradlew bootJar --no-daemon` → `MERGEGUARD_JAR`를 지정해 `bin/mergeguard start --no-open`을 nohup·stdin `/dev/null`로 떼어 띄움.
  - 결과: 새 프로세스 PID 78094, `GET /api/system`의 `api`는 1.9. jar 21,866,943바이트, sha256 `4a8080f621d8f6cabc6c28db3acb4c761c76cc038bd028ba48ae0ec69fd5b5ba`. `GET /api/ai/local`은 `canInstall: false`이고 로그에 Ollama를 받는 줄이 없다.
  - 예제: 알림 `R20261221-181957-b7c1`(feature/department + feature/keyword, notice-overlap) VIOLATION, MERGE_ONLY 8건. 예약 `R20261221-181957-7449`(feature/extend + feature/book, booking-overlap) VIOLATION, MERGE_ONLY 3건.
- 사람이 확인할 판단 — 없음(#5 후속은 조율 담당이 맡김).

## AI_LOG.md에 추가

## 2026-12-22 INTEG-30 공개 저장소 PR #2~#7 병합, 8080 재빌드 김수빈(밤사이 지시)

- 해결하려던 문제와 기존 동작: 공개 전환 뒤 올라온 PR 여섯 개가 병합 대기였고, 8080 데모가 그 전 main이었다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`, `git`, Gradle(`--no-daemon`), GitHub Actions.
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — CI 통과를 보고 병합, 안전 관문(사람 승인, 약한 격리 확인, Host/Origin 검사) 약화 여부 확인, 모두 병합한 뒤 8080 재빌드. 김수빈 12-21 13:22 KST "ㄱㄱ"(테스트를 통과한 기능 PR은 통합 담당이 확인한 뒤 병합).
- AI가 제안한 구조·코드·테스트·문서: 이 기록과 #5 검토 의견.
- 검토 결과: STATUS.md 통합 35차에 적었다.
- 채택·수정·기각·검토 대기: 여섯 PR 병합. #5의 `screenOnly` 전환은 후속.
- 사람이 실제로 확인한 내용과 수정한 내용: 없음.
- 발생한 오류와 해결 과정: 없음.
- 변경 전후에 실행한 테스트와 실제 결과: PR마다 GitHub Actions 전부 통과(윈도우 설치부터 점검까지, 무료 모델 자동 준비 포함), main `902c213` CI 통과, 8080 예제 두 건.
- 증거 파일 또는 커밋 ID: 위 병합 커밋, 실행 `R20261221-181957-b7c1`, `R20261221-181957-7449`.
- 다음 작업: #5 저장 주소를 `screenOnly`로.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)
