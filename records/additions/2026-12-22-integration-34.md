# 통합 34차: PR 48·49 뒤 정리, PR 46·51 맥 로컬 확인 (2026-12-22, INTEG-29)

## STATUS.md에 추가

### 2026-12-22 통합 34차 (INTEG-29) / Claude Code, 조율 담당 전달 / 기준: main `9a4010f`(PR 48 병합)

CI 미실행(Actions 사용량), 맥 로컬 확인. 01:03 KST쯤부터 GitHub Actions 작업이 사용량 한도로 시작되지 못한다. 실패한 작업을 다시 돌리거나 한도·결제를 바꾸지 않았다.

- PR 49(`fix(packaging)`, 맥과 리눅스에서 Git이 없으면 켜지 않고 이유를 말한다) — 병합 커밋 `4ff6953`(head `e5cbd67`).
- PR 48(`feat(repo)`, Action이 릴리스 묶음으로 설치하고 PR에 요약을 남긴다) — 병합 커밋 `9a4010f`. Actions가 멈춘 뒤 병합해서 GitHub에서 한 번도 돌지 않은 것이 둘 있다. (1) `pull_request_target`에서 멈추는 새 단계(`ba36df7`), (2) 쓰는 action을 커밋 ID로 고정한 것. 실제 워크플로에서 돌았을 때 막거나 통과하는지는 확인하지 못했다. 또 `actions/setup-java` v4를 고정한 커밋의 제목이 폐기 예고였다. 다음 판으로 옮길지는 정하지 않았다.
- 디스크 정리 — 여유가 1.9GB에서 4.1GB로 늘었다. 지운 것: 지난 테스트가 남긴 임시 MergeGuard 테스트 폴더 212개(267MB), `~/.gradle`의 Gradle 8.13과 9.2.0 wrapper·캐시, 옛 daemon 로그. 목록은 이 맥의 임시 폴더에만 있다(저장소에 넣지 않음).
- PR 46(`feat(web)`, 연결 화면을 무료 모델 버튼 하나로 시작, head `35a471e`) — 맥 로컬 확인.
  - `server`: `./gradlew cleanTest test`. 첫 실행은 01:20 KST에 Gradle 데몬과 테스트 JVM이 바깥에서 종료 신호를 받아 끊겼다(데몬 로그 "Shutdown in progress", 끊기기 전까지 139건 통과, 실패 0). 같은 맥의 다른 작업이 데몬을 정리한 것으로 보인다. `./gradlew cleanTest test --no-daemon`으로 다시 돌려 통과했다: 22개 클래스 140건, 실패 0, 건너뜀 1.
  - `web`: `npm ci` 뒤 `npm run fixtures && npm test`(Node 22.23.3). 13개 파일 107건 통과.
  - 재시작할 때 실행기(Ollama)를 다시 켜는 것을 끄는 방법은 둘이다. (1) 화면의 "연결 해제"(`DELETE /api/ai`)로 저장된 AI 설정을 지우면 다음에 켤 때 다시 켜지 않는다. `LocalModel.resume()`은 설정이 `local`이고 관리하는 Ollama 주소를 가리킬 때만 켠다. (2) `mergeguard.local-runtime=off`(시작 옵션 `--mergeguard.local-runtime=off` 또는 환경 변수 `MERGEGUARD_LOCAL_RUNTIME=off`)로 설치본의 실행기 관리를 통째로 끈다. 둘 다 README, INSTALL, API 문서에 적혀 있지 않다. 연결 해제는 지금 도는 Ollama를 바로 멈추지 않고 서버가 꺼질 때 멈춘다.
  - 병합: 하지 않았다(병합 대기). 아래 "사람이 확인할 판단"을 본다.
