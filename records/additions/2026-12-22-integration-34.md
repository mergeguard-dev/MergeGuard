# 통합 34차: PR 48·49 뒤 정리, PR 46·51·52·53·54·56·57 맥 로컬 확인 (2026-12-22, INTEG-29)

## STATUS.md에 추가

### 2026-12-22 통합 34차 (INTEG-29) / Claude Code, 조율 담당 전달 / 기준: main `9a4010f`(PR 48 병합)

CI 미실행(Actions 사용량), 맥 로컬 확인. 01:03 KST쯤부터 GitHub Actions 작업이 사용량 한도로 시작되지 못한다. 실패한 작업을 다시 돌리거나 한도·결제를 바꾸지 않았다.

- PR 49(`fix(packaging)`, 맥과 리눅스에서 Git이 없으면 켜지 않고 이유를 말한다) — 병합 커밋 `4ff6953`(head `e5cbd67`).
- PR 48(`feat(repo)`, Action이 릴리스 묶음으로 설치하고 PR에 요약을 남긴다) — 병합 커밋 `9a4010f`. Actions가 멈춘 뒤 병합해서 GitHub에서 한 번도 돌지 않은 것이 둘 있다. (1) `pull_request_target`에서 멈추는 새 단계(`ba36df7`), (2) 쓰는 action을 커밋 ID로 고정한 것. 실제 워크플로에서 돌았을 때 막거나 통과하는지는 확인하지 못했다. 또 `actions/setup-java` v4를 고정한 커밋의 제목이 폐기 예고였다. 다음 판으로 옮길지는 정하지 않았다.
- 디스크 정리 — 여유가 1.9GB에서 4.1GB로 늘었다. 지운 것: 지난 테스트가 남긴 임시 MergeGuard 테스트 폴더 212개(267MB), `~/.gradle`의 Gradle 8.13과 9.2.0 wrapper·캐시, 옛 daemon 로그. 목록은 이 맥의 임시 폴더에만 있다(저장소에 넣지 않음).
- PR 46(`feat(web)`, 연결 화면을 무료 모델 버튼 하나로 시작, head `35a471e`) — 맥 로컬 확인.
  - `server`: `./gradlew cleanTest test`. 첫 실행은 01:20 KST에 Gradle 데몬과 테스트 JVM이 바깥에서 종료 신호를 받아 끊겼다(데몬 로그 "Shutdown in progress", 끊기기 전까지 139건 통과, 실패 0). 원인은 같은 맥의 다른 작업 스레드가 빌드 뒤 Gradle 데몬을 끈 것이었다(조율 담당 전달, 그 스레드는 이제 끄지 않는다). `./gradlew cleanTest test --no-daemon`으로 다시 돌려 통과했다: 22개 클래스 140건, 실패 0, 건너뜀 1.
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
- PR 51 새 head `3880aee` — GIF를 새 작업 폴더에서 다시 찍었다. 960×600, 107장, 29.6초, 2.8MB(PR 글과 같다). 화면이 크게 바뀌는 장을 모두 보았고 개인 경로, 계정 이름, 이메일, 호스트 이름, 토큰은 보이지 않았다. 첫 장은 "아직 점검한 적이 없습니다", 끝은 판정 화면 맨 위다. `815ad42` 뒤로 바뀐 것은 GIF, `tools/demo/`, 기록, main을 합친 것뿐이고 web은 그대로라 위의 web 결과가 그대로 맞다.
- PR 52(`chore(server)`, Anthropic SDK를 빼고 직접 부른다, head `3e32633`) — 맥 로컬 확인과 diff 검토.
  - 부르는 방식: JDK `HttpClient`로 `https://api.anthropic.com/v1/messages`에 `x-api-key`, `anthropic-version: 2023-06-01` 헤더를 붙여 보낸다. 주소는 고정이고 바꾸는 것은 테스트용 설정 `mergeguard.anthropic-base-url`뿐이라 사용자의 다른 서비스 주소로 Anthropic 키가 가지 않는다. 키 저장(`AiSettings`)은 바뀌지 않았다. 오류 글은 `scrub`을 거치고 연결 실패 글에는 호스트 이름만 싣는다. 401은 다시 보내지 않고, 429와 5xx와 끊긴 연결은 두 번까지 다시 보낸다. 답을 기다리다 시간이 넘은 요청은 다시 보내지 않는다.
  - 테스트: 지운 테스트는 없다. `AiClientAnthropicTest` 7건을 더했고(가짜 서버로 헤더, 대체 응답 설정과 400 뒤 재전송, 거절, 401, 재시도, 오류 글의 키 지우기) `ConnectTest` 1건은 SDK 대신 `x-api-key`를 확인하게 고쳤다. 140건과 136건의 차이는 PR 46이 더한 테스트 때문이다(PR 52는 main 기준).
  - `server`: `./gradlew cleanTest test --no-daemon` 통과, 21개 클래스 136건, 실패 0, 건너뜀 1.
  - `./gradlew bootJar --no-daemon`으로 만든 `mergeguard-server.jar`는 21.8MB(21,844,286바이트). `java packaging/ThirdPartyNotices.java <그 jar> <빈 폴더>`는 종료 코드 0, 라이브러리 38개, "표시 없음" 0건, Kotlin·OkHttp·Okio·OpenTelemetry·anthropic 없음. 실행기 `runner/lib`는 넣지 않았다(이 PR이 바꾸지 않음). release의 bundle 검사는 jar 크기나 파일 개수를 고정값으로 보지 않는다. 묶음 전체 만들기(`build-dist.sh`)와 release 검사는 돌리지 않았다.
  - 실제 Anthropic 호출 미확인(유료라 시험하지 않음).
