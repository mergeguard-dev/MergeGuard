# 2026-12-18 새 폴더 재현 확인 기록 (병합용)

아래 절을 `records/AI_LOG.md`에 덧붙이면 된다. 근거 로그와 화면은 `/mnt/project-files/repro/evidence/`에 있다(맥으로 옮길 때 `records/repro-check/` 권장).

---

## AI_LOG.md에 추가

## 2026-12-18 M5-REPRO-01 새 폴더 재현 확인 김수빈(요청)

- 해결하려던 문제와 기존 동작 — `submission/실행_안내서.md`에 "팀원 PC의 새 폴더에서 끝까지 따라 한 확인은 아직 없다"고 적혀 있었다. 제출 묶음만 받은 사람이 안내서만 보고 같은 결과를 얻는지 확인한 적이 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, 세션 표시 기준 Claude Fable 5.2(claude-fable-5-2). 맥이 아닌 클라우드 Linux 컨테이너(4코어, 15GB). OpenJDK 21.0.13.1, Git 2.43.0, Docker 29.9.3, Node 22.23.5, npm 10.9.9. 화면 조작은 web의 playwright-core와 설치된 Chrome(헤드리스).
- 주요 프롬프트 원문
  - 김수빈: "너가 에이전트들 다 만들어서 목표까지 자동으로 다 진행해봐, 뭔가 막히는게 있으면 다 에이전트들로 해결하고, 모델은 그냥 다 페이블 5.2로 사용해서 진행, 만약 막힌다 싶으면 추론 단계 높여서 높음 이상으로 가도 됨"
- 대상 — 통합 담당이 맥 `~/Development/MergeGuard`를 2026-12-18 19:34:27 KST에 묶은 `MergeGuard-repro-src.zip`. SHA-256 `9b2b0ea3e3acc8b5580046f35ffb3c085543b9a257705fa6e88bc65e5c7ad7a4` 일치, 57,038,111바이트, 파일 1,692개. `build/`, `node_modules`, `.git`, 평가 정답 폴더 항목 0개. 빈 폴더 `/home/user/repro/`에 풀고 안내서 순서만 따랐다. 제품 코드는 고치지 않았다.
- 실제로 반영한 변경 — 없음(확인만). 이 기록 파일과 근거 로그를 추가.
- 실행 명령과 결과 (안내서 절 번호 기준, 시각 UTC)

