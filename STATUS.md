# 현재 상태

기준일 2026-12-28 KST(테스트 수와 배포 상태를 0.14.0 뒤의 값으로 다시 맞췄다. 그 앞의 맞춤은 2026-12-21 전체 점검 AUDIT-01). 2026-12-18에 받은 OT 반영 인수인계본의 문서를 적용했고, 세션별 실제 작업 기록은 아래에 보존했다.

- 수행계획서 제출은 12월 23일 16시까지다. 1월 11일은 팀 내부 완료 목표다.
- 최종 자료 마감은 2027년 1월 13일(수)이다. 팀장 김수빈이 2026-12-18에 확인했다(근거 docs/04-delivery.md). 시각은 OT 자료의 13시를 따르며 따로 확인받지 않았다.
- 제출 수신처 확인은 대기 중이다. 담당자의 안내를 받으면 docs/04-delivery.md와 여기에 근거를 남긴다.

- 작업 폴더 — 김수빈 맥의 `~/Development/MergeGuard`가 기준이다(2026-12-18부터). `~/Documents/Claude/MergeGuard`는 iCloud 동기화 폴더라 빌드 중 파일 읽기가 멈춰서 옮겼다. 예전 폴더는 지우지 않았고 더 갱신하지 않는다.
- 현재 단계 — M1 판정 모듈, M2 네 버전 실행기와 실행 서버, M3 화면(재설계본)과 AI 작업 흐름이 맥에서 함께 동작한다. M4 독립 평가 20건 x 3방식 실행과 채점이 끝났다(모두 검토 대기).
- 현재 보유 — backend/ 판정 모듈(공지·예약·사용자 정의 규칙, 테스트 212건), runner/ 네 버전 실행기(테스트 101건), inputgen/ 입력 생성과 평가 집계(테스트 61건), server/ 실행 서버와 `mergeguard` 명령(Spring Boot 4.2.1, 테스트 287건, 그중 2건 건너뜀), web/ 화면(React, 테스트 211건), plugin/ Claude Code 플러그인, lab/ 예제 저장소 생성 스크립트, packaging/ 설치 묶음과 설치 스크립트(macOS, Linux, Windows), action.yml GitHub Action. 테스트 수는 2026-12-28에 0.14.0(main `3e30fe9`)에 컨테이너 권한 축소, 등록 안내와 요청 순서, 플러그인 확인, 앱에 연결한 AI로 원인 묻기와 규칙 초안 변경, 변이 테스트로 찾은 빈 곳의 테스트 추가, 언어 설정 수정을 모두 합친 코드에서 클라우드 리눅스로 센 값이다(합계 872건, 실패 0, 건너뜀 2. 0.14.0 그대로는 780건이고 이번 변경들로 backend 64, runner 3, inputgen 1, server 15, web 9건이 늘었다). 2026-12-21의 값은 425건이었다.
- 실행된 제품 검증 — 공지 알림은 실제 네 버전 Git 실행과 Docker 격리 실행 결과가 있다(클라우드 환경과 김수빈 맥에서 같은 결과). 예약도 실제 네 버전 실행 결과가 있다(클라우드 환경과 김수빈 맥에서 같은 결과). 실행 서버는 맥에서 실제 요청으로 접수·재실행·수정본 재검증을 확인했다.
- 다음 한 가지 — 활용보고서 공식 양식이 오면 채택 결과와 새 실행 기록을 포함해 최종 제출 묶음을 다시 만든다(계정 경로와 서버 로그의 계정명은 사본에서만 치환). 제출은 김수빈.
- 배포 상태(2026-12-28) — 저장소는 공개(`mergeguard-dev/MergeGuard`, 2026-12-22 공개), MIT 라이선스. Releases의 최신 판은 v0.14.0이다(2026-12-28 KST). 판마다 한 일은 records/additions/의 `version-*` 기록에 있다.
- 보류된 선택 — 제출 수신처와 마감 시각(담당자 확인), 평가 시간 제한 확정(K는 수행계획서 기준 사례당 5개), Spring Boot 4 도입 시 backend의 JUnit 6 전환 여부, 예약 규칙 검토(김수빈, records/DECISIONS.md).

| 단계 | 상태 | 남길 근거 |
|---|---|---|
| M1 알림·예약 규칙 | 판정 모듈·테스트 완료, 사람 검토 대기 | 정상·충돌·환경 실패 테스트 결과 |
| M2 네 버전 실행 | 실행기와 실행 서버 동작, 맥 Docker 회귀 15경우가 12/18 기록과 같음(통합 27차). 검토 대기 | 네 버전 식별값, 격리·재실행 기록 |
| M3 AI 입력과 웹 화면 | 화면과 서버가 연결되어 동작. Claude Code 플러그인, 연결한 AI, AI 없이 만들기 세 경로가 있음. 검토 대기 | 요청·입력·검토 근거, 수정 전후 화면 |
| M4 독립 평가 | 20건 × 3방식 실행과 채점 완료(2026-12-18 고정 스냅샷 기준). 충돌 10건 발견 EXISTING 0, RANDOM 3, AI 10, 오탐 0. 검토 대기. "AI 없이 만들기"는 측정 전(사후 보조 측정으로 따로 할 예정) | records/eval-run/평가조건.md, records/runs.csv 60행 |
| M5 제출 | 진행 중. 제출 문서는 저장소 밖에서 만든다. 수행계획서 12월 23일 16시, 최종 자료 1월 13일 | 재현 검증, 지정 양식 활용보고서, 6~10장 발표 PPT |

## 이후 세션별 추가 기록

아래 항목을 복사해 날짜별로 추가하고 위의 현재 상태도 갱신한다.

- 일시·담당·기준 버전
- 실제로 변경한 파일과 이유
- 실행 명령·결과·증거 위치
- 남은 문제와 미실행 검증
- 사람이 확인할 판단
- 다음 세션의 첫 작업 하나

### 2026-12-18 / Claude Code(Opus 5.5, 김수빈 요청) / 기준 버전: 최초 인수인계본, Git 저장소 아님

- 변경 파일 — backend/ 신규(빌드 설정, src/main 16개, src/test 5개, evidence/ 로그 2개). STATUS.md, records/AI_LOG.md, records/DECISIONS.md 갱신. 기존 docs·examples는 변경하지 않았다.
- 환경 점검 — OpenJDK 21.0.13, Git 2.43.0, Docker 29.9.3, Python 3.13 있음. 시스템 Gradle은 없어 9.9.4 배포판을 받아 Wrapper를 만들었다. Docker는 버전만 확인했고 사용하지 않았다.
- 실행 명령과 결과 (backend/에서)
  - 구현 전 `./gradlew test` — 40건 중 40건 실패, 전부 UnsupportedOperationException(TODO). 컴파일은 통과. 증거 backend/evidence/2026-12-18-red.log
  - 구현 후 `./gradlew clean test` — 40건 통과, 0건 실패. 증거 backend/evidence/2026-12-18-green.log
  - 테스트 민감도 확인(임시 사본, 원본 미변경) — 초과 건수를 수신자 수로 세게 바꾸면 3회 수신 테스트 1건 실패, BASE 분류를 끄면 PRE_EXISTING 테스트 1건 실패.
  - `python3 tools/check_pack.py` — 예시 4개 OK.
- 남은 문제와 미실행 검증 — 관측값은 사람이 만든 테스트 데이터다. 실제 네 버전 실행, TEXT_CONFLICT 산출, 실행 ID·재실행 기록은 없다. 이 작업은 Claude 클라우드 환경의 사본에서 실행했으며 팀원 PC에서 아직 재현하지 않았다.
- 사람이 확인할 판단 — records/DECISIONS.md의 2026-12-18 항목 4개(검토 대기).
- 다음 세션 첫 작업 — 실습실 예약 판정 테스트 작성.

### 2026-12-18 (2차) / Claude Code(Fable 5.2, 김수빈 요청) / 기준 버전: 같은 날 1차 작업 결과, Git 저장소 아님

- 변경 파일 — backend/src/main/java/mergeguard/booking/ 신규 14개, backend/src/test/java/mergeguard/booking/ 신규 5개. ParseResult를 notice에서 verdict 패키지로 옮김(두 도메인 공용). backend/evidence/에 예약 로그 2개. docs/01-plan.md에 일정 조정 절 추가. STATUS.md, records/AI_LOG.md, records/DECISIONS.md 갱신.
- 맥 반영 — /Users/USER/Documents/Claude/MergeGuard에 전체 폴더를 복사했다.
- 실행 명령과 결과 (backend/에서, Claude 클라우드 환경)
  - 예약 구현 전 `./gradlew test` — 80건 중 36건 실패, 전부 UnsupportedOperationException(TODO). 알림 40건과 IntervalTest 4건은 통과. 증거 backend/evidence/2026-12-18-booking-red.log
  - 구현 후 `./gradlew clean test` — 80건 통과, 0건 실패. 증거 backend/evidence/2026-12-18-booking-green.log
  - 테스트 민감도 확인(임시 사본) — 겹침 비교를 `<=`로 바꾸면 18건 실패, DB 상태 비교를 끄면 8건 실패.
- 맥 실행 확인 — 김수빈 맥(OpenJDK 21.0.8 Homebrew, Git 2.45.1, Docker 28.3.2)에서 `./gradlew clean test` 80건 통과, 실패 0, BUILD SUCCESSFUL(2분 35초). 증거 backend/evidence/2026-12-18-mac.log (맥 폴더에만 있음). 이전 복사본 notice/ParseResult.java는 backend/_moved-2026-12-18/로 옮겨 두었다(빌드 제외, 삭제해도 됨).
- 남은 문제와 미실행 검증 — 관측값은 여전히 수작업 데이터다. 예약 규칙은 김수빈 검토 전이다.
- 사람이 확인할 판단 — records/DECISIONS.md의 2026-12-18 예약 항목 2개와 일정 조정 항목.
- 다음 세션 첫 작업 — 네 버전 실행기의 실제 관측값을 NoticeJudge에 연결.

### 2026-12-18 (3차) / Claude Code(Fable 5.2, 김수빈 요청) / 기준 버전: 같은 날 2차 작업 결과 + OT 반영 인수인계본

- 변경 파일 — OT 반영본으로 교체: CLAUDE.md, README.md, START.md, docs/03-evaluation.md, docs/04-delivery.md, prompts/sessions.md. 새로 추가: .gitignore(반영본에 `!backend/evidence/*.log` 예외 한 줄을 더해 테스트 근거 로그가 Git에서 빠지지 않게 했다). 병합: docs/01-plan.md(반영본 일정표 + 12월 18일 일정 조정 절, M2 기한 표기를 12.28로 맞춤), STATUS.md(반영본의 제출 일정 안내 + 기존 기록), records/AI_LOG.md(새 양식으로 오늘 기록 보완). 변경 없음: docs/02-contract.md, examples/, prompts/generate.md, records/runs.csv, tools/check_pack.py, backend/ 코드.
- 실행 명령·결과 — 문서 변경만. 코드 변경이 없어 테스트는 다시 실행하지 않았다(직전 결과: 맥 80건 통과).
- 남은 문제 — README.md는 반영본 그대로라 "서비스 구현은 아직 없다"는 문장이 남아 있다. 실제 진행 상태는 이 파일이 기준이다. 실행 화면 캡처는 아직 없다(records/AI_LOG.md에 필요한 화면과 재현 순서를 적었다).
- 사람이 확인할 판단 — 제출 수신처와 마감 시각을 담당자에게 확인(마감일 1월 13일은 팀장이 확인함). .gitignore 예외 한 줄은 유지한다(김수빈이 2026-12-18에 이런 세부 선택은 Claude 판단에 맡긴다고 함).
- 다음 세션 첫 작업 — 네 버전 실행기 결과물을 이 폴더에 합치고 실행 화면을 캡처한다.

### 2026-12-18 / Claude Code(김수빈 요청) / M2 실행기, 기준: OT 반영본 + backend 80건 통과본

- 변경 파일 — 신규 `lab/`, `runner/`, `runs/`, `records/additions/2026-12-18-m2-runner.md`. 기존 파일 변경 없음.
- 실행 명령·결과·증거 위치 — 위 AI_LOG 항목 M2-RUNNER-01의 표. Docker 8가지 경우와 프로세스 격리 1건.
- 남은 문제와 미실행 검증 — 맥에서 재현 안 함. 예약 도메인 미연결. `POST /api/runs` 서버 없음(명령줄만). 가상 시각·내장 DB 없음. 화면 캡처 없음.
- 사람이 확인할 판단 — 위 DECISIONS 5개 항목.
- 다음 세션 첫 작업 — 맥에서 `lab/build-notice-lab.sh`와 `runner/verify-m2.sh`를 돌려 같은 커밋 ID와 같은 판정이 나오는지 확인한다. (같은 날 완료, 아래 통합 기록)

### 2026-12-18 (통합 1차) / Claude Code(Fable 5.2, 김수빈 요청) / 기준: OT 반영본 + backend 80건 + M2 실행기

- 변경 파일 — M2 결과물(lab/, runner/, runs/, records/additions/)을 합쳤다. records/additions의 내용을 AI_LOG.md, DECISIONS.md, 이 파일에 병합했다. .gitignore에 `!runner/evidence/*.log`, `!runs/**/*.log` 예외를 더했다. 작업 폴더를 `~/Development/MergeGuard`로 복사했다(빌드 폴더 제외 291개 파일이 원본과 같음을 확인).
- 실행 명령·결과·증거 위치 (김수빈 맥, OpenJDK 21.0.8, Docker 28.3.2)
  - `lab/build-notice-lab.sh ../MergeGuard-lab/notice-lab` — 커밋 ID 4개가 클라우드와 같다(main 7e53e90, feature/department b478457, feature/keyword 726f671, fix/dedupe-recipients 9e9f50d). runner/evidence/2026-12-18-lab-build-mac-2.log
  - `(cd runner && ./gradlew test installDist)` — 5건 통과. runner/evidence/2026-12-18-runner-unit-mac-2.log
  - `runner/verify-m2.sh ../MergeGuard-lab/notice-lab docker` — 여덟 경우 모두 클라우드 결과와 같다(6분 40초). 1 VIOLATION(MERGE_ONLY 8건 S23~S30, MERGED 50건), 2 재실행 일치, 3 FIXED 42건으로 8건 해결, 4 PASS, 5 MERGE_ONLY 1건(S103), 6 TEXT_CONFLICT, 7 INCONCLUSIVE(B·MERGED BUILD_FAILED), 8 INCONCLUSIVE(FEATURE_MISMATCH). 임시 병합 커밋 0337292 일치. runner/evidence/2026-12-18-m2-docker-mac-2.log
  - `(cd backend && ./gradlew clean test)` — 80건 통과. backend/evidence/2026-12-18-mac-2.log
- 실패한 첫 시도 — 예전 폴더에서 verify-m2가 디스크 공간 부족(남은 공간 약 540MB)으로 중단됐다. 1번 경우가 A 버전 복제 실패로 INCONCLUSIVE였고 나머지는 돌지 못했다. 기록은 runner/evidence/2026-12-18-m2-docker-mac.log와 runs/R20261218-061303-5b62, R20261218-061649-68d0(미완성)에 그대로 두었다. 캐시 약 3.1GB(Docker 빌드 캐시, 멈춘 Cursor 업데이트 파일, Homebrew·npm 캐시)를 지우고 iCloud 밖으로 옮긴 뒤 같은 코드가 통과했다.
- 남은 문제와 미실행 검증 — 화면 캡처 없음. 맥 디스크 여유가 약 7GB라 다시 부족해질 수 있다. Git 저장소로 만들지 않았다(커밋 없음).
- 사람이 확인할 판단 — 예전 폴더(`~/Documents/Claude/MergeGuard`)를 지울지 여부.
- 다음 세션 첫 작업 — 예약 실행기 연결, 실행 서버, 비교 화면, 입력 생성 결과물이 나오는 대로 `~/Development/MergeGuard`에 합치고 전체 테스트를 돌린다.

### 2026-12-18 (M3 화면) / Claude Code(Opus 5.5, 김수빈 요청) / 기준 버전: M2 실행기 결과(runs/ 9건) + server/API.md v1

- 변경 파일 — web/ 신규(소스, 테스트 19건, scripts/sync-fixtures.mjs, README.md, evidence/ 로그 2개와 캡처 15장). records/additions/2026-12-18-m3-web.md. 기존 파일 변경 없음.
- 실행 명령과 결과 (web/에서, 클라우드) — `npm install`, `npm test` 19건 통과, `npm run build` 성공. `npm run dev:fixtures`로 runs/ 기록 9건 전부 화면 확인.
- 남은 문제와 미실행 검증 — 실제 실행 서버 연결, 맥 실행, 예약 도메인 화면, 김수빈 검토.
- 사람이 확인할 판단 — DECISIONS.md 2026-12-18 웹 항목 4개.
- 다음 세션 첫 작업 — 실행 서버가 뜨면 `npm run dev`로 새 실행 1건을 화면에서 접수해 대기 → 실행 중 → 결과 전환을 캡처.

### 2026-12-18 / Claude Code(Opus 5.5, 김수빈 요청) / 예약 도메인 실행기 연결, 기준: M2 실행기 결과물(공지)

- 변경 파일 — 신규 `lab/booking-lab-src/`, `lab/build-booking-lab.sh`, `lab/inputs/booking-overlap-reversed.json`, `runner/verify-booking.sh`, runner 신규 소스 6개·테스트 2개, `records/additions/2026-12-18-booking-runner.md`. 변경 `runner/` FourVersionRunner·Isolation·NoticeProbe·Report·Main·README. `backend/` 변경 없음.
- 실행 명령·결과·증거 위치 — 위 AI_LOG 항목 M2-BOOKING-01의 표. 실행기 테스트 21건 통과, Docker 실제 실행 7가지 + 공지 회귀 3건.
- 상태표 갱신 제안 — M2 행: "공지·예약 두 도메인 명령줄 실행기 동작(검토 대기). 서버 API는 server/ 담당". 현재 보유에 booking-lab 추가. "실행된 제품 검증"의 "예약은 수작업 관측값 단위 테스트만"을 "예약도 실제 네 버전 Git 실행과 Docker 격리 실행 결과 있음(클라우드)"으로.
- 남은 문제와 미실행 검증 — 맥 재현 안 함. 예약의 프로세스 격리 실행 안 함. 예약 시나리오(방 1개, 요청 2개)는 김수빈 검토 전. 화면 캡처 없음.
- 사람이 확인할 판단 — 위 DECISIONS 5개 항목.
- 다음 세션 첫 작업 — 맥에서 `lab/build-booking-lab.sh ../MergeGuard-lab/booking-lab`과 `runner/verify-booking.sh ../MergeGuard-lab/booking-lab docker`를 돌려 같은 커밋 ID(main 3d9a76f, fix 9eed0ea)와 같은 판정이 나오는지 확인한다.

### 2026-12-18 / Claude Code(Opus 5.5, 김수빈 요청, 역할: 실행 서버) / 기준: M2 실행기 완료본

- 변경 파일 — 신규 `server/`(API.md, README.md, verify-server.sh, 빌드 설정, src/main 14개, src/test 6개, evidence 로그 3개), `records/additions/2026-12-18-m2-server.md`. 기존 파일 변경 없음.
- 실행 명령·결과·증거 위치 — `cd server && ./gradlew clean test` 34건 통과. 실제 실행기·Docker로 실행→재실행→수정본 재검증→거절 확인(`server/evidence/2026-12-18-server-e2e-docker.log`).
- 남은 문제와 미실행 검증 — 맥 재현 안 함. 예약 도메인은 실행기가 지원하면 application.yml에 프로젝트 한 줄만 추가. 웹 화면 연결 전.
- 사람이 확인할 판단 — 위 DECISIONS 6개 항목.
- 다음 세션 첫 작업 — 맥에서 runner installDist 후 `cd server && ./gradlew test bootRun`, 다른 터미널에서 `./verify-server.sh`.
- 위 표 M2 행 갱신 제안: "공지 도메인 명령줄 실행기 + 실행 서버 API 동작(검토 대기). 예약 연결 미완"

### 2026-12-18 / Claude Code(Opus 5.5, 김수빈 요청) / 입력 생성·평가 준비, 기준: M2 실행기본

- 변경 파일 — 신규 `inputgen/`(코드·테스트·smoke·dryrun·evidence·README·EVALUATION-RUNBOOK), `records/additions/2026-12-18-inputgen.md`. 기존 파일 변경 없음.
- 실행 명령·결과·증거 위치 — 위 AI_LOG M3-INPUTGEN-01. 테스트 36건 통과, 공개 사례 3건 × 3방식 시험 실행.
- 남은 문제와 미실행 검증 — 루트 .gitignore가 *.log를 무시하므로 Git을 쓰면 `!inputgen/evidence/*.log` 예외가 필요하다. 맥 재현 안 함. 예약 일괄 실행은 실행기 예약 연결 뒤. 공개 정상 브랜치 쌍 없음. 방식 전체 시간 한도 없음(실행 한 번 한도만).
- 사람이 확인할 판단 — DECISIONS 4개 항목. 특히 무작위 기준선이 공지에서 너무 쉽게 겹치는 점(평가 전 결정).
- 다음 세션 첫 작업 — 맥에서 `cd inputgen && ./gradlew test installDist` 후 `dryrun/run-dryrun.sh ../../MergeGuard-lab/notice-lab docker`를 돌려 dry-01의 판정과 커밋 ID가 같은지 확인한다.

### 2026-12-18 (통합 2차) / Claude Code(Fable 5.2, 김수빈 요청) / 기준: 통합 1차 + 예약 실행기 연결 + 실행 서버 + 비교 화면(06:40 판)

- 변경 파일 — 예약 실행기 연결(lab/booking-lab-src, runner 소스 변경), server/, web/ 을 합쳤다. records/additions 네 파일의 내용을 AI_LOG.md, DECISIONS.md, 이 파일에 병합했다. 맥에서 덮어쓴 기존 파일 9개의 사본은 `~/Development/MergeGuard-backup-20261218-before-integration-03`에 있다.
- 실행 명령·결과·증거 위치 (김수빈 맥 `~/Development/MergeGuard`, 전체 약 14분)
  - backend `./gradlew clean test` — 80건 통과. backend/evidence/2026-12-18-mac-3.log
  - runner `./gradlew clean test installDist` — 21건 통과. runner/evidence/2026-12-18-runner-unit-mac-3.log
  - `runner/verify-m2.sh ... docker` — 실행기 리팩터링 뒤에도 공지 여덟 경우가 이전 맥 결과와 같다(4분 46초). runner/evidence/2026-12-18-m2-docker-mac-3.log
  - `lab/build-booking-lab.sh` — 커밋 main 3d9a76f, fix/book-checks-db 9eed0ea 일치. `runner/verify-booking.sh ... docker` — 일곱 경우 모두 클라우드와 같다(5분 18초): 1 MERGE_ONLY 3건(겹침 10분), 2 재실행 일치, 3 FIXED에서 3건 해결, 4·5·6 PASS, 7 INCONCLUSIVE. runner/evidence/2026-12-18-booking-docker-mac.log
  - server `./gradlew clean test` — 34건 통과. `./gradlew bootRun` 후 `./verify-server.sh` — 실행 VIOLATION 8건, 재실행 비교 네 항목 true와 원본 기록 해시 동일, 수정본에서 모두 해결, 거절 4종, 없는 실행 404. server/evidence/2026-12-18-server-test-mac.log, -server-e2e-mac.log
  - web `npm ci && npm test` — 19건 통과, `npm run build` 성공(Node 22.23.3). web/evidence/2026-12-18-web-test-mac.log, -web-build-mac.log
- 클라우드와 다른 점(판정 영향 없음) — 맥에서는 빌드 성공 시 build.log가 0바이트다(클라우드의 내용은 JAVA_TOOL_OPTIONS 안내문). 입력 거절 상세 문구가 맥에서는 한국어로 나온다(오류 코드는 같음).
- 남은 문제와 미실행 검증 — 맥의 기본 Node가 18.20.8이라 웹 실행 전 `nvm use 22`가 필요하다. 화면과 서버를 함께 띄운 확인은 아직 없다. 미완성 실행 runs/R20261218-061649-68d0은 run.json이 없어 화면 목록에서 빠진다. Git 저장소 아님(커밋 없음).
- 사람이 확인할 판단 — records/DECISIONS.md의 검토 대기 항목 전체. 역할별 초안(화면, 예약 규칙, 평가 준비)의 검토(김수빈).
- 다음 세션 첫 작업 — 입력 생성(inputgen/)과 화면 수정분(판정 없는 실행 표시, 테스트 20건)을 맥에 반영해 검증한다.

### 2026-12-18 (통합 3차, 맥 시연) / Claude Code(Fable 5.2, 김수빈 요청 "한번 맥북에 프로그램 실행시켜봐") / 기준: 통합 2차 + 화면 새 판(실제 서버 연결, 예약 화면) + 입력 생성

- 변경 파일 — MergeGuard-integration-05.zip(web/, inputgen/, records/, STATUS.md, .gitignore)을 맥 기준 폴더에 풀었다. 덮어쓰기 전 백업은 `~/Development/MergeGuard-backup-20261218-before-integration-05`. 통합 담당은 코드를 고치지 않았다. 기록에서 팀원 몫으로 남긴 검토 표기를 "검토 대기(김수빈)"으로 바꿨다.
- 실행 명령·결과·증거 위치 (김수빈 맥 `~/Development/MergeGuard`)
  - 1차 시연(화면 06:40 판 + 서버): 화면 "새 실행"에서 공지 겹침 접수, R20261218-070201-a891, VIOLATION, MERGE_ONLY 8건(S23~S30), BASE 0·A 30·B 20·MERGED 50건, 64.4초. 접수 직후 결과 화면이 하얗게 비는 오류가 있었다(아래 오류 항목). records/screens/2026-12-18-demo-*.png
  - web `npm ci && npm test` — 27건 통과, `npm run build` 성공. web/evidence/2026-12-18-web-mac-2.log
  - 2차 시연(화면 새 판 + 서버에 booking-lab 프로젝트를 실행 인자로 추가): 화면에서 세 건 접수. 공지 겹침 R20261218-071056-d4ac VIOLATION MERGE_ONLY 8건, MERGED 50건, 51.8초. 예약 겹침 R20261218-071153-f314 VIOLATION MERGE_ONLY 3건(10분 겹침), 56.2초. 예약 맞닿음 R20261218-071307-3456 PASS, 40.3초. 약 0.4초 간격 관찰에서 빈 화면과 브라우저 오류 0건, 새로고침 없이 실행 중에서 결과로 바뀌었다. 예약 화면과 #/pair 화면 정상. records/screens/2026-12-18-demo2-*.png(14장), server/evidence/2026-12-18-demo-server.log, web/evidence/2026-12-18-demo-web.log
  - inputgen `./gradlew test installDist` — 37건 통과. inputgen/evidence/2026-12-18-inputgen-mac.log
  - `inputgen/dryrun/run-dryrun.sh` (Docker, 12분 14초) — dry-01은 EXISTING NEGATIVE, RANDOM POSITIVE, AI POSITIVE, 병합 커밋 0337292. dry-02·dry-03은 전부 INCONCLUSIVE. check-csv 통과. 판정은 클라우드와 같고 시간만 다르다. 결과는 inputgen/dryrun/runs-dryrun-mac.csv, 로그 inputgen/evidence/2026-12-18-dryrun-mac.log
- 클라우드와 다른 점 — 시험 실행 스크립트는 기존 runs-dryrun.csv(클라우드 결과 9줄)에 이어 쓰므로 그대로 다시 돌리면 사례가 중복돼 check-csv가 실패한다. 맥에서는 CSV 경로만 바꾼 임시 사본으로 돌렸고 원본 스크립트와 CSV는 그대로다.
- 남은 문제와 미실행 검증 — 위 스크립트 수정. 화면에서 수정본(FIXED) 포함 실행과 재실행 비교는 맥 화면으로 확인하지 않았다(서버 검증 스크립트로만 확인). 맥 디스크 여유 8.5GB.
- 사람이 확인할 판단 — records/DECISIONS.md의 검토 대기 항목 전체(김수빈).
- 다음 세션 첫 작업 — 시험 실행 스크립트의 CSV 이어 쓰기 문제를 고치고 맥에서 다시 확인한다.
- 추가(같은 날 16:29 KST) — 시험 실행 스크립트를 고쳤다(입력 생성 작업). 세 번째 인자로 결과 CSV 경로를 받고, 없으면 실행마다 `runs-dryrun-<시각>.csv`를 새로 만들며, 이미 있는 파일을 지정하면 종료 코드 64로 멈춘다. 클라우드 임시 폴더에서 거부와 새 파일 생성만 확인했고 전체 배치는 다시 돌리지 않았다. 맥 반영은 통합 묶음 6차.

### 2026-12-18 (화면 재설계) / Claude Code(김수빈 요청)

- 변경 파일 — `web/src/` 전반(새 파일 `components/BranchPicker.tsx`, `screens/visual.test.tsx` 등), `web/index.html`, `web/README.md`, `web/DESIGN.md`(새 파일). 서버와 실행기는 바꾸지 않았다.
- 실행 결과 — `npm test` 60건 통과, `npm run build` 성공, oxlint 오류 0건. 화면에서 실행한 R20261218-074846-f526 해결 확인. 새 폼으로 시험 복사본에서 R20261218-083803-9710 실행.
- 남은 문제 — 수정안 채택 뒤의 화면은 실제 서버에서 확인하지 않았다(채택은 김수빈 몫). 등록 프로젝트의 실행 결과는 시험 복사본에서만 확인했다. 화면 낭독기, Safari, axe 검사는 하지 않았다.
- 사람이 확인할 판단 — 새 화면 디자인과 문구, shop-lab 규칙 `PAYABLE_NOT_NEGATIVE` 승인 여부, 세 분석의 제안(입력, 원인 설명, 수정안) 채택 여부(김수빈).

### 2026-12-18 (AI 작업 흐름) / Claude Code(김수빈 요청)

- 변경한 파일 — `plugin/`(새 폴더), `server/`, `runner/`, `backend/src/*/java/mergeguard/custom/`, `lab/shop-lab-src`, `lab/build-shop-lab.sh`, `docs/QUICKSTART.md`. `web/`은 바꾸지 않았다.
- 실행 명령과 결과 — 각 모듈 `./gradlew clean test`: backend 97, runner 26, inputgen 37, server 51건 통과. 실제 Docker 실행은 AX-01의 표.
- 실패와 미확인 — 별도 Claude Code 세션은 로그인이 없어 진행하지 못했다. 새 화면과 v1.2 서버의 연결은 서버를 다시 켠 뒤 확인해야 한다.
- 다음 첫 작업 — 로그인한 Claude Code에서 `docs/QUICKSTART.md` 순서대로 shop-lab에 `/mergeguard:check feature/coupon feature/point`를 실행하고, 화면에서 수정안을 채택해 재검증까지 캡처한다.

### 2026-12-18 (통합 4차, 전체 검증과 재실행) / Claude Code(Fable 5.2, 김수빈 요청 "다 되고 나면 다시 실행하고 알려줘") / 기준: 통합 3차 + 화면 재설계 + AI 작업 흐름

- 변경 파일 — 통합 담당은 소스를 고치지 않았다. 화면 재설계와 AI 작업 흐름 작업이 맥 기준 폴더에 직접 합친 뒤의 상태를 검증했다. 두 작업의 records/additions 기록을 AI_LOG.md, DECISIONS.md, 이 파일에 합쳤다.
- 실행 명령·결과·증거 위치 (김수빈 맥 `~/Development/MergeGuard`)
  - 테스트 263건 통과: backend 97, runner 26, server 51, inputgen 37, web 52(처음 41건, 디자인 추가분 반영 뒤 최신 코드로 다시 실행), web 빌드 성공. 각 모듈 evidence/2026-12-18-<모듈>-mac-full.log, web은 web-mac-full-2.log
  - Docker 회귀: 공지 여덟 경우와 예약 일곱 경우 모두 이전 맥 판정과 같다. 공지 7번의 빌드 실패 안내 문구만 바뀌었다. runner/evidence/2026-12-18-m2-docker-mac-full.log, -booking-docker-mac-full.log
  - 서버를 `server/bin/mergeguard start`로 다시 띄웠다(8080). `/api/projects`, `/api/analyses`, MCP(도구 13개) 응답 확인. 화면(5173)에서 공지 겹침 R20261218-082003-bd94 VIOLATION MERGE_ONLY 8건, 예약 겹침 R20261218-082141-c8b2 VIOLATION MERGE_ONLY 3건. 빈 화면 없음. records/screens/2026-12-18-demo3-*.png, server/evidence/2026-12-18-demo3-server.log, web/evidence/2026-12-18-demo3-web.log
  - 독립 평가용 고정 스냅샷: MergeGuard-eval-snapshot.zip(backend, runner, inputgen, lab, docs, prompts, records, examples, 387개 파일, 747,894바이트, SHA-256 be78fa5d8db21ea8f1966a05e980753b76886cd144f794d1ff9116247e507774, 2026-12-18 17:29:20 KST 생성). 평가 정답 폴더는 포함하지 않았고 열지 않았다.
- 남은 문제와 미실행 검증 — `/mergeguard:check` 대화는 맥의 터미널용 Claude Code가 로그아웃 상태라 실행하지 않았다(로그인은 김수빈). 예약 프로젝트 기본 브랜치 조합이 Git 충돌로 끝나는 문제는 서버 쪽에서 고쳤으나(권장 쌍 제공, server 테스트 52건) 8080 서버 재시작 전이다. 잘못 접수한 Git 충돌 실행 1건(R20261218-082055-78bc)이 이력에 있다. 쇼핑몰 프로젝트는 규칙 1건이 승인 대기다. 맥 디스크 여유 5~7GB.
- 사람이 확인할 판단 — records/DECISIONS.md의 검토 대기 항목 전체, 쇼핑몰 규칙 승인(김수빈).
- 다음 세션 첫 작업 — 평가가 끝나면 서버를 새 빌드로 다시 띄우고, 평가 결과로 세 방식 비교표를 만든다.

### 2026-12-18 (통합 5차, 최종 화면 검증) / Claude Code(Fable 5.2, 김수빈 요청 "너가 에이전트들 다 만들어서 목표까지 자동으로 다 진행해봐") / 기준: 통합 4차 + 화면 최종 수정 + 예약 권장 브랜치 쌍(서버)