- PR 53(`fix(web)`, 최근 점검 그림의 라벨 접힘, head `c9a8c5b`) — `web/src/index.css` 14줄과 기록뿐이다. 고친 규칙이 쓰는 `container: graph`와 `has-fixed`, `graph-compact` 클래스가 실제로 있다. `npm run fixtures && npm test` 13개 파일 105건 통과. 화면을 눈으로 확인하지는 않았다. README에 닿는 변경은 없다.
- PR 54(`docs(packaging)`, 실제 윈도우 PC 설치 확인, head `078f84e`) — CI 미실행(Actions 사용량), 문서 diff 검토. `packaging/INSTALL.md` 한 문장과 기록뿐이다. 개인 경로, 계정 이름, 호스트 이름, 이메일은 없다. 근거는 main의 기록(STATUS의 AUDIT-06 항목, AI_LOG)에 이미 적힌 "윈도우 10 PC, 명령 프롬프트, OneDrive 바탕 화면의 한글 경로, 설치와 Java 받기 성공"이다. 김수빈이 붙여 준 터미널 출력 원문은 이 세션에 오지 않아 직접 보지 못했다. README의 윈도우 문장과 어긋나지 않는다.
- PR 56(`feat(server)`, 연결을 끊으면 직접 켠 실행기도 끈다, head `52f3723`, 기준 `feature/web-ai-connect`) — 끄는 것은 `OllamaRuntime`이 `ProcessBuilder`로 직접 시작해 들고 있는 `Process`와 그 자식뿐이다. 이름으로 프로세스를 찾아 끄는 코드는 없다. 문서(README, INSTALL, API)의 두 방법(연결 해제, `local-runtime=off`)이 코드와 맞는다. 받거나 켜는 중에 연결을 끊으면 실행기는 그대로 두고, 받기가 끝난 뒤에도 서버가 꺼질 때까지 켜져 있다. `server`: `./gradlew cleanTest test --no-daemon` 통과, 22개 클래스 141건, 실패 0, 건너뜀 1. API.md 한 줄에 마침표가 빠졌다("묻지 않는다) 설치본에서").
- PR 57(`feat(server)`, 실행기를 받다가 끊기면 받은 데부터 잇는다, head `4f72e8f`, 기준 PR 56의 브랜치) — 이어 받을 때 받은 부분을 믿지 않는다. 다 받은 뒤 파일 전체의 sha256을 고정값과 대조하고, 다르면 지우고 멈춘다. 부분 파일은 `data/ollama/download-<판>.part`로 이름이 고정이라 설치 폴더 밖으로 나가지 않고, 풀기가 끝나면 지운다. 서버가 `Range`를 받지 않으면(200) 처음부터 다시 받는다. 4xx는 다시 시도하지 않고, 그 밖의 끊김은 한 번 누를 때 네 번까지 잇는다. 리다이렉트는 `Redirect.NORMAL`이라 출처가 바뀌어도 따라가지만, 전체 sha256 대조가 섞인 파일을 막는다. 디스크가 차서 쓰기가 실패하면 부분 파일은 다음에 잇도록 남는다(지우지 않는다). 받기 전 공간 확인(`LOCAL_MODEL_NO_SPACE`)은 PR 46의 것이 그대로다. `server`: `./gradlew cleanTest test --no-daemon` 통과, 22개 클래스 144건, 실패 0, 건너뜀 1(새 테스트 3건: 끊기면 잇기, 다음 누름에 잇기, Range를 받지 않으면 처음부터).
- 다른 스레드 보고(직접 확인한 값 아님): main `9a4010f`에서 맥 로컬로 backend 114, runner 40, inputgen 44, server 130 통과.
- 병합 순서 제안 — 51 → 46(46의 `README.md` 변경은 `README.ko.md`로 옮긴다) → 56 → 57 → 52 → 53 → 54 → 이 기록. 하나를 합칠 때마다 다음 PR의 기준 브랜치를 main으로 바꾼다. 56과 57의 README 변경도 `README.ko.md`로 옮겨야 한다.
- 로그는 이 맥의 임시 폴더에만 있다(저장소에 넣지 않음).
- 사람이 확인할 판단 — PR 46·51·52·53·54·56·57의 병합. 이 세션은 김수빈의 밤사이 지시 원문을 직접 받지 못하고 조율 담당의 전달만 받아서 병합하지 않았다. PR 46을 병합해도 된다는 것은 조율 담당의 판단이다(김수빈의 12-21 방향 "AI가 전혀 없는 사용자도 모든 기능", 사용자가 눌러야 받고 sha256을 고정한 Ollama). Actions 사용량 한도(유료 결정)와 조직에 예제 저장소를 만들지는 아침에 묻는다.
- 다음 작업 하나 — 김수빈이 병합을 정하면 위 순서로 합친다.

