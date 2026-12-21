# 통합 36차: PR #9·#10·#11 병합(손으로 쓰는 주소와 승인 표), 8080 재빌드, 임시 서버로 승인 확인 (2026-12-22, INTEG-31)

## STATUS.md에 추가

### 2026-12-22 통합 36차 (INTEG-31) / Claude Code, 조율 담당 전달 / 기준: main `14f374a`(PR #10 병합)

| PR | 내용 | 병합 커밋 |
|---|---|---|
| #9 | 연결 파일 저장(`POST /projects/{id}/adapter`)과 규칙 초안(`POST /projects/{id}/rules`)을 `screenOnly`로: Origin이 없으면 403 | `e8661e5` |
| #10 | 승인·거절 주소 세 곳에 승인 표(`X-MergeGuard-Approval`)를 받음. 표가 없으면 화면(같은 Origin)에서 온 것만 받음 | `14f374a` |
| #11 | AI 없이 처음부터 점검까지 CI에서 돌리는 `noai-e2e` 워크플로 | `0a7a76e` |

- #9 CI 모두 통과. 터미널 명령과 MCP는 이 두 주소를 부르지 않는다(CLI가 HTTP로 부르는 것은 `/api/runs`와 결정 주소뿐).
- #10 검토 메모
  - 표는 SecureRandom 32바이트(base64url). 서버가 켤 때마다 새로 만들고, 데이터 폴더의 `approval-token`에 임시 파일 → 원자적 이동으로 쓴다. POSIX에서는 0600, 윈도우는 사용자 폴더 권한에 기댄다.
  - 비교는 `MessageDigest.isEqual`(일정 시간). 서버 로그, CLI 출력, Actions 로그에 값이 나오지 않는다(action.yml 단계는 `set -euo pipefail`이고 `set -x`가 없으며, 표가 있을 때만 헤더를 붙인다). CLI는 파일을 못 읽으면 값이 아니라 파일 경로를 안내하고 1로 끝난다.
  - 데이터 폴더는 이미 `.gitignore`에 있다. PR head에서 `tools/check_public.sh` 종료 0.
  - 호환: 액션은 기본으로 자기 ref의 VERSION과 같은 서버를 받으므로 짝이 맞는다. `version` 입력으로 다른 판을 고른 경우에만 옛 액션 + 새 서버가 결정 주소에서 403을 받는다.
  - CI: "PR에서 쓰는 경로"는 처음에 #9 병합으로 지워진 원래 기준 브랜치를 찾아 실패했다. 다시 돌려도 같은 이벤트를 쓰므로 같았다. PR 담당 스레드가 main을 합친 커밋(`03a25f9`)을 올린 뒤 새 실행에서 통과. "예제 저장소 점검 (release)"는 `release not found`로 실패: 새 공개 저장소에 Release가 아직 없어서이고 #10과 무관하다(조율 담당 판단에 따라 이 하나만 빨간 상태로 병합). 나머지(윈도우 설치부터 점검까지, 예제 저장소 점검 source, server, web 등) 통과. `03a25f9`와 리뷰한 `5e97fed`의 차이는 main에서 온 기록 파일 하나뿐.
- 8080 데모 재빌드 — 소스 폴더를 `14f374a`로 fast-forward(추적 파일 변경 없음) → 다른 Gradle 빌드가 없는 것을 확인하고 `./gradlew bootJar --no-daemon` → 돌던 서버를 정상 종료 → `bin/mergeguard start --no-open`을 nohup으로 띄움.
  - 결과: `GET /api/system`의 `api` 1.9, jar 21,870,530바이트, sha256 `0466c421994f37b8ebbcd29d0added1b9a25c343ec7be9903576220929d507ba`. `GET /api/ai/local`은 `canInstall: false`, 로그에 Ollama 줄 없음. 데이터 폴더의 `approval-token`은 `-rw-------`.
  - 예제: 알림 `R20261221-185113-5b6d` VIOLATION, MERGE_ONLY 8건. 예약 `R20261221-185114-5502` VIOLATION, MERGE_ONLY 3건.
