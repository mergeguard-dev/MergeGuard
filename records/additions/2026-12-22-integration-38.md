# 통합 38차: PR #15·#16·#18·#19·#20·#21·#22·#23·#25 병합, #24 보류 (2026-12-22, INTEG-33)

## STATUS.md에 추가

### 2026-12-22 통합 38차 (INTEG-33) / Claude Code, 조율 담당 전달 / 기준: main `a530084`(PR #25 병합)

| PR | 내용 | 병합 커밋 |
|---|---|---|
| #19 | 공개 전환 뒤 남은 "비공개인 동안" 안내 정리, Release 전에는 설치 한 줄이 안 된다고 명시 | `6c1c0ac` |
| #20 | 윈도우에서 연결 시험이 .bat 실행기를 부르게 하고, 브랜치 이름 검사와 .bat 인자 검사를 더함 | `92c40aa` |
| #15 | 윈도우에서 한글 경로 묶음 설치(Expand-Tar)와 AI 없는 화면 흐름 CI | `17affc3` |
| #16 | install.ps1 첫 실행: Git이 없으면 winget 설치를 묻고([y/N]), 다 설치한 뒤 바로 켤지 묻기 | `c9bf038` |
| #23 | 등록 상태 안내가 화면에서 AI 없이 쓰는 길을 먼저 가리킴 | `8f0411d` |
| #21 | Playwright로 실제 화면을 눌러 처음부터 결과까지 가는 screen-e2e | `0afc668` |
| #22 | 모든 워크플로의 액션을 커밋 SHA로 고정, checkout에 `persist-credentials: false` | `f539f1d` |
| #18 | 무료 모델 실행기 받기에 크기 상한, 디스크가 차면 남은·필요한 공간 안내 | `1b2b0f9` |
| #25 | 점검 준비의 규칙 단계에 "양식으로 규칙 쓰러 가기" 버튼 | `a530084` |

- 모든 PR head에서 `tools/check_public.sh` 종료 0, Co-Authored-By 줄 없음. "예제 저장소 점검 (release)"는 새 저장소에 Release가 없어 실패하는 알려진 환경 문제다.
- #20 검토 메모
  - 처음 head에서는 화면의 연결 시험(`startTrial`)이 브랜치 이름을 저장소의 브랜치 목록에 있는지로만 봤다. git은 `a&calc`, `b%PATH%` 같은 이름을 허락하고, 윈도우의 .bat은 인자를 cmd.exe가 다시 읽어 `&` 뒤를 명령으로 돌린다(BatBadBut). 점검 경로(`RunService`)와 터미널 `try`는 이미 `ProjectRegistry.BRANCH`로 막고 있었다. 보류하고 고쳐 달라고 했다.
  - 고친 head: `AutoSetup.start`와 `startTrial`이 `ProjectRegistry.BRANCH`로 검사(INVALID_BRANCH, 안내 추가). 두 번째 방어로 `Install.batSafe`가 .bat/.cmd를 띄울 때 인자에 `& | < > ^ % ! "`, CR, LF, NUL이 있으면 띄우지 않는다. `new ProcessBuilder`를 모두 찾아 .bat을 띄울 수 있는 곳이 점검, 연결 시험·자동 준비, 터미널 `try` 세 곳뿐이고 셋 다 거치는 것을 확인했다. 한글과 띄어쓰기가 든 경로는 통과한다(테스트). 테스트는 `a&calc` 브랜치로 연결 시험과 자동 준비 모두 INVALID_BRANCH이고 실행기가 한 번도 불리지 않음을 단언한다.