### 2026-12-22 통합 34차 병합 (INTEG-29 후속) / Claude Code, 조율 담당 전달 / 기준: main `c437681`(PR 55 병합)

CI 미실행(Actions 사용량), 맥 로컬 확인. 김수빈의 밤사이 지시(12-22 00:43 KST, 꼭 허락이 필요한 일만 아침에 묻고 나머지는 진행)를 조율 담당이 전달해 위 PR들과 PR 58을 병합했다. 방식은 모두 merge commit이고, 병합 직전 head가 검토한 값과 같은지 확인했다(`--match-head-commit`).

| PR | 병합 커밋 | 병합한 head | 비고 |
|---|---|---|---|
| 51 | `b39a5b1` | `3880aee` | 영어 README.md, README.ko.md |
| 46 | `86521d9` | `93e98f9` | 해결 커밋 `93e98f9` |
| 56 | `3912baf` | `dc502a0` | 해결 커밋 `dc502a0` |
| 57 | `a2411ce` | `ed3b603` | 해결 커밋 `ed3b603` |
| 58 | `e272150` | `01a68e4` | 해결 커밋 `01a68e4`, 아래 검토 |
| 52 | `784c07d` | `3e32633` | |
| 53 | `a1f7906` | `c9a8c5b` | |
| 54 | `a133ec5` | `078f84e` | |
| 55 | `c437681` | `61ad5f8` | 이 기록 |