- 변경 파일 — 통합 담당은 소스를 고치지 않았다. 화면 재설계 기록의 갱신분과 AI 작업 흐름 기록의 AX-02, AX-03을 AI_LOG.md, DECISIONS.md, 이 파일에 합쳤다.
- 실행 명령·결과·증거 위치 (김수빈 맥 `~/Development/MergeGuard`, 17:57 KST부터)
  - `./gradlew cleanTest test` — backend 97건, runner 26건, server 52건, inputgen 37건 통과. web `npm ci && npm test && npm run build` — 58건 통과, 빌드 성공. 각 모듈 evidence/2026-12-18-<모듈>-mac-final.log
  - backend, runner 소스는 평가 스냅샷(17:29 KST) 이후 바뀌지 않아 Docker 회귀는 다시 돌리지 않았다(통합 4차 결과 사용).
  - 서버는 `server/bin/mergeguard start`(추가 인자 없음)로 재시작했다. `/api/projects`의 세 프로젝트에 권장 브랜치 쌍이 붙는다(예약은 feature/extend, feature/book). server/evidence/2026-12-18-demo4-server.log
  - 화면에서 접수: 공지 R20261218-085851-cf5a VIOLATION MERGE_ONLY 8건(66.9초), 예약 R20261218-090022-ac14 VIOLATION MERGE_ONLY 3건(66.7초), 그 전 재시작 확인 때 예약 R20261218-083643-b2e1 VIOLATION MERGE_ONLY 3건. AI 분석 화면 세 건(A20261218-080446-ee03, A20261218-084609-03c5, A20261218-084643-1aa5)이 실제 서버 응답으로 열린다. 문서화된 `/ai` 404 외 콘솔 오류와 빈 화면 없음. records/screens/2026-12-18-final-*.png(10장)
- 남은 문제와 미실행 검증 — 수정안 채택 뒤 화면(브랜치 생성, 재검증)은 사람 채택 전이라 실제 서버에서 확인하지 않았다. `/mergeguard:check` 슬래시 명령 경로는 맥의 터미널용 Claude Code 로그인 전이라 미확인. 쇼핑몰 프로젝트 규칙 1건 승인 대기. 맥 디스크 여유 5.6GB라 추가 Docker 실행 전 확인이 필요하다.
- 사람이 확인할 판단 — AI 수정안 채택 여부, 쇼핑몰 규칙 승인, records/DECISIONS.md의 검토 대기 항목(김수빈).
- 다음 세션 첫 작업 — 독립 평가 결과가 나오면 세 방식 비교표를 원본 로그와 대조해 docs와 STATUS에 반영한다.

### 2026-12-18 (M4 독립 평가 20건) / Claude Code(Fable 5.2, 김수빈 요청) / 기준: 고정 스냅샷 MergeGuard-eval-snapshot.zip(sha256 be78fa5d…)

- 변경 파일 — 제품 코드 변경 없음. records/runs.csv에 60행 추가(final_label은 비움), records/eval-run/(평가조건.md, runs.csv 원본, MergeGuard-eval-run-evidence.zip), records/additions/2026-12-18-eval-run.md. 평가 정답 자료는 개발 폴더에 가져오지 않았다.
- 실행 명령·결과·증거 위치 (Claude 클라우드 환경, 17:48~19:29 KST) — `mergeguard-inputs batch` 20회(Docker 격리, 사례당 입력 5개), `check-csv` 통과. 추가 입력 200개 모두 실행, 형식 오류·중복·실행 실패 0, 미판정 0. 채점은 정답표를 가진 별도 작업이 했다.
  - 충돌 10건 발견: EXISTING 0, RANDOM 3, AI 10. 정상 10건 오탐: 세 방식 모두 0. 공지는 RANDOM 3/5, AI 5/5. 예약은 RANDOM 0/5, AI 5/5.
  - 최초 재현 시간 중앙값: RANDOM 55,356ms(3건), AI 68,622ms(10건). 전체 표와 한계는 records/AI_LOG.md의 M4-EVAL-01.
- 남은 문제와 미실행 검증 — 맥에서 재현하지 않았다. 사례와 정답도 Claude(격리된 별도 작업)가 만들었고 사람이 만든 사례에서의 결과는 확인하지 않았다. 브랜치 쌍 20건, 실험용 서비스 두 개에 한정된 결과다.
- 사람이 확인할 판단 — 사례 20건과 판정 근거, 집계표(김수빈).
- 다음 세션 첫 작업 — 이 수치로 활용보고서와 발표 자료를 만든다.

### 2026-12-18 (M5 새 폴더 재현 확인) / Claude Code(Fable 5.2, 김수빈 요청) / 기준: MergeGuard-repro-src.zip(sha256 9b2b0ea3e3acc8b5580046f35ffb3c085543b9a257705fa6e88bc65e5c7ad7a4, 1,692개 파일, 19:34 KST)

- 변경 파일 — 제품 코드 변경 없음. records/additions/2026-12-18-repro-check.md 와 records/repro-check/(재현 로그와 화면)를 추가하고 AI_LOG.md에 M5-REPRO-01을 합쳤다.
- 실행 명령·결과·증거 위치 (Claude 클라우드 환경의 Linux 새 폴더, submission/실행_안내서.md 순서대로) — 실험 저장소 커밋 ID 전부 일치(공지, 예약, 쇼핑몰). verify-m2 여덟 경우와 verify-booking 일곱 경우 기대값 일치. 화면 제출로 위반 8건, 수정본 해결, 재실행 일치. 테스트 backend 97, runner 26, server 52, inputgen 37, web 58 통과. records/repro-check/
- 남은 문제(재현 확인이 보고, 미수정)
  1. 점검 시작 화면의 기본 "시험할 상황"이 notice-disjoint(겹침 없음)라 안내서 7절대로 프로젝트와 브랜치만 고르고 시작하면 PASS가 나온다.
  2. web의 npm test, build, dev:fixtures가 먼저 ../runs를 web/public/fixtures로 덮어써서, 안내서 5절 뒤에는 묶음의 표본 기록이 새 실행으로 바뀌고 보고서가 인용한 실행 ID가 기록 화면에서 사라진다.
  3. 보고서 대조표가 근거로 든 runs/<ID>/run.json과 server/data/runs의 실행 기록이 묶음에 없다. 최종 제출 묶음에는 runs/와 server/data/runs/를 넣어야 한다(제출_전_점검표 41행).
  4. AI 분석이 없는 실행마다 /api/runs/<ID>/ai 404가 콘솔에 찍힌다(사소).
  5. shop-lab을 만든 뒤에도 켜져 있던 서버는 unavailable로 보여 준다(재시작 또는 등록 필요 여부 확인 필요).
  6. notice-overlap 입력 해시가 실행기 f7305d3b4680, 서버 1be1f5ffd1d2로 다르다(의도된 정규화인지 확인 필요).
- 사람이 확인할 판단 — 1번을 기본값 변경으로 풀지 안내서 수정으로 풀지는 Claude가 기본값 변경(겹치는 예시)을 권고로 진행한다. 최종 확인은 김수빈.
- 다음 세션 첫 작업 — 위 결함을 담당 작업에 넘겨 고치고, 실행 기록을 포함한 새 묶음으로 해당 부분만 다시 재현 확인한다.

### 2026-12-18 (통합 6차, 재현 결함 수정 검증) / Claude Code(Fable 5.2, 김수빈 요청) / 기준: 통합 5차 + 재현 확인 결함 수정(web, server)

- 변경 파일 — 통합 담당은 소스를 고치지 않았다. 화면 작업(기본 시험 상황을 겹치는 예시로, 테스트·빌드 때 표본을 다시 만들지 않음, 분석 없는 점검은 /ai 요청 안 함)과 서버 작업(AI 기록 없는 실행의 /ai 는 204, 입력 해시 차이 문서화, 쇼핑몰 등록 절차 안내)의 수정이 맥에 반영된 상태를 검증했다. 두 작업의 기록 갱신분을 AI_LOG.md 등에 합쳤다.
- 실행 명령·결과·증거 위치 (김수빈 맥, 20:05 KST 무렵)
  - `./gradlew cleanTest test` — backend 97, runner 26, server 55, inputgen 37 통과. web `npm ci && npm test && npm run build` — 60건 통과, 빌드 성공. 각 모듈 evidence/2026-12-18-<모듈>-mac-final2.log
  - web/public/fixtures 는 npm ci, test, build 전후 985개로 같고 해시 요약도 같다(재현 결함 2번 해결 확인).
  - backend, runner, inputgen 소스는 평가 스냅샷 이후 바뀌지 않았다.
  - 새 빌드 서버(8081)와 화면(5174)에서 기본값 그대로 "점검 시작": 공지 R20261218-111057-4063 VIOLATION MERGE_ONLY 8건, 예약 R20261218-111205-e21b VIOLATION MERGE_ONLY 3건. 콘솔 오류 0건, /ai 는 204(재현 결함 1번, 4번 해결 확인). 세 프로젝트 모두 available. records/screens/2026-12-18-final2-*.png(8장), server/evidence/2026-12-18-demo5-server.log, web/evidence/2026-12-18-demo5-web.log
- 남은 문제와 미실행 검증 — 예전 빌드의 서버(8080)와 화면(5173)이 아직 떠 있다. 원격 실행이 이 두 프로세스를 김수빈의 직접 요청 없이는 끄지 않아, 새 빌드는 임시로 8081과 5174에 띄웠다(새 jar 는 server/build/libs-final2/). 두 서버가 같은 server/data 를 쓰므로 동시에 실행을 시작하지 않는다. server/projects/shop-lab/project.json 에 맥 절대 경로가 있어 제출 묶음에서는 server/projects/ 를 뺀다. 맥 디스크 여유 6.3GB.
- 사람이 확인할 판단 — 예전 서버와 화면 종료(김수빈), AI 수정안 채택, 쇼핑몰 규칙 승인, 검토 대기 항목.
- 다음 세션 첫 작업 — 새 묶음(runs/, server/data/runs/ 포함)으로 재현 확인을 다시 받는다.

### 2026-12-18 (M5 수정 묶음 재확인) / Claude Code(Fable 5.2, 김수빈 요청) / 기준: MergeGuard-repro-src-2.zip(sha256 8be17df7139f75ecd42c0453713e25a16295f9ad3aff412a81c3d1f9d006ece4, 3,156개 파일, 20:19 KST)

- 변경 파일 — 제품 코드 변경 없음. records/additions/2026-12-18-repro-check.md 갱신, AI_LOG.md에 M5-REPRO-02 추가, records/repro-check/recheck/ 추가.
- 실행 명령·결과·증거 위치 (Claude 클라우드 환경의 세 번째 빈 폴더) — 기본값 그대로 공지 위반 8건(R20261218-112854-9d62), 예약 3건(R20261218-112950-71c4). npm ci, test, build 전후 web/public/fixtures 985개 해시 동일. /ai 204, 콘솔 오류 0. 서버를 켠 채 shop-lab 등록 후 재시작 없이 available. 안내서 7, 8, 9절 그대로 동작. 테스트 97, 26, 55, 37, 60(합계 275)으로 보고서 수치와 일치. 인용 실행 5건과 runs/ 기록 존재. runner, backend, lab은 내용이 같아 verify 스크립트는 다시 돌리지 않았다. records/repro-check/recheck/
- 남은 문제와 미실행 검증 — `mergeguard register`가 성공해도 종료 코드가 2다(규칙 미승인 때문으로 보임, 0으로 바꾸거나 안내서에 한 줄 필요). 실행 기록 121개 파일에 /Users/USER 절대 경로가 남아 있다(증거 원본이라 그대로 둠, 김수빈 판단 사항).
- 사람이 확인할 판단 — 절대 경로를 제출용 사본에서 치환할지(김수빈).
- 다음 세션 첫 작업 — 시연 서버와 화면을 원래 주소로 옮긴다.

### 2026-12-19 (규칙 승인과 수정안 채택) / Claude Code(Fable 5.2, 김수빈 요청) / 기준: 맥의 ~/Development/MergeGuard, 서버 PID 61712(8080), 화면 5173

- 변경 파일 — 제품 소스와 문서 변경 없음. records/AI_LOG.md 에 ADOPT-01, records/DECISIONS.md 에 "대리 승인의 기록 방식" 추가, records/screens/2026-12-18-adopt-10 ~ 17 (20장).
- 실행 명령·결과·증거 위치 — 김수빈의 허락으로 화면에서 쇼핑몰 규칙 PAYABLE_NOT_NEGATIVE 승인, 공지 P4 와 예약 P5 수정안 채택. 쇼핑몰 기본 예제 R20261218-152134-0f9a 문제 없음. 공지 재검증 R20261218-152315-b56f 위반 2건 해결, 예약 재검증 R20261218-152443-5870 위반 3건 해결. 쇼핑몰 AI 제안 입력 P1 R20261218-152608-baf5 위반 1건(payable -3000). 실험 저장소에 mergeguard/fix-ee03-p4(ac6c37c), mergeguard/fix-03c5-p5(dac8933) 두 브랜치만 늘었고 기존 브랜치는 그대로. 콘솔 오류와 서버 로그 오류 0.
- 남은 문제와 미실행 검증 — 화면에 승인자 칸이 없어 결정 기록은 "웹에서"로만 남는다. 규칙 승인 직후 등록 상태의 규칙 줄이 새로 열기 전까지 갱신되지 않는다. 수정 브랜치를 다른 입력으로는 재검증하지 않았다. 디스크 여유 3.3GB.
- 사람이 확인할 판단 — 승인한 규칙 문구와 채택한 수정안 두 건의 내용 검토(김수빈). 보고서에서 승인 주체를 어떻게 적을지.
- 다음 세션 첫 작업 — 제출 묶음을 다시 묶을 때 이번 실행 4건과 새 화면 캡처를 포함하고, 서버 로그의 계정명 8곳을 사본에서 바꾼다.

### 2026-12-19 (통합 7차, 맥 새 폴더 재현과 제출 묶음 초안) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고") / 기준: 통합 6차 + 시연 프로세스 교체(서버 PID 61712, 화면 PID 62506)

- 변경 파일 — 제품 소스와 문서 변경 없음. records/repro-check/mac/(맥 재현 로그와 캡처) 추가. 맥의 ~/Documents/Claude/MergeGuard-submission-draft.zip 생성(제품 폴더 밖).
- 실행 명령·결과·증거 위치 (김수빈 맥, 2026-12-18 23:55~2026-12-19 00:17 KST)
  - 시연 프로세스 교체(2026-12-18 22:27 KST): 예전 판(8080, 5173)과 임시 판(8081, 5174)을 끄고 새 빌드를 8080, 5173에 띄웠다. server 테스트 55건 통과, 기본값 점검 R20261218-132838-ecb7 MERGE_ONLY 8건. server/evidence/2026-12-18-demo6-server.log, records/screens/2026-12-18-final3-*.png
  - 맥 새 폴더 재현(MergeGuard-repro-src-2.zip, submission/실행_안내서.md 순서): 실험 저장소 세 개의 커밋 ID가 안내서와 모두 일치. 테스트 backend 97, runner 26, server 55, inputgen 37, web 60 통과. 화면 기본값 점검 R20261218-150449-b465 위반 8건(63.9초). `verify-m2.sh` Docker 여덟 경우 기대와 일치(5분 25초). 임시 폴더와 임시 서버는 정리했다. records/repro-check/mac/
  - 제출 묶음 초안: 3,228개 파일, 65,223,880바이트, sha256 958ddb71e632552b5303c8b6a4de9eeea084a7958ed11b5981d9fa7dfc57f4a9. 사본에서만 `/Users/<계정명>`을 `/Users/USER`로 치환(151개 파일, 246줄)하고 `제출본_안내.md`에 그 사실을 적었다. 규칙 승인과 수정안 채택(ADOPT-01) 전 시점의 묶음이다.
- 남은 문제와 미실행 검증 — `verify-booking.sh`의 맥 새 폴더 재현은 디스크 여유(3.6GB) 때문에 돌리지 않았다(클라우드 새 폴더에서는 통과). 초안에 서버 시작 로그의 "started by <계정명>" 8곳이 남아 있다. 화면을 5173이 아닌 포트로 띄우면 점검 시작이 403으로 거절되며 서버에 `--mergeguard.cors-origins`를 줘야 하는데 안내서에 설명이 없다. 규칙 승인과 채택은 첫 시도에서 맥의 권한 설정이 대리 클릭을 막아 하지 않았고, 김수빈의 허락("너가 허용해 허락함") 뒤에 진행했다(위 "규칙 승인과 수정안 채택" 항목). 맥 디스크 여유 3.2GB.
- 사람이 확인할 판단 — 승인한 규칙과 채택한 수정안의 내용, 보고서의 승인 주체 표기, 제출(김수빈).
- 다음 세션 첫 작업 — 공식 양식 도착 후 최종 제출 묶음을 다시 만든다.

### 2026-12-19 (통합 8차, 최종 수치 확정) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고") / 기준: 통합 7차 + 규칙 승인과 수정안 채택 + 화면 상태 줄 수정

- 변경 파일 — 통합 담당은 소스를 고치지 않았다. 화면 작업이 규칙 승인 직후 상태 줄이 갱신되지 않던 결함을 고쳤다(web 테스트 61건).
- 실행 명령·결과·증거 위치 (김수빈 맥, 2026-12-19 00:36 KST, Docker 미사용) — `./gradlew cleanTest test`: backend 97, runner 26, server 55, inputgen 37 통과. web `npm ci && npm test && npm run build`: 61건 통과, 빌드 성공. 합계 276건, 실패 0. 각 모듈 evidence/2026-12-19-<모듈>-mac-final4.log. 쇼핑몰 프로젝트 화면의 등록 상태 줄이 "승인된 규칙 1개"로 보이고 콘솔 오류가 없다. backend, runner, inputgen 소스는 평가 스냅샷(2026-12-18 17:29 KST) 이후 바뀌지 않았다.
- 남은 문제와 미실행 검증 — 이 최종 코드로는 Docker 회귀를 다시 돌리지 않았다(판정·실행 로직이 바뀌지 않아 통합 4차와 재현 확인 결과를 쓴다). `/mergeguard:check` 슬래시 명령 경로는 맥의 터미널용 Claude Code 로그인 전이라 미확인. 맥 디스크 여유 3.8GB.
- 사람이 확인할 판단 — 승인한 규칙과 채택한 수정안의 내용, 검토 대기 항목 전체, 제출(김수빈).
- 다음 세션 첫 작업 — 활용보고서 공식 양식이 오면 문서를 옮겨 적고 최종 제출 묶음을 다시 만든다.

### 2026-12-19 (실사용 연결) / Claude Code(Fable 5.2, 김수빈 요청 "그러면 완전 실사용까지 가능하게 디벨롭하자") / 기준: 통합 8차

- 변경 파일 — backend `custom/Adapter.java`(+`AdapterTest`), runner `HttpProbe`·`Domain`·`CustomDomain`·`FourVersionRunner`·`Main`·새 `Smoke`(+`CustomDomainTest`), server `Cli`·`CustomProjects`·`AppConfig`·`MergeGuardProperties`·`RunController`·`build.gradle.kts`·`bin/mergeguard`(+`RealUseCliTest`, `WebAndSystemTest`), web `Ai.tsx`·`ProjectScreen.tsx`·`api/client.ts`·`api/http.ts`·`index.css`(+`realuse.test.tsx`), 새 `lab/stockroom-src`·`lab/build-stockroom-lab.sh`, 문서 `docs/QUICKSTART.md`·`server/README.md`·`server/API.md`(v1.3)·플러그인 `setup` 안내와 README. 등록 `server/projects/stockroom/`.
- 된 것 — 저장소에 MergeGuard 코드를 넣지 않고 연결(기능은 소스 파일로 구분), Maven 지원, `mergeguard try` 연결 시험, 저장소 폴더에서 `mergeguard register`, `mergeguard start` 하나로 화면까지(`http://127.0.0.1:8080`), 화면의 "프로젝트 추가" 3단계 안내. 시험 저장소 stockroom으로 등록부터 위반 발견(R20261218-161256-e1c7, 56.2초), 수정안 채택, 재검증 해결(R20261218-161447-f83f, 85.5초)까지 확인. 같은 서비스의 Maven 판도 같은 위반을 찾음(R20261218-162410-af7c, 29초).
- 실행 명령·결과·증거 위치 (김수빈 맥, 2026-12-19 01:20~01:37 KST)
  - `./gradlew test`: backend 104, runner 30, server 64, inputgen 37 통과. web `npm test` 64 통과, `npm run build` 성공, lint는 기존 경고 4건만. 합계 299건(이전 276건), 실패 0. 각 모듈 `evidence/2026-12-19-realuse-*-test.log`(runner는 `./gradlew test installDist` 종료 코드 0, 건수는 build/test-results 집계).
  - Docker 회귀: `runner/verify-m2.sh`(공지 8경우), `runner/verify-booking.sh`(예약 7경우)를 이 코드로 다시 돌렸다. 버전별 실행 상태, 팀 테스트, 관측 수, 판정, 종료 코드 줄을 2026-12-18 맥 기록(`2026-12-18-m2-docker-mac-full.log`, `2026-12-18-booking-docker-mac-full.log`)과 실행 ID만 가리고 비교해 차이 0줄. `runner/evidence/2026-12-19-realuse-verify-m2.log`, `…-verify-booking.log`. 실행 기록은 저장소의 `runs/`를 늘리지 않으려고 임시 폴더에 썼다(`runs/`는 59건 그대로).
  - 화면: 새 판 서버를 8081에 띄워 홈, 프로젝트, 분석, 결과, 재검증 화면 확인. `records/screens/2026-12-19-realuse-*.png`.
- 평가 스냅샷과의 관계 — backend와 runner가 스냅샷 이후 바뀌었다. 20건 평가는 다시 돌리지 않았고 스냅샷 기준 결과다. 공지·예약의 실행과 판정이 그대로인 근거는 위 회귀 비교와 기존 테스트 통과다. 상세는 records/AI_LOG.md REALUSE-01.
- 시연 서버 — 8080(PID 61712)과 5173(PID 62506)은 통합 작업이 띄운 옛 판 그대로다. 옛 판은 새 형식의 stockroom 연결 파일을 읽지 못해 그 프로젝트만 연결 파일 오류로 보인다. 새 판은 8081(`MERGEGUARD_JAR=build/libs-next/mergeguard-server.jar bin/mergeguard start --server.port=8081`)에 떠 있다. 8080을 새 판으로 바꾸는 일은 김수빈의 확인을 기다린다.
- 남은 문제와 미실행 검증
  1. `/mergeguard:setup`, `/mergeguard:check` 슬래시 명령을 별도 Claude Code 세션에서 실행하지 못했다(같은 MCP 도구를 직접 불러 확인).
  2. 실제 남의 프로젝트(외부 DB, 인증이 있는 앱)로는 써 보지 않았다. 시험은 Claude가 만든 합성 서비스 하나(Gradle 판, Maven 판)다. 인증이 필요한 API에 헤더를 보내는 기능은 없다.
  3. `mergeguard start`가 화면을 처음 빌드하는 경로(`npm ci`)는 이 맥에서 node_modules가 이미 있어 빌드만 확인했다. Windows 미확인.
  4. 기존 파일만 고친 브랜치는 `whenFile`로 기능 이름을 붙일 수 없다.
  5. 네 버전 실행은 여전히 순차다(Gradle 56초, Maven 29초).
  6. 제출 문서가 옛 수치를 담고 있다: `submission/실행_안내서.md`의 테스트 276건과 화면 주소 5173, 활용보고서의 테스트 건수와 "스냅샷 이후 backend·runner 변경 없음" 문장. 제출 묶음 초안 zip도 이 코드 이전 것이다.
- 사람이 확인할 판단 — 이 범위를 발표와 보고서에 넣을지, stockroom의 규칙과 수정안(Claude가 시험으로 누름), 8080 교체.
- 다음 세션 첫 작업 — 김수빈이 터미널 Claude Code에서 자기 저장소로 `/mergeguard:setup`을 한 번 돌려 본다.
- 디스크 여유 — 3.7GB.

### 2026-12-19 (실사용 연결 2: 로그인과 DB) / Claude Code(Fable 5.2, 김수빈 요청 범위, 조율 담당 전달) / 기준: 실사용 연결

- 된 것 — 로그인이 필요한 API(공통 헤더, 로그인 응답의 토큰 이어 쓰기, 세션 쿠키)와 DB가 있어야 켜지는 앱(DB 컨테이너를 바깥과 끊긴 전용 네트워크에 함께 띄움, 앱 환경변수). 로그인과 Postgres가 모두 필요한 시험 서비스로 네 버전 실행(R20261218-164255-2a01, 51초, 같은 위반 발견).
- 실행 명령·결과·증거 위치 — backend 111, runner 34, server 65 통과. 변경 뒤 공지·예약 대표 경우 각 1건이 전과 같은 판정. 상세는 records/AI_LOG.md REALUSE-02.
- 하지 못한 것 — 디스크 여유가 1.66GB로 내려가 멈췄다(기준 2GB). 화면을 처음부터 설치해 빌드하는 경로 확인, 이 변경을 담은 서버 jar와 화면 재빌드(8081은 실사용 연결 1 시점 빌드), web·inputgen 테스트 재실행, 전체 15경우 Docker 회귀 재실행.
- 테스트 합계 — backend 111, runner 34, server 65, inputgen 37(재실행 안 함), web 64(재실행 안 함). 합계 311.
- 다음 세션 첫 작업 — 디스크를 비운 뒤 `server`에서 `./gradlew bootJar`와 web 빌드, 전체 테스트와 `runner/verify-m2.sh`, `verify-booking.sh`를 다시 돌린다.

### 2026-12-19 (통합 9차, 실사용 판 검증과 시연 교체) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 2

- 변경 파일 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 증거 로그와 화면 캡처, 이 기록만 늘었다.
- 실행 명령·결과·증거 위치 (김수빈 맥, 2026-12-19 01:41~02:16 KST)
  - 전 모듈 테스트(현재 소스, 01:55): backend 111, runner 34, server 65, inputgen 37, web 64 통과. 합계 311건, 실패 0. 각 모듈 `evidence/2026-12-19-<모듈>-mac-realuse2-final.log`. 실사용 연결 2에서 다시 돌리지 못했던 web, inputgen도 이번에 다시 돌렸다.
  - 독립 평가 스냅샷(2026-12-18 17:29 KST, MergeGuard-eval-snapshot.zip)과 현재 소스 비교: 판정 코드(backend의 notice, booking, verdict), 공지·예약 도메인(runner `NoticeDomain`, `BookingDomain`)과 프로브(`NoticeProbe`, `BookingProbe`), inputgen은 바이트 단위로 같다. 달라진 것은 공통 실행 경로인 runner `FourVersionRunner`, `Domain`(훅 추가), `Isolation`, `probe/ProbeCall`, `probe/HttpProbe`, `Main`, `CustomDomain`과 backend `custom/Adapter`다.
  - Docker 회귀(현재 빌드): `runner/verify-m2.sh` 공지 8경우(02:02~02:08), `runner/verify-booking.sh` 예약 7경우(02:08~02:15), 두 스크립트 모두 종료 코드 0. 버전별 실행 상태, 팀 테스트, 관측 수, 판정, 종료 코드 줄을 2026-12-18 맥 기록(`2026-12-18-m2-docker-mac-full.log`, `2026-12-18-booking-docker-mac-full.log`)과 실행 ID만 가리고 비교해 차이 0줄(조율 세션 비교는 각 75줄, 이 기록을 쓰며 다시 한 비교는 공지 67줄, 예약 68줄). `runner/evidence/2026-12-19-m2-docker-mac-realuse2-final.log`, `2026-12-19-booking-docker-mac-realuse2-final.log`. 실행 기록은 임시 폴더에 썼다.
  - 01:41 실행의 오류: `verify-m2.sh` 2번 경우(재실행)가 `NoClassDefFoundError: mergeguard/runner/Domain$Judged`로 멈췄다(`runner/evidence/2026-12-19-m2-docker-mac-realuse.log`). 다른 작업이 실행 중에 runner jar를 다시 빌드한 시간과 겹쳤다. 빌드가 끝난 뒤 02:02 재실행에서는 8경우 모두 재현되지 않았다.
  - 시연 교체: 2026-12-19 01:56:25 KST에 `server/bin/mergeguard start`로 현재 빌드를 8080 한 주소(`http://127.0.0.1:8080`, 서버가 화면도 함께 내보냄)에 띄웠다. 옛 판 서버(8080, PID 61712), 옛 화면 개발 서버(5173, PID 62506), 임시 새 판(8081, PID 23765)은 종료했다. 기록 시점에 8080은 PID 81497 하나만 열려 있고 5173, 8081은 쓰지 않는다. `server/evidence/2026-12-19-demo7-server.log`
  - 화면 확인(8080): 공지 기본 예제 R20261218-165727-af71 위반 8건(NOTICE_DUPLICATE, 모두 MERGE_ONLY), 예약 기본 예제 R20261218-165840-b1e8 위반 3건(BOOKING_OVERLAP, BOOKING_RESPONSE, BOOKING_STATE, 모두 MERGE_ONLY). `records/screens/2026-12-19-realuse-swap-*.png`(12장)
  - 디스크 정리: 허용 범위 안의 후보를 다 합쳐도 약 70MB라 지운 것이 없다(목록은 맥의 ~/Documents/Claude/mg-sync/cleanup-20261219.md).
- 남은 문제와 미실행 검증 — `/mergeguard:check` 슬래시 명령 경로 미확인. 확장판(실사용 연결 1, 2 포함) 기준의 새 폴더 재현은 하지 않았다(새 폴더 재현은 통합 7차 시점 코드까지만 했다). 20건 평가는 스냅샷 기준 결과 그대로이고 다시 돌리지 않았다. `submission/` 문서는 통합 담당이 고치지 않았다(문서 작업이 02:04~02:16에 311건과 8080으로 갱신했고, 통합 담당은 그 내용을 대조하지 않았다). 디스크 여유 2.6GB(기록 시점).
- 사람이 확인할 판단 — 검토 대기(김수빈): 8080을 현재 빌드로 바꾼 일의 사후 확인, 실사용 연결 범위를 발표와 보고서에 넣을지, 승인한 규칙과 채택한 수정안의 내용, 제출.
- 다음 세션 첫 작업 — 제출 묶음 초안을 이 기록까지 넣어 다시 만든다(수치는 묶음 안 `제출본_안내.md`).

### 2026-12-19 (실사용 연결 3: 새 폴더 확인과 터미널 명령) / Claude Code(Fable 5.2, 김수빈 요청 범위, 조율 담당 전달) / 기준: 통합이 8080으로 교체한 판(테스트 311건)

- 변경 파일 — server `Cli.java`(`draft-rule`, `check`), `bin/mergeguard`(도움말 오류, 새 명령), 테스트 `RealUseCliTest`·`AiFlowTest`(+3건), 문서 `docs/QUICKSTART.md` 4·5번, `server/README.md`, `submission/실행_안내서.md` 9번과 12번.
- 된 것 — 빈 임시 폴더에서 소스만으로 시작(화면 `npm ci`부터 빌드), 등록, 연결 시험, 규칙 초안과 승인, 터미널 점검까지 됨. 상세는 records/AI_LOG.md REALUSE-03.
- 테스트 — server 68건 통과(이전 65). 다른 모듈은 바꾸지 않았다. 합계 311 → 314.
- 맞춰야 할 것 — 8080에 떠 있는 서버 jar는 이 변경 전 빌드라 `check`, `draft-rule` 명령이 없다(`server`에서 `./gradlew bootJar` 뒤 재시작 필요, 통합 담당). 제출 묶음 초안과 보고서의 테스트 건수(311 → 314), 실행 안내서 9번이 바뀌었다.
- 확인하지 못한 것 — Windows, 네트워크 없는 PC에서의 화면 첫 빌드, 플러그인 슬래시 명령, 남의 실제 프로젝트.

### 2026-12-19 (통합 10차, 실사용 연결 3 판 재검증과 시연 재시작) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 3

- 변경 파일 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 증거 로그, 화면 캡처, 서버 jar(다시 빌드), 화면에서 실행한 점검 2건의 서버 기록, 이 기록만 늘었다.
- 통합 9차(02:16 KST) 뒤 바뀐 파일(build, node_modules 제외, 02:33 확인) — server `bin/mergeguard`(02:26), `src/main/java/mergeguard/server/Cli.java`(02:28), 테스트 `RealUseCliTest.java`(02:28), `AiFlowTest.java`(02:29), 문서 `docs/QUICKSTART.md`, `server/README.md`, `submission/실행_안내서.md`, `records/additions/2026-12-19-realuse.md`, `STATUS.md`, `records/AI_LOG.md`(모두 02:32). 그리고 02:16:40~44에 `submission/`의 `src/report_content.py`, `_build/report.html`, `제출_전_점검표.md`, 활용보고서 초안 hwpx와 pdf(문서 작업, 통합 담당은 내용을 대조하지 않았다). 빌드 산출물은 `server/build`만 바뀌었다.
- 실행기 동일 여부 — backend, runner, inputgen, web의 `src`와 모듈 최상위 파일 중 02:02 이후 바뀐 것이 없다(가장 늦은 것: backend와 runner 01:44:42 테스트 파일, web 01:45:11, inputgen 12/18). runner 설치본(`runner/build/install/mergeguard-run`)의 jar와 실행 스크립트는 모두 01:42:34 그대로이고, 그보다 늦게 바뀐 backend·runner main 소스가 없다. 이번 테스트와 `mergeguard start`(안에서 `installDist`를 부름) 앞뒤로 runner jar, backend jar, 실행 스크립트의 SHA-256이 같다. 그래서 Docker 회귀 15경우는 다시 돌리지 않았고 통합 9차의 02:02~02:15 결과(12/18 기록과 차이 0줄)를 그대로 쓴다. 이번 변경은 서버의 터미널 명령(`Cli`)과 스크립트뿐이다.
- 실행 명령·결과·증거 위치 (김수빈 맥, 2026-12-19 02:33~02:39 KST)
  - 전 모듈 테스트(현재 소스): `./gradlew --no-daemon cleanTest test` backend 111, runner 34, inputgen 37, server 68 통과. web `npm test`(node 22.23.3) 64 통과. 합계 314건, 실패 0, 건너뜀 0. 각 모듈 `evidence/2026-12-19-<모듈>-mac-realuse3-final.log`. web은 `npm ci`와 `npm run build`를 다시 하지 않았다(소스와 package-lock이 01:55 빌드 뒤 바뀌지 않음).
  - 시연 재시작: 8080의 PID 81497이 통합 9차가 01:56:25에 띄운 서버임을 확인(명령줄 `java -jar build/libs/mergeguard-server.jar`, 작업 폴더 `server`, 시작 시각 일치)하고, 진행 중 실행이 없는 것(점검 30건과 분석 4건 모두 done, 컨테이너 0개)을 확인한 뒤 02:35:44에 종료했다. 같은 시각 `server/bin/mergeguard start`로 현재 소스를 다시 빌드(`bootJar`, jar 02:35)해 8080에 띄웠다. 새 PID 44460, `http://127.0.0.1:8080`. 화면은 01:55 빌드(`web/dist`)를 그대로 쓴다. jar의 `Cli`에 `draft-rule`, `check`가 들어 있다. `server/evidence/2026-12-19-demo8-server.log`(ERROR, WARN 0줄)
  - 화면 확인(8080): 공지 기본 예제 R20261218-173618-0988 위반 8건(NOTICE_DUPLICATE, 모두 MERGE_ONLY, 47.7초), 예약 기본 예제 R20261218-173730-581b 위반 3건(BOOKING_OVERLAP, BOOKING_RESPONSE, BOOKING_STATE, 모두 MERGE_ONLY, 49.2초). 12/18 기록의 기대값과 같다. 재시작 앞뒤로 기존 점검 30건과 분석 4건의 목록 응답이 바이트 단위로 같고, 실행 뒤 점검은 32건이다. 콘솔 오류 0, 실패한 요청 0. `records/screens/2026-12-19-realuse3-*.png`(7장)
