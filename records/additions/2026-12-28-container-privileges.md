# 점검 컨테이너 권한 줄이기, 등록 안내, 아직 못 본 것 확인 (2026-12-28)

기준은 0.14.0(main `3e30fe9`)이다. 클라우드 리눅스(Docker 29.10.2)에서 했다. 맥과 윈도우에서는 돌리지 않았다.

## 바꾼 것

- **컨테이너 권한.** 점검할 앱의 컨테이너에 `--user`, `--cap-drop ALL`, `--security-opt no-new-privileges`를 붙였다. 계정은 작업 폴더 주인의 번호이고, 주인이 관리자(0)이거나 번호를 알 수 없으면 `65534:65534`(nobody)다. 함께 띄우는 서비스 컨테이너는 기본 권한을 빼고 `CHOWN`, `DAC_OVERRIDE`, `FOWNER`, `SETGID`, `SETUID`만 남겼다. 넘겨주는 입력, jar, 관측 프로그램 사본은 누구나 읽을 수 있게 했다(`runner/.../Isolation.java`).
- **요청 순서.** 양식에서 찾은 주소를 넣을 때 주소에 `{이름}`이 없는 만들기 요청을 이미 만든 것을 가리키는 요청 앞에 넣는다(`web/src/model/adapterForm.ts`).
- **첫 화면 등록 안내.** `mergeguard register` 뒤 화면 양식으로 잇는 순서로 바꾸고 Claude Code 플러그인은 다른 길로 뒤에 두었다(`web/src/screens/ProjectScreen.tsx`). 처음 안내의 "파일을 직접 채웁니다"도 양식 안내로 고쳤다.
- **확인 수단.** 실제 Claude Code에 플러그인을 설치해 보는 CI(`plugin-install.yml`), 맥에서 `brew install`을 해 보는 CI(`brew-install.yml`), 윈도우 CI에서 Edge로 화면을 열어 찍어 남기는 단계(`windows.yml`, `web/scripts/screens-check.mjs`), 플러그인 파일이 서버의 도구와 명령에 맞는지 보는 테스트(`PluginFilesTest`).
- 여러 모듈 프로젝트의 팀 테스트를 모듈 폴더에서도 읽는 것은 0.14.0에 이미 들어 있어 고치지 않았다(`FourVersionRunner.teamTests`).

## 확인한 것

- 테스트: backend 148, runner 101, inputgen 60, server 276(2건 건너뜀), web 203. 합계 788건, 실패 0. web 빌드 통과.
- Docker 회귀 15건(공지 8, 예약 7): 고치기 전 실행기와 고친 실행기를 같은 실험 저장소에 돌려 출력을 견줬다. 공지 8건은 실행 ID와 시간을 뺀 출력 전체가 같다. 예약 7건은 판정, 종료 코드, 관측이 같다. 고치기 전 실행기의 예약 1번이 처음에 의존성 내려받기 실패(빌드 단계)로 판정 보류가 나와 그 한 건만 다시 돌렸고, 다시 돌린 결과는 같다. 종료 코드는 12월 18일, 21일 기록과 같다(공지 1,1,1,0,1,2,3,3 / 예약 1,1,1,0,0,0,3).
- 앱 컨테이너 안에서 `id`는 `uid=65534`, `CapEff`와 `CapBnd`는 0, `NoNewPrivs`는 1이다.
- stockroom에 PostgreSQL 서비스를 붙인 연결 파일로 Docker 점검: 관리자 계정으로 돌렸을 때(nobody로 실행)와 일반 계정에 umask 077로 돌렸을 때(그 계정 번호로 실행) 모두 위반 1건(재고 16, 합친 결과에서만)으로 전과 같다.
- 서비스 권한 다섯 가지로 MySQL 8.0, MariaDB 11, PostgreSQL 16, Redis 7, MongoDB 7, Prometheus 공식 이미지가 켜지고 질의에 답했다.
- 플러그인: Claude Code 2.1.358로 `claude plugin validate`, `marketplace add`, `install`이 로그인 없이 통과했고, 슬래시 명령 셋(check, rules, setup)과 MCP 서버가 잡혔다.
- `screens-check.mjs`: 리눅스의 Chrome으로 0.14.0 릴리스 묶음의 서버에 돌려 화면 5장을 통과했다.
- Homebrew: 포뮬러 문법, 릴리스 묶음의 sha256이 포뮬러와 같은 것, 묶음 안의 `mergeguard version`이 0.14.0을 내는 것.

## 확인하지 못한 것

- `brew install` 자체. 이 환경에서는 Homebrew가 쓰는 Ruby를 받지 못해 돌리지 못했다. `brew-install.yml`이 처음 도는 PR에서 확인된다.
- 윈도우 화면. `windows.yml`의 새 단계는 윈도우에서 돌려 본 적이 없다. 처음 도는 PR에서 확인된다. 사람이 실제 윈도우 PC에서 본 것은 아니다.
- 슬래시 명령의 실행(`/mergeguard:check` 등). Claude 계정 로그인이 필요하다. 설치와 명령 목록까지만 확인했다.
- 맥(Docker Desktop)에서 권한을 줄인 컨테이너. 맥의 Docker 회귀 15건으로 확인해야 한다.
- 다섯 가지 밖의 권한이 있어야 켜지는 서비스 이미지는 쓸 수 없게 된다. 위 여섯 이미지 말고는 확인하지 않았다.