- 해결 커밋 — PR 51이 README.md를 영어로 바꿔서 46, 56, 57, 58이 차례로 README.md에서 충돌했다. 충돌은 README.md 한 파일뿐이었고 코드에는 없었다. 각 PR 브랜치에 main을 합치는 커밋을 올려, README.md는 main(영어) 그대로 두고 그 PR이 한국어 AI 연결 문단에 한 변경만 README.ko.md에 옮겼다. 46: 연결 화면 순서와 "무료 모델 설치하고 연결"(Ollama까지 받기). 56: 받은 Ollama를 켜고 끄는 때와 `local-runtime=off`. 57: 끊기면 받은 데부터 이어 받는다. 58: zstd가 있는 리눅스도 받는다. 영어 README.md에는 이 네 변경이 아직 없다(영어 README 후속은 다른 스레드).
- PR 58(`feat(server)`, 리눅스에서 zstd 압축의 실행기 받기, head `c2383f5`) 검토 — 리눅스 amd64·arm64 파일의 판(v0.40.25), 크기, sha256이 GitHub API로 읽은 Ollama 공식 릴리스 digest와 같다(맥·윈도우 셋도 같다). zstd는 PATH에서 찾아 외부 명령(`zstd -dcq | tar -xf -`)으로 푼다. zstd가 없으면 `canInstall`이 false라 받기 전에 `409 LOCAL_MODEL_NOT_RUNNING`이 되고, 안내(guides.json)에 zstd 설치가 한 줄 늘었다. 풀다가 실패하면 예외로 알리고 임시 폴더를 지운다. tar 풀기는 맥 `.tgz`와 같이 시스템 tar에 맡기므로 zip처럼 항목마다 경로를 검사하지는 않는다. 다만 sha256을 대조한 뒤에만 푼다. 새 의존성은 없다. main을 합친 `01a68e4`에서 `server` `./gradlew cleanTest test --no-daemon` 통과, 146건, 실패 0, 건너뜀 1. 새 zstd 테스트는 이 맥에 zstd가 있어 실제로 돌았다.
- PR 52를 그때의 main(`e272150`)과 합친 상태로 `server` `./gradlew cleanTest test --no-daemon` 통과, 153건, 실패 0, 건너뜀 1. 실제 Anthropic 호출, `build-dist.sh`, release 검사는 여전히 돌리지 않았다.
- 마지막 main `c437681`에서 `web` `npm ci && npm run fixtures && npm test`(Node 22.23.3) 13개 파일 107건 통과.
- 남은 것: API.md 마침표 하나(PR 56), 영어 README의 AI 연결 문단, Actions 사용량 한도(아침에 묻기).

### 2026-12-22 통합 34차 데모와 PR 60~64 (INTEG-29 후속) / Claude Code, 조율 담당 전달 / 기준: main `b243a2e`(PR 64 병합)

CI 미실행(Actions 사용량), 맥 로컬 확인.