- 남은 문제와 미실행 검증 — `mergeguard check`, `draft-rule`을 8080 서버를 상대로 직접 실행해 보지는 않았다(server 테스트 68건과 REALUSE-03의 임시 폴더 실행이 근거). `/mergeguard:check` 슬래시 명령 경로 미확인. 20건 평가는 스냅샷 기준 결과 그대로다. 제출 묶음은 이번에 만들지 않았다. 디스크 여유 6.0GB(기록 시점).
- 사람이 확인할 판단 — 검토 대기(김수빈): 8080을 다시 시작한 일의 사후 확인, 실사용 연결 범위를 발표와 보고서에 넣을지, 제출.
- 다음 세션 첫 작업 — 문서의 테스트 건수(314)가 맞춰진 뒤 제출 묶음 초안을 다시 만든다.

### 2026-12-19 (실사용 연결 4: 서버가 만든 ID, 빌드 함께 돌리기) / Claude Code(Fable 5.2, 김수빈 요청 범위)

- 변경 파일 — backend `custom/Adapter.java`(saveKey, buildParallel), runner `FourVersionRunner.java`·`Domain.java`·`CustomDomain.java`, 테스트 `AdapterAuthTest`(+2)·`HttpProbeAuthTest`(+1), 문서 `docs/QUICKSTART.md`, `plugin/mergeguard/skills/setup/SKILL.md`. 실행기 설치본(`runner/build/install`)을 새로 빌드했다.
- 테스트 — backend 113, runner 35, server 68, inputgen 37 통과, web 64(미변경, 재실행 안 함). 합계 314 → 317.
- 회귀 — Docker 공지 8, 예약 7경우 이전 로그와 차이 0줄. stockroom 55초 → 31초, 판정 같음.
- 맞춰야 할 것 — 8080 서버 jar는 이전 backend를 담고 있어 `saveKey`, `buildParallel`이 든 연결 파일을 거절한다(재빌드 필요). 제출 묶음과 보고서의 테스트 건수.
- 확인하지 못한 것 — 서버가 ID를 만드는 실제 앱, 메모리가 작은 PC에서 함께 빌드, Windows, 플러그인 슬래시 명령.

### 2026-12-19 (통합 11차, 실사용 연결 4 판 재검증과 시연 재시작) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 4

- 변경 파일 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 증거 로그, 화면 캡처, 서버 jar(다시 빌드), 화면에서 실행한 점검 2건의 서버 기록, 이 기록만 늘었다.
- 통합 10차(02:36 KST) 뒤 바뀐 파일(build, node_modules, dist 제외, 02:59 확인) — backend `src/main/java/mergeguard/custom/Adapter.java`(02:42:46), 테스트 `custom/AdapterAuthTest.java`(02:41:54). runner `CustomDomain.java`, `Domain.java`(02:42:46), `FourVersionRunner.java`(02:42:52), 테스트 `HttpProbeAuthTest.java`(02:41:54). 문서 `docs/QUICKSTART.md`, `plugin/mergeguard/skills/setup/SKILL.md`(02:45:54). `submission/`의 `src/build_deck.js`, `src/report_content.py`, `_build/report.html`, `실행_안내서.md`, `제출_전_점검표.md`, 활용보고서 초안 hwpx와 pdf, 발표자료 초안 pptx(02:41:18~22, 문서 작업, 통합 담당은 내용을 대조하지 않았다). 기록 `STATUS.md`, `records/AI_LOG.md`, `records/DECISIONS.md`, `records/additions/2026-12-19-realuse.md`, `runner/evidence/2026-12-19-realuse4-*.log` 4개(모두 02:58:26). 통합 10차 자신의 화면 점검 기록과 캡처(02:36~02:38). 빌드 산출물은 backend, runner, server의 `build`가 바뀌었고 runner 설치본은 02:43:22 빌드다(바뀐 main 소스보다 늦다).
- 평가 스냅샷 대비(MergeGuard-eval-snapshot.zip, SHA-256 be78fa5d…, 통합 9차와 같은 방법으로 풀어서 `diff -r`, `cmp`) — 판정 코드 backend `verdict`(9개), `notice`(9개), `booking`(14개 파일), runner `NoticeDomain`, `BookingDomain`, `probe/NoticeProbe`, `probe/BookingProbe`, inputgen `src`는 바이트 단위로 같다. backend main에서 다른 파일은 `custom/Adapter.java` 하나다. runner main에서 다른 파일은 `CustomDomain`, `Domain`, `FourVersionRunner`, `Isolation`, `Main`, `probe/HttpProbe`, `probe/ProbeCall`과 새 `Smoke`다(통합 9차 때와 같은 목록).
- 실행 명령·결과·증거 위치 (김수빈 맥, 2026-12-19 03:00~03:16 KST)
  - 전 모듈 테스트(현재 소스): `./gradlew --no-daemon cleanTest test` backend 113, runner 35, inputgen 37, server 68 통과. web `npm test`(node 22.23.3) 64 통과. 합계 317건, 실패 0, 오류 0, 건너뜀 0. 각 모듈 `evidence/2026-12-19-<모듈>-mac-realuse4-final.log`. web은 `npm ci`와 `npm run build`를 다시 하지 않았다(`web/src`와 package-lock이 01:55 빌드 뒤 바뀌지 않음).
  - Docker 회귀를 다시 돌렸다. 판단 근거: 공지·예약도 지나가는 공통 실행 경로 `FourVersionRunner`와 `Domain`이 통합 9차 회귀 뒤에 바뀌었고 runner 설치본의 해시가 달라졌다(runner jar a12af295… → ac2a2c79…, backend jar 87e3a753… → d2a412f6…). 시작 전 디스크 여유 4.6GB(기준 3GB 이상). `runner/verify-m2.sh` 공지 8경우(03:01:37~03:07), `runner/verify-booking.sh` 예약 7경우(03:07:52~03:14), 두 스크립트 모두 종료 코드 0. 12/18 맥 기록(`2026-12-18-m2-docker-mac-full.log`, `2026-12-18-booking-docker-mac-full.log`)과 실행 ID와 실험 저장소 경로 앞부분만 가리고 로그 전체 줄을 비교해(디스크 기록 줄과 머리말 제외) 공지 148줄, 예약 141줄 모두 차이 0줄. `runner/evidence/2026-12-19-m2-docker-mac-realuse4-final.log`, `2026-12-19-booking-docker-mac-realuse4-final.log`. 통합 9차와 같은 방식(경우마다 디스크 기록 줄을 더한 스크립트 사본, 이번에는 2GB 미만이면 멈추는 검사도 더함, 실행 기록은 임시 폴더)이라 저장소의 `runs/`는 59건 그대로다. 실행 앞뒤로 runner 설치본의 jar와 스크립트 SHA-256이 같고 그 사이 다른 빌드는 돌지 않았다.
  - 실사용 연결 4 작업이 남긴 로그 대조(통합 담당이 실행한 것이 아니라 로그만 비교): `runner/evidence/2026-12-19-realuse4-verify-m2.log`(실행 ID 02:46~02:51), `2026-12-19-realuse4-verify-booking.log`(02:51~02:57)를 같은 방법으로 12/18 기록과 비교해 공지 148줄, 예약 141줄 모두 차이 0줄. 두 로그의 실행 시각은 설치본 빌드(02:43:22) 뒤다.
  - 시연 재시작: 8080의 PID 44460이 통합 10차가 02:35:44에 띄운 서버임을 확인(명령줄 `java -jar build/libs/mergeguard-server.jar`, 작업 폴더 `server`, 시작 시각 일치)하고, 진행 중 실행이 없는 것(점검 32건과 분석 4건 모두 done, 컨테이너 0개)을 확인한 뒤 03:14:22에 정상 종료했다. `server/bin/mergeguard start`로 현재 소스를 다시 빌드(`bootJar`, jar 03:14, 21,682,118바이트)해 8080에 띄웠다. 새 PID 6526, 시작 03:14:24, `http://127.0.0.1:8080`. jar 안의 `mergeguard-backend` jar는 현재 backend 빌드, runner 설치본의 것과 SHA-256이 같고(d2a412f6…) `Adapter.class`에 `saveKey`, `buildParallel`이 들어 있다. 화면은 01:55 빌드(`web/dist`)를 그대로 쓴다. `server/evidence/2026-12-19-demo9-server.log`(ERROR, WARN 0줄)
  - 화면 확인(8080): 공지 기본 예제 R20261218-181443-3ebe 위반 8건(NOTICE_DUPLICATE, 모두 MERGE_ONLY, 53.7초), 예약 기본 예제 R20261218-181543-145d 위반 3건(BOOKING_OVERLAP, BOOKING_RESPONSE, BOOKING_STATE, 모두 MERGE_ONLY, 49.0초). 12/18 기록의 기대값과 같다. 재시작 앞뒤로 기존 점검 32건, 분석 4건, 프로젝트 목록 응답이 바이트 단위로 같고, 실행 뒤 점검은 34건이다(앞의 32건 그대로). 콘솔 오류 0, 실패하거나 4xx·5xx인 요청 0. `records/screens/2026-12-19-realuse4-*.png`(7장: 홈 전후, 공지 실행 중과 결과, 예약 실행 중과 결과, 재고 주문 프로젝트)
- 남은 문제와 미실행 검증 — `saveKey`, `buildParallel`이 든 연결 파일을 새 8080 서버에 실제로 등록해 보지는 않았다(jar 내용 확인과 backend·server 테스트가 근거). stockroom 등 직접 등록 프로젝트의 점검은 이번에 돌리지 않았다. `mergeguard check`, `draft-rule`의 8080 상대 직접 실행, `/mergeguard:check` 슬래시 명령 경로 미확인. 20건 평가는 스냅샷 기준 결과 그대로다. submission/ 문서 내용(테스트 건수 317 반영 여부)은 대조하지 않았다. 제출 묶음은 이번에 만들지 않았다. 디스크 여유 3.3GB(기록 시점, 회귀 중 3.3~4.1GB).
- 사람이 확인할 판단 — 검토 대기(김수빈): 8080을 다시 시작한 일의 사후 확인, 실사용 연결 범위를 발표와 보고서에 넣을지, 제출.
- 다음 세션 첫 작업 — 문서의 테스트 건수(317)가 맞춰진 뒤 제출 묶음 초안을 다시 만든다.

### 2026-12-19 (통합 12차, 제출 묶음 초안 재작성) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 4 + 통합 11차(테스트 317건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 맥의 `~/Documents/Claude/MergeGuard-submission-draft.zip`을 현재 작업 폴더 기준으로 다시 만들었다(제품 폴더 밖). 이전 묶음(02:20)은 `~/Documents/Claude/_replaced-20261219/MergeGuard-submission-draft-20261219-0220.zip`으로 옮겼다.
- 묶기 전 확인(03:20 KST) — 통합 11차 검증(03:14) 뒤 backend, runner, server, inputgen, web, plugin 소스에 바뀐 파일이 없다. 그 뒤 바뀐 것은 통합 11차의 증거 로그, 화면 캡처, 기록과 `submission/` 문서(03:19, 문서 작업이 317건으로 갱신)뿐이다. `submission/`의 실행 안내서와 활용보고서 초안은 합계 317건(113, 35, 68, 37, 64)을 현재 수치로 담고 있고, 263·270·276·299·311·314는 건수가 늘어 온 이력 설명 문장에만 남아 있다. 5173은 남아 있지 않다.
- 묶는 방식 — 02:20 묶음과 같다. 임시 사본에서만 계정 경로와 계정명을 치환하고, 빌드 산출물과 `server/projects/` 등은 넣지 않는다. 파일 수, 치환 수, 크기, 해시, 테스트 수치와 주소는 묶음 안 `제출본_안내.md`에 있다.
- 사람이 확인할 판단 — 검토 대기(김수빈): 묶음 내용, 활용보고서 공식 양식 반영, 제출.

### 2026-12-19 (실사용 연결 5: 문구 다듬기) / Claude Code(Fable 5.2, 김수빈 요청 범위)

- 변경 파일 — server `Cli.java`, `RunService.java`, `CustomProjects.java`, 테스트 `RealUseCliTest`(+1). web `screens/ProjectScreen.tsx`, 테스트 `redesign.test.tsx`(+1).
- 테스트 — server 69, web 65 통과. 합계 317 → 319. runner, backend 변경 없음(Docker 회귀 다시 돌릴 필요 없음).
- 맞춰야 할 것 — 8080 서버 jar와 `web/dist` 다시 빌드, 제출 묶음의 테스트 건수.
- 확인하지 못한 것 — 바뀐 화면을 실제 서버에서 눈으로 보는 것.

### 2026-12-19 (통합 13차, 실사용 연결 5 판 재검증과 시연 재시작) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 5

- 변경 파일 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 증거 로그, 화면 캡처, 서버 jar와 `web/dist`(다시 빌드), 화면에서 실행한 점검 2건의 서버 기록, 이 기록만 늘었다.
- 통합 12차(03:22 KST) 뒤 바뀐 파일(build, node_modules, dist 제외, 03:30 확인) — server `Cli.java`, `CustomProjects.java`, `RunService.java`(03:27:54), 테스트 `RealUseCliTest.java`(03:28:07). web `src/screens/ProjectScreen.tsx`(03:27:54), 테스트 `redesign.test.tsx`(03:28:07). 기록 `STATUS.md`, `records/AI_LOG.md`, `records/additions/2026-12-19-realuse.md`(03:29:07). 빌드 산출물은 `server/build`만 바뀌어 있었다.
- 실행기 동일 여부와 Docker 회귀 생략 근거 — backend, runner, inputgen에서 통합 11차 회귀 시작(03:01) 뒤 바뀐 파일이 없다(가장 늦은 것: backend `Adapter.java` 02:42:46, runner `FourVersionRunner.java` 02:42:52, inputgen 12/18). runner 설치본의 jar와 실행 스크립트는 02:43:22 그대로이고 SHA-256이 통합 11차 기록과 같다(runner jar ac2a2c79…, backend jar d2a412f6…, `backend/build/libs`의 jar도 d2a412f6…). 이번 테스트와 `mergeguard start`(안에서 `installDist`를 부름) 뒤에도 jar 2개와 실행 스크립트 2개의 SHA-256이 같다. 그래서 Docker 회귀 15경우는 다시 돌리지 않았고 통합 11차의 03:01~03:14 결과(12/18 기록과 차이 0줄)를 그대로 쓴다. 이번 변경은 server와 web뿐이다.
- 실행 명령·결과·증거 위치 (김수빈 맥, 2026-12-19 03:30~03:36 KST)
  - 전 모듈 테스트(현재 소스): `./gradlew --no-daemon cleanTest test` backend 113, runner 35, inputgen 37, server 69 통과. web `npm test`(node 22.23.3) 65 통과. 합계 319건, 실패 0, 오류 0, 건너뜀 0. 각 모듈 `evidence/2026-12-19-<모듈>-mac-realuse5-final.log`. web `npm ci`는 다시 하지 않았다.
  - 시연 재시작: 8080의 PID 6526이 통합 11차가 03:14:24에 띄운 서버임을 확인(명령줄 `java -jar build/libs/mergeguard-server.jar`, 작업 폴더 `server`, 시작 시각 일치)하고, 진행 중 실행이 없는 것(점검 34건과 분석 4건 모두 done, 컨테이너 0개)을 확인한 뒤 03:31:55에 정상 종료했다(`demo9` 로그 끝에 Graceful shutdown complete). `server/bin/mergeguard start`로 현재 소스를 다시 빌드해 8080에 띄웠다. 새 PID 35541, 시작 03:31:56, `http://127.0.0.1:8080`. 서버 jar 03:32:00, 21,682,602바이트(SHA-256 fbc83847…). 화면은 이번에 새로 빌드됐다(`web/dist` 03:32:02, `assets/index-B9dh_bZz.js`, 이전 `index-DFxrucgA.js`). 서버가 내보내는 `index.html`은 `web/dist`의 것과 바이트 단위로 같고, 내보내는 js의 SHA-256이 `web/dist`의 것과 같으며(fabb4bcb…) 바뀐 문구 "직접 써 넣을 수 있고", "직접 작성(터미널에서 넣음)"이 들어 있다. `server/evidence/2026-12-19-demo10-server.log`(ERROR, WARN 0줄)
  - 화면 확인(8080): 공지 기본 예제 R20261218-183219-3eb5 위반 8건(NOTICE_DUPLICATE, 모두 MERGE_ONLY, 78.8초), 예약 기본 예제 R20261218-183343-8a56 위반 3건(BOOKING_OVERLAP, BOOKING_RESPONSE, BOOKING_STATE, 모두 MERGE_ONLY, 57.1초). 12/18 기록의 기대값과 같다. 걸린 시간은 통합 11차(53.7초, 49.0초)보다 길었다(원인은 확인하지 않았다. 같은 시각 맥에 다른 java 작업이 돌고 있었다). 재시작 앞뒤로 기존 점검 34건, 분석 4건, 프로젝트 목록 응답이 바이트 단위로 같고, 실행 뒤 점검은 36건이다(앞의 34건 그대로). 점검 실행 중 콘솔 오류 0, 실패하거나 4xx·5xx인 요청 0.
  - 진행 표시 관찰(1초마다 API의 progress와 화면 글자를 적음): 두 실행 모두 BASE → A → B → MERGED 순서로 한 번에 한 버전만 "실행 중"이었고, 끝난 버전은 "관측 완료 · 판정 대기", 아직인 버전은 "대기 중"이었다. 뒤로 돌아가거나 "끝남(관측 없음)"이 잘못 보인 적은 없다. 화면은 API보다 1~2초 늦게 따라왔다(화면이 주기적으로 물어보는 간격). 공지에서는 BASE가 observed가 된 뒤 A 폴더가 생기기 전 1~2초 동안 실행 중인 버전이 하나도 없는 순간이 있었다. 직접 등록 프로젝트(빌드를 함께 돌리는 경우, 이번 추정 변경의 주 대상)는 이번에 돌리지 않았다.
  - 프로젝트 화면(눈으로 확인, 1440과 390 너비): 규칙 설명 "초안은 Claude가 쓰거나 직접 써 넣을 수 있고, 사람이 승인한 규칙만 판정에 씁니다." 표시됨. 초안 출처는 shop-lab "초안: Claude Code"(모델 기록 없음), stockroom 규칙 2개 "초안: Claude Code (claude-fable-5-2)". 홈의 "프로젝트 추가" 안내 3번에 "규칙을 직접 썼다면 mergeguard draft-rule로 넣습니다." 표시됨. 글자 잘림, 겹침, 깨진 배치는 보이지 않았다(상자 밖으로 넘치는 요소 0개, 가로 스크롤 없음). 공지 프로젝트는 "규칙은 판정 모듈에 고정" 안내 그대로다.
  - `records/screens/2026-12-19-realuse5-*.png`(28장: 홈 전후, 공지·예약 설정과 실행 중 6장씩과 결과, 프로젝트 3곳과 좁은 화면, 규칙 없는 경우, 프로젝트 추가 안내)
- 남은 문제와 미실행 검증
  - "직접 작성(터미널에서 넣음)" 출처 표시는 화면에서 보지 못했다. 8080에 터미널로 넣은 규칙이 없다(내보내는 js에 문구가 있는 것과 web 테스트가 근거).
  - 규칙이 없는 프로젝트가 8080에 없다. 화면의 "아직 규칙 초안이 없습니다"는 stockroom의 규칙 응답만 브라우저에서 빈 목록으로 바꿔 본 것이고(서버 기록은 바꾸지 않음, 캡처 `06-project-norules-stubbed`), 서버가 주는 규칙 없음 안내(등록 상태 줄과 점검 거절 문구의 `draft-rule`)는 실제 화면에서 보지 못했다(server 테스트가 근거).
  - 전체 페이지 캡처에서는 브랜치 그림이 첫 마디만 보이고 실행 중 캡처에서는 마디 아래 글자가 "관측 완료 · 판정 대"로 잘려 보인다. 같은 결과 화면을 7초 뒤 보이는 영역만 찍으면 그림이 온전하다(`03-booking-3-result-viewport`). 결과 화면은 캡처 시점 문제로 확인했고, 실행 중 화면의 잘림은 같은 원인으로 추정만 한다(실행 중에 보이는 영역만 따로 찍어 보지 않았다).
  - 좁은 화면(390)에서 등록 상태의 "연결 파일" 줄만 설명이 다음 줄로 내려간다(글이 길어서, 잘림은 아님).
  - `mergeguard check`의 바뀐 진행 줄을 8080 상대로 직접 실행해 보지 않았다. `/mergeguard:check` 슬래시 명령 미확인. 20건 평가는 스냅샷 기준 결과 그대로다. submission/ 문서의 테스트 건수(319) 반영 여부는 대조하지 않았다. 제출 묶음은 이번에 만들지 않았다. 디스크 여유 6.4GB(기록 시점).
- 사람이 확인할 판단 — 검토 대기(김수빈): 8080을 다시 시작한 일의 사후 확인, 실사용 연결 범위를 발표와 보고서에 넣을지, 제출.
- 다음 세션 첫 작업 — 문서의 테스트 건수(319)가 맞춰진 뒤 제출 묶음 초안을 다시 만든다.

### 2026-12-19 (기록 보충: REALUSE-04b) / Claude Code(Fable 5.2)

- 03:14 빌드 jar를 8091과 임시 데이터로 띄워 한 확인을 records/AI_LOG.md REALUSE-04b에 적었다. 소스와 빌드 산출물 변경 없음. 임시 폴더를 지워 실행 기록 파일은 남아 있지 않다.

### 2026-12-19 (통합 14차, 제출 묶음 초안 재작성과 풀어서 실행 확인) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 5 + 통합 13차(테스트 319건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 맥의 `~/Documents/Claude/MergeGuard-submission-draft.zip`을 현재 작업 폴더 기준으로 다시 만든다(제품 폴더 밖). 이전 묶음(03:22)은 `~/Documents/Claude/_replaced-20261219/MergeGuard-submission-draft-20261219-0322.zip`으로 옮긴다.
- 묶기 전 확인(03:42 KST) — 통합 13차 검증(03:32) 뒤 backend, runner, server, inputgen, web, plugin 소스에 바뀐 파일이 없다. 그 뒤 바뀐 것은 통합 13차의 화면 점검 기록(`server/data/runs` 2건), 화면 캡처, 기록과 `submission/` 문서(03:39~03:40, 문서 작업이 319건으로 갱신)뿐이다. `submission/`의 실행 안내서와 활용보고서 원고는 합계 319건(113, 35, 69, 37, 65)을 현재 수치로 담고 있고, 263·270·276·311 등은 건수가 늘어 온 이력 설명 문장에만 남아 있다. 5173은 남아 있지 않다.
- 묶는 방식 — 03:22 묶음과 같다. 임시 사본에서만 계정 경로와 계정명을 치환하고, 빌드 산출물과 `server/projects/` 등은 넣지 않는다. 파일 수, 치환 수, 크기, 테스트 수치와 주소는 묶음 안 `제출본_안내.md`에 있다.
- 사람이 확인할 판단 — 검토 대기(김수빈): 묶음 내용, 활용보고서 공식 양식 반영, 제출.
- (아래는 묶음 생성 뒤에 적었다. 03:42 묶음 안의 STATUS.md에는 없다.)
- 만든 묶음 — `~/Documents/Claude/MergeGuard-submission-draft.zip`, 03:42:49 KST, 파일 3723개(안내 포함, 이전 3647개에서 통합 13차 로그·캡처·점검 기록 76개가 늘었고 빠진 파일은 없다), 86,234,096바이트, SHA-256 862115ce7ad33186790a0b409777c0bc1ca971439a004e87ca2e2a94517116cc, `unzip -t` 오류 없음. 치환: 경로 200개 파일 374줄, 경로 밖 계정명 12개 파일 14줄(모두 앞의 줄에 포함). 치환 뒤 내용, 파일 이름, 안쪽 zip에 계정명 0건. 이름에 MergeGuard-eval-private가 든 파일 0개.
- 풀어서 실행 확인(03:43~03:51 KST, `$TMPDIR` 아래 새 폴더, `submission/실행_안내서.md` 순서) — Claude가 한 확인이다.
  - 1번 준비물: Java 21.0.8, Git 2.45.1, Docker 28.3.2. PATH의 Node는 18.20.8이었다.
  - 2번: 풀린 파일에 실행 권한이 있어 `chmod`는 필요 없었다.
  - 3번 `lab/build-notice-lab.sh ../MergeGuard-lab/notice-lab`: 커밋 7e53e90, b478457, 726f671, 9e9f50d, 브랜치 7개. 안내서와 같다.
  - 4번 `(cd runner && ./gradlew test installDist)`: 종료 코드 0, 실행 스크립트 생김(9초, Gradle 캐시가 있는 PC).
  - 5번 `runner/verify-m2.sh ../MergeGuard-lab/notice-lab docker`: 5분 52초, 여덟 경우 모두 안내서 표와 같다(1·2 VIOLATION 병합본 50건 중 8건 S23~S30, 임시 병합 0337292, 3 수정본에서 해결, 4 PASS, 5 S103 1건, 6 TEXT_CONFLICT, 7 INCONCLUSIVE BUILD_FAILED, 8 INCONCLUSIVE이고 A·B 줄에 FEATURE_MISMATCH. `exit=` 1,1,1,0,1,2,3,3).
  - 6~9번(예약, 전체 테스트, 쇼핑몰, 재고 주문)은 선택 항목이라 하지 않았다.
  - 10번 `server/bin/mergeguard start --server.port=8095`: 12초 만에 떴다(화면 첫 설치와 빌드 포함, npm 캐시가 있는 PC). PATH의 Node가 18이어도 nvm의 Node로 화면을 빌드했다(안내서 1번 설명과 같다). 화면에서 공지 기본값 그대로 시작: R20261218-185003-2192, 위반 8건 모두 MERGE_ONLY(NOTICE_DUPLICATE), 46.3초. 12/18 기대값과 같다. 콘솔 오류 0, 실패한 요청 0, 서버 로그 ERROR·WARN 0줄. 묶음에 든 이전 기록(점검 36건, 분석 4건)도 목록에 나오고, 시연 대본의 공지 실행(R20261218-082003-bd94)과 분석(A20261218-080446-ee03) 화면이 열렸다.
  - 안내서와 실제가 다른 곳, 안내서에 없는데 필요했던 것: (1) 8080을 다른 서버가 쓰고 있을 때 다른 포트로 켜는 방법이 안내서에 없다. 11번 표는 "이미 켜진 서버가 있는지 확인"만 말한다. `--server.port=8095`는 `mergeguard start`가 포트 충돌 때 내는 안내에서만 알 수 있다. (2) 묶음에는 이전 점검 기록(`server/data`)이 들어 있어 새 폴더에서도 첫 화면에 점검 36건과 분석 4건이 보인다. 쇼핑몰과 재고 주문 기록도 이력에 나오지만 그 프로젝트는 등록돼 있지 않다(`server/projects/` 제외). 안내서 10번에는 이 설명이 없다. (3) 예약 실험 저장소를 만들지 않은 상태에서 홈의 프로젝트 칸에 예약이 이전 기록과 "점검 시작" 단추와 함께 보였다(API는 `available: false`). 눌러 보지는 않았다. 치환된 `/Users/USER` 경로 때문에 막힌 곳은 없었다.
  - 정리: 띄운 서버(PID 62196, 03:49:38 시작)를 03:51:38에 정상 종료했고 임시 폴더(272MB)를 지웠다. 그 실행이 남긴 컨테이너 0개, 이미지 수 그대로(6). 원래 저장소의 `runs/`(59건)와 `server/data`(파일 786개)는 전후 전체 해시가 같고, `~/Development/MergeGuard-lab` 네 저장소의 브랜치 해시와 파일 수(676)도 같다. 8080(PID 35541)은 그대로 떠 있고 점검 36건이다. 풀어서 한 실행의 로그와 캡처는 임시 작업 폴더에만 있고 저장소에는 넣지 않았다.
- 못 한 것 — 예약 검증(6번), 쇼핑몰과 재고 주문 등록(8, 9번), 모듈 전체 테스트(7번)는 풀린 폴더에서 돌리지 않았다. Gradle과 npm 캐시, Docker 이미지가 없는 PC에서의 첫 실행, Windows는 미확인. 디스크 여유 6.0GB(기록 시점, 실행 중 6.0~6.4GB).

### 2026-12-19 (실사용 연결 6: 화면 사용성) / Claude Code(Fable 5.2, 김수빈 요청 범위)

- 변경 파일 — web `screens/RunList.tsx`, `components/MergeRail.tsx`, `index.css`, 테스트 `redesign.test.tsx`(+3). `server/bin/mergeguard`(도움말 첫 줄), `docs/QUICKSTART.md` 1번.
- 테스트 — web 68 통과. 합계 319 → 322. runner, backend, server Java 변경 없음.
- 맞춰야 할 것 — `web/dist` 다시 빌드(8080 재시작 때 자동), 제출 묶음의 테스트 건수.
- 확인하지 못한 것 — 쓸 수 없는 프로젝트 칸을 실제 서버에서 보는 것(새 폴더에 풀어 예약 저장소 없이 켜면 나온다).

### 2026-12-19 (통합 15차, 실사용 연결 6 판 재검증과 시연 재시작) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 6

- 변경 파일 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 증거 로그, 화면 캡처, `web/dist`(다시 빌드), 화면에서 실행한 점검 2건의 서버 기록, 이 기록만 늘었다. 제출 묶음은 만들지 않았다.
- 통합 14차 묶음(03:42:49 KST) 뒤 바뀐 파일(build, node_modules, dist, .gradle 제외, 03:58 확인) — web `src/components/MergeRail.tsx`, `src/index.css`(03:54:34), `src/screens/redesign.test.tsx`(03:55:28), `src/screens/RunList.tsx`(03:55:48). `server/bin/mergeguard`(03:54:41), `docs/QUICKSTART.md`(03:54:47). 기록 `STATUS.md`, `records/AI_LOG.md`, `records/additions/2026-12-19-realuse.md`(03:56:22). 빌드 산출물은 그 사이 바뀐 것이 없었다. 전달받은 REALUSE-06 변경 목록과 같다.
- 실행기 동일 여부와 Docker 회귀 생략 근거 — backend, runner, inputgen, server의 Java 소스에 03:42 뒤 바뀐 파일이 없다(가장 늦은 것: backend `Adapter.java` 02:42:46, runner `FourVersionRunner.java` 02:42:52, inputgen 12/18, server `RealUseCliTest.java` 03:28:07. server에서 그 뒤 바뀐 것은 `bin/mergeguard` 하나). runner 설치본의 jar와 실행 스크립트는 02:43:22 그대로이고 SHA-256이 통합 13차 기록과 같다(runner jar ac2a2c79…, backend jar d2a412f6…, `backend/build/libs`의 jar도 d2a412f6…. 실행 스크립트 223c925b…, bat eb020592…는 이번 테스트와 `mergeguard start` 앞뒤로 같다). 서버 jar도 통합 13차와 같다(03:32:00, 21,682,602바이트, fbc83847…. Java 변경이 없어 다시 만들어지지 않았다). 그래서 Docker 회귀 15경우는 다시 돌리지 않았고 통합 11차의 03:01~03:14 결과를 그대로 쓴다.
- 실행 명령·결과·증거 위치 (김수빈 맥, 2026-12-19 03:58~04:08 KST)
  - 전 모듈 테스트(현재 소스): `./gradlew --no-daemon cleanTest test` backend 113, runner 35, inputgen 37, server 69 통과. web `npm test`(node 22.23.3) 68 통과(파일 9개). 합계 322건, 실패 0, 오류 0, 건너뜀 0. 각 모듈 `evidence/2026-12-19-<모듈>-mac-realuse6-final.log`. web `npm ci`는 다시 하지 않았다.
  - 시연 재시작: 8080의 PID 35541이 통합 13차가 03:31:56에 띄운 서버임을 확인(명령줄 `java -jar build/libs/mergeguard-server.jar`, 작업 폴더 `server`, 시작 시각 일치)하고, 진행 중 실행이 없는 것(점검 36건과 분석 4건 모두 done, 실행 중 컨테이너 0개)을 확인한 뒤 03:59:31에 정상 종료했다(`demo10` 로그 끝에 Graceful shutdown complete). `server/bin/mergeguard start`로 다시 띄웠다. 새 PID 79962, 시작 03:59:33, `http://127.0.0.1:8080`. 화면은 새로 빌드됐다(`web/dist` 03:59:38, `assets/index-Jh9Nqz4g.js` 354,515바이트, `index-3N7TavYG.css` 40,961바이트. 이전 `index-B9dh_bZz.js`, `index-laDSumVY.css`). 서버가 내보내는 `index.html`은 `web/dist`의 것과 바이트 단위로 같고, 내보내는 js와 css의 SHA-256이 `web/dist`의 것과 같으며(js d1b111a1…, css 90fc686b…) js에 바뀐 문구 "지금은 점검할 수 없음", "등록 안 됨"이 들어 있다. 재시작 앞뒤로 점검 36건, 분석 4건, 프로젝트 목록 응답이 바이트 단위로 같다. `server/evidence/2026-12-19-demo11-server.log`(ERROR, WARN 0줄)
  - 화면 확인(8080, 기본값 그대로 시작): 공지 R20261218-190253-92db 위반 8건(NOTICE_DUPLICATE, 모두 MERGE_ONLY, 66.5초), 예약 R20261218-190405-4487 위반 3건(BOOKING_OVERLAP, BOOKING_RESPONSE, BOOKING_STATE, 모두 MERGE_ONLY, 68.3초). 12/18 기록의 기대값과 같다. 실행 뒤 점검은 38건이고 앞의 36건은 그대로다. 콘솔 오류 0, 실패하거나 4xx·5xx인 요청 0.
  - 실행 중 브랜치 그림의 마디 글자: 두 실행 모두 실행 중 화면을 보이는 영역만 1440과 390 너비로 단계마다 찍었다(각 10장). 마디 글자는 "대기 중", "실행 중", "관측 완료"로 나오고 잘린 글자가 없다(캡처를 열어 확인. 화면 요소 측정으로도 잘림 0, 그림 밖으로 나간 글자 0, 겹침 0, 가로 스크롤 없음). 아래 표에는 전체 문구 "관측 완료 · 판정 대기"가 그대로 있다. 순서는 BASE → A → B → MERGED로 한 번에 한 버전만 "실행 중"이었다.
  - 좁은 화면(390)에서 본 것: 브랜치 B 마디만 상태 글자("실행 중", 결과 화면에서는 "팀 테스트 통과 6/6 규칙 지킴")가 오른쪽으로 붙어 나온다. 다른 마디는 왼쪽 정렬이다. 잘림이나 겹침은 아니다. 이번 변경으로 생긴 것인지는 확인하지 않았다.
  - `records/screens/2026-12-19-realuse6-*.png`(34장: 홈 전후, 공지·예약 설정, 실행 중 10장씩, 결과), 측정 기록 `server/evidence/2026-12-19-realuse6-screen-log.txt`