- PR 51(`docs(docs)`, 영어 README, 데모 GIF, 공개 데모 기록 고르기, head `815ad42`) — 맥 로컬 확인과 diff 검토.
  - GIF: 960×600, 84장, 2.4MB. 브라우저의 `ImageDecoder`로 장마다 풀어 화면이 크게 바뀌는 장을 모두 보았다(나머지는 커서, 회전 표시, 스크롤 겹침만 다르다). 개인 경로, 계정 이름, 이메일, 호스트 이름, 토큰, 다른 프로젝트 이름은 보이지 않았다. 첫 장은 앞선 녹화에서 남은 "판단 보류" 실행을 보여 준다. `tools/demo/README.md`의 "작업 폴더가 새것이어야 '아직 점검한 적이 없습니다'에서 시작한다"와 다르다.
  - README: 한국어 `README.ko.md`는 main의 README에 언어 링크 한 줄만 더한 것이다. 영어 README의 내용(설치 조건, Action 입력과 `pull_request_target` 거절, 예제 두 개, AI 연결, 범위)이 한국어 README, `action.yml`과 맞았다. 실제 GitHub 로그인, 유료 AI 호출, 윈도우 실기기를 확인한 것처럼 쓴 곳은 없다. 평가 숫자는 두 README 어디에도 없다.
  - Pages: 트리거는 `push`(main)·`pull_request`·`workflow_dispatch`이고 `pull_request_target`은 없다. 빌드 권한은 `contents: read`, 배포만 `pages: write`·`id-token: write`이며 `PAGES_DEPLOY` 변수가 `true`일 때만 돈다. `VITE_API_MODE=fixtures`로 고른 기록만 쓴다.
  - `web`(Node 22.23.3): `node scripts/sync-fixtures.mjs ../runs --only demo-runs.txt`는 9건. `VITE_API_MODE=fixtures npm run build` 통과, 결과물 884KB, 워크플로와 같은 개인 경로 검사 통과. 목록에 없는 ID를 주면 1, `--only` 뒤가 비면 64로 끝난다. `npm run fixtures && npm test`는 13개 파일 105건 통과.
  - 병합: 하지 않았다(병합 대기).
  - PR 46과 PR 51은 둘 다 `README.md`의 "연결"과 무료 모델 문단을 고친다. PR 51이 먼저 들어가면 그 문단은 `README.ko.md`로 옮겨지므로, PR 46은 그쪽과 영어 README의 "Your own AI" 줄을 함께 고쳐야 한다. 반대 순서면 PR 51이 PR 46의 문단을 `README.ko.md`로 옮기고 영어로도 옮겨야 한다.
- 로그는 이 맥의 임시 폴더에만 있다(저장소에 넣지 않음).
- 사람이 확인할 판단 — PR 46·51의 병합. 이 세션은 김수빈의 밤사이 지시 원문을 직접 받지 못하고 조율 담당의 전달만 받아서 병합하지 않았다. PR 46을 병합해도 된다는 것은 조율 담당의 판단이다(김수빈의 12-21 방향 "AI가 전혀 없는 사용자도 모든 기능", 사용자가 눌러야 받고 sha256을 고정한 Ollama). Actions 사용량 한도(유료 결정)와 조직에 예제 저장소를 만들지는 아침에 묻는다.
- 다음 작업 하나 — 김수빈이 병합을 정하면 PR 46·51을 차례로 합치고, 두 번째 PR에서 README 두 개를 맞춘다.

## AI_LOG.md에 추가

## 2026-12-22 INTEG-29 PR 48·49 뒤 정리, PR 46·51 맥 로컬 확인 김수빈(요청)

- 해결하려던 문제와 기존 동작: Actions가 사용량 한도로 멈춘 뒤에도 올라온 PR을 확인해야 했다. 검사는 맥에서 직접 돌린다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`, `git`, Gradle 9.9.4, Node 22.23.3, 브라우저의 `ImageDecoder`(GIF 장 보기).
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — PR 46은 맥 로컬 테스트 뒤 판단, PR 51은 GIF·문서·Pages 검토, 통합 34차 기록, mg-sync 갱신. 김수빈 "지금 돌고 있는 작업들도 중간에 변경하자"(12-22 01:16 KST쯤, 조율 담당에 따르면 모델을 바꾸자는 뜻이고 할 일은 그대로).
- AI가 제안한 구조·코드·테스트·문서: 이 기록뿐이다. 코드는 바꾸지 않았다.
- 검토 결과: STATUS.md 통합 34차에 적었다. PR 46·51 모두 막는 점은 없었다.
- 채택·수정·기각·검토 대기: PR 46·51 병합은 검토 대기(김수빈).
- 사람이 실제로 확인한 내용과 수정한 내용: 없음. 김수빈은 자는 중이었다.
- 발생한 오류와 해결 과정: PR 46의 server 테스트 첫 실행이 바깥의 종료 신호로 끊겼고 `--no-daemon`으로 다시 돌려 통과했다.
- 변경 전후에 실행한 테스트와 실제 결과: PR 46 server 140건(건너뜀 1), web 107건. PR 51 web 105건, fixtures 빌드와 개인 경로 검사 통과. 모두 맥 로컬이고 CI는 돌지 않았다.
- 증거 파일 또는 커밋 ID: PR 46 head `35a471e`, PR 51 head `815ad42`, main `9a4010f`.
- 다음 작업: PR 46·51의 병합 판단을 받는다.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)