- 데모 — main `a5fc8cf`을 별도 워크트리(이 맥의 임시 폴더)에서 빌드해 8081에 띄웠다(`server/bin/mergeguard start --server.port=8081 --no-open`, nohup·stdin `/dev/null`로 떼어 둠, PID 94199, jar sha256 `8a2de2a8…0c239905`, API v1.8). 예제 저장소는 그 워크트리 옆에 `lab/build-notice-lab.sh`, `lab/build-booking-lab.sh`로 새로 만들었다. 알림 예제 `R20261221-165105-b90d`(feature/department + feature/keyword, notice-overlap)는 VIOLATION, MERGE_ONLY 8건. 예약 예제 `R20261221-165105-85e3`(feature/extend + feature/book, booking-overlap)는 VIOLATION, MERGE_ONLY 3건. `GET /api/ai/local`은 `canInstall: false`이고 로그에 Ollama를 받는 기색이 없었다(소스 폴더 서버는 `local-runtime` 기본값이 off).
- 8080 교체는 하지 못했다. `~/Development/MergeGuard`의 main fast-forward pull이 이 맥의 자동 승인 검사에서 두 번 막혔고, 8080(PID 45765)은 이 세션이 띄운 프로세스가 아니라 끄지 않았다. 8080은 그 전 빌드 그대로이고, 8081의 새 빌드를 그대로 두었다. 교체는 아침에 김수빈에게 묻는다.
- `tools/check_public.sh` — main `a5fc8cf`에서 종료 코드 1, `server/src/test/java/mergeguard/server/AiClientAnthropicTest.java:24`의 시험용 키 문자열 하나. PR 52 병합 때 check_public.sh를 돌리지 않아 놓쳤다. 이제 server·문서 PR 검토 때 함께 돌리고 종료 코드로 판단한다.
- PR 61(`test(server)`, 시험 키를 `test-key-not-real`로) — 병합 커밋 `a85a272`(head `54b4b33`). 바뀐 것은 테스트 상수 한 줄뿐이다. 키를 지우는 `AiClient.scrub`은 설정한 키를 글자 그대로 바꾸는 방식이라 새 값으로도 "오류 글에 키가 없다" 단언이 그대로 검증된다. PR head에서 check_public.sh 종료 0, `AiClientAnthropicTest` 7건과 `ConnectTest` 15건 통과(`--no-daemon`).
- PR 60(`docs(docs)`, 영어 README의 AI 연결) — 병합 커밋 `b2ab8b0`(head `73dd4a3`). 문서 diff 검토. 빠졌던 네 가지가 README.ko.md와 같은 뜻으로 들어갔다. 실제 GitHub 로그인, 유료 AI 호출, 윈도우 실기기를 확인한 것처럼 쓴 곳은 없다. main과 합친 상태에서 check_public.sh 종료 0.
- PR 62(`feat(plugin)`, 마켓플레이스 준비) — 병합 커밋 `d9e594d`(head `2d0f6c1`). 명령 글은 사용자가 칠 명령을 `mergeguard`(PATH)로 적을 뿐 실행 파일을 고정 경로로 찾는 코드는 없다. `claude plugin validate plugin/mergeguard`(임시 설정 폴더) 통과, 경고 없음. 아이콘은 512×512 PNG 17.7KB, 조직 프로필 그림. `privacyPolicyUrl`은 main의 `docs/PRIVACY.md`를 가리키는데 저장소가 비공개라 지금은 밖에서 열리지 않는다. PRIVACY.md는 초안이고 연락처는 GitHub Issues(개인 메일 없음). 기본 작업 폴더 `~/.mergeguard`와 Temurin 받기는 설치 스크립트와 맞다. 초안의 "밖으로 나가는 것" 표에는 점검할 때 Docker 이미지와 대상 앱의 Gradle·Maven 의존성을 받는 요청이 없다. PRIVACY.md는 검토 대기(김수빈). PR head에서는 check_public.sh가 1(PR 61 전 기준)이고 main과 합친 상태에서 0.
- PR 63(`fix(server)`, 안내가 없는 버튼 이름을 가리키던 것) — 병합 커밋 `d618446`(head `fa4d216`). 새 이름 "AI 없이 쓰기", "무료 모델 쓰기", "시험 상황 자동으로 만들기", "AI 없이 이어 가기"가 모두 web 화면에 있다. main과 합친 상태에서 web 107건, `GuidesTest` 8건 통과, check_public.sh 0.
- PR 64(`docs(docs)`, 영어 README의 버튼 이름) — PR 60을 합친 뒤 그 브랜치에 올라온 `edef272`를 따로 PR로 올려 병합했다(`b243a2e`). PR 63이 고친 것과 같은 이름이고 겹치는 파일은 없다. 문서 diff 검토.