- 새 폴더에서 켠 홈 화면(04:05~04:08 KST, `$TMPDIR/mg15-fresh`, 8095)
  - 방식: 현재 작업 폴더를 03:42 묶음의 파일 목록과 대조해 얻은 제외 규칙(node_modules, build, .gradle, `web/dist`, `server/projects`, `inputgen/dryrun/batches` 중 묶음에 없는 것)으로 복사했다(3,805개 파일. 계정명 치환과 zip 생성은 하지 않음). `lab/build-notice-lab.sh ../MergeGuard-lab/notice-lab`로 공지 실험 저장소만 만들고 `server/bin/mergeguard start --server.port=8095`로 켰다(PID 90794, 04:06:55에 응답).
  - (a) 프로젝트 칸: 공지는 "점검 시작" 단추가 있다. 예약은 단추가 없고 "지금은 점검할 수 없음"과 안내 "실험 저장소를 만들면 쓸 수 있습니다. MergeGuard 폴더에서 lab/build-booking-lab.sh ../MergeGuard-lab/booking-lab"이 보인다(API는 `available: false`).
  - (b) 이력: 위에 한 줄 "stockroom, shop-lab의 기록은 이 서버에 등록되지 않은 프로젝트의 것입니다. 결과는 볼 수 있지만 다시 점검하려면 그 저장소를 등록해야 합니다."가 있고, 해당 기록 3줄에 "stockroom (등록 안 됨)", "shop-lab (등록 안 됨)"이 붙는다. 등록이 없어 이름은 "쇼핑몰", "재고 주문"이 아니라 id로 나온다. 프로젝트 칸에는 이 둘이 없다.
  - (c) 1440과 390 너비 캡처를 열어 확인: 글자 잘림, 겹침 없음(측정으로도 0, 가로 스크롤 없음). 예약 칸의 안내 명령은 줄바꿈되어 다 보인다. 콘솔 오류 0, 실패한 요청 0, 서버 로그 ERROR·WARN 0줄.
  - 도움말과 QUICKSTART: 인자 없이 `mergeguard`를 치면 첫 줄이 "mergeguard start [--server.port=8081] … 기본 http://127.0.0.1:8080"이다. 8080이 쓰이는 상태에서 `mergeguard start`는 "8080 포트를 이미 쓰고 있습니다 … 다른 포트로 켜려면: mergeguard start --server.port=8081"을 내고 종료 코드 1로 끝났고, `--server.port=8095`로는 떴다. `MERGEGUARD_URL=http://127.0.0.1:8095 mergeguard check no-such-project a b --input examples/notice-overlap.json`은 8095 서버의 답("등록되지 않은 프로젝트입니다")을 받았고, 8096(아무것도 없음)으로 두면 "서버에 연결할 수 없습니다(http://127.0.0.1:8096)"가 나왔다. `docs/QUICKSTART.md` 1번(17~27행)의 설명과 맞는다. 이 확인으로 생긴 점검 기록은 없다(8095 38건, 8080 38건 그대로).
  - 정리: 띄운 서버(PID 90794)를 04:08:04에 정상 종료했고 임시 폴더(276MB)를 지웠다. 원래 저장소의 `runs/`(파일 980개), `server/data`(828개), `server/projects`(6개), `~/Development/MergeGuard-lab`(676개)은 앞뒤 전체 해시가 같고, 컨테이너 수(5, 모두 멈춘 것)와 이미지 수(6)도 같다. 8080(PID 79962)은 그대로 떠 있고 점검 38건이다. 캡처 `records/screens/2026-12-19-realuse6-fresh-*.png`(8장).
- 안내서 불일치의 현재 상태(고치지 않음)
  - (1) 다른 포트로 켜는 방법: `docs/QUICKSTART.md`에는 있다(19행 설명, 22행 `server/bin/mergeguard start --server.port=8081`, 26행 `export MERGEGUARD_URL=http://127.0.0.1:8081`). `submission/실행_안내서.md`(03:40:26 그대로)에는 없다. 10번(168~176행)은 8080만 말하고, 11번 표 182행은 "이미 켜진 서버가 있는지 확인"만 말한다. `--server.port`, `MERGEGUARD_URL`이라는 글자가 파일에 없다.
  - (2) 묶음에 이전 점검 기록이 들어 있어 첫 화면에 이력이 보인다는 설명: `submission/실행_안내서.md` 10번 근처에 없다. 기록 위치를 말하는 곳은 76행(화면에서 시작한 실행은 `server/data/runs/`에 남는다)뿐이다.
  - 그 밖에 본 것: 실행 안내서 112행의 테스트 기대 수치가 web 65건, 합계 319건이다(현재 68건, 322건).
- 남은 문제와 미실행 검증
  - 직접 등록한 프로젝트가 쓸 수 없게 된 경우의 안내(`mergeguard register <id>`로 다시 등록)는 화면에서 보지 못했다(web 테스트가 근거). 새 폴더에서는 등록 자체가 없어 그 칸이 나오지 않는다.
  - 새 폴더 확인은 Gradle과 npm 캐시, Docker 이미지가 있는 이 맥에서 한 것이다. 새 폴더에서 점검 실행은 하지 않았다(홈 화면 확인만).
  - Docker 회귀, 20건 평가, `/mergeguard:check` 슬래시 명령은 이번에 돌리지 않았다. 디스크 여유 5.4GB(04:08, 작업 중 5.0~6.6GB).
- 사람이 확인할 판단 — 검토 대기(김수빈): 8080을 다시 시작한 일의 사후 확인, 실행 안내서에 다른 포트·이전 기록 설명·테스트 수치(322)를 넣을지, 좁은 화면 브랜치 B 정렬, 제출.
- 다음 세션 첫 작업 — 실행 안내서가 맞춰진 뒤 제출 묶음 초안을 다시 만든다.

### 2026-12-19 (통합 16차, 제출 묶음 초안 재작성) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 6 + 통합 15차(테스트 322건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 맥의 `~/Documents/Claude/MergeGuard-submission-draft.zip`을 현재 작업 폴더 기준으로 다시 만든다(제품 폴더 밖). 이전 묶음(03:42)은 `~/Documents/Claude/_replaced-20261219/MergeGuard-submission-draft-20261219-0342.zip`으로 옮긴다.
- 묶기 전 확인(04:12 KST) — 통합 15차 검증(03:59) 뒤 backend, runner, server, inputgen, web, plugin 소스에 바뀐 파일이 없다(그 뒤 생긴 것은 통합 15차의 증거 로그와 화면 점검 기록뿐). 그 뒤 바뀐 것은 기록과 `submission/` 문서(04:11, 문서 작업이 갱신: 실행 안내서, 제출 전 점검표, 활용보고서 초안 hwpx·pdf와 원고)다. `submission/실행_안내서.md` 112행과 활용보고서 원고는 합계 322건(113, 35, 69, 37, 68)을 현재 수치로 담고 있고, 263·270 등 옛 합계는 건수가 늘어 온 이력 문장에만 남아 있다. 실행 안내서 10번에 다른 포트로 켜는 방법(178~186행, `--server.port=8081`과 `MERGEGUARD_URL`)과 "처음 켠 화면에 보이는 것"(188~191행)이 들어와 있고 11번 표(199행)에도 다른 포트 안내가 있다. 발표자료(pptx, 02:41)와 hwpx·pdf 안의 수치는 글자 검색으로 대조하지 않았다.
- 묶는 방식 — 03:42 묶음과 같다. 임시 사본에서만 계정 경로와 계정명을 치환하고, 빌드 산출물과 `server/projects/` 등은 넣지 않는다. 파일 수, 치환 수, 테스트 수치와 주소는 묶음 안 `제출본_안내.md`에 있다. 이 묶음을 풀어서 실행하는 확인은 이번에 하지 않았다(통합 14차에서 이전 판 묶음으로, 통합 15차에서 같은 제외 규칙의 사본으로 홈 화면을 확인).
- 사람이 확인할 판단 — 검토 대기(김수빈): 묶음 내용, 활용보고서 공식 양식 반영, 제출.

### 2026-12-19 (실사용 연결 7: 실제에 가까운 프로젝트) / Claude Code(Fable 5.2, 김수빈 요청 범위)

- 변경 파일 — backend `custom/Adapter.java`(whenText), 테스트 `AdapterTest`(+1). server `Cli.java`(check --fixed), `CustomProjects.java`(whenText 오타 점검), `bin/mergeguard`, 테스트 `RealUseCliTest`(+1)·`AiFlowTest`(보강). web `model/story.ts`, `index.css`, `screens/custom.test.tsx`. 문서 `docs/QUICKSTART.md`, `plugin/mergeguard/skills/setup/SKILL.md`, `server/README.md`. 근거 `records/realuse7/`.
- 테스트 — 합계 322 → 324 통과. Docker 회귀 15경우는 디스크 때문에 다시 돌리지 않았다(backend 변경 있음, runner 소스 변경 없음, 실행기 설치본은 다시 빌드).
- 남은 것 — `server/build/libs-next/mergeguard-server.jar`(개발용 21MB)가 남아 있다. 8080 jar와 web/dist 재빌드 필요.
- 디스크 — 여유 2.2GB. petclinic 테스트가 받은 Docker 이미지 3개(postgres:19.0, mysql:26.10, testcontainers/ryuk:0.14.0, 약 1.8GB)가 남아 있다.
- 확인하지 못한 것 — Docker 회귀, 바뀐 화면의 실제 모습, petclinic 두 브랜치 점검, HTML 폼 앱, Windows, 플러그인 슬래시 명령.

### 2026-12-19 (통합 17차, 실사용 연결 7 판 재검증, 8080 재시작 보류) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 7(테스트 324건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 새로 생긴 것은 테스트 로그 5개(각 모듈 `evidence/2026-12-19-<모듈>-mac-realuse7-final.log`)와 이 기록뿐이다.
- 디스크와 Docker 이미지(17:36 KST) — 여유 3.9GB. 이미지 6개(eclipse-temurin:21-jre, careerflow-validation-web, careerflow-validation-api, postgres:16-alpine, moby/buildkit, mysql:8.0), 컨테이너 5개(모두 멈춘 것), 볼륨 7개. postgres:19.0, mysql:26.10, testcontainers/ryuk:0.14.0은 확인 시점에 이미 없었다. 통합 담당은 이미지, 컨테이너, 볼륨을 하나도 지우지 않았다(조율 담당이 뒤이어 "정리하지 말 것"으로 정정, 실사용 작업이 이미 지웠다고 전달받음. 누가 지웠는지는 직접 확인하지 못함).
- 통합 16차(04:14) 뒤 바뀐 파일(build, node_modules, dist 제외) — backend `custom/Adapter.java`(17:15:26), 테스트 `AdapterTest.java`(17:15:46). server `Cli.java`(17:20:19), `CustomProjects.java`(17:15:26), `bin/mergeguard`(17:20:19), 테스트 `RealUseCliTest.java`(17:15:46), `AiFlowTest.java`(17:34:10), `README.md`. web `src/index.css`, `src/model/story.ts`(17:19:51), `src/screens/custom.test.tsx`(17:20:01). 문서 `docs/QUICKSTART.md`, `plugin/mergeguard/skills/setup/SKILL.md`(17:33:51). 기록 `STATUS.md`, `records/AI_LOG.md`, `records/DECISIONS.md`, `records/additions/2026-12-19-realuse.md`, `records/realuse7/` 6개. runner와 inputgen 소스는 바뀐 것이 없다(runner 가장 늦은 것 `FourVersionRunner.java` 02:42:52, inputgen 12/18).
- 평가 스냅샷 대비(MergeGuard-eval-snapshot.zip, SHA-256 be78fa5d… 일치) — backend `verdict`(9개), `notice`(9개), `booking`(14개), runner `NoticeDomain`, `BookingDomain`, `probe/NoticeProbe`, `probe/BookingProbe`, inputgen `src`(28개) 모두 바이트 단위로 같다. backend에서 스냅샷과 다른 main 소스는 `custom/Adapter.java` 하나다.
- runner 설치본(`runner/build/install/mergeguard-run`, 17:16:34 빌드) — runner jar ac2a2c79…, 실행 스크립트 223c925b…, bat eb020592…는 통합 15차 기록과 같다. 안의 backend jar는 d2a412f6… → 1b8d1008…로 바뀌었고 `backend/build/libs`의 현재 jar(17:15:51, 1b8d1008…)와 같다. 곧 backend 변경으로 다시 빌드된 것이 맞다. 이번 테스트 앞뒤로 설치본 파일 전체의 SHA-256 묶음이 같다(installDist를 부르지 않음).
- 테스트(17:37~17:39, 현재 소스, 모듈 하나씩 `./gradlew --no-daemon cleanTest test`, web은 node 22 `npm test`) — backend 114, runner 35, inputgen 37, server 70, web 68. 합계 324건, 실패 0, 오류 0, 건너뜀 0(건수는 build/test-results의 XML과 vitest 출력에서 셈). 모듈마다 끝난 뒤 `./gradlew --stop`을 불렀다(같은 판의 Gradle 데몬 전체에 닿는 명령이다. 그때 다른 작업의 데몬이 있었는지는 확인하지 않았다).
- 8080 재시작과 화면 점검 — **보류, 하지 않았다.** `server/bin/mergeguard start`가 안에서 `runner`의 `installDist`를 부르고(스크립트 68행), 실사용 작업이 설치본을 읽으며 Docker 회귀를 돌리는 중이라는 조율 담당의 정정에 따랐다. 서버 jar(`bootJar`)와 `web/dist`도 새로 만들지 않았다(떠 있는 8080이 쓰는 파일이다). 8080은 통합 15차가 띄운 PID 79962(03:59:33 시작, `java -jar build/libs/mergeguard-server.jar`, 작업 폴더 `server`) 그대로이고 jar는 03:32:00 판(fbc83847…), 화면은 03:59 빌드(`index-Jh9Nqz4g.js`)다. 곧 REALUSE-07의 `whenText`, `check --fixed`, 바뀐 결과 제목과 정렬은 8080에 들어 있지 않다. 점검 기록 38건(모두 done)은 그대로다.
- `server/build/libs-next/mergeguard-server.jar` — 21,684,442바이트(17:20:31, 2a7ae7e3…). 지우지 않았다.
- Docker 회귀 15경우 — 통합 담당은 돌리지 않았다. 실사용 작업이 돌리는 중이라고 전달받았고, 17:41 현재 `runner/evidence`에 realuse7 회귀 로그가 없어 12/18 기록과의 대조는 **대조 대기**다. 지금까지의 근거는 runner 소스와 runner jar가 통합 11차 회귀 때와 같고, 판정 코드와 공지·예약 도메인이 스냅샷과 같으며, 바뀐 `custom/Adapter`는 직접 등록 프로젝트만 쓴다는 것이다(공지·예약 경로가 Adapter를 부르지 않는지는 코드를 따라가 확인하지 않고 REALUSE-07 기록을 따랐다).
- 디스크 — 시작 3.9GB, 테스트 중 2.9GB, 끝 2.7GB(같은 시간에 다른 작업의 Docker 회귀가 돌고 있었다). 2GB 아래로 내려간 적은 없다.
- 남은 것 — 8080 재시작(현재 소스 빌드), 화면 점검 2건(기대값 12/18 기록: 공지 MERGE_ONLY 8건, 예약 MERGE_ONLY 3건), 바뀐 화면 확인, 회귀 로그 대조.
- 사람이 확인할 판단 — 검토 대기(김수빈): REALUSE-07 변경 채택, 8080 재시작 시점, 제출.

### 2026-12-19 (REALUSE-07 보충: Docker 회귀와 정리) / Claude Code(Fable 5.2)

- 정리 — petclinic 연결 시험이 남긴 것을 지웠다: Docker 이미지 postgres:19.0, mysql:26.10, testcontainers/ryuk:0.14.0, 컨테이너 src-postgres-1, 네트워크 src_default, 익명 볼륨 1개(모두 17:32 KST 무렵 그 실행이 만든 것). Docker는 이전 상태(이미지 6, 컨테이너 5, 볼륨 7)다. REALUSE-07 본문의 "그대로 있다"는 이 시점부터 맞지 않는다.
- Docker 회귀(REALUSE-07 판, 17:38 KST부터) — 공지 8경우, 예약 7경우를 REALUSE-04 로그와 실행 ID만 가리고 비교했다. 예약 67줄 차이 0. 공지 66줄 중 1줄 차이: 2번 경우(같은 조건 재실행)의 MERGED 팀 테스트가 3/3 대신 NOT_RUN. 그 버전 build.log 끝에 "Gradle build daemon has been stopped: stop command received"가 있었고, 같은 시각(17:37~17:39 KST) 통합 쪽 테스트가 `./gradlew --stop`을 불렀다고 조율 담당이 전했다. 판정, 관측 수, 종료 코드는 같다. 이 경우는 다시 돌리지 않았다(디스크 여유 1.6GB로 중단 기준 아래).
- 로그 — `runner/evidence/2026-12-19-realuse7-verify-m2.log`, `…-verify-booking.log`. 실행 기록 폴더는 임시 폴더와 함께 지워 build.log는 남아 있지 않다(위 문장은 그때 읽은 것).
- 디스크 — 여유 1.6GB. 2GB 아래라 실행을 멈췄다. 내 임시 폴더는 비어 있다.
- **보충(17:50~18:02 KST, 조율 담당이 회귀 종료를 알린 뒤)**
  - 디스크 확인과 정리 — 자세한 표는 `~/Documents/Claude/mg-sync/cleanup-20261219-2.md`. 여유 변동의 가장 큰 원인은 macOS 스왑(7~8GB, 12/19 17:17, 17:31, 17:58에 1GB씩 늘어남)이다. 지운 것: petclinic이 받은 Gradle 9.9.3 배포본과 그 판 전용 캐시(307MB, 12/19 17:29~17:32 생성, 이 프로젝트는 모두 9.9.4), `server/build/libs-final2`의 옛 jar(21MB), 이 세션의 테스트 임시 폴더 3개. `libs-next`의 jar는 지웠다가 8081 확인용으로 같은 내용(2a7ae7e3…)을 다시 빌드해 지금 다시 있다. 3,358MB → 3,698MB. Docker 쪽은 지울 것이 없었고(컨테이너 5개 모두 careerflow, mysql-restore, buildx 것) 아무것도 지우지 않았다. `MergeGuard-backup-*`(합계 약 9MB)는 다시 만들 수 없는 사본이라 지우지 않았다.
  - 8080은 교체하지 않았다 — PID 79962는 통합 15차가 띄운 서버가 맞지만(03:59:33 시작, 명령줄과 작업 폴더 일치, 점검 38건 모두 done) 이 세션이 띄운 프로세스가 아니어서, 김수빈의 확인 없이 끄지 않았다. 그래서 `build/libs`의 jar도 다시 만들지 않았다(03:32 판 그대로).
  - 대신 현재 소스 판을 8081로 띄워 확인했다 — `./gradlew bootJar -PlibsDir=libs-next`(17:52:19, 21,684,442바이트, 2a7ae7e3…) 뒤 `MERGEGUARD_JAR=build/libs-next/mergeguard-server.jar server/bin/mergeguard start --server.port=8081`. PID 23575, 17:52:35 기동, 18:00:56 정상 종료. 로그 `server/evidence/2026-12-19-demo12-8081-server.log`(ERROR, WARN 0줄). jar 안 backend jar는 1b8d1008…로 현재 backend 빌드, runner 설치본의 것과 같다. `start`가 부른 `installDist` 앞뒤로 runner 설치본 파일 전체의 SHA-256이 같다(다시 만들어지지 않음). 화면은 새 빌드(`index-n0Z2E17A.js`, `index-lA638UAi.css`, 17:52:33)다. 데이터 폴더는 8080과 같은 `server/data`를 썼다.
  - 알아 둘 것: `web/dist`가 새 빌드로 바뀌어 **8080도 지금 새 화면 파일을 내보낸다**(서버 jar는 옛 판). 8081에서 만든 점검 2건은 `server/data/runs`에 저장됐지만 8080은 다시 켜기 전까지 38건으로 보인다.
  - 화면 점검(8081, 기본 입력 그대로 "점검 시작") — 공지 R20261219-085420-99ed: notice-overlap, feature/department와 feature/keyword, 위반 8건 모두 MERGE_ONLY, 53.0초, 팀 테스트 1/1, 2/2, 2/2, 3/3. 예약 R20261219-085519-3342: booking-overlap, feature/extend와 feature/book, 위반 3건 모두 MERGE_ONLY, 53.7초, 팀 테스트 3/3, 5/5, 6/6, 8/8. 12/18 기록의 기대값과 같다. 실행 ID는 화면 주소에서 읽었고 결과는 API로 대조했다. 이력은 38건에서 40건(모두 done), 콘솔 오류 0, 실패한 요청 0. 좁은 화면(390)에서 브랜치 B의 사실 줄이 왼쪽에 맞춰 나오는 것을 캡처로 봤다. 측정 기록 `server/evidence/2026-12-19-realuse7-screen-log.txt`, 캡처 `records/screens/2026-12-19-realuse7-*.png`(10장). 실행 전후 여유 3.5GB → 3.4GB → 3.6GB.
  - 회귀 로그 대조(실사용 작업이 실행, 통합 담당은 로그만 비교) — `runner/evidence/2026-12-19-realuse7-verify-m2.log`(148줄), `-verify-booking.log`(141줄)를 12/18 맥 기록과 실행 ID만 가리고 비교했다. 예약: 명령 줄의 저장소 경로 표기(`../MergeGuard-lab/…` 대 절대 경로) 6줄만 다르고 결과 줄은 차이 0. 공지: 같은 경로 표기 7줄과, 결과 줄 하나가 다르다. 2번 경우(같은 조건 재실행, R20261219-083819-0464) 32행 `MERGED 0337292 OK NOT_RUN 50 42 8 0 0`(12/18은 `3/3`). 관측 수, 판정, 재실행 비교(네 항목 true), 종료 코드는 같다.
  - **공지 2번 NOT_RUN의 원인은 이 통합 작업의 명령이다.** 그 실행은 17:38:19에 시작했고, 통합 담당은 17:38:01, 17:38:18, 17:38:28, 17:39:07 무렵 모듈 테스트 뒤 `./gradlew --stop`을 불렀다. 네 버전의 빌드와 팀 테스트는 맥의 Gradle(9.9.4)로 돌기 때문에 이 명령이 그 실행의 데몬을 멈췄다(조율 담당이 전한 build.log 끝의 "stop command received"와 맞는다. 그 build.log는 임시 폴더에 있어 직접 읽지 못했다). 제품의 문제가 아니다.
  - 공지 1, 2번 재실행(17:56~18:00, 임시 폴더, 원본 스크립트는 고치지 않고 같은 명령을 직접 실행) — R20261219-085641-e731과 replay R20261219-085837-f625 모두 MERGED 팀 테스트 3/3, 위반 8명 MERGE_ONLY, 재실행 비교 네 항목 true, exit=1(12/18 기록과 같음). `runner/evidence/2026-12-19-m2-case2-mac-realuse7-rerun.log`. 저장소의 `runs/`는 59건 그대로, 실험 저장소는 main 그대로다.
  - 디스크 — 재실행이 끝난 18:00에 여유가 2.0GB(1,991MB)까지 내려갔다(17:58에 스왑 파일이 1GB 늘었다). 이 세션이 띄운 Gradle 데몬(PID 23111)과 8081 서버를 종료했다. 18:02 현재 2.0GB.
  - 남은 것 — 8080을 현재 소스 판으로 바꾸는 일(김수빈 확인 필요), 나머지 13경우의 통합 쪽 독립 회귀(돌리지 않음).


### 2026-12-20 (통합 18차, 8080을 현재 소스 판으로 교체) / Claude Code(Fable 5.2, 김수빈 "지금 다시 더봐바", 조율 담당 전달) / 기준: 실사용 연결 7(테스트 324건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 새로 생긴 것은 서버 로그, 화면 캡처, 점검 기록 2건, 이 기록이다.
- 시작 상태(23:54 KST) — 여유 3.7GB, 스왑 5.1GB 중 4.3GB 사용. 맥은 재시동되지 않았다(12/18 03:43부터 켜져 있음). Docker는 켜져 있다. 8080에는 통합 15차의 PID 79962(12/19 03:59:33 시작)가 그대로 있었고 8081, 5173은 비어 있었다. 12/19 18:03 뒤 backend, runner, server, inputgen, web, plugin 소스에 바뀐 파일은 없다.
- 8080 교체 — 통합 17차에서 "끄고 현재 소스 판으로 다시 켤까요, 여유가 2GB 이상이 되면 하겠다"고 물었고 김수빈의 다음 말이 "지금 다시 더봐바"였다. 이를 진행하라는 뜻으로 읽고 교체했다(명시적인 "예"는 아니었다). 진행 중 실행 없음(점검 38건, 분석 4건 모두 done, 실행 중 컨테이너 0)을 확인하고 PID 79962를 23:54:23에 정상 종료, `server/bin/mergeguard start`로 다시 켰다. 새 PID 47555, `http://127.0.0.1:8080`, 23:54:44 기동. 로그 `server/evidence/2026-12-20-demo13-server.log`(ERROR, WARN 0줄).
- 새 판 확인 — `server/build/libs/mergeguard-server.jar`가 23:54:43에 다시 만들어졌다(21,684,442바이트, SHA-256 2a7ae7e3…, 12/19에 8081로 확인한 jar와 같은 내용). jar 안 backend jar는 1b8d1008…로 현재 backend 빌드와 같다. runner 설치본은 기동 앞뒤로 SHA-256이 같다. 화면은 12/19 17:52 빌드(`index-n0Z2E17A.js`)이고 web 소스가 그 뒤 바뀌지 않아 다시 빌드되지 않았다.
- 화면 점검(8080, 기본 입력 그대로) — 공지 R20261220-145500-4f37: notice-overlap, 위반 8건 모두 MERGE_ONLY, 61.9초. 예약 R20261220-145608-0863: booking-overlap, 위반 3건 모두 MERGE_ONLY, 64.1초. 12/18 기록의 기대값과 같다. 실행 ID는 화면 주소에서 읽고 API로 대조했다. 이력은 켠 직후 40건(12/19 8081에서 만든 2건 포함)에서 42건, 모두 done. 콘솔 오류 0, 실패한 요청 0. 캡처 `records/screens/2026-12-20-realuse7-*.png`(10장), 측정 기록 `server/evidence/2026-12-20-realuse7-screen-log.txt`. 여유 3.75GB → 3.57GB → 3.57GB.
- 하지 않은 것 — 테스트 재실행(소스 변동 없음, 통합 17차 324건), Docker 회귀, 제출 묶음. `./gradlew --stop`은 쓰지 않았고 이 세션이 띄운 Gradle 데몬 하나만 PID로 끝냈다. `server/build/libs-next`의 jar(21MB)는 그대로 있다.
- 사람이 확인할 판단 — 검토 대기(김수빈): 8080 교체의 사후 확인, REALUSE-07 변경 채택, 제출.

### 2026-12-21 (통합 19차, 제출 묶음 초안 재작성) / Claude Code(Fable 5.2, 김수빈 요청 "너가 할 수 있는건 계속 진행하라고", 조율 담당 전달) / 기준: 실사용 연결 7 + 통합 18차(테스트 324건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 맥의 `~/Documents/Claude/MergeGuard-submission-draft.zip`을 현재 작업 폴더 기준으로 다시 만든다(제품 폴더 밖). 이전 묶음(12/19 04:14, 322건 판)은 `~/Documents/Claude/_replaced-20261219/MergeGuard-submission-draft-20261219-0414.zip`으로 옮긴다.
- 묶기 전 확인(12/21 00:02 KST) — 통합 18차(12/20 23:54) 뒤 backend, runner, server, inputgen, web, plugin 소스에 바뀐 파일이 없다. 그 뒤 생긴 것은 통합 18차의 서버 로그, 화면 점검 기록 2건(`server/data/runs/R20261220-145500-4f37`, `R20261220-145608-0863`), 캡처 10장, 기록, 그리고 `submission/` 문서(12/20 23:59~12/21 00:00, 문서 작업이 갱신: 실행 안내서, 시연 대본, 제출 전 점검표, 활용보고서 원고·hwpx·pdf, 발표자료 원고·pptx)다. `submission/실행_안내서.md` 112행과 `src/report_content.py` 68행·202행은 합계 324건(114, 35, 70, 37, 68)을 현재 수치로 담고 있고, 319·322 등 옛 합계는 report_content.py 68행의 건수가 늘어 온 이력 문장에만 있다. `시연_대본_3분.md`와 `제출_전_점검표.md`에는 테스트 합계가 적혀 있지 않다(324도 옛 합계도 0건). 활용보고서 hwpx(Contents/section0.xml)에는 324가 3곳(현재 수치), 322·319는 이력 문장에만 있다. 발표자료 pptx(슬라이드 8장과 발표자 노트 8개)에는 324, 322, 319가 0건이다(테스트 합계를 적지 않는다). 활용보고서 pdf 안의 글자는 대조하지 않았다.
- 묶는 방식 — 04:14 묶음과 같다. 임시 사본에서만 계정 경로와 계정명을 치환하고, 빌드 산출물과 `server/projects/` 등은 넣지 않는다. 파일 수, 치환 수, 테스트 수치와 주소는 묶음 안 `제출본_안내.md`에 있다. 이 묶음을 풀어서 실행하는 확인은 하지 않는다.
- 사람이 확인할 판단 — 검토 대기(김수빈): 묶음 내용, 활용보고서 공식 양식 반영, 제출.
- **보충(12/21 01:50 KST, 묶음을 만든 뒤에 적음. 묶음 안 STATUS.md에는 이 줄이 없다)** — 통합 18차가 띄운 8080(PID 47555)은 12/20 23:58:48에 정상 종료 로그를 남기고 내려가 있었다(`server/evidence/2026-12-20-demo13-server.log`). 조율 담당은 23:58:43에 통합 18차 세션을 종료한 것이 원인이라고 전했다(통합 19차는 그 서버를 건드리지 않았다). 12/21 01:49에 `server/bin/mergeguard start`를 새 세션(setsid)으로 분리해 다시 켰다. 이 실행은 맥의 승인 창에서 허용을 받은 뒤 했다. PID 92415, 부모 PID 1, 프로세스 그룹과 세션 92414(이 작업의 셸 92993과 다름), `http://127.0.0.1:8080` 응답 200, 01:49:34 기동. jar는 다시 만들어지지 않았다(12/20 23:54:43, SHA-256 2a7ae7e3… 그대로). 화면도 12/19 17:52 빌드 그대로다. 점검 이력 42건, 분석 4건 모두 done. 로그 `server/evidence/2026-12-21-demo14-server.log`(ERROR, WARN 0줄). 화면 점검은 다시 돌리지 않았다. 세션이 끝난 뒤에도 서버가 살아 있는지는 이 기록 시점에 확인되지 않았다.

### 2026-12-21 (실사용 연결 8: init 뼈대) / Claude Code(Fable 5.2, 김수빈 요청 범위)

- 변경 파일 — server `AdapterScaffold.java`(신규), `Cli.java`(init, 안내 문구), `bin/mergeguard`, 테스트 `RealUseCliTest`(+1). web `index.css`. 문서 `docs/QUICKSTART.md`, `server/README.md`. backend, runner, inputgen, plugin 변경 없음.
- 테스트 — 합계 324 → 325(server 71, web 68 다시 실행해 통과. 나머지는 소스 변동 없어 다시 돌리지 않음). Docker 회귀는 돌리지 않았다(판정과 실행 변경 없음).
- 남은 것 — 8080은 REALUSE-07 판 그대로다. `server/build/libs-next/mergeguard-server.jar`가 REALUSE-08 판으로 바뀌어 있다. `web/dist`는 다시 빌드하지 않아 CSS 수정이 화면에 아직 없다. 제출 묶음과 `submission/` 문서에는 init이 없다.
- 확인하지 못한 것 — CSS 수정의 실제 모습, 플러그인 슬래시 명령, Windows, HTML 폼 앱.