| 절 | 명령 | 결과 | 걸린 시간 | 판정 |
|---|---|---|---|---|
| 1 | `java -version`, `git --version`, `docker info`, `node -v` | 모두 조건 충족. Docker는 `dockerd`를 직접 켬 | — | 통과 |
| 2 | 압축 풀기. `chmod`는 필요 없었음(실행 권한 유지) | 1,692개 | 0.4초 | 통과 |
| 3 | `lab/build-notice-lab.sh ../MergeGuard-lab/notice-lab` | main 7e53e90, feature/department b478457, feature/keyword 726f671, fix/dedupe-recipients 9e9f50d. 안내서 표와 일치. 브랜치 7개 | 0.2초 | 통과 |
| 4 | `(cd runner && ./gradlew test installDist)` | 테스트 26건 통과, 실패 0. `mergeguard-run` 생성 | 27.8초 | 통과 |
| 5 | `runner/verify-m2.sh ../MergeGuard-lab/notice-lab docker` | 여덟 경우 모두 안내서 표와 일치. 1: VIOLATION, 발송 0/30/20/50, 수신자 42, 병합 후에만 8건(S23~S30), 병합 커밋 0337292. 2: 재실행 비교 네 항목 true. 3: FIXED 9e9f50d 42건, 8건 해결. 4: PASS(50명). 5: 1건(S103). 6: TEXT_CONFLICT. 7: INCONCLUSIVE(B, MERGED BUILD_FAILED). 8: INCONCLUSIVE(FEATURE_MISMATCH). 원본 저장소 변경 없음 | 5분 33초 | 통과 |
| 6 | `lab/build-booking-lab.sh ../MergeGuard-lab/booking-lab`, `runner/verify-booking.sh ../MergeGuard-lab/booking-lab docker` | main 3d9a76f, fix/book-checks-db 9eed0ea 일치. 1: 병합 후에만 3건(10분 겹침), 팀 테스트 3/3, 5/5, 6/6, 8/8. 2: 재실행 일치. 3: 수정본에서 3건 해결. 4·5·6: PASS. 7: INCONCLUSIVE | 0.2초 + 5분 36초 | 통과 |
| 7 | `server/bin/mergeguard start` | 약 12초 뒤 `/api/projects` 200. 공지, 예약 available, 쇼핑몰 unavailable | 12초 | 통과 |
| 7 | `cd web && npm ci && npm run dev` | 설치 3.0초, `http://localhost:5173` 200 | 3초 | 통과 |
| 7 | 화면 "병합 전 점검"에서 안내서 문장 그대로(프로젝트와 두 브랜치만 확인하고 시작) | **문제 없음(PASS)**. 기본으로 골라진 상황이 "두 구독이 겹치는 학생 없음"이라 안내서의 "위반 8건"이 나오지 않음. 실행 R20261218-105338-3379, 44.7초 | 49초 | **안내서 결함** |
| 7 | 같은 화면에서 "두 구독이 겹치는 학생 8명"을 고르고 시작 | "합치면 학생 8명이 같은 알림을 2번 받습니다", 합친 결과 위반 8. 실행 R20261218-105439-c0d8, 45.3초 | 50초 | 통과 |
| 7 | 결과 화면 "수정본 재검증" (고친 브랜치는 `fix/dedupe-recipients`로 미리 채워짐) | "수정본에서 해결됨", 총 발송 50건에서 42건, 중복 8명에서 0명. 실행 R20261218-105556-898d, 51.6초 | 55초 | 통과 |
| 7 | 결과 화면 "같은 조건 재실행" | VIOLATION 8건, 원래 실행과 입력·버전·관측·판정 모두 같음. 실행 R20261218-105654-7124, 42.6초 | 43초 | 통과 |
| 7 | `cd web && npm run dev:fixtures` | 기록 화면이 뜸(15건). 화면 없는 Linux라 `xdg-open` 오류가 한 번 찍히지만 서버는 계속 동작 | 6초 | 통과 |
| 테스트 | `(cd backend && ./gradlew test)` | 97건 통과 | 3.5초 | 통과 |
| 테스트 | `(cd server && ./gradlew test)` | 52건 통과 | 15.5초 | 통과 |
| 테스트 | `(cd inputgen && ./gradlew test)` | 37건 통과 | 3.1초 | 통과 |
| 테스트 | `(cd web && npm test)` | 58건 통과. 실행 기록이 없는 두 번째 새 폴더에서도 58건 통과 | 3.5초 | 통과 |
| 추가 | `python3 tools/check_pack.py`, `npm run build`, `npm run lint` | 예시 검산 OK 4줄, 빌드 성공, lint 오류 0(경고 4, 모두 `RunSetup.tsx`의 hook 의존성) | — | 통과 |
| 추가 | `lab/build-shop-lab.sh ../MergeGuard-lab/shop-lab` | main f0b2bae, feature/coupon 2279d04, feature/point fd4253f. `runner/evidence/2026-12-18-custom-shop-docker.log`와 일치 | 0.2초 | 통과 |

  합계: 자동 테스트 270건(97, 26, 52, 37, 58) 통과, 실패 0. 맥의 최종 검증 값과 같다.
- 실험 Git 이력 복원 — 묶음에 `.git`이 없고, `lab/build-*.sh`로 다시 만들면 세 저장소 모두 기록된 커밋 ID와 같았다. 브랜치는 압축으로 사라지지 않고 스크립트로 복원된다.
- 안내서에서 틀리거나 빠지거나 모호했던 곳
  1. (틀림) 7절. 화면에서 어떤 상황을 고를지 적혀 있지 않다. 기본값은 "겹치는 학생 없음"이라 그대로 시작하면 PASS다. "두 구독이 겹치는 학생 8명(notice-overlap)을 고른다"가 필요하다. 소요 시간도 "1~3분"이 아니라 여기서는 45~52초였다.
  2. (빠짐) backend, server, inputgen, web의 테스트 명령이 안내서에 없다. 각 모듈 README에서 찾아야 했다.
  3. (빠짐) 쇼핑몰 실험 저장소를 만드는 단계와 실행 방법이 없다. 화면에는 "쇼핑몰 실험 저장소, 저장소를 찾을 수 없습니다"가 보이고, 9절은 "세 예제"라고 한다.
  4. (빠짐) Linux에서는 Docker 데몬을 직접 켜야 한다. 8절은 "Docker Desktop을 켜고"만 안내한다.
  5. (모호) 5절의 스크립트는 경우마다 `exit=1`, `exit=2`, `exit=3`을 찍는다. 위반이면 0이 아닌 종료 코드가 정상이라는 설명이 없어 실패로 읽힐 수 있다.
  6. (모호) 3절 표는 브랜치 4개만 적는데 실제로는 7개가 생긴다(demo/ 3개). 5절의 경우 6~8이 쓰는 브랜치라는 한 줄이 있으면 좋다.
  7. (모호) 5절 "실행 기록은 `runs/<실행 ID>/`"는 맞지만, 7절 화면의 실행은 `server/data/runs/`에 남고 첫 화면의 "최근 점검"에는 5절의 실행이 보이지 않는다.