- PR 66(`docs(docs)`, PRIVACY.md "밖으로 나가는 것"에 두 줄) — CI 미실행(Actions 사용량), 문서 diff 검토. 바뀐 것은 `docs/PRIVACY.md` 두 줄과 additions 기록뿐이다. `runner`의 `Isolation.java`가 앱 이미지(기본 `eclipse-temurin:21-jre`)를 이 PC에 없을 때만 `docker pull`하고 `services` 이미지는 받지 않고 직접 받으라고 알리는 것, `FourVersionRunner`가 대상 저장소의 Gradle Wrapper나 Maven을 이 PC에서 돌리는 것과 맞다. Docker Hub라는 것은 이미지 이름에 레지스트리가 없다는 데서 나온 판단이고, 미러를 설정한 PC는 다를 수 있다(PR 기록에 적힘). PR head에서 check_public.sh 종료 0. 병합 커밋 `01e83d4`(head `74e2cf1`). PRIVACY.md는 초안이고 검토 대기(김수빈).
- Docker 정리 — 조율 담당 제안으로 MergeGuard가 만든 것만 지우려 했지만 남아 있는 MergeGuard 컨테이너, 이미지, 빌드 캐시가 없어 지운 것은 없다. 디스크 여유는 그대로 1.8GB(purgeable 포함 1.9GB).

### 2026-12-22 통합 34차 마무리 (INTEG-29 후속) / Claude Code, 조율 담당 전달 / 기준: main `49ddbab`(새 히스토리)

- 커밋 ID — 이 파일의 앞 절들에 적힌 커밋 ID는 정리 전 히스토리(지금의 비공개 저장소 MergeGuard-private) 기준이다. 공개 전환 때 히스토리를 새로 써서 이 저장소에서는 다른 ID다. 앞 절의 PR 번호도 옛 저장소의 번호다. 아래 8080 데모를 빌드한 소스는 새 히스토리의 `49ddbab`과 트리가 같다.
- 8080 데모 교체 — CI 미실행(Actions 사용량, 그때는 비공개), 맥 로컬 확인. 김수빈의 12-21 23:16 KST "진행해"(8080 데모를 최신판으로 바꾸는 일)와 밤사이 지시를 조율 담당이 전달해 진행했다.
  - 순서: 돌던 8080 서버의 jar(88.5MB, SDK 제거 전)를 맥 임시 폴더에 복사해 두고 정상 종료 신호로 끔(2초 만에 포트가 빔) → 소스 폴더 `server`에서 `./gradlew bootJar --no-daemon` → `MERGEGUARD_JAR`를 지정해 `bin/mergeguard start --no-open`을 nohup·stdin `/dev/null`로 떼어 띄움(스크립트가 데몬으로 bootJar를 다시 돌리지 않게). 8080이 내려가 있던 시간은 빌드를 기다린 것까지 1~2분.
  - 결과: 새 프로세스 PID 87213, jar 21,863,253바이트, sha256 `f7a5c3588986c66cd58f07028616fdaf5b03810f347056210d8b1f8465283e9a`. 데이터 폴더는 그대로(`server/data`). `GET /api/ai/local`은 `canInstall: false`이고 로그에 Ollama를 받는 줄이 없다.
  - 예제: 알림 `R20261221-174608-48b7`(feature/department + feature/keyword, notice-overlap) VIOLATION, MERGE_ONLY 8건. 예약 `R20261221-174608-3eba`(feature/extend + feature/book, booking-overlap) VIOLATION, MERGE_ONLY 3건.
  - 확인용으로 띄웠던 8081 서버는 교체를 확인한 뒤 정상 종료했다.
  - 같은 맥의 다른 작업이 `--no-daemon` 테스트를 돌리던 중이라 끝나기를 기다렸지만, 이쪽 빌드를 시작한 순간 그쪽이 다음 테스트를 시작해 두 빌드가 잠깐 겹쳤다. 이쪽 빌드는 성공했다.