### 2026-12-21 (통합 20차, 중단) / Claude Code(Fable 5.2, 김수빈 요청 "계속 확인하면서 계속 디벨롭해 … 계속 진행", 조율 담당 전달) / 기준: 실사용 연결 8

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 새로 생긴 것은 `server/evidence/2026-12-21-server-mac-realuse8-final.log`와 이 기록뿐이다.
- 중단 사유 — 디스크 여유가 2GB 아래로 내려갔다. 추이(KST): 02:00 2.18GB(2,290,708KB), 스왑 사용 4,875MB/6,144MB → 02:01 server 테스트 직전 2.09GB → 02:02 테스트 직후 1.96GB → 02:03 1.86GB → 02:04 1.77GB(1,858,356KB), 스왑 사용 4,851MB. 테스트가 끝난 뒤에도 1분에 약 100MB씩 줄었다. 이 세션이 띄운 Gradle은 끝나 있었고 남은 Gradle 프로세스도 없었다. 원인은 찾지 않았다. 삭제나 정리는 하지 않았다.
- 통합 19차 묶음(12/21 00:04) 뒤 바뀐 파일 — server `AdapterScaffold.java`(01:57:42 신규), `Cli.java`(01:58:33), `RealUseCliTest.java`(01:57:02), `bin/mergeguard`(01:56:35), `README.md`. web `src/index.css`(01:58:33). `docs/QUICKSTART.md`, `STATUS.md`, `records/AI_LOG.md`, `records/additions/2026-12-19-realuse.md`, `server/evidence/2026-12-21-demo14-server.log`. 실사용 연결 8 기록과 같다.
- 다시 돌리지 않은 모듈과 근거 — backend, runner, inputgen, plugin에는 통합 17차 테스트(12/19 17:37) 뒤 바뀐 소스가 없다(가장 늦은 것: backend `AdapterTest.java` 12/19 17:15:46, runner `FourVersionRunner.java` 12/19 02:42:52, inputgen 12/18, plugin `skills/setup/SKILL.md` 12/19 17:33:51). 통합 17차 결과 backend 114, runner 35, inputgen 37을 그대로 쓴다. runner 설치본 SHA-256은 기록과 같다(runner jar ac2a2c79…, 실행 스크립트 223c925b…, 안의 backend jar 1b8d1008… = 현재 `backend/build/libs` jar). server 테스트 앞뒤로도 같다. 판정 코드는 backend 소스가 그대로라 통합 17차의 스냅샷 대조(be78fa5d…)가 유지된다(이번에 스냅샷과 직접 다시 비교하지는 않았다).
- 테스트 — server `./gradlew --no-daemon cleanTest test`: 71건 통과, 실패 0, 오류 0, 건너뜀 0(결과 XML로도 71). 로그 `server/evidence/2026-12-21-server-mac-realuse8-final.log`. web은 돌리지 못했다. 합계 325 중 통합 쪽이 이번에 확정한 것은 server 71뿐이고 web 68은 실사용 연결 8의 실행 결과 그대로다.
- 8080 — 건드리지 않았다. PID 92415(12/21 01:49:17 시작, 부모 PID 1, 실사용 연결 7 판 jar 2a7ae7e3…) 그대로 응답 200.
- 하지 못한 것 — web 테스트, 8097 분리 기동 확인, 8080 교체, 화면 점검 2건과 캡처, `mergeguard init` 확인, mg-sync의 DECISIONS.md와 additions 복사.
- 다음에 할 때의 메모 — (1) `server/build/libs-next/mergeguard-server.jar`(4e443997…)는 01:58:21에 만들어졌고 `Cli.java`와 `index.css`는 01:58:33에 마지막으로 고쳐졌다. 이 jar가 최종 소스보다 12초 이를 수 있으니 8080 교체에는 현재 소스로 새로 빌드한 jar를 쓴다. (2) `mergeguard start --server.port=8097`을 그대로 부르면 bootJar가 켜져 있는 8080의 jar(`build/libs`)를 덮어쓴다. 8097 시험은 `MERGEGUARD_JAR=build/libs-next/mergeguard-server.jar`를 주어 bootJar를 건너뛰게 한다. 이 경우에도 `web/dist`는 새로 빌드된다(index.css가 dist보다 새것).
- 사람이 확인할 판단 — 검토 대기(김수빈): 디스크 여유 확보, 그 뒤 이어서 진행할지.

### 2026-12-21 (실사용 연결 9: 첫 화면 실사용, GitHub 저장소 불러오기) / Claude Code(Fable 5.2, 김수빈 요청)

- 변경 파일 — server `RepoImporter.java`(신규), `AnalysisController.java`, `AppConfig.java`, `ProjectRegistry.java`, `RunController.java`, `CustomProjects.java`, `Cli.java`, `AdapterScaffold.java`, 테스트 `ImportTest.java`(신규 5), `RealUseCliTest`. web `screens/RunList.tsx`, `RunSetup.tsx`, `ProjectScreen.tsx`, `App.tsx`, `router.ts`, `api/types.ts`, `client.ts`, `http.ts`, `index.css`, 테스트 `home.test.tsx`(신규 5). 문서 `docs/QUICKSTART.md`, `server/API.md`(v1.4), `server/README.md`. backend, runner, inputgen, plugin 변경 없음.
- 테스트 — 합계 325 → 335(server 76, web 73 실행해 통과. 나머지는 소스 변동 없어 다시 돌리지 않음). Docker 회귀는 돌리지 않았다(판정과 실행 변경 없음).
- 8080 — 이번 판으로 켜져 있다(10:34 KST 시작, 세션과 분리). `web/dist`와 `server/build/libs` 모두 이번 판이다. `server/build/libs-next`의 jar는 같은 소스의 사본이다.
- 이 PC의 자료 — `server/projects/shop-lab`, `stockroom`의 project.json에 `"example": true`를 더했다. 시험으로 받았던 spring-petclinic 폴더와 등록은 지웠다.
- git — 이력은 건드리지 않았다(커밋, 브랜치 없음). GitHub 정리는 다른 작업이 맡는다.
- 남은 것 — `submission/` 문서와 제출 묶음에는 REALUSE-08, 09가 없다.
- 확인하지 못한 것 — GitHub에서 받은 저장소 그대로 점검까지, 비공개 저장소, 큰 저장소, 플러그인 슬래시 명령, Windows.

### 2026-12-21 (실사용 연결 10: AI 초안과 승인으로 점검까지) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — server `CustomProjects.java`, `RunService.java`, `AnalysisController.java`, `McpController.java`, `AppConfig.java`, `RunController.java`, `resources/mcp-tools.json`, 테스트 `ImportTest`(+1), `AiFlowTest`(도구 수 14). web `screens/ProjectScreen.tsx`, `api/types.ts`, `client.ts`, `http.ts`, `index.css`, 테스트 `home.test.tsx`(+2). plugin `skills/setup/SKILL.md`. 문서 `docs/QUICKSTART.md`, `server/API.md`(v1.5). 근거 `records/realuse10/`. backend, runner, inputgen 변경 없음.
- 테스트 — 합계 335 → 338(server 77, web 75 실행해 통과). Docker 회귀는 돌리지 않았다.
- git — 브랜치 `feature/server-ai-setup`에 기능 단위로 커밋했다.
- 남은 것 — `submission/` 문서와 제출 묶음에는 REALUSE-10이 없다.
- 확인하지 못한 것 — 별도 Claude Code에서 플러그인 명령으로 도는 것, 처음 보는 저장소에서 AI 초안의 품질, GitHub에서 받은 저장소 그대로의 한 줄기, 비공개 저장소, Windows.

### 2026-12-21 (통합 21차, 실사용 연결 10 판 재검증과 PR 7 병합) / Claude Code(Fable 5.2, 김수빈 요청 "지금 완료 안된 작업들 중에서 완료 시킬 수 있는건 다 완료 시키자", 조율 담당 전달) / 기준: 실사용 연결 10(테스트 338건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 새로 생긴 것: 모듈별 테스트 로그 5개와 web 반복 실행 로그, `server/evidence/2026-12-21-realuse10-screen-log.txt`, 캡처 `records/screens/2026-12-21-realuse10-*.png`(18장), 화면 점검 기록 2건(`server/data/runs/`, 저장소에는 올리지 않음), 이 기록.
- 시작 상태(10:56 KST) — 여유 5.0GB, 스왑 7.0GB 중 5.9GB 사용. 브랜치 `feature/server-ai-setup`, HEAD `2ab843d`, 원격과 차이 0. 미커밋은 추적 안 된 `server/evidence/2026-12-21-realuse9-8080.log`, `realuse10-8080.log` 2개. 8080은 PID 81692(12/21 10:54:35 시작, `java -jar build/libs/mergeguard-server.jar`, jar SHA-256 b895979b…).
- 평가 스냅샷 대비(MergeGuard-eval-snapshot.zip, SHA-256 be78fa5d… 일치, 임시 폴더에 풀어 `diff -r`, `cmp`) — backend `verdict`(9개), `notice`(9개), `booking`(14개), runner `NoticeDomain`, `BookingDomain`, `probe/NoticeProbe`, `probe/BookingProbe`, inputgen `src`(28개) 모두 바이트 단위로 같다. backend에서 스냅샷과 다른 main 소스는 `custom/Adapter.java` 하나로 통합 17차와 같다.
- 통합 17차(12/19 17:37) 뒤 변경 여부 — git 이력으로는 판단할 수 없다(backend, runner, inputgen의 커밋이 모두 저장소에 처음 올린 12/21 10:31이다). 파일 수정 시각으로 확인했고 세 모듈에 12/19 17:37 뒤 바뀐 파일이 없다(build, evidence 제외). runner 설치본 SHA-256은 기록과 같다(runner jar ac2a2c79…, 실행 스크립트 223c925b…, bat eb020592…, 안의 backend jar 1b8d1008… = 현재 `backend/build/libs` jar). 테스트 앞뒤로 설치본 전체 해시도 같다.
- 테스트(10:57~10:59 KST, 맥, Docker 미사용) — Gradle 모듈은 `./gradlew --no-daemon cleanTest test`만(bootJar, installDist 안 함), web은 Node 22에서 `npx vitest run`만(빌드 안 함). backend 114, runner 35, inputgen 37, server 77, web 75, 합계 338건 통과, 실패 0, 오류 0, 건너뜀 0. 건수는 결과 XML과 vitest JSON 결과로 확인했다. 로그는 각 모듈 `evidence/2026-12-21-<모듈>-mac-realuse10-final.log`.
- web 흔들림 확인 — 전체 5회 모두 75건 통과, `src/screens/custom.test.tsx` 단독 10회 모두 7건 통과. 실패 0. 출력은 `web/evidence/2026-12-21-web-mac-realuse10-flaky.log`. REALUSE-10이 적은 "다섯 번 중 한 번 실패"는 이번 15번에서 다시 나오지 않았고 원인은 여전히 모른다.
- Docker 회귀 15경우 — 돌리지 않았다. 근거: backend, runner, inputgen 소스가 통합 17차 뒤 바뀌지 않았고 runner 설치본 해시가 같으며 판정 코드와 공지·예약 도메인이 스냅샷과 같다. 아래 화면 점검 2건이 12/18 기대값과 같다.
- PR 7 병합 — `feature/server-ai-setup` → `main`. 병합 전 확인: 열림, 충돌 없음(CLEAN), HEAD `2ab843d`(테스트한 커밋), 체크 없음. 검증 결과를 PR 댓글로 남겼다. 김수빈이 결정 카드 "검증을 통과한 PR 7과 검증 기록 PR을 GitHub main에 병합할까요?"에서 "둘 다 병합"을 고른 뒤(11:02 KST) merge commit으로 병합했다. 병합 커밋 `fe72bc9`(11:03:08 KST). 로컬 main을 origin/main에 맞췄고 `git diff 2ab843d fe72bc9`는 비어 있다(트리 c8989909… 동일). 곧 테스트 338건과 8080의 jar는 main과 같은 소스다. 브랜치는 지우지 않았다.
- 화면 점검(8080, PID 81692, 기본 입력 그대로, 11:03~11:07 KST) — 공지 R20261221-020430-a828: notice-overlap, 위반 8건 모두 MERGE_ONLY, 61.3초. 예약 R20261221-020548-98a4: booking-overlap, 위반 3건 모두 MERGE_ONLY, 51.7초. 12/18 기록의 기대값과 같다. 실행 ID는 화면 주소에서 읽고 API로 대조했다. 이력은 42건에서 44건, 모두 done, 이전 42건 그대로. 콘솔 오류 0, 실패한 요청 0, 가로 넘침 0. 측정 기록 `server/evidence/2026-12-21-realuse10-screen-log.txt`. 여유 4.47GB → 4.36GB → 4.26GB.
  - 첫 화면(1440, 390)과 예제 화면, 쇼핑몰·재고 주문 프로젝트의 "점검 준비" 3단계(연결 파일, 규칙, 점검)를 캡처로 열어 확인했다. 깨진 곳은 없다. 두 프로젝트 모두 "직접 쓴 파일", 규칙 승인 상태다.
  - 첫 화면의 "최근 점검"은 "아직 점검한 적이 없습니다"로 나온다. 불러온 저장소가 없어서이고, 기존 이력 44건은 "예제로 써 보기" 화면에 있다.
  - 승인 전 프로젝트의 ADAPTER_NOT_READY 안내는 보지 못했다. 8080에는 승인 전 상태의 프로젝트가 없고, 새 프로젝트 등록이나 승인 단추는 누르지 않았다.