- 제품과 묶음에서 본 것 (고치지 않고 통합 담당에게 보고)
  1. 점검 시작 화면의 기본 상황이 위반이 없는 예시다. 시연과 안내서 모두 겹치는 예시를 쓰므로 기본값 순서를 바꾸거나 안내서를 맞춰야 한다.
  2. `npm test`, `npm run build`, `npm run dev:fixtures`는 먼저 `../runs`를 `web/public/fixtures/`로 복사한다. 5절을 돌린 뒤에는 묶음에 들어 있던 기록 58건이 방금 돌린 15건으로 바뀐다. 보고서가 인용한 실행 ID가 기록 화면에서 사라진다.
  3. 화면이 AI 분석이 없는 실행마다 `/api/runs/<ID>/ai`를 불러 404가 브라우저 콘솔에 세 번 찍힌다. 동작에는 영향이 없다.
  4. 쇼핑몰 저장소를 만든 뒤에도 켜져 있는 서버는 `shop-lab`을 unavailable로 보여 준다(재시작이나 등록이 필요한지 안내 없음).
  5. 같은 `notice-overlap` 입력의 해시가 실행기에서는 f7305d3b4680…, 서버에서는 1be1f5ffd1d2…로 다르게 기록된다. 판정은 같다. 원인은 확인하지 않았다.
- 보고서 초안 수치 대조 (`submission/장복이들_MergeGuard_활용보고서_초안.pdf`)
  - 일치: 공지 0, 30, 20, 50건과 수신자 42명, 위반 8건(S23~S30), 수정본 42건과 8건 해결, 겹치지 않는 입력 50명 PASS, TEXT_CONFLICT, INCONCLUSIVE. 예약 위반 3건, 10분 겹침, 팀 테스트 3/3, 5/5, 6/6, 8/8, 수정본 3건 해결, 맞닿음과 순서 반전 PASS. 커밋 ID 전부.
  - 일치(정답표 없이 `evidence-eval/runs.csv` 60행으로 다시 계산): 양성 판정 EXISTING 0, RANDOM 3(공지 규칙 3), AI 10(공지 5, 예약 5). 입력 100개 제안과 100개 실행, 형식 오류·중복·실행 실패 0. 최초 재현 중앙값 55.4초(3건), 68.6초(10건). AI 생성 중앙값 12.6초. 사례당 실행 중앙값 270초, 273초. AI만 7, 둘 다 3, 무작위만 0.
  - 불일치 1: 2절 표와 붙임 대조표의 "자동 테스트 263건 (97, 26, 51, 37, 52)". 지금 묶음은 270건(97, 26, 52, 37, 58)이다. 본문 주석에 58건과 52건이 언급돼 있으나 표와 합계는 옛 값이다.
  - 불일치 2: 대조표가 근거로 든 `runs/<실행 ID>/run.json`, `server/data/runs/R20261218-082003-bd94`, `-082141-c8b2`, `-065553-fdc6`이 묶음에 없다. 실제 분석의 R20261218-084603-1a6d, -084643-4072도 폴더로는 없다. 공지와 예약의 실행 10건은 `web/public/fixtures/runs/`에만 사본이 있다.
  - 사소: 본문 주석의 `redesign-test-mac.log`, `ax-suggested-pair.log`는 실제 파일 이름에 `2026-12-18-`가 붙는다.
- 확인하지 못한 것
  - 충돌 10건과 정상 10건의 구분, 오탐 0, 놓친 사례 수(정답표를 열지 않음).
  - 쇼핑몰 예제 실행(결제 금액 −1,000원)과 AI 변경 분석 화면, `/mergeguard:check` 대화, Claude Code 플러그인. 안내서에 단계가 없고 규칙 승인과 로그인이 필요하다.
  - macOS와 Windows의 새 폴더. 이번 확인은 Linux 컨테이너 한 곳이다. Node 18에서의 동작, 디스크 부족 상황.
  - 20건 평가의 재실행. hwpx와 pptx를 한글과 PowerPoint에서 연 모습.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 근거 — `/mnt/project-files/repro/evidence/`의 `step3.log`~`step7-*.log`, `test-*.log`, `shots/01~10.png`, 화면 조작 스크립트 `s1~s7.mjs`.