- 디스크 — 밤사이 여유가 1.8GB까지 줄어 빌드를 멈췄다. 그 뒤 다른 작업이 정리해 4.1GB가 됐고, 이쪽에서 병합을 마친 임시 워크트리 6개(합쳐 약 700MB)를 지워 4.8GB가 됐다. 지우기 전에 커밋하지 않은 변경과 올리지 않은 커밋이 없는 것을 확인했다. Docker는 MergeGuard가 남긴 컨테이너·이미지·빌드 캐시가 없어 지운 것이 없다(다른 프로젝트 것은 건드리지 않음). 8080 교체와 점검 두 번 뒤 3.3GB로 줄었고, 공개 전환 뒤 옛 히스토리의 임시 클론과 워크트리를 지워 3.9GB(purgeable 포함)가 됐다. 맥 임시 폴더에 남긴 것은 없다.
- 동결과 새 저장소 — 12-22 02:43~03:06 KST에 공개 전환 작업으로 GitHub 푸시·병합·PR을 멈췄다. 그동안 로컬 일(디스크 감시, 8080 교체)만 했다. 풀린 뒤에는 새 저장소를 새로 클론해 썼고, 옛 히스토리 클론에서는 푸시하지 않았다.

## AI_LOG.md에 추가

## 2026-12-22 INTEG-29 PR 48·49 뒤 정리, PR 46·51·52·53·54·56·57 맥 로컬 확인 김수빈(요청)

- 해결하려던 문제와 기존 동작: Actions가 사용량 한도로 멈춘 뒤에도 올라온 PR을 확인해야 했다. 검사는 맥에서 직접 돌린다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`, `git`, Gradle 9.9.4, Node 22.23.3, 브라우저의 `ImageDecoder`(GIF 장 보기).
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — PR 46은 맥 로컬 테스트 뒤 판단, PR 51은 GIF·문서·Pages 검토, 통합 34차 기록, mg-sync 갱신. 김수빈 "지금 돌고 있는 작업들도 중간에 변경하자"(12-22 01:16 KST쯤, 조율 담당에 따르면 모델을 바꾸자는 뜻이고 할 일은 그대로).
- AI가 제안한 구조·코드·테스트·문서: 이 기록뿐이다. 코드는 바꾸지 않았다.
- 검토 결과: STATUS.md 통합 34차에 적었다. 일곱 PR 모두 막는 점은 없었다.
- 채택·수정·기각·검토 대기: PR 46·51·52·53·54·56·57 병합은 검토 대기(김수빈).
- 사람이 실제로 확인한 내용과 수정한 내용: 없음. 김수빈은 자는 중이었다.
- 발생한 오류와 해결 과정: PR 46의 server 테스트 첫 실행이 다른 스레드가 데몬을 끄는 바람에 끊겼고 `--no-daemon`으로 다시 돌려 통과했다.
- 변경 전후에 실행한 테스트와 실제 결과: PR 46 server 140건(건너뜀 1), web 107건. PR 51 web 105건, fixtures 빌드와 개인 경로 검사 통과. PR 52 server 136건, jar 21.8MB, 고지 생성 통과. PR 53 web 105건. PR 56 server 141건. PR 57 server 144건. 모두 맥 로컬이고 CI는 돌지 않았다.
- 증거 파일 또는 커밋 ID: PR 46 `35a471e`, PR 51 `3880aee`(테스트는 `815ad42`), PR 52 `3e32633`, PR 53 `c9a8c5b`, PR 54 `078f84e`, PR 56 `52f3723`, PR 57 `4f72e8f`, main `9a4010f`.
- 다음 작업: 일곱 PR의 병합 판단을 받는다.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-22 INTEG-29 후속 PR 46·51·52·53·54·55·56·57·58 병합 김수빈(밤사이 지시)

- 해결하려던 문제와 기존 동작: 검토를 마친 PR이 병합 대기로 남아 있었다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`, `git`, Gradle(`--no-daemon`), Node 22.23.3.
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — 51 → 46 → 56 → 57 → 58 → 52 → 53 → 54 → 55 순서로 merge commit 병합, README 충돌은 한국어 변경을 README.ko.md로 옮기고, 코드 충돌이면 멈춘다. PR 58은 병합 전에 검토와 테스트.
- AI가 제안한 구조·코드·테스트·문서: README 해결 커밋 넷(`93e98f9`, `dc502a0`, `ed3b603`, `01a68e4`)과 이 기록. 코드는 바꾸지 않았다.
- 검토 결과: STATUS.md 통합 34차 병합에 적었다. PR 58에 막는 점은 없었다.
- 채택·수정·기각·검토 대기: 아홉 PR 병합(채택).
- 사람이 실제로 확인한 내용과 수정한 내용: 없음. 김수빈은 자는 중이었다.
- 발생한 오류와 해결 과정: README.md 충돌 네 번, 위처럼 풀었다.
- 변경 전후에 실행한 테스트와 실제 결과: PR 58+main server 146건, PR 52+main server 153건(각 건너뜀 1), 마지막 main web 107건. 모두 맥 로컬이고 CI는 돌지 않았다.
- 증거 파일 또는 커밋 ID: 병합 커밋 `b39a5b1`, `86521d9`, `3912baf`, `a2411ce`, `e272150`, `784c07d`, `a1f7906`, `a133ec5`, `c437681`.
- 다음 작업: 영어 README에 AI 연결 변경 넣기, API.md 마침표.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-22 INTEG-29 후속 데모 8081, PR 60~64 병합 김수빈(밤사이 지시)