- 임시 서버로 승인 확인 — 같은 jar를 8095 포트, 맥 임시 폴더의 데이터·프로젝트 폴더(stockroom 복사본)로 띄움.
  - `mergeguard draft-rule stockroom rule.json`(임시 규칙 `TMP_STOCK_MAX`) 종료 0, 초안 `pending`.
  - Origin 없는 curl로 결정 주소 → 403 `APPROVAL_NOT_FROM_PERSON`. 틀린 표 → 403.
  - 터미널이 아닌 곳(stdin `/dev/null`)에서 `approve-rule` → 77로 끝나고 안내만 나옴.
  - 의사 터미널(expect)에서 `approve-rule stockroom TMP_STOCK_MAX` → 이름·메모·yes 입력 뒤 "기록했습니다", 종료 0. 규칙은 `adopted`, `via: terminal`.
  - 서버 로그에 표 값이 나오지 않음. 확인 뒤 임시 서버를 끄고 임시 폴더를 지웠다. 실제 stockroom 규칙 파일은 바뀌지 않았다.
- PR #11(AI 없이 처음부터 실제 점검까지를 CI에서 돌리는 `noai-e2e` 워크플로) 병합 `0a7a76e`. 첫 실행이 #10을 넣은 main(`14f374a`)과 합친 커밋에서 돌았으므로 승인 표가 들어간 뒤에도 화면 경로(Origin을 붙인 규칙 승인)가 그대로 되는 것을 확인한 셈이다.
  - 결과: stockroom `R20261221-184423-27db` done, VIOLATION(`STOCK_NOT_ABOVE_INITIAL`). spring-petclinic은 실제 GitHub에서 받아 뼈대 거절, Origin 없는 저장 403, 사람이 쓴 연결 파일, main 연결 시험까지 통과. 워크플로 전체 약 4분.
  - 확인한 것: 트리거는 `pull_request`(paths 필터)·main push·수동 실행이고 `pull_request_target`은 없다. 권한은 `contents: read`, 비밀값을 쓰지 않는다. stockroom은 우리 합성 예제(`lab/stockroom-src`)이고 러너에서 만든 사본을 `insteadOf`로 받는다. 기존 워크플로는 건드리지 않는 새 파일이다. README에는 워크플로 목록이 없어 고칠 곳이 없다.
  - 후속(막는 점 아님): spring-petclinic을 고정 커밋이 아니라 그때의 main으로 받는다. `continue-on-error`라 PR을 막지 않고 Docker 격리에서 돌며 토큰은 읽기 전용이지만, 고정 SHA로 받고 `actions/checkout`에 `persist-credentials: false`를 주면 더 좁아진다. PR #11의 기록 파일에는 실행 결과가 아직 비어 있어 이 기록에 적었다.
- 사람이 확인할 판단 — 새 공개 저장소에 첫 Release를 만들지(만들기 전까지 "예제 저장소 점검 (release)"는 계속 실패한다). 태그·Release는 김수빈 몫.

## AI_LOG.md에 추가

## 2026-12-22 INTEG-31 PR #9·#10 병합, 8080 재빌드, 승인 표 확인 김수빈(밤사이 지시)

- 해결하려던 문제와 기존 동작: 손으로 쓰는 저장 주소가 Origin 없는 요청을 받았고, 승인·거절 주소는 Origin 없는 요청을 사람으로 보았다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`, `git`, Gradle(`--no-daemon`), `curl`, `expect`, GitHub Actions.
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — #9, #10을 CI 초록 뒤 병합. #10은 표 생성·권한·비교·로그 노출·호환을 확인하고 의심되면 병합하지 말고 보고. 병합 뒤 8080 재빌드, 임시 서버로 approve-rule 확인, 기록 PR. 김수빈 12-21 13:22 KST "ㄱㄱ"(테스트를 통과한 기능 PR은 통합 담당이 확인한 뒤 병합).
- AI가 제안한 구조·코드·테스트·문서: 이 기록과 #10 검토 메모.
- 검토 결과: STATUS.md 통합 36차에 적었다.
- 채택·수정·기각·검토 대기: 세 PR 병합.
- 사람이 실제로 확인한 내용과 수정한 내용: 없음.
- 발생한 오류와 해결 과정: #10의 "PR에서 쓰는 경로"가 지워진 기준 브랜치 때문에 실패 → main을 합친 새 커밋으로 다시 돌아 통과. release 점검은 Release가 없어 실패(환경).
- 변경 전후에 실행한 테스트와 실제 결과: PR CI(위), 8080 예제 두 건, 8095 임시 서버 확인 네 가지.
- 증거 파일 또는 커밋 ID: `e8661e5`, `14f374a`, `0a7a76e`, noai-e2e 실행 `R20261221-184423-27db`, 실행 `R20261221-185113-5b6d`, `R20261221-185114-5502`.
- 다음 작업: 첫 Release(김수빈 판단), noai-e2e의 petclinic 고정 SHA.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)