- 8080 — 끄거나 다시 켜지 않았다. `server/build/libs` jar와 `web/dist`는 그대로다. `server/evidence/2026-12-21-realuse10-8080.log`는 켜져 있는 서버가 계속 쓰는 파일이라 저장소에는 커밋 시점 내용이 올라간다.
- 통합 20차에서 못 한 것 중 해소된 것 — web 테스트(75건), 현재 소스 판 8080에서의 화면 점검 2건과 캡처(8080 교체는 실사용 작업이 했다). 여전히 안 한 것 — `mergeguard init` 직접 실행 확인, 8097 분리 기동 확인, Docker 회귀, 확장판 기준 새 폴더 재현, `/mergeguard:check`, `/mergeguard:setup` 슬래시 명령 경로.
- 남은 문제와 미실행 검증 — 20건 평가는 스냅샷 기준 결과 그대로다. `submission/` 문서는 통합 담당이 고치지 않았다. 제출 묶음 재작성과 mg-sync 복사는 이 기록 뒤에 하며 결과는 보고에 적는다(이 항목에는 없다). 디스크 여유가 작업 중 5.0GB에서 4.2GB로 줄었다(runner 테스트 구간에 약 1GB, 같은 때 스왑이 7GB에서 8GB로 늘었다).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (통합 22차, 제출 묶음 재작성과 풀어서 실행 확인) / Claude Code(Fable 5.2, 김수빈 요청 "지금 완료 안된 작업들 중에서 완료 시킬 수 있는건 다 완료 시키자", 조율 담당 전달) / 기준: 실사용 연결 10(테스트 338건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 새로 생긴 것: `records/integration-22/`(결과.md, logs 21개), 캡처 `records/screens/2026-12-21-integ22-*.png`(15장), 이 기록.
- 커밋 ID에 대하여 — 아래 작업 뒤에 GitHub 저장소가 제출 문서 없는 이력의 새 비공개 저장소로 다시 만들어져 커밋 ID가 모두 바뀌었다(조율 담당 전달로 알았다. 이 기록을 쓴 세션이 한 일이 아니다). 이 항목은 당시 ID와 지금 ID를 함께 적는다. 대응은 커밋 제목으로 찾았다: PR 7 병합 `fe72bc9` → `6148b19`, 기록 PR 8 병합 `14a2bc4` → `abf87d3`, PR 10 병합 `bf2f017` → `21d3410`. 문서 PR 9 병합 `9331b11`에 해당하는 커밋은 지금 이력에서 찾지 못했다(제목에 #9가 든 커밋이 없다). 통합 21차까지의 옛 항목에 적힌 ID는 당시 ID 그대로 두었다. 새 저장소의 PR 번호는 1부터 다시 시작한다(`gh pr list --state all`이 비어 있었다). 병합 커밋 제목의 #7, #8, #10은 옛 저장소 번호다.
- PR 7과 기록 PR 8 병합 — 통합 21차에 적은 대로 김수빈이 결정 카드에서 "둘 다 병합"을 고른 뒤 PR 7을 병합했고(당시 `fe72bc9`, 11:03 KST), 이어 통합 21차 기록 PR 8도 merge commit으로 병합했다(당시 `14a2bc4`, 11:08 KST).
- 제출 묶음 초안 재작성 — 11:11 KST 묶음: 파일 4,015개, 99,957,847바이트, SHA-256 e56e41c2568d2b29fc3c0d81452b675035b652e31d837b82c893e781cf1a72dc. 11:20 KST 묶음: 파일 4,016개, 100,099,275바이트, SHA-256 e069122ec6344f2ccb025884e8c61fe96620abda280661132a45271272f1d67e, GitHub 계정 이름 1곳도 사본에서 가렸다. 두 묶음의 수치는 조율 담당이 전한 값이고, 11:20 묶음의 크기·해시·파일 수는 풀어서 실행할 때 다시 재서 일치했다. 묶음을 만든 기준 커밋은 이 기록을 쓴 세션에서 확인할 근거를 찾지 못해 적지 않는다. 풀어서 실행을 시작할 때(11:22) 원본 폴더 HEAD는 당시 `9331b11`(main)이었다.
- 풀어서 실행(11:22~11:41 KST, 11:20 묶음, `$TMPDIR` 아래 새 임시 폴더, 끝난 뒤 삭제) — 환경: Java 21.0.8, Git 2.45.1, Docker 28.3.2, Node 기본 20.20.2(web 테스트와 화면 빌드는 22.23.3). 안내서 수치와 실제:
  - 2 권한: 풀자마자 실행 권한이 있었고 chmod도 오류 없이 됐다.
  - 3 공지 저장소: 7e53e90, b478457, 726f671, 9e9f50d, 브랜치 7개. 안내서와 같다.
  - 4 runner `test installDist`: 35건 통과, 20초.
  - 5 verify-m2: 여덟 경우와 exit 모두 같다(병합 커밋 0337292, S23~S30, S103 포함), 5분 31초.
  - 6 verify-booking: 3d9a76f, 9eed0ea, 일곱 경우 같다, 5분 57초.
  - 7 모듈 테스트: 114 / 35 / 77 / 37 / 75, 실패 0.
  - 8 쇼핑몰: f0b2bae, 2279d04, fd4253f, 15c374d 같다. 등록 됨(규칙 승인 전이라 점검은 안 함).
  - 9 재고 주문: 3a48117, 16d78fe, 609504c 같다. 등록, draft-rule 됨. 승인 전 check는 종료 코드 3으로 거절.
  - 9 init: API 주소 4개를 찾아 뼈대 생성. 다시 실행하면 덮어쓰지 않고 종료 코드 1.
  - 10 `start --server.port=8095`: 약 30초 만에 떴다(화면 빌드 포함). 프로젝트 4개, 받은 이력 44건.
  - 10 공지 기본 점검: R20261221-023704-00c4, notice-overlap, 위반 8건 모두 MERGE_ONLY, 47.7초.
  - 10 예약 기본 점검: R20261221-023804-6fa2, booking-overlap, 위반 3건 모두 MERGE_ONLY, 70.1초.
  - 화면: 콘솔 오류 0, 실패한 요청 0, 가로 넘침 0(1440, 390). 8095 서버 로그 ERROR·WARN 0줄.
- 안내서와 다른 곳 5가지
  1. 9번의 `server/bin/mergeguard init`은 "저장소 폴더에서" 실행하라고 적혀 있는데 2번은 모든 명령을 MergeGuard 폴더에서 실행한다고 한다. 저장소 폴더에는 `server/bin/…` 상대 경로가 없다. 전체 경로로 부르거나 `mergeguard init <저장소 폴더>`로 적어야 따라 할 수 있다.
  2. init 뼈대(요청 본문과 예시 입력이 빈 채)를 그대로 등록해도 doctor와 프로젝트 화면이 "연결 파일 정상", "예시 입력 정상"으로 보인다. QUICKSTART는 뼈대 그대로는 점검할 수 없고 화면이 그렇게 알려 준다고 적는다. 로컬 등록 경로에서는 그 안내가 보이지 않았다(불러오기 경로는 확인하지 않음).
  3. 10번은 다른 포트일 때 `MERGEGUARD_URL`을 "9번의 draft-rule, check"용으로만 설명한다. 맞다(register, doctor, init은 서버 주소를 쓰지 않았다). 다만 8080에 다른 MergeGuard가 켜져 있는 PC에서 `MERGEGUARD_URL` 없이 9번의 draft-rule을 치면 그 다른 서버에 초안이 들어간다. 이번에는 처음부터 8095로 맞추고 했다.
  4. 첫 화면 "최근 점검"은 예제 점검 2건을 돌린 뒤에도 "아직 점검한 적이 없습니다"로 나온다. 예제 이력은 "예제로 써 보기" 화면에만 나온다(46건). 안내서 10번은 이 점을 따로 적지 않는다.
  5. 예약 화면 점검은 70.1초로 안내서의 "1분 안팎"보다 조금 길다(공지는 47.7초).
  - 그 밖에: 치환(/Users/USER, USER/MergeGuard) 때문에 생긴 실행 문제는 없었다. 안내서에 없는데 필요했던 조치도 없었다. 8080이 쓰이고 있어 안내서 10번의 다른 포트 방법을 그대로 썼다.
- 하지 않은 것 — 사람 승인 단추(규칙 승인, 연결 파일 승인, 수정안 채택)는 누르지 않았다. 그래서 9번의 `check` 위반 1건 재현과 8번 쇼핑몰 점검은 하지 않았다. GitHub 저장소 불러오기(입력란과 안내 문구가 화면에 있는 것만 확인), AI 연결 파일 초안과 `/mergeguard:setup`(로컬 등록한 프로젝트의 "점검 준비" 3단계 화면만 확인), `mergeguard try stockroom …`(디스크 여유가 2.6GB까지 내려가 하지 않음), 수정본 재검증을 화면에서 누르는 것, Windows, 네트워크 없는 PC.
- 디스크 여유(`df -h /`) — 시작 6.3GB → 풀고 6.2 → 테스트 뒤 5.0 → 공지 회귀 뒤 4.6 → 예약 회귀 뒤 3.9 → 화면 점검 뒤 2.6GB. 2GB 아래로는 내려가지 않았다. 이 기록을 쓸 때(11:43 KST) 4.0GB.
- 전후 확인 — 원본 폴더: runs 59개, server/data 954개 파일(목록·크기·시각 해시 동일), `server/build/libs` jar와 `web/dist` 그대로, submission 23개 파일. 실험 저장소(~/Development/MergeGuard-lab 4개) HEAD와 참조 동일, 미커밋 0. 8080은 PID 81692(12/21 10:54:35 시작) 그대로, 끄거나 켜지 않았다. Docker 컨테이너·이미지·볼륨·네트워크 목록이 시작 때와 같다.
- 근거 파일 — `records/integration-22/결과.md`(실행 직후 쓴 원문), `records/integration-22/logs/`(단계별 로그 21개), `records/screens/2026-12-21-integ22-*.png`(15장). 로그 3개(`01-perm.log`, `09-server-8095.log`, `state-before.txt`)는 맥 계정 이름을 사본에서 `USER`로 가려서 넣었다(`/Users/<계정>` → `/Users/USER`, `ls -l`과 `lsof` 출력의 소유자 이름 포함). 새 기록부터는 계정 경로를 넣지 않는다. 저장소에 이미 있는 옛 기록의 경로는 건드리지 않았다. `.gitignore`가 `*.log`를 빼므로 이 폴더의 로그는 `git add -f`로 넣었다(`.gitignore`는 고치지 않음).
- 이 기록을 쓸 때의 저장소 상태(11:43 KST) — main = origin/main = `21d3410`, 미커밋 0, submission/은 `.gitignore`로 추적 해제(추적 0개, 맥에는 23개 파일 그대로). 이번에는 빌드와 테스트를 하지 않았다(기록만).
- 남은 문제와 미실행 검증 — 위 "하지 않은 것" 전부. 안내서와 다른 곳 5가지는 고치지 않았다(submission/ 문서와 QUICKSTART는 통합 담당이 고치지 않는다). 20건 평가는 스냅샷 기준 결과 그대로다.
- 다음 한 가지 — 안내서 9번의 `init` 실행 위치 문장(위 1번)을 고칠지 김수빈이 정한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (실사용 연결 10b: 빈 뼈대 "작성 필요") / Claude Code(Fable 5.2)

- 변경 파일 — server `CustomProjects.java`, 테스트 `RealUseCliTest`, `ImportTest`. 브랜치 `fix/server-empty-skeleton`.
- 테스트 — server 77건 통과. 합계는 338 그대로(테스트 수는 늘지 않고 단언만 더함).

### 2026-12-21 (통합 23차, PR 2 확인 뒤 병합) / Claude Code(Fable 5.2, 김수빈 요청 "ㄱㄱ, 별 이상없으면 머지", 조율 담당 전달) / 기준: 실사용 연결 10b(테스트 338건)

- 변경 파일 — 소스와 submission/ 문서는 고치지 않았다. 새로 생긴 것: 각 모듈 `evidence/2026-12-21-<모듈>-mac-realuse11-final.log`(5개), 이 기록.
- PR 2 검토(`fix/server-empty-skeleton`, HEAD `6852bb6`, 커밋 2개) — 변경 파일 6개(+77, -7): `server/src/main/java/mergeguard/server/CustomProjects.java`(+30, -6), `server/src/test/.../ImportTest.java`(+1, -1), `RealUseCliTest.java`(+13), `STATUS.md`(+5), `records/AI_LOG.md`(+12), `records/additions/2026-12-19-realuse.md`(+16). 설명(내용이 빈 뼈대를 "작성 필요"로 표시하고 점검을 막음)과 범위가 맞다. backend, runner, inputgen, web은 origin/main 대비 diff가 비어 있다. submission/, server/data/, 빌드 산출물, 비밀 값은 들어 있지 않다. GitHub 상태는 mergeable, clean이었다.
  - 검토 중 본 것 — `emptySkeleton`은 입력 형식에 정의한 값이 없고 본문 있는 요청의 본문이 모두 비었을 때 뼈대로 본다. 입력도 본문도 없는 연결 파일을 사람이 일부러 쓰면 걸린다(PR 기록에도 적혀 있다). 병합을 막을 문제로 보지 않았다.
- PR 3 — 검토 중에 README PR 3이 main에 먼저 병합됐다(`91cbb96`, 11:59 KST, README.md와 docs/images/ 4개, 이 작업이 한 일이 아니다). PR 2와 겹치는 파일이 없고 그 뒤에도 PR 2는 mergeable, clean이었다. 테스트는 PR 2 HEAD `6852bb6`에서 돌렸고 PR 3을 합친 상태로는 다시 돌리지 않았다(PR 3은 소스를 바꾸지 않는다).
- 테스트(`6852bb6`, 12:03 KST) — `./gradlew cleanTest test`: backend 114, runner 35, inputgen 37, server 77. `npm test`(Node 22.23.3): web 75. 합계 338건 통과, 실패 0, 오류 0, 건너뜀 0(Gradle 결과 XML의 시각이 이번 실행임을 확인). 첫 번째로 `./gradlew test`만 돌렸을 때는 네 모듈 모두 UP-TO-DATE로 끝나 실제로 실행되지 않았다. 그래서 `cleanTest test`로 다시 돌렸고 로그는 다시 돌린 것이다. `server/bin/mergeguard start`, installDist, bootJar는 실행하지 않았다.
- PR 2 병합 — 김수빈이 프로젝트 대화에서 "ㄱㄱ, 별 이상없으면 머지"라고 답한 데 따라(11:56 KST) 위 확인 뒤 merge commit으로 병합했다. 병합 커밋 `412011d`(12:06:48 KST). 브랜치는 지우지 않았다.
- 맥 폴더 — `git checkout main`, `git pull --ff-only`로 `412011d`에 맞췄다(PR 3 변경 포함). submission/은 전환 전후 파일 23개, 목록과 크기가 같다. `git diff 6852bb6 412011d -- backend runner inputgen server web`은 비어 있다.
- 8080 — PID 83830(12/21 11:53:36 시작, `server/build/libs/mergeguard-server.jar`, jar 수정 시각 11:53, PR 2 마지막 커밋 11:49:30). jar 안의 `CustomProjects.class`와 PR 2 소스를 컴파일한 클래스의 SHA-256이 같다(7cb661a3…). jar에 "작성 필요: 내용 없는 뼈대" 문구가 있고 옛 문구는 없다. 곧 병합된 main과 같은 판으로 보고 끄거나 다시 켜지 않았다. 8080에는 빈 뼈대 프로젝트가 없어 "작성 필요" 화면과 doctor 출력은 직접 보지 못했다(새 프로젝트는 등록하지 않았다).
- 화면 점검(8080, 기본 입력 그대로, 12:07~12:09 KST) — 공지 R20261221-030731-80a4: notice-overlap, 위반 8건 모두 MERGE_ONLY, 65.3초. 예약 R20261221-030846-7795: booking-overlap, 위반 3건 모두 MERGE_ONLY, 53.6초. 실행 ID는 화면 주소에서 읽고 API로 대조했다. 이력 44건에서 46건, 모두 done. 8080 로그(`2026-12-21-realuse10b-8080.log`)의 ERROR·WARN 0줄. 캡처는 찍지 않았다. 콘솔 오류와 가로 넘침은 이번에 재지 않았다.
- 디스크 여유(`df -h /`) — 시작 6.4GB → 테스트 뒤 6.2GB → 화면 점검 뒤 4.9GB.
- 커밋하지 않고 둔 것 — `server/evidence/2026-12-21-realuse10-8080.log`(옛 서버 PID 81692가 꺼지며 2줄 더 쓴 것), `server/evidence/2026-12-21-realuse10b-8080.log`(켜져 있는 8080이 쓰는 파일). 둘 다 실사용 작업의 파일이라 손대지 않았다.
- 하지 않은 것 — 빈 뼈대를 실제로 등록해 "작성 필요"를 화면에서 보는 것, PR 3 병합 뒤 상태의 테스트 재실행, 화면 캡처, Docker 회귀, 제출 묶음 재작성(제출물이 아니라 만들지 않음).
- 다음 한 가지 — 8080이 아닌 다른 포트와 임시 폴더에서 `mergeguard init` 뼈대를 등록해 프로젝트 화면과 doctor에 "작성 필요"가 나오는지 직접 본다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (배포 1: 실행 묶음과 설치) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — `packaging/`(mergeguard, build-dist.sh, install.sh, INSTALL.md), `.github/workflows/release.yml`, `VERSION`, server `Install.java`, `application-dist.yml`, `Cli.java`, `RunController.java`, 테스트 `InstallTest`, `README.md`. 브랜치 `feature/repo-release-bundle`.
- 테스트 — 합계 338 → 340(server 79 실행해 통과).
- 남은 것 — 태그와 Release는 아직 없다(바깥 단계라 김수빈 확인 뒤). `web/public/fixtures`의 개인 경로 정리. 설치본용 예제.
### 2026-12-21 (배포 2: AI 없이 시험 입력 만들기) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — inputgen `TargetedInputGenerator.java`, `DiffHints.java`, `Main.java`, 테스트 `TargetedInputGeneratorTest`. server `AnalysisService.java`, `AnalysisController.java`, `InputValidator.java`, `RunService.java`, `RunController.java`, 테스트 `AiFlowTest`(+1). web `RunSetup.tsx`, `AnalysisScreen.tsx`, `Ai.tsx`, `AiSection.tsx`, `client.ts`, `index.css`, 테스트 `custom.test.tsx`(+1). 문서 `docs/QUICKSTART.md`, `server/API.md`(v1.6), `inputgen/README.md`. 브랜치 `feature/inputgen-targeted`.
- 테스트 — inputgen 37 → 44, server 77 → 78(PR 5와 합치면 80), web 75 → 76.
- 멈춘 곳 — 디스크 여유 1.1GB(스왑 8GB)로 내려가 실제 실행 비교를 멈췄다. 무작위 방식 비교와 고친 판의 shop-lab 실행이 남았다.
- 덧붙임(같은 날) — main(PR 5)을 합친 뒤 server 테스트 80건이 통과했다. inputgen의 마지막 수정(한 묶음 안의 값 맞추기)이 들어간 상태다.

- 덧붙임 2(같은 날, 무작위 방식 비교 재실행) — 앞선 실패 원인은 비교 스크립트가 요청 필드 이름을 `branchA`/`branchB`로 보낸 것이었다(서버는 `a`/`b`). 고쳐서 임시 서버 8095에서 다시 돌렸다. notice-lab(department + keyword) 무작위 5개(seed 20261221): 규칙 위반 4, 문제 없음 1. 같은 조합에서 자동 생성(targeted-v1)도 위반 4, 문제 없음 1이었으므로 이 예제에서는 차이가 없다. 무작위 생성기가 처음부터 학과와 키워드 대상을 겹치게 만드는 경우가 많기 때문으로 보인다(추정). booking-lab 무작위 5개와 고친 판의 shop-lab 5개는 대기 중에 디스크 여유가 1,997MB로 내려가 규칙대로 멈췄고 결과가 없다. 고친 판이 shop-lab에 낸 입력은 확인했다: 가격 10000에 쿠폰 3000, 포인트 10000처럼 한 주문 안의 값을 서로 맞춘 것 5개다. 실행은 하지 못했다.
- 알게 된 결함 — 내장 생성기가 만든 제안을 실행하면 실행 기록의 source가 `claude-code:...`로 남는다. AI가 만든 것이 아니므로 고쳐야 한다(아직 고치지 않음).

### 2026-12-21 (폼 요청 차단) / Claude Code(Fable 5.2, 통합 작업의 검토에서 나옴)

- 변경 파일 — server `FormPostGuard.java`, 테스트 `FormPostGuardTest.java`, `server/API.md`.
- 테스트 — server 80 → 83.

### 2026-12-21 (통합 24차, 흔들리는 테스트 수정, release 권한 축소, PR 9·13·12 병합) / Claude Code(Fable 5.2, 김수빈 결정 카드 "모두 병합", 조율 담당 전달) / 기준: main `f9203cf`

- 작업 위치 — 맥의 별도 클론 `~/Development/MergeGuard-integ`. `~/Development/MergeGuard`와 8080(PID 83830)은 건드리지 않았다. server 테스트는 임의 포트만 쓰고 8080을 쓰지 않는다(`RANDOM_PORT`).
- 변경 파일 — `server/src/test/java/mergeguard/server/FakeRunner.java`, `RunApiTest.java`(PR 13), `.github/workflows/release.yml`(PR 12), 이 기록. 서버 제품 코드와 판정 코드는 고치지 않았다.
- 흔들림 원인(PR 13) — `RunApiTest`의 대기열 진행 상황 테스트가 가끔 `expected: <running> but was: <pending>`으로 실패했다. 가짜 실행기는 BASE 관측 파일과 70KB 로그를 쓴 뒤에 A 폴더를 만드는데, 테스트는 BASE가 observed가 되자마자 진행 상황을 읽었다. 그 사이에 읽히면 A 폴더가 없어 서버가 pending이라고 답한다. 서버는 그 순간의 폴더 상태를 맞게 답한 것이므로 테스트 결함이다.
  - 재현 — 그 두 줄 사이에 임시로 0.4초 지연을 넣으니 고치기 전 테스트가 같은 메시지로 1회 중 1회 실패했다.
  - 고친 방식 — 가짜 실행기에 폴더를 다 만들고 멈추는 시점에 열리는 신호(`blocked`)를 두고, 테스트가 그 신호를 최대 10초 기다린 뒤 한 번만 읽는다. sleep이나 재시도는 넣지 않았다. 검증 값(BASE observed, A running, MERGED pending)은 그대로다. 임시 지연을 둔 채 1회 중 1회 통과했고 지연은 커밋에 넣지 않았다.
  - 반복 실행(맥, `./gradlew --no-daemon cleanTest test --tests 'mergeguard.server.RunApiTest.한_번에_하나씩*'`) — 20회 중 19회 통과, 1회 무효. 무효 1회(12번째)는 테스트가 시작되기 전에 Gradle 빌드 프로세스가 사라진 것이다(`Gradle build daemon disappeared unexpectedly`, 디스크 여유가 부족하던 때). 20회 0실패는 채우지 못했다. server 전체 `cleanTest test`는 맥에서 돌리지 못했고 자동 검사로 대신했다.
- release 권한(PR 12) — `bundle` 작업에서 `contents: write`를 빼 읽기 권한만 남겼다. Release 만들기는 새 `publish` 작업으로 옮겼고 이 작업만 `contents: write`를 갖는다. `publish`는 v 태그 push일 때만 돈다. 전에는 손으로 실행하며 태그를 고르면 Release 단계가 돌 수 있었는데 그 경로도 막았다. PR에서 `bundle` 통과, `publish` 건너뜀. 태그 경로는 태그를 달지 않아 확인하지 못했다.
- PR 6 사후 검토(`chore/repo-public-cleanup`) — 검토를 시작했을 때 이미 병합돼 있었다(`f44ea6e`, 13:41 KST, 이 작업이 한 일이 아니다). 추가 2개(`ci.yml`, `tools/check_public.sh`), 수정 133개, 삭제 0개. 수정은 기록·로그의 `/Users/<계정>` 313곳을 `/Users/USER`로 바꾼 것과 메일 가리기 2곳, CONTRIBUTING.md 6줄, release.yml 1줄이다. 저장소 공개 설정 변경 없음. `ci.yml` 권한은 `contents: read`. 걸리는 점: 공식 `actions/*`가 아닌 `gradle/actions/setup-gradle@v4`와 gitleaks Docker 이미지(`v8.21.2`)를 쓰고 커밋 해시 고정은 아니다. 실행 한 번에 작업 6개가 돈다. 원래 경로와 메일은 과거 커밋 이력에 남아 있다.
- PR 9 검토(`feature/inputgen-targeted`) — 24개 파일. backend, runner 변경 없음. 생성기는 스키마, 출발 입력, 두 브랜치 diff의 글자만 보고 실행 결과나 평가 정답 자료를 읽지 않는다. 예제 이름이나 데모 값 하드코딩 없음(42는 테스트 시드, 50은 k 범위 거절 테스트 값). 처음 본 HEAD `204ccfc`는 main과 세 파일이 충돌하고 자동 검사가 없었다. 브랜치 쪽 작업이 main을 합쳐 풀었고(이 작업이 한 일이 아니다), 병합한 HEAD `364247b`는 검토한 코드에 기록 문서 커밋만 더한 것임을 diff로 확인했다.
- 병합(merge commit, 각각 병합 직전에 HEAD, 검사, mergeable 확인) — 근거는 김수빈의 결정 카드 답 "모두 병합"(13:59 KST, 질문 "검사를 통과한 PR 9, 13, 12와 그 기록 PR을 main에 병합할까요?").
  - PR 9 → `bf1a560`(14:00 KST). HEAD `364247b`, 검사 8개 중 7개 통과, 1개(Pages 배포) 건너뜀.
  - PR 13 → `f76301a`(14:01 KST). HEAD `05e28b4`, 검사 6개 통과(server 테스트 1분 21초).
  - PR 12 → `08b99f7`(14:01 KST). HEAD `02c3986`, 검사 8개 중 7개 통과(bundle 1분 30초), 1개(publish) 건너뜀.
  - PR 13과 12의 검사는 PR 9가 들어가기 전 main 기준으로 돈 것이다. 세 개를 합친 main `08b99f7`의 ci 6개(공개 점검, backend, runner, inputgen, server, web)는 통과했다. `bf1a560`, `f76301a`의 ci는 뒤따른 push에 밀려 취소됐다.
- 앞선 병합(조율 담당 전달로 적는다. 이 세션이 한 일이 아니고 병합 커밋만 `gh`로 확인했다) — 통합 23차 기록 PR 4 병합 `236fe29`. PR 5(`feature/repo-release-bundle`) 병합 `cff1194`, 검토 커밋 `305bb6d`, 근거는 김수빈 "ㄱㄱ"(13:22 KST), server 79건은 1회차 1건 실패 뒤 2·3회차 통과, bundle 검사 통과. 그 1건 실패가 위 흔들림이다.
- 그 사이 main에 들어간 다른 PR(이 작업이 한 일이 아니다) — PR 7 `509032e`, PR 8 `d9d7975`, PR 11 `b7dc450`, PR 10 `9ed9936`, PR 14 `f9203cf`.
- 디스크 여유(`df -h ~`) — 시작 4.1GB → 반복 실행 뒤 3.2GB → 검토 중 2.9GB, 2.6GB → 병합 직전 1.9GB(이때 한 번 멈추고 보고) → 병합 때 4.4GB. 줄어든 것은 이 작업의 산출물이 아니다. 별도 클론의 `build/`, `.gradle/`은 지웠다(약 2MB). 중단 지시 뒤로 맥에서 빌드와 테스트를 돌리지 않았다.
- 하지 않은 것 — 20회 0실패 확인, 맥에서의 server 전체 테스트, 태그 경로(`publish`) 실행, 태그·Release·공개 전환, PR마다 테스트를 돌리는 워크플로(PR 6의 `ci.yml`로 이미 있어 만들지 않았다), 화면 점검, Docker 회귀.
- 다음 한 가지 — 디스크 여유가 돌아오면 `RunApiTest` 진행 상황 테스트만 20회 반복해 0실패인지 확인한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (배포 3: AI 연결과 GitHub 로그인) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — server `AiSettings`, `AiClient`, `AiAssist`, `ConnectController`, `GitHubLogin`, `SameOrigin`, `Secrets`, `AnalysisService`, `AnalysisController`, `RepoImporter`, `AppConfig`, `RunController`, `build.gradle.kts`, 테스트 `ConnectTest`. web `SettingsScreen`, `RunSetup`, `AnalysisScreen`, `App`, `router`, `api/*`, `components/Ai`, `index.css`, 테스트 2개. `server/API.md`, `docs/QUICKSTART.md`, `docs/MCP-CLIENTS.md`.
- 테스트 — server 80 → 88, web 76 → 80. inputgen 44, backend, runner는 그대로.
- 남은 것 — 실제 계정으로 OpenRouter 로그인과 GitHub 로그인을 끝까지 해 보기(김수빈), 내장 무료 모델, 데모 페이지, 8080을 새 판으로 바꾸기.

### 2026-12-21 (통합 25차, PR 16 검토·재검토 뒤 병합: AI 연결과 GitHub 로그인) / Claude Code(Fable 5.2, 김수빈 결정 카드 "넣기", 조율 담당 전달) / 기준: main `c994ba0`

- 작업 위치 — 맥의 별도 클론 `~/Development/MergeGuard-integ`. 읽기는 `gh api`와 이 클론의 `git fetch`로만 했다. `~/Development/MergeGuard`와 8080은 건드리지 않았다. 맥에서 빌드와 테스트를 돌리지 않았다.
- 변경 파일 — 이 기록(`STATUS.md`, `records/AI_LOG.md`)과 `CLAUDE.md` 한 줄. 통합 담당은 PR 16의 코드를 고치지 않았다(수정은 브랜치 쪽 작업이 했다).
- 첫 검토(HEAD `8a54390`, 조율 담당 전달로 적는다)에서 찾은 점
  - 막음: main과 충돌하고 HEAD에 자동 검사 결과가 없었다. `PUT /api/ai`에 키를 비워 보내면 같은 서비스에 저장된 키를 다시 썼는데 `compatible`과 `local`은 주소를 바꿀 수 있어, `POST /api/ai/test` 때 저장된 키가 새 주소로 나갈 수 있었다.
  - 권고: Host를 확인하지 않아 DNS 리바인딩과 Origin 없는 요청이 통과했다. `POST /api/analyses`의 `engine: "connected"`에 Origin 검사가 없었다. `local` 안내 문구가 실제 동작과 달랐다.
- 재검토(HEAD `3657d2d`, 코드를 직접 읽음)
  - `8a54390` 이후 변경: 병합 커밋 `12a5b05`는 자동 병합과 다른 곳이 충돌이 난 `STATUS.md`, `records/AI_LOG.md`뿐이다. 수정 커밋 3개는 server 5개 파일(`AiSettings`, `AnalysisController`, `ConnectController`, `SameOrigin`, `ConnectTest`), `web/src/screens/SettingsScreen.tsx`, `server/API.md`, 기록 2개다. 그 밖의 기능 변경은 없다.
  - 키 다시 쓰기: 서비스와 주소(정규화한 뒤의 글자)가 모두 같을 때만 저장된 키를 쓴다. 다르면 버린다. userinfo, 쿼리, fragment가 있는 주소는 저장을 거절한다. 주소가 바뀌는 길은 `PUT /api/ai`뿐이다(`/api/ai/test`는 저장된 설정만 쓰고, OpenRouter 콜백은 고정 주소에 새로 받은 키만 저장한다). 바깥 호출은 리다이렉트를 따라가지 않는다(Java HttpClient 기본값). 테스트는 주소를 바꿔 저장한 뒤 연결 시험을 실제로 보내, 가짜 서버가 새 경로에서 받은 Authorization에 키가 없는지 본다.
  - Host 검사: 서블릿 필터라 화면, API, `/mcp` 전체에 걸린다. `localhost`, `127.0.0.1`, `[::1]`(포트 무관)만 받고 Host가 없으면 403 `FORBIDDEN_HOST`. CLI 기본 주소는 `http://127.0.0.1:8080`이고, CLI와 MCP를 서버에 붙여 도는 테스트가 자동 검사에서 통과했다.
  - Origin: `PUT`·`DELETE /api/ai`, `POST /api/ai/test`, `POST /api/ai/openrouter/login`, `POST /api/github/login`, `DELETE /api/github`, `engine: "connected"`는 Origin이 없거나 다르면 403 `FORBIDDEN_ORIGIN`(테스트 있음). Origin 없이 받는 요청 가운데 AI 키나 유료 호출에 닿는 것은 없다. GitHub 토큰에 닿는 것은 `POST /api/projects/import`와 `/projects/{id}/refresh`인데 받는 주소가 `https://github.com/소유자/저장소` 꼴뿐이고 토큰은 git의 `https://github.com/` 전용 헤더로만 붙는다.
  - `local`: 호스트가 `localhost`, `127.0.0.1`, `[::1]`과 정확히 같을 때만 받는다(127.0.0.0/8 전체보다 좁다).
  - 판정 코드: main 대비 `backend/`, `runner/` 변경 0건.
- 병합(merge commit) — PR 16 → `09ae645`(14:28 KST). HEAD `3657d2d`, 병합 직전 main `c994ba0`에 대해 MERGEABLE·CLEAN, 검사 8개 중 7개 통과(공개 점검, backend, runner, inputgen, server, web 테스트와 빌드, 데모 빌드), 1개(Pages 배포) 건너뜀. 근거는 김수빈의 결정 카드 답 "넣기"(14:27 KST, 질문 "외부 AI 키 저장과 유료 호출 기능(PR 16)을 제품에 넣을까요?", 카드 설명 "지금 main에 병합해요. 규칙에 선택 기능 예외를 적어요"). 카드 답이 오기 전에는 병합하지 않았다.
- 규칙 — 같은 카드 답에 따라 `CLAUDE.md`에 선택 기능 예외 한 줄을 더했다. 기존 문장("별도 유료 API나 상시 모델 호출을 전제하지 않는다", "인증값이나 실제 학번을 수집하지 않는다")은 그대로 두었다.
- 남은 점(병합을 막지 않음)
  - 제안 실행(`POST /api/analyses/{id}/proposals/{pid}/run`), decision, `POST /api/runs`에 Origin 검사가 없다. 이 PR 전부터 main에 있던 것이다. 열린 PR 19(`fix/server-form-post`)가 이 주제로 보이나 이 작업은 읽지 않았다.
  - `cors-origins` 설정에 적힌 주소의 호스트도 Host 허용 목록에 들어간다(기본값 `http://localhost:5173`, 배포용은 빈 목록). 병합한 `server/API.md`에는 세 이름만 적혀 있었다. 브랜치 쪽이 병합 직후 문구를 고친 문서 커밋 `2d07abc`(`server/API.md` 한 줄)를 올렸는데 PR 16은 `3657d2d`로 이미 병합돼 main에 들어가지 못했다. 그 커밋을 이 기록 PR에 옮겨 담았다(cherry-pick, 문서만).
  - OpenRouter 콜백(`GET /api/ai/openrouter/callback`)에 아무 요청이나 들어오면 진행 중인 로그인이 취소된다. 방해만 되고 키에는 닿지 않는다.
- 확인하지 못한 것 — 실제 OpenRouter·GitHub 로그인, 실제 키로 한 AI 호출, 토큰 만료 동작(브랜치 쪽 기록에도 추정으로 적혀 있다), 맥에서의 테스트(자동 검사의 통과 여부로만 봤고 건수는 세지 않았다), 화면.
- 하지 않은 것 — 태그·Release·공개 전환, 8080을 새 판으로 바꾸기, PR 19 검토.
- 다음 한 가지 — PR 19(`fix/server-form-post`)를 검토해 제안 실행·decision·`POST /api/runs`의 Origin 검사가 메워지는지 확인한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (배포 4: 이 PC의 무료 모델) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — server `LocalModel.java`, `AiClient.java`, `AiAssist.java`, `ConnectController.java`, `AppConfig.java`, 테스트 `ConnectTest`, `LocalModelLiveTest`. web `SettingsScreen.tsx`, `api/*`, 테스트. `.github/workflows/local-model.yml`. `server/API.md`, `docs/QUICKSTART.md`.
- 테스트 — server 89 → 92(1건은 GitHub Actions에서만), web 80 → 82.
- 남은 것 — GitHub Actions에서 진짜 모델 결과 확인.

### 2026-12-21 (통합 26차, PR 19·PR 21 검토 뒤 병합: 폼 요청 차단, 이 PC의 무료 모델) / Claude Code(Fable 5.2, 김수빈 결정 카드 "둘 다 병합", 조율 담당 전달) / 기준: main `f31be35`

- 작업 위치 — 맥의 별도 클론 `~/Development/MergeGuard-integ`. 읽기는 `gh api`와 이 클론의 `git fetch`로만 했다. `~/Development/MergeGuard`와 8080은 건드리지 않았다. 맥에서 빌드와 테스트를 돌리지 않았고 모델을 받거나 실행하지 않았다.
- 변경 파일 — 이 기록(`STATUS.md`, `records/AI_LOG.md`). 통합 담당은 두 PR의 코드를 고치지 않았다. PR 21 브랜치에는 GitHub의 "Update branch"로 main을 합쳤다(아래).
- PR 19 검토(`fix/server-form-post`) — 새 필터 `FormPostGuard.java`(58줄), 테스트 `FormPostGuardTest.java`(108줄), `server/API.md` 7줄, 기록. 기존 코드 수정 없음, `backend/`·`runner/` 변경 0건.
  - 통합 25차에 남은 점으로 적은 "제안 실행·decision·`POST /api/runs`에 Origin 검사 없음"이 막힌다. POST·PUT·PATCH·DELETE 전부에 걸리는 필터다. Origin이 있으면 이 서버 주소이거나 `cors-origins`에 있어야 하고(아니면 403 `FORBIDDEN_ORIGIN`), 본문이 있거나 Content-Type이 적혀 있으면 JSON이어야 한다(아니면 415 `JSON_REQUIRED`). 다른 사이트의 폼 POST는 브라우저가 Origin을 붙이므로 본문이 없어도 403이고 `Origin: null`도 403이다.
  - 기존 요청: 화면은 본문이 있을 때만 JSON Content-Type을 붙인다. CLI, `action.yml`, `server/verify-server.sh`의 curl은 JSON으로 보낸다. 테스트가 Origin 없는 JSON(CLI 꼴), MCP `tools/list`, 같은 출처 화면 요청, 본문 없는 replay가 그대로 되는 것을 본다.
  - 처음 본 HEAD `8299904`의 검사는 PR 16이 들어가기 전 main(`c994ba0`)과 합친 상태로 돈 것이어서 그 점을 보고했다. 브랜치 쪽이 main을 합쳐 HEAD `1f481e8`이 됐고(자동 병합과 차이 없음을 확인), 그 검사 6개가 통과했다.
- PR 21 검토(`feature/server-local-model`) — 19개 파일, +684 −10. 새 코드 `LocalModel.java`(154줄), 새 작업 `.github/workflows/local-model.yml`, 테스트 2개, 화면 `SettingsScreen.tsx`. `backend/`·`runner/`·`submission/`·`server/data` 변경 0건. 새 코드에 42·50 하드코딩, 비밀값, 평가 정답 자료 접근 없음.
  - 하는 일: 모델 실행기를 넣지 않고 사용자가 설치해 켠 Ollama(`http://127.0.0.1:11434`)에 맡긴다. MergeGuard는 실행 파일을 받지 않고 명령을 실행하지 않는다. 모델은 `qwen2.5-coder:1.5b` 하나(약 1GB)이고, 받는 일과 체크섬 확인은 Ollama가 한다(MergeGuard 쪽 체크섬 확인은 없다).
  - 내려받기가 시작되는 길은 `POST /api/ai/local/setup` 하나이고 Origin 없는 요청은 403이다(테스트 있음). 화면은 "무료 모델 받아서 연결"을 눌러야 이 요청을 보내고, 화면을 열 때는 상태 조회(`GET /api/ai/local`)만 한다. 연결은 PR 16의 `local`로 저장돼 로컬 주소 제한이 그대로 걸리고 키는 보내지 않는다.
  - 품질 표기: `docs/QUICKSTART.md`와 화면 문구가 "작은 모델이라 제안이 서툴다", "설명이 틀릴 수 있다"고 적었고, 기록은 "충돌을 찾는 데 쓸 만하다는 근거는 없다. 한 번의 실행, 한 예제 기준"이라고 적었다. 수치는 Actions 로그와 대조했다: 실행 50736722487 `valid=1 invalid=2`, 제안 생성 69초, 요약이 영어이고 변경에 없는 조건을 지어냄. 뒤이은 실행 50737278543도 `valid=1 invalid=2`.
  - AI가 만든 입력은 기존 `engine: "connected"` 경로를 그대로 탄다. 형식 검사를 거치고 틀린 것은 실행되지 않으며 통과한 것도 사람 결정을 기다린다.
  - 평소 테스트는 테스트 안의 가짜 Ollama 응답으로만 돈다. 진짜 모델 테스트는 `MERGEGUARD_LIVE_OLLAMA=1`일 때만 돌고 그 값은 `local-model` 작업에서만 준다.
- 병합(merge commit, 각각 병합 직전에 HEAD, 검사, mergeable 확인) — 근거는 김수빈의 결정 카드 답 "둘 다 병합"(14:52 KST, 질문 "병합할까요: 보안 수정 PR 19와 이 PC의 무료 모델 PR 21?", 카드 설명 "PR 19, PR 21과 그 기록을 main에 합쳐요. 덮어쓰기 안내는 뒤에 고쳐요"). 카드 답이 오기 전에는 병합하지 않았다.
  - PR 19 → `ed0cd10`(14:53 KST). HEAD `1f481e8`, 검사 6개 통과. 검사는 main `f31be35`와 합친 상태였고, 병합 때 main은 `53327e6`(PR 23, `.github/workflows/main-watch.yml`과 `CONTRIBUTING.md`만, 이 작업이 한 일이 아니다)이었다.
  - PR 21 → `ac8790e`(14:57 KST). PR 19가 들어간 main과 합친 상태의 검사가 필요해 "Update branch"로 main `ed0cd10`을 브랜치에 합쳤다(HEAD `71e3f91` → `a9531ce`, 이력을 다시 쓰지 않음, 자동 병합과 차이 없음을 확인). 새 HEAD의 검사 8개 통과("무료 모델로 끝까지" 포함), Pages 배포 건너뜀.
- 걸리는 점(병합을 막지 않음)
  - 다른 AI가 연결된 상태에서 "무료 모델 받아서 연결"을 누르면 기존 연결과 저장된 키가 확인 없이 덮어써진다. 화면에 안내가 없다. 카드 설명대로 뒤에 고친다.
  - `local-model` 작업이 `ollama.com/install.sh`를 버전·해시 고정 없이 받아 실행한다. 권한은 `contents: read`뿐이고 관련 파일이 바뀐 PR과 손으로 실행할 때만 돈다. 돌 때마다 약 1GB를 받는다.
  - 설정 `mergeguard.ollama-url`을 로컬이 아닌 주소로 바꾸면 상태 조회와 받기 요청이 그 주소로 간다(연결 저장은 로컬 제한에 걸려 실패한다). 운영 설정으로만 바꿀 수 있다.
  - Origin 없이 JSON으로 보내는 요청은 여전히 받는다(터미널과 플러그인용). 이 PC의 다른 프로그램은 막지 않는다.
  - 받는 중 취소가 없다.
- 확인하지 못한 것 — 맥에서의 테스트(자동 검사의 통과 여부로만 봤고 건수는 세지 않았다), 모델 받기와 실행, 메모리 사용량, 모델의 라이선스, 실제 화면(받기 진행률 포함).
- 하지 않은 것 — 태그·Release·공개 전환, 8080을 새 판으로 바꾸기.
- 다음 한 가지 — 맥 작업 폴더가 비면 8080을 최신 main으로 교체하고 화면을 점검한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
### 2026-12-21 (배포 5: 무료 모델 후속) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — server `LocalModel.java`, `ConnectController.java`, 테스트 `ConnectTest`. web `SettingsScreen.tsx`, `api/client.ts`, `api/http.ts`, `settings.test.tsx`. `.github/workflows/local-model.yml`. `docs/QUICKSTART.md`, `server/API.md`.
- 한 것 — 다른 AI가 연결돼 있으면 무료 모델로 바꾸기 전에 묻는다. 자동 확인 작업은 Ollama 판과 해시를 고정하고 직접 실행할 때만 돈다. 1.5b와 3b를 세 번씩 비교해 1.5b를 유지했다(둘 다 충돌을 찾는 입력을 내지 못함, 3b는 비상업 연구용 라이선스).
- 테스트 — server 92 → 93(1건은 GitHub Actions에서만), web 82 → 83.
- 덧붙임 — 작은 모델이 5xx를 주면 한 번 더 묻는다(`AiClient`). 받는 동안 연결이 바뀌면 끝났을 때 덮어쓰지 않는다. README에 AI 연결, 무료 모델, GitHub 로그인, 요청을 받는 범위를 적었다. 테스트 server 93 → 95.
- 남은 것 — 실제 화면에서 바꾸기 확인 눌러 보기.


### 2026-12-21 (배포 6: 윈도우 지원) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — `packaging/install.ps1`, `mergeguard.cmd`, `mergeguard.ps1`, `build-dist.sh`, `INSTALL.md`. runner `Exec.java`, 테스트 `ExecHostTest`. server `Install.java`, `AppConfig.java`, 테스트 `InstallTest`. `.gitattributes`, `.github/workflows/windows.yml`, `release.yml`. `README.md`, `CLAUDE.md`, `CONTRIBUTING.md`.
- 한 것 — 윈도우에서 PowerShell로 설치하고 같은 명령을 쓴다. GitHub Actions의 윈도우 서버에서 설치부터 예제 점검(위반 1건)까지 통과. 바꿀 때마다 README도 함께 고친다는 규칙을 작업 규칙 문서에 넣었다.
- 테스트 — runner +4(`ExecHostTest`), server +1(`InstallTest`).
- 남은 것 — 윈도우에서 Docker 격리로 점검, 실제 윈도우 데스크톱에서 화면 확인, 윈도우에서 단위 테스트 전체. 평가 스냅샷 영향: runner의 빌드 명령 실행이 운영체제에 따라 달라지지만 macOS와 Linux에서는 그대로다.


### 2026-12-21 (배포 7: 앱 안의 자동 준비) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — server `AutoSetup.java`, `SetupSource.java`, `GitReader.java`, `AnalysisController.java`, `AppConfig.java`, `RunController.java`, 테스트 `AutoSetupTest`. web `ProjectScreen.tsx`, `components/Ai.tsx`, `api/*`, `index.css`, `home.test.tsx`. `server/API.md`, `docs/QUICKSTART.md`, `README.md`.
- 한 것 — AI를 연결해 두면 프로젝트 화면의 버튼 하나로 연결 파일 초안과 규칙 후보를 받는다. 서버가 두 브랜치를 실제로 띄워 시험하고 실패하면 AI에게 고치게 한다. 승인은 사람이 한다. 플러그인 설치 없이 된다.
- 테스트 — server +2(`AutoSetupTest`), web 82 → 84.
- 남은 것 — Java 자동 받기, Docker가 없을 때의 동작, 시작할 때 브라우저 열기(PR 28에서 다룸).
- 진짜 모델로 돌려 본 결과(GitHub Actions 50743659731, 50746691773, 무료 모델 `qwen2.5-coder:1.5b`) — 초안 맡기기, 형식 검사와 돌려보내기, 실제 빌드와 연결 시험, 잘못된 규칙 후보 거절, 실패했을 때 초안을 남기고 사람에게 넘기기까지 끝까지 돌았다. 이 모델은 연결 시험을 통과하는 연결 파일을 쓰지 못했다(문맥 16384에서 초안은 형식을 통과했지만 연결 시험 3번 실패, 기본 문맥에서는 첫 호출이 300초 한도를 넘김). 더 큰 모델이나 유료 모델로는 확인하지 못했다. 고칠 것: 응답 시간 한도를 넘겼을 때의 안내문이 연결 문제처럼 읽힌다.

### 2026-12-21 (배포 9: 첫 실행 안내와 오류별 안내) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — server `guides.json`, `Guides.java`, `Cli.java`, `ServerApplication.java`, 테스트 `GuidesTest`, `RealUseCliTest`. web `guides/guides.ts`, `components/Guide.tsx`, `screens/GuideScreens.tsx`, `App.tsx`, `router.ts`, `components/ui.tsx`, `RunSetup.tsx`, `AnalysisScreen.tsx`, `ProjectScreen.tsx`, `RunCompare.tsx`, `index.css`, 테스트 `guides.test.tsx`. 문서 `README.md`, `docs/QUICKSTART.md`.
- 한 것 — 처음 켜면 단계별 안내가 뜬다. 오류가 나면 그 코드의 원인, 할 일, 바로 가기가 있는 안내 화면으로 이어진다(85개 코드, 터미널 명령도 같은 안내). AI가 없거나 답하지 못해도 AI 없는 길로 이어 간다.
- 테스트 — server +6(`GuidesTest`), web 86 → 100. 안내가 빠진 코드가 있으면 양쪽 테스트가 실패한다.
- 남은 것 — 윈도우 브라우저에서 눈으로 보기. 시작 스크립트(Java 없음, Docker 꺼짐)의 문장을 같은 안내 파일에서 읽게 하기.
- 덧붙임 — PR 28과 PR 27을 합치며 `WEAK_ISOLATION_NOT_CONFIRMED` 안내를 더했고(85개), 자동 준비의 연결 시험도 약한 격리 확인을 거치게 고쳤다(`AutoSetup.RunnerTrial`, `AppConfig`). server +1(`WeakIsolationTest`), web 102건.

### 2026-12-21 (통합 27차, PR 25·PR 24 검토 뒤 병합: 무료 모델 후속, 윈도우 지원, 맥 Docker 회귀) / Claude Code(Fable 5.2, 김수빈 결정 카드 "둘 다 병합", 조율 담당 전달) / 기준: main `1d283c2`

- 작업 위치 — 맥의 별도 클론 `~/Development/MergeGuard-integ`. `~/Development/MergeGuard`와 8080은 건드리지 않았다. 맥에서 돌린 것은 아래 Docker 회귀(runner 빌드와 검증 스크립트 둘)뿐이고 단위 테스트는 돌리지 않았다.
- 변경 파일 — 이 기록(`STATUS.md`, `records/AI_LOG.md`)과 회귀 로그 2개(`runner/evidence/2026-12-21-m2-docker-mac-pr24.log`, `2026-12-21-booking-docker-mac-pr24.log`). 통합 담당은 두 PR의 코드를 고치지 않았다. README는 PR 25와 PR 24가 각자 고쳤고, 이 기록에서 더 고칠 곳은 찾지 못했다.
- PR 25(`fix/server-local-model-followup`) — 처음 본 HEAD `7bc680c`, 병합한 HEAD `ec51e1b`.
  - 다른 AI가 연결돼 있으면 `POST /api/ai/local/setup`이 `replace: true` 없이는 409 `AI_ALREADY_CONNECTED`를 돌려주고 기존 연결과 키를 그대로 둔다(서버에서 강제, 테스트 있음). 화면은 그 안내문과 "무료 모델로 바꾸기", "그대로 두기"를 보여 준다.
  - 처음 볼 때 남은 경로로 적은 것(모델을 받는 동안 다른 AI를 연결하면 끝날 때 덮어씀)은 브랜치 쪽이 고쳤다. 받기를 시작할 때의 연결과 끝났을 때의 연결이 다르면 덮어쓰지 않고 안내를 남긴다(테스트가 키 보존을 본다).
  - 재시도: 서비스가 `local`이고 답이 5xx일 때만 한 번 더 보낸다. `local`은 로컬 주소만 받으므로 유료 호출이 두 번 나가는 경로는 없다(테스트가 로컬 2번, 호환 주소 1번을 본다).
  - `local-model` 작업: Ollama `v0.40.25`를 GitHub 릴리스 파일로 받고 sha256을 대조한다. 고정한 해시가 릴리스가 공개한 그 파일의 digest와 같은 것을 확인했다. 이제 손으로 실행할 때와 워크플로 파일을 바꿀 때만 돈다.
  - 진짜 모델 검사는 흔들린다: `7bc680c`에서 실패(실행 50740003603, Ollama가 500을 돌려줘 제안 0개), `f1ad760`과 `ec51e1b`에서 통과. 문서의 수치(1.5b 2/4, 0/3, 2/3, 3b 2/3, 2/3, 3/3, 메모리 1.2GB)는 Actions 로그와 대조했다.
  - README: 통합 26차 보고에서 낸 빠진 목록(AI를 쓰는 길, 연결 메뉴와 외부 AI, "유료 API 호출 없이" 문장, 무료 모델과 바꾸기 전 확인, 내장 생성기, GitHub 로그인, `docs/MCP-CLIENTS.md` 링크, 요청을 받는 범위, 키와 토큰 저장 위치)이 들어갔고 문구가 동작과 맞는다.
- PR 24(`feature/windows-support`) — 처음 본 HEAD `5f81ac7`, 병합한 HEAD `992ea68`. `backend/` 변경 0건, 판정 코드 변경 0건.
  - runner는 `Exec.java`와 테스트 1개만 바뀌었다. 윈도우가 아니면 받은 명령 목록을 그대로 쓰므로 맥과 리눅스에서 실행되는 명령은 전과 같다. 윈도우에서만 `sh gradlew`를 `cmd /c gradlew.bat`으로, `sh mvnw`와 `mvn`을 cmd를 거쳐 부른다.
  - `install.ps1`: 이 저장소의 GitHub Releases에서 묶음과 `.sha256`을 받아 대조하고, 관리자 권한 없이 `%LOCALAPPDATA%\MergeGuard`에 설치한다.
  - 검토에서 낸 점: 묶음의 `VERSION` 검사가 `..`을 통과시켜 설치 폴더의 상위 폴더를 지울 수 있었다. 브랜치 쪽이 `install.ps1`과 `install.sh` 둘 다 판 이름을 숫자.숫자.숫자 꼴(뒤에 `-dev.12` 같은 꼬리)만 받게 고쳤고, 손댄 묶음을 거절하는지 보는 단계를 `release.yml`과 `windows.yml`에 넣었다. `install.sh`에도 같은 허점이 있었다는 것은 이 수정으로 알았다. 릴리스가 쓰는 판 이름(`X.Y.Z`, `X.Y.Z-dev.N`)은 새 검사를 통과한다.
  - 윈도우 실행(windows-latest): 설치, 명령 확인, 서버 시작, 등록, 규칙 초안과 적용, 예제 점검까지 돌아 "규칙 위반 1건"이 나온다. 점검은 Docker 없이 프로세스 격리다. 규칙 적용은 CI가 API로 대신 하고 그렇게 기록한다. `doctor`의 종료 코드를 보지 않던 것은 브랜치 쪽이 보게 고쳤다.
  - `5f81ac7` 이후 변경: `install.ps1`, `install.sh`, 워크플로 2개, 기록. runner와 backend는 다시 바뀌지 않았다. 새 HEAD `f2d637c`의 윈도우 작업은 새로 넣은 CI 단계에서 실패했다(Git Bash의 tar가 `D:\...`의 `D:`를 원격 호스트로 읽음, 제품 코드 아님). 브랜치 쪽이 상대 경로로 고쳤고(`0300e6e`, `992ea68`, 워크플로만) `992ea68`의 검사가 모두 통과했다.
  - `CLAUDE.md`와 `CONTRIBUTING.md`에 README 규칙이 들어갔다("무엇을 바꾸든 README.md에서 달라져야 할 부분이 보이면 같은 PR에서 README도 고친다"). 김수빈의 말("이제 뭔갈 할 때마다 readme에 변경할게 보이면 readme도 수정하자", 15:08 KST)과 맞고, "같은 PR에서"는 덧붙인 해석이다.
- 맥 Docker 회귀(PR 24가 runner를 바꿔서 돌림) — PR 24 HEAD `5f81ac7`, Docker 28.3.2, 예제 저장소는 `lab/build-notice-lab.sh`, `lab/build-booking-lab.sh`로 임시 폴더에 새로 만들었다. 병합한 HEAD `992ea68`까지 runner 변경이 없어 다시 돌리지 않았다.
  - `runner/verify-m2.sh`(notice 8건): VIOLATION, VIOLATION(재실행), VIOLATION(수정본 재검증), PASS, VIOLATION, TEXT_CONFLICT, INCONCLUSIVE(빌드 실패), INCONCLUSIVE(환경 오류).
  - `runner/verify-booking.sh`(booking 7건): VIOLATION, VIOLATION(재실행), VIOLATION(수정본 재검증), PASS, PASS, PASS, INCONCLUSIVE(환경 오류).
  - 12월 18일 맥 기록(`2026-12-18-m2-docker-mac-full.log`, `2026-12-18-booking-docker-mac-full.log`)과 실행 ID와 저장소 경로만 가리고 비교했다. 15건 모두 같고 로그 전체에서 다른 줄이 0줄이다(커밋 ID, 발송·중복 수, 위반 대상, 이미지 digest 포함).
  - 로그의 임시 폴더 경로는 `/tmp/lab27`로 바꿔 적었다. 시작할 때 다른 작업이 Docker와 Gradle을 쓰고 있어 끝나기를 기다렸다가 돌렸다. 띄운 컨테이너는 남지 않았고 별도 클론의 `runner/build`는 지웠다.
- 병합(merge commit, 각각 병합 직전에 HEAD, 검사, mergeable 확인) — 근거는 김수빈의 결정 카드 답 "둘 다 병합"(15:38 KST, 질문 "병합할까요: 무료 모델 후속 PR 25와 윈도우 지원 PR 24?", 카드 설명 "PR 25, PR 24와 그 기록을 main에 합쳐요. 윈도우 설치 허점은 뒤에 고쳐요").
  - PR 25 → `f35d674`(15:38 KST). HEAD `ec51e1b`, 검사 8개 통과("무료 모델로 끝까지" 포함), Pages 배포 건너뜀. 병합 뒤 main 검사 통과.
  - PR 24 → `cdee260`(15:53 KST). PR 25 병합 뒤 기록 파일 3개가 충돌해 브랜치 쪽이 main을 합쳤다(자동 병합과 다른 곳은 그 기록 파일 3개뿐임을 확인). HEAD `992ea68`, 검사 10개 통과(윈도우 작업 포함), publish 건너뜀.
- 걸리는 점(병합을 막지 않음)
  - 윈도우는 GitHub Actions의 프로세스 격리로만 확인됐다. 윈도우 실제 PC, 윈도우의 Docker 격리, 화면, 윈도우에서의 단위 테스트 전체는 확인되지 않았다.
  - 윈도우 설치와 명령이 `-ExecutionPolicy Bypass`로 PowerShell을 부른다.
  - README의 "키와 토큰을 응답, 기록, 로그에 남기지 않습니다" 가운데 응답과 설정 표시는 코드와 테스트로 확인했지만 로그 전체는 따로 확인하지 못했다.
  - `LocalModel.java`를 고쳐도 진짜 모델 검사는 자동으로 돌지 않는다(흔들림과 내려받기 크기 때문에 줄였다).
  - 워크플로의 외부 액션은 태그(`@v4`) 고정이고 커밋 해시 고정은 아니다(기존 워크플로와 같다).
- 확인하지 못한 것 — 위 걸리는 점의 첫째와 셋째, 맥에서의 단위 테스트 전체, 실제 로그인과 실제 키 호출, 모델 받기와 실행(맥), 실제 화면.
- 디스크 여유(`df -h ~`) — 회귀 시작 4.2GB → notice 뒤 2.4GB → booking 뒤 3.7GB → 병합 뒤 5.4GB. 줄어든 것은 이 작업의 산출물(수 MB)이 아니라 Docker 가상 디스크와 스왑 쪽으로 보인다. 1.5GB 아래로 내려간 적은 없다.
- 하지 않은 것 — 태그·Release·공개 전환, 8080을 새 판으로 바꾸기, 화면 점검.
- 다음 한 가지 — 맥 작업 폴더가 비면 8080을 최신 main으로 교체하고 화면("연결"의 무료 모델 바꾸기 확인 포함)을 점검한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (배포 8: Java와 Docker 없이 시작, 약한 격리는 처음 한 번 확인) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — `packaging/install.sh`, `install.ps1`, `mergeguard`, `mergeguard.ps1`, `INSTALL.md`. runner `Main.java`, 테스트 `IsolationOptionTest`(새 파일). server `WeakIsolation.java`(새 파일), `RunService.java`, `RunController.java`, `Cli.java`, 테스트 `WeakIsolationTest`(새 파일), `WebAndSystemTest`. web `App.tsx`, `api/client.ts`, `api/http.ts`, 테스트 `realuse.test.tsx`. `.github/workflows/release.yml`, `windows.yml`. `README.md`.
- 한 것 — Java 21이 없으면 설치가 판과 sha256을 고정한 Temurin JDK를 설치 폴더에 받아 둔다. 켜지면 브라우저를 연다. Docker가 꺼져 있으면 약한 격리로 점검해도 되는지 처음 한 번 묻고(터미널 또는 화면) 답을 이 PC에 기억한다. 확인 전에는 점검을 접수하지 않아 점검하는 앱이 뜨지 않는다. 터미널이 아닌 실행에서는 `--mergeguard.isolation=process`를 적었을 때만 약한 격리로 켠다. 경고("믿을 수 있는 저장소에만 쓰세요")는 터미널, 화면, README, 설치 문서에 있다.
- 테스트 — server +5(`WeakIsolationTest`), runner +1(`IsolationOptionTest`), web +2(88건). 시작 스크립트 경로는 `release.yml`과 `windows.yml`이 설치본으로 확인한다.
- 남은 것 — 사람이 해야 하는 것: Docker 설치(관리자 권한과 재시작이 필요할 수 있어 대신 하지 않는다), Git 설치, 약한 격리 확인. 확인하지 못한 것: 윈도우 터미널에서 묻고 답하는 경로, 실제 브라우저에서 확인 알림의 모양. 평가 스냅샷 영향: backend와 inputgen 변경 없음. runner는 `--isolation`에 모르는 값을 주면 실행하지 않고 멈춘다(`docker`와 `process`에서는 전과 같다). 서버는 격리 설정이 `confirm`이고 확인이 없을 때만 점검을 거절한다. 이어서 할 것: 자동 준비(PR 27)의 연결 시험이 서버 설정 값을 실행기에 그대로 넘기므로, 두 PR이 만나는 곳에서 `WeakIsolation.forRun()`을 쓰게 고쳐야 한다(고치기 전에는 확인을 묻는 방식에서 자동 준비의 연결 시험이 실행되지 않고 멈춘다).

### 2026-12-21 (통합 28차, PR 31·PR 28 검토 뒤 병합: MIT 라이선스, Java 받기·약한 격리 확인·브라우저 열기) / Claude Code(Fable 5.2, 김수빈의 답 "ㄱㄱ"와 결정 카드 "처음 한 번 확인받기", 조율 담당 전달) / 기준: main `f5460f2`

- 작업 위치 — 맥의 별도 클론 `~/Development/MergeGuard-integ`. 맥에서 빌드와 테스트는 돌리지 않았다. 검증은 코드 읽기와 GitHub Actions 결과다.
- 변경 파일 — 이 기록(`STATUS.md`, `records/AI_LOG.md`)뿐이다. 통합 담당은 두 PR의 코드를 고치지 않았다.
- PR 31(`chore/repo-license`, HEAD `a71b3cd`) → 병합 `9249538`(16:27 KST쯤).
  - 근거: 조율 담당이 "라이선스: MIT를 추천한다(특허 조항까지 원하면 Apache 2.0)"와 v0.10.0을 물은 메시지에 김수빈이 직접 단 답 "ㄱㄱ"(16:19 KST). MIT 추가를 가리킨다고 판단했다. v0.10.0 태그와 릴리스는 하지 않았다.
  - `LICENSE`는 표준 MIT 전문과 같다. 저작권자 표기는 "2026 김수빈 (mergeguard-dev)"이고, 이 표기는 김수빈의 말로 직접 확인된 것이 아니다.
  - 바뀐 것: `LICENSE`, README(배지, 라이선스 절), `.claude-plugin/marketplace.json`, `plugin/mergeguard/.claude-plugin/plugin.json`, Homebrew 초안의 `license` 값. 코드 변경 없음. 검사 통과.
  - 남은 점: `plugin/.claude-plugin/marketplace.json`에 `license`가 없다. 저장소에 Gradle wrapper jar 6개(Apache-2.0)가 있다. 설치 묶음이 의존성을 한 jar에 담아 배포하는데 제3자 고지 파일이 없다(PR 32가 다룬다). PR 31에는 STATUS 기록이 없어 여기에 적는다.
- PR 28(`feature/packaging-first-run`) — 처음 본 HEAD `789e553`, 다시 본 HEAD `489854b`, 병합한 HEAD `8c304c7` → 병합 `b194c53`(16:43 KST).
  - 근거: 결정 카드 "정해 주세요: Docker가 꺼져 있을 때 MergeGuard가 어떻게 켜질까요?"에서 김수빈이 고른 "처음 한 번 확인받기"(16:07 KST, 카드 설명 "약한 격리로 켜기 전에 한 번 묻게 고친 뒤 병합해요").
  - 처음 본 판(`789e553`)은 Docker가 꺼져 있으면 묻지 않고 프로세스 격리로 켰다. 이것을 김수빈에게 물었고 위 답을 받아 브랜치 쪽이 고쳤다.
  - 확인 절차(코드로 확인): 터미널에서 켜면 경고와 함께 `yes`를 받는다. 받지 못하면 서버는 켜지되 점검 접수(`RunService.submit`)를 409 `WEAK_ISOLATION_NOT_CONFIRMED`로 거절한다. `mergeguard try`도 같은 확인을 거친다. "다시 실행"도 지금의 확인 상태를 따른다(검토에서 낸 점, `9f30298`에서 고침). 실행기는 모르는 `--isolation` 값을 종료 코드 64로 거절한다(전에는 docker가 아니면 프로세스로 띄웠다).
  - 확인 기록: `~/.mergeguard/data/weak-isolation.json`. 화면의 "확인 취소"나 파일 삭제로 되돌린다. 화면에서 하는 확인은 화면에서 온 요청만 받는다(`SameOrigin.screenOnly`).
  - 터미널이 아니면 약한 격리로 바꾸지 않고 전에 한 확인도 쓰지 않는다. `--mergeguard.isolation=process`를 직접 적어야 한다.
  - "믿을 수 있는 저장소에만" 문장: 터미널, 화면 띠, README, `packaging/INSTALL.md`에 있다.
  - Java 받기: 처음 본 판은 Adoptium API의 "최신"을 받고 같은 응답의 해시와 대조했다. 병합한 판은 판과 sha256을 설치 스크립트에 고정했고(`jdk-21.0.13.1+2`, 윈도우 ARM64만 `jdk-21.0.12.1+1`), 새 JDK를 옆 폴더에 풀어 실행해 본 뒤 바꾼다. 묻지 않고 받으며(안내 한 줄), `--no-java` / `-NoJava`로 끈다. 이미 Java 21 이상이 있으면 받지 않는다. 고정한 해시 값이 Adoptium의 값과 같은지는 통합 담당이 따로 대조하지 않았다(CI가 실제로 받아 대조해 통과한 것은 봤다).
  - 브라우저 열기: `http://127.0.0.1:<포트>`만 열고, 서버가 응답한 뒤, 터미널에서 직접 켰을 때만 연다. `--no-open`으로 끈다. 포트는 숫자만 받는다.
  - runner 변경: `Main.java`의 옵션 값 검사 15줄과 테스트 1개. `docker`와 `process`는 전과 같이 통과하므로 맥 Docker 회귀는 다시 돌리지 않았다(리눅스의 "예제 저장소 점검"은 통과). backend, inputgen 변경 0건.
  - 윈도우 검사: HEAD `489854b`에서 "서버 켜기" 단계가 종료 코드 1로 실패했다(실행 50750674408, 오류 문구 없이 20초 만에 끝나 어느 줄인지 로그로 알 수 없었다). 브랜치 쪽이 그 단계를 고쳤다(`fc2920d`: 첫 서버를 끄지 않고 다른 포트 18079에 두기, 단계마다 한 줄 적기, 실패하면 내용과 서버 기록 보여 주기). HEAD `8c304c7`의 실행 50752158400은 통과했다. 같은 커밋의 재실행이 아니라 워크플로를 바꾼 뒤의 통과다. 원인 미확정, 1회 실패 뒤 워크플로 수정 후 통과. 제품 코드의 결함으로 볼 근거는 찾지 못했다(실패한 단계에서 달라진 것은 서버를 끄고 다시 켜는 CI 쪽 절차다).
  - 병합 직전: MERGEABLE, CLEAN, 검사 11개 통과(Pages 배포와 publish는 건너뜀). 검사는 PR 31이 들어간 main `9249538`과 합쳐 돌았다.
- 병합하지 않은 것
  - PR 27(`feature/server-auto-setup`, HEAD `71a62de`): 검토만 했다. main과 충돌(STATUS.md, AI_LOG.md)해 검사가 돌지 않았다. 승인 관문은 유지된다(초안과 규칙 후보는 대기 상태로만 저장). 연결 시험은 사람이 읽기 전의 AI 초안으로 그 저장소 앱을 실제로 띄운다. 연결 시험이 서버의 격리 설정값을 실행기에 그대로 넘겨, PR 28 뒤에 단독으로 합치면 확인 모드에서 실행기가 `confirm`을 거절해 자동 준비가 매번 실패한다(AI 호출 최대 4번이 나간다). PR 30의 수정과 함께 들어가야 한다. 1.5b 실행 기록은 Actions 로그(50746691773)와 맞았다.
  - 16:28 KST의 두 번째 "ㄱㄱ"는 어느 메시지에 단 답인지 통합 담당에게 전달되지 않아 PR 27, PR 30의 병합 근거로 쓰지 않았다.
  - PR 30은 보지 않았다.
- README 점검 — PR 31과 PR 28이 각자 고쳤다(라이선스 절, 설치본 문단, 약한 격리 문단). 이 기록에서 더 고칠 곳은 찾지 못했다.
- 걸리는 점(병합을 막지 않음)
  - `--mergeguard.isolation=process`나 같은 뜻의 환경 변수·설정을 직접 주면 확인 없이 약한 격리로 돈다(문서에 적힌 선택).
  - JDK를 묻지 않고 받는다(약 200MB). CI의 묶음 작업과 윈도우 작업이 JDK를 실제로 받는다(캐시를 넣었다).
  - 윈도우 설치와 명령은 여전히 `-ExecutionPolicy Bypass`를 쓴다.
- 확인하지 못한 것 — 맥에서 JDK를 실제로 받는 것, 맥과 윈도우 데스크톱에서 브라우저가 실제로 열리는 것과 터미널 물음이 실제로 보이는 모양, 윈도우 실제 PC, 실제 화면의 띠와 버튼(코드와 web 테스트로만 봤다), 윈도우 검사 실패의 원인.
- 디스크 여유(`df -h ~`) — 4.9GB.
- 하지 않은 것 — 태그·Release(v0.10.0 포함)·공개 전환, 맥 빌드와 테스트, 8080 교체.
- 다음 한 가지 — PR 27이 main에 맞춰지면 PR 30의 격리 수정과 함께 들어가는지 확인해 다시 검토한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (배포 10: 제3자 라이선스 고지) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — `packaging/ThirdPartyNotices.java`, `third-party-web.mjs`, `THIRD_PARTY_HEADER.txt`(새 파일), `build-dist.sh`. `.github/workflows/release.yml`. `plugin/.claude-plugin/marketplace.json`. `README.md`.
- 한 것 — 설치 묶음에 `THIRD_PARTY_NOTICES`를 넣는다. 묶음에 실제로 들어간 라이브러리에서 라이선스 표시와 LICENSE, NOTICE 원문을 읽어 만들고, 표시를 확인하지 못한 것이 있으면 묶음을 만들지 않는다. 플러그인 목록에 MIT를 적었다.
- 남은 것 — 법률 검토는 하지 않았다. 설치 스크립트가 받는 JDK의 고지는 그 JDK 폴더 안에 있다고만 적었다.

### 2026-12-21 (배포 11: AI의 답이 늦을 때의 안내) / Claude Code(Fable 5.2, 조율 담당 전달 범위)

- 변경 파일 — `server/src/main/java/mergeguard/server/AiClient.java`, `server/src/test/java/mergeguard/server/AiClientTimeoutTest.java`(새 파일).
- 한 것 — 연결은 됐는데 답이 5분 안에 오지 않은 경우를 연결 실패와 다른 말로 알린다. 이 PC의 모델이면 할 수 있는 일을 덧붙인다.
- 남은 것 — Anthropic 공식 SDK 경로의 시간 초과 문구는 그대로다.

### 2026-12-21 (통합 29차, PR 32·PR 27·PR 30·PR 34 병합: 제3자 고지, 자동 준비, 안내 화면, 시간 초과 문구) / Claude Code(Fable 5.2, 김수빈의 답 "ㄱㄱ"(18:00 KST)와 결정 카드 "안내 고친 뒤 병합", 조율 담당 전달) / 기준: main `449dfe9`

- 작업 위치: 별도 복제본 `MergeGuard-integ`. 읽기는 `gh api`와 `git fetch`로만 했다. 맥에서 빌드·테스트·모델 실행은 하지 않았다.
- 변경 파일: `STATUS.md`, `records/AI_LOG.md` (이 기록뿐).
- 병합 (모두 merge commit, 병합 직전에 head·mergeable·검사를 다시 봄):
  - PR 32 (head `29eed93`) → main `6af53f9` (18:01 KST). 제3자 라이선스 고지.
  - PR 27 (head `0ef5cdf`) → main `c23158d` (18:02 KST). 자동 준비.
  - PR 30 (head `75cedba`) → main `af219b4` (18:03 KST). 첫 실행 안내와 오류별 안내.
  - PR 34 (head `2ad03ac`) → main `d0726aa` (18:09 KST). AI의 답이 늦을 때의 문구.
- 병합의 근거: 17:21 KST 결정 카드의 답 "안내 고친 뒤 병합"(PR 32·34는 지금, PR 27·30은 화면 안내 보강 뒤)은 통합 담당에게 서버의 사본으로만 왔다. 사본은 승인이 아니어서 병합을 멈추고 직접 답을 요청했고, 18:00 KST에 김수빈의 "ㄱㄱ"가 본인 메시지로 도착한 뒤 병합했다. 범위는 카드에 있던 네 PR로 잡았다.
- PR 35는 병합하지 않았다. 카드에 없던 PR이고, "35까지"를 묻는 조율 담당의 질문 원문이 통합 담당에게는 조율 담당의 말로만 전해져 "ㄱㄱ"가 거기까지 포함하는지 확인할 수 없었다.
- PR 27 안내 보강 확인 (`52ad713` 이후): 맡기는 버튼 바로 위에 "한 번 누르면 연결한 AI를 최대 4번 부릅니다. 유료 서비스면 그만큼 요금이 나갈 수 있습니다"와 "사람이 읽기 전의 AI 초안으로 이 저장소의 앱을 이 PC에서 실제로 빌드해 띄웁니다. 믿을 수 있는 저장소에서만 누르세요"가 들어갔다. 숫자는 서버가 내려주는 `maxAiCalls`이고 `AutoSetup.MAX_CALLS = 4`와 같다. web 테스트가 문구를 확인한다.
- PR 27의 안내 외 변경: `CustomProjects.replace`. `adapter.json`·`project.json`·`rules.json`을 같은 폴더의 임시 파일에 다 쓴 뒤 원자적 이름 바꾸기로 교체한다. 실패하면 원본이 남고 임시 파일은 지운다. 이름 바꾸기가 거절되면 25ms 간격으로 20번까지 다시 한다. `ReplaceFileTest`가 있다.
- PR 30 확인 (`565a2e4` 이후): 시작 스크립트 두 개는 안내 코드(`START_JAVA_MISSING`, `START_DOCKER_OFF`)를 적는 출력만 늘었고 종료 코드와 분기는 그대로다. `GuidesTest`가 화면용·시작용 안내 11개도 쓰는 곳과 대조한다.
- PR 34 확인: 새 head `2ad03ac`는 `3848ee9`에 main `6af53f9`를 합친 것뿐이다. main과의 차이는 PR 34의 다섯 파일(`AiClient.java`, `AiClientTimeoutTest.java`, 기록 셋)뿐이고 `AiClient.java`는 `3848ee9`와 같다.
- 검사: 병합 직전 네 PR 모두 통과. main `6af53f9` 7개 성공, `af219b4` 8개 성공(Pages 배포는 건너뜀). `c23158d`는 1분 뒤의 다음 병합으로 runner·server 테스트가 취소됐고, 같은 내용을 담은 `af219b4`에서 통과했다. `d0726aa`의 main 검사는 이 기록을 쓰는 시점에 끝나지 않았다.
- 정정 (통합 28차): PR 28 head `489854b`에서 윈도우 "서버 켜기"가 오류 문구 없이 종료 코드 1로 끝난 것(실행 50750674408)을 "원인 미확정"으로 적었다. 원인은 CI 단계에 남은 종료 코드다. 포트 값 확인에서 `mergeguard`가 64로 끝난 뒤 단계 끝에 `exit`가 없어 러너가 그것을 단계의 결과로 삼았다. 확인용 실행 50755576360의 로그에서 그것만으로 같은 증상이 나오는 것을 봤다("mergeguard의 종료 코드: 64", 오류 없이 끝까지 진행, "Process completed with exit code 1"). 제품 결함이 아니다. 이 확인과 주석은 PR 35에 있고 아직 main에 없다.
- 걸리는 점:
  - `CustomProjects.replace`는 `Files.createTempFile`을 써서, 맥과 리눅스에서는 새로 쓴 파일의 권한이 소유자 전용(0600)이 된다. 해는 없지만 전과 다르다.
  - 손으로 확인한 라이선스 12개는 main에서 아직 판에 묶여 있지 않다(PR 35가 판과 sha256으로 고정). 윈도우 작업의 고지 확인도 PR 35에 있다.
  - 자동 준비는 작은 무료 모델로는 쓸 만한 연결 파일을 내지 못했다(기록용 작업의 결과, 판정하지 않는 작업).
- 확인하지 못한 것: 실제 화면(안내 문구의 모양, 안내 화면), 맥에서의 로컬 실행, 실제 유료 AI로 한 자동 준비, 묶음에 든 `THIRD_PARTY_NOTICES`의 내용, 손으로 확인한 라이선스 값의 Maven Central 대조.
- README: PR 27이 README와 QUICKSTART에 자동 준비의 두 가지 주의를, PR 32가 묶음의 제3자 고지를 적었다. 이번 병합으로 더 고칠 곳은 찾지 못했다.
- 디스크: 여유 5.0GB.
- 하지 않은 것: 태그, 릴리스(v0.10.0 포함), 공개 전환, PR 35 병합, 맥 작업 폴더와 8080 포트 손대기.
- 다음 한 가지: 맥 작업 폴더가 비면 8080의 서버를 최신 main으로 바꾸고 화면을 점검한다.

### 2026-12-21 (전체 점검과 설치본 예제, AUDIT-01) / Claude Code(Fable 5.2, 김수빈 요청 "지금 개발하는거 말고 전체적으로 잘 되어 있는지 확인하고 더 할거 없는지 봐바", 조율 담당 전달) / 기준: 점검 main `f5460f2`, 수정 main `d0726aa`

- 작업 위치 — 맥의 임시 폴더에 새로 받은 클론. `~/Development/MergeGuard`와 8080은 건드리지 않았다.
- 점검에서 확인한 것(main `f5460f2`, 16:09~16:13 KST)
  - main의 자동 검사 6개 통과(실행 50747125927). 전체 이력 gitleaks와 `tools/check_public.sh` 통과.
  - v0.9.0을 임시 폴더에 `install.sh`로 설치해 8091로 켰다. 공개 GitHub 저장소 불러오기(뼈대 생성), stockroom 등록, 규칙 초안과 적용, Docker로 네 버전 점검이 43초에 끝나 "규칙 위반 1건(stock 16 > 10, 합친 결과에서만)", 종료 코드 1이 나왔다(실행 R20261221-071131-4305, 임시 폴더라 기록은 남기지 않았다). 규칙 적용은 임시 설치본에서 API로 대신 했다.
- 점검에서 낸 것
  1. v0.9.0이 main보다 95커밋 뒤였다. 윈도우 설치 파일, AI 연결, Host 검사(`SameOrigin`)가 없다. v0.9.0은 다른 Host 이름으로 온 요청에 200을 돌려줬다.
  2. LICENSE가 없었다(PR 31로 해결).
  3. 설치본에 예제가 없었다. README는 설치 직후 바로 돌려 볼 수 있다고 적고 있었다(이 PR로 해결).
  4. QUICKSTART의 "원격 주소는 받지 않는다", "화면에서 토큰이나 비밀번호를 받지 않는다", CLAUDE.md의 "외부 URL 입력 기능은 범위 밖"이 GitHub 불러오기, GitHub 로그인과 어긋났다(이 PR로 고침).
  5. 이 파일의 머리 부분(기준일 12/18, 테스트 수, M4·M5 미착수)과 docs/04-delivery.md의 결과 표(전부 미측정)가 낡아 있었다(이 PR로 고침).
  6. 공개 전환 전 할 일: 이력의 커밋 14개에 맥 계정 경로, 231개에 개인 메일이 작성자로 남아 있다. docs/PUBLISHING.md의 이력 다시 만들기에 `--author-email`을 붙여야 한다.
- 변경 파일(이 PR) — `packaging/examples.json`(새 파일), `packaging/build-dist.sh`, `packaging/THIRD_PARTY_HEADER.txt`, `server/src/main/java/mergeguard/server/Examples.java`(새 파일), `server/src/main/resources/application-dist.yml`, `server/src/test/java/mergeguard/server/ExamplesTest.java`(새 파일), `server/src/main/java/mergeguard/server/ExampleInputs.java`(새 파일), `server/src/main/java/mergeguard/server/ProjectRegistry.java`, `server/src/test/java/mergeguard/server/WebAndSystemTest.java`, `server/API.md`, `web/src/api/http.ts`, `web/src/api/http.test.ts`(새 파일), `.github/workflows/release.yml`, `.github/workflows/windows.yml`, `README.md`, `packaging/INSTALL.md`, `docs/QUICKSTART.md`, `docs/04-delivery.md`, `CLAUDE.md`, 이 기록.
- 예시 입력 목록 — 통합 쪽이 새로 받은 복제본에서 예제의 "시험할 상황"이 비어 "점검 시작"을 누를 수 없는 것을 찾았다(조율 담당 전달). 화면이 예시 입력 목록을 `npm run fixtures`로 만든 사본에서 읽는데, 그 사본은 저장소에 없고 설치 묶음에서도 빠진다. 이 작업의 첫 확인은 API로만 해서 놓쳤다. 서버가 `examples/`의 예시를 직접 주는 `GET /api/examples`를 더하고 화면이 그것을 먼저 쓰게 고쳤다(`ExampleInputs.java`, `web/src/api/http.ts`, `server/API.md`). GitHub Actions가 이 브랜치로 만든 묶음(실행 50769678591)을 맥의 임시 폴더에 설치해 화면에서 확인했다(18:32 KST): "예제로 써 보기"에 예제 두 개, 실습실 예약 예제의 브랜치가 extend와 book으로 골라져 있고 "시험할 상황"에 예시 둘이 나오며, "점검 시작"을 눌러 Docker 격리로 69.7초 뒤 "지금 합치면 안 됩니다, 같은 실습실 예약이 10분 겹칩니다"(위반 3)가 나왔다.
- 한 것 — 설치 묶음에 공지 알림과 실습실 예약 예제 저장소를 Git 묶음 파일로 담고, 설치본을 처음 켤 때 작업 폴더의 `data/examples`로 풀어 "예제로 써 보기"에 등록한다. 판단은 records/DECISIONS.md의 AUDIT-01.
- 테스트(맥, `./gradlew --no-daemon cleanTest test`, Docker 미사용) — backend 114, runner 40, inputgen 44, server 125건 통과, 실패 0, 건너뜀 1(server의 진짜 모델 검사 `LocalModelLiveTest`, 환경 변수가 있을 때만 돈다). server는 새 `ExamplesTest` 5건 포함. 그 뒤 더한 것: server `WebAndSystemTest` +1(예시 입력 목록, 맥에서 통과), web +3(`http.test.ts`, 맥에서 돌리지 않았고 GitHub Actions가 돌린다). web의 그 전 값은 GitHub Actions의 102건이다.
- 평가 스냅샷 영향 — backend, runner, inputgen, prompts 변경 없음. `prompts/generate.md`와 `examples/input.schema.json`의 sha256이 평가조건.md의 값과 같은 것을 확인했다. 스냅샷 뒤에 바뀐 것은 inputgen의 겨냥 생성기 추가(무작위 경로는 그대로)와 runner의 윈도우 전용 분기다. 20건 평가는 다시 돌릴 필요가 없다고 판단했다.
- 남은 것 — "AI 없이 만들기"의 사후 보조 측정(별도 평가 절차로, 아직 하지 않음). v0.10.0 태그와 맥·윈도우 새 설치 확인. 쇼핑, 재고 예제는 설치본에 없다. 윈도우 실제 PC와 윈도우 Docker 격리는 여전히 확인되지 않았다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (통합 30차, PR 37 병합, 8080 데모를 최신 main으로 교체, PR 35 보류) / Claude Code(Fable 5.2, 김수빈의 답 "진행해"(23:16 KST), 조율 담당 전달) / 기준: main `3f49074`

- 작업 위치: 병합과 기록은 별도 복제본 `MergeGuard-integ`, 데모 교체는 맥 작업 폴더(서버를 그 폴더에서 켠다).
- 변경 파일: `STATUS.md`, `records/AI_LOG.md`, `records/screens/2026-12-21-integ30-*.png` 8장.
- 근거: 조율 담당이 "PR 37과 PR 35를 병합하고 8080 데모를 최신판으로 바꿔도 될지"를 물은 글에 김수빈이 23:16 KST "진행해"로 답했다(본인 메시지로 확인).
- 병합: PR 37 (head `944014a`) → main `5e351f3` (23:17 KST, merge commit). 병합 직전 검사 11개 통과, main `5e351f3` 검사 8개 성공(Pages 배포는 건너뜀).
- PR 37 검토: `GET /api/examples`는 입력 스키마가 있는 `examples/` 폴더의 `.json`만 이름순으로 내보내고 요청에서 경로를 받지 않는다. 화면은 이 API를 먼저 쓰고 없을 때만 사본 파일을 쓴다. 설치 묶음에 예제 저장소 두 개가 git 묶음 파일로 들어가 처음 켤 때 작업 폴더에 풀린다. runner·backend·inputgen 변경 없음.
- PR 35 보류: main을 합친 head `89dbb5f`에서 bundle 검사가 실패했다(실행 50820603715). "풀어서 설치해 보기"에서 `/api/projects`가 `[]`였다. PR 35의 변경이 아니라 PR 37이 넣은 확인의 경합으로 본다. `release.yml`은 `/api/system`이 뜨자마자 프로젝트 목록을 묻는데, 예제 풀기(`Examples`, ApplicationRunner)는 서버가 요청을 받기 시작한 뒤에 돈다. PR 37 head와 main에서는 통과했다. `windows.yml`의 충돌 해결은 PR 37의 예제 확인과 PR 35의 고지 확인·재시작 단계가 모두 남아 있다.
- 사전 점검(18시대, 교체 전): main `3f49074`를 별도 복제본에서 빌드해 8096에 띄웠다. api 1.8, 격리 `docker`. 공지 예제 `R20261221-091745-f742` MERGE_ONLY 8건, 예약 예제 `R20261221-091855-2cf5` MERGE_ONLY 3건. 이때는 예시 입력 목록이 비어 `npm run fixtures`를 돌린 뒤 실행했다(PR 37이 고친 문제). 확인 뒤 8096 서버를 끄고 빌드 산출물을 지웠다.
- 8080 교체:
  - 작업 폴더를 main `5e351f3`으로 올렸다(fast-forward). 그 전에는 `chore/packaging-notices-checks`에 있었고 커밋 안 된 변경은 추적 밖의 로그 하나였다. `submission/` 11개 파일은 전후가 같다.
  - 옛 서버(PID 83830, 12/21 11:53 시작, api 1.5)를 끄고 runner·server·web을 빌드한 뒤 세션을 분리해 켰다. 새 PID 45765(부모 1), jar sha256 `b5fd6520b7da35a31b45adac2b8b8d081b5bee9e181fc8891274dab3105d3696`, `/api/system`은 api 1.8, version `dev`, isolation `docker`. 로그는 작업 폴더의 `server/evidence/2026-12-21-demo-main-8080.log`(커밋하지 않음).
  - Docker는 켜져 있었고 약한 격리 확인이나 Java 받기는 일어나지 않았다.
- 8080 화면 점검(headless Chrome, 콘솔 오류 없음):
  - 처음 열면 "처음 쓰는 방법" 안내가 나오고, 닫으면 내 저장소 기준의 첫 화면이며 예제는 "예제로 써 보기" 버튼으로 따로 있다.
  - 도움말의 오류별 안내가 열린다(`START_DOCKER_OFF`를 펼쳐 확인). "연결" 화면이 열린다(AI 연결, GitHub 로그인, 무료 모델 받기는 누르지 않음).
  - 예제의 "시험할 상황"이 `/api/examples`에서 채워졌다(프로젝트마다 2개).
  - 공지 예제 기본 실행 `R20261221-142005-4038`: MERGE_ONLY 8건. 예약 예제 기본 실행 `R20261221-142120-c18a`: MERGE_ONLY 3건.
- 걸리는 점: 위 경합은 CI만의 문제가 아니라, 설치본을 처음 켠 직후 몇 초 동안 예제가 목록에 없을 수 있다는 뜻이다. 작업 폴더에는 예전에 만든 `web/public/fixtures`가 남아 있어, "사본 없이도 된다"는 것은 화면이 `/api/examples`를 부른 것으로만 확인했다.
- 확인하지 못한 것: 자동 준비 버튼 위 안내 두 줄의 실제 화면(AI 연결이 있어야 보임), 실제 유료 AI로 한 자동 준비, 설치 묶음의 크기 변화, 좁은 화면.
- README: PR 37이 README, QUICKSTART, INSTALL, API.md를 고쳤다. 더 고칠 곳은 찾지 못했다.
- 디스크: 여유 6.9GB.
- 하지 않은 것: PR 35 병합, 태그, 릴리스(v0.10.0), 공개 전환.
- 다음 한 가지: 설치본의 예제 확인 경합을 고친 뒤(확인에 재시도를 넣거나 예제 풀기를 포트가 열리기 전에 끝냄) PR 35의 검사를 다시 보고 병합한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (통합 30차 덧붙임, PR 35 병합, PR 39 검토) / Claude Code(Fable 5.2, 김수빈의 답 "진행해"(23:16 KST), 조율 담당 전달) / 기준: main `8cd0d18`

- 변경 파일: `STATUS.md`, `records/AI_LOG.md` (이 기록뿐).
- PR 35 (head `89dbb5f`) → main `3cc38aa` (23:34 KST, merge commit). 통합 30차에서 보류로 적은 것을 고친다. 실패했던 bundle 작업(실행 50820603715)이 같은 커밋에서 다시 돌아 통과했고, 윈도우를 포함한 검사 10개가 통과한 것을 확인한 뒤 병합했다. 근거는 김수빈의 "진행해"(PR 37·35 병합과 8080 교체를 묻는 글에 대한 답).
- 실패의 원인으로 본 경합(서버가 뜬 직후 프로젝트 목록을 묻는 확인과 그 뒤의 예제 풀기)은 PR 35와 무관하게 main에 남아 있다. bundle 작업은 다시 실패할 수 있다.
- PR 39 (head `e74e238`, 예제 풀기를 포트를 열기 전에 끝냄)는 검토만 했다. `Examples`를 ApplicationRunner에서 SmartInitializingSingleton으로 바꾸고 예외를 잡아 서버 시작을 막지 않는다. 포트를 열기 전에 등록됐는지 보는 테스트가 있다. runner·backend 변경 없음. 검사 8개 통과. 병합하지 않았다: 김수빈의 답 뒤에 생긴 PR이고 서버 코드를 바꾼다. 지금은 기록 파일에서 main과 충돌한다.
- 걸리는 점 (PR 39): git이 응답하지 않으면 git 호출마다 60초까지 기다리므로 서버 시작이 그만큼 늦어질 수 있다.
- 8080: PID 45765, main `5e351f3` 판 그대로다. PR 35는 제품 코드를 바꾸지 않아 다시 켜지 않았다.
- 디스크: 여유 5.8GB.
- 하지 않은 것: PR 39 병합, 태그, 릴리스(v0.10.0), 공개 전환.
- 다음 한 가지: PR 39 병합 여부를 김수빈에게 묻고, 승인되면 main을 합친 head의 검사를 보고 병합한다.

### 2026-12-21 (설치본 예제 풀기를 포트 열기 전으로, AUDIT-02) / Claude Code(Fable 5.2, 조율 담당 전달) / 기준: main `5e351f3`

- 문제 — 설치본을 켠 직후 `/api/projects`가 빈 목록을 돌려줄 수 있었다. 예제 풀기(`Examples`)가 서버가 요청을 받기 시작한 뒤에 돌았기 때문이다(AUDIT-01에서 `ApplicationRunner`로 만든 탓). 통합 쪽이 release 워크플로의 bundle 검사에서 찾았다(실행 50820603715, `/api/system`이 뜨자마자 `/api/projects`를 물어 `[]`). 사용자도 처음 연 화면에서 빈 목록을 볼 수 있었다.
- 한 것 — `Examples`를 `SmartInitializingSingleton`으로 바꿔 웹 서버가 포트를 열기 전에 예제 풀기를 끝낸다. 여기서 예외가 나도 서버는 켜지도록 잡는다. 켜지는 시간은 예제를 처음 푸는 한 번만 그만큼(git clone 두 번) 늘어난다.
- 테스트(맥, `server`에서 `./gradlew --no-daemon test --tests ...`) — 새 `ExamplesStartupTest` 1건(가장 먼저 시작하는 생명주기 빈이 볼 때 이미 예제가 등록되어 있고, 첫 `/api/projects`에 예제가 나온다), `ExamplesTest` 5건, `WebAndSystemTest` 3건 통과. 새 테스트는 고치기 전 코드에서 실패하는 것을 확인했다(expected true but was false).
- 확인하지 못한 것 — 설치 묶음으로 직접 켜서 본 것은 아니다. GitHub Actions의 bundle 검사가 본다.
- 평가 스냅샷 영향 — 없음(server만 바뀜).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 덧붙임(검토 뒤) — 포트를 열기 전에 도는 만큼 git이 응답하지 않으면 서버 시작이 늦어진다(호출마다 60초, 통합 쪽 지적). 예제 전체에 30초 한도를 두고, 넘으면 남은 예제는 다음에 켤 때 다시 하게 했다. git 출력을 파이프로 읽던 것은 멈춘 git에서 시간 제한이 듣지 않아 파일로 받게 고쳤다. `ExamplesTest`에 멈춘 git 테스트 1건을 더했다(맥에서 통과, 윈도우에서는 건너뜀). release 워크플로의 bundle 검사가 `server/**` 변경에도 돌게 했다.

### 2026-12-21 (통합 31차, PR 39 병합: 설치본의 예제 풀기를 포트를 열기 전에 끝냄) / Claude Code(Fable 5.2, 김수빈 결정 카드 "병합", 조율 담당 전달) / 기준: main `2dd34b0`

- 변경 파일: `STATUS.md`, `records/AI_LOG.md` (이 기록뿐).
- 근거: 결정 카드 "병합할까요: 설치본 예제가 처음부터 보이게 하는 PR 39?"에서 김수빈이 "병합"을 골랐다(23:39 KST, 본인 답으로 도착). 카드의 조건은 "main에 맞춘 뒤 검사를 확인하고 합친다"였다.
- 병합: PR 39 (head `8d5475c`) → main `90a342c` (merge commit).
- 검토한 head `e74e238` 이후 달라진 것: main 합치기, 그리고 두 가지 추가 변경. (1) 예제 풀기 전체에 30초 한도를 두고, git 출력을 파일로 받아 멈춘 git에도 한도가 듣게 했다. 한도를 넘으면 남은 예제는 다음에 켤 때 다시 한다(테스트 있음). 통합 30차 덧붙임에서 적은 "git 호출마다 60초"가 이것으로 풀린다. (2) `release.yml`이 `server/**` 변경에도 묶음 검사를 돌린다.
- 검사: 병합 직전 10개 통과. 이번에는 bundle 작업이 이 PR에서 돌았고 통과했다(설치본을 켠 직후 예제 두 개가 목록에 있음). 경합은 재현 조건이 타이밍이라 한 번의 통과로 사라졌다고 단정할 수는 없고, 포트를 열기 전에 등록되는지를 보는 `ExamplesStartupTest`가 순서를 고정한다.
- 걸리는 점: 테스트가 가짜 git을 쓰려고 `Examples.GIT`를 바꿀 수 있는 정적 필드로 두었다. 제품 동작에는 영향이 없다.
- 8080: PID 45765, main `5e351f3` 판 그대로다. 이 변경은 설치본의 시작 순서뿐이라 소스 폴더에서 켠 8080에는 영향이 없어 다시 켜지 않았다.
- 확인하지 못한 것: 설치본을 맥에 직접 설치해 켜 보는 것, 병합 뒤 main 검사(기록 시점에 끝나지 않음).
- README: 고칠 곳 없음.
- 디스크: 여유 5.8GB.
- 하지 않은 것: 태그, 릴리스(v0.10.0), 공개 전환.
- 다음 한 가지: v0.10.0을 내기 전에 설치 묶음을 새 폴더에 설치해 예제가 처음부터 보이는지 한 번 확인한다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-21 (판 번호 0.10.0, AUDIT-03) / Claude Code(Fable 5.2, 김수빈의 답 "ㄱㄱ"(v0.10.0 비공개 릴리스), 조율 담당 전달) / 기준: main `944c2f5`

- 한 것 — `VERSION`을 0.9.0에서 0.10.0으로 올렸다. release 워크플로는 태그와 이 파일이 같아야 통과한다.
- 맥 새 설치 확인(12-21 23:55~23:58 KST) — 이 PR의 release 워크플로가 만든 묶음 `mergeguard-0.10.0-dev.46.tar.gz`(실행 50826794831)를 맥의 새 임시 폴더에 설치해 켰다. 명령: `MERGEGUARD_PREFIX`, `MERGEGUARD_BIN`, `MERGEGUARD_HOME`을 임시 폴더로 두고 `bash packaging/install.sh --from mergeguard-0.10.0-dev.46.tar.gz`, `mergeguard start --server.port=8093 --no-open`. 결과: `/api/system`이 처음 응답한 직후의 `/api/projects`에 notice-lab과 booking-lab이 예제로 나왔고(둘 다 available, 골라 둘 쌍은 department·keyword와 extend·book), `/api/examples`는 예시 넷, 첫 화면 200, 다른 Host 이름(`Host: evil.example`)의 요청은 403, `mergeguard version`은 0.10.0-dev.46. 화면에서 공지 알림 예제의 "두 구독이 겹치는 학생 8명"을 골라 "점검 시작"을 눌렀고 Docker 격리로 75.5초 뒤 "지금 합치면 안 됩니다, 합치면 학생 8명이 같은 알림을 2번 받습니다"(위반 8, 실행 R20261221-145626-c0eb)가 나왔다. 확인 뒤 서버를 끄고 임시 폴더를 지웠다. 8080은 건드리지 않았다.
- 확인하지 못한 것 — 위 묶음은 태그로 만든 0.10.0 묶음이 아니라 이 PR의 개발용 묶음이다(내용은 같고 판 이름만 다르다). 윈도우 검사는 이 PR에서 돌지 않았다(windows.yml은 `VERSION` 변경에 반응하지 않고, 돌 때도 스스로 만든 0.0.0-win 묶음을 쓴다).
- 정한 것 — 플러그인(`plugin.json`)과 `web/package.json`의 판 번호는 이번에 제품 판과 따로 둔다(통합 쪽 전달).
- 남은 것 — 병합 뒤 main의 자동 검사, 윈도우 새 설치 확인(windows 워크플로 수동 실행), 그 다음 `v0.10.0` 태그와 릴리스에서 받아 설치하는 확인. Homebrew 초안(`packaging/homebrew/mergeguard.rb`)의 주소와 sha256은 릴리스가 나온 뒤 `update-formula.sh`로 맞춘다.
- 평가 스냅샷 영향 — 없음.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-22 (통합 32차, PR 42 검토 뒤 병합: 판 번호 0.10.0) / Claude Code(Fable 5.2, 김수빈의 결정 카드 답 "병합"(12-22 00:07 KST), 조율 담당 전달) / 기준: main `944c2f5`

- 변경 파일: `STATUS.md`, `records/AI_LOG.md` (이 기록뿐). 작업 위치는 맥의 별도 클론 `~/Development/MergeGuard-integ`. 맥에서 빌드와 테스트는 돌리지 않았다.
- 근거: 결정 카드 "병합할까요: 판 번호를 0.10.0으로 올리는 PR 42?"에서 김수빈이 "병합"을 골랐다(본인 답으로 도착). 카드 옆 설명은 "판 번호만 0.10.0으로 올라가요. 발행은 아직 아니에요". 그 전에는 김수빈의 "ㄱㄱ"(12-21 16:19 KST)만 있었는데, 어떤 질문의 답인지 통합 쪽에서 직접 확인할 수 없고 이미 PR 31(MIT) 병합 근거로 쓰인 답이라 병합하지 않고 물었다.
- 병합: PR 42 (head `2a2d4b0`) → main `45f8851` (merge commit, 12-22 00:07 KST).
- 검토한 것
  - main 대비 바뀐 것은 `VERSION` 한 줄(0.9.0 → 0.10.0)과 기록(`STATUS.md`, `records/AI_LOG.md`의 AUDIT-03)뿐이다. 코드 변경 없음.
  - 판 번호가 남은 곳: `packaging/homebrew/mergeguard.rb`의 주소(v0.9.0, 릴리스 뒤 sha256과 함께 맞춘다). `install.sh`·`install.ps1`·`update-formula.sh`의 사용 예시와 `release.yml`의 시험 값, 과거 기록의 0.9.0은 그대로 둔다. README와 `packaging/INSTALL.md`는 판 번호를 직접 적지 않아 고칠 곳이 없다.
  - 이 병합으로 태그나 Release는 생기지 않는다. `release.yml`의 `publish`는 v 태그 push에서만 돈다. 병합 뒤에도 태그와 Release는 v0.9.0뿐인 것을 확인했다.
  - 검사: 병합 직전 7개 통과, `publish` 1개 건너뜀(태그가 아니라서 정상). bundle은 0.10.0-dev 묶음으로 통과. 병합 뒤 main 검사 6개 통과(실행 50830048187), main 직접 푸시 감시 통과.
- 첫 검토(head `2453527`)에서 낸 지적과 반영: (1) 맥 새 설치 확인이 기록에 없고 "남은 것"으로 적혀 있었다 → AUDIT-03에 묶음, 명령, 결과가 적혔다. (2) PR 본문의 "윈도우 검사가 0.10.0 묶음으로 돈다"는 사실과 달랐다(`windows.yml`은 `VERSION` 변경에 반응하지 않는다) → 고쳐졌다.
- 정정: AUDIT-03의 "정한 것 — 플러그인(`plugin.json`)과 `web/package.json`의 판 번호는 이번에 제품 판과 따로 둔다(통합 쪽 전달)"에서 "통합 쪽 전달"이라는 표현은 사실과 다르다. 통합 쪽이 전한 것은 "두 파일은 0.1.0으로 제품 판과 따로 가고 있고, 같이 올릴지는 정해진 적이 없다"였다. 조율 담당 전달에 따르면 따로 두기로 한 것은 조율 담당(Claude)이 정했다. 김수빈의 결정은 아니다. 검토 대기(김수빈).
- 확인하지 못한 것: 맥 새 설치 확인은 AUDIT-03의 기록으로만 보았고 통합 쪽이 다시 설치해 보지 않았다. 그 확인의 묶음은 태그로 만든 0.10.0이 아니라 개발용 묶음(0.10.0-dev.46)이다. 윈도우는 이 PR에서 검사가 돌지 않았다.
- README: 고칠 곳 없음.
- 8080: 건드리지 않았다(PID 45765).
- 하지 않은 것: 태그, Release(v0.10.0), 공개 전환.
- 다음 한 가지: main `45f8851`에서 windows 워크플로를 수동으로 돌려 윈도우 새 설치를 확인한다(v0.10.0 태그 전).
- 채택·수정·기각·검토 대기 — 병합은 채택(김수빈의 카드 답). 검토는 검토 대기(김수빈)

### 2026-12-22 (v0.10.0 릴리스, AUDIT-04) / Claude Code(Fable 5.2, 김수빈의 답 "ㄱㄱ"와 "릴리즈도 올린다매") / 기준: main `45f8851`

- 한 것 — `v0.10.0` 태그를 main `45f8851`에 붙여 릴리스했다(태그 00:22, 게시 00:28 KST). 저장소가 비공개라 릴리스도 비공개다. 올라간 파일은 `mergeguard-0.10.0.tar.gz`(82,645,209바이트), `.sha256`, `install.sh`, `install.ps1`. 릴리스 노트는 손으로 다시 썼다. Homebrew 초안(`packaging/homebrew/mergeguard.rb`)의 주소와 sha256을 이 판으로 맞췄다(`update-formula.sh 0.10.0 83b1f11d…`). 그 전에는 sha256 자리가 0으로 채워져 있었다.
- 태그 전에 확인한 것 — main `45f8851`의 ci(실행 50830048187) 통과. 같은 커밋에서 windows 워크플로를 수동으로 돌려 통과(실행 50831141755, 설치부터 점검까지). 맥 새 설치는 AUDIT-03에 적은 대로다.
- 태그 뒤에 확인한 것 — release 워크플로(실행 50833097621)의 bundle과 publish 통과. 릴리스에 올라간 묶음을 `gh release download`로 받아 맥의 새 임시 폴더에 `install.sh --from`으로 설치하고 8093으로 켰다. `mergeguard version`과 `/api/system`이 0.10.0, 켜자마자 `/api/projects`에 예제 둘(available). 확인 뒤 끄고 지웠다.
- 확인하지 못한 것 — 릴리스 묶음으로는 점검을 끝까지 돌리지 않았다(같은 커밋의 개발용 묶음으로 돌린 것이 AUDIT-03). 실제 윈도우 PC와 윈도우의 Docker 격리. Homebrew 포뮬러는 tap에 올리지 않았고 `brew install`로 시험하지 않았다(저장소가 비공개라 받을 수 없다).
- 정한 것 — PR, 커밋, 릴리스 노트는 김수빈이 직접 쓴 말투로 쓰고, 커밋의 Co-Authored-By 줄은 넣지 않는다(김수빈, 2026-12-22 00:13, 00:15 KST). AI를 쓴 사실은 지금처럼 records/AI_LOG.md에 남긴다.
- 평가 스냅샷 영향 — 없음.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-22 (GitHub 로그인 상태가 잠깐 어긋나던 것, AUDIT-05) / Claude Code(Fable 5.2) / 기준: main `d57e3c2`

- 문제 — GitHub 로그인이 끝나는 순간 `/api/github`가 잠깐 "연결됨"과 "코드 입력을 기다리는 중"(pending)을 같이 돌려줄 수 있었다. 토큰 파일을 쓴 뒤에 pending을 지웠고, 상태를 읽는 쪽은 그 사이에 끼어들 수 있었다. `ConnectTest`의 GitHub 로그인 테스트가 이 때문에 가끔 실패했다. 화면에서는 로그인 직후 코드 입력 안내가 한 번 더 깜박일 수 있었다.
- 한 것 — 토큰 파일 쓰기와 pending 지우기를 한 잠금 안에서 하고, 상태를 읽을 때도 같은 잠금으로 둘을 함께 읽는다(`GitHubLogin`). 계정 이름을 묻는 네트워크 호출은 잠금 밖에서 한다. 고치면서 하나 더 찾았다: 허락을 기다리는 사이에 로그아웃하거나 새로 시작해도, 그때 도착한 토큰을 그대로 저장하고 있었다. 이제는 저장하지 않는다.
- 테스트(맥, `server`에서 `./gradlew --no-daemon cleanTest test --tests 'mergeguard.server.ConnectTest'`) — 10번 돌려 GitHub 로그인 테스트는 모두 통과. 원래의 흔들림은 맥에서 재현하지 못했으므로, 통과 횟수는 증명이 아니고 근거는 잠금 구조다. 새 테스트 1건(기다리는 사이에 로그아웃하면 토큰을 저장하지 않는다)은 고치기 전 코드에서 실패한다(`{"connected":true,"login":"octo"}`).
- 따로 본 것 — 10번 중 1번, 다른 테스트 `이_PC의_모델을_받다_실패하면_이유를_보여_주고_연결하지_않는다`가 실패했다. 실패 내용을 남기지 못했고 다시 나오지 않았다. 원인은 모른다.
- 평가 스냅샷 영향 — 없음(server만 바뀜).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-22 (윈도우에서 Git을 방금 설치한 창, AUDIT-06) / Claude Code(Fable 5.2) / 기준: main `d57e3c2`

- 문제 — 김수빈이 윈도우 10 PC(명령 프롬프트, OneDrive 바탕 화면의 한글 경로 폴더)에서 v0.10.0을 직접 설치했다. 설치와 Java 받기는 됐다. Git이 없다고 해서 `winget install Git.Git`으로 깔고 같은 창에서 설치 스크립트를 다시 돌렸는데도 "Git이 필요합니다"가 그대로 나왔다. winget이 고친 PATH는 새 창부터 적용되는데, 스크립트는 이 창의 PATH만 봤고 창을 새로 열라는 말도 없었다. 실제 윈도우 PC에서 해 본 첫 기록이다.
- 한 것 — `install.ps1`과 `mergeguard.ps1`이 Git을 이 창의 PATH, 새 터미널이 쓰게 될 PATH(레지스트리 값), Git for Windows가 적어 두는 설치 위치, 기본 설치 폴더 순으로 찾는다. `mergeguard`는 찾은 폴더를 그 실행의 PATH에 넣고, 어디에서도 못 찾으면 켜지 않고 이유와 할 일을 말한다(종료 코드 1). 설치 스크립트는 Git이 없으면 "설치는 했지만 Git이 없으면 켜지지 않는다"고 알린다. 설치한 창은 `mergeguard` 명령도 아직 모르므로 그 창에서 바로 켜는 전체 경로를 마지막에 보여 준다.
- 하다가 찾은 것 — PowerShell 7 창에서 `powershell`(5.1)로 설치 스크립트를 부르면 모듈 경로가 7의 것으로 넘어와 `Get-FileHash`를 못 찾고 설치가 멈춘다(이 PR의 첫 CI 실행에서 드러남). `install.ps1`은 5.1에서 모듈 경로를 5.1의 기본값으로 되돌리고, `mergeguard.cmd`는 모듈 경로를 비우고 부른다.
- 확인(GitHub Actions의 windows-latest, 실행 50837449553) — 새 단계 "Git이 이 창의 PATH에 없어도 찾는다" 통과: PATH에서 git을 뺀 PowerShell 7 창에서 설치 스크립트가 Git을 찾았다고 알리고, 그 창에서 켠 서버가 공지 예제의 브랜치 7개를 읽었다. 찾기를 막았을 때는 설치가 Git이 없다고 알리고 `mergeguard start`가 종료 코드 1로 멈췄다. 나머지 단계도 통과.
- 확인하지 못한 것 — 맥에는 PowerShell이 없어 직접 돌려 보지 못했다. 실제 윈도우 PC에서 고친 판으로 다시 해 보지 않았다. 맥과 리눅스의 `mergeguard`에는 Git이 없을 때의 확인을 넣지 않았다. 이 수정은 v0.10.0에 들어 있지 않다(다음 판에 들어간다).
- 평가 스냅샷 영향 — 없음.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)

### 2026-12-22 (통합 33차, v0.10.0 릴리스 확인과 PR 44·47·45 검토 뒤 병합, GitHub Actions 사용량 한도) / Claude Code(김수빈의 결정 카드 답 "병합"(12-22 00:36 KST)과 밤사이 지시(12-22 00:43 KST), 조율 담당 전달) / 기준: main `5b9b6e1`

- 변경 파일: `STATUS.md`, `records/AI_LOG.md` (이 기록과 아래 "바로잡은 것"의 두 줄뿐). 작업 위치는 맥의 임시 폴더에 새로 받은 얕은 클론이다. 맥에서 빌드와 테스트는 돌리지 않았다.
- 근거
  - PR 44: 결정 카드 "병합할까요: v0.10.0 릴리스 뒷정리 PR 44?"에서 김수빈이 "병합"을 골랐다(12-22 00:36 KST, 본인 답으로 도착).
  - PR 47, PR 45: 김수빈이 자러 가며 남긴 말(12-22 00:43 KST, 본인 글로 도착) "웬만한 모든 일들은 허락 안 받고 진행해도 되고 진짜 이건 허락 받아야 할거 같으면 따로 빼두고 아침 9시쯤에 물어봐". 이 두 PR은 김수빈이 자는 동안 카드 없이 검토만 하고 병합했다. 공개 전환, 새 태그와 Release, 삭제, 유료 결정, 안전 관문을 약하게 하는 변경은 이 범위에 넣지 않고 아침에 묻기로 했다(조율 담당 전달).
- v0.10.0 릴리스 사실 확인(`gh api`, 읽기만)
  - 저장소는 비공개 그대로다. 태그 `v0.10.0`은 주석 태그이고 `45f8851`(PR 42 병합 커밋)을 가리킨다. 태그를 붙일 때 main 끝은 `586b4e4`였고, 그 사이 3개 커밋은 `STATUS.md`와 `records/AI_LOG.md`만 바꿨다.
  - Release는 초안도 사전 릴리스도 아니다. 태그 00:22, 게시 00:28 KST. 자산은 `mergeguard-0.10.0.tar.gz`(82,645,209바이트), `.sha256`, `install.sh`, `install.ps1` 네 개다.
  - 묶음을 디스크에 쓰지 않고 내려받아 sha256을 직접 계산했다. `83b1f11dc7c8c35b08520c0fcf83bb295796f513ebab0ee326bbf5748f32fefb`. GitHub가 적어 둔 값, `.sha256` 파일의 값, Homebrew 초안의 값과 같다.
  - `45f8851`에서 ci(50830048187), windows 수동 실행(50831141755), release의 bundle과 publish(50833097621)가 통과했다.
- 병합
  - PR 44 (head `ee66746`) → main `d57e3c2` (merge commit, 00:43 KST). 병합 뒤 main ci 통과(50837333422).
  - PR 47 (head `b7c987d`) → main `d135a0f` (merge commit, 00:57 KST). 병합 뒤 main ci 통과.
  - PR 45 (head `e446d5e`) → main `5b9b6e1` (merge commit, 01:05 KST). 병합 뒤 main ci는 돌지 못했다(아래 "GitHub Actions 사용량 한도"). 병합 커밋의 내용(tree)은 검사를 통과한 head `e446d5e`와 같다.
- 검토한 것, PR 44: 바뀐 것은 `packaging/homebrew/mergeguard.rb`의 주소와 sha256, 기록뿐이다. 처음 본 head `df0a6b3`에서 릴리스 시각이 "00:20 KST"로 적혀 실제와 달랐고, 병합을 누르는 사이 head가 `ee66746`으로 바뀌어 첫 병합 시도는 거절됐다. 더해진 커밋은 그 시각을 실제 값으로 고친 `STATUS.md` 2줄뿐이었다. 새 head에서 검사 10개가 통과하고(`publish`는 건너뜀) 병합했다. README와 `packaging/INSTALL.md`는 고칠 곳이 없었다.
- 검토한 것, PR 47
  - 흔들림은 테스트가 아니라 제품의 상태 전이 문제였다. 토큰 파일을 쓴 뒤 pending을 지웠고 읽는 쪽은 잠금이 없었다. 고친 코드는 쓰기와 지우기, 읽기를 한 잠금(`state`)으로 묶었고, 잠금 순서는 `this` 다음 `state`로 한결같다. `view()`는 `state`만 잡는다.
  - 원래 테스트의 단언은 그대로다. 재시도나 기다림으로 덮지 않았다. 새 테스트는 가짜 서버의 `/user` 답을 붙잡아 순서를 만든다. 끝의 300ms 기다림은 "저장되지 않았다"를 보는 것이라, 느린 환경에서는 실패가 아니라 헛통과 쪽으로 기운다.
  - 기다리는 사이에 로그아웃하면 뒤늦게 온 토큰을 저장하지 않는다. 토큰 파일 쓰기는 전과 같은 `Secrets.write`이고, 토큰을 응답이나 로그에 새로 싣는 곳은 없다. Host·Origin 검사와 판정 코드는 바뀌지 않았다.
- 검토한 것, PR 45
  - Git을 찾는 곳은 이 창의 PATH, 레지스트리에 저장된 PATH(사용자, 시스템), Git for Windows가 적어 두는 설치 위치, 기본 설치 폴더다. 절대 경로이고 그 안에 `git.exe`가 실제로 있을 때만 쓴다. PATH를 영구히 바꾸지 않고 그 실행의 PATH 앞에만 넣는다. 레지스트리는 읽기만 한다. 관리자 권한과 ExecutionPolicy 요구는 늘지 않았다.
  - 새 터미널의 PATH는 시스템 다음 사용자 순서인데 이 코드는 사용자 것을 먼저 본다. 같은 사용자 권한 안의 차이라 막지 않았다.
  - `MERGEGUARD_TEST_NO_GIT_SEARCH`는 검사용 환경 변수다. 켜면 Git을 못 찾은 것으로 보고 실행을 멈추는 쪽으로만 작용한다.
  - PowerShell 7 문제는 5.1에 7의 모듈 경로가 넘어오는 것이 원인이고, `install.ps1`은 5.1에서 모듈 경로를 기본값으로 되돌리고 `mergeguard.cmd`는 비우고 부른다. 그 프로세스에만 적용된다.
  - 맥·리눅스 스크립트, runner, backend, 판정 코드는 바뀌지 않았다. README와 `packaging/INSTALL.md`에 반영돼 있다.
  - windows 워크플로의 새 단계 "Git이 이 창의 PATH에 없어도 찾는다"가 head `b5cd4e7`(50837449553)와 `e446d5e`(50840177861)에서 통과했다. 그 사이 head `8f37c91`의 windows 실행은 새 푸시로 취소됐다.
  - PR 47이 먼저 병합되면서 기록 두 파일이 충돌했고, 담당 쪽이 main을 합쳐 맞췄다(`e446d5e`). 코드와 문서의 변경은 그 전 head와 같았다.
- 바로잡은 것: `e446d5e`의 충돌 해결에서 AUDIT-05의 마지막 줄이 두 파일에서 한 줄씩 빠졌다(`STATUS.md`의 "채택·수정·기각·검토 대기", `records/AI_LOG.md`의 "검토 담당자 및 검토 일자"). PR 47에 있던 그대로 이 PR에서 되살렸다.
- ConnectTest 흔들림: PR 44의 head `df0a6b3`에서 ci(50834676524) 첫 시도의 server 테스트 1건이 실패했다(`ConnectTest` GitHub 로그인 테스트 552행, `connected`가 true인데 `pending`이 남음). 실패한 작업만 한 번 다시 돌려 통과했다. PR 47이 이 원인을 고쳤다.
- GitHub Actions 사용량 한도(01:03 KST쯤부터)
  - 작업이 시작되지 못하고 몇 초 만에 실패한다. 사유 문구: "The job was not started because recent account payments have failed or your spending limit needs to be increased." 윈도우 작업이 먼저(PR 49의 windows 실행 50840302166), 이어 리눅스 작업도 같은 사유로 실패했다(main `5b9b6e1`의 ci 50841665404).
  - 조직 사용량(읽기만): 12월에 리눅스 1,631분, 윈도우 197분, 맥 2분. 조직은 free 요금제다. 청구 금액은 0이다. 무료 사용 시간을 다 쓴 것으로 보이지만, 한도 숫자 자체는 읽지 못했다(권한 없음).
  - 한도를 올리거나 결제 설정을 바꾸지 않았다. 실패한 작업을 다시 돌리지 않았다.
- 확인하지 못한 것
  - main `5b9b6e1`의 ci 결과(사용량 한도로 돌지 못함). 이 기록 PR의 검사도 같은 이유로 돌지 못할 수 있다.
  - PR 47의 "새 테스트는 고치기 전 코드에서 실패한다"는 코드를 읽어 맞다고 보았을 뿐, 직접 돌려 보지 않았다.
  - PR 45: 실제 윈도우 PC에서 고친 판을 써 본 사람은 아직 없다. 기록에 적힌 "김수빈이 윈도우 10 PC에서 직접 설치했다"와 붙여 준 터미널 출력은 통합 쪽에 도착하지 않아 직접 확인하지 못했다.
  - PR 44의 기록에 인용된 김수빈의 말("pr 올릴 때 너무 제 3자가…", "빼자")과 시각(00:13, 00:15 KST)도 통합 쪽에 도착한 것이 아니다.
- 아침에 물을 것: GitHub Actions 사용량 한도를 어떻게 할지(유료 결정). 그때까지 검사 없이 합쳐지는 변경이 생긴다.
- README: 통합 쪽에서 고칠 곳 없음(PR 45가 README와 INSTALL을 함께 고쳤다).
- 8080: 건드리지 않았다(PID 45765).
- 하지 않은 것: 새 태그, 새 Release, 공개 전환, 결제 설정 변경. PR 49(맥·리눅스의 Git 안내)는 diff를 읽었고 걸리는 점이 없었지만 초안이라 병합하지 않았다. PR 46, PR 48은 검토하지 않았다.
- 다음 한 가지: PR 49의 초안이 풀리면 검토를 마치고 병합한다(윈도우와 무관한 변경, 리눅스 검사는 한도 전 head `ab22faa`에서 통과).
- 채택·수정·기각·검토 대기 — PR 44 병합은 채택(김수빈의 카드 답). PR 47·45 병합은 김수빈의 밤사이 지시에 따른 것이고 검토 대기(김수빈)

### 2026-12-22 (맥과 리눅스의 Git 확인, Docker 없는 예제 점검, Actions 시간, AUDIT-07) / Claude Code(Fable 5.2) / 기준: main `5b9b6e1`

- 한 것 — 맥과 리눅스의 `mergeguard`가 `start`와 나머지 명령 전에 Git이 있는지 본다. 없으면 켜지 않고 이유와 설치 방법을 말한다(종료 코드 1). 윈도우는 AUDIT-06에서 같은 동작을 넣었다. 맥의 `/usr/bin/git` 껍데기는 `xcode-select -p`로 개발 도구가 깔렸는지를 본다. release 워크플로의 bundle 검사에 git이 없는 PATH로 설치본을 부르는 단계를 더했다.
- 확인(맥) — 필요한 명령만 모은 폴더를 PATH로 주고 `mergeguard start`와 `doctor`를 불러 안내와 종료 코드 1을 봤다. `version`은 0으로 끝났다. GitHub Actions의 bundle 검사(리눅스)도 새 단계를 포함해 통과했다.
- 따로 확인한 것 — Docker 없이 쓰는 길(윈도우 PC에서 Docker가 없을 때와 같은 길)로 예제 두 개가 되는지 맥에서 봤다. 릴리스 v0.10.0 묶음을 새 임시 폴더에 설치해 `mergeguard start --server.port=8093 --no-open --mergeguard.isolation=process`로 켜고 API로 점검했다. 실습실 예약(extend, book, booking-overlap)과 공지 알림(department, keyword, notice-overlap) 모두 `done VIOLATION`(실행 R20261221-160522-49f2, R20261221-160611-1a1d). 확인 뒤 끄고 지웠다.
- 설치 묶음 크기 — v0.10.0 묶음 82MB 가운데 `lib/mergeguard-server.jar`가 88MB(압축 전)이고, 그 안의 `anthropic-java-core-3.24.0.jar` 하나가 56MB다. `AiClient`만 이 라이브러리를 쓴다. 줄이지는 않았다.
- GitHub Actions — 2026-12-22 00:58 KST쯤부터 윈도우 작업이 시작되지 못한다. GitHub가 남긴 사유는 결제 실패 또는 지출 한도다(실행 50840302166의 주석). 이 PR의 윈도우 검사가 그래서 실패로 나온다(단계가 하나도 돌지 않았다). 결제와 한도는 김수빈이 확인해야 한다. 그때까지 수동 실행을 멈추고 맥에서 확인한다.
- 확인하지 못한 것 — 개발 도구가 없는 맥(껍데기 git만 있는 상태). 이 PR의 윈도우 검사(위 사유).
- 평가 스냅샷 영향 — 없음.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