- 해결하려던 문제와 기존 동작: 8080 데모가 큰 변경 전 빌드였다. PR 60~63이 검토 대기였다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`, `git`, Gradle(`--no-daemon`), Node 22.23.3, Claude Code CLI(`plugin validate`).
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — 8080 데모를 새 main으로 교체, check_public.sh 실패 확인과 기록, PR 61·60·62·63 검토와 병합.
- AI가 제안한 구조·코드·테스트·문서: PR 64(남은 커밋을 PR로 올린 것)와 이 기록.
- 검토 결과: STATUS.md 통합 34차 데모와 PR 60~64에 적었다.
- 채택·수정·기각·검토 대기: PR 60~64 병합. 8080 교체와 PRIVACY.md는 검토 대기(김수빈).
- 사람이 실제로 확인한 내용과 수정한 내용: 없음. 김수빈은 자는 중이었다.
- 발생한 오류와 해결 과정: 8080 교체 단계가 자동 승인 검사에서 막혔고, 우회하지 않고 8081에 새 빌드를 띄워 두었다.
- 변경 전후에 실행한 테스트와 실제 결과: 위와 같다. 모두 맥 로컬이고 CI는 돌지 않았다.
- 증거 파일 또는 커밋 ID: 실행 `R20261221-165105-b90d`, `R20261221-165105-85e3`, 병합 커밋 `a85a272`, `b2ab8b0`, `d9e594d`, `d618446`, `b243a2e`.
- 다음 작업: 8080 교체(김수빈 확인 뒤), PRIVACY.md 검토.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-22 INTEG-29 마무리 8080 데모 교체, 새 저장소 전환 김수빈(밤사이 지시)

- 해결하려던 문제와 기존 동작: 8080 데모가 SDK 제거 전 빌드였다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`, `git`, Gradle(`--no-daemon`).
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — 준비한 절차대로 8080을 바꾸고, 성공하면 8081을 끈다. 동결이 풀린 뒤 새 저장소에 마무리 기록을 올린다.
- AI가 제안한 구조·코드·테스트·문서: 이 기록뿐이다.
- 검토 결과: STATUS.md 통합 34차 마무리에 적었다.
- 채택·수정·기각·검토 대기: 8080 교체 완료.
- 사람이 실제로 확인한 내용과 수정한 내용: 없음. 김수빈은 자는 중이었다.
- 발생한 오류와 해결 과정: 다른 작업의 테스트와 빌드가 잠깐 겹쳤고 이쪽 빌드는 성공했다.
- 변경 전후에 실행한 테스트와 실제 결과: 예제 실행 두 건(위).
- 증거 파일 또는 커밋 ID: 실행 `R20261221-174608-48b7`, `R20261221-174608-3eba`, 새 히스토리 main `49ddbab`.
- 다음 작업: 없음.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)