---

## AI_LOG.md에 추가 (재확인)

## 2026-12-18 M5-REPRO-02 수정 묶음 재확인 김수빈(요청)

- 해결하려던 문제와 기존 동작 — M5-REPRO-01에서 보고한 안내서 결함, 제품 결함, 보고서 불일치가 고쳐졌는지 새 묶음으로 다시 확인.
- 도구 및 확인 가능한 모델·버전 — M5-REPRO-01과 같음(Claude Code, Claude Fable 5.2, Linux 컨테이너).
- 대상 — `MergeGuard-repro-src-2.zip`, SHA-256 `8be17df7139f75ecd42c0453713e25a16295f9ad3aff412a81c3d1f9d006ece4` 일치, 파일 3,156개, 맥 2026-12-18 20:19:40 KST 상태. 세 번째 빈 폴더 `/home/user/repro3/`에 풀었다. `build/`, `node_modules`, `.git` 없음.
- 실제로 반영한 변경 — 없음(확인만).
- 실행 명령과 결과

| 확인한 것 | 명령 또는 조작 | 결과 | 판정 |
|---|---|---|---|
| 실험 저장소 | `lab/build-notice-lab.sh`, `build-booking-lab.sh`, `build-shop-lab.sh` | 커밋 ID 모두 안내서와 일치 | 통과 |
| 모듈 테스트 (안내서 7절) | 각 모듈 `./gradlew test`, `cd web && npm ci && npm test` | backend 97, runner 26, server 55, inputgen 37, web 60. 합계 275건 통과, 안내서 기대값과 일치 | 통과 |
| 기록 표본 유지 | `npm ci`, `npm test`, `npm run build` 전후로 `web/public/fixtures/` 전체 해시 비교 | 985개 파일, 해시 동일 | 통과 |
| 쇼핑몰 등록 (8절) | 서버를 켠 채 `server/bin/mergeguard register shop-lab ../MergeGuard-lab/shop-lab --adapter lab/shop-lab-src/mergeguard/adapter.json` | "등록했습니다", 재시작 없이 `/api/projects`에서 available, 권장 쌍 feature/coupon과 feature/point. `doctor`는 규칙 승인만 "필요"로 표시 | 통과 |
| 화면 기본값, 공지 (9절) | 아무것도 바꾸지 않고 "점검 시작" | 기본 상황이 notice-overlap. 위반 8건. R20261218-112854-9d62, 45.2초 | 통과 |
| 화면 기본값, 예약 | 프로젝트만 예약으로 바꾸고 "점검 시작" | 기본 상황이 booking-overlap. 위반 3건(10분 겹침). R20261218-112950-71c4, 43.6초 | 통과 |
| 콘솔 오류 | 두 실행 동안 브라우저 콘솔과 응답 코드 기록 | 오류 0, 4xx 0. `/api/runs/<ID>/ai` 직접 호출은 204 | 통과 |
| 인용 기록 존재 | 보고서가 든 실행 ID 폴더 확인 | `server/data/runs/`의 5건(-082003-bd94, -082141-c8b2, -065553-fdc6, -084603-1a6d, -084643-4072)과 `runs/`의 공지·예약 기록 모두 있음 | 통과 |
| 보고서 수치 | 활용보고서 초안 pdf 다시 대조 | "자동 테스트 275건 (97, 26, 55, 37, 60)"으로 바뀌었고 이번 결과와 일치. 평가 근거는 `records/runs.csv`(60행, 이전 파일과 같은 해시)로 바뀜 | 통과 |

  runner, backend, lab은 첫 묶음과 내용이 같아 `verify-m2.sh`와 `verify-booking.sh`는 다시 돌리지 않았다(M5-REPRO-01 결과를 그대로 씀).
- 남은 것
  1. `register`가 성공해도 종료 코드가 2다(규칙 승인이 남았다는 뜻으로 보임). 안내서에 한 줄 필요하거나 0으로 바꾸는 편이 낫다.
  2. 실행 기록과 증거 로그 약 120개 파일에 `/Users/USER` 절대 경로가 남아 있다. 증거 원본이라 그대로 둘지 김수빈이 정한다.
  3. 쇼핑몰 실행 자체, AI 변경 분석, `/mergeguard:check`, macOS와 Windows 새 폴더는 여전히 확인하지 못했다. 쇼핑몰은 규칙 승인에 Claude Code 로그인이 필요하다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 근거 — `/mnt/project-files/repro/evidence/recheck/`