- #15: 윈도우 CI가 묶음을 `OneDrive\바탕 화면\MergeGuard 설치`에 두고 설치하고, AI 없는 화면 흐름을 연결 시험까지 끝까지 돌렸다(`R20261221-195442-bca7`, VIOLATION). Expand-Tar는 같은 윈도우 tar를 상대 경로로 부르는 것뿐이라 압축 안의 `..`와 절대 경로를 거절하는 기본 동작은 그대로다.
- #16: 처음 head는 winget 질문이 Enter = 설치였고, 약한 격리 동의가 `yes` 말고 `y`, `예`, `네`도 받았다. 보류 뒤 고친 head에서 winget은 `[y/N]`(y를 쳐야 설치), 약한 격리 동의는 정확히 `yes`(대소문자 무관)만 받는다. 비대화 실행(입력 돌림, CI)에서는 묻지 않고 설치하지 않는다. 패키지는 `--id Git.Git -e --source winget`. 관리자 권한을 요구하거나 실행 정책을 바꾸지 않는다. main을 합친 head에서 #15의 Expand-Tar와 #16의 Ask-Yes·NoStart가 모두 남은 것을 확인했다.
- #18: 상한은 정해 둔 크기 + 1%(최소 1MB). 넘으면 받던 파일을 지우고 다시 시도하지 않는다. 이어 받기는 합계로 센다. sha256 확인은 그대로 필수. 실제 받기 워크플로(local-runtime)를 이 브랜치에서 수동으로 돌려 윈도우(15초에 100%, ready)와 맥(40초에 ready)이 통과했다. 맥 작업은 러너를 못 받아 두 번 취소된 뒤 세 번째에 돌았다. 처음 head는 README.ko.md에 같은 문장이 빠져 있어(CLAUDE.md의 두 README 규칙) 더한 뒤 병합했다.
- #19: 처음 head는 README.md의 상태 줄에서 "공개 뒤에 동작" 단서를 지워, 지금 404인 설치 한 줄(Release 없음)이 되는 것처럼 읽혔다. 고친 head는 두 README에 "아직 Release가 없어 설치 한 줄이 동작하지 않는다, 그 전에는 packaging/INSTALL.md"를 적었다. CONTRIBUTING의 브랜치 보호 설명은 실제 설정(필수 검사 6개, 강제 푸시·삭제 금지)과 같다. privacyPolicyUrl은 공개 주소에서 200.
- #21: 스크린숏 12장은 CI 결과물(14일 보관)로만 남고 저장소에 커밋되지 않는다. 받아서 봤고 러너 경로만 있으며 개인 경로·계정·토큰은 없다. playwright-core는 잠금 파일로 1.66.1, 브라우저는 러너의 Chrome. 결과 화면의 네 버전 그림이 반만 그려져 찍힌 것은 헤드리스 캡처의 알려진 문제.
- #22: 고정한 SHA 9개를 공식 저장소의 태그와 GitHub API로 대조했다. checkout v4.4.0, setup-java v4.9.1, setup-node v4.4.0, upload-artifact v4.6.2, download-artifact v4.3.0, gradle/actions v4.4.3, cache v4.3.0, upload-pages-artifact v3.0.1, deploy-pages v4.0.5, 모두 주석의 메이저 태그가 지금 가리키는 커밋이다. 병합 뒤 main에 `@v` 참조 0개, checkout 20곳 모두 `persist-credentials: false`. "예제 저장소 점검 (source)"가 Maven Central 429로 한 번 실패해 한 번 다시 돌려 통과. 병합 뒤 main의 pages: 데모 빌드(upload-pages-artifact) 통과, "Pages 배포"는 `vars.PAGES_DEPLOY`가 없어 전과 같이 건너뜀(새 저장소에 Pages가 켜져 있지 않음). release는 태그 때만 돌아 아직 검증 전.
- #23, #25: 문구 변경과 화면 버튼. #25 버튼은 기존 규칙 양식(초안으로만 넣고 승인은 따로)을 펼쳐 옮겨 갈 뿐이다.
- #24 보류: AI가 연결돼 있지 않으면 결과 화면의 "Claude에게 변경 분석 맡기기" 버튼을 없애고 접힌 안내만 둔다. 이 버튼은 서버에 AI가 없어도 분석을 `requested`로 만들어 Claude Code로 넘기는(`/mergeguard:check <id>`) 길이라, Claude Code만 쓰는 사람이 결과 화면에서 분석을 맡길 입구가 사라진다. 접은 안에 버튼을 남기도록 고쳐 달라고 했다.
- 8080 재빌드는 하지 않았다. 병합을 마친 시점(05:25 KST)에 맥 디스크 여유가 df 0.76GB, 되찾을 수 있는 공간을 합쳐도 1.5GB라 빌드 기준(df 1.5GB, 합쳐 3GB) 아래였다. 8080은 `46d0aff` 그대로 돈다.
- 사람이 확인할 판단 — 첫 Release, 새 저장소에서 Pages를 켤지(`PAGES_DEPLOY`), 맥 디스크 정리.

## AI_LOG.md에 추가

## 2026-12-22 INTEG-33 PR 아홉 개 병합, #24 보류 김수빈(밤사이 지시)

- 해결하려던 문제와 기존 동작: 실사용·Action 스레드의 PR이 병합 대기였다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`(GitHub API로 SHA·태그 대조, 결과물 받기), `git`, GitHub Actions.
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — 각 PR을 검토하고 CI 초록(알려진 release 점검 제외) 뒤 병합. 의심되면 보류하고 보고. 김수빈 12-21 13:22 KST "ㄱㄱ"(테스트를 통과한 기능 PR은 통합 담당이 확인한 뒤 병합).
- AI가 제안한 구조·코드·테스트·문서: 이 기록과 #20·#16·#18·#19·#24 검토 의견.
- 검토 결과: STATUS.md 통합 38차에 적었다.
- 채택·수정·기각·검토 대기: 아홉 PR 병합. #20·#16·#18·#19는 검토 의견을 반영한 뒤 병합. #24 보류.
- 사람이 실제로 확인한 내용과 수정한 내용: 없음.
- 발생한 오류와 해결 과정: Maven Central 429로 CI 작업이 두 번 실패해 각각 한 번 다시 돌려 통과. 맥 실제 받기 작업이 러너를 못 받아 두 번 취소돼 다시 돌림.
- 변경 전후에 실행한 테스트와 실제 결과: PR CI, local-runtime 수동 실행, 병합 뒤 main의 ci·pages.
- 증거 파일 또는 커밋 ID: 위 병합 커밋, 실행 `R20261221-195442-bca7`.
- 다음 작업: #24 수정 뒤 병합, 디스크가 돌아오면 8080 재빌드.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)
