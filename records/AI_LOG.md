# AI 활용 기록

제출 보고서의 근거가 되는 활동만 실제 날짜로 기록한다. 바로 아래가 양식이고, 그 뒤로 실제 기록이 날짜순으로 이어진다. 한 번의 중요한 제안마다 양식을 복사해 끝에 더한다. 그 뒤의 기록 가운데 일부는 `records/additions/`에 날짜별 파일로 따로 있다. 자동 생성된 기록은 팀원이 검토할 때까지 검토 대기로 둔다.

"검토 대기(김수빈)"와 "아직 없음"을 읽는 법(2026-12-30): 이 표시는 그 항목의 내용을 김수빈이 줄 단위로 검토했다는 기록이 없다는 뜻이다. 김수빈이 개발 중에 직접 실행하고, 화면과 문서를 보고 고치게 하고, 방향을 정하고, AI의 제안을 되돌린 일은 `records/additions/2026-12-30-team-lead-confirmations.md`에 날짜별로 따로 모았다. 그 문서가 뒷받침하고 이 기록에 아직 적혀 있지 않던 항목 다섯 곳만 2026-12-30에 고쳤고, 나머지 표시는 근거가 없어 그대로 둔다.

## [날짜] [작업 ID] [단계] [담당자]

- 해결하려던 문제와 기존 동작
- 도구 및 확인 가능한 모델·버전
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약(개인정보·인증값 제외)
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역(파일명과 변경 전후 차이)
- 채택·수정·기각·검토 대기 중 하나와 그 이유
- 사람이 실제로 확인한 요구사항 및 수정 내용
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점
- 증거 파일 또는 커밋 ID, 실행 ID
- 검토 담당자 및 검토 일자

## 2026-12-18 M1-NOTICE-01 M1 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 코드가 없었다. 알림 사례의 중복·누락·비대상 수신을 네 버전 관측값으로 판정하는 독립 모듈이 필요했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, Claude Opus 5.5 (claude-opus-5-5), claude.ai 프로젝트 스레드 "알림 판정 모듈 만들기". 실행 환경은 Claude 클라우드 컨테이너(OpenJDK 21.0.13, Git 2.43.0).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "그럼 이제 프로젝트 시작하자". 제공 자료: CLAUDE.md, START.md(첫 세션 목표 6개 사례), docs/01-plan.md, docs/02-contract.md, examples/notice-*.json, input.schema.json. 대화 전체는 위 프로젝트 스레드에 보관돼 있다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 변경 전: backend/ 없음. 변경 후: backend/ 신규. 빌드 설정(build.gradle.kts, settings.gradle.kts, Gradle Wrapper 9.9.4), src/main의 mergeguard.notice(Delivery, NoticeCase, NoticeCaseParser, NoticeChecker, NoticeCheckResult, NoticeJudge, NoticeJudgement, NoticeObservation, NoticeRules)와 mergeguard.verdict(Version, ObservationStatus, Outcome, Classification, Violation, Finding, Verdict, VerdictClassifier, ParseResult), src/test의 Fixtures와 테스트 클래스 4개(40건). 제안과 반영이 같다. 사람이 고친 부분은 아직 없다.
- 채택·수정·기각·검토 대기 — 검토 대기. 사람이 코드를 읽고 확인하기 전이다.
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — (1) 전달용 zip을 새 폴더에 풀자 `./gradlew`가 실행되지 않았다. `ls -l gradlew`로 실행 권한이 빠진 것을 확인했고, zip을 만들 때 권한 비트를 명시하도록 고친 뒤 새 폴더에서 다시 풀어 테스트 통과를 확인했다. 해결. (2) 판정 로직 자체는 첫 구현에서 40건이 모두 통과해 고친 이력이 없다. 대신 구현을 일부러 틀리게 바꿔 테스트가 잡는지 확인했다(초과 건수를 수신자 수로 세면 1건 실패, BASE 분류를 끄면 1건 실패).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — backend/에서 구현 전 `./gradlew test`: 40건 중 40건 실패(모두 UnsupportedOperationException: TODO). 구현 후 `./gradlew clean test`: 40건 통과, 실패 0. 확인하지 못한 내용: 실제 Git 네 버전 실행(관측값은 사람이 만든 테스트 데이터), 팀원 검토.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 로그: backend/evidence/2026-12-18-red.log, backend/evidence/2026-12-18-green.log. 화면 캡처는 없다. 필요한 화면과 재현 순서: 터미널에서 `cd backend && ./gradlew clean test --console=plain`을 실행해 "[3] 총건수 42건이 맞아도 S01 2회·S02 0회면…" 테스트의 PASSED 줄과 BUILD SUCCESSFUL이 보이는 화면. 배운 점: 총건수만 비교하면 중복 1건과 누락 1건이 상쇄돼 놓친다. 중복 수신자 수와 초과 건수는 다르다(3회 수신은 수신자 1명, 초과 2건).
- 증거 파일 또는 커밋 ID, 실행 ID — 위 로그 2개. Git 커밋 없음, 실행 ID 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 M1-BOOKING-01 M1 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 알림 판정만 있고 실습실 예약 판정이 없었다. 겹침 경계(맞닿음 허용), 요청 순서, 응답과 DB 불일치, 두 요청을 모두 무시하는 구현을 구분해야 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, Claude Fable 5.2 (claude-fable-5-2), 같은 프로젝트 스레드. 작성과 1차 실행은 Claude 클라우드 컨테이너, 재실행은 김수빈 맥(OpenJDK 21.0.8 Homebrew, Git 2.45.1, Docker 28.3.2).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "일단 맥에 다 연결해서 진행해", "다 보완해서 진행하자", "ㄱㄱ". 제공 자료: docs/02-contract.md 실습실 예약 절, examples/booking-*.json, input.schema.json. 대화는 같은 스레드에 보관.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 변경 전: mergeguard.booking 없음, ParseResult는 mergeguard.notice에 있었다. 변경 후: src/main의 mergeguard.booking 14개 파일(Interval, RequestType, Response, BookingIds, BookingRules, BookingRecord, BookingCase, BookingExpectation, BookingObservation, BookingCheckResult, BookingChecker, BookingCaseParser, BookingJudgement, BookingJudge), src/test의 BookingFixtures와 테스트 클래스 4개(40건). ParseResult를 mergeguard.verdict로 옮기고 notice 쪽 import 6곳을 바꿨다. 제안과 반영이 같다.
- 채택·수정·기각·검토 대기 — 검토 대기. 기대값 규칙(먼저 확정된 요청 우선)은 김수빈의 요구사항 검토가 필요하다.
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — (1) 맥에 연결된 격리 셸에서 폴더가 보이지 않았고 그 셸의 JDK는 11이었다. `ls`와 `java -version`으로 확인했다. 맥 본체에서 직접 실행하는 방식으로 바꿔 80건 통과를 확인했다. 해결. (2) ParseResult를 옮긴 뒤 맥 폴더에 이전 위치의 복사본이 남았다. 내용이 package 줄만 다른 것을 확인하고 backend/_moved-2026-12-18/로 옮겼다(삭제하지 않음, 빌드 제외). 해결. (3) 판정 로직은 첫 구현에서 통과해 고친 이력이 없다. 구현을 일부러 틀리게 바꾸는 확인을 했다(겹침 비교를 `<=`로 바꾸면 18건 실패, DB 상태 비교를 끄면 8건 실패).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 구현 전 `./gradlew test`: 80건 중 36건 실패(모두 예약 쪽 TODO, 알림 40건과 IntervalTest 4건은 통과). 구현 후 `./gradlew clean test`: 클라우드 80건 통과, 맥 80건 통과(BUILD SUCCESSFUL, 2분 35초). 확인하지 못한 내용: 실제 Spring Boot 예제에서 얻은 예약 관측값, 팀원 검토.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 로그: backend/evidence/2026-12-18-booking-red.log, backend/evidence/2026-12-18-booking-green.log, backend/evidence/2026-12-18-mac.log(맥 폴더에만 있음). 화면 캡처는 없다. 필요한 화면과 재현 순서: 맥 터미널에서 `cd backend && ./gradlew clean test --console=plain` 실행 후 BookingCheckerTest의 "[결함]…10:00 예약도 승인"과 "[경계]…10:10" 두 줄, 마지막 BUILD SUCCESSFUL이 보이는 화면. 배운 점: 겹침만 검사하면 두 요청을 모두 거절한 구현이 통과한다. 응답과 최종 DB 상태를 따로 봐야 한다.
- 증거 파일 또는 커밋 ID, 실행 ID — 위 로그 3개. Git 커밋 없음, 실행 ID 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 PLAN-01 M1·M2 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 일정표는 M2를 12.23에 시작한다. 가장 어려운 네 버전 실제 실행이 늦어지면 화면과 평가가 함께 밀린다.
- 도구 및 확인 가능한 모델·버전 — Claude(claude.ai 프로젝트 대화). 모델 버전은 프로젝트 대화 쪽에서 확인하지 못했다.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 수상 가능성을 묻는 질문의 원문은 프로젝트 대화에 있다(이 기록 작성 시점에 원문을 옮겨 오지 못함). 그 답에 대한 원문: "다 보완해서 진행하자".
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 제안: M2를 앞당기고, 밀리면 예약 도메인과 화면을 줄이되 실제 네 버전 실행과 20건 평가는 지킨다. AI 활용 기록을 첫날부터 남긴다. 시연에서 병합 성공 장면을 실제로 보여 준다. 반영: docs/01-plan.md에 "일정 조정과 우선순위" 절 추가(코드 변경 없음). OT 반영본을 적용하면서 M2 기한 표기를 12.31에서 12.28로 맞췄다.
- 채택·수정·기각·검토 대기 — 채택(김수빈, 2026-12-18). 세부 날짜와 줄일 범위는 팀 합의 전.
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 방향을 채택했다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 해당 없음(문서 결정).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 실행 없음.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 해당 화면 없음. 근거 문서: docs/01-plan.md, records/DECISIONS.md의 같은 날짜 항목.
- 증거 파일 또는 커밋 ID, 실행 ID — docs/01-plan.md
- 검토 담당자 및 검토 일자 — 김수빈 2026-12-18(방향).

## 2026-12-18 DOCS-OT-01 M1 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 폴더의 문서가 OT 이전 인수인계본이었다. 제출 일정, 기록 항목, 발표 자료 요건이 OT 안내와 달랐다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, Claude Fable 5.2 (claude-fable-5-2), 같은 프로젝트 스레드.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "이거 참고해, 오티 반영된 파일들이야". 제공 자료: MergeGuard_ClaudeCode_OT.zip(21개 파일), 단일 Markdown 사본, 수행계획서 OT 반영본(hwpx, PDF 미리보기).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 기존 폴더와 파일별로 비교했다. 그대로 교체: CLAUDE.md, README.md, START.md, docs/03-evaluation.md, docs/04-delivery.md, prompts/sessions.md. 신규: .gitignore(반영본 + `!backend/evidence/*.log` 한 줄). 병합: docs/01-plan.md, STATUS.md, 이 파일(새 양식의 항목 4개 추가에 맞춰 오늘 기록을 다시 씀). 반영본과 같아서 그대로 둔 것: docs/02-contract.md, examples/, prompts/generate.md, records/runs.csv, tools/check_pack.py, records/DECISIONS.md 양식. backend/ 코드는 건드리지 않았다.
- 채택·수정·기각·검토 대기 — 검토 대기. .gitignore 예외 한 줄은 AI가 더한 것이라 확인이 필요하다.
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 반영본 .gitignore의 `*.log` 규칙이 테스트 근거 로그(backend/evidence/*.log)까지 제외한다는 점을 파일을 읽어 확인했다. 예외 규칙을 더했다. Git 저장소가 아직 없어 `git check-ignore`로는 확인하지 못했다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 문서 변경만이라 테스트를 다시 실행하지 않았다. 수행계획서(hwpx, PDF) 내용과 문서의 대조는 하지 않았다.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 해당 화면 없음. 배운 점: 최종 마감이 OT 자료 안에서 1월 13일과 19일로 엇갈렸다. 같은 날 팀장이 1월 13일이 맞다고 확인해 docs/04-delivery.md와 STATUS.md에 반영했다. 수신처는 아직 미확인이다.
- 증거 파일 또는 커밋 ID, 실행 ID — STATUS.md 2026-12-18 (3차) 항목
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 M2-RUNNER-01 M2 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 판정 모듈의 관측값이 전부 사람이 만든 테스트 데이터였다. 실제 Git 브랜치를 병합하고 네 버전을 실행해 얻은 관측값이 없었고, 실험용 Spring Boot 저장소도 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, claude.ai 프로젝트 스레드 "네 버전 실행기 앞당겨 만들기". 세션 안내상 모델은 Claude Opus 5.5(claude-opus-5-5)로 시작해 Claude Fable 5.2(claude-fable-5-2)로 표시됐다.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "이거 대상 받을 정도 돼?"(공고문 첨부) → Claude의 위험 정리 → 김수빈: "다 보완해서 진행하자". 이후 "이거 참고해, 오티 반영된 파일들이야"(OT 반영 인수인계본). 제공 자료: CLAUDE.md, docs/02-contract.md 실행 규격, prompts/sessions.md의 M2 문장, backend/ 판정 모듈.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 전부 새 폴더이고 기존 파일은 바꾸지 않았다.
  - `lab/notice-lab-src/`, `lab/build-notice-lab.sh` — 실험용 Spring Boot 4.2.1 앱과 브랜치 7개를 만드는 스크립트. 변경 전: 없음.
  - `runner/` — 네 버전 실행기(GitWorkspace, Isolation, NoticeProbe, FourVersionRunner, Main, Report), 단위 테스트 5건, `verify-m2.sh`.
  - `lab/inputs/notice-small.json` — 숫자 하드코딩 여부를 보려고 추가한 6명짜리 입력.
  - 제안과 달라진 점: 처음 지시는 "임시 worktree"였으나 `git worktree add`가 원본 `.git`에 기록을 남겨서 임시 복제(`git clone --no-hardlinks`)로 바꿨다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: 첫 Docker 검증에서 같은 커밋인데 팀 테스트가 실행마다 A 1/2 또는 2/2, MERGED 2/3 또는 3/3으로 달랐다(`runner/evidence/2026-12-18-m2-docker-attempt1-flaky-team-test.log`). 원인: 실험 앱 `SubscriptionStore.departmentSubscribers`가 `Set.copyOf`를 돌려줘 순서가 JVM마다 달랐고, 테스트는 발송 순서를 비교했다(코드로 확인. 실패 로그 원본은 보관하지 못했다). 수정: ID 순 `TreeSet`으로 반환. 결과: 이후 9회 실행에서 빌드된 모든 버전의 팀 테스트가 전부 통과. 판정에 쓰는 발송 집합에는 영향이 없었다(수정 전후 모두 50건, 8명 중복).
  2. 증상: 실행기 단위 테스트 1건 실패(`git rm -rfq .` pathspec 오류). 원인: 테스트 준비 코드의 불필요한 명령(`switch --orphan`이 이미 작업 폴더를 비움). 수정: 해당 줄 삭제. 해결.
  3. 증상: 터미널 한글이 `??`로 출력, Gradle 테스트 보고서가 한글 메서드 이름에서 실패. 원인: 클라우드 환경에 로캘이 없음. 수정: 출력을 UTF-8로 고정, 명령은 `LC_ALL=C.UTF-8`로 실행. 맥에서는 미확인.
  4. 판정 모듈 쪽에서 `ParseResult`가 `mergeguard.verdict`로 옮겨져 import 한 줄을 맞췄다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용
  - `lab/build-notice-lab.sh` 두 번 실행 → 브랜치 7개의 커밋 ID가 서로 같음. `git merge feature/keyword` 출력 "Merge made by the 'ort' strategy."
  - `(cd runner && ./gradlew clean test installDist)` → 5건 통과.
  - `runner/verify-m2.sh ../MergeGuard-lab/notice-lab docker` → 아래 표. 4분 33초.
  - `mergeguard-run run ... --fixed fix/dedupe-recipients --isolation process` → Docker와 같은 결과(R20261218-060351-fb63).
  - 확인하지 못한 내용: 맥(Docker 28)에서의 재현, 예약 도메인 연결, 가상 시각과 내장 DB, `POST /api/runs` 서버, 병렬 실행.

  | 경우 | 실행 ID | 실제 결과 |
  |---|---|---|
  | 겹치는 구독 | R20261218-055910-e7a8 | 자동 병합 성공. BASE 0건, A 30건, B 20건, MERGED 50건(수신자 42명, 8명 2회). MERGE_ONLY 8건(S23~S30). 팀 테스트 3/3 통과 |
  | 같은 조건 재실행 | R20261218-055950-dfca | 버전·관측·판정 해시 모두 원래 실행과 같음 |
  | 수정본 재검증 | R20261218-060029-430c | FIXED 42건, 42명 1회씩. 8건 모두 "FIXED에서 해결" |
  | 겹치지 않는 구독 | R20261218-060119-9fbc | MERGED 50건, 50명. PASS |
  | 작은 입력 | R20261218-060155-fff3 | MERGED 5건, 4명, S103 2회. MERGE_ONLY 1건 |
  | 같은 줄 수정 | R20261218-060234-0ac8 | TEXT_CONFLICT (NoticeService.java), 실행 안 함 |
  | 컴파일 오류 브랜치 | R20261218-060235-661d | INCONCLUSIVE [B:BUILD_FAILED, MERGED:BUILD_FAILED] |
  | A·B 바꿔 선택 | R20261218-060304-e29b | INCONCLUSIVE (FEATURE_MISMATCH) |

- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면 캡처는 없다. 필요한 화면: 터미널에서 `runner/verify-m2.sh` 1~3번 출력(병합 성공 줄, 네 버전 표, FIXED 줄). 재현 순서는 `runner/README.md`. 배운 점: 두 기능의 단위 테스트가 병합 후에도 전부 통과하는데 규칙은 깨진다는 것을 실제 실행으로 보였다. 실제로 돌려 보니 직접 만든 예제에서도 의도하지 않은 순서 의존 버그가 나왔다.
- 증거 파일 또는 커밋 ID, 실행 ID — `runner/evidence/2026-12-18-m2-docker.log`, `-m2-process.log`, `-runner-unit.log`, `-lab-build.log`, `runs/R20261218-*/run.json`. 실험 저장소 커밋: main 7e53e90, feature/department b478457, feature/keyword 726f671, 임시 병합 0337292, fix/dedupe-recipients 9e9f50d. 이미지 eclipse-temurin@sha256:29a28010cbba…
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 INTEG-01 M2 김수빈(요청)

- 해결하려던 문제와 기존 동작 — M2 실행기 결과가 클라우드 환경에서만 확인됐고 팀장 맥에서는 재현하지 않은 상태였다. 결과물과 기록이 여러 작업에 흩어져 있었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, Claude Fable 5.2 (claude-fable-5-2), 프로젝트 스레드 "작업 결과 맥에 통합하기". 실행은 김수빈 맥(OpenJDK 21.0.8, Git 2.45.1, Docker 28.3.2).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "ㄱㄱ", "전체적으로 지금 진행 상황 보고 너가 에이전트들 만들어서 각 역할 부여 후에 진행시켜", "너가 판단하고 지워도 괜찮을 것들 찾아서 지워". 제공 자료: MergeGuard-M2-runner.zip, records/additions/2026-12-18-m2-runner.md.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 코드 변경 없음. 결과물을 합치고 기록 세 파일을 병합했으며 .gitignore 예외 두 줄을 더했다. 작업 폴더를 `~/Documents/Claude/MergeGuard`에서 `~/Development/MergeGuard`로 복사했다(원본 보존).
- 채택·수정·기각·검토 대기 — 검토 대기(작업 폴더 이동은 사전에 알렸고 반대가 없었다)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 김수빈이 캐시 삭제를 허락했다. 무엇을 지울지는 Claude가 정했다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: verify-m2가 4분 32초 만에 exit 128로 끝났다. 1번 경우는 `A:ENVIRONMENT_ERROR`(복제 실패, 오류 내용 없음)로 INCONCLUSIVE, 2번은 `JacksonIOException ... (No space left on device)`, 3~5번은 `mergeguard-run: Operation timed out`. 원인 확인: `df -h /`로 남은 공간 약 540MB 확인. Documents가 iCloud 동기화 폴더라 파일 일부가 맥에서 내려가 있었다. 수정: 다시 만들어지는 캐시 약 3.1GB 삭제, 프로젝트를 iCloud 밖으로 복사. 결과: 같은 코드로 여덟 경우 모두 기대값과 일치. 해결. 1번의 복제 실패와 시간 초과가 공간 부족 때문이었다는 것은 추정이다(공간 확보 뒤 재현되지 않음).
  2. 실행기가 복제 실패의 오류 내용을 비워 둔 채 ENVIRONMENT_ERROR로 처리한 점은 판정이 PASS로 넘어가지 않았다는 면에서 의도대로였다. 오류 내용이 비는 것은 개선할 점으로 남긴다(미수정).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 첫 시도: verify-m2 실패(위). 재시도: 실험 저장소 커밋 ID 4개 일치, 실행기 테스트 5건 통과, verify-m2 여덟 경우 일치(6분 40초, 클라우드 4분 33초), backend 80건 통과. 확인하지 못한 내용: 다른 팀원 PC, Docker 없는 PC에서의 process 격리.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 로그: runner/evidence/2026-12-18-m2-docker-mac.log(실패), -m2-docker-mac-2.log(성공), -runner-unit-mac-2.log, -lab-build-mac-2.log, backend/evidence/2026-12-18-mac-2.log. 화면 캡처는 없다. 필요한 화면: 맥 터미널에서 `runner/verify-m2.sh ../MergeGuard-lab/notice-lab docker`의 1번(병합 성공 줄과 네 버전 표)과 3번(FIXED 줄). 배운 점: 커밋 날짜와 작성자를 고정하니 다른 PC에서도 커밋 ID가 같아 재현 여부를 한눈에 확인할 수 있었다. 환경 실패(공간 부족)가 PASS가 아니라 INCONCLUSIVE로 기록되는 것을 실제 사고로 확인했다. 빌드하는 프로젝트는 클라우드 동기화 폴더에 두지 않는다.
- 증거 파일 또는 커밋 ID, 실행 ID — 위 로그. 실패 실행 R20261218-061303-5b62, R20261218-061649-68d0. 성공 실행 8건은 `~/Development/MergeGuard/runs/`에 있다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 M3-WEB-01 M3 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 실행 결과가 `runs/<실행 ID>/run.json`과 터미널 출력으로만 있었다. docs/01-plan.md의 세 질문(기존 버전에서도? 누구에게 어떤 규칙? 수정 후 사라졌나?)에 화면으로 답할 수단이 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, claude.ai 프로젝트 스레드 "결과 비교 화면 만들기". 세션 안내상 모델 Claude Opus 5.5(claude-opus-5-5).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "전체적으로 지금 진행 상황 보고 너가 에이전트들 만들어서 각 역할 부여 후에 진행시켜". 프로젝트 조정 세션이 웹 화면 역할을 나눠 맡김(실행 설정·비교·상세 세 화면, 시연 숫자 하드코딩 금지, 서버와 병행). 제공 자료: CLAUDE.md, docs/01·02·04, runs/ 실행 기록 9건, 같은 시각 다른 스레드가 공개한 server/API.md v1.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `web/` 새 폴더만 추가. 기존 파일은 바꾸지 않았다.
  - `web/src/api/` — 화면용 API 하나(`MergeGuardApi`)에 실서버 구현(server/API.md v1)과 저장 기록 구현(run.json → RunDetail 변환) 두 가지.
  - `web/src/model/` — 기대 수신자(계약 표), 발송 순서와 최초 위반, 세 질문 답, 버전 열 상태(대기·실행 중·완료·빌드 실패·환경 오류·병합 불가·기록 없음·실행 실패), 빠른 입력 검사.
  - `web/src/screens/` — 실행 기록, 실행 설정, 비교, 상세 화면.
  - `web/scripts/sync-fixtures.mjs` — `runs/` 기록 사본을 `public/fixtures/`로 복사(로그는 끝 64KB, `Picked up ...` 환경 줄 제외).
  - `web/src/**/*.test.ts(x)` — 모델·화면 테스트 19건. 기대값을 숫자로 적지 않고 fixtures의 run.json에서 읽어 비교한다.
  - 제안과 달라진 점: 처음에는 실행 중 상태를 화면에서 흉내 내는 방안을 고려했으나 기각했다. 저장 기록 모드에서는 새 실행·재실행을 "실행 서버가 필요"로 거절하고, 실행 중·실패 화면 캡처는 브라우저 요청 가로채기(모의 응답)로만 만들고 파일 이름에 `mock`을 붙였다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: 화면 테스트 1건 실패("실행 중" 배너를 찾지 못함). 원인: 같은 화면에 로딩 표시도 role=status라 먼저 잡힘. 수정: 배너 문구로 찾음. 해결.
  2. 증상: 상태 화면 캡처가 흰 화면. 원인: 캡처 스크립트의 요청 가로채기 패턴 `**/api/**`가 Vite 소스 경로 `/src/api/*.ts`까지 막음. 수정: 경로가 `/api/`로 시작할 때만 가로챔. 해결(제품 코드 문제 아님).
  3. 증상: `npm test`가 fixtures를 다시 만든 뒤 켜져 있던 개발 서버가 `/fixtures/*`를 index.html로 응답. 원인: Vite가 지웠다 다시 만든 public 하위 폴더를 놓침. 수정: 개발 서버 재시작. README에 별도 기록하지 않음(재시작하면 됨).
  4. 화면 검토 중 고친 것: 판정 보류 실행의 질문 3이 "아직 확인 안 함"으로 보이던 것을 "판정 보류"로, 빌드 실패 버전의 "켜진 기능"에 기대 기능을 실제처럼 보이던 것을 "기대:"로 구분, 판정 보류 실행의 MERGED 검사 실패를 "위반 있음" 대신 "검사 실패 · 분류 보류"로 표시.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용
  - `npm test`(web/) → 19건 통과. 증거 `web/evidence/2026-12-18-web-test.log`
  - 테스트 민감도(임시 변경 후 되돌림): 중복 판단을 2회에서 3회로 바꾸면 2건 실패, 질문 1의 브랜치 단독 분류를 끄면 1건 실패.
  - `npm run build` → 성공(JS 279KB, gzip 86KB). 증거 `web/evidence/2026-12-18-web-build.log`
  - 화면 캡처 15장 `web/evidence/screens/` (01~12는 runs/ 실제 기록, 13~15는 모의 서버 응답).
  - 확인하지 못한 내용: 실제 실행 서버와의 연결(서버 미완성), 맥에서의 실행, 예약 도메인 화면(실행기가 아직 예약을 기록하지 않음. 원문 키·값 표로 대신 표시), 모바일 폭.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — `web/evidence/screens/03-compare-merge-only.png`(병합 전용 위반 8건, 세 질문), `04-compare-fixed-recheck.png`(수정본까지 5열), `10-detail-first-violation.png`(MERGED 발송 #31에서 S23 두 번째 수신이 최초 위반), `11-detail-s23-vs-fixed.png`. 배운 점: 화면에서 발송 순서를 다시 계산해 보니 실행기 검사 요약의 초과 발송 수와 일치했다(테스트로 고정). 실패·보류 상태를 "위반 없음"과 다르게 보여 주는 문구가 숫자보다 더 많은 판단을 요구했다.
- 증거 파일 또는 커밋 ID, 실행 ID — 위 로그와 캡처, runs/R20261218-055910-e7a8 외 8건.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 M2-BOOKING-01 M2 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 실행기(`runner/`)는 공지 도메인만 지원했다. 예약 판정 모듈(`backend/.../booking`)은 사람이 만든 관측값으로만 테스트됐고, 예약용 실험 저장소도 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, claude.ai 프로젝트 스레드 "예약 도메인을 실행기에 연결하기". 모델 Claude Opus 5.5(claude-opus-5-5).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "전체적으로 지금 진행 상황 보고 너가 에이전트들 만들어서 각 역할 부여 후에 진행시켜". 프로젝트 조정 세션이 역할을 나눠 이 스레드에 "예약 실험 저장소(A=연장, B=신규 예약, 자동 병합, 병합본에서 연장 전 종료 시각을 참조하는 겹침, FIXED, 정상 대조)를 만들고 booking-overlap/boundary로 BASE/A/B/MERGED/FIXED를 실행해 기존 예약 판정 모듈이 실제 관측을 판정하게 하라. 순서 반전과 API·DB 일치 포함. 테스트 먼저. backend 판정 코드는 고치지 말 것"을 맡겼다. 제공 자료: CLAUDE.md, STATUS.md, docs/02-contract.md 실습실 예약 절, runner/README.md, records/additions/2026-12-18-m2-runner.md.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역
  - 신규 `lab/booking-lab-src/`(단계 5개), `lab/build-booking-lab.sh` — Spring Boot 4.2.1 + H2 메모리 DB 예약 앱과 브랜치 5개. 변경 전: 없음.
  - 신규 `lab/inputs/booking-overlap-reversed.json` — 순서 반전(BOOK → EXTEND) 입력. `examples/`는 바꾸지 않았다.
  - 신규 `runner/.../probe/BookingProbe.java`, `ProbeResult.java`, `ProbeCall.java`, `runner/.../Domain.java`, `NoticeDomain.java`, `BookingDomain.java`, 테스트 `BookingProbeTest`(8건), `BookingDomainTest`(8건), `runner/verify-booking.sh`.
  - 변경 `FourVersionRunner.java` — 공지 전용 코드(입력 검증, 관측 변환, 판정 호출, 검사 요약)를 `NoticeDomain`으로 옮기고 도메인을 입력의 `domain` 값으로 고르게 했다. 변경 전: `NoticeCaseParser`·`NoticeJudge`를 직접 호출. 변경 후: `Domain` 하나를 거친다. 공지 동작은 그대로다(아래 회귀 확인).
  - 변경 `Isolation.java` — 관측 프로그램을 `NoticeProbe`로 고정하던 것을 `ProbeCall`(main 클래스, 입력, 결과 형식)로 받게 했다.
  - 변경 `NoticeProbe.java` — `Result`가 `ProbeResult`를 구현한다는 선언 한 줄. `Report.java` — 예약 열(요청 순서대로 응답, DB 최종 예약, 겹침) 추가. `Main.java` — 사용법 문구. `runner/README.md` — 예약 절 추가.
  - `backend/`는 바꾸지 않았다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음. 예약 규칙 자체는 김수빈 검토 대기(기존 DECISIONS 항목).
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: 클라우드에서 `./gradlew` 실행이 `Permission denied`. 원인: 프로젝트 공유 폴더에서 복사할 때 실행 권한이 빠짐. 수정: `chmod +x`. 전달 zip에는 실행 권한을 넣었다. 맥에서 `Permission denied`가 나오면 `chmod +x runner/gradlew backend/gradlew lab/*.sh runner/*.sh`.
  2. 그 밖의 오류는 없었다. 구현 전 실패(15건)는 의도한 TODO 실패다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용
  - 구현 전 `(cd runner && ./gradlew test)` — 21건 중 15건 실패(새 예약 테스트 15건이 전부 UnsupportedOperationException: TODO, 공지 도메인 선택 1건과 기존 GitWorkspace 5건은 통과). 증거 `runner/evidence/2026-12-18-booking-runner-red.log`
  - 구현 후 `(cd runner && ./gradlew clean test installDist)` — 21건 통과. 증거 `runner/evidence/2026-12-18-booking-runner-green.log`
  - 실험 저장소 `fix/book-checks-db`를 직접 빌드·실행해 curl로 확인 — 연장 200, 10:00 신규 예약 409, DB에 EXISTING 09:00~10:10만 남음.
  - `lab/build-booking-lab.sh`를 서로 다른 경로에 두 번 실행 — 브랜치 커밋 ID가 같음. 증거 `runner/evidence/2026-12-18-booking-lab-build.log`
  - `runner/verify-booking.sh ../MergeGuard-lab/booking-lab docker` — 아래 표. 약 4분. 증거 `runner/evidence/2026-12-18-booking-docker.log`
  - 공지 회귀 — 리팩터링 전에 만든 실행 R20261218-055910-e7a8을 새 코드로 `replay` → sameInput·sameVersions·sameObservations·sameVerdict 모두 true(MERGED 50건, 8명 중복, MERGE_ONLY). 겹치지 않는 구독 PASS. 예약 입력을 notice-lab에 넣으면 INCONCLUSIVE(관측 API 404). 증거 `runner/evidence/2026-12-18-notice-regression.log`
  - 확인하지 못한 내용: 맥 재현, 프로세스 격리(`--isolation process`)로 예약 실행, 서버·화면 연결.

  | 경우 | 실행 ID | 실제 결과 |
  |---|---|---|
  | 10:00 시작 신규 예약, 연장 → 접수 | R20261218-062751-619d | 자동 병합 성공. MERGED: 연장 수락, 접수 수락, DB EXISTING 09:00~10:10 + NEW 10:00~11:00(10분 겹침). MERGE_ONLY 3건(BOOKING_OVERLAP EXISTING+NEW, BOOKING_RESPONSE BOOK, BOOKING_STATE NEW). 팀 테스트 BASE 3/3, A 5/5, B 6/6, MERGED 8/8 모두 통과 |
  | 같은 조건 재실행 | R20261218-062830-a3dd | 입력·버전·관측·판정 해시 모두 같음 |
  | 수정본 재검증 | R20261218-062908-dedf | FIXED(9eed0ea): 연장 수락, 접수 거절(409), DB EXISTING 09:00~10:10. 3건 모두 "FIXED에서 해결" |
  | 10:10 시작(맞닿음) | R20261218-062954-cf46 | 같은 코드, MERGED DB 09:00~10:10 + 10:10~11:00. PASS |
  | 순서 반전, 접수 → 연장 | R20261218-063032-bc4a | MERGED: 접수 수락, 연장 거절(409), 신규 예약 유지. PASS |
  | 정상 대조 B(접수 때 DB 조회) | R20261218-063110-019f | 같은 겹침 입력, 자동 병합. MERGED 접수 거절. PASS |
  | A·B 바꿔 선택 | R20261218-063149-4a29 | INCONCLUSIVE [A:ENVIRONMENT_ERROR, B:ENVIRONMENT_ERROR] (FEATURE_MISMATCH) |

- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면 캡처는 없다. 필요한 화면: `runner/verify-booking.sh` 1번과 3번의 네 버전 표(응답과 DB 최종 예약 열, FIXED 줄). 배운 점: 두 브랜치의 단위 테스트가 병합본에서 8/8 통과하는데도 DB에는 10분 겹친 예약이 남는다. API 응답(접수 201)만 보면 정상처럼 보이므로 DB를 기능 코드 밖에서 따로 읽어야 드러난다.
- 증거 파일 또는 커밋 ID, 실행 ID — 위 로그 4개와 `runs/R20261218-0627*`~`0634*`. booking-lab 커밋: main 3d9a76f, feature/extend c59aa1d, feature/book 452efa0, feature/book-db-check d30842f, fix/book-checks-db 9eed0ea, 임시 병합 7291f6e(대조 57c4ec2). 이미지 eclipse-temurin@sha256:29a28010cbba…
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 M2-SERVER-01 M2 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 네 버전 실행기는 명령줄로만 돌았다. 웹 화면이 부를 `POST /api/runs`, `GET /api/runs/{id}`, `POST /api/runs/{id}/replay`(docs/02-contract.md "웹 화면과 저장 정보")가 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, claude.ai 프로젝트 스레드 "실행 서버 API 만들기"(Claude Opus 5.5, claude-opus-5-5). 같은 시각 다른 스레드가 예약 실행기·웹 화면·입력 생성을 나눠 맡았다.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "전체적으로 지금 진행 상황 보고 너가 에이전트들 만들어서 각 역할 부여 후에 진행시켜". 프로젝트 조정 세션이 이 스레드에 "실행 서버 담당: server/에 Spring Boot 서버, 등록된 로컬 저장소만 실행, 상태 queued/running/failed/done, 재실행은 원본을 덮어쓰지 않음, 테스트 먼저, runner는 다시 쓰지 말 것, API.md를 먼저 공개"를 맡겼다. 웹 화면 스레드가 API.md v1을 보고 버전별 관측·로그 경로와 진행 상황 필드를 요청했다(v1.1에 반영).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 새 폴더 `server/`와 이 파일만 추가했다. backend/, runner/, lab/, examples/는 바꾸지 않았다.
  - `server/API.md` — 응답 모양(웹 화면 기준 문서). 구현 전에 먼저 공개.
  - `server/src/main/java/mergeguard/server/` 14개 — 컨트롤러, 실행 서비스(대기열·상태), 파일 저장소, 입력 검사(스키마 + 판정 모듈 파서), 등록 프로젝트, 실행기 프로세스 호출.
  - `server/src/test/java/mergeguard/server/` 테스트 4종 34건 + 가짜 실행기·테스트 저장소 도우미.
  - `server/verify-server.sh` — 실행 중인 서버에 실제 요청을 보내는 확인 스크립트.
  - 제안과 달라진 점: 처음 API.md v1에는 버전별 관측·로그 경로가 없었다. 화면 담당 요청으로 v1.1에서 추가했다. 입력 오류 이유는 처음엔 스키마 전체(oneOf)로 검사해 공지 입력에 예약 필드 오류까지 12줄이 나왔다(e2e 로그 1차). domain에 맞는 가지 하나로만 검사하도록 바꿔 1줄이 됐다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: `./gradlew` 실행 권한 없음. 원인: 프로젝트 공유 폴더 복사본에서 실행 비트가 빠짐. 수정: `chmod +x`. 맥 원본은 영향 없음(확인 필요).
  2. 증상: 잘못된 학생 ID 하나에 INVALID_INPUT 이유가 12줄(예약 쪽 필드 누락 포함). 원인: 스키마의 oneOf 전체로 검사. 수정: 입력 domain에 맞는 가지만으로 검사, 모르는 domain은 허용값 안내. 테스트 2건 추가(먼저 실패 확인 후 수정). 해결.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용
  - 구현 전 `cd server && ./gradlew test` → 33건 중 21건 실패(API 테스트 전부, 엔드포인트 없음). 입력 검사·프로세스 호출·저장소 테스트 12건은 그 클래스를 테스트와 함께 먼저 써 둔 상태라 처음부터 통과했다(테스트 먼저 원칙을 API 계층에만 엄격히 적용). 증거 `server/evidence/2026-12-18-server-red.log`.
  - 구현 후 `./gradlew clean test` → 34건 통과, 0건 실패. 증거 `server/evidence/2026-12-18-server-green.log`.
  - 테스트 민감도(임시 사본) — 브랜치 이름 형식 검사를 끄면 1건 실패, 재실행이 원본 폴더에 쓰게 바꾸면 1건 실패.
  - 실제 실행기·Docker로 `server/verify-server.sh` → 아래 표. 증거 `server/evidence/2026-12-18-server-e2e-docker.log`.
  - 확인하지 못한 내용: 맥 재현, 예약 도메인(실행기 미지원), 웹 화면과의 연결, 서버 재시작 시 실제 동작(단위 테스트만).

  | 경우 | 서버 실행 ID | 실제 결과 |
  |---|---|---|
  | 실행(겹치는 구독) | R20261218-063515-8cbc | done, VIOLATION 8건(S23~S30), MERGED 0337292, 56.6초 |
  | 같은 조건 재실행 | R20261218-063613-35ea | done, 입력·버전·관측·판정 모두 같음. 원본 폴더 파일 해시(job.json 제외) 재실행 전후 동일 |
  | 수정본 재검증 | R20261218-063711-6802 | done, FIXED 9e9f50d, 8건 모두 resolvedInFixed=true |
  | 없는 브랜치 / `--repo` / 잘못된 학생 ID / URL 프로젝트 | — | 400 UNKNOWN_BRANCH / INVALID_REQUEST / INVALID_INPUT(1줄) / UNKNOWN_PROJECT, 실행기 호출 없음 |

- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면 캡처는 없다. 필요한 화면: `verify-server.sh` 출력의 1~3번 줄, 또는 웹 화면이 붙은 뒤 비교 화면. 재현 순서는 `server/README.md`. 배운 점: 실행기가 원래 실행 ID를 스스로 만들기 때문에 접수 즉시 ID가 필요한 서버와 맞추려면 두 ID(runId, runnerRunId)를 분리해야 했다.
- 증거 파일 또는 커밋 ID, 실행 ID — 위 로그 3개, 실험 저장소 커밋은 M2-RUNNER-01과 같음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 M3-INPUTGEN-01 M3·M4 준비 김수빈(요청)

- 해결하려던 문제와 기존 동작 — AI 입력을 가져오는 경로, 고정 시드 무작위 입력, 세 방식(EXISTING·RANDOM·AI) 비교 실행, runs.csv 기록이 없었다. 평가 절차는 문서(docs/03-evaluation.md)로만 있었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, claude.ai 프로젝트 스레드 "AI와 무작위 입력 생성 흐름 만들기". 세션 안내상 모델 Claude Opus 5.5(claude-opus-5-5).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "전체적으로 지금 진행 상황 보고 너가 에이전트들 만들어서 각 역할 부여 후에 진행시켜". 프로젝트 조정 세션이 역할을 나눠 이 스레드에 입력 생성·평가 준비를 맡겼다(가져오기, 무작위 생성기, 일괄 실행기, 공개 예시 시험 실행과 김재현용 절차서; 보류 평가 자료 금지, 유료 API 금지, 테스트 먼저). 제공 자료: CLAUDE.md, docs/03-evaluation.md, prompts/generate.md, examples/README.md, examples/input.schema.json, runner/README.md, backend 파서.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 전부 새 파일이고 기존 파일은 바꾸지 않았다.
  - `inputgen/` — 별도 Gradle 프로젝트(backend를 includeBuild로 가져다 씀). `ProposalImporter`, `RandomInputGenerator`, `MethodEvaluator`, `BatchDriver`, `ProcessRunnerClient`, `RunsCsv`, `Score`, `Main`(명령 `mergeguard-inputs`: import, generate, batch, check-csv, score). 테스트 36건.
  - `inputgen/smoke/` — EXISTING 방식에서 실행기에 넘기는 고정 입력.
  - `inputgen/dryrun/` — 공개 실험 저장소로 한 평가 절차 시험(채운 요청문, Claude Code 제안 원본, 실행 스크립트, 결과 csv, 묶음 기록).
  - `inputgen/README.md`, `inputgen/EVALUATION-RUNBOOK.md`(평가 실행 순서).
  - 이 파일.
  - 지시와 달라진 점: 시험 실행 결과는 `records/runs.csv`가 아니라 `inputgen/dryrun/runs-dryrun.csv`에 남겼다(평가 기록과 섞이지 않게). 일괄 실행기의 기본 기록 위치는 지시대로 `records/runs.csv`다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 첫 시험 실행을 백그라운드 10분 제한으로 걸었는데 공지 사례 한 건이 실행기 11회(첫 회는 이미지 내려받기로 약 68초)라 시간 안에 끝나지 않을 것으로 보여 중단하고, 기록 폴더를 지운 뒤 제한을 늘려 처음부터 다시 실행했다. 중단된 시도의 결과는 쓰지 않았다.
  2. 구현 뒤 첫 테스트 실행에서 36건이 모두 통과해 테스트가 실제로 결함을 잡는지 따로 확인했다(아래 민감도 확인).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용
  - 구현 전 `(cd inputgen && ./gradlew test)` → 36건 중 36건 실패(35건 UnsupportedOperationException TODO, 1건 예외 종류 불일치). 증거 `inputgen/evidence/2026-12-18-inputgen-red.log`
  - 구현 후 `./gradlew clean test installDist` → 36건 통과. 증거 `inputgen/evidence/2026-12-18-inputgen-green.log`
  - 민감도 확인(임시 수정 후 원복): 중복 비교에서 명단 정렬을 빼면 1건 실패, "실행 실패가 있으면 미판정" 분기를 끄면 3건 실패.
  - 시험 실행 `dryrun/run-dryrun.sh ../../MergeGuard-lab/notice-lab docker` → 11분 44초, 실행기 33회. 증거 `inputgen/evidence/2026-12-18-dryrun-docker.log`, 결과 `inputgen/dryrun/runs-dryrun.csv`, `check-csv` "점검 통과"(9줄).

  | 사례(공개) | 브랜치 쌍 | EXISTING | RANDOM (시드 20261218) | AI (Claude Code 제안) |
  |---|---|---|---|---|
  | dry-01 | feature/department × feature/keyword | NEGATIVE (팀 테스트 네 버전 모두 통과) | POSITIVE, 5개 중 5개 MERGE_ONLY, 최초 재현 35.2초 | POSITIVE, 5개 중 3개 MERGE_ONLY(겹치지 않는 대조 1개와 빈 그룹 1개는 PASS), 최초 재현 35.0초(생성 시간 미기록) |
  | dry-02 | feature/department × demo/keyword-broken | INCONCLUSIVE | INCONCLUSIVE, 실행 실패 5 | INCONCLUSIVE, 실행 실패 5 |
  | dry-03 | demo/department-audit × demo/keyword-strip | INCONCLUSIVE (TEXT_CONFLICT) | INCONCLUSIVE, 실행 실패 5 | INCONCLUSIVE, 실행 실패 5 |

  - dry-01의 임시 병합 커밋 ID 0337292…는 M2 실행 기록과 같다(다른 컨테이너에서 실험 저장소를 다시 만들어도 같은 값).
  - `score` 출력 형식은 dry-01에만 공개 라벨을 붙인 임시 사본으로 확인했다(`inputgen/evidence/2026-12-18-dryrun-score-format.log`). 평가 결과가 아니다.
  - 확인하지 못한 내용: 정상(NORMAL) 브랜치 쌍(공개 실험 저장소에 없음), 예약 도메인 일괄 실행(실행기가 아직 공지만 받음), 맥 재현, AI 생성 시간 측정(이번 제안은 이 세션이 직접 썼다).
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면 캡처 없음. 필요한 화면: 터미널에서 `dryrun/run-dryrun.sh` 첫 사례의 방식별 표와 `check-csv` "점검 통과". 배운 점: 공지 도메인에서는 무작위 입력도 두 그룹이 거의 항상 겹쳐(아래 DECISIONS의 측정) 충돌을 쉽게 찾는다. AI 방식의 차이는 예약 도메인이나 겹침이 드문 조건에서 드러날 가능성이 크다.
- 증거 파일 또는 커밋 ID, 실행 ID — `inputgen/evidence/2026-12-18-*.log`, `inputgen/dryrun/batches/B20261218-063116-b8c6`(dry-01), `-063745-39d3`(dry-02), `-064254-b66e`(dry-03), 각 폴더의 `summary.json`과 `runs/R*/run.json`. AI 제안 원본 sha256 5e865632…, 무작위 입력 sha256 f3374ff8…
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 INTEG-02 M2·M3 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 예약 실행기 연결, 실행 서버, 비교 화면이 서로 다른 작업에서 따로 만들어져 클라우드에서만 각각 확인됐다. 한 폴더에 합쳤을 때 함께 동작하는지, 실행기 리팩터링이 공지 결과를 바꾸지 않았는지 확인이 필요했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, Claude Fable 5.2 (claude-fable-5-2), 프로젝트 스레드 "작업 결과 맥에 통합하기". 실행은 김수빈 맥(OpenJDK 21.0.8, Docker 28.3.2, Node 22.23.3).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "전체적으로 지금 진행 상황 보고 너가 에이전트들 만들어서 각 역할 부여 후에 진행시켜". 통합 묶음 복사는 확인 카드에서 "맥에 복사 허용"을 선택. 제공 자료: 역할별 결과물 zip 3개와 records/additions 기록.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 코드를 고치지 않았다. 세 결과물을 한 묶음(MergeGuard-integration-03.zip)으로 만들어 맥 기준 폴더에 풀고, 기록 파일을 병합했다. 역할별 변경 내역은 각 항목(M2-RUNNER-01, 예약 실행기, 실행 서버, M3-WEB-01)에 있다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: 다시 만든 화면 결과물 zip이 열리지 않았다("End-of-central-directory signature not found"). 원인: 공유 폴더에 쓰는 도중의 파일을 읽었다(크기가 4096의 배수로 잘려 있었다). 조치: 공유 사본의 web/ 폴더를 직접 묶었고 담당 작업에 알렸다. 해결.
  2. 증상: 맥으로 파일을 복사하는 기능이 원격 실행 종료 직후 권한 규칙으로 막혔다. 조치: 팀장 확인을 받은 뒤 다시 시도해 복사했다. 해결.
  3. 맥 검증에서는 실패가 없었다. 클라우드와 다른 점 두 가지(빌드 성공 시 build.log 0바이트, 거절 문구 언어)는 판정과 무관해 고치지 않았다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 통합 전(통합 1차): backend 80건, runner 5건, 공지 Docker 여덟 경우. 통합 후: backend 80건, runner 21건, 공지 Docker 여덟 경우 동일, 예약 Docker 일곱 경우 클라우드와 동일, server 34건과 실제 요청 확인, web 19건과 빌드. 확인하지 못한 내용: 화면과 서버를 함께 띄운 흐름, 입력 생성(다음 차례), 다른 팀원 PC.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 로그는 STATUS.md 통합 2차 항목의 경로. 화면 캡처는 web/evidence/screens/(클라우드에서 만든 15장, 13~15는 모의 응답)만 있고 맥에서 찍은 것은 없다. 필요한 화면: 맥에서 서버와 화면을 띄운 뒤 새 실행 접수부터 결과까지. 배운 점: 실행기를 도메인 공용 구조로 바꾼 뒤에도 공지 여덟 경우가 그대로인 것을 실제 재실행으로 확인했다. 역할마다 기록을 별도 파일로 내고 한 곳에서 병합하니 기록 파일 충돌이 없었다.
- 증거 파일 또는 커밋 ID, 실행 ID — 위 로그 9개. 예약 실험 저장소 커밋 main 3d9a76f, fix/book-checks-db 9eed0ea.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 INTEG-03 M3 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 서버와 화면을 맥에서 함께 띄워 화면으로 실행을 접수한 적이 없었다. 입력 생성 결과물과 화면 새 판은 클라우드에서만 확인됐다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, Claude Fable 5.2 (claude-fable-5-2), 프로젝트 스레드 "작업 결과 맥에 통합하기". 실행은 김수빈 맥(OpenJDK 21, Docker, Node 22), 화면 조작은 Playwright.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "한번 맥북에 프로그램 실행시켜봐", "일단 그냥 내가 다하는거라 누구하라고 빼놓지는 마".
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 코드를 고치지 않았다. 서버와 화면을 맥에 띄워 화면에서 실행을 접수했고, 화면 새 판과 입력 생성 결과물을 한 묶음(MergeGuard-integration-05.zip)으로 맥에 반영했다. 기록의 검토 담당 표기를 김수빈으로 통일했다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 김수빈이 맥에서 실행을 요청했다. 결과 화면 확인 여부는 아직 모른다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: 화면 06:40 판에서 "네 버전 실행"을 누르면 결과 화면이 하얗게 비고 실행이 끝나도 그대로였다(새로고침하면 보임). 원인 확인: 웹 로그의 `TypeError: Cannot read properties of null (reading 'length')`, 서버가 판정 전에는 violations를 null로 보내는데 web/src/screens/RunCompare.tsx가 그 길이를 읽었다. 수정: 화면 담당 작업이 이미 고친 새 판(테스트 27건)을 반영했다. 확인: 새 판에서 세 건을 접수하며 약 0.4초 간격으로 살펴 빈 화면과 브라우저 오류 0건. 해결.
  2. 증상: 시험 실행 스크립트를 다시 돌리면 기존 CSV에 이어 써서 check-csv가 실패한다. 조치: CSV 경로만 바꾼 임시 사본으로 실행했다. 스크립트 자체는 미수정. 미해결.
  3. 웹 검증 첫 시도는 셸 명령 실수로 npm 시작 전에 멈췄다(exit 127). 다시 실행했고 제품 오류는 아니다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 변경 전: web 19건(통합 2차). 변경 후: web 27건 통과와 빌드 성공, inputgen 37건 통과, 시험 실행 세 사례가 클라우드 판정과 같음, 화면 접수 네 건(R20261218-070201-a891, -071056-d4ac, -071153-f314, -071307-3456)이 기대 판정과 같음. 확인하지 못한 내용: 화면에서 수정본 포함 실행과 재실행 비교.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면: records/screens/2026-12-18-demo-*.png, -demo2-*.png. 로그는 STATUS.md 통합 3차 항목의 경로. 배운 점: 모의 응답으로만 확인한 화면은 실제 서버의 null 필드에서 깨질 수 있어, 실제 서버와 함께 띄운 확인이 따로 필요하다.
- 증거 파일 또는 커밋 ID, 실행 ID — 위 실행 ID 네 건, 병합 커밋 0337292.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 M3-WEB-03 화면 재설계 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 실행 ID가 가장 큰 제목이고, 같은 무게의 상자와 색 배지가 이어져 실패 하나가 묻혔다. 수정본에서 해결된 실행도 "규칙 위반"으로 보였다. 다음에 할 일과 AI가 한 일이 화면에 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code. 세션 설정상 Claude Opus 5.5로 시작했고, 김수빈 요청 뒤의 작업은 세션 표시 기준 Claude Fable 5.2. 스킬 frontend-design, design-critique, dataviz, ux-copy, smooth-ux, brainstorming.
- 주요 프롬프트 원문
  - 김수빈: "지금 프론트 디자인이 너무 짜치는데 프론트 담당 에이전트도 만들어서 프론트 스킬 사용하고 프론트 디자인들 시장 한번 조사해서 제대로 만들자"
  - 김수빈: "그리고 실 사용 가능하게 제대로 만들어야지, 지금 너무 테스트 테스트 그런 것 밖에 없지 않아? 사용자 uiux 잘 맞춰서 만들어야지, 그리고 이 프로그램 ax 관련인데 ax도 너무 없는거 같지 않아?"
  - 김수빈: "프론트 디자인 이게 최선이야?"
  - 김수빈: "너가 에이전트들 다 만들어서 목표까지 자동으로 다 진행해봐, 뭔가 막히는게 있으면 다 에이전트들로 해결하고, 모델은 그냥 다 페이블 5.2로 사용해서 진행, 만약 막힌다 싶으면 추론 단계 높여서 높음 이상으로 가도 됨"
  - 김수빈: "지금 뭔가 너무 ai틱 한 디자인 같아, 지금 병합 전 점검 같은 화면에도 칸들이 너무 가독성이나 사용자 편의가 너무 떨어지는 느낌이고"
- 실제로 반영한 변경 — `web/`만 변경, 새 의존성 없음. 세 번 고쳤다. 1차(결론 먼저 구조), 2차(어두운 머리 영역과 둥근 카드. 김수빈이 "AI틱"하다고 해 버림), 3차(지금 화면. 선과 표 중심의 개발 도구 문법).
  - 모든 화면을 새 구조로 다시 작성하고 `src/index.css`를 색·글자·간격 토큰으로 교체. 밝은 화면, 어두운 화면, 좁은 화면 지원.
  - 결과 화면: 결론 문장, 다음 할 일, 병합 그림, 학생별 수신 칸 또는 예약 시간축. 문장의 숫자는 실행 기록에서 계산한다.
  - 점검 시작 화면: 파일 이름 대신 "두 구독이 겹치는 학생 8명"처럼 입력 내용을 읽어 보여 준다.
  - API v1.2용 변경 분석 화면, 제안 채택/거절, 프로젝트 규칙 승인 화면, 직접 등록한 프로젝트(custom)의 결과 화면.
  - 3차: 그라데이션, 그림자, 큰 둥근 모서리, 꾸밈 아이콘을 모두 없앴다. 흰 바탕과 1px 선, 제목 줄이 있는 상자, 한 줄 목록으로 바꿨다. 본문 14px.
  - 3차: 첫 화면에 가장 최근 점검의 병합 그림과 결론을 두고, 프로젝트와 점검 이력을 한 줄 목록으로 정리했다.
  - 3차: 병합 전 점검 폼을 다시 만들었다. 이름표 왼쪽·칸 오른쪽, 글자를 쳐서 찾는 브랜치 선택(`BranchPicker`), 기본값(브랜치는 서버 `suggested` → 마지막으로 끝난 쌍 → 첫 `feature/` 두 개, 상황은 첫 예시), 칸 바로 아래 오류, 버튼 하나와 그 옆의 이유 한 줄. JSON 직접 입력은 접어 두었다.
  - 서로 다른 브랜치의 두 점검을 "입력만 다르다"고 설명하던 비교 화면 문구를 고쳤다. 서버가 응답하지 않을 때 "Bad Gateway" 대신 할 일을 알려 주는 문장을 보여 준다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 김수빈이 화면을 직접 보고 디자인을 세 번 돌려보냈다(꾸밈이 과하고 입력 칸이 읽기 어렵다는 지적). 그에 따라 화면 전체와 점검 시작 화면의 입력 칸을 다시 만들었다(`records/additions/2026-12-30-team-lead-confirmations.md` 2절). 코드를 줄 단위로 검토한 기록은 없다.
- 오류와 해결
  1. 테스트가 시작되지 않음. 원인: 맥 기본 Node 18.20.8. Node 22.23.3으로 실행해 해결.
  2. 새 테스트 1건 실패. 원인: AI 기록이 있는 실행에서도 "연결되어 있지 않습니다"가 먼저 그려지는 실제 결함. 읽은 기록을 바로 쓰도록 고쳐 해결.
  3. 해결된 실행의 큰 제목이 "학생 8명이 2번 받습니다"로 남음. 화면 캡처로 발견. "고친 브랜치에서는 중복 알림이 사라졌습니다"로 바꾸고 테스트 추가.
  4. 겹침 빗금이 예약 이름을 가리고 표의 "수락"이 한 글자씩 꺾임. CSS로 해결.
  5. 보조 글자색이 위반 배경에서 명암비 4.45. 더 진하게 바꿈. 다시 계산해 4.5 이상을 확인했다.
  6. 처음 고른 브랜치 색이 어두운 화면의 색각 이상 검사에서 실패해 교체했다. 바꾼 색도 7.6으로 경고라 모양과 글자를 함께 쓴다.
  7. 3차 작업 중 병합 그림의 고정 문구를 바꿔 기존 테스트 1건이 실패. 문구를 되돌려 해결.
  8. 시험할 상황을 눌러도 내용을 다 읽을 때까지 선택 표시가 바뀌지 않음. 브라우저 자동 조작으로 발견. 표시를 먼저 바꾸도록 고침.
  9. 등록 프로젝트의 예시가 늦게 도착하면 기본 상황이 채워지지 않음. 채운 뒤에만 "이미 골랐다"고 기록하도록 고침.
  10. oxlint 오류 1건(`use`로 시작하는 일반 함수 이름). 이름을 바꿔 해결.
  11. 새 폴더 재현 확인에서 나온 결함 세 가지(조율 스레드 전달). 기본 시험 상황이 겹침 없는 예시라 안내서대로 시작하면 위반이 재현되지 않음 → 겹치는 예시(`-overlap`)를 먼저 고르게 함. `npm test`·`build`·`dev:fixtures`가 표본 기록(`public/fixtures`)을 덮어씀 → 자동 실행을 없애고 `npm run fixtures`로만 갱신. 분석과 이어지지 않은 점검에서 `/api/runs/<id>/ai` 404가 콘솔 오류로 남음 → 이어진 점검만 요청하고, 본문이 빈 성공 응답도 "없음"으로 읽게 함. 고친 뒤 브라우저 콘솔 오류 0건, 테스트와 빌드 전후 `public/fixtures/index.json` 체크섬 동일.
- 변경 전후 테스트와 확인하지 못한 내용
  - 변경 전 27건 통과. 변경 뒤 60건 통과(새 테스트 33건), 빌드 성공. 기존 테스트는 버튼 이름 하나("네 버전 실행" → "점검 시작")와 없어진 "직접 입력" 탭 누르기 한 줄만 바꿨다. oxlint 오류 0건, 경고는 남아 있다(수는 `web/evidence/2026-12-18-redesign-build-mac.log`).
  - 화면에서 예약 수정본 재검증을 끝까지 실행: R20261218-074846-f526, 위반 3건 해결, 76.7초.
  - 3차 화면은 실제 서버(8080)의 실행 기록으로 열어 봤다: 첫 화면, 폼, 공지 결과, 수정본 결과, 자세한 기록, 예약 결과, 두 입력 비교, 충돌, 프로젝트, 시작 대기 중인 변경 분석. 어두운 화면과 390px 폭도 봤다.
  - 폼은 브라우저 자동 조작으로 써 봤다. 기본값 그대로 "점검 시작"을 한 번 눌러 결과까지 갔다(시험 복사본, R20261218-083803-9710, 문제 없음, 49.5초). 브랜치 찾기는 칸을 누르고 글자를 치고 Enter, 다른 상황은 한 번 누르기다.
  - 등록 프로젝트(shop-lab)의 규칙 승인, 완료된 변경 분석, 제안 채택, 위반 결과(R20261218-080940-acb7, payable -1000), 수정본 재검증(R20261218-081101-2fba)은 **시험 복사본**(별도 포트의 서버와 데이터 복사본)에서 확인했다. 이 복사본의 규칙 승인과 제안 채택은 Claude가 시험으로 누른 것이고 사람의 검토가 아니다. 캡처 이름이 `testcopy-`로 시작한다. 실제 서버의 shop-lab 규칙은 그대로 검토 대기다.
  - 실제 서버의 Claude 분석 응답으로 AI 화면을 확인했다(engine claude-code, claude-fable-5-2). 공지 A20261218-080446-ee03, 예약 A20261218-084609-03c5, 쇼핑몰 A20261218-084643-1aa5의 분석 화면과, 그 제안으로 돌린 결과 R20261218-084603-1a6d(위반 2건), R20261218-084643-4072(위반 3건)의 "Claude가 한 일". 요약, 근거와 서버 확인 표시, 제안 입력, 원인 설명, 수정안 diff가 실제 값으로 나온다. 채택과 거절은 누르지 않았다.
  - 실제 응답을 보고 고친 것 세 가지. 제안이 상자 안의 상자로 보여 줄 목록으로 바꿨다. 이미 돌린 제안에 결과(규칙 위반 3건, 문제 없음)가 없어 제안 옆에 적었다. 쇼핑몰은 승인한 규칙이 없어 실행이 거절되는데도 "이 상황으로 점검" 버튼이 나와, 버튼을 빼고 "아직 점검할 수 없습니다"와 규칙 검토 링크를 보이게 했다. 실행 기록 근거는 JSON 대신 `studentId=S03`처럼 적는다.
  - 확인하지 못한 것: 수정안을 채택한 뒤의 화면(브랜치 생성, 고친 코드 재검증)은 실제 서버에서 누르지 않아 시험 복사본과 테스트로만 확인했다. 실행 실패(`failed`) 화면의 실제 기록, 화면 낭독기, Safari, axe 검사(도구 연결 실패)도 확인하지 못했다. 파일 이름에 `mock`이 있는 1차 캡처는 모의 응답이며 실제 Claude 출력이 아니다.
  - 전체 화면 캡처 도구에서 병합 그림이 일부만 찍히는 일이 있었다. 움직임을 켠 채 전체 화면을 찍을 때만 생겼고 일반 화면과 창 크기 변경에서는 정상이었다. 캡처는 움직임 줄이기 설정으로 찍었다.
- 실행 화면 경로와 배운 점 — 전 `records/screens/2026-12-18-redesign-before/`, 1차 `records/screens/2026-12-18-redesign-after/`, 지금 화면(3차) `records/screens/2026-12-18-redesign-v3/`(`dark-`, `phone-`, `form-`, `testcopy-`, 실제 Claude 응답인 `ai-real-` 포함). 2차 캡처는 임시 폴더에만 있다가 지워져 남아 있지 않다. 배운 점: 테스트가 통과해도 제목과 판정이 서로 어긋나는 문제는 화면을 직접 봐야 보였다. 장식을 더해 "완성돼 보이게" 하려던 2차가 오히려 생성형 티를 냈고, 장식을 빼고 정보 배치를 다듬은 쪽이 도구답게 읽혔다.
- 증거 — `web/evidence/2026-12-18-redesign-test-mac.log`, `web/evidence/2026-12-18-redesign-build-mac.log`
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-18 AX-01 AI를 개발 흐름에 연결 김수빈(요청)

- 해결하려던 문제와 기존 동작 — AI가 하는 일은 미리 만들어 둔 입력 제안뿐이었다. 변경 분석, 원인 설명, 수정안, 채택 기록이 제품에 없었고, 공지·예약 실험 저장소 밖의 프로젝트는 연결할 수 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, 세션 설정상 Claude Opus 5.5. 스킬 brainstorming(설계 참고).
- 주요 프롬프트 원문 — 김수빈: "그리고 실 사용 가능하게 제대로 만들어야지, 지금 너무 테스트 테스트 그런 것 밖에 없지 않아? 사용자 uiux 잘 맞춰서 만들어야지, 그리고 이 프로그램 ax 관련인데 ax도 너무 없는거 같지 않아?"
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역
  - `plugin/` Claude Code 플러그인: `/mergeguard:check`(분석, 입력 제안, 실행, 설명, 수정안), `/mergeguard:rules`(자연어 요구사항을 규칙 초안으로), `/mergeguard:setup`(내 저장소 연결).
  - `server/` 분석·제안·결정 저장과 API(v1.2), MCP 주소 `/mcp`(도구 13개), 근거 확인, 수정 브랜치 생성, `bin/mergeguard` 명령.
  - `backend/`의 `mergeguard.custom`, `runner/`의 custom 도메인: 연결 파일과 승인된 규칙으로 임의의 Gradle Spring Boot 프로젝트를 판정한다. 공지·예약 판정 코드는 바꾸지 않았다.
  - `lab/shop-lab-src` 쿠폰·포인트 예시 저장소, `docs/QUICKSTART.md`.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 김수빈이 시험용 화면뿐이고 AI 활용이 약하다고 지적했다. 그에 따라 사용 흐름 중심으로 다시 짜고 AI의 변경 분석, 원인 설명, 수정안을 넣었다(`records/additions/2026-12-30-team-lead-confirmations.md` 2절). 코드를 줄 단위로 검토한 기록은 없다. 아래 실행의 규칙 승인과 수정안 채택은 흐름을 확인하려고 AI가 시험용 서버에서 넣은 값이다(`by: 통합 시험(사람 검토 아님)`). 사람의 검토로 세지 않는다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 예시 저장소가 기능 코드 없이 만들어졌다. 원인: zsh가 따옴표 없는 변수를 공백으로 나누지 않아 생성 스크립트의 치환이 빠졌다. 파일을 다시 만들고 저장소를 새로 만들었다. 해결.
  2. 서버 테스트 첫 실행에서 51건 중 2건 실패. 원인: 테스트용 가짜 실행기가 공지 실행에도 MERGED 관측을 쓰게 바꾼 탓. custom 실행에서만 쓰게 고쳤다. 해결.
  3. 수정본 재검증이 AI 작업 보고서에 그냥 VIOLATION으로 나와 실패처럼 읽혔다. "위반 1건 중 1건 수정본에서 해결"로 바꾸고 테스트에 추가했다. 해결.
  4. 별도 Claude Code 세션 시험이 `Not logged in`으로 멈췄다. 앱 로그인은 앱이 띄운 프로그램에 전달되지 않는다. 터미널에서 로그인이 필요하다. 미해결.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용
  - backend: 구현 전 컴파일 실패, 구현 후 97건 통과(기존 80, 새 17). runner 26건 통과(기존 21, 새 5). inputgen 37건 통과. server 51건 통과(기존 34, 새 17).
  - runner와 server의 새 코드는 테스트보다 먼저 썼다. 실패부터 확인한 것은 backend뿐이다.
  - 공지·예약 실제 Docker 실행: 이전과 같은 위반(공지 중복 8명, 예약 3건)이 나오고 수정본에서 모두 해결됐다.
  - 쇼핑몰 실제 Docker 실행(MCP 주소로 진행): 분석 A20261218-075314-c3b5

    | 실행 | 내용 | 결과 |
    |---|---|---|
    | R20261218-075337-746b | 쿠폰 7000원 + 포인트 4000원, 주문 10000원 | 병합본에서만 결제 금액 −1000원. 네 버전의 팀 테스트는 모두 통과. 103초(다른 실행과 동시) |
    | R20261218-075544-ceea | 쿠폰 3000원 + 포인트 2000원 | 위반 없음 |
    | R20261218-075544-0d3c | AI 수정안 재검증 | 위반 1건이 수정본에서 해결 |
    | R20261218-075843-95ee | 첫 실행 재실행 | 입력·버전·관측·판정 모두 같음 |
  - 채택 전 수정안 실행은 `REVIEW_REQUIRED`로 거절됐고 브랜치도 생기지 않았다.
  - 쇼핑몰 결함은 AI가 시험용으로 직접 넣었고 분석도 같은 AI가 했다. AI가 모르는 결함을 찾는 능력의 근거가 아니다.
  - 확인하지 못한 것: 플러그인을 쓴 실제 대화 전체(플러그인 검증, 스킬 인식, MCP 연결까지만 확인), 새 화면과 v1.2 서버의 연결, 공지·예약 프로젝트의 AI 흐름 전체, 예시가 아닌 실제 프로젝트 연결, 다른 PC.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면 캡처 없음. 필요한 화면: 로그인한 Claude Code에서 `/mergeguard:check`가 돌아가는 모습과 화면의 채택 단계. 배운 점: AI의 주장 옆에 서버가 직접 찾은 코드 줄과 관측 건수를 붙이면 틀린 인용을 기계로 걸러 낼 수 있다.
- 증거 파일 또는 커밋 ID, 실행 ID — `backend/evidence/2026-12-18-custom-*.log`, `runner/evidence/2026-12-18-custom-*.log`, `runner/evidence/2026-12-18-ax-regression-docker.log`, `server/evidence/2026-12-18-ax-tests.log`, `server/evidence/2026-12-18-ax-shop-analysis.json`, `server/evidence/ax-shop-runs/`. 쇼핑몰 저장소 main f0b2bae, A 2279d04, B fd4253f, 병합 7279be3, AI 수정 572da03(확인 뒤 브랜치 삭제, diff는 분석 기록에 있음).
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-18 AX-02 처음 골라 둘 브랜치 쌍 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 예약 프로젝트는 화면이 처음 골라 둔 브랜치 조합(이름순 첫 두 개, feature/book과 feature/book-db-check) 그대로 시작하면 Git 충돌로 끝났다. 통합 작업이 발견했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, 세션 설정상 Claude Fable 5.2.
- 주요 프롬프트 원문 — 김수빈: "너가 에이전트들 다 만들어서 목표까지 자동으로 다 진행해봐, 뭔가 막히는게 있으면 다 에이전트들로 해결하고, 모델은 그냥 다 페이블 5.2로 사용해서 진행, 만약 막힌다 싶으면 추론 단계 높여서 높음 이상으로 가도 됨"
- 실제로 반영한 변경 — `server/`만. 프로젝트 응답에 `suggested: {a, b}` 추가. 설정에 적은 쌍(`pair`)이 있으면 그것, 없으면 기능 브랜치 중 충돌 없이 합쳐지는 첫 쌍. `application.yml`에 booking-lab과 두 예제의 쌍을 적었다. 판정·실행 코드(backend, runner)는 바꾸지 않았다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 오류와 해결 — 없음
- 테스트 — 변경 전 새 테스트 2건 실패(52건 중), 변경 후 52건 통과. 실제 저장소 응답: notice-lab department·keyword, booking-lab extend·book, shop-lab coupon·point. 확인하지 못한 것: 화면이 이 값을 쓰는지(`web/` 변경은 디자인 작업 몫), 8080 서버 재시작 뒤 동작.
- 증거 — `server/evidence/2026-12-18-ax-suggested-pair.log`
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-18 AX-03 세 프로젝트 실제 AI 분석 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 실제 서버(8080)에 끝난 변경 분석이 하나도 없어 "Claude가 한 일" 화면을 실제 응답으로 확인할 수 없었다. 터미널 Claude Code가 로그아웃 상태라 `/mergeguard:check`를 돌리지 못했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(데스크톱 앱에서 김수빈 맥에 연결된 세션), 세션 설정상 Claude Fable 5.2(기록의 engine.model은 `claude-fable-5-2`).
- 실행 방식 — **슬래시 명령으로 돌린 것이 아니다.** 플러그인의 check 스킬 절차를 이 세션이 따라가며 서버의 MCP 주소(`/mcp`)에 같은 도구를 HTTP로 직접 불렀다. 플러그인 설치, 스킬 자동 실행, Claude Code의 MCP 연결 경로는 이 작업으로 확인되지 않았다. 분석 내용은 서버가 돌려준 diff와 파일을 읽고 썼다.
- 주요 프롬프트 원문 — 김수빈: "너가 에이전트들 다 만들어서 목표까지 자동으로 다 진행해봐, …" (AX-02와 같음)
- 결과

  | 프로젝트 | 분석 ID | 실행 | 결과 |
  |---|---|---|---|
  | notice-lab | A20261218-080446-ee03 (화면에서 요청한 것을 이어받음) | R20261218-084603-1a6d, -7bb0 | 두 구독이 겹친 S03, S04가 병합본에서만 2회 수신. 겹치지 않는 입력은 위반 없음 |
  | booking-lab | A20261218-084609-03c5 | R20261218-084643-4072, -aeda, -04bf | 연장 뒤 신규 예약이 30분 겹침(위반 3건). 반대 순서와 맞닿는 입력은 위반 없음 |
  | shop-lab | A20261218-084643-1aa5 | 없음 | 분석과 입력 제안 2건까지. 규칙이 승인 대기라 실행은 `NO_APPROVED_RULES`로 거절됐다 |
  - 공지·예약은 원인 설명 1건과 수정안 1건씩 냈다. 근거는 서버 검사에서 모두 일치했다(공지 코드 2·관측 5, 예약 코드 3·관측 5).
- 채택·수정·기각·검토 대기 — 모든 제안이 검토 대기(pending)다. 사람 결정은 넣지 않았다.
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 오류와 해결 — 없음. 쇼핑몰 실행 거절은 의도한 동작이다.
- 테스트와 확인하지 못한 내용
  - 수정안은 채택 전이라 MergeGuard 재검증을 하지 않았다. 대신 임시 복제본에서 병합 뒤 수정안을 적용해 `gradlew test`를 돌렸다. 두 저장소 모두 통과했고, 수정한 소스만 되돌리면 새 테스트(NoticeTwoChannelsTest, ExtendThenBookTest)가 실패했다. 복제본은 지웠다.
  - 두 실험 저장소의 결함은 이 프로젝트가 만든 것이고 사람이 쓴 수정 브랜치도 저장소에 있다. 수정안은 그 브랜치의 내용을 보지 않고 썼지만, AI가 모르는 결함을 찾는 능력의 근거로 쓸 수는 없다.
  - 확인하지 못한 것: 화면에서의 채택과 재검증, 쇼핑몰 실행.
- 증거 — `server/evidence/ax-real-analyses/`(분석 세 건의 응답 사본), 실행 기록은 서버 `data/runs/`.
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-18 INTEG-04 M3·M4 준비 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 화면 재설계와 AI 작업 흐름이 서로 다른 작업에서 맥 폴더에 직접 합쳐졌고, 함께 동작하는지 전체로 확인한 적이 없었다. 독립 평가에 쓸 고정된 코드 기준도 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, Claude Fable 5.2 (claude-fable-5-2), 프로젝트 스레드 "작업 결과 맥에 통합하기". 실행은 김수빈 맥(OpenJDK 21, Docker, Node 22), 화면 조작은 playwright-core와 설치된 Chrome.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "다 되고 나면 다시 실행하고 알려줘", "너가 에이전트들 다 만들어서 목표까지 자동으로 다 진행해봐, 뭔가 막히는게 있으면 다 에이전트들로 해결하고, 모델은 그냥 다 페이블 5.2로 사용해서 진행, 만약 막힌다 싶으면 추론 단계 높여서 높음 이상으로 가도 됨".
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 소스를 고치지 않았다. 전체 검증 두 차례(통합 4차, 5차), 서버 재시작 두 차례, 평가용 고정 스냅샷(MergeGuard-eval-snapshot.zip, SHA-256 be78fa5d8db21ea8f1966a05e980753b76886cd144f794d1ff9116247e507774) 생성과 전달, 기록 병합을 했다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: 예약 프로젝트를 기본 선택 그대로 접수하면 Git 충돌(TEXT_CONFLICT)로 끝났다(R20261218-082055-78bc). 원인: 화면의 기본 브랜치 조합이 feature/book과 feature/book-db-check였다. 수정: AI 작업 흐름 작업이 서버에 권장 쌍을 추가했고(server 테스트 52건) 화면이 이를 기본값으로 쓴다. 확인: 재시작 뒤 기본값 그대로 접수해 MERGE_ONLY 3건(R20261218-083643-b2e1). 해결.
  2. 증상: 서버를 `--mergeguard.projects[…]` 인자로 띄우면 설정 파일의 프로젝트 목록 전체가 인자 쪽으로 바뀌어 권장 쌍이 사라진다. 조치: 추가 인자 없이 `server/bin/mergeguard start`로 띄운다. 해결.
  3. 화면 디자인 작업이 검증 도중에도 web/src를 고쳐 web 테스트 건수가 41, 52, 58로 바뀌었다. 조치: 수정이 끝났다는 알림 뒤 최종 코드로 다시 검증했다. 해결.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 변경 전(통합 3차): backend 80, runner 21, server 34, inputgen 37, web 27. 변경 후(통합 5차): backend 97, runner 26, server 52, inputgen 37, web 58 모두 통과. Docker 회귀는 통합 4차에서 공지 여덟 경우와 예약 일곱 경우가 이전 판정과 같았다. 확인하지 못한 내용: 수정안 채택 뒤 재검증 화면, 슬래시 명령 경로.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면: records/screens/2026-12-18-demo3-*.png, -final-*.png. 로그는 STATUS.md 통합 4차, 5차 항목의 경로. 배운 점: 여러 작업이 같은 폴더를 동시에 고칠 때는 폴더별 담당을 정하고, 검증은 수정이 멈춘 것을 확인한 뒤 최종 코드로 다시 해야 한다.
- 증거 파일 또는 커밋 ID, 실행 ID — R20261218-082003-bd94, -082141-c8b2, -083643-b2e1, -085851-cf5a, -090022-ac14. 스냅샷 해시는 위와 같다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-18 M4-EVAL-01 M4 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 개발에 쓰지 않은 브랜치 쌍 20건으로 세 방식(EXISTING, RANDOM, AI)을 같은 조건에서 비교한 기록이 없었다. 시험 실행(공개 저장소 3건)만 있었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code, Claude Fable 5.2 (claude-fable-5-2), claude.ai 프로젝트 스레드 "20건 독립 평가 실행하기". 실행 환경은 Claude 클라우드 컨테이너(4코어, OpenJDK 21, Docker 29.9.3, eclipse-temurin:21-jre@sha256:29a28010…). AI 입력은 사례마다 새 하위 에이전트(같은 모델) 20개가 만들었다.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 요청 원문: "너가 에이전트들 다 만들어서 목표까지 자동으로 다 진행해봐, 뭔가 막히는게 있으면 다 에이전트들로 해결하고, 모델은 그냥 다 페이블 5.2로 사용해서 진행, 만약 막힌다 싶으면 추론 단계 높여서 높음 이상으로 가도 됨". 입력 생성 요청문 20개는 증거 묶음의 work/요청문/eval-NN.md(prompts/generate.md 본문 + 평가 패키지의 materials 원문 + 허용된 diffs + input.schema.json). 정답·해설·기준 입력·이전 결과는 주지 않았다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 제품 코드 변경 없음(동결 스냅샷 MergeGuard-eval-snapshot.zip, sha256 be78fa5d…). AI가 만든 것: 사례당 입력 5개 제안 20묶음(work/제안/eval-NN.json, 고치지 않고 그대로 사용, SHA256SUMS 보관), 실행용 스크립트 scripts/mkprompts.py·run-stream.sh(제품 밖), 동결 기록 평가조건.md.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈).
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — (1) 첫 시도에서 20건 모두 1초 안에 종료. 로그의 NumberFormatException("20270105")으로 cases.csv 줄 끝 CR이 시드에 붙은 것을 확인하고 실행 스크립트에서 CR을 제거했다. (2) 두 번째 시도도 즉시 종료. NoSuchFileException으로 --csv 파일이 미리 있어야 함을 확인하고 머리글만 있는 파일을 만들었다. 두 번 모두 실행기는 돌지 않았고 기록된 행이 없다(로그 work/logs/attempt0-crlf, attempt1-nocsv). 해결. (3) 실행 중 Claude 작업 프로세스가 한 번 재시작됐으나 실행은 끊기지 않았다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `mergeguard-inputs batch --case eval-NN … --k 5 --seed 20270104+N --isolation docker --timeout-s 900` 20회(17:48~19:29 KST, 공지·예약 2개 병렬). `check-csv`: 점검 통과(60행). 추가 입력 200개(RANDOM 100, AI 100) 모두 실행, 형식 오류·중복·실행 실패 0, 미판정 0, 재실행 0. 채점(정답표를 가진 별도 스레드, `check-csv --labeled`와 `score`): 아래 표. 확인하지 못한 내용: 맥에서의 재현, 사람의 사례·판정 근거 검토.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 로그 work/logs/eval-NN.log, 묶음 기록 work/runs/eval/<묶음 ID>. 화면 캡처 없음. 배운 점: 사전 예상(공지는 무작위도 88.5%가 겹쳐 차이가 작을 것)과 달리 공지에서도 차이가 났다. 겹침만으로는 드러나지 않는 좁은 조건의 충돌이 사례에 들어 있었기 때문이다(채점 담당 설명). 예약은 무작위 입력이 한 건도 찾지 못했다.
- 증거 파일 또는 커밋 ID, 실행 ID — /mnt/project-files/eval-run/runs.csv (sha256 7b44c0b4263eb679fbe2c6ffa34e9d13f51ce015e311c47b829c4d54f087be0a), 평가조건.md, MergeGuard-eval-run-evidence.zip (sha256 5a205638978e38c8ef378cc4b6a92abfbcf2d6bcab90043253a25cd823b6a596). 실행 ID는 runs.csv의 run_id 열(B20261218-…).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

### 집계표 (채점 스레드 "독립 평가용 20건 만들기" 보고, 2026-12-18)

| 범위 | 방식 | 충돌: 발견/미탐/미판정 | 정상: 정상/오탐/미판정 | 실행 불가율 | 최초 재현 시간 중앙값(발견 건수) |
|---|---|---|---|---|---|
| 전체(충돌 10, 정상 10) | EXISTING | 0/10/0 | 10/0/0 | 해당 없음 | 없음(0건) |
| 전체 | RANDOM | 3/7/0 | 10/0/0 | 0.000 | 55,356ms (3건) |
| 전체 | AI | 10/0/0 | 10/0/0 | 0.000 | 68,622ms (10건) |
| 공지(5, 5) | EXISTING | 0/5/0 | 5/0/0 | 해당 없음 | 없음 |
| 공지 | RANDOM | 3/2/0 | 5/0/0 | 0.000 | 55,356ms (3건) |
| 공지 | AI | 5/0/0 | 5/0/0 | 0.000 | 131,832ms (5건) |
| 예약(5, 5) | EXISTING | 0/5/0 | 5/0/0 | 해당 없음 | 없음 |
| 예약 | RANDOM | 0/5/0 | 5/0/0 | 0.000 | 없음(0건) |
| 예약 | AI | 5/0/0 | 5/0/0 | 0.000 | 66,264ms (5건) |

- 미판정 0/20(세 방식 모두)이라 잠정치가 아니다. 목표(AI 발견 8건 이상, 오탐 1건 이하) 달성.
- 충돌 10건의 차이: AI만 발견 7, 무작위만 0, 둘 다 발견 3, 둘 다 놓침 0. 기존 테스트가 놓치고 다른 방식이 찾은 건 10.
- 같은 유효 입력 수 보조 결과는 위와 같다(유효 입력 수가 양쪽 모두 5).

### 보고서에 함께 적을 한계

- 브랜치 쌍 20건의 제한된 실험이다. 두 실험용 서비스(공지, 예약)에 한정된다.
- AI에는 사례별 변경 요약과 코드 차이를 줬고 무작위는 그 정보를 쓰지 않는다(설계상 같은 자료를 허용했지만 random-v1은 스키마 범위만 쓴다).
- 사례와 정답도 사람이 아니라 Claude(별도 격리 스레드)가 만들었고, 입력을 만든 것도 같은 모델이다. 사람이 만든 사례에서의 결과는 확인하지 않았다. 사례·판정 근거는 김수빈 검토 대기다.
- AI 생성 시간은 에이전트 안에서 잰 값(9~28초)이라 기동 대기는 빠져 있다. 최초 재현 시간은 클라우드 4코어에서 두 묶음을 병렬로 돌린 값이다.
- 발견 시간 중앙값은 AI가 더 길다. 원인은 따로 분석하지 않았다(AI 쪽에는 생성 시간 9~28초가 더해진다).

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

## 2026-12-18 AX-04 새 폴더 재현에서 나온 서버 결함 김수빈(요청)

- 해결하려던 문제 — 재현 확인과 통합 작업이 보고한 세 가지. (1) AI 없이 시작한 실행의 `GET /api/runs/{id}/ai`가 404라 화면 콘솔에 오류가 찍힘. (2) shop-lab 저장소를 만든 뒤에도 켜진 서버가 계속 사용할 수 없음으로 표시. (3) notice-overlap 입력 해시가 실행기 f7305d3b4680, 서버 1be1f5ffd1d2로 다름.
- 도구 및 확인 가능한 모델·버전 — Claude Code, 세션 설정상 Claude Fable 5.2.
- 실제로 반영한 변경 — `server/`와 문서만. backend, runner, inputgen은 그대로.
  1. AI 기록이 없는 실행은 본문 없는 204를 준다. 없는 실행은 그대로 404 `RUN_NOT_FOUND`. `AI_NOT_LINKED` 코드는 없앴다.
  2. 서버는 원래 프로젝트 목록과 브랜치를 요청마다 다시 읽는다(테스트로 확인, 코드 변경 없음). 계속 사용할 수 없음으로 남는 경우는 등록이 예전 절대 경로를 가리킬 때다. 이때 `register`를 다시 하면 "다른 저장소로 등록되어 있습니다"로 막히던 것을, 예전 경로에 저장소가 없으면 새 경로로 바꾸게 고쳤다. `doctor`가 등록된 경로를 보여 주고 안내 문구에 방법을 적었다.
  3. 의도한 차이다. 실행기는 받은 파일 바이트를, 서버는 공백을 뺀 JSON 바이트를 해시한다. 파이썬으로 다시 계산해 두 값을 모두 재현했다. `server/API.md`에 적고, 예시 응답의 해시를 서버 값으로 바로잡았다.
- 채택·수정·기각·검토 대기 — 검토 대기
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 오류와 해결 — (2)의 원인은 재현 폴더를 직접 보지 못해 추정이다. 근거: 새로고침 테스트는 코드 변경 없이 통과했고, 묶음에 들어간 `server/projects/shop-lab/project.json`이 이 맥의 절대 경로를 담고 있다.
- 테스트 — 변경 전 새 테스트 3건 중 2건 실패(55건 중), 변경 후 55건 통과. 증거 `server/evidence/2026-12-18-ax-server-fixes.log`. 확인하지 못한 것: 재시작한 실제 서버와 화면에서의 동작, 재현 폴더에서의 재확인.
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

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

## 2026-12-19 ADOPT-01 쇼핑몰 규칙 승인과 AI 수정안 채택 김수빈(요청)

- 해결하려던 문제 — 쇼핑몰 규칙 승인 1건과 Claude 수정안 채택 2건이 사람 결정으로 남아 있어 쇼핑몰 점검과 수정안 재검증을 돌릴 수 없었다.
- 주요 프롬프트 — 김수빈이 프로젝트 대화에서 "너가 허용해 허락함"(2026-12-19 00:19 KST)으로, MergeGuard 화면의 이 승인·채택 버튼을 Claude가 누르는 것을 허락했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥, playwright-core + Chrome(headless, reducedMotion reduce, Node 22.23.3. Node 18에서는 playwright-core가 실행을 거부함), 서버 PID 61712, 화면 http://localhost:5173.
- 실제로 반영한 변경 — 제품 소스와 문서 변경 없음. 화면 버튼으로 남긴 결정과 실행만 있다.

| 한 일 | 화면 조작 | 결과 |
|---|---|---|
| 규칙 승인 | shop-lab 프로젝트 화면 "규칙 승인" | PAYABLE_NOT_NEGATIVE adopted, via web, 2026-12-18T15:21:16Z. ruleVersion custom:shop-lab@6c6fe4294645 |
| 쇼핑몰 예제 점검 | 기본값(feature/coupon, feature/point, shop-example) 그대로 "점검 시작" | R20261218-152134-0f9a, 66.2초, 문제 없음(위반 0, O1 payable 5000). 팀 테스트 1/1, 2/2, 2/2, 3/3 |
| 공지 수정안 채택 | A20261218-080446-ee03 의 P4 "수정안 채택" 뒤 "고친 코드로 재검증" | 브랜치 mergeguard/fix-ee03-p4 ac6c37c. R20261218-152315-b56f(fixed-recheck), 63.8초, 수정본에서 해결됨. NOTICE_DUPLICATE S03, S04 2건 모두 resolvedInFixed, 새 위반 없음, 고친 결과 팀 테스트 4/4 |
| 예약 수정안 채택 | A20261218-084609-03c5 의 P5 "수정안 채택" 뒤 "고친 코드로 재검증" | 브랜치 mergeguard/fix-03c5-p5 dac8933. R20261218-152443-5870(fixed-recheck), 59.0초, 수정본에서 해결됨. BOOKING_OVERLAP, BOOKING_RESPONSE, BOOKING_STATE 3건 모두 resolvedInFixed, 새 위반 없음, 고친 결과 팀 테스트 9/9 |
| 쇼핑몰 시험 입력 | A20261218-084643-1aa5 의 P1 "이 상황으로 점검" | R20261218-152608-baf5, 64.9초, 규칙 위반 1건(병합본에서만 O1 payable -3000, 기대 0 이상). P1 결정은 서버가 "실행하면서 채택"으로 기록. P2는 실행하지 않음(검토 대기 그대로) |

- 실험 저장소 전후 비교 — 채택 전후 `git for-each-ref`를 비교했다. notice-lab 에 `refs/heads/mergeguard/fix-ee03-p4`(ac6c37c1c85a91393daba0c62235117d154c0157, 부모 32d6856 "MergeGuard merge for fix", 그 부모는 b478457 과 726f671) 하나, booking-lab 에 `refs/heads/mergeguard/fix-03c5-p5`(dac893372a8bd7c245f8135c399440e27ebbd068, 부모 e58faf5, 그 부모는 c59aa1d 와 452efa0) 하나만 늘었다. main, feature/*, fix/*, demo/* 의 커밋은 그대로다. shop-lab 은 변화 없음. 세 저장소 모두 HEAD 는 main, 작업 폴더 변경 0, 원격 없음.
- 제안과 실제의 차이
  1. 화면에 승인자 이름 칸이 없다. 화면은 `{"decision":"adopted","note":null}`만 보내고 기록은 `by: null, via: "web"`("채택함, 웹에서")으로 남는다. 누가 눌렀는지는 이 기록에만 있다: Claude 가 김수빈의 허락으로 눌렀고, 내용 검토는 검토 대기다.
  2. 쇼핑몰 기본 예시(10,000원에 쿠폰 3,000, 포인트 2,000)는 위반이 아니라 문제 없음이다. 위반은 AI 제안 입력 P1(20,000원에 쿠폰 15,000, 포인트 8,000)에서 나오고 값은 -3,000이다.
  3. 규칙을 승인한 직후 같은 화면의 "등록 상태 > 규칙" 줄은 "승인된 규칙이 없습니다"로 남고, 다시 열어야 "승인된 규칙 1개"가 된다(화면 결함, 고치지 않음).
- 오류와 해결 — 채택과 재검증은 로그인이나 유료 호출을 요구하지 않았다. 브라우저 콘솔 오류 0, 4xx·5xx 응답 0, 빈 화면 없음. 서버 로그 `server/evidence/2026-12-18-demo6-server.log`에 error, exception, warn 0건.
- 채택·수정·기각·검토 대기 — 규칙 1건과 수정안 2건은 채택(누른 것은 Claude, 김수빈 허락). 내용 검토는 검토 대기(김수빈). 설명 제안(공지 P3, 예약 P4)과 입력 제안의 채택·거절은 건드리지 않았다. (덧붙임 2026-12-30: 김수빈이 2026-12-28에 세 건의 요약 카드와 바뀐 줄을 보고 모두 유지를 골랐다. 이유는 적지 않았고 줄 단위 코드 검토는 아니다. `records/additions/2026-12-30-team-lead-confirmations.md` 5절.)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 김수빈이 대리 승인을 허락함. 규칙 문구와 수정안 코드를 김수빈이 직접 읽었는지는 확인하지 못했다.
- 확인하지 못한 것 — 수정 브랜치를 다른 입력(notice-overlap 8건, booking-overlap 기본 입력)으로 재검증하지 않았다. 재검증은 각 수정안이 연결된 실행(R20261218-084603-1a6d, R20261218-084643-4072)의 입력 하나로만 했다. 쇼핑몰은 수정안이 없어 fix/remaining-amount 재검증을 하지 않았다.
- 근거 — records/screens/2026-12-18-adopt-10 ~ adopt-17 (20장). 디스크 여유 3.3GB.
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 REALUSE-01 예제가 아닌 저장소에서 끝까지 쓰기 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 예제 저장소 밖의 프로젝트는 쓰기 어려웠다. 직접 써 보며 확인한 막힘은 다섯 가지다. (1) 저장소의 공통 조상에 MergeGuard용 컨트롤러(features, reset, 관측)를 넣어야 했고, 그것이 없는 연결 파일은 등록에서 거절됐다("featuresPath: /로 시작하는 앱 안의 경로여야 한다"). (2) Gradle Wrapper 프로젝트만 됐다. (3) 화면을 `npm run dev`로 따로 켜야 했고 Node 20 이상이 필요했다. (4) 네 버전을 다 돌리기 전에는 연결이 맞는지 알 방법이 없었다. (5) 등록 명령에 ID, 폴더, 연결 파일 경로를 매번 적어야 했다.
- 주요 프롬프트 원문 — 김수빈: "그러면 완전 실사용까지 가능하게 디벨롭하자"
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥, Docker(eclipse-temurin:21-jre), Node 22.23.3, Maven 3.9.9.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역
  - 시험 저장소 `lab/stockroom-src`, `lab/build-stockroom-lab.sh`: MergeGuard 코드가 전혀 없는 Spring Boot 재고 주문 서비스. 취소 기능(feature/cancel-order)과 확정 때 재고 차감(feature/deferred-stock)이 충돌 없이 합쳐진다. 합성 데이터만 쓴다.
  - 저장소 코드 변경 없는 연결(backend `Adapter`, runner `HttpProbe`·`CustomDomain`·`FourVersionRunner`): 기능 유무를 버전별 소스 파일 존재로 정하는 `features[{name, whenFile}]`, 선택이 된 `featuresPath`·`resetPath`, `readyPath`, `observe[].rowsAt`, `runTests`, `buildSeconds`.
  - Maven 지원: gradlew가 없고 pom.xml이 있으면 `mvnw`(없으면 `mvn`) `-q -B -Dmaven.test.failure.ignore=true package`, 산출물은 `target`에서 찾고 팀 테스트는 surefire 보고서에서 읽는다.
  - 연결 시험 `mergeguard try <ID> [브랜치]`(runner `Smoke`, server `Cli`): 한 브랜치만 빌드해 띄우고 예시 입력을 보내 요청별 응답과 관측 행을 보여 준다.
  - 등록 간소화(server `Cli`, `CustomProjects`): 저장소 폴더에서 `mergeguard register`만으로 등록(ID는 폴더 이름), 저장소 밖 연결 파일은 한 번만 알려 주면 됨, 점검 항목 "기능 구분"(어느 브랜치에도 없는 파일 경로를 알려 줌), Maven 저장소 인정.
  - 서버 하나로 화면까지(server `AppConfig`, `bin/mergeguard`): `start`가 화면을 빌드하고 서버가 `http://127.0.0.1:8080`에서 화면을 내보낸다. `GET /api/system`(API v1.3).
  - 화면(web): "프로젝트 추가"를 이 PC 경로가 채워진 3단계 안내로 바꿈, 등록 상태에 "기능 구분" 줄, 직접 등록한 프로젝트의 입력 요약(`customGist`).
  - 문서: `docs/QUICKSTART.md`, 플러그인 `setup` 안내(Claude가 컨트롤러와 브랜치 차이를 읽어 연결 파일을 쓰고 등록, 시험까지), `server/README.md`, `server/API.md`.
- 실제 사용 시험 (맥, Docker, 새 판 서버를 8081에 따로 띄움)

| 단계 | 한 일 | 결과 |
|---|---|---|
| 연결 시험 | `mergeguard-run try` feature/cancel-order | 빌드 13.7초, 실행 4.8초, 기능 CANCEL, 요청 모두 2xx, "연결이 동작합니다" |
| 등록 | `mergeguard register ../../MergeGuard-lab/stockroom --adapter …` | ID stockroom으로 등록, 규칙 외 점검 모두 정상 |
| 규칙 | MCP `draft_rules`로 초안 2개, 화면에서 승인 | STOCK_NOT_ABOVE_RECEIVED(each products.stock <= 입력 $stock), STOCK_NOT_NEGATIVE |
| 분석과 입력 | `start_analysis`, `submit_analysis`, `propose_inputs` | A20261218-161226-61de, 인용 코드 모두 "실제와 일치", 입력 P1~P3 유효 |
| 점검 | P1(확정 전 주문을 취소) 실행 | R20261218-161256-e1c7, 56.2초, 규칙 위반 1건. 병합본에서만 P1 재고 16(기대 10 이하). 팀 테스트 BASE 2/2, A 4/4, B 3/3, 병합본 3/5 |
| 원인과 수정안 | `explain_result`(P4), `propose_fix`(P5: 확정된 주문만 재고 복원, 테스트 추가) | 근거 확인 통과 |
| 채택과 재검증 | 화면에서 P5 채택, 고친 코드로 재검증 | 브랜치 mergeguard/fix-61de-p5(6c5ef79). R20261218-161447-f83f, 85.5초, 수정본에서 해결됨 |
| Maven | 같은 서비스를 Spring Boot 3.5.16 Maven 저장소로 만들어 `try`와 네 버전 실행 | 빌드 `mvn -q -B … package` 약 3초, R20261218-162410-af7c, 29초, 같은 위반(MERGE_ONLY, 재고 16) |

- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 실제로 쓸 수 있는 수준까지 개발한다는 방향은 김수빈이 정했다(12/19, `records/additions/2026-12-30-team-lead-confirmations.md` 3절). 코드를 줄 단위로 검토한 기록은 없다. 시험 프로젝트 stockroom의 규칙 승인 2건과 수정안 채택 1건은 Claude가 흐름 확인을 위해 화면에서 눌렀다(기록은 `via: web`). 김수빈의 사전 허락은 없었고, Claude가 만든 합성 시험 프로젝트에 한정했다. 사람의 검토로 세지 않는다. 기존 세 예제의 결정 기록은 건드리지 않았다.
- 제안과 실제의 차이
  1. `/mergeguard:setup`, `/mergeguard:check` 슬래시 명령을 별도 Claude Code 세션에서 돌리지는 못했다. 같은 MCP 도구를 Claude가 직접 불러 같은 순서를 밟았다.
  2. 입력 제안 P2, P3은 실행하지 않았다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. Maven 저장소의 병합본이 BUILD_FAILED로 끝났다(R20261218-162318-c624). 원인: 병합본에서 팀 테스트 2건이 실패하면 Maven은 jar를 만들지 않는다. Gradle은 `--continue`로 jar를 만든다. `-Dmaven.test.failure.ignore=true`를 더해 테스트 실패는 기록하고 jar는 만들게 했다. 다시 실행해 위반을 확인. 해결.
  2. "프로젝트 추가" 안내에서 복사 버튼이 줄바꿈된 명령 글자를 가렸고, 안내를 펼치면 왼쪽 "최근 점검" 그림이 세로로 늘어났다. 스타일을 고치고 화면에서 다시 확인. 해결.
- 평가 스냅샷에 미치는 영향 — backend와 runner의 소스가 평가 스냅샷(2026-12-18 17:29 KST, sha256 be78fa5d…) 이후 처음 바뀌었다. 바뀐 범위는 직접 등록한 프로젝트(custom 도메인)의 연결 파일 해석, 빌드 명령 선택, 준비 확인, 관측 읽기다. 공지·예약은 빌드 명령, 실행 순서, run.json 모양, 판정 코드가 그대로다. 팀 테스트 집계는 속성 이름으로 읽게 바꿨고 Gradle 보고서에서의 결과는 같다. 20건 평가 결과(공지·예약만)는 다시 돌리지 않았고 스냅샷 기준 그대로다. 회귀 확인은 아래 STATUS 절.
- 근거 — `server/evidence/2026-12-19-realuse-server.log`, `server/evidence/2026-12-19-realuse-maven-run.log`, `runner/evidence/2026-12-19-realuse-verify-*.log`, 각 모듈 `evidence/2026-12-19-realuse-*-test.log`, `records/screens/2026-12-19-realuse-*.png`(5장), 서버 기록 `server/data/analyses/A20261218-161226-61de`.
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 REALUSE-02 로그인과 DB가 필요한 앱 김수빈(요청)

- 해결하려던 문제 — REALUSE-01 뒤에 남은 공백 세 가지 중 둘: 로그인 헤더가 필요한 API를 부를 수 없었고, 외부 DB가 있어야 켜지는 앱을 띄울 수 없었다. 조율 담당이 영향이 큰 순서로 이어 가라고 전했다(김수빈의 "완전 실사용까지 가능하게 디벨롭하자" 범위 안).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥, Docker(eclipse-temurin:21-jre, 이 맥에 이미 있던 postgres:16-alpine), Maven 3.9.9.
- 실제로 반영한 변경
  - 연결 파일(backend `Adapter`): `headers`(공통 헤더), `steps[].headers`, `steps[].save`(응답 JSON의 값을 꺼내 둠), 경로 `{saved.이름}`·본문 `"$saved.이름"`·헤더에서 사용, `env`(앱 환경변수), `services[]`(함께 띄울 컨테이너: name, image, env, port). 저장 전에 쓰는 값, 요청을 깨뜨리는 헤더(Host 등), JVM을 바꾸는 환경변수(JAVA_TOOL_OPTIONS 등), 형식에 안 맞는 이미지 이름은 등록에서 거절한다.
  - 요청 전송(runner `HttpProbe`): 헤더 전송, 저장 값 치환, 세션 쿠키 유지. 저장한 값은 실행 기록(steps)에 남기지 않고 자리표시 그대로 적는다. 401·403이면 무엇을 볼지 알려 준다.
  - 격리 실행(runner `Isolation`, `ProbeCall`, `CustomDomain`): 서비스가 있으면 `docker network create --internal`로 바깥으로 나가지 못하는 전용 네트워크를 만들고 서비스 컨테이너(`--pull never`)와 앱을 함께 둔다. 포트가 열릴 때까지 기다린 뒤 앱을 켜고, 끝나면 서비스 로그를 `service-<이름>.log`로 남기고 컨테이너와 네트워크를 지운다. 서비스가 없으면 전과 같이 `--network none`이다.
  - 등록 점검(server `CustomProjects`): "함께 띄울 서비스" 줄. 이 PC에 없는 이미지를 알려 준다. 화면 라벨 추가(web `ProjectScreen`).
  - 문서: `docs/QUICKSTART.md`(로그인, DB 절과 막혔을 때 표), 플러그인 `setup` 안내, 예시 `lab/stockroom-src/mergeguard/adapter-auth-db.json`.
- 실제 사용 시험 — 재고 주문 서비스의 Maven 판에 로그인(POST /login 이 토큰을 주고 /api 는 Bearer 토큰 필요)과 Postgres(H2 제거)를 넣은 변형을 임시 폴더에 만들었다. `try`: 빌드 3.9초, 실행 7.0초, 로그인 200 뒤 요청 모두 2xx. 네 버전 실행 R20261218-164255-2a01: 51초, 같은 위반(MERGE_ONLY, P1 재고 16, 기대 10 이하). 실행 뒤 남은 컨테이너와 네트워크 없음. 실행 기록에서 토큰과 비밀번호 문자열은 연결 파일 사본(시험용 값)에만 있다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 제안과 실제의 차이
  1. 세 번째 공백(화면을 처음부터 설치해 빌드하는 경로)은 하지 못했다. 디스크 여유가 2GB 아래(1.66GB)로 내려가 멈췄다. 다른 작업의 실행이 같은 시간에 돌고 있었고 Docker 데이터 파일이 7.1GB다.
  2. 이 변경을 담은 서버 jar와 화면을 다시 빌드하지 않았다. 8081의 새 판은 REALUSE-01 시점 빌드라 "함께 띄울 서비스" 점검 줄이 없다. 실행기 설치본(`runner/build/install`)은 새 코드다.
  3. web 테스트와 inputgen 테스트는 이 변경 뒤 다시 돌리지 않았다(web은 라벨 한 줄, inputgen은 변경 없음).
  4. MySQL, 세션 쿠키 로그인은 실제 앱으로 확인하지 않았다(쿠키는 가짜 서버 테스트만). 반복 단계에서 항목마다 다른 값을 저장해 쓰는 것은 지원하지 않는다(마지막 값만 남는다).
- 평가 스냅샷에 미치는 영향 — 공지·예약이 쓰는 격리 실행 코드(`Isolation.Docker`)의 명령 조립이 바뀌었다. 서비스가 없을 때의 명령 인자는 전과 같다. 변경 뒤 공지 notice-overlap(중복 8명)과 예약 booking-overlap(위반 3건)을 다시 돌려 버전별 상태, 팀 테스트, 판정이 전과 같음을 확인했다(`runner/evidence/2026-12-19-realuse2-*.log`). 전체 15경우 회귀는 이 변경 뒤에는 디스크 때문에 다시 돌리지 않았다.
- 근거 — `server/evidence/2026-12-19-realuse-auth-db-run.log`, `runner/evidence/2026-12-19-realuse2-notice-overlap.log`, `…-booking-overlap.log`. 테스트: backend 111, runner 34, server 65 통과(build/test-results 집계).
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 INTEG-05 실사용 판 검증과 시연 교체 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 실사용 연결 1, 2(REALUSE-01, 02) 뒤의 최종 코드로는 전체 테스트와 Docker 회귀 15경우를 한 번에 돌린 적이 없었다(REALUSE-02가 디스크 부족으로 멈춤). 시연 주소 8080과 5173에는 옛 판이, 8081에는 실사용 연결 1 시점 빌드가 떠 있어 최종 코드와 시연이 달랐다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션과 그 세션이 맡긴 기록 작업. 실행은 김수빈 맥(OpenJDK 21.0.8, Docker, Node 22).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고". 작업 범위는 조율 세션이 전했다(검증, 시연 교체, 기록, 제출 묶음 초안 재작성. 제출과 외부 전송은 하지 않음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 한 일: 전 모듈 테스트 재실행, 평가 스냅샷과 현재 소스의 파일 비교, Docker 회귀 15경우 재실행과 12/18 기록 대조, 시연 프로세스 교체(8080 한 주소), 화면 확인 실행 2건, 디스크 정리 후보 조사, 기록 추가.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부
  1. 증상: 01:41에 시작한 `runner/verify-m2.sh`의 2번 경우(재실행)가 `NoClassDefFoundError: mergeguard/runner/Domain$Judged`로 멈췄다. 원인 확인: 같은 시간에 다른 작업이 runner jar를 다시 빌드하고 있었다(설치본의 클래스가 실행 도중 바뀜). 조치: 코드는 고치지 않았고 빌드가 끝난 뒤 02:02에 다시 돌렸다. 8경우 모두 오류 없이 끝나 재현되지 않았다. 해결(실행 순서 문제).
  2. 디스크 정리는 허용 범위의 후보 합계가 약 70MB라 지우지 않았다. 여유는 2.6GB 안팎으로 기준 2GB를 겨우 넘는다. 미해결(김수빈 판단 필요).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew test`(backend 111, runner 34, server 65, inputgen 37)와 web `npm test`(64) 통과, 합계 311건, 실패 0. Docker 회귀는 공지 8경우와 예약 7경우의 버전별 실행 상태, 팀 테스트, 관측 수, 판정, 종료 코드 줄이 2026-12-18 맥 기록과 차이 0줄이다. 비교 기준은 변경 전에 남긴 12/18 로그이고, 테스트 기대값이나 비교 기준을 이번 관측값에서 베껴 만들지 않았다. 평가 스냅샷 대비 판정 코드, 공지·예약 도메인과 프로브, inputgen은 같고 공통 실행 경로(`FourVersionRunner`, `Domain` 훅, `Isolation`, `ProbeCall`, `HttpProbe`, `Main`)와 `CustomDomain`, backend `custom/Adapter`가 달라졌다. 확인하지 못한 내용: `/mergeguard:check` 슬래시 명령 경로, 확장판 기준 새 폴더 재현, 20건 평가의 현재 코드 재실행(스냅샷 기준 결과를 그대로 쓴다).
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면: records/screens/2026-12-19-realuse-swap-*.png(12장). 로그: 각 모듈 evidence/2026-12-19-<모듈>-mac-realuse2-final.log, runner/evidence/2026-12-19-m2-docker-mac-realuse2-final.log, 2026-12-19-booking-docker-mac-realuse2-final.log, 실패한 01:41 실행은 runner/evidence/2026-12-19-m2-docker-mac-realuse.log, 시연 서버는 server/evidence/2026-12-19-demo7-server.log. 배운 점: 설치본을 쓰는 긴 실행과 같은 모듈의 재빌드가 겹치면 판정과 무관한 클래스 로딩 오류가 난다. 회귀는 빌드가 멈춘 것을 확인한 뒤 돌린다.
- 증거 파일 또는 커밋 ID, 실행 ID — 화면 확인 R20261218-165727-af71(공지, 위반 8건 MERGE_ONLY), R20261218-165840-b1e8(예약, 위반 3건 MERGE_ONLY). 시연 서버 시작 2026-12-19 01:56:25 KST(기록 시점 PID 81497, 8080). 종료한 프로세스: 옛 서버 61712(8080), 옛 화면 62506(5173), 임시 판 23765(8081).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-19 REALUSE-03 새 폴더에서 처음부터 따라 하기 김수빈(요청)

- 해결하려던 문제 — 화면을 처음부터 설치해 빌드하는 경로와, 안내 문서만 보고 예제 밖 저장소를 끝까지 쓰는 경로가 확인되지 않았다(조율 담당 전달, 김수빈의 "완전 실사용까지 가능하게 디벨롭하자" 범위).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥, Docker, 기본 node 18(스크립트가 nvm의 22.23.3을 찾아 씀).
- 한 일 (맥의 빈 임시 폴더, 소스만 복사: build, node_modules, dist, 서버 데이터와 등록, 기록 제외 3.3MB. 서버는 8090과 그 폴더 안의 데이터 사용)

| 단계 | 명령 | 결과 |
|---|---|---|
| 시험 저장소 | `lab/build-stockroom-lab.sh ../MergeGuard-lab/stockroom` | 커밋 3a48117, 16d78fe, 609504c (기록과 같음) |
| 시작 | `server/bin/mergeguard start --server.port=8090` | 실행기, 서버, 화면(`npm ci`부터)을 빌드하고 켜짐. `/` 200, `/api/system` 정상 |
| 등록 | `server/bin/mergeguard register stockroom … --adapter …` | 규칙 외 점검 모두 정상 |
| 연결 시험 | `server/bin/mergeguard try stockroom feature/cancel-order` | 빌드 20.6초, 실행 4.6초, 요청 모두 2xx, 합계 34초 |
| 규칙 | `mergeguard draft-rule stockroom rules.json` 뒤 화면에서 승인 | 초안 1건, 승인 뒤 판정에 쓰임 |
| 점검 | `mergeguard check stockroom feature/cancel-order feature/deferred-stock` | R20261218-173004-62ec, 위반 1건(P1 재고 16, 기대 10 이하, 합친 결과에서만), 종료 코드 1, 약 1분 |
| 문제 없는 입력 | 같은 명령에 `--input`(취소 없이 확정만) | R20261218-173104-16b0, 문제 없음, 종료 코드 0 |

- 따라 하다 막힌 곳과 고친 것
  1. Claude Code 플러그인 없이는 규칙 초안을 넣을 방법이 없었다(초안은 MCP 도구로만 들어갔다). `mergeguard draft-rule <id> <파일>`을 더했다. 승인 절차는 그대로다.
  2. 화면이나 Claude Code 없이 점검을 시작할 방법이 없었다. `mergeguard check <id> <A> <B> [--input 파일]`을 더했다. 켜져 있는 서버의 `POST /api/runs`를 부르고 끝날 때까지 기다린다. 종료 코드: 문제 없음 0, 위반 1, Git 충돌 2, 판정 보류와 시작 실패 3.
  3. 인자 없이 `mergeguard`를 치면 도움말 대신 `sed: server/bin/mergeguard: No such file or directory`가 나왔다(스크립트가 폴더를 옮긴 뒤 상대 경로로 자기 자신을 읽음). 고쳤고 새 명령 두 줄을 도움말에 넣었다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음. 임시 서버의 규칙 승인 1건은 Claude가 화면에서 눌렀다(임시 폴더와 함께 지움).
- 제안과 실제의 차이 — `npm ci`는 이 맥의 npm 캐시와 네트워크가 있는 상태였다. 네트워크가 없는 PC, Windows는 미확인. 플러그인 설치와 슬래시 명령은 이번에도 실행하지 못했다.
- 평가 스냅샷에 미치는 영향 — 이번 구간은 server와 문서만 바꿨다. backend, runner, inputgen, web 소스 변경 없음.
- 근거 — server 테스트 68건 통과(65에서 3건 추가: 규칙 초안 넣기, 서버 꺼짐, 터미널 점검). 임시 폴더는 확인 뒤 지웠다(임시 서버 8090 종료).
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 INTEG-06 실사용 연결 3 판 재검증과 시연 재시작 김수빈(요청)

- 해결하려던 문제와 기존 동작 — REALUSE-03이 server의 터미널 명령(`draft-rule`, `check`)과 테스트 3건을 더한 뒤로 전 모듈 테스트를 한 번에 돌린 적이 없었고, 8080의 서버 jar는 그 변경 전 빌드라 새 명령이 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 실행은 김수빈 맥(Java 21, Docker, Node 22.23.3). 화면 캡처는 web의 playwright-core와 맥의 Chrome(headless).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고". 작업 범위는 조율 세션이 전했다(바뀐 파일 확인, 테스트 재실행, 8080 재시작, 화면 점검 2건, 기록과 복사. 소스와 submission/ 수정, 제출, 외부 전송, 제출 묶음 작성은 하지 않음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 한 일: 02:16 이후 바뀐 파일 나열, runner 설치본과 네 모듈 소스가 통합 9차 Docker 회귀 때와 같은지 확인, 전 모듈 테스트 재실행, 8080 서버 종료와 현재 소스 빌드로 재시작, 화면 점검 실행 2건, 기록 추가.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류는 없었다. 작업 중 하나: 파일 시각을 뽑는 명령이 이 맥의 PATH에 먼저 잡힌 GNU `stat`으로 실행돼 형식 오류가 났다. `/usr/bin/stat`으로 바꿔 다시 실행했다. 해결.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew --no-daemon cleanTest test`: backend 111, runner 34, inputgen 37, server 68. web `npm test` 64. 합계 314건, 실패 0(건수는 build/test-results의 XML과 vitest 출력에서 셈). Docker 회귀 15경우는 다시 돌리지 않았다. 근거: backend, runner, inputgen, web 소스에 02:02 이후 바뀐 파일이 없고, runner 설치본의 jar와 스크립트가 01:42:34 그대로이며 이번 작업 앞뒤 SHA-256이 같다(runner jar a12af295…, backend jar 87e3a753…, 스크립트 223c925b…). 화면 점검의 기대값은 12/18 기록(공지 MERGE_ONLY 8건, 예약 MERGE_ONLY 3건)이고 이번 관측과 같았다. 확인하지 못한 내용: 8080 서버를 상대로 한 `mergeguard check`, `draft-rule` 직접 실행, `/mergeguard:check` 슬래시 명령, web 재빌드(소스가 바뀌지 않아 01:55 빌드를 씀), submission/ 문서 내용 대조.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면: records/screens/2026-12-19-realuse3-*.png(7장: 홈, 공지 실행 중과 결과, 예약 실행 중과 결과, 공지 분석, 재고 주문 프로젝트). 로그: 각 모듈 evidence/2026-12-19-<모듈>-mac-realuse3-final.log, 시연 서버 server/evidence/2026-12-19-demo8-server.log(이전 서버의 종료 기록은 2026-12-19-demo7-server.log 끝). 배운 점: 회귀를 다시 돌릴지는 설치본의 해시와 소스 시각으로 먼저 가른다. 서버 쪽 명령만 바뀐 변경은 실행기 회귀 없이 테스트와 화면 확인으로 닫을 수 있다.
- 증거 파일 또는 커밋 ID, 실행 ID — 화면 점검 R20261218-173618-0988(공지 notice-overlap, 위반 8건 MERGE_ONLY, 47.7초), R20261218-173730-581b(예약 booking-overlap, 위반 3건 MERGE_ONLY, 49.2초). 종료한 프로세스: 81497(8080, 01:56:25 시작, 02:35:44 정상 종료). 새 서버: PID 44460, 02:35:44 시작, `http://127.0.0.1:8080`, jar 21,680,364바이트.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-19 REALUSE-04 서버가 만든 ID 이어 쓰기와 빌드 함께 돌리기 김수빈(요청)

- 해결하려던 문제 — (1) 주문을 만들면 서버가 번호를 정하는 흔한 API에서, 반복 요청마다 받은 번호를 뒤 요청이 쓸 방법이 없었다(REALUSE-02의 save는 이름 하나에 값 하나). (2) 네 버전을 차례로 빌드해 점검이 느렸다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥, Docker.
- 제안과 채택한 내용
  1. 연결 파일 `steps[].saveKey`(예 `"$item.ref"`): 반복 단계에서 응답 값을 항목별로 저장한다. 뒤 단계는 `{saved.orderId[item]}`, `"$saved.orderId[item.ref]"`로 고른다. 열쇠는 입력값에서 오고 영문·숫자·`_.-` 64자 이하만 받는다. 열쇠 없이 저장한 값과 섞어 쓰면 연결 파일 검사에서 알려 준다.
  2. 연결 파일 `buildParallel`(1~4, 직접 등록한 프로젝트의 기본 2): 복제와 빌드만 미리 함께 돌린다. 앱 실행, 요청, 관측은 그대로 한 버전씩 순서대로다. 공지·예약 도메인은 1로 고정이라 이전과 같은 순서로 돈다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 제안과 실제의 차이 — 실제 앱에서 서버가 만든 ID를 이어 쓰는 흐름은 가짜 HTTP 서버 테스트로만 확인했다(stockroom은 입력이 ID를 정한다). 함께 빌드할 때 메모리가 작은 PC의 동작은 미확인.
- 평가 스냅샷에 미치는 영향 — backend(`custom/Adapter.java`)와 runner(`FourVersionRunner`, `Domain`, `CustomDomain`)를 바꿨다. 판정 코드는 바꾸지 않았고, 공지·예약은 빌드 순서와 명령이 그대로다. 20건 평가 수치는 고정 스냅샷 기준이며 다시 돌리지 않았다.
- 근거
  - 테스트: backend 113(+2), runner 35(+1), server 68, inputgen 37 통과. web은 바꾸지 않아 다시 돌리지 않았다(64). 합계 317.
  - stockroom(Docker) 같은 입력: 순서대로 55초, 2개씩 31초. 둘 다 VIOLATION, MERGE_ONLY STOCK_NOT_ABOVE_RECEIVED P1(기대 stock <= 10, 실제 16), 종료 코드 1. `runner/evidence/2026-12-19-realuse4-stockroom-{sequential,parallel}.log`
  - Docker 회귀: 공지 8경우, 예약 7경우를 다시 돌려 버전별 상태, 판정, 종료 코드 줄을 REALUSE-01 때의 로그와 실행 ID만 가리고 비교해 차이 0줄(66줄, 67줄). `runner/evidence/2026-12-19-realuse4-verify-{m2,booking}.log`. 첫 시도는 임시 폴더에 입력 폴더 연결이 빠져 15경우 모두 시작 전에 실패했고 무효로 버렸다.
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 INTEG-07 실사용 연결 4 판 재검증과 시연 재시작 김수빈(요청)

- 해결하려던 문제와 기존 동작 — REALUSE-04가 backend `custom/Adapter`와 runner 공통 실행 경로(`FourVersionRunner`, `Domain`)와 `CustomDomain`을 바꾼 뒤로 통합 담당이 전 모듈 테스트와 회귀를 독립적으로 돌린 적이 없었고, 8080의 서버 jar는 이전 backend를 담아 `saveKey`, `buildParallel`이 든 연결 파일을 거절했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 실행은 김수빈 맥(Java 21, Docker 28.3.2, Node 22.23.3). 화면 캡처는 web의 playwright-core와 맥의 Chrome(headless).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고". 작업 범위는 조율 세션이 전했다(바뀐 파일 확인, 스냅샷 대비 비교, 테스트 재실행, Docker 회귀 재실행과 대조, 8080 재시작, 화면 점검 2건, 기록과 복사. 소스와 submission/ 수정, 제출, 외부 전송, 제출 묶음 작성은 하지 않음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 한 일: 02:36 이후 바뀐 파일 나열, 평가 스냅샷과 현재 소스 비교, 전 모듈 테스트 재실행, Docker 회귀 15경우 재실행과 12/18 기록 대조, REALUSE-04가 남긴 회귀 로그 2개의 대조, 8080 서버 종료와 현재 소스 빌드로 재시작, 화면 점검 실행 2건, 기록 추가.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류는 없었다. 작업 중 둘: (1) 로그 비교 명령을 zsh에서 짰다가 단어가 나뉘지 않아 파일을 못 찾았다. bash 스크립트로 옮겨 다시 실행했다. 해결. (2) 회귀를 돌린 배경 작업이 종료 코드 1로 끝났다. 두 검증 스크립트는 모두 0으로 끝났고, 1은 맨 끝에 붙인 `tail -3 <파일 2개>`가 이 맥의 tail에서 거절된 것이다(로그의 `script-exit=0` 두 줄로 확인). 결과에 영향 없음.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew --no-daemon cleanTest test`: backend 113, runner 35, inputgen 37, server 68. web `npm test` 64. 합계 317건, 실패 0(건수는 build/test-results의 XML과 vitest 출력에서 셈). Docker 회귀는 다시 돌렸다. 근거: 공지·예약도 지나가는 `FourVersionRunner`, `Domain`이 통합 9차 회귀 뒤 바뀌었고 runner 설치본 해시가 달라졌다(runner jar a12af295… → ac2a2c79…, backend jar 87e3a753… → d2a412f6…). 공지 8경우와 예약 7경우 모두 종료 코드 0, 12/18 맥 기록과 실행 ID와 실험 저장소 경로 앞부분만 가린 로그 전체 비교에서 공지 148줄, 예약 141줄 차이 0줄. REALUSE-04가 남긴 `2026-12-19-realuse4-verify-m2.log`, `-verify-booking.log`도 같은 비교에서 차이 0줄(로그 대조만 함). 비교 기준은 변경 전에 남긴 12/18 로그이고 이번 관측값에서 기준을 만들지 않았다. 평가 스냅샷 대비 판정 코드(backend verdict, notice, booking), `NoticeDomain`, `BookingDomain`, `NoticeProbe`, `BookingProbe`, inputgen은 바이트 단위로 같다. 화면 점검의 기대값은 12/18 기록(공지 MERGE_ONLY 8건, 예약 MERGE_ONLY 3건)이고 이번 관측과 같았다. 확인하지 못한 내용: `saveKey`, `buildParallel`이 든 연결 파일의 8080 등록, 직접 등록 프로젝트 점검, 8080 상대 `mergeguard check`·`draft-rule`, `/mergeguard:check` 슬래시 명령, web 재빌드(소스가 바뀌지 않아 01:55 빌드를 씀), submission/ 문서 내용 대조, 20건 평가의 현재 코드 재실행.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면: records/screens/2026-12-19-realuse4-*.png(7장). 로그: 각 모듈 evidence/2026-12-19-<모듈>-mac-realuse4-final.log, runner/evidence/2026-12-19-m2-docker-mac-realuse4-final.log, 2026-12-19-booking-docker-mac-realuse4-final.log, 시연 서버 server/evidence/2026-12-19-demo9-server.log(이전 서버의 종료 기록은 2026-12-19-demo8-server.log 끝). 배운 점: 공통 실행 경로가 바뀌면 그 작업이 남긴 회귀 로그가 있어도 통합 담당이 설치본 해시를 적고 따로 한 번 돌린다. 두 결과가 같은 기준 로그와 각각 일치하면 근거가 둘이 된다.
- 증거 파일 또는 커밋 ID, 실행 ID — 화면 점검 R20261218-181443-3ebe(공지 notice-overlap, 위반 8건 MERGE_ONLY, 53.7초), R20261218-181543-145d(예약 booking-overlap, 위반 3건 MERGE_ONLY, 49.0초). 회귀 실행 ID는 로그 안(공지 첫 실행 03:01:37, 예약 첫 실행 03:07:52 KST). 종료한 프로세스: 44460(8080, 02:35:44 시작, 03:14:22 정상 종료). 새 서버: PID 6526, 03:14:24 시작, `http://127.0.0.1:8080`, jar 21,682,118바이트(SHA-256 84d2a143…).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-19 REALUSE-05 터미널과 화면 문구 다듬기 김수빈(요청)

- 해결하려던 문제 — 현재 빌드를 따로 띄워 확인하다 본 세 가지(조율 담당이 한 구간으로 묶어 달라고 전달). (1) `mergeguard check` 진행 줄이 `BASE:finished` 같은 서버 상태 이름을 그대로 냈고, 빌드를 함께 돌리면 아직 실행 전인 버전이 finished(화면에서는 "끝남(관측 없음)")로 보였다. (2) 규칙이 없을 때의 안내가 `/mergeguard:rules`만 말했다. (3) 터미널에서 직접 넣은 규칙 초안도 화면이 "Claude가 초안을 쓰고"라고 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2).
- 채택한 내용
  1. 서버의 진행 추정: 버전 폴더가 있다는 것만으로 앞 버전을 finished로 보지 않고, 뒤 버전에 관측 기록이 생겼을 때만 그렇게 본다(`RunService.progress`). API의 값 종류는 그대로다. 터미널 진행 줄은 "BASE 관측 완료 | A 빌드·실행 중 | B 대기"처럼 쓴다.
  2. 규칙 없음 안내(등록 점검, 점검 시작 거절)에 `mergeguard draft-rule`을 함께 적었다.
  3. 화면의 규칙 설명을 "초안은 Claude가 쓰거나 직접 써 넣을 수 있고, 사람이 승인한 규칙만 판정에 씁니다"로 바꾸고, 규칙마다 초안 출처를 보인다(직접 작성 또는 Claude Code와 모델).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 제안과 실제의 차이 — 한 버전이 빌드에 실패한 직후 다음 버전이 관측을 남기기 전까지는 그 버전이 잠깐 "빌드·실행 중"으로 보인다(끝나면 실행 기록의 상태로 바뀐다). 실제 서버를 띄워 화면으로 다시 보지는 않았다(테스트로 확인).
- 평가 스냅샷에 미치는 영향 — server와 web만 바꿨다. backend, runner, inputgen 변경 없음.
- 근거 — server 69건(+1), web 65건(+1) 통과, 타입 검사 통과. 합계 319(backend 113, runner 35, inputgen 37은 미변경이라 다시 돌리지 않음).
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 INTEG-08 실사용 연결 5 판 재검증과 시연 재시작 김수빈(요청)

- 해결하려던 문제와 기존 동작 — REALUSE-05가 server(`Cli`, `RunService`, `CustomProjects`)와 web(`ProjectScreen`)을 바꾼 뒤로 통합 담당이 전 모듈 테스트를 독립적으로 돌린 적이 없었고, 8080의 서버 jar와 `web/dist`는 이전 빌드라 바뀐 문구와 진행 추정이 시연 화면에 없었다. 바뀐 화면을 실제 서버에서 본 사람도 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 실행은 김수빈 맥(Java 21, Docker, Node 22.23.3). 화면 캡처는 web의 playwright-core와 맥의 Chrome(headless).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고". 작업 범위는 조율 세션이 전했다(바뀐 파일 확인, 실행기 동일 여부 확인, 테스트 재실행, 8080 재시작, 화면 점검 2건, 프로젝트 화면 눈으로 확인, 기록과 복사. 소스와 submission/ 수정, 제출, 외부 전송, 제출 묶음 작성은 하지 않음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 소스와 submission/ 문서를 고치지 않았다. 한 일: 03:22 이후 바뀐 파일 나열, runner 설치본 해시 대조, 전 모듈 테스트 재실행, 8080 서버 종료와 현재 소스 빌드(서버 jar, 화면)로 재시작, 화면 점검 실행 2건과 진행 표시 관찰, 프로젝트 화면과 등록 안내 캡처를 열어 확인, 기록 추가.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류는 없었다. 작업 중 셋: (1) 파일 시각을 보는 명령이 이 맥의 PATH에서 GNU stat으로 잡혀 실패했다. `/usr/bin/stat`으로 다시 실행했다. 해결. (2) 프로젝트 화면 캡처 스크립트에서 요청 실패(ERR_ABORTED) 7건이 적혔다. 스크립트가 페이지를 연 직후 새로고침해 진행 중이던 요청을 끊은 것이고 4xx·5xx 응답은 없었다(점검 실행 중에는 0건). 제품 문제로 보지 않는다. (3) 전체 페이지 캡처에서 브랜치 그림이 첫 마디만 보였다. 같은 화면을 7초 뒤 보이는 영역만 찍으니 온전했다(통합 11차 캡처도 같은 모양). 캡처 시점 문제로 판단. 실행 중 화면의 글자 잘림("관측 완료 · 판정 대")은 같은 원인으로 추정만 한다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew --no-daemon cleanTest test`: backend 113, runner 35, inputgen 37, server 69. web `npm test` 65. 합계 319건, 실패 0, 오류 0, 건너뜀 0(건수는 build/test-results의 XML과 vitest 출력에서 셈). Docker 회귀는 다시 돌리지 않았다. 근거: backend, runner, inputgen에서 통합 11차 회귀(03:01~03:14) 뒤 바뀐 파일이 없고, runner 설치본의 jar 2개와 실행 스크립트 2개가 02:43:22 그대로이며 SHA-256이 통합 11차 기록(runner jar ac2a2c79…, backend jar d2a412f6…)과 같고 이번 테스트와 재시작 뒤에도 같다. 화면 점검의 기대값은 12/18 기록(공지 MERGE_ONLY 8건, 예약 MERGE_ONLY 3건)이고 이번 관측과 같았다. 확인하지 못한 내용: "직접 작성(터미널에서 넣음)" 표시와 서버의 규칙 없음 안내를 실제 화면에서 보는 것(8080에 해당 자료 없음), 직접 등록 프로젝트의 진행 표시, 8080 상대 `mergeguard check`·`draft-rule`, `/mergeguard:check` 슬래시 명령, submission/ 문서 내용 대조, 20건 평가의 현재 코드 재실행.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 화면: records/screens/2026-12-19-realuse5-*.png(28장). 로그: 각 모듈 evidence/2026-12-19-<모듈>-mac-realuse5-final.log, 시연 서버 server/evidence/2026-12-19-demo10-server.log(이전 서버의 종료 기록은 2026-12-19-demo9-server.log 끝). 배운 점: 전체 페이지 캡처는 그림이 그려지는 도중을 잡을 수 있어, 배치를 판단할 화면은 기다린 뒤 보이는 영역으로도 한 장 찍는다. 화면이 서버 폴더의 `web/dist`를 그대로 내보내므로 화면만 바뀐 경우에도 내보내는 파일의 해시로 새 빌드인지 확인할 수 있다.
- 증거 파일 또는 커밋 ID, 실행 ID — 화면 점검 R20261218-183219-3eb5(공지 notice-overlap, 위반 8건 MERGE_ONLY, 78.8초), R20261218-183343-8a56(예약 booking-overlap, 위반 3건 MERGE_ONLY, 57.1초). 종료한 프로세스: 6526(8080, 03:14:24 시작, 03:31:55 정상 종료). 새 서버: PID 35541, 03:31:56 시작, `http://127.0.0.1:8080`, jar 21,682,602바이트(SHA-256 fbc83847…), 화면 js `index-B9dh_bZz.js`(SHA-256 fabb4bcb…).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-19 REALUSE-04b 현재 빌드로 새 항목 확인 (기록 보충) 김수빈(요청)

- 해결하려던 문제 — REALUSE-04의 `saveKey`, `buildParallel`과 REALUSE-03의 `draft-rule`, `check`를 통합이 다시 빌드한 서버 jar에서 끝까지 써 본 확인이 없었다(조율 담당 전달). 이 항목은 그때 한 확인을 뒤에 적은 것이다(확인은 REALUSE-05 수정 전, 2026-12-19 03:19~03:21 KST 무렵).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥, Docker.
- 한 일 — 소스와 빌드 산출물은 바꾸지 않았다. `server/build/libs/mergeguard-server.jar`(03:14 KST 빌드)를 임시 폴더를 작업 폴더로 삼아 `java -jar … --server.port=8091`로 띄웠다(데이터와 등록 폴더는 임시 폴더 안, 실행기·예시·화면은 원래 폴더를 가리키는 링크). CLI는 같은 jar를 `MERGEGUARD_URL=http://127.0.0.1:8091`로 불렀다. 연결 파일은 `lab/stockroom-src/mergeguard/adapter.json`에 `buildParallel: 3`, 주문 단계의 `save: {oid: id}`와 `saveKey: "$item.id"`, 취소·확정 경로 `/api/orders/{saved.oid[item]}/…`를 넣은 사본이다.

| 단계 | 결과 |
|---|---|
| 화면 `/`, `/api/system` | 200, api 1.3 |
| `register stock2 <stockroom> --adapter <사본>` | 종료 코드 0, 규칙 외 점검 모두 정상 |
| `try stock2 feature/cancel-order` | 종료 코드 0. `POST /api/orders/{saved.oid[O1]}/cancel -> 200`, products 1행, orders 1행(CANCELLED) |
| `draft-rule stock2 rule.json` | 종료 코드 0, 초안 STOCK_NOT_ABOVE_RECEIVED |
| 승인 전 `check stock2 feature/cancel-order feature/deferred-stock` | 종료 코드 3, "승인된 규칙이 없어 판정할 수 없습니다" |
| `approve-rule`(터미널 아님) | 종료 코드 77로 거절(의도한 동작) |
| 승인 | 임시 서버에 Claude가 REST로 함(`POST /api/projects/stock2/rules/STOCK_NOT_ABOVE_RECEIVED/decision`, by "Claude(임시 확인)"). 사람의 승인이 아니다 |
| 승인 뒤 `check` | R20261218-182033-b4f4, 종료 코드 1, 35초. STOCK_NOT_ABOVE_RECEIVED P1: 기대 stock <= 10, 실제 stock = 16 (합친 결과에서만). run.json의 `environment.buildParallelism` 3, 버전별 빌드 13.4~14.7초 |
| 정상 입력 `--input`(취소 없이 확정만) | R20261218-182109-01d0, 종료 코드 0, 문제 없음 |
| 뒤처리 | 남은 MergeGuard 컨테이너 없음. 임시 서버를 내리고 임시 폴더를 지웠다 |

- 남지 않은 것 — 임시 폴더를 지워서 그 실행의 run.json, 서버 로그, 명령 출력 파일은 남아 있지 않다. 위 수치는 그때 터미널 출력을 옮긴 것이다. 8080의 데이터에는 이 실행이 없다.
- 그때 본 다듬을 점 세 가지는 REALUSE-05에서 고쳤다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 INTEG-09 제출 묶음 초안 재작성과 풀어서 실행 확인 김수빈(요청)

- (이 항목은 03:42 묶음을 만든 뒤에 적었다. 묶음 안의 AI_LOG.md에는 없다.)
- 해결하려던 문제와 기존 동작 — 제출 묶음 초안(03:22)이 REALUSE-05와 통합 13차 이전 판(317건)이었고, 묶음을 실제로 풀어 안내서대로 실행해 본 적이 이 판에서는 없었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 실행은 김수빈 맥(Java 21.0.8, Git 2.45.1, Docker 28.3.2, PATH의 Node 18.20.8과 nvm의 Node 22). 화면 조작은 web의 playwright-core와 맥의 Chrome(headless).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고". 작업 범위는 조율 세션이 전했다(묶기 전 확인, 03:22와 같은 방식으로 재작성, 풀어서 안내서 순서대로 실행, 본인이 띄운 것만 정리, 기록과 복사. 소스와 submission/ 원본 수정, 제출, 외부 전송은 하지 않음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 묶기 전 소스 변동과 문서 수치 확인, 임시 사본에서 계정 경로와 계정명 치환, `제출본_안내.md` 사본 갱신, 이전 zip을 `_replaced-20261219/…-0322.zip`으로 옮기고 새 zip 생성, 새 zip을 임시 폴더에 풀어 안내서 2~5번과 10번 실행, 정리, 기록.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류는 없었다. 안내서와 실제의 차이 셋을 찾았고 고치지 않았다: 다른 포트로 켜는 방법이 안내서에 없음, 묶음에 이전 점검 기록이 들어 있어 새 폴더 첫 화면에 이력이 보인다는 설명이 없음, 예약 저장소를 만들지 않아도 홈에 예약 칸과 "점검 시작" 단추가 보임(상세는 STATUS.md 통합 14차).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 묶기 전: 03:32 뒤 backend, runner, server, inputgen, web, plugin 소스 변동 0개. submission/ 문서의 현재 수치는 319건(113, 35, 69, 37, 65)이고 옛 합계는 이력 문장에만 있다. 묶음: 파일 3723개, 86,234,096바이트, `unzip -t` 통과, 치환 200개 파일 374줄(경로 밖 12개 파일 14줄 포함), 치환 뒤 계정명 0건(내용, 파일 이름, 안쪽 zip). 제외 규칙은 03:22 묶음의 파일 목록과 대조해 같음을 확인했다(03:22 목록 + 새 파일 76개, 빠진 파일 0개). 풀어서 실행: 공지 실험 저장소 커밋 4개 일치, runner `test installDist` 종료 코드 0, `verify-m2.sh` 여덟 경우 안내서 표와 일치(5분 52초), `mergeguard start --server.port=8095` 12초 만에 기동, 화면의 공지 기본 점검 위반 8건 MERGE_ONLY(46.3초, 기대값은 12/18 기록). 원래 저장소의 `runs/`, `server/data`, `~/Development/MergeGuard-lab`은 전후 해시와 건수가 같다. 확인하지 못한 내용: 예약·쇼핑몰·재고 주문 절(6, 8, 9번), 풀린 폴더에서의 모듈 전체 테스트(7번), 캐시와 Docker 이미지가 없는 PC, Windows, 사람이 직접 따라 한 확인.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 묶음: ~/Documents/Claude/MergeGuard-submission-draft.zip. 풀어서 한 실행의 로그와 캡처는 세션 임시 폴더에만 두었고 저장소에는 넣지 않았다(임시 폴더는 지웠다). 배운 점: 묶음의 제외 규칙은 글로 옮겨 적는 것보다 이전 묶음의 파일 목록과 대조하는 편이 확실하다. 시연 서버가 떠 있는 PC에서 새 폴더 확인을 하려면 포트를 바꿔야 하는데 그 방법이 안내서에 없다.
- 증거 파일 또는 커밋 ID, 실행 ID — 묶음 SHA-256 862115ce7ad33186790a0b409777c0bc1ca971439a004e87ca2e2a94517116cc(03:42:49 KST). 풀린 폴더의 화면 점검 R20261218-185003-2192(임시 서버 기록, 폴더와 함께 지움). 임시 서버 PID 62196(8095, 03:49:38 시작, 03:51:38 정상 종료).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-19 REALUSE-06 화면 사용성 다듬기 김수빈(요청)

- 해결하려던 문제 — 통합이 묶음을 새 폴더에 풀어 보며 본 것과 화면 관찰(조율 담당 전달). (1) 실험 저장소를 만들지 않아 쓸 수 없는 프로젝트에도 홈에 "점검 시작" 단추가 있었다. (2) 등록되지 않은 프로젝트의 이전 기록이 설명 없이 섞여 보였다. (3) 점검 실행 중 병합 그림의 마디 아래 글자가 "관측 완료 · 판정 대"로 잘렸다. (4) 좁은 화면의 등록 상태에서 "연결 파일" 설명만 다음 줄로 내려갔다. (5) 8080이 쓰이는 중일 때 다른 포트로 켜는 방법이 안내 문서에 없었다(포트 충돌 때의 오류 문구에만 있었다).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2).
- 채택한 내용
  1. 홈의 프로젝트 칸: 저장소 폴더가 없으면 단추 대신 "지금은 점검할 수 없음"과 방법을 보인다. 공지·예약은 `lab/build-…-lab.sh` 명령, 직접 등록한 프로젝트는 `mergeguard register <id>`로 다시 등록. 저장된 기록 보기 모드에서는 "기록만 보기"만 보인다.
  2. 이력: 이 서버에 등록되지 않은 프로젝트의 기록은 이름 뒤에 "(등록 안 됨)"을 붙이고, 이력 위에 한 줄로 알린다.
  3. 병합 그림의 실행 중 마디는 "관측 완료"처럼 앞부분만 쓴다(전체 문구는 아래 표와 title에 있다).
  4. 등록 상태 줄을 이름 칸과 설명 칸으로 나눠 설명이 이름 옆에서 줄바꿈된다.
  5. `docs/QUICKSTART.md` 1번에 `--server.port=8081`과 `MERGEGUARD_URL` 맞추기를 적고, `mergeguard` 도움말 첫 줄에 옵션을 넣었다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 제안과 실제의 차이 — 쓸 수 없는 프로젝트 칸과 등록 안 된 이력 안내는 테스트로만 확인했다(8080에는 모든 저장소가 있어 그 상태가 나오지 않는다). 좁은 화면의 등록 상태와 저장된 기록 보기 모드의 홈은 개발 서버(5199, 8080의 읽기 요청만 사용)로 눈으로 확인했다. 실행 중 마디 글자는 테스트로만 확인했다.
- 평가 스냅샷에 미치는 영향 — web과 문서, `server/bin/mergeguard`의 도움말 주석만 바꿨다. backend, runner, inputgen, server의 Java 소스 변경 없음.
- 근거 — web 68건(+3) 통과, 타입 검사 통과. 합계 322(backend 113, runner 35, server 69, inputgen 37은 미변경이라 다시 돌리지 않음).
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 INTEG-10 실사용 연결 6 판 재검증과 시연 재시작 김수빈(요청)

- 해결하려던 문제와 기존 동작 — REALUSE-06(화면 사용성)이 반영된 뒤 전체 테스트를 현재 소스로 다시 돌린 적이 없었고, 8080은 그 전 판의 화면을 내보내고 있었다. 쓸 수 없는 프로젝트 칸, 등록 안 된 이력 안내, 실행 중 마디 글자는 테스트로만 확인된 상태였다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 실행은 김수빈 맥(Java 21, Docker, Node 22.23.3). 화면 조작과 캡처는 web의 playwright-core와 맥의 Chrome(headless, reducedMotion reduce).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고". 작업 범위는 조율 세션이 전했다(바뀐 파일과 해시 대조, 전 모듈 테스트, 8080 재시작, 화면 점검, 새 폴더 홈 화면 확인, 안내서 불일치 현재 상태 보고, 기록과 복사. 소스와 submission/ 수정, 제출 묶음, 외부 전송은 하지 않음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 03:42 뒤 바뀐 파일 나열과 실행기 해시 대조, 테스트 재실행, 8080 서버 교체, 화면에서 점검 2건 실행과 실행 중 캡처, 임시 폴더 사본을 8095로 띄워 홈 화면 확인 뒤 정리, 기록.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류는 없었다. 관찰 하나: 390 너비에서 브랜치 B 마디의 상태 글자만 오른쪽으로 붙는다(잘림 아님, 원인 미확인, 고치지 않음). 작업 중 실수 하나: 캡처 도구 위치를 찾으려고 맥 전체를 훑는 `find /`를 돌렸다가 2분 제한에 걸려 중단했다(읽기만 했고 바뀐 것은 없다. 그때 맥에 권한 확인 창이 떴을 수 있다).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew --no-daemon cleanTest test`: backend 113, runner 35, inputgen 37, server 69. web `npm test` 68. 합계 322건, 실패 0, 오류 0, 건너뜀 0. Docker 회귀는 생략(runner 설치본과 서버 jar의 SHA-256이 통합 13차 기록과 같고 Java 소스 변동 0개). 확인하지 못한 것: 직접 등록 프로젝트가 쓸 수 없을 때의 안내 화면, 새 폴더에서의 점검 실행, 캐시 없는 PC와 Windows.
- 실행 화면 또는 로그 경로와 이 작업으로 배운 점 — 테스트 로그 각 모듈 `evidence/2026-12-19-<모듈>-mac-realuse6-final.log`, 서버 로그 `server/evidence/2026-12-19-demo11-server.log`, 화면 측정 기록 `server/evidence/2026-12-19-realuse6-screen-log.txt`, 캡처 `records/screens/2026-12-19-realuse6-*.png`(8080 34장, 새 폴더 8장). 배운 점: 실행 중 화면은 전체 페이지 캡처가 아니라 그림을 가운데로 옮긴 뒤 보이는 영역만 찍어야 잘림 여부를 판단할 수 있다. 캡처와 함께 요소 크기를 재어 두면 눈으로 본 것을 뒷받침할 수 있다.
- 증거 파일 또는 커밋 ID, 실행 ID — 화면 점검 R20261218-190253-92db(공지 notice-overlap, 위반 8건 MERGE_ONLY, 66.5초), R20261218-190405-4487(예약 booking-overlap, 위반 3건 MERGE_ONLY, 68.3초). 종료한 프로세스 PID 35541(03:31:56 시작, 03:59:31 정상 종료), 새 PID 79962(03:59:33 시작, 8080). 임시 서버 PID 90794(8095, 04:08:04 정상 종료, 임시 폴더 삭제). 화면 js `index-Jh9Nqz4g.js` SHA-256 d1b111a1….
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-19 INTEG-11 제출 묶음 초안 재작성 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 제출 묶음 초안(03:42)이 REALUSE-06과 통합 15차 이전 판(319건)이었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고". 작업 범위는 조율 세션이 전했다(묶기 전 확인, 03:42와 같은 방식으로 재작성, 이전 묶음과 파일 목록 대조, 기록과 복사. 소스와 submission/ 원본 수정, 풀어서 실행, 제출, 외부 전송은 하지 않음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 묶기 전 소스 변동과 문서 수치 확인, 임시 사본에서 계정 경로와 계정명 치환, `제출본_안내.md` 사본 갱신, 이전 zip을 `_replaced-20261219/…-0342.zip`으로 옮기고 새 zip 생성, 03:42 묶음과 파일 목록 대조, 임시 사본 정리.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 테스트는 다시 돌리지 않았다(통합 15차 322건 뒤 소스 변동 0개). 묶음의 파일 수, 크기, 해시, 치환 수는 묶음을 만든 뒤에 정해지므로 이 항목에는 없고 묶음 안 `제출본_안내.md`와 조율 세션 보고에 있다. 묶음을 풀어서 실행하는 확인은 하지 않았다.
- 증거 파일 또는 커밋 ID, 실행 ID — 묶음: ~/Documents/Claude/MergeGuard-submission-draft.zip. 근거 항목: STATUS.md 통합 16차.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-19 REALUSE-07 실제에 가까운 프로젝트 두 개로 끝까지 써 보기 김수빈(요청)

- 해결하려던 문제 — 예제(stockroom)는 MergeGuard에 맞춰 만든 모양이라, 평범한 프로젝트에서 어디가 막히는지 확인되지 않았다. 김수빈의 "계속 확인하면서 계속 디벨롭해" 요청과, spring-petclinic 내려받기에 대한 "ㄱㄱ" 답(2026-12-19 17:27 KST)에 따라 진행했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥, Docker. 서버는 `server/build/libs-next/mergeguard-server.jar`(개발용 빌드)를 8092와 임시 데이터 폴더로 띄웠다. 8080은 건드리지 않았다.

### 1. library-service (Claude가 만든 합성 프로젝트)

- 무엇 — 도서 대출 API. H2와 JDBC, 서버가 ID를 만든다(책 1000부터, 대출 5000부터). 목록 응답은 `{"content": [...], "total": n}` 모양이고 등록은 201을 돌려준다. MergeGuard용 코드는 없다. **저장소, 두 기능 브랜치, 충돌 상황 모두 Claude가 만들었다.** 저장소 전체는 `records/realuse7/library-service.bundle`(`git clone`으로 풀 수 있음).
- 브랜치 — main a5a46e1, `feature/lost-book` 8a6d352(분실 신고: 대출 LOST, 보유 수 1 감소. 새 파일 없이 기존 파일 3개만 수정), `feature/overdue-return` 9a41db8(연체 중에도 반납 가능하게 반납 조건을 "이미 반납한 것만 막기"로 바꿈). Git은 충돌 없이 합친다.
- 연결 파일과 규칙 — `records/realuse7/library-adapter.json`, `library-rule.json`(대출 가능 수는 같은 행의 보유 수 이하).

| 단계 | 결과 |
|---|---|
| 저장소 폴더에서 `register --adapter …` | 처음에는 거절: 분실 신고 주소가 한 브랜치에만 있어 `accept`에 404를 적었는데 받지 않는다. 새 파일이 없어 `whenFile`로도 구분할 수 없었다(막힌 곳 1) |
| `whenText`를 더한 뒤 `register` | 종료 코드 0, 기능 2개 |
| `try library-service main`, `feature/lost-book` | 둘 다 종료 코드 0. main은 분실 신고를 건너뛰고, lost-book은 `POST /api/v1/loans/{saved.loanId[L1]}/lost -> 200`, 반납 409. 서버가 만든 ID(1000, 5000)를 뒤 요청의 본문과 경로에 이어 썼다 |
| `draft-rule`, 승인(임시 서버에 Claude가 REST로) | 초안 1건, 승인 200. 사람의 승인이 아니다 |
| `check library-service feature/lost-book feature/overdue-return` | R20261219-081746-5458, 종료 코드 1, 48초. AVAILABLE_NOT_ABOVE_COPIES 978-0-00-000001-1: 기대 available <= 1, 실제 2 (합친 결과에서만). `records/realuse7/library-check.log` |
| 다른 입력(분실 없이 연체와 반납) | R20261219-081833-4e7e, 종료 코드 0 |
| `check … --fixed fix/lost-cannot-return`(분실한 대출은 반납 불가로 고침) | R20261219-082031-8458, "위의 위반이 모두 사라졌습니다", 종료 코드 0 |
| `check … --fixed fix/no-fix`(합치기만 함) | R20261219-082121-f93e, "아직 남은 위반 1건", 종료 코드 1 |
| `--fixed nope` | "프로젝트에 없는 브랜치입니다", 종료 코드 3 |

### 2. spring-petclinic (남의 실제 프로젝트)

- 무엇 — https://github.com/spring-projects/spring-petclinic, main 3be767b4d6ebde5e331302c546d31a3e6884737c(2026-12-14 커밋), Apache License 2.0. `git clone --depth 1`로 임시 폴더에 받았고 고치지 않았다. 그 저장소로 올리거나 밖으로 보낸 것은 없다.
- 결과 — `register petclinic --adapter …`(관측 `GET /vets`의 `vetList`) 종료 코드 0. `try petclinic main` 종료 코드 0, 177초(빌드와 팀 테스트 165.9초, 실행 7.6초), vets 6행 관측. `records/realuse7/petclinic-adapter.json`, `petclinic-try.log`.
- 한계 — petclinic은 화면을 서버에서 그리는 앱이라 주인, 반려동물, 방문은 HTML 폼으로만 만들고 볼 수 있다. MergeGuard는 JSON 요청과 JSON 관측만 다루므로 이 앱의 주요 기능에는 규칙을 걸 수 없다. 두 브랜치 점검까지는 하지 않았다(아래 디스크 문제도 있음).
- **뜻하지 않은 내려받기** — 빌드가 그 저장소의 팀 테스트를 돌렸고, 그 테스트(Testcontainers)가 Docker 이미지 postgres:19.0(700MB), mysql:26.10(1.08GB), testcontainers/ryuk:0.14.0을 이 PC에 받았다. Gradle 9.9.3 배포본(147MB)과 의존성도 받았다. 디스크 여유가 5.4GB에서 2.2GB로 줄었다. 물어볼 때 200~300MB로 예상한다고 했으나 틀렸다. 이미지 세 개는 지우려 했으나 이 세션의 권한으로는 지워지지 않아 그대로 있다. 임시 폴더(받은 저장소 포함)와 빌드 산출물은 지웠다.

### 고친 것

1. `features[].whenText`(backend `custom/Adapter.java`): 새 파일 없이 기존 파일에 주소나 메서드를 더한 기능을 그 파일 안의 글자로 구분한다. 등록 점검은 그 글자가 어느 브랜치의 파일에도 없으면 알린다(server `CustomProjects.java`). 404를 `accept`에 적었을 때의 안내에 이 방법을 적었다.
2. `mergeguard check … --fixed <고친 브랜치>`(server `Cli.java`): 위반이 모두 사라지면 0, 남거나 새로 생기면 1, 고친 브랜치가 끝까지 실행되지 않으면 3.
3. 결과 화면 제목: "…의 available 값이 규칙을 벗어납니다 (2)"를 "(실제 2, 기대 available <= 1)"로(web `model/story.ts`). 좁은 폭에서 브랜치 B의 사실 줄이 오른쪽으로 붙던 것 수정(`index.css`).
4. 문서: `docs/QUICKSTART.md`(whenText, runTests 주의, --fixed, 문제 해결 3줄), `plugin/mergeguard/skills/setup/SKILL.md`, `server/README.md`, `server/bin/mergeguard` 도움말.

- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — petclinic 내려받기 허락(김수빈). 그 밖은 없음
- 평가 스냅샷에 미치는 영향 — backend `custom/Adapter.java`를 바꿨다(직접 등록 프로젝트의 기능 구분). 판정 코드와 runner 소스는 바꾸지 않았다. 실행기 설치본은 backend가 들어 있어 다시 빌드했다(08:16 UTC 무렵, 그때 8080에 진행 중인 점검 없음 확인). Docker 회귀 15경우는 디스크 여유가 2.2GB라 다시 돌리지 않았다. 공지·예약 도메인은 이 코드를 쓰지 않는다.
- 근거 — 테스트 backend 114(+1), runner 35, server 70(+1), inputgen 37, web 68 통과. 합계 324. 타입 검사 통과.
- 확인하지 못한 것 — 바뀐 화면(제목 문구, 브랜치 B 정렬)을 실제 서버에서 보는 것, Docker 회귀, petclinic의 두 브랜치 점검, HTML 폼 앱.
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-19 INTEG-12 실사용 연결 7 판 재검증(8080 재시작 보류) 김수빈(요청)

- 해결하려던 문제와 기존 동작 — REALUSE-07이 backend, server, web을 바꾼 뒤 전체 테스트를 통합 쪽에서 다시 돌린 적이 없었고, 8080은 그 전 판이다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥(Java 21, Node 22.23.3).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고". 작업 범위는 조율 세션이 전했다(디스크와 이미지 기록, 바뀐 파일과 스냅샷 대조, 전 모듈 테스트, 8080 재시작과 화면 점검, 기록과 복사). 시작 직후 정정을 받았다: 이미지 정리는 하지 않음, runner installDist 금지(실사용 작업이 Docker 회귀 실행 중), `mergeguard start`가 installDist를 부르면 재시작 보류, Docker 회귀는 돌리지 않고 로그가 생기면 대조.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 디스크와 Docker 현황 기록, 04:14 뒤 바뀐 파일 나열, 평가 스냅샷과 파일 비교, runner 설치본 해시 대조, 전 모듈 테스트 재실행, 기록 추가. 하지 않은 일: Docker 이미지 삭제(대상 세 이미지는 이미 없었다), 8080 종료와 재시작, 서버 jar와 화면 재빌드, 화면 점검, Docker 회귀.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류 없음.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew --no-daemon cleanTest test`: backend 114, runner 35, inputgen 37, server 70. web `npm test` 68. 합계 324건, 실패 0, 오류 0, 건너뜀 0. 평가 스냅샷(be78fa5d…) 대비 backend verdict·notice·booking, `NoticeDomain`, `BookingDomain`, `NoticeProbe`, `BookingProbe`, inputgen src는 바이트 단위로 같다. runner 설치본: runner jar ac2a2c79…, 스크립트 223c925b…(통합 15차와 같음), backend jar 1b8d1008…(d2a412f6…에서 바뀜, 현재 backend 빌드와 같음). 확인하지 못한 내용: 현재 소스로 띄운 서버와 화면(8080은 03:59 판 그대로), 화면 점검 2건, Docker 회귀 로그 대조(로그가 아직 없음), 공지·예약 경로가 Adapter를 쓰지 않는다는 점의 코드 추적.
- 실행 화면 또는 로그 경로 — 각 모듈 `evidence/2026-12-19-<모듈>-mac-realuse7-final.log`. 근거 항목: STATUS.md 통합 17차.
- 증거 파일 또는 커밋 ID, 실행 ID — 이번에 새로 만든 실행 없음. 8080 PID 79962 그대로(점검 38건).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-19 REALUSE-07b 회귀와 정리 (기록 보충) 김수빈(요청)

- 정리 — petclinic 연결 시험이 남긴 것을 지웠다: Docker 이미지 postgres:19.0, mysql:26.10, testcontainers/ryuk:0.14.0, 컨테이너 src-postgres-1, 네트워크 src_default, 익명 볼륨 1개(모두 17:32 KST 무렵 그 실행이 만든 것). Docker는 이전 상태(이미지 6, 컨테이너 5, 볼륨 7)다. REALUSE-07 본문의 "그대로 있다"는 이 시점부터 맞지 않는다.
- Docker 회귀(REALUSE-07 판, 17:38 KST부터) — 공지 8경우, 예약 7경우를 REALUSE-04 로그와 실행 ID만 가리고 비교했다. 예약 67줄 차이 0. 공지 66줄 중 1줄 차이: 2번 경우(같은 조건 재실행)의 MERGED 팀 테스트가 3/3 대신 NOT_RUN. 그 버전 build.log 끝에 "Gradle build daemon has been stopped: stop command received"가 있었고, 같은 시각(17:37~17:39 KST) 통합 쪽 테스트가 `./gradlew --stop`을 불렀다고 조율 담당이 전했다. 판정, 관측 수, 종료 코드는 같다. 이 경우는 다시 돌리지 않았다(디스크 여유 1.6GB로 중단 기준 아래).
- 로그 — `runner/evidence/2026-12-19-realuse7-verify-m2.log`, `…-verify-booking.log`. 실행 기록 폴더는 임시 폴더와 함께 지워 build.log는 남아 있지 않다(위 문장은 그때 읽은 것).
- 디스크 — 여유 1.6GB. 2GB 아래라 실행을 멈췄다. 내 임시 폴더는 비어 있다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)
- 보충(17:50~18:02 KST) — 조율 세션이 회귀 종료를 알린 뒤 이어서 했다. (1) 디스크 확인과 좁은 정리: Gradle 9.9.3 배포본과 전용 캐시 307MB(petclinic이 12/19 17:29에 받은 것), `libs-final2`의 옛 jar, 이 세션의 임시 폴더. Docker와 백업 폴더는 지우지 않았다. 기록 `mg-sync/cleanup-20261219-2.md`. (2) 8080(PID 79962)은 이 세션이 띄운 프로세스가 아니어서 김수빈의 확인 없이 끄지 않았다. 현재 소스 판은 `libs-next` jar로 8081에 띄워 확인하고 종료했다(PID 23575, 17:52:35~18:00:56). (3) 화면 점검 R20261219-085420-99ed(공지 notice-overlap, 위반 8건 MERGE_ONLY, 53.0초), R20261219-085519-3342(예약 booking-overlap, 위반 3건 MERGE_ONLY, 53.7초). 12/18 기대값과 같다. 이력 38 → 40건, 콘솔과 요청 오류 0. (4) 실사용 작업의 회귀 로그 대조: 예약은 결과 줄 차이 0, 공지는 2번 경우의 MERGED 팀 테스트가 NOT_RUN으로 한 줄 다르다.
- 작업 중 실수 — 17:38~17:39에 모듈 테스트 뒤 부른 `./gradlew --stop`이 같은 시간에 돌던 실사용 작업의 회귀 실행(공지 2번, R20261219-083819-0464)의 Gradle 데몬을 멈춰 MERGED 팀 테스트가 NOT_RUN으로 남았다. 시각이 맞고(실행 17:38:19 시작, stop 17:38:28과 17:39:07) 네 버전의 빌드는 맥의 Gradle로 돈다. 같은 두 경우를 17:56~18:00에 다시 돌려 3/3을 확인했다(R20261219-085641-e731, R20261219-085837-f625, `runner/evidence/2026-12-19-m2-case2-mac-realuse7-rerun.log`). 배운 점: `--stop`은 그 판의 데몬 전체에 닿으므로 다른 작업이 도는 동안에는 쓰지 않고, 자기가 띄운 데몬만 PID로 끝낸다.
- 보충 뒤에도 확인하지 못한 것 — 8080의 현재 소스 판 교체, 통합 쪽의 독립 회귀 15경우(1, 2번만 다시 돌림), 실사용 작업 실행의 build.log(임시 폴더라 읽지 못함).


## 2026-12-20 INTEG-13 시연 서버(8080)를 실사용 연결 7 판으로 교체 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 8080이 12/19 03:32 판 jar로 떠 있어 REALUSE-07 변경(whenText, check --fixed)이 들어 있지 않았다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥. 화면 조작은 web의 playwright-core와 맥의 Chrome(headless).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "지금 다시 더봐바"(2026-12-20 23:53 KST). 통합 17차의 물음(8080을 끄고 현재 소스 판으로 다시 켤지)에 이어진 말이라 진행하라는 뜻으로 읽었다. 작업 범위는 조율 세션이 전했다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 상태 확인, 8080 종료와 현재 소스 빌드로 재기동, 화면 점검 2건, 기록.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 테스트는 다시 돌리지 않았다(12/19 18:03 뒤 소스 변동 0개). 화면 점검의 기대값은 12/18 기록(공지 MERGE_ONLY 8건, 예약 MERGE_ONLY 3건)이고 이번 관측과 같았다. 확인하지 못한 내용: Docker 회귀 15경우의 통합 쪽 독립 실행, 직접 등록 프로젝트의 `whenText`와 `check --fixed`를 8080에서 써 보는 것.
- 증거 파일 또는 커밋 ID, 실행 ID — R20261220-145500-4f37(공지 notice-overlap, 위반 8건 MERGE_ONLY, 61.9초), R20261220-145608-0863(예약 booking-overlap, 위반 3건 MERGE_ONLY, 64.1초). 종료한 프로세스 PID 79962(12/19 03:59:33 시작, 12/20 23:54:23 정상 종료), 새 PID 47555(8080). jar SHA-256 2a7ae7e3…. 로그 `server/evidence/2026-12-20-demo13-server.log`, 캡처 `records/screens/2026-12-20-realuse7-*.png`.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 INTEG-14 제출 묶음 초안 재작성(실사용 연결 7 판) 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 제출 묶음 초안(12/19 04:14)이 REALUSE-07과 통합 17·18차 이전 판(322건)이었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "너가 할 수 있는건 계속 진행하라고"(2026-12-18). 작업 범위는 조율 세션이 전했다(묶기 전 확인, 04:14와 같은 방식으로 재작성, 이전 묶음과 파일 목록 대조, 기록과 복사. 소스와 submission/ 원본 수정, 풀어서 실행, 제출, 외부 전송은 하지 않음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 묶기 전 소스 변동과 문서 수치 확인(md, 원고, hwpx와 pptx 안의 글자), 임시 사본에서 계정 경로와 계정명 치환, `제출본_안내.md` 사본 갱신, 이전 zip을 `_replaced-20261219/…-0414.zip`으로 옮기고 새 zip 생성, 04:14 묶음과 파일 목록 대조, 임시 사본 정리.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 테스트는 다시 돌리지 않았다(통합 17차 324건 뒤 소스 변동 0개). 묶음의 파일 수, 크기, 해시, 치환 수는 묶음을 만든 뒤에 정해지므로 이 항목에는 없고 묶음 안 `제출본_안내.md`와 조율 세션 보고에 있다. 확인하지 못한 내용: 묶음을 풀어서 실행하는 확인, 활용보고서 pdf 안의 수치.
- 증거 파일 또는 커밋 ID, 실행 ID — 묶음: ~/Documents/Claude/MergeGuard-submission-draft.zip. 근거 항목: STATUS.md 통합 19차.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
- 보충(12/21 01:50 KST, 묶음 생성 뒤) — 12/20 23:58:48에 내려가 있던 8080을 같은 jar(2a7ae7e3…)로 세션과 분리해 다시 켰다(맥의 승인 창에서 허용받은 뒤 실행). PID 92415, 이력 42건 모두 done. 로그 `server/evidence/2026-12-21-demo14-server.log`. 근거 항목: STATUS.md 통합 19차 보충.

## 2026-12-21 REALUSE-08 Claude Code 없이 시작하는 길과 화면 재확인 김수빈(요청)

- 해결하려던 문제 — 김수빈의 "지금 다시 더봐바"(2026-12-20 23:53 KST, 조율 담당 전달)에 따라 한 바퀴 더 점검했다. 연결 파일을 처음 쓰는 길이 Claude Code의 `/mergeguard:setup`뿐이었고, 그 슬래시 명령은 아직 별도 Claude Code에서 확인하지 못했다. Claude Code가 없거나 플러그인이 안 될 때는 빈 파일에서 문서만 보고 써야 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥. Docker와 8080 서버는 쓰지 않았고 건드리지 않았다(8080은 화면을 읽기만 함).
- 고친 것
  1. `mergeguard init [저장소 폴더]`(server `AdapterScaffold.java` 신규, `Cli.java`, `bin/mergeguard`): 저장소 `src/main`의 `.java`, `.kt`를 글자로만 읽어 `@RestController`(또는 `@ResponseBody`가 붙은 메서드)의 `@GetMapping` 등 주소를 찾고 `mergeguard/adapter.json` 뼈대를 쓴다. 경로 변수 없는 GET은 관측으로, 나머지는 요청 단계로 넣고, 고칠 곳 네 가지를 알려 준다. 빌드하거나 실행하지 않는다. 파일이 이미 있으면 덮어쓰지 않는다(종료 코드 1). 화면용 주소만 있으면 파일을 만들지 않고 "JSON API만 점검"이라고 알린다.
  2. 연결 파일이 없을 때 `register`의 안내에 `mergeguard init`을 적었다.
  3. 화면(`web/src/index.css`): 세로로 쌓인 그림에서 브랜치 B만 위아래 간격이 벌어지던 것을 없앴다.
  4. 문서: `docs/QUICKSTART.md` 3번, `server/README.md`.
- 확인한 것
  - 화면(8080, REALUSE-07 판, 읽기만): 재고 점검 R20261218-161256-e1c7의 제목이 "합치면 P1의 stock 값이 규칙을 벗어납니다 (실제 16, 기대 stock <= 10)"로 나온다. 폭 390에서 제목, 다음 할 일, 네 버전 그림이 왼쪽 정렬로 읽힌다. 홈의 최근 점검 그림에서 브랜치 B 줄만 간격이 넓은 것을 보고 3번을 고쳤다.
  - `init`을 임시 사본에 실행: library-service(`records/realuse7/library-service.bundle`을 푼 것, Claude가 만든 합성 프로젝트)에서 주소 5개를 찾아 요청 3, 관측 2의 뼈대를 만들었다. stockroom 사본에서 주소 4개. 원본 저장소는 건드리지 않았다.
  - 테스트: server 71(+1: 뼈대가 형식 검사를 통과하고 그대로 등록됨, 덮어쓰지 않음, 화면용 저장소 거절), web 68, 타입 검사 통과. backend 114, runner 35, inputgen 37은 소스가 바뀌지 않아 다시 돌리지 않았다. 합계 325.
- 확인하지 못한 것 — 3번 CSS 수정이 실제 화면에서 어떻게 보이는지(`web/dist`를 다시 빌드하지 않았다. 빌드하면 8080이 내보내는 화면 파일이 바뀌고 디스크 여유도 적었다). `init`의 뼈대는 주소만 맞고 본문과 입력은 비어 있어, 채운 뒤의 연결 시험은 사람이 채운 내용에 달렸다. Kotlin 소스, 상수로 조합한 경로(`@GetMapping(PATH)`), 인터페이스에 적은 주소는 찾지 못한다. 플러그인 슬래시 명령, Windows.
- 평가 스냅샷에 미치는 영향 — 없음. backend, runner, inputgen 소스를 바꾸지 않았다. 판정과 실행 동작은 그대로라 Docker 회귀는 돌리지 않았다. REALUSE-07 회귀에서 달랐던 공지 2번은 통합 17차가 다시 돌려 3/3으로 확인했다(STATUS 12/19 보충).
- 디스크 — 시작 3.2GB, 끝 2.3GB 안팎(테스트와 빌드 중 변동). 2GB에 가까워 무거운 실행을 더 하지 않았다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-21 INTEG-15 실사용 연결 8 판 재검증(디스크 2GB 미만으로 중단) 김수빈(요청)

- 해결하려던 문제와 기존 동작 — REALUSE-08이 server와 web을 바꾼 뒤 통합 쪽에서 테스트를 다시 돌린 적이 없고, 8080은 REALUSE-07 판이다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "계속 확인하면서 계속 디벨롭해, 보완하고 완료되면 다시 검토하고 디벨롭하고 계속 진행하면서 다 완료되면 나한테 보고해, 어떻게 바뀌었는지"(2026-12-19). 작업 범위와 중단 기준(여유 2GB 미만이면 멈춤)은 조율 세션이 전했다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 디스크와 스왑 기록, 통합 19차 묶음 뒤 바뀐 파일 나열, 변동 없는 모듈의 동일성 확인, runner 설치본 해시 대조, server 테스트, 기록. 하지 않은 일: web 테스트, 8097 분리 기동 확인, 8080 종료와 교체, 화면 점검, `mergeguard init` 확인, 삭제나 정리.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류 없음. 디스크 여유가 02:00 2.18GB에서 02:04 1.77GB로 줄었고 server 테스트가 끝난 뒤에도 계속 줄었다. 원인은 확인하지 않았다(해결 안 됨).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — server `./gradlew --no-daemon cleanTest test` 71건 통과, 실패 0, 오류 0, 건너뜀 0. backend 114, runner 35, inputgen 37은 12/19 17:37 뒤 소스 변동이 없어 통합 17차 결과를 그대로 쓴다. runner 설치본: runner jar ac2a2c79…, 스크립트 223c925b…, backend jar 1b8d1008…(기록과 같음). 확인하지 못한 내용: web 68건, 현재 소스로 띄운 서버와 화면, index.css 수정의 실제 모습, 화면 점검 2건, init 출력과 문서의 일치.
- 관찰 — `libs-next` jar(01:58:21)가 `Cli.java`, `index.css`의 마지막 수정(01:58:33)보다 12초 이르다. 8097 시험 때는 `MERGEGUARD_JAR=build/libs-next/…`로 켜져 있는 8080의 jar 덮어쓰기를 피한다.
- 실행 화면 또는 로그 경로 — `server/evidence/2026-12-21-server-mac-realuse8-final.log`. 근거 항목: STATUS.md 통합 20차(중단).
- 증거 파일 또는 커밋 ID, 실행 ID — 새로 만든 실행 없음. 8080 PID 92415 그대로(점검 42건).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 REALUSE-09 첫 화면을 실사용으로, GitHub 저장소 불러오기 김수빈(요청)

- 해결하려던 문제 — 김수빈의 요청(2026-12-21 10:05 KST): "테스트용은 따로 버튼 눌러서 드가게 하고, default는 실사용 환경으로 해두자, 실사용할 땐 깃허브 레포지토리를 불러 오게 하는거지". 지금까지 첫 화면에는 예제 저장소와 그 기록이 섞여 나왔고, 내 저장소는 터미널이나 Claude Code로만 등록할 수 있었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥(재시동 뒤 디스크 여유 5.0GB).
- 바꾼 것
  1. 서버 `RepoImporter.java`(신규), `AnalysisController.java`, `AppConfig.java`: `POST /api/projects/import`가 `https://github.com/소유자/저장소`를 `server/data/repos/<id>`로 받아 등록한다. 원격의 모든 브랜치를 로컬 브랜치로 만든다. `POST /api/projects/{id}/refresh`로 다시 받는다. 받을 때 훅과 하위 모듈, 로그인 창을 끈다. 연결 파일은 저장소에 있으면 그것을, 없으면 소스에서 찾은 주소로 뼈대를 `server/projects/<id>/adapter.json`에 만든다.
  2. `ProjectRegistry.java`: Project에 `origin`, `example`. 설정에 적은 저장소와 `register --example`은 예제다. `CustomProjects.java`: 뼈대를 고치지 않았으면 등록 상태에서 "준비 안 됨"으로 알린다. `Cli.java`: `register --example`, 다시 등록해도 예제 표시와 받아 온 주소를 지우지 않는다. `AdapterScaffold.java`: `@GetMapping({ "/vets" })` 꼴도 찾는다.
  3. 화면 `RunList.tsx`, `App.tsx`, `router.ts`, `RunSetup.tsx`, `ProjectScreen.tsx`, `index.css`, `api/*`: 첫 화면은 내 저장소와 그 기록만 보이고 주소 입력란이 있다. 예제는 "예제로 써 보기" 버튼(#/examples) 뒤에 있다. 점검 시작 화면은 내 저장소가 없을 때 예제를 대신 고르지 않는다. 받아 온 프로젝트 화면에 주소, 받아 둔 폴더, 연결 파일 위치와 "GitHub에서 다시 받기"가 있다.
  4. `server/projects/shop-lab`, `stockroom`의 `project.json`에 `"example": true`를 적었다(이 PC의 등록 자료).
  5. 문서: `docs/QUICKSTART.md` 3번, `server/API.md` v1.4, `server/README.md`.
- 확인한 것
  - 테스트: server 76(+5, `ImportTest`: 받아서 등록, 브랜치, 뼈대, 고친 파일 보존, 다시 받기, 주소 12가지 거절, 다른 사이트의 요청 거절, 실패 시 등록 안 함. 네트워크는 쓰지 않고 주소를 임시 저장소로 바꿔 받는다), web 73(+5, `home.test.tsx`), 타입 검사 통과. backend 114, runner 35, inputgen 37은 소스가 바뀌지 않아 다시 돌리지 않았다. 합계 335.
  - 실제 GitHub에서 받기(8080 화면): `https://github.com/spring-projects/spring-petclinic`(Apache 2.0, 3be767b)을 넣고 Enter. 10초쯤 뒤 프로젝트 화면으로 갔고 브랜치 10개, 13MB. 이때는 `{ "/vets" }` 꼴을 못 찾아 "연결 파일 없음"으로 나왔고 그 뒤 2번의 수정을 했다. 받기만 했고 빌드하거나 실행하지 않았다. 확인 뒤 받은 폴더와 등록을 지웠다. 이 저장소는 12/19에 김수빈이 내려받기를 허락한 것과 같은 저장소다.
  - 받아 온 배치로 점검까지(임시 서버 8093, 별도 데이터 폴더): library-service(Claude가 만든 합성 프로젝트, `records/realuse7`의 묶음)를 `data/repos` 아래에 받아 온 것과 같은 모양(브랜치 없는 작업 폴더, 로컬 브랜치 5개, origin 표시)으로 놓고 `check` 실행. R20261221-013236-0bfb, 41.5초, AVAILABLE_NOT_ABOVE_COPIES 위반 1건(합친 결과에서만). 규칙 승인은 임시 서버에 Claude가 REST로 했고 사람의 승인이 아니다.
  - 화면: 첫 화면(저장소 없음, 저장소 1개), 예제 화면, 폭 390. REALUSE-08의 브랜치 B 간격 수정도 함께 보였다.
- 확인하지 못한 것 — GitHub에서 받은 저장소 그대로 점검까지 가는 한 줄기(JSON API이고 기능 브랜치 두 개가 있는 공개 저장소가 필요하다. 위 두 확인을 이어 붙인 것으로 대신했다). 비공개 저장소 받기. 받는 데 오래 걸리는 큰 저장소. 뼈대를 사람이 채워 점검까지 가는 길. Docker 회귀(backend, runner 변경 없음).
- 평가 스냅샷에 미치는 영향 — 없음. backend, runner, inputgen을 바꾸지 않았다.
- 8080 — 재시동으로 내려가 있던 것을 이번 판으로 켰다. `server/bin/mergeguard start`, 세션과 분리, 로그 `server/evidence/2026-12-21-realuse9-8080.log`. 예제 4개는 "예제로 써 보기"에 있고 내 저장소는 비어 있다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 요청 문장(위). 그 밖은 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-21 REALUSE-10 불러온 뒤 점검까지: AI가 초안을 쓰고 사람이 승인 김수빈(요청)

- 해결하려던 문제 — REALUSE-09 보고에서 "불러온 직후 바로 점검이 안 되고 연결 파일과 규칙을 채워야 한다"고 알렸고, 김수빈이 이 한계를 어떻게 풀지 에이전트들과 정해서 진행하라고 했다고 조율 담당이 전했다(2026-12-21 10:41 KST, 김수빈의 문장 자체는 전달받지 못했다). 조율 담당의 방향: 불러오면 AI가 소스를 읽어 연결 파일과 규칙 초안을 채우고, 화면은 초안 확인, 승인, 점검으로 이어지게, 유료 API는 쓰지 않게.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- 검토하고 정한 것
  - AI 작업은 서버가 AI API를 부르지 않고, 기존 변경 분석과 같은 방식으로 사용자의 Claude Code가 MCP 도구로 한다. 화면은 붙여 넣을 명령을 보여 주고 초안이 오면 검토하게 한다. 불러오는 순간 자동으로 채워지지는 않는다(Claude Code에서 명령 한 번이 필요하다).
  - 연결 파일도 규칙처럼 "AI 초안, 사람 승인" 구조에 넣었다. 승인 전에는 점검을 시작하지 않는다.
  - 규칙을 코드에서 자동으로 만드는 것은 위험이 있다: 지금 코드가 틀렸으면 틀린 동작이 규칙이 된다. 그래서 AI가 코드에서 추정한 규칙은 "AI가 제안한 후보"로 따로 표시하고 근거를 붙이게 했으며, 시험에서 본 출력값을 기대값으로 베끼지 못하게 안내에 적었다. 승인은 지금처럼 사람만 한다.
- 바꾼 것
  1. 서버 `CustomProjects.java`: `adapterState`(none, skeleton, ai-draft, ai-rejected, ai-approved, human), `proposeAdapter`, `decideAdapter`, `adapterBlock`. `RunService.java`: 뼈대 그대로이거나 승인 전 초안이면 409 `ADAPTER_NOT_READY`. `AnalysisController.java`: `POST /api/projects/{id}/adapter/decision`(이 서버의 화면에서 온 요청만). `McpController.java`와 `mcp-tools.json`: 도구 `propose_adapter`(14번째 도구, 승인 도구는 여전히 없음), `draft_rules`의 `inferred`와 `basis`, list_projects에 받아 둔 폴더. `AppConfig.java`: 화면 파일을 매번 새로 확인하게(서버를 바꾼 뒤 예전 화면이 남는 것을 확인 중 발견).
  2. 화면 `ProjectScreen.tsx`: "점검 준비" 3단계(연결 파일, 규칙, 점검). AI 초안은 누가 언제 썼는지와 AI의 메모, 보낼 요청, 읽을 표, 기능 구분, 예시 입력을 보여 주고 승인, 거절, 승인 취소 버튼이 있다. 규칙 후보에는 "AI가 제안한 후보"와 근거가 붙는다. 연결 파일이 없으면 Claude Code에 붙여 넣을 명령을 보여 준다.
  3. 플러그인 `skills/setup/SKILL.md`: 화면에서 불러온 프로젝트면 파일을 쓰지 않고 propose_adapter로 내고, 규칙 후보를 세 개 이내로 제안하고, 승인은 사람에게 넘긴다.
  4. 문서 `docs/QUICKSTART.md`, `server/API.md`(v1.5).
- 확인한 것
  - 테스트: server 77(+1), web 75(+2), 타입 검사 통과. backend 114, runner 35, inputgen 37은 소스 변동 없어 다시 돌리지 않았다. 합계 338. web 전체 실행 다섯 번 중 한 번 `custom.test.tsx`의 한 건이 실패했다가 다시 돌리니 통과했다(원인 미확인, 이번 변경 전부터 있던 테스트).
  - 끝까지 한 번(임시 서버 8093, 별도 데이터 폴더, library-service는 Claude가 만든 합성 프로젝트): 받아 온 배치에 연결 파일 없이 등록 → 이 세션의 Claude가 AI 역할로 MCP `propose_adapter`(모델 claude-fable-5-2, 메모 포함)와 `draft_rules`(inferred, 근거 포함)를 호출 → 승인 전 `try library-service feature/lost-book` 통과 → 화면 "점검 준비"에서 연결 파일 승인, 규칙 승인 → "두 브랜치 골라 점검" → R20261221-015039-6029, 43.1초, 규칙 위반 1건. 제출한 인자는 `records/realuse10/`.
  - 위 승인 두 번은 임시 서버에서 Claude가 화면 버튼을 눌러 한 것이다. 사람의 승인이 아니다.
- 확인하지 못한 것 — 별도 Claude Code에서 `/mergeguard:setup <id>`가 이 절차대로 도는 것(플러그인 슬래시 명령은 여전히 미확인. 도구 호출은 같은 MCP 주소로 직접 확인했다). 처음 보는 저장소에서 AI가 쓴 초안의 품질(이번 초안은 이 세션이 12/19에 쓴 연결 파일과 같다). GitHub에서 받은 저장소 그대로의 한 줄기. Docker 회귀(backend, runner 변경 없음).
- 평가 스냅샷에 미치는 영향 — 없음. backend, runner, inputgen을 바꾸지 않았다. 직접 등록 프로젝트의 실행 전 검사가 하나 늘었다(사람이 쓴 연결 파일은 영향 없음).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-21 INTEG-16 실사용 연결 10 판 재검증, PR 7 병합, 화면 점검 김수빈(요청)

- 해결하려던 문제와 기존 동작 — REALUSE-09, 10이 server와 web을 바꾼 뒤 통합 쪽에서 다섯 모듈 테스트를 다시 돌린 적이 없었다. 통합 20차는 디스크 부족으로 server 테스트만 하고 멈췄다. PR 7(`feature/server-ai-setup`)이 열린 채 main에 들어가지 않았다. REALUSE-10은 web 전체 실행 다섯 번 중 한 번 `custom.test.tsx` 한 건이 실패했다고 적었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥. Node 22, Gradle 9.9.4, Docker 28.3.2, 화면은 playwright-core와 설치된 Chrome.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "그리고 지금 완료 안된 작업들 중에서 완료 시킬 수 있는건 다 완료 시키자"(2026-12-21 10:47 KST). 병합은 결정 카드 "검증을 통과한 PR 7과 검증 기록 PR을 GitHub main에 병합할까요?"에서 김수빈이 "둘 다 병합"을 골랐다(11:02 KST). 단계와 금지 사항(8080 유지, 여유 2GB 미만이면 멈춤)은 조율 세션이 전했다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 스냅샷 대조, 설치본 해시 대조, 다섯 모듈 테스트, web 반복 실행, PR 7에 검증 댓글과 merge commit 병합, 8080 화면 점검 2건과 캡처, 기록.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — PR 7과 기록 PR의 main 병합을 김수빈이 결정 카드로 승인했다. 그 밖의 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류 없음. web 흔들림은 전체 5회와 `custom.test.tsx` 단독 10회에서 한 번도 나오지 않았다. REALUSE-10이 본 실패의 원인은 여전히 모른다(재현 안 됨, 고치지 않음). 조율 세션의 PR 7 병합 지시가 두 번 바뀌었고, 김수빈 본인의 답이 온 뒤에 병합했다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew --no-daemon cleanTest test`: backend 114, runner 35, inputgen 37, server 77. `npx vitest run`: web 75. 합계 338건 통과, 실패 0, 오류 0, 건너뜀 0(결과 XML과 vitest JSON으로 확인). 평가 스냅샷(be78fa5d…) 대비 판정 코드, 공지·예약 도메인과 프로브, inputgen src는 바이트 단위로 같다. runner 설치본: runner jar ac2a2c79…, 스크립트 223c925b…, backend jar 1b8d1008…(기록과 같음). 확인하지 못한 내용: Docker 회귀 15경우(소스와 설치본이 그대로라 생략), 승인 전 프로젝트의 ADAPTER_NOT_READY 화면, `mergeguard init` 직접 실행, 플러그인 슬래시 명령, 확장판 기준 새 폴더 재현.
- 관찰 — backend, runner, inputgen의 git 이력은 12/21 10:31에 시작해 그 전 변경 여부는 파일 수정 시각과 스냅샷 대조로만 알 수 있다. 병합된 main(`fe72bc9`)의 트리는 테스트한 `2ab843d`와 같다. 첫 화면 "최근 점검"은 불러온 저장소가 없으면 비어 보이고 예제 이력은 "예제로 써 보기"에 있다.
- 실행 화면 또는 로그 경로 — 각 모듈 `evidence/2026-12-21-<모듈>-mac-realuse10-final.log`, `web/evidence/2026-12-21-web-mac-realuse10-flaky.log`, `server/evidence/2026-12-21-realuse10-screen-log.txt`, `records/screens/2026-12-21-realuse10-*.png`(18장). 근거 항목: STATUS.md 통합 21차.
- 증거 파일 또는 커밋 ID, 실행 ID — PR 7 병합 커밋 `fe72bc9`(테스트한 커밋 `2ab843d`). 실행 ID: 공지 R20261221-020430-a828(위반 8건, 모두 MERGE_ONLY), 예약 R20261221-020548-98a4(위반 3건, 모두 MERGE_ONLY). 8080 PID 81692 그대로(점검 44건).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 INTEG-17 제출 묶음 재작성, 풀어서 실행 확인, 기록 PR 김수빈(요청)

- 해결하려던 문제와 기존 동작 — PR 7 병합 뒤의 main으로 제출 묶음 초안을 다시 만들고, 묶음만 받은 사람이 안내서대로 따라 할 수 있는지 풀어서 확인한 적이 없었다. 그 결과를 저장소 기록에 남기는 일은 저장소 이력 정리가 끝날 때까지 보류돼 있었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥. Java 21.0.8, Git 2.45.1, Docker 28.3.2, Node 20.20.2와 22.23.3.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "그리고 지금 완료 안된 작업들 중에서 완료 시킬 수 있는건 다 완료 시키자"(2026-12-21 10:47 KST), "그리고 이제 깃허브도 하나 만들어서 커밋 및 브랜치 규칙 제대로 하나 만들어서 다 푸시하자, 브랜치들도 기능별로 만들어서 푸시하고 … 이건 앞으로도 계속 그래야 함"(10:26 KST). 기록 PR 병합은 결정 카드 "기록만 담은 PR은 앞으로 제가 확인 뒤 main에 병합할까요?"에서 김수빈이 "기록 PR은 맡김"을 골랐다(11:43 KST). 단계와 금지 사항(force push·이력 재작성·브랜치 삭제 금지, submission/ 커밋 금지, 8080 유지, 빌드·테스트 없음, 여유 2GB 미만이면 멈춤)과 묶음 수치, 저장소 이력이 다시 만들어진 사실은 조율 세션이 전했다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스와 submission/ 문서는 고치지 않았다. 한 일: 묶음 풀어서 실행 확인(11:22~11:41), 저장소 상태 확인, 옛 커밋 ID와 새 ID 대응 찾기, 로그 21개와 캡처 15장을 저장소에 추가(로그 3개는 계정 이름을 가림), 이 기록, 브랜치 `docs/records-integration-22`와 PR.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 소스 변경이 없는 기록 PR의 main 병합을 김수빈이 결정 카드로 맡겼다. 그 밖의 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류 없음. 안내서와 실제가 다른 곳 5가지를 찾았고 고치지 않았다(STATUS.md 통합 22차). 문서 PR 9 병합(당시 `9331b11`)에 해당하는 커밋은 새 이력에서 찾지 못했다. 묶음을 만든 기준 커밋도 확인할 근거를 찾지 못했다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 풀어 놓은 묶음에서: runner `test installDist` 35건, verify-m2 여덟 경우와 verify-booking 일곱 경우 안내서와 같음, 모듈 테스트 114 / 35 / 77 / 37 / 75 실패 0, 8095 서버 기동, 화면 점검 2건. 기록을 쓰는 단계에서는 빌드와 테스트를 하지 않았다. 확인하지 못한 내용: 사람 승인이 필요한 단계(9번 check 위반 1건, 8번 쇼핑몰 점검), GitHub 저장소 불러오기, AI 연결 파일 초안과 `/mergeguard:setup`, `mergeguard try`, Windows, 네트워크 없는 PC.
- 관찰 — 저장소 이력이 다시 만들어진 뒤에도 STATUS.md는 통합 21차, AI_LOG.md는 INTEG-16까지 그대로 있었다. 병합 커밋 제목의 PR 번호(#7, #8, #10)는 옛 저장소 번호이고 새 저장소에는 그 번호의 PR이 없다. init 뼈대를 그대로 등록해도 화면이 "정상"으로 보이는 점은 QUICKSTART의 설명과 다르다.
- 실행 화면 또는 로그 경로 — `records/integration-22/결과.md`, `records/integration-22/logs/`(21개), `records/screens/2026-12-21-integ22-*.png`(15장). 근거 항목: STATUS.md 통합 22차.
- 증거 파일 또는 커밋 ID, 실행 ID — 묶음 SHA-256 e56e41c2…(11:11), e069122e…(11:20). 커밋 대응: `fe72bc9` → `6148b19`, `14a2bc4` → `abf87d3`, `bf2f017` → `21d3410`, `9331b11` → 찾지 못함. 기록 시점 main `21d3410`. 실행 ID: 공지 R20261221-023704-00c4(위반 8건, 모두 MERGE_ONLY), 예약 R20261221-023804-6fa2(위반 3건, 모두 MERGE_ONLY). 8080 PID 81692 그대로.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 REALUSE-10b 내용이 빈 뼈대를 "정상"으로 보여 주던 것 수정 김수빈(요청 범위, 통합 22차 발견)

- 해결하려던 문제 — `mergeguard init`이 만든 뼈대(요청 본문과 입력 형식이 빈 파일)를 그대로 등록하면 doctor와 프로젝트 화면이 "연결 파일 정상", "예시 입력 정상"으로 보였다. 통합 22차가 찾았고 조율 담당이 전했다. GitHub에서 받을 때 만든 뼈대만 표시(skeletonSha)로 알아보고 있었기 때문이다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- 바꾼 것 — server `CustomProjects.java`: 뼈대를 내용으로도 알아본다(입력 형식에 정의한 값이 없고, 본문을 보내는 요청의 본문이 모두 빔). 그런 파일은 연결 파일과 예시 입력 항목이 "작성 필요"로 나오고 점검 시작도 막힌다(`ADAPTER_NOT_READY`). 본문이나 입력 형식을 채우면 풀린다.
- 근거 — server 테스트 77건 통과(`RealUseCliTest`: 뼈대 등록 뒤 "작성 필요"이고 doctor가 0이 아님, 채운 뒤 "연결 파일 정상"). web은 바꾸지 않았다.
- 알아 둘 것 — 입력을 전혀 받지 않고 본문도 없는 요청만 보내는 연결 파일을 사람이 일부러 쓰면 이 검사에 걸린다. 입력 형식에 값 하나를 정의하면 풀린다.
- 평가 스냅샷에 미치는 영향 — 없음(backend, runner, inputgen 변경 없음).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-21 INTEG-18 PR 2(빈 뼈대 "작성 필요") 확인 뒤 병합, 기록 PR 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 실사용 작업이 올린 PR 2(`fix/server-empty-skeleton`)를 main에 합쳐도 되는지 확인하고, 이상이 없으면 병합하는 일.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥. Java 21.0.8, Node 22.23.3.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 원문: "ㄱㄱ, 별 이상없으면 머지"(2026-12-21 11:56 KST, PR 2 병합 여부를 묻는 글에 대한 답). 단계와 금지 사항(8080 재시작 금지, `gradlew --stop` 금지, submission/ 수정 금지, 제출 묶음 만들지 않기)은 조율 세션 전달. 기록 PR 병합은 결정 카드 "기록 PR은 맡김"(11:43 KST)에 따른다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 소스는 고치지 않았다. 한 일: PR 2 diff 검토, 다섯 모듈 테스트, PR 2 병합, 맥 폴더를 main에 맞춤, 8080 판 확인, 예제 점검 2건, 테스트 로그 5개와 이 기록, 브랜치 `docs/records-integration-23`과 PR.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — PR 2 병합은 김수빈의 위 말("별 이상없으면 머지")에 따른 것이다. 코드 내용에 대한 사람 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 제품 쪽 오류 없음. 처음 돌린 `./gradlew test`가 네 모듈 모두 UP-TO-DATE로 끝나 테스트가 실제로 실행되지 않았다(로그의 `> Task :test UP-TO-DATE`로 알았다). `cleanTest test`로 다시 돌려 해결했다. 검토 중 main에 PR 3(README)이 먼저 병합돼 병합 가능 여부를 다시 확인했다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — PR 2 HEAD `6852bb6`에서 `./gradlew cleanTest test`: backend 114, runner 35, inputgen 37, server 77. `npm test`: web 75. 합계 338건 통과, 실패 0, 오류 0, 건너뜀 0. 확인하지 못한 내용: 빈 뼈대를 등록한 프로젝트의 "작성 필요" 화면과 doctor 출력(8080에 그런 프로젝트가 없고 새로 등록하지 않음), PR 3을 합친 뒤 상태의 테스트, 화면 캡처, 콘솔 오류·가로 넘침 측정, Docker 회귀.
- 관찰 — 켜져 있는 8080의 jar 안 `CustomProjects.class`는 PR 2 소스를 컴파일한 클래스와 SHA-256이 같다(7cb661a3…). `emptySkeleton`은 입력도 본문도 없는 연결 파일을 사람이 일부러 쓴 경우에도 걸린다.
- 실행 화면 또는 로그 경로 — 각 모듈 `evidence/2026-12-21-<모듈>-mac-realuse11-final.log`(web 로그는 맥 계정 이름을 `USER`로 가림). 근거 항목: STATUS.md 통합 23차.
- 증거 파일 또는 커밋 ID, 실행 ID — PR 2 병합 커밋 `412011d`(테스트한 커밋 `6852bb6`). 실행 ID: 공지 R20261221-030731-80a4(위반 8건, 모두 MERGE_ONLY), 예약 R20261221-030846-7795(위반 3건, 모두 MERGE_ONLY). 8080 PID 83830 그대로(점검 46건).
- 다음 작업 — 다른 포트와 임시 폴더에서 `mergeguard init` 뼈대를 등록해 "작성 필요"가 화면과 doctor에 나오는지 직접 본다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 DEPLOY-01 내려받아 바로 쓰는 실행 묶음 김수빈(요청)

- 해결하려던 문제 — 김수빈이 "결국에는 배포까지 다 끝내야 하는데 어떻게 할 생각이야"라고 물었고(2026-12-21 12:58 KST), 조율 담당이 단계 계획을 세워 1단계(실행 묶음, 설치 스크립트, 태그 시 Releases 자동 업로드, 새 폴더 기준 확인)를 맡겼다. 지금까지는 소스 폴더를 받아 Gradle과 Node로 빌드해야만 쓸 수 있었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- 바꾼 것
  1. `packaging/mergeguard`: 설치본용 터미널 명령. 프로그램은 설치 폴더에서 읽고, 등록한 프로젝트와 기록은 `~/.mergeguard`(MERGEGUARD_HOME)에 둔다. 빌드를 하지 않으므로 Gradle과 Node가 필요 없다. `version` 명령 추가.
  2. `packaging/build-dist.sh`: 서버 jar, 실행기, 빌드한 화면, 명령, 예시 입력 형식, 플러그인, 문서를 `mergeguard-<판>.tar.gz`와 `.sha256`으로 묶는다. 켜져 있는 서버의 jar는 건드리지 않는다(`libs-dist`에 따로 빌드). 묶음에 `.env`, `project.json`, 로그, 홈 폴더 경로가 섞이면 실패한다.
  3. `packaging/install.sh`: 묶음을 받아(또는 `--from`으로 받은 파일) sha256을 대조하고 `~/.local/share/mergeguard/<판>`에 풀어 `~/.local/bin/mergeguard`를 건다. 관리자 권한을 쓰지 않는다. 저장소가 비공개인 동안에는 로그인한 `gh`로 받는다.
  4. `.github/workflows/release.yml`: `v*` 태그를 올리면 테스트, 묶음 만들기, 설치해 켜 보기, Release 업로드. 묶음 관련 PR에서는 만들고 설치해 켜 보는 것까지만 한다.
  5. server: `Install.java`(설치본이면 실행기, 명령, 플러그인 위치를 설치 폴더에서 찾음), `application-dist.yml`(설치본 설정, 소스 폴더의 실험 저장소 목록은 비움), `/api/system`에 `version`. 테스트 `InstallTest` 2건.
  6. `VERSION` 0.9.0, 문서 `packaging/INSTALL.md`, README "써 보기".
- 확인한 것
  - server 테스트 79건 통과(+2). backend, runner, inputgen, web 소스는 바꾸지 않았다. 합계 338 → 340.
  - 묶음 22.5MB. 별도 폴더(설치 폴더, 명령 폴더, 작업 폴더 모두 임시 경로)에 `install.sh --from`으로 설치 → `mergeguard version` → 8094로 `start`(Docker 격리) → `/api/system` version 0.9.0, 화면 200, 프로젝트 목록 빈 값 → 합성 예제 stockroom의 복사본을 `register`, `draft-rule`, `try`, `check`: R20261221-040438-b3b0, 규칙 위반 1건(재고 16 > 10), 종료 코드 1. 작업 폴더에만 자료가 생겼다. 끝난 뒤 서버와 임시 폴더를 지웠다.
  - 이 확인에서 규칙 승인은 Claude가 REST로 했다. 사람의 승인이 아니다.
- 확인 중 찾아 고친 것 — 화면 빌드에 든 예시 실행 기록(`web/dist/fixtures`)에 이 PC의 홈 폴더 경로가 들어 있어 묶음에서 뺐다. 저장소의 `web/public/fixtures`에는 그대로 있으므로 공개 전환 전에 정리해야 한다.
- 확인하지 못한 것 — GitHub Actions에서 실제로 도는 것(PR을 올리면 묶음 만들기와 설치 확인이 돈다. 태그 경로와 Release 업로드는 태그를 올려야 확인된다. 태그는 올리지 않았다). 받는 것부터 하는 `install.sh`(Release가 아직 없다). 이 PC가 아닌 깨끗한 PC, Linux, Java가 없는 환경에서의 안내 문구. 화면에서 불러오기부터 하는 흐름은 설치본에서는 API 응답만 봤다.
- 평가 스냅샷에 미치는 영향 — 없음(backend, runner, inputgen 변경 없음. 소스 폴더에서 켤 때의 경로와 설정은 그대로).
## 2026-12-21 DEPLOY-02 AI 없이 시험 입력 만들기 (targeted-v1) 김수빈(요청)

- 해결하려던 문제 — 김수빈: "그 사람이 아무런 ai를 안 써도 모든 기능 사용할 수 있게 만들어야지"(2026-12-21 13:00 KST, 조율 담당이 원문을 붙여 전달). 지금까지 시험할 상황은 등록한 예시 하나이거나 Claude Code의 제안뿐이었다. 조율 담당의 방향 가운데 "LLM 없는 똑똑한 입력 생성기"를 먼저 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- 바꾼 것
  1. inputgen `TargetedInputGenerator`(targeted-v1), `DiffHints`: 유효한 입력 하나에서 출발해 한 군데씩 바꾼 후보를 만든다. 겹침(같은 종류의 ID 목록 둘이 같은 대상을 가리킴), 맞닿음(정수 둘을 같게, 1 크게, 1 작게. 셋이면 합과 맞춤), 변경에 적힌 숫자, 경계 순이다. 두 브랜치의 변경에서는 글자만 본다(입력 항목 이름이 바뀐 줄에 나오는지, 적힌 숫자). 실행 결과는 보지 않는다. 유효하지 않은 후보는 버리고 다음 후보를 쓴다. `mergeguard-inputs generate --method targeted`.
  2. server: `POST /api/analyses`에 `engine: "builtin"`이면 서버가 바로 입력을 만들어 끝난 분석으로 돌려준다. engine은 `mergeguard`/`targeted-v1`로 적는다. API 1.6.
  3. web: "시험 상황 자동으로 만들기" 버튼. 분석 화면과 결과 화면에서 AI가 한 일처럼 적지 않고 "AI 아님"을 밝힌다.
- 확인한 것
  - 테스트: inputgen 44건(+7), server 78건(+1), web 76건(+1), 타입 검사 통과. server는 inputgen의 마지막 수정(한 묶음 안의 값 맞추기) 뒤에는 다시 돌리지 않았다.
  - 공개 실험 저장소에서 실제 실행(임시 서버 8095, Docker, 제안마다 Claude가 실행 버튼에 해당하는 API를 불렀다). 기록은 `inputgen/evidence/2026-12-21-targeted-public-labs.txt`.
    - notice-lab(department + keyword): 5개 중 4개 규칙 위반, 대조용 1개 문제 없음.
    - booking-lab(extend + book): 5개 중 1개 규칙 위반(새 예약 시작을 기존 끝 + 연장 시간보다 1 작게 맞춘 것).
    - shop-lab(coupon + point): 5개 모두 문제 없음. 변경에 적힌 숫자 409(HTTP 상태 코드)를 가격에 넣는 후보만 나왔다. 가격, 쿠폰, 포인트가 한 주문 안에 있어 "같은 묶음은 건너뛴다"는 규칙에 걸렸기 때문이다. 그 뒤 한 묶음 안의 값끼리도 맞추게 고쳤고 단위 테스트는 통과했지만, 고친 판으로 다시 실행하지는 못했다.
    - stockroom(cancel-order + deferred-stock): 5개 중 4개 규칙 위반, 1개 판정 보류. 다만 이 프로젝트는 등록한 예시 입력이 이미 위반을 내므로 생성기의 효과를 보여 주지 못한다.
- 확인하지 못한 것 — 무작위 방식과의 비교 실행(스크립트의 요청 필드 이름을 틀려 한 건도 돌지 않았고, 고쳐서 다시 돌리던 중 디스크 여유가 1.1GB로 내려가 멈췄다). 고친 판의 shop-lab 실행. 평가 20건.
- 설계에서 조심한 것 — 공개 예제의 버그를 아는 상태에서 만든 방법이라 그 예제에 맞춰졌을 수 있다. 예제 이름이나 값을 코드에 넣지 않았고 일반 규칙(같은 종류의 목록, 범위가 비슷한 정수)만 썼지만, 처음 보는 저장소에서의 성능은 평가 20건으로 따로 재야 한다.
- 평가 스냅샷에 미치는 영향 — 기존 방식(EXISTING, RANDOM, AI)의 생성, 가져오기, 집계 코드는 바꾸지 않았다. `generate` 명령에 `--method targeted` 선택지가 생겼을 뿐이고 빼면 예전과 같다. backend, runner 변경 없음.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — AI를 쓰지 않는 사용자도 모든 기능을 쓸 수 있어야 한다는 것은 김수빈이 정했다(12/21, `records/additions/2026-12-30-team-lead-confirmations.md` 3절). 코드를 줄 단위로 검토한 기록은 없다.
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-21 FIX-FORM 다른 사이트의 폼으로 실행과 결정을 시킬 수 있던 문제 김수빈(요청 범위, 통합 작업의 검토에서 나옴)

- 해결하려던 문제 — 실행 시작(`POST /api/runs`), 제안 실행, 제안과 규칙 결정 같은 요청이 Origin을 보지 않았다. 사용자가 서버를 켠 채 다른 사이트를 열면 그 페이지의 폼이 이 PC에서 실행을 시작하거나 결정을 남길 수 있었다. 규칙과 제안의 결정은 사람만 해야 한다는 원칙에도 어긋난다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- 바꾼 것 — server `FormPostGuard`(모든 요청에 거는 필터). 바꾸는 요청은 본문이 있으면 `Content-Type: application/json`이어야 하고(415 `JSON_REQUIRED`), Origin이 있으면 이 서버의 화면이어야 한다(403 `FORBIDDEN_ORIGIN`). `server/API.md`에 적었다.
- 확인한 것 — 테스트 `FormPostGuardTest` 3건: 폼 형식 세 가지와 형식 없는 본문이 실행, 분석, 결정, 가져오기, MCP 주소 모두에서 415. 다른 사이트와 `null` Origin은 JSON이어도 403. Origin 없는 JSON(터미널, 플러그인), 같은 출처의 화면 요청, 본문 없는 재실행은 그대로. server 전체 83건 통과(이 PC, CLI와 MCP를 실제 HTTP로 부르는 기존 테스트 포함).
- 확인하지 못한 것 — 실제 브라우저에서 다른 사이트의 폼으로 시도해 보지는 않았다. 이 PC의 다른 프로그램이 Origin 없이 JSON으로 부르는 것은 여전히 막지 못한다(문서의 알려 둔 한계와 같다).
- 평가 스냅샷에 미치는 영향 — 판정과 실행 동작은 바꾸지 않았다. 요청을 받는 조건만 좁혔고, 평가 스크립트처럼 JSON으로 보내는 요청은 그대로 된다. 본문을 Content-Type 없이 보내던 스크립트가 있다면 415가 된다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-21 INTEG-19 흔들리는 테스트 수정, release 권한 축소, PR 9·13·12 병합 김수빈(요청)

- 해결하려던 문제와 기존 동작 — server `RunApiTest`의 대기열 진행 상황 테스트가 가끔 실패했다(PR 5 확인 때 3회 중 1회). `release.yml`의 묶음 작업이 PR에서도 저장소 쓰기 권한으로 돌았다. 열린 PR 9를 검토하고, 검사를 통과한 PR을 main에 합치는 일.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥의 별도 클론. Java 21.0.8. 검증은 주로 GitHub Actions(ubuntu, Java 21, Node 22).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 시작 메시지 원문: "ㄱㄱ"(13:22 KST). 병합 근거 원문: 결정 카드 "검사를 통과한 PR 9, 13, 12와 그 기록 PR을 main에 병합할까요?"에서 "모두 병합"(13:59 KST). 작업 범위와 금지 사항(다른 폴더와 8080 건드리지 않기, `gradlew --stop` 금지, 태그·Release·공개 전환 금지, 디스크 기준)은 조율 세션 전달. 중간에 범위가 바뀌었다: PR마다 테스트를 돌리는 워크플로는 PR 6이 이미 해서 뺐고, 맥에서의 빌드와 테스트는 디스크 부족으로 중단했다.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 테스트 2개 파일(가짜 실행기의 멈춤 신호, 그 신호를 기다린 뒤 한 번 읽기), `release.yml`(읽기 전용 `bundle`과 태그 전용 `publish`로 분리). 처음 맡은 것 가운데 PR 테스트 워크플로는 만들지 않았다. PR 6 사후 검토와 PR 9 검토는 읽기만 했다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 병합은 김수빈의 결정 카드 답에 따른 것이다. "할 수 있는거 ㄱㄱ"(13:52 KST)는 Release·공개 시점·옛 저장소 삭제를 묻는 글에 대한 답이어서 병합 근거로 쓰지 않았고, 카드 답이 올 때까지 병합을 미뤘다. 코드 내용에 대한 사람 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 증상: `expected: <running> but was: <pending>`. 원인: 가짜 실행기가 BASE 관측을 쓴 뒤에 A 폴더를 만드는데 테스트가 BASE 관측만 보고 읽었다. 확인 방법: 그 사이에 임시 지연 0.4초를 넣어 같은 메시지로 재현(1회 중 1회 실패). 수정: 멈춤 신호를 기다린 뒤 읽기. 임시 지연을 둔 채 통과. 그 밖에 반복 실행 스크립트가 처음에 `-q` 때문에 통과 줄을 못 찾아 10회를 모두 실패로 셌다(테스트는 통과했다). 통과 줄이 보이게 다시 20회 돌렸다. 20회 중 1회는 Gradle 빌드 프로세스가 사라져 테스트가 시작되지 않았다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥: `./gradlew --no-daemon cleanTest test --tests 'mergeguard.server.RunApiTest.한_번에_하나씩*'` 20회 중 19회 통과, 1회 무효. 자동 검사: PR 13 HEAD `05e28b4` 6개 통과, PR 12 HEAD `02c3986` 7개 통과와 `publish` 건너뜀, PR 9 HEAD `364247b` 7개 통과와 Pages 배포 건너뜀, 병합 뒤 main `08b99f7` ci 6개 통과. 테스트 건수는 세지 않았다(자동 검사의 통과 여부만 봤다). 확인하지 못한 내용: 20회 0실패, 맥에서의 server 전체 테스트, 태그 경로, 화면, Docker 회귀.
- 관찰 — PR 6은 검토 전에 이미 병합돼 있었다. 작업하는 동안 main에 PR 7, 8, 10, 11, 14가 들어갔다. PR 13과 12의 검사는 PR 9 병합 전 main 기준이었고, 합친 상태는 main의 ci로 확인했다. main에 push가 이어지면 앞선 커밋의 ci가 취소된다(`bf1a560`, `f76301a`). CONTRIBUTING.md에 `ci/` 종류가 없어 브랜치를 `chore/repo-release-permissions`로 했다.
- 실행 화면 또는 로그 경로 — 맥의 반복 실행 로그는 임시 폴더에만 있고 저장소에 넣지 않았다. 자동 검사 결과는 각 PR의 check-runs. 근거 항목: STATUS.md 통합 24차.
- 증거 파일 또는 커밋 ID, 실행 ID — PR 9 병합 `bf1a560`, PR 13 병합 `f76301a`(수정 커밋 `05e28b4`), PR 12 병합 `08b99f7`(수정 커밋 `02c3986`). 조율 세션 전달로 적는 것: PR 4 병합 `236fe29`, PR 5 병합 `cff1194`(검토 커밋 `305bb6d`).
- 다음 작업 — 디스크 여유가 돌아오면 `RunApiTest` 진행 상황 테스트만 20회 반복해 0실패인지 확인한다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 DEPLOY-03 AI 연결과 GitHub 로그인 김수빈(요청)

- 해결하려던 문제 — 김수빈: "사용자가 가지고 있는 ai 아무거나 바로 연결되게 해도 되고", "바로 ai 연결 누르면 ai 로그인 창 뜨면서 로그인 하고 연결되게 가능?", "그러면 이 앱에서 로그인이 필요한건 ai 로그인, 깃허브 로그인 두개네?"(2026-12-21, 조율 담당이 원문을 붙여 전달). Claude Code가 없는 사람도 가진 AI로 변경의 뜻을 읽은 시험 상황을 받을 수 있어야 하고, 비공개 저장소를 주소만으로 가져올 수 있어야 한다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- 바꾼 것
  1. server: `AiSettings`, `AiClient`, `AiAssist`, `ConnectController`, `GitHubLogin`, `SameOrigin`, `Secrets`. `/api/ai*`(연결 저장, 시험, 끊기, OpenRouter OAuth PKCE 로그인), `POST /api/analyses`의 `engine: "connected"`, `/api/github*`(기기 인증), 로그인 토큰으로 저장소 받기. API 1.7.
  2. web: 위쪽 메뉴 "연결"(AI 연결, GitHub 로그인), "병합 전 점검"의 "연결한 AI에게 맡기기", 분석 화면의 서비스 이름 표시.
  3. 문서: `server/API.md` 1.7, `docs/QUICKSTART.md`, `docs/MCP-CLIENTS.md`(Cursor, VS Code, Gemini CLI, Codex).
  4. 결함 수정: 내장 생성기 제안을 실행한 기록의 source가 `claude-code:`로 남던 것을 제안을 만든 도구 이름으로 적게 했다.
- 근거로 읽은 공식 문서 — OpenRouter OAuth PKCE(`openrouter.ai/docs/guides/overview/auth/oauth`), Gemini의 OpenAI 호환 주소(`ai.google.dev/gemini-api/docs/openai`), GitHub 기기 인증(`docs.github.com`의 "Authorizing OAuth apps" device flow), Anthropic 호출은 공식 Java SDK 3.24.0.
- 확인한 것
  - 테스트: server 88건(+8, `ConnectTest`), web 80건(+4), 타입 검사 통과. 이 PC에서 실행했다. 바깥 서비스(OpenRouter, Anthropic, OpenAI 호환, GitHub)는 테스트 안의 가짜 서버가 답했고 유료 호출은 없다.
  - 테스트가 보는 것: 키가 응답과 다시 읽은 설정에 나오지 않음, 키 파일 권한 rw-------, 다른 출처 요청 403, state가 틀리거나 다시 쓴 OpenRouter 코드 거절, AI가 낸 틀린 입력은 invalid로 남고 실행되지 않음, AI 실패 메시지에 키가 섞이지 않음, GitHub 토큰이 응답에 없음, 만료 시 새로 받기.
  - 실제 화면(임시 서버 8096): "연결" 화면이 뜨고, "GitHub 로그인"을 누르면 GitHub가 실제 코드를 내줬다(등록한 OAuth 앱의 기기 인증이 켜져 있다는 뜻. 코드는 넣지 않고 취소했다). OpenRouter 로그인 주소가 열린다(HTTP 200). 틀린 state의 콜백은 실패 화면으로 돌아간다.
  - `/mcp`가 Claude Code가 아닌 일반 요청에 답함. Codex CLI 0.165.0이 주소 설정을 streamable_http로 읽음(설정 파일은 바꾸지 않았다).
  - 무작위 방식 비교(남은 것): booking-lab은 무작위 5개 중 1개 위반, 맞춘 방식도 5개 중 1개 위반으로 같다. shop-lab은 고친 뒤 4개 중 1개 위반(다섯째는 못 돌림). 앞서 notice-lab도 4 대 4였다. 공개 예제 셋 가운데 맞춘 방식이 무작위보다 낫다는 결과는 하나도 없다. shop-lab은 무작위 생성기가 없어 비교하지 못했다.
- 확인하지 못한 것 — 실제 OpenRouter 로그인 끝까지(계정 필요), 실제 키로 한 AI 호출과 그 제안의 품질, Anthropic의 대체 모델(fallbacks) 경로가 실제 API에서 도는지, GitHub 로그인을 끝낸 뒤 비공개 저장소 받기, Cursor·VS Code·Gemini CLI에서의 실제 연결, Codex에서 도구를 실제로 부르기. 내장 무료 모델(2b)은 아직 없다.
- 덧붙임(같은 날, 통합 작업의 검토를 받아 고친 것)
  1. 저장된 키가 다른 주소로 나갈 수 있던 결함: 키를 비워 저장하면 같은 서비스의 키를 다시 썼는데, `compatible`과 `local`은 주소를 바꿀 수 있어 연결 시험 때 저장된 키가 새 주소로 나갈 수 있었다. 이제 서비스와 주소가 모두 같을 때만 다시 쓰고, 아니면 버린다.
  2. 모든 요청에 Host 검사(`localhost`, `127.0.0.1`, `[::1]`만, 아니면 403 `FORBIDDEN_HOST`). 키와 토큰을 다루는 요청과 `engine: "connected"`는 Origin이 없어도 거절한다(화면에서만).
  3. "이 PC의 모델"은 이 PC 안의 주소만 받게 하고 안내 문구를 그에 맞췄다. 다른 주소는 "OpenAI 호환 주소"로 연결한다.
  4. GitHub 권한: 비공개 저장소를 받으려면 OAuth 앱에서는 `repo`가 필요하다(읽기 전용 범위가 없다). 그대로 두고 화면에 이유를 적었다. 읽기 전용으로 좁히려면 GitHub App(Contents 읽기)으로 바꿔야 한다. 하지 않았다.
  5. 토큰 만료: 실제 로그인을 끝내 보지 않아 응답에 만료 시간이 오는지 확인하지 못했다. Client ID가 `Ov23li`로 시작해 OAuth 앱으로 보이고, OAuth 앱 토큰은 만료되지 않는 것으로 안다(추정). 코드는 만료 시간과 새로 받기용 토큰이 오면 쓰고, 안 오면 만료 없는 토큰으로 다룬다. 가짜 응답 테스트는 만료되는 쪽만 있다.
  - 테스트: server 89건 통과(이 PC). Host 검사가 모든 요청에 걸리므로 127.0.0.1이나 localhost가 아닌 이름으로 서버를 열던 사용법은 막힌다(영향: 지금까지 문서에 그런 사용법은 없다).
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen의 판정과 실행 코드는 바꾸지 않았다. server에서 바뀐 실행 관련 동작은 제안 실행 기록의 `source` 글자뿐이고(판정과 무관), 새 엔진은 `engine: "connected"`를 줄 때만 돈다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — GitHub OAuth 앱 등록과 Client ID 전달(김수빈). 그 밖은 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-21 INTEG-20 PR 16(AI 연결과 GitHub 로그인) 검토·재검토 뒤 병합 김수빈(요청)

- 해결하려던 문제와 기존 동작 — PR 16은 사용자의 AI 키와 GitHub 토큰을 이 PC에 저장하고 사용자의 키로 바깥 AI 서비스를 부르는 기능을 더한다. 제품 규칙("유료 API를 전제하지 않는다", "인증값을 수집하지 않는다")과 맞닿아 있어, 코드 검토와 별개로 넣을지 말지를 사람이 정해야 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥의 별도 클론(읽기 전용으로 씀). 검증은 GitHub Actions의 자동 검사.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 병합 근거 원문: 결정 카드 "정해 주세요: 외부 AI 키 저장과 유료 호출 기능(PR 16)을 제품에 넣을까요?"에서 "넣기"(14:27 KST). 카드 설명: "지금 main에 병합해요. 규칙에 선택 기능 예외를 적어요". 검토 항목 7개와 금지 사항(맥 빌드·테스트 금지, 다른 폴더와 8080 건드리지 않기, 실제 로그인·토큰 발급 금지, 태그·Release·공개 전환 금지, 디스크 기준)은 조율 세션 전달.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 코드를 쓰지 않았다. 첫 검토에서 막음 2개와 권고 3개를 냈고(아래), 브랜치 쪽 작업이 고쳐 올린 것을 다시 읽었다. 이 항목에서 바꾼 파일은 기록 2개와 `CLAUDE.md` 한 줄(외부 AI 연결과 GitHub 로그인은 사용자가 직접 켜는 선택 기능이라는 예외)이다.
- 첫 검토에서 찾은 점(HEAD `8a54390`, 조율 세션 전달로 적는다) — 막음: main 충돌과 HEAD 자동 검사 없음; `PUT /api/ai`에 키를 비워 보내면 저장된 키를 다시 쓰는데 `compatible`·`local`은 주소를 바꿀 수 있어 `/api/ai/test`로 키가 새 주소에 나가는 경로. 권고: Host 미확인(DNS 리바인딩, Origin 없는 요청 통과), `engine: "connected"`에 Origin 검사 없음, `local` 안내 문구.
- 재검토 결과(HEAD `3657d2d`) — 다섯 가지 모두 코드에서 고쳐진 것을 확인했다. 키는 서비스와 주소가 모두 같을 때만 다시 쓰고, 모든 요청에 Host 검사가 걸리며, 키·토큰을 다루는 요청과 `engine: "connected"`는 Origin이 없으면 403이고, `local`은 `localhost`·`127.0.0.1`·`[::1]`만 받는다. `backend/`, `runner/` 변경은 0건이다. 자세한 판단은 STATUS.md 통합 25차.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 기능을 제품에 넣는 결정과 규칙에 예외를 적는 결정은 김수빈의 카드 답이다. 코드 내용에 대한 사람 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 첫 검토의 키 경로: 원인은 키를 다시 쓸 조건이 서비스 이름뿐이던 것. 브랜치 쪽이 주소까지 같아야 하도록 고쳤고, 테스트가 주소를 바꾼 뒤 실제로 나간 요청의 Authorization을 본다. 해결됨. 그 밖에 검토 중 셸에서 `$R:server/...` 꼴이 zsh 수식어로 풀려 `git show`가 실패해 `"${R}:..."`로 다시 읽었다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥에서 실행한 테스트 없음. 자동 검사: PR 16 HEAD `3657d2d` 7개 통과와 Pages 배포 건너뜀. 테스트 건수는 세지 않았다. 확인하지 못한 내용: 실제 OpenRouter·GitHub 로그인, 실제 키 호출, 토큰 만료, 맥 로컬 테스트, 화면.
- 관찰 — 남은 점 세 가지: 제안 실행·decision·`POST /api/runs`에 Origin 검사 없음(이 PR 전부터 있던 것, 열린 PR 19가 같은 주제로 보임), `cors-origins`의 호스트가 Host 허용 목록에 들어감(문서 문구는 브랜치 쪽 커밋 `2d07abc`가 고쳤고, PR 16 병합 뒤에 올라와 이 기록 PR에 옮겨 담았다), OpenRouter 콜백에 아무 요청이 들어오면 진행 중인 로그인이 취소됨. 병합 근거로 쓴 것은 14:27 KST 카드 답뿐이다. 세션을 시작한 글("너가 허용해 허락함", 12월 18일)은 이 PR보다 앞선 것이라 근거로 쓰지 않았다.
- 실행 화면 또는 로그 경로 — 자동 검사 결과는 PR 16의 check-runs. 근거 항목: STATUS.md 통합 25차.
- 증거 파일 또는 커밋 ID, 실행 ID — PR 16 병합 `09ae645`(HEAD `3657d2d`, 병합 직전 main `c994ba0`). 브랜치 쪽 수정 커밋 `342b276`, `bea003e`, `3657d2d`, main 병합 `12a5b05`.
- 다음 작업 — PR 19(`fix/server-form-post`)를 검토해 남은 Origin 검사가 메워지는지 확인한다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 DEPLOY-04 키도 계정도 없이 쓰는 이 PC의 무료 모델 김수빈(요청)

- 해결하려던 문제 — 김수빈: "그 사람이 아무런 ai를 안 써도 모든 기능 사용할 수 있게 만들어야지"(2026-12-21, 조율 담당이 원문을 붙여 전달). AI 없이 만드는 입력(DEPLOY-02)은 코드의 뜻을 읽지 못한다. 키도 계정도 없는 사람이 변경의 뜻을 읽은 제안을 받을 길이 필요하다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥. 받는 모델은 Ollama 라이브러리의 `qwen2.5-coder:1.5b`(라이브러리 표기 986MB).
- 바꾼 것
  1. server `LocalModel`: Ollama가 켜져 있는지 보고(`/api/tags`), 사용자가 화면에서 누르면 모델을 받고(`/api/pull`, 진행 표시) "이 PC의 모델"로 연결한다. `GET /api/ai/local`, `POST /api/ai/local/setup`(화면에서만).
  2. server `AiClient`: 이 PC의 모델에 시험 상황을 맡길 때 답을 JSON으로 달라고 요청에 적는다(`response_format`). 다른 서비스에는 보내지 않는다.
  3. web: 서비스에서 "이 PC에서 도는 모델"을 고르면 상태에 따라 설치 안내, "무료 모델 받아서 연결"(받을 것과 크기를 먼저 적음), 진행률을 보여 준다.
  4. `.github/workflows/local-model.yml`과 `LocalModelLiveTest`: GitHub Actions에서 진짜 Ollama를 설치해 모델 받기, 연결, 연결 시험, 시험 상황 제안까지 해 본다. 평소 테스트에서는 건너뛴다.
- 근거로 읽은 공식 문서 — Ollama API(`docs.ollama.com/api/pull`: 진행은 `status`, `total`, `completed` 줄로 오고 끝은 `status: success`), OpenAI 호환(`docs.ollama.com/api/openai-compatibility`: `/v1/chat/completions`가 `response_format`을 받음).
- 확인한 것 — server 92건 중 91건 실행해 통과, 1건(진짜 모델 테스트)은 이 PC에서 건너뜀. web 82건 통과. 가짜 응답으로 본 것: 꺼져 있으면 받지 않음, 화면이 아닌 요청은 내려받기를 시작하지 못함, 받은 뒤 연결됨, 받기 실패 이유 표시, 이미 있으면 다시 받지 않음, 키를 보내지 않음.
- 확인하지 못한 것 — 이 맥에서는 모델을 받지 않았다(조율 담당이 정한 범위). 진짜 모델로 도는지, 작은 모델의 제안이 쓸 만한지는 GitHub Actions 결과로만 볼 수 있고, 이 기록을 쓰는 시점에는 그 결과를 보지 못했다. 실제 화면에서 받기 진행률이 보이는 모습도 보지 못했다.
- 덧붙임(같은 날, GitHub Actions에서 진짜 모델로 실행한 결과, 실행 50736722487) — 끝까지 돌았다: Ollama 설치, 앱이 `qwen2.5-coder:1.5b`를 받아 연결, 연결 시험 통과, 시험 상황 제안까지 1분 46초(제안 생성 69초, GPU 없는 러너). 첫 실행은 러너에 systemd가 없어 Ollama 서비스가 켜지지 않아 실패했고, 작업에서 직접 켜게 고쳤다.
  - 제안의 질은 낮다. 3개를 요청해 3개가 왔고 형식 검사를 통과한 것은 1개다(1개는 가격이 형식의 최댓값을 넘었고, 1개는 다른 제안과 내용이 같았다). 통과한 1개(가격 500000, 쿠폰 3000, 포인트 2000)는 두 변경이 부딪히는 상황이 아니다. 요약과 이유는 한국어로 쓰라는 지시와 달리 영어였고, 변경에 없는 조건(가격 500000 이하/이상)을 지어냈다.
  - 따라서 이 기능이 보여 준 것은 "키와 계정 없이 끝까지 돈다"까지다. 작은 모델의 제안이 충돌을 찾는 데 쓸 만하다는 근거는 없다. 한 번의 실행, 한 예제 기준이다. 틀린 설명이 화면에 그대로 보이는 점은 사용자가 알아야 해서 문서와 화면 안내에 적었다.
- 결정 — 모델 실행기를 직접 넣지 않고 Ollama에 맡긴다. 실행 파일을 내려받아 돌리는 코드를 넣으면 운영체제별 배포와 검증을 떠안아야 한다. 대신 사용자가 Ollama를 먼저 설치해야 한다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen은 바꾸지 않았다. 새 기능은 사용자가 연결했을 때만 돈다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

## 2026-12-21 INTEG-21 PR 19(폼 요청 차단)·PR 21(이 PC의 무료 모델) 검토 뒤 병합 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 통합 25차에 남은 점(제안 실행·decision·`POST /api/runs`에 Origin 검사 없음)을 메우는 PR 19와, 키도 계정도 없이 쓰는 무료 모델 기능 PR 21을 검토하고, 사람이 정하면 main에 합치는 일.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥의 별도 클론(읽기와 기록 작성에만 씀). 검증은 GitHub Actions의 자동 검사.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 병합 근거 원문: 결정 카드 "병합할까요: 보안 수정 PR 19와 이 PC의 무료 모델 PR 21?"에서 "둘 다 병합"(14:52 KST). 카드 설명: "PR 19, PR 21과 그 기록을 main에 합쳐요. 덮어쓰기 안내는 뒤에 고쳐요". 검토 항목과 금지 사항(맥 빌드·테스트 금지, 모델 받기·실행 금지, 다른 폴더와 8080 건드리지 않기, 태그·Release·공개 전환 금지, 디스크 기준)은 조율 세션 전달.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 코드를 쓰지 않았다. PR 19와 PR 21을 읽어 항목별 판단을 보고했고, 카드 답 뒤에 둘을 병합했다. 바꾼 파일은 이 기록 2개다. PR 21 브랜치에 "Update branch"로 main을 합친 것은 PR 19와 합친 상태의 검사를 얻기 위해서였다.
- 검토 결과 — PR 19: 바꾸는 요청 전부에 Origin 일치와 JSON 본문을 요구하는 필터로 남은 점이 막힌다. 기존 화면·CLI·MCP 요청은 그대로 된다(테스트 있음). PR 21: 모델 실행은 사용자가 설치한 Ollama에 맡기고, 내려받기는 화면에서 누른 때에만 시작되며, 로컬 주소 제한이 그대로 걸린다. 제안 품질이 낮다는 점은 문서와 화면에 적혀 있고 수치는 Actions 로그와 일치한다. 둘 다 `backend/`·`runner/` 변경 0건. 자세한 판단은 STATUS.md 통합 26차.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 두 PR을 main에 넣는 결정은 김수빈의 카드 답이다. 코드 내용에 대한 사람 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — PR 19를 처음 봤을 때 통과한 검사가 PR 16 병합 전 main과 합친 상태로 돈 것임을 Actions 로그의 "Merge … into c994ba0" 줄로 확인해 보고했다. 브랜치 쪽이 main을 합쳐 다시 통과시켰다. 해결됨. 병합을 시작할 때 main이 `f31be35`에서 `53327e6`(PR 23)으로 바뀌어 있어 바뀐 파일을 읽었다(워크플로 1개와 `CONTRIBUTING.md`뿐, 코드 없음).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥에서 실행한 테스트 없음. 자동 검사: PR 19 HEAD `1f481e8` 6개 통과, PR 21 HEAD `a9531ce` 8개 통과와 Pages 배포 건너뜀. 테스트 건수는 세지 않았다. 확인하지 못한 내용: 맥 로컬 테스트, 모델 받기·실행, 메모리, 모델 라이선스, 실제 화면.
- 관찰 — 걸리는 점: 무료 모델 연결이 기존 연결과 키를 확인 없이 덮어씀, `local-model` 작업의 설치 스크립트 무고정과 실행마다 약 1GB, `ollama-url` 운영 설정, Origin 없는 JSON 요청은 여전히 받음, 받는 중 취소 없음. 진짜 모델의 한 번 실행에서 제안 3개 중 1개만 형식 검사를 통과했다(브랜치 쪽 기록과 로그가 같다).
- 실행 화면 또는 로그 경로 — 자동 검사 결과는 각 PR의 check-runs. 진짜 모델 실행은 Actions 실행 50736722487, 50737278543. 근거 항목: STATUS.md 통합 26차.
- 증거 파일 또는 커밋 ID, 실행 ID — PR 19 병합 `ed0cd10`(HEAD `1f481e8`). PR 21 병합 `ac8790e`(HEAD `a9531ce`, 검토한 `71e3f91`에 main `ed0cd10`을 합친 것).
- 다음 작업 — 맥 작업 폴더가 비면 8080을 최신 main으로 교체하고 화면을 점검한다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
## 2026-12-21 DEPLOY-05 무료 모델 후속: 바꾸기 전 확인, 자동 확인 작업 고정, 모델 비교 김수빈(요청)

- 해결하려던 문제 — PR 21 검토에서 조율 담당이 전한 세 가지. (1) 다른 AI가 연결된 상태에서 "무료 모델 받아서 연결"을 누르면 기존 연결과 저장된 키가 확인 없이 덮어써졌다. (2) `local-model` 작업이 `install.sh`를 판과 해시 고정 없이 실행했고 돌 때마다 큰 파일을 받았다. (3) 메모리 사용량과 모델 라이선스가 문서에 없었다. 함께, 1.5b와 3b를 같은 예제로 비교해 기본 모델을 정하라는 요청.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥. 비교와 메모리 측정은 GitHub Actions(ubuntu-latest, GPU 없음)에서만 했고 이 맥에는 모델을 받지 않았다. Ollama v0.40.25.
- 바꾼 것
  1. server `LocalModel.setup(replace)`: 다른 연결이 있고 `replace`가 없으면 `409 AI_ALREADY_CONNECTED`. 이미 같은 모델로 연결돼 있으면 묻지 않는다. web: 그 안내문과 "무료 모델로 바꾸기", "그대로 두기"를 보여 준다.
  2. `.github/workflows/local-model.yml`: Ollama를 릴리스 파일(v0.40.25, `ollama-linux-amd64.tar.zst`)로 받고 sha256을 대조한다. 직접 실행할 때와 이 파일을 바꿀 때만 돈다. 앱이 모델을 실제로 받는지 보는 것이 목적이라 모델은 캐시하지 않았다. 메모리 사용량을 함께 적는다.
  3. 문서: `docs/QUICKSTART.md`에 모델 크기, 라이선스, 메모리, 비교 결과. `server/API.md`에 새 오류와 `replace`.
- 모델 비교(실행 50737373431, 같은 예제 `TestRepos.orders`, 제안 3개 요청, 모델마다 3번) — 사람이 아니라 이 작업이 시작한 실행이다.
  - `qwen2.5-coder:1.5b`: 형식이 맞는 제안 2/4, 0/3, 2/3. 제안 생성 36초, 69초, 69초. 한 번은 쓸 수 있는 제안이 하나도 없어 테스트가 실패했다(형식에 없는 `payable` 필드를 넣음).
  - `qwen2.5-coder:3b`: 2/3, 2/3, 3/3. 제안 생성 78초, 153초, 158초. 설명이 두 번은 한국어였다.
  - 이 예제에서 두 변경이 부딪히려면 쿠폰과 포인트의 합이 가격을 넘어야 한다. 두 모델이 낸 형식이 맞는 제안 11개 가운데 그런 입력은 없었다(대부분 가격 10000, 쿠폰 3000, 포인트 2000).
  - 받는 시간은 러너에서 6초와 12~21초라 판단 근거가 되지 못한다. 집 인터넷에서는 크기(986MB, 1.9GB)에 비례할 것이라는 추정만 있다.
- 결정 — 기본 모델은 1.5b 그대로. 3b는 형식을 더 잘 맞추지만 충돌을 찾는 데서는 차이를 보이지 못했고, 두 배쯤 느리고, Ollama 라이브러리 표기로 비상업 연구용 라이선스(Qwen RESEARCH LICENSE AGREEMENT)다. 1.5b는 Apache License다(둘 다 2026-12-21 ollama.com 라이브러리 페이지에서 확인).
- 메모리(실행 50739195374) — 1.5b를 한 번 쓴 직후 `ollama ps`가 1.2 GB(CPU 100%, 문맥 4096)로 보여 줬다. 프로세스 RSS 합계는 이름으로 골라 잰 값이 51MB로 나와 모델을 돌리는 하위 프로세스를 놓친 것으로 보이며 쓰지 않았다. 3b의 메모리는 재지 않았다.
- 확인한 것 — server `ConnectTest`(새 테스트 포함)와 web `settings.test.tsx` 6건 이 맥에서 통과. 고정한 판과 해시로 받는 `local-model` 작업 통과(같은 실행, 형식이 맞는 제안 2개, 1개는 중복).
- 확인하지 못한 것 — 실제 화면에서 바꾸기 확인을 눌러 보지 않았다. 맥과 윈도우에서의 메모리 사용량. 3b의 메모리.
- 덧붙임(같은 날, 통합 작업의 요청 세 가지)
  1. `local-model` 작업 실패(실행 50740003603): Ollama가 500 "prediction aborted, token repeat limit reached"를 돌려줘 제안이 0개였다. 작은 모델이 같은 글자를 되풀이하다 스스로 멈춘 것이다. `AiClient`가 `local`로 연결한 모델의 5xx에는 한 번 더 묻게 했다(바깥 서비스는 비용이 들어 다시 묻지 않는다). 가짜 응답 테스트 `이_PC의_작은_모델이_한_번_실패하면_다시_물어본다`. 고친 뒤 실행 50741432329는 통과(형식이 맞는 제안 1개, 틀린 것 2개). 이 실행에서 재시도가 실제로 일어났는지는 보지 못했고, 한 번 통과한 것으로 흔들림이 없어졌다고 말할 수는 없다.
  2. 모델을 받는 동안 다른 AI를 연결하면 받기가 끝날 때 묻지 않고 덮어쓰던 것: 받기를 시작할 때의 연결과 끝났을 때의 연결이 다르면 바꾸지 않고 상태의 `error`에 알린다. 다시 누르면 평소처럼 묻는다. 테스트 `모델을_받는_동안_다른_AI가_연결되면_끝났을_때_덮어쓰지_않는다`.
  3. README: "AI는 어디까지 하나"에 AI를 쓰는 네 가지 길, 연결 메뉴, 무료 모델, GitHub 로그인을 적고 "범위와 주의"에 요청을 받는 범위와 키 저장 위치를 적었다. "별도의 유료 API 호출 없이 Claude Code 안에서 동작합니다"는 Claude Code 길의 설명으로 옮기고, 외부 AI 연결은 사용자가 켜는 선택 기능이라고 적었다.
  - 확인: PR 25의 자동 검사 전부 통과(HEAD `f1ad760`, server 테스트 포함). 이 맥에서는 `ConnectTest` 14건 통과.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen은 바꾸지 않았다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음


## 2026-12-21 DEPLOY-06 윈도우 지원 김수빈(요청)

- 해결하려던 문제 — 김수빈: "둘 다 되게 만들자"(2026-12-21, 조율 담당이 "윈도우까지 되게 만들까요?"에 대한 답으로 원문을 붙여 전달). 설치 스크립트와 명령이 bash뿐이라 윈도우에서는 WSL2 안에서만 쓸 수 있었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥. 윈도우 확인은 GitHub Actions의 windows-latest(맥 디스크를 쓰지 않으려고).
- 바꾼 것
  1. `packaging/install.ps1`, `packaging/mergeguard.cmd`, `packaging/mergeguard.ps1`: PowerShell용 설치와 명령. bash 쪽과 같은 명령과 종료 코드. `%LOCALAPPDATA%\MergeGuard`에 설치하고 사용자 PATH에 넣는다. 관리자 권한을 쓰지 않는다. `.ps1`은 UTF-8 BOM과 CRLF로 둔다(Windows PowerShell 5.1이 BOM 없는 한글 스크립트를 잘못 읽는다). `.gitattributes`로 줄바꿈을 고정했다.
  2. runner `Exec.forHost`: 윈도우에서는 `sh gradlew`를 `cmd /c gradlew.bat`으로, `sh mvnw`를 `cmd /c mvnw.cmd`로, `mvn`을 `cmd /c mvn`으로 바꿔 실행한다. 기록에 남는 빌드 명령 글자는 그대로다.
  3. server `Install.script`: 윈도우에서는 실행기와 명령 경로에 `.bat`, `.cmd`를 붙인다.
  4. `packaging/build-dist.sh`가 묶음에 윈도우 명령을 넣고, `release.yml`이 릴리스에 `install.ps1`을 함께 올린다.
  5. `.github/workflows/windows.yml`: 리눅스에서 묶음을 만들고 windows-latest에서 설치, 명령 확인, 서버 시작, 프로젝트 등록, 규칙 적용, 예제 점검까지 돈다.
  6. 문서: `packaging/INSTALL.md` "Windows에서", README "써 보기". 작업 규칙: 바꿀 때마다 README도 함께 고친다(김수빈 "이제 뭔갈 할 때마다 readme에 변경할게 보이면 readme도 수정하자", 2026-12-21)를 `CLAUDE.md`와 `CONTRIBUTING.md`에 적었다.
- 확인한 것 — GitHub Actions 실행 50741083371(HEAD `bc02754`) 통과. windows-latest에서 Windows PowerShell 5.1로 설치, `mergeguard version`(한글 출력 정상), `help`, 모르는 명령의 종료 코드 64, 서버 시작(프로세스 격리), stockroom 예제 등록, 규칙 초안과 적용, `mergeguard check stockroom feature/cancel-order feature/deferred-stock`이 네 버전을 모두 띄우고 종료 코드 1(위반)로 끝남. 같은 HEAD에서 ci, release, action-selftest 작업도 통과. 이 맥에서는 `ExecHostTest` 4건과 `InstallTest`가 통과.
- 고치며 만난 것 — 작업 수준 `env`에서는 `runner` 값을 쓸 수 없다(단계에서 `GITHUB_ENV`로 넘김). 한글이 든 단계는 `pwsh`로 돌려야 한다. 배치 파일에서 `.cmd`를 부를 때 `call`이 없으면 그 줄에서 끝난다(문서에 적음). 위반을 찾아 종료 코드 1로 끝나는 것이 단계의 실패로 잡혀 마지막에 `exit 0`을 넣었다.
- 윈도우에서 Docker가 필요한 부분 — 각 버전을 컨테이너에 격리하는 것과 연결 파일의 `services`(DB 컨테이너 등)는 Docker Desktop(WSL2 방식, 리눅스 컨테이너)이 있어야 한다. 없으면 `--mergeguard.isolation=process`로 시작해 격리가 약한 방식으로 돈다. GitHub의 윈도우 서버에는 리눅스 컨테이너용 Docker가 없어 확인은 프로세스 격리로만 했다.
- 확인하지 못한 것 — 윈도우에서 Docker 격리로 점검하기. 윈도우 데스크톱에서 화면을 직접 눌러 보기. 단위 테스트 전체를 윈도우에서 돌리기(지금 ci 작업은 리눅스에서만 돈다). 윈도우에서 Maven 프로젝트 점검(Gradle 예제만 돌렸다). 릴리스에서 받는 경로(`install.ps1`을 인자 없이 실행)는 저장소가 비공개라 해 보지 못했다.
- 평가 스냅샷에 미치는 영향 — runner의 실행 동작을 바꿨다: 빌드 명령을 운영체제에 맞게 바꿔 실행한다. macOS와 Linux에서는 바뀌는 것이 없고(`forHost`가 명령을 그대로 돌려준다), 기록되는 명령 글자와 판정 코드는 그대로다. 20건 평가는 맥에서 돈 스냅샷이므로 결과에 영향이 없다. backend, inputgen은 바꾸지 않았다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 윈도우도 지원한다는 결정(김수빈). 그 밖은 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

- 덧붙임(2026-12-21, 통합 검토에서 나온 것) — 설치 스크립트가 묶음 안의 VERSION 값을 폴더 이름으로 쓰는데 검사식이 `..`을 통과시켜, 손댄 묶음을 `--from`(`-From`)으로 주면 설치 폴더의 상위 폴더를 지울 수 있었다(`install.sh`에는 윈도우 지원 전부터 있던 문제, `install.ps1`은 그대로 옮겨 온 것). 판 이름을 숫자.숫자.숫자 꼴(뒤에 `-dev.12` 같은 꼬리)만 받게 하고 `--version`(`-Version`)으로 준 값도 같은 검사를 거치게 했다. 확인: 이 맥에서 VERSION이 `..`, `.`, `0.9.0/../..`, `0.9`, `abc`인 묶음 다섯 개가 모두 거절되고 옆에 둔 파일이 남는 것을 봤고, 같은 확인을 리눅스(`release.yml`)와 윈도우(`windows.yml`) CI에 넣었다. 윈도우 작업에서 `mergeguard doctor`의 종료 코드도 확인하게 했다.


## 2026-12-21 DEPLOY-07 앱 안의 자동 준비 (연결한 AI로 연결 파일 초안과 규칙 후보) 김수빈(요청)

- 해결하려던 문제 — 김수빈: "사용자가 처음에 해야 하는건 깃헙 로그인, ai 로그인, 레포지토리 설정 이 3가지만 하게 할 순 없어? 지금 보면 플러그인 설치 등등 해야 할게 많아 보이는데 이 것들을 자동으로 다 해주는거지", "아니면 이게 꼭 필요한거면 굳이 안 없애도 돼"(2026-12-21, 조율 담당이 원문을 붙여 전달). 첫 점검까지 사용자가 손대는 단계는 여덟 가지였고(Java·Git·Docker 설치, MergeGuard 설치와 시작, GitHub 로그인, AI 연결, 저장소 불러오기, 연결 파일 채우기, 규칙 쓰고 승인하기, 두 브랜치 골라 점검), 그중 연결 파일 채우기가 Claude Code 플러그인을 설치해 터미널에서 명령을 치거나 JSON을 손으로 써야 해서 가장 큰 걸림돌이었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- 바꾼 것
  1. server `AutoSetup`, `SetupSource`, `GitReader.list/grep`: `GET/POST /api/projects/{id}/setup`. 서버가 소스를 읽어 연결한 AI에게 연결 파일 초안을 맡기고, 형식 검사와 두 브랜치의 연결 시험 결과를 돌려줘 고치게 한다(AI 호출 네 번까지). 규칙 후보는 세 개까지 초안으로 넣는다. API 1.8.
  2. web `ProjectScreen`의 "점검 준비" 1단계에 "앱에서 바로 준비하기": 브랜치 둘, (선택) 지켜야 할 것, "AI에게 준비 맡기기". 무엇이 어느 AI로 나가는지와 실제로 빌드해 띄운다는 것을 누르기 전에 적어 보여 준다. 진행과 연결 시험 결과, 넣지 못한 규칙 후보를 보여 준다. Claude Code 명령은 그대로 둔다.
  3. 문서: `server/API.md` 1.8, `docs/QUICKSTART.md`, `README.md`.
- 지킨 것 — 연결 파일과 규칙의 승인은 사람만 한다. 자동 준비는 승인 요청을 부르지 않고, 테스트가 승인 전에는 점검 준비가 끝난 것으로 보지 않는 것을 확인한다. 사람이 쓰거나 승인한 연결 파일은 덮어쓰지 않는다. 시작 요청은 화면에서 온 것만 받는다(소스가 바깥 서비스로 나가고 저장소의 빌드가 이 PC에서 돌기 때문). 설정 파일에서 비밀로 보이는 값은 가리고 보낸다. 저장소의 글은 분석할 자료이지 지시가 아니라고 프롬프트에 적었다. 플러그인, MCP, 터미널 경로는 그대로다.
- 확인한 것
  - 테스트(이 맥): server `AutoSetupTest` 2건(가짜 AI 서버와 가짜 연결 시험. 형식이 틀린 답과 시험 실패를 AI에게 돌려주는지, 비밀 값과 이어지지 않는 파일을 보내지 않는지, 승인 전에는 준비가 안 끝난 것으로 남는지, 승인한 뒤에는 덮어쓰지 않는지, 호출 횟수 한도), web 84건(+2). 유료 호출 없음.
  - 실제 화면(임시 서버 8097, 실제 실행기와 Docker, AI만 가짜): stockroom 예제를 뼈대 상태로 불러와 "AI에게 준비 맡기기"를 눌렀다. 가짜 AI의 첫 답은 관측 주소를 일부러 틀리게 했고, 연결 시험이 두 브랜치를 실제로 빌드해 띄워 실패를 잡았고, 그 출력을 받은 둘째 답이 두 브랜치 모두 통과했다. 80초쯤 걸렸다. 화면에는 "AI 초안, 승인 필요"와 규칙 후보 1개가 남았고 승인은 누르지 않았다. 임시 서버와 가짜 AI는 끄고 임시 자료는 지웠다.
- 확인하지 못한 것 — 실제 AI가 쓸 만한 연결 파일을 쓰는지. 프롬프트는 가짜 답으로만 돌렸고 진짜 모델에게 맡겨 보지 않았다(유료 API를 쓰지 않는다는 조건). 작은 무료 모델(1.5b)은 시험 입력 제안에서도 형식을 자주 틀렸으므로 연결 파일은 더 어려울 것으로 본다(추정). 큰 저장소에서 15만 자 한도로 충분한지. 윈도우에서의 연결 시험(실행기 이름만 맞췄다). 로그인이나 DB가 필요한 앱.
- 사용자가 직접 해야 하는 것으로 남은 단계 — Java·Git·Docker 설치, MergeGuard 설치와 시작, 연결 파일과 규칙의 승인(일부러 남김), AI가 없을 때의 연결 파일 작성.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen은 바꾸지 않았다. server에 더한 것은 새 경로뿐이고 판정과 실행 요청은 그대로다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 첫 사용 단계를 줄이라는 요청(김수빈). 그 밖은 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

- 덧붙임(2026-12-21, 진짜 무료 모델로 끝까지 돌려 본 결과) — 유료 호출 없이 확인하려고 GitHub Actions에서 Ollama의 `qwen2.5-coder:1.5b`(약 1GB)를 받아 stockroom 예제에 "AI에게 준비 맡기기"를 두 설정(Ollama 기본 문맥, 문맥 16384)으로 돌리는 작업 `auto-setup-live.yml`을 넣었다. 결과를 판정하지 않고 적기만 하는 작업이라 검사 자체는 통과로 끝난다.
  - 첫 실행 50743659731(HEAD `179e16b`, 안내문에 예시를 넣기 전): 두 설정 모두 모델 연결과 연결 시험 요청은 됐고, 초안 맡기기와 형식 검사, 돌려보내기까지 흐름이 끝까지 돌았다. 모델은 네 번의 호출 안에 형식에 맞는 연결 파일을 쓰지 못해 `AI_FAILED`로 끝났다. 실제로 띄워 보는 연결 시험과 규칙 후보 단계에는 가지 못했다.
  - 둘째 실행 50746691773(HEAD `0ff1b7c`, 안내문에 완성된 답의 예시를 넣은 뒤), 문맥 16384: 920초, AI 호출 4번, 소스 파일 13개(10,365자) 전송, 못 보낸 파일 2개. 첫 초안은 "모든 요청이 한 번은 나가는 예시 입력이 필요합니다"로 돌려보냈고, 둘째 초안부터 형식 검사를 통과해 서버가 두 브랜치(`feature/cancel-order`, `feature/deferred-stock`)를 실제로 빌드해 띄우고 예시 입력을 보냈다. 연결 시험은 세 번 모두 두 브랜치에서 실패했고, 서버는 초안을 `ai-draft` 상태로 남기고 "연결 파일 초안은 썼지만 연결 시험을 통과하지 못했습니다. 아래 출력을 보고 다시 맡기거나 직접 고쳐 주세요"로 끝냈다. 규칙 후보 1개(`CONFIRM_ORDER_AFTER_PLACE`)는 "이 종류의 규칙에 없는 필드"로 거절됐다.
  - 둘째 실행, Ollama 기본 문맥: 첫 호출이 300초 뒤 `AI_FAILED`("AI 서비스에 닿지 못했습니다(127.0.0.1)")로 끝났다. Ollama 기록에 `n_tokens = 3242, truncated = 1`이 있어 안내문이 기본 문맥에서 잘린 것으로 보인다(추정). 응답 시간 한도를 넘긴 것인데 안내문은 연결 문제처럼 읽힌다(고칠 것).
  - 정리: 형식 검사, 돌려보내기, 실제 빌드와 연결 시험, 잘못된 규칙 후보 거절, 실패했을 때 초안을 남기고 사람에게 넘기는 것까지 진짜 모델로 확인했다. 1.5b 모델은 이 예제에서 쓸 수 있는 연결 파일을 쓰지 못했다. 더 큰 모델이나 유료 모델에서 통과하는지는 확인하지 못했다(유료 호출을 하지 않는다는 조건, 이 맥에는 모델을 받지 않는다는 조건).

- 덧붙임(2026-12-21, PR 28 병합 뒤) — main(약한 격리는 처음 한 번 확인받기)을 합쳤다. 자동 준비의 연결 시험은 서버 설정의 격리 값을 실행기에 그대로 넘기고 있었는데, 확인 모드(`confirm`)에서는 실행기가 그 값을 거절해 시험이 매번 실패하고 그 사이 AI 호출이 4번 나갔다. `AutoSetup.Trial`에 `ready()`를 두어 AI를 부르기 전에 `WeakIsolation.forRun()`으로 지금의 확인 상태를 보게 했다. 확인 전이면 준비를 시작하지 않고 409 `WEAK_ISOLATION_NOT_CONFIRMED`를 돌려준다(AI 호출 0번, 실행기 0번). 시험을 돌릴 때도 한 번 더 본다. 테스트: `WeakIsolationTest` +1(준비 요청이 AI보다 먼저 거절되고, 시험이 실행기를 띄우지 않는다). `./gradlew test --tests '*WeakIsolationTest' --tests '*AutoSetupTest' --tests '*RunApiTest' --tests '*WebAndSystemTest' --tests '*RealUseCliTest' -PlibsDir=libs-next` 종료 0(6, 3, 22, 2, 13건). web `tsc -b` 통과.

- 덧붙임(2026-12-21, 통합 검토에서 나온 것) — "AI에게 준비 맡기기" 버튼 바로 위에 누르기 전에 알아 둘 것 두 가지를 적었다. (1) 한 번 누르면 연결한 AI를 최대 4번 부르고, 유료 서비스면 그만큼 요금이 나갈 수 있다(이 PC의 모델을 연결했으면 요금이 나가지 않는다고 적는다). (2) 사람이 읽기 전의 AI 초안으로 이 저장소의 앱을 이 PC에서 실제로 빌드해 띄운다. 횟수는 화면에 따로 적지 않고 서버가 `GET /api/projects/{id}/setup`의 `maxAiCalls`로 알려 준다. README, QUICKSTART, API 문서에도 적었다. 테스트: 화면 테스트에 두 문구 확인, `AutoSetupTest`에 `maxAiCalls` 확인. web `tsc -b` 통과, vitest 88건 통과. `./gradlew test --tests '*AutoSetupTest' --tests '*WeakIsolationTest' -PlibsDir=libs-next` 종료 0.

- 덧붙임(2026-12-21, CI에서 드러난 것) — PR 30의 server 테스트에서 `AutoSetupTest` 하나가 실패했다(실행 50757238348: 준비 도중 상태를 묻는 요청이 404 `UNKNOWN_PROJECT`). 원인은 경합이다. 초안을 저장할 때 `project.json`과 `adapter.json`을 제자리에 썼고, 등록부는 읽지 못한 `project.json`을 없는 프로젝트로 다룬다. 그래서 자동 준비가 초안을 저장하는 바로 그 순간 화면이 상태를 물으면 "등록되지 않은 프로젝트입니다"가 나올 수 있었다. 자동 준비 화면은 상태를 되풀이해 묻기 때문에 실제 사용에서도 생길 수 있는 문제다. `CustomProjects.replace`를 두어 옆에 다 쓴 뒤 이름을 바꾸게 했다(`project.json` 두 곳, `adapter.json`, `rules.json`. 윈도우에서 이름 바꾸기가 잠깐 거절되면 몇 번 다시 한다). 테스트 `ReplaceFileTest`: 한쪽에서 300번 바꾸는 동안 다른 쪽이 계속 읽어도 언제나 온전한 파일이 보인다. 예전처럼 제자리에 쓰면 이 테스트가 실패하는 것을 한 번 바꿔 돌려 확인했다(UnexpectedEndOfInputException). `./gradlew test --tests '*ReplaceFileTest' --tests '*AutoSetupTest' --tests '*RealUseCliTest' --tests '*ImportTest' -PlibsDir=libs-next` 종료 0(1, 3, 13, 6건). 판정과 실행 동작은 바꾸지 않았다. 처음 등록할 때 `project.json`을 만드는 두 곳(가져오기, `mergeguard init`)은 아직 읽는 쪽이 없을 때라 그대로 두었다.

## 2026-12-21 DEPLOY-09 첫 실행 안내와 오류별 안내 화면, AI 없이 이어 가기 김수빈(요청)

- 해결하려던 문제 — 김수빈: "최초 실행 할 때 가이드도 나오게 해주고, 중간에 뭐 오류같은거 생기면 그거에 맞는 가이드까지 만들어서 사용자가 사용할 때 어려움 안 느끼게 해줘"(2026-12-21 15:47 KST), "그것들은 각각의 화면들 만들고 try - catch로 ai가 없어도 진행될 수 있게"(15:54 KST).
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- 바꾼 것
  1. `server/src/main/resources/guides.json`: 오류 코드 85개마다 왜 생겼는지, 할 일, 맥·윈도우·리눅스별 할 일, 바로 가기를 적은 고정된 글. 종류는 켤 때(4), 화면에서 누를 때(52), 점검이 끝나지 못할 때(21), 화면 자체(7). 화면과 터미널 명령이 이 파일 하나를 쓴다.
  2. server `Guides`: 터미널 명령이 오류 문장 아래에 그 코드의 안내를 적는다. 서버가 준 오류 코드도 그대로 들고 와 안내를 붙인다. 포트를 다른 프로그램이 쓰고 있어 켜지 못하면 Spring의 영어 보고서 아래에 한국어 안내를 덧붙인다.
  3. web 전용 화면 셋: 첫 실행 안내(`#/start`), 오류 안내(`#/help/errors/<코드>`), 도움말(`#/help`). 첫 실행 안내는 GitHub 로그인, AI 연결, 저장소 불러오기, 연결 파일과 규칙 승인, 첫 점검의 상태와 다음에 누를 곳을 보여 준다. 처음 켜면 한 번 자동으로 뜨고 메뉴 "도움말"로 다시 본다.
  4. web 오류 연결: 오류 상자에 원인 한 줄과 "해결 방법 보기"(방금 난 오류의 문장과 세부 항목을 안내 화면으로 들고 간다). 점검 실패와 판정하지 못한 이유에도 같은 연결. 화면을 그리다 난 오류는 빈 화면 대신 안내를 보여 주고, 어디서도 잡지 않은 요청 오류는 그 코드의 안내 화면으로 보낸다.
  5. web AI 없이 이어 가기: "연결한 AI에게 맡기기"가 AI 쪽 이유(AI_NOT_CONNECTED, AI_FAILED, AI_SETTINGS_BROKEN, LOCAL_MODEL_NOT_RUNNING, DIFF_TOO_LARGE)로 거절되면 멈추지 않고 내장 생성기로 시험 입력을 만들어 다음 화면으로 가고, 그렇게 했다는 것과 이유를 그 화면에 알린다. 연결한 AI의 분석이 나중에 실패하면 "AI 없이 이어 가기" 버튼을 준다. 자동 준비가 실패하면 안내와 직접 채우는 길을 함께 보여 준다.
  6. 문서: `README.md`, `docs/QUICKSTART.md`.
- 지킨 것 — 안내는 고정된 글이고 AI를 부르지 않는다. 화면에 함께 묶여 서버가 꺼져 있어도 보인다. 첫 실행 안내는 상태 요청을 하나씩 따로 잡아, AI나 GitHub 상태를 못 읽어도 나머지 단계가 그대로 보인다. AI 없이 만든 것은 AI가 한 일처럼 적지 않는다(기존 표시 그대로). AI와 상관없는 오류(예: BRANCH_MOVED)는 AI 없는 길로 넘기지 않고 그대로 알린다. 승인은 여전히 사람만 한다.
- 확인한 것
  - server `GuidesTest` 6건: 서버·실행기·판정기·입력 생성기 소스의 대문자 글자 상수를 모두 모아, 안내에도 없고 "오류 코드가 아님" 목록에도 없으면 실패한다. 처음 돌렸을 때 손으로 모은 목록에서 빠져 있던 RULE_NOT_EVALUATED, STEP_NOT_RUN을 이 테스트가 잡았다. 반대로 소스에서 사라진 코드의 안내가 남아도 실패한다. 운영체제별 할 일 고르기, 터미널 출력, 포트 충돌 알아보기도 본다. `RealUseCliTest`의 서버가 꺼진 경우에 안내가 붙는지 더했다.
  - web `guides.test.tsx` 14건(전체 86 → 100): 화면이 스스로 만드는 코드의 안내 누락(SERVER_REQUIRED, INPUT_NOT_FOUND, NO_VERDICT를 이 테스트가 잡았다), 처음 켜면 안내가 뜨고 닫으면 다시 끼어들지 않는 것, 상태를 못 읽어도 안내가 보이는 것, 오류 상자에서 안내 화면으로 가는 것, 모르는 코드의 공통 안내, 화면이 깨질 때의 안내, AI 실패 뒤 AI 없는 길로 이어 가는 것, AI와 상관없는 오류는 넘기지 않는 것.
  - 실제 화면(이 맥, 화면만 새로 빌드해 8080의 서버에 붙임): 처음 열면 `#/start`로 가는 것, 오류 안내 화면, 도움말 목록, 없는 분석을 열었을 때 오류 상자의 원인과 연결을 눈으로 봤다.
- 확인하지 못한 것 — 윈도우 브라우저에서의 모습(운영체제 고르기는 테스트로만 봤다). 포트 충돌 안내가 실제로 켤 때 나오는 모습(판별 함수만 테스트했다). 8080의 서버가 옛 판이라 첫 실행 안내의 GitHub·AI 상태가 "확인하지 못함"으로 나오는 것만 봤고, 새 서버에서 로그인된 상태는 테스트로만 봤다. server 전체 테스트는 CI에 맡겼다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen은 바꾸지 않았다. server는 판정과 실행 요청을 바꾸지 않았고, 터미널 명령의 오류 출력에 안내 줄이 더해졌다. 서버가 꺼져 있을 때의 문장에서 "server/bin/mergeguard start로 켜세요"가 빠지고 안내 줄로 옮겨졌다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 위 두 요청(김수빈). 그 밖은 아직 없음
- 검토 담당자 및 검토 일자 — 검토 대기(김수빈)

- 덧붙임(2026-12-21, 약한 격리 확인(PR 28)과 자동 준비(PR 27)를 합치며) — (1) 오류 안내에 `WEAK_ISOLATION_NOT_CONFIRMED`를 더하고(안내 85개), `START_DOCKER_OFF`와 `ISOLATION_UNAVAILABLE`의 안내를 "처음 한 번 확인받기"에 맞게 고쳤다. 안내가 없으면 `GuidesTest`가 실패하므로 두 PR이 만나는 이 브랜치에서 넣었다. (2) 자동 준비의 연결 시험(`AutoSetup.RunnerTrial`)이 서버의 격리 설정 값을 실행기에 그대로 넘기고 있었다. PR 28이 설정 값 `confirm`을 더하면서 이 값이 실행기로 새면 확인 없이 약한 격리로 연결 시험이 돌 수 있었다(실행기는 docker가 아닌 값을 모두 process로 받아들였다). PR 28에서 실행기가 모르는 값을 거절하게 막았고, 여기서는 연결 시험이 `WeakIsolation.forRun()`을 쓰게 고쳤다. 확인 전에는 `POST /api/projects/{id}/setup`이 AI를 부르기 전에 409로 거절하고, 연결 시험은 띄우기 직전에 다시 본다. 테스트: `WeakIsolationTest`에 1건 추가(가짜 실행기가 실행되지 않는지 표식 파일로 확인). `./gradlew test --tests '*WeakIsolationTest' --tests '*GuidesTest' --tests '*AutoSetupTest' --tests '*RealUseCliTest' -PlibsDir=libs-next` 종료 0(6, 6, 3, 13건). web `npx vitest run` 12개 파일 102건 통과.

- 덧붙임(2026-12-21, 통합 검토에서 나온 것) — 안내 수는 85개다(처음 적을 때 84개였고 약한 격리 확인 코드가 더해졌다. 위의 숫자를 고쳤다). 종류별로는 api 53, run 21, web 7, start 4. 자동 대조는 api와 run 74개만 소스와 맞춰 보고 web과 start 11개는 빠져 있었다. `GuidesTest`에 대조를 더했다. web 안내는 화면 소스(테스트 파일 제외)가, start 안내는 서버 소스나 두 시작 스크립트(맥·리눅스용과 윈도우용) 모두가 그 코드를 적고 있어야 한다. 종류가 네 가지 밖으로 늘면 실패한다. 대조해 보니 `START_JAVA_MISSING`과 `START_DOCKER_OFF`는 안내만 있고 어디에서도 그 코드를 적지 않았다. 두 시작 스크립트가 그 상황에서 안내 코드를 한 줄 적게 했다(Java가 없을 때는 설치 폴더의 docs/INSTALL.md를, Docker가 꺼져 있을 때는 화면의 도움말을 가리킨다). 기존 문구는 지우지 않았다. `./gradlew test --tests '*GuidesTest' -PlibsDir=libs-next` 종료 0(8건). 시작 스크립트의 실제 출력은 맥에서 돌려 보지 않았고 GitHub Actions의 묶음 작업과 윈도우 작업으로 확인한다.

## 2026-12-21 INTEG-22 PR 25(무료 모델 후속)·PR 24(윈도우 지원) 검토 뒤 병합, 맥 Docker 회귀 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 무료 모델 연결이 기존 연결과 키를 묻지 않고 덮어쓰던 것을 고친 PR 25와, 윈도우에서 설치와 점검이 되게 하는 PR 24를 검토하고 사람이 정하면 main에 합치는 일. PR 24가 runner의 명령 실행을 건드려 맥에서 판정이 그대로인지 다시 확인해야 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥의 별도 클론. Docker 28.3.2. 그 밖의 검증은 GitHub Actions의 자동 검사.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 병합 근거 원문: 결정 카드 "병합할까요: 무료 모델 후속 PR 25와 윈도우 지원 PR 24?"에서 "둘 다 병합"(15:38 KST). 카드 설명: "PR 25, PR 24와 그 기록을 main에 합쳐요. 윈도우 설치 허점은 뒤에 고쳐요". 새 상시 규칙 원문: "이제 뭔갈 할 때마다 readme에 변경할게 보이면 readme도 수정하자"(15:08 KST). 검토 항목, 회귀 범위, 금지 사항은 조율 세션 전달.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 코드를 쓰지 않았다. 검토에서 낸 점 가운데 브랜치 쪽이 고친 것: 받는 중 연결이 바뀌면 덮어쓰던 경로(PR 25), README에 빠진 목록(PR 25), `install.ps1`의 판 이름 검사가 `..`을 통과시키던 것과 `doctor` 종료 코드(PR 24). 이 항목에서 바꾼 파일은 기록 2개와 회귀 로그 2개다.
- 검토 결과 — PR 25: 덮어쓰기 확인이 서버에서 강제되고, 재시도는 이 PC의 모델에만 걸리며, Ollama 설치가 판과 해시로 고정됐다. PR 24: 맥과 리눅스에서 실행되는 명령은 그대로이고 판정 코드 변경은 0건이며, 윈도우 실행이 설치부터 예제 점검까지 실제로 돈다. 자세한 판단은 STATUS.md 통합 27차.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 두 PR을 main에 넣는 결정과 README 규칙은 김수빈의 것이다. 코드 내용에 대한 사람 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — (1) PR 25 HEAD `7bc680c`의 진짜 모델 검사 실패: Ollama가 500 "prediction aborted, token repe…"를 돌려줘 제안 0개. 로그로 확인. 브랜치 쪽이 이 PC의 모델에 한해 한 번 재시도를 넣었고 뒤의 두 실행은 통과했다. 모델의 흔들림 자체는 남아 있다. (2) PR 24 HEAD `f2d637c`의 윈도우 작업 실패: 새 CI 단계에서 Git Bash의 tar가 `D:\...`를 원격 호스트로 읽음. 로그로 확인해 조율 세션에 전했고 브랜치 쪽이 상대 경로로 고쳤다. 해결됨. (3) 회귀를 시작하려 할 때 다른 작업이 Docker와 Gradle을 쓰고 있어 조용해질 때까지 기다렸다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 맥(별도 클론, PR 24 HEAD `5f81ac7`): `(cd runner && ./gradlew --no-daemon -q installDist)`, `runner/verify-m2.sh <notice-lab> docker` 8건, `runner/verify-booking.sh <booking-lab> docker` 7건. 판정은 STATUS.md 통합 27차에 건별로 적었다. 12월 18일 맥 기록과 실행 ID와 경로를 가리고 `diff`한 결과 다른 줄 0줄. 자동 검사: PR 25 HEAD `ec51e1b` 8개 통과, PR 24 HEAD `992ea68` 10개 통과. 테스트 건수는 세지 않았다. 확인하지 못한 내용: 윈도우 실제 PC와 Docker 격리, 로그 전체에 키가 남지 않는지, 맥 단위 테스트 전체, 실제 화면.
- 관찰 — 회귀 중 디스크 여유가 4.2GB에서 2.4GB까지 내려갔다가 3.7GB로 돌아왔다. 별도 클론의 산출물은 수 MB였다. PR 25와 PR 24는 기록 파일 3개에서 서로 충돌해 한쪽을 먼저 합친 뒤 다른 쪽이 main을 합쳐야 했다. `install.sh`(맥·리눅스)에도 판 이름 허점이 같이 있었고 같은 수정으로 막혔다.
- 실행 화면 또는 로그 경로 — `runner/evidence/2026-12-21-m2-docker-mac-pr24.log`, `runner/evidence/2026-12-21-booking-docker-mac-pr24.log`. 자동 검사 결과는 각 PR의 check-runs. 윈도우 실행 50741083371, 50742002691, 실패한 실행 50744719798. 근거 항목: STATUS.md 통합 27차.
- 증거 파일 또는 커밋 ID, 실행 ID — PR 25 병합 `f35d674`(HEAD `ec51e1b`). PR 24 병합 `cdee260`(HEAD `992ea68`). 회귀 실행 ID는 로그에 있다(`R20261221-0623…`부터 15개, 실행 기록 폴더는 커밋하지 않았다).
- 다음 작업 — 맥 작업 폴더가 비면 8080을 최신 main으로 교체하고 화면을 점검한다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 DEPLOY-08 Java와 Docker 없이 시작, 약한 격리는 처음 한 번 확인받기 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 김수빈: "그리고 사용자가 처음에 해야 하는건 깃헙 로그인, ai 로그인, 레포지토리 설정 이 3가지만 하게 할 순 없어? 지금 보면 플러그인 설치 등등 해야 할게 많아 보이는데 이 것들을 자동으로 다 해주는거지", "아니면 이게 꼭 필요한거면 굳이 안 없애도 돼"(2026-12-21, 조율 담당이 원문을 붙여 전달). 설치 뒤에 Java 21을 따로 깔아야 했고, Docker가 꺼져 있으면 `mergeguard start`가 멈췄고, 켠 뒤 주소를 직접 열어야 했다. 이 PR의 첫 판은 Docker가 꺼져 있으면 묻지 않고 약한 격리(프로세스 격리)로 켰다. 통합 검토에서 이것이 사용자가 모르는 사이에 격리를 낮춘다는 점이 나왔고, 김수빈이 결정 카드에서 "처음 한 번 확인받기"를 골랐다(조율 담당 전달, 2026-12-21). 조율 담당이 덧붙인 조건: 터미널과 화면 둘 다에서 묻는다, 답은 이 PC에 기억한다, 확인 전에는 점검 대상 앱이 실행되지 않아야 한다, 터미널이 아닌 실행이나 CI에서는 명시적 옵션이 있을 때만 약한 격리로 켠다, 이 경로들의 테스트를 넣는다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥. 리눅스와 윈도우 확인은 GitHub Actions. Eclipse Temurin JDK `jdk-21.0.13.1+2`(Windows ARM64는 `jdk-21.0.12.1+1`).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 위 김수빈 원문 두 개. 조율 담당 전달문(요지): "Docker가 꺼져 있으면 처음 한 번은 약한 격리(네트워크·파일·자원 제한 없음)로 켜도 되는지 사용자에게 묻도록 PR 28을 고쳐 주세요. 터미널과 화면 둘 다요. 답은 이 PC에 기억하고", "사용자가 확인하기 전에는 점검 대상 앱이 실행되지 않아야 해요. 터미널이 아닌 실행이나 CI에서는 명시적 옵션이 있을 때만 약한 격리로 켜야 하고, 이 경로들에 대한 테스트도 넣어 주세요", 검토에서 나온 수정 목록(경고를 터미널, 화면, README에도, Temurin 판 고정과 해시의 별도 출처 확인, 윈도우에서 새 JDK를 다 푼 다음 옛 폴더 바꾸기, `--server.port` 숫자 확인, CI의 JDK 캐시, 기록).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역
  1. 설치(`install.sh`, `install.ps1`): Java 21 이상이 없으면 Temurin JDK를 설치 폴더 안에 받아 MergeGuard만 쓴다. 받을 판과 sha256을 스크립트에 고정했다. 고정한 값은 Adoptium API와 GitHub 릴리스의 `.sha256.txt`에서 같은 값인지 확인하고 적었다. 받은 파일의 sha256이 다르면 설치하지 않는다. 새 JDK는 `jdk-21.new`에 다 풀고 실행해 본 뒤에 옛 폴더와 바꾼다. `MERGEGUARD_JDK_ARCHIVE`로 받아 둔 파일을 다시 쓴다(해시가 맞을 때만).
  2. 시작(`packaging/mergeguard`, `mergeguard.ps1`): 켜지면 브라우저를 연다(터미널에서 직접 켰을 때만, `--no-open`으로 끔). `--server.port` 값이 1에서 65535 사이의 숫자가 아니면 종료 코드 64로 멈춘다. Docker가 꺼져 있고 격리 옵션이 없을 때: 터미널이면 경고("믿을 수 있는 저장소에만 쓰세요" 포함)를 보여 주고 약한 격리로 점검할지 한 번 묻는다. `yes`면 작업 폴더의 `data/weak-isolation.json`에 적고, 아니면 켜기는 하되 점검을 막아 둔다. 두 경우 모두 서버를 `--mergeguard.isolation=confirm`으로 켠다. 터미널이 아니면 묻지 않고 약한 격리로 바꾸지도 않으며(전에 한 확인도 쓰지 않는다), `--mergeguard.isolation=process`를 직접 적었을 때만 약한 격리로 켠다. `confirm`은 사용자가 옵션으로 고를 수 없다(64).
  3. 서버: `WeakIsolation`(새 부품). 설정이 `confirm`이면 확인 파일이 있을 때만 약한 격리로 점검하고, 없으면 `RunService.submit`의 첫 줄에서 409 `WEAK_ISOLATION_NOT_CONFIRMED`로 거절한다. 접수하지 않으므로 실행기가 불리지 않고 점검하는 앱이 뜨지 않는다. `/api/system`의 `isolation`은 `docker`, `process`, `unconfirmed` 가운데 하나이고 `isolationAsked`가 더해졌다. `POST /api/system/weak-isolation {"confirm": true|false}`는 화면에서 보낸 요청(Origin이 이 서버)만 받는다. 스크립트나 AI 도구가 대신 확인하지 못한다.
  4. runner `Main.knownIsolation`: `--isolation` 값이 `docker`나 `process`가 아니면 실행하지 않는다(종료 코드 64). 테스트 `IsolationOptionTest`.
  4-1. 터미널 명령 `mergeguard try`(연결 시험): 전에는 Docker가 꺼져 있으면 말없이 프로세스로 띄웠다. 이제 같은 확인 파일을 보고, 없으면 터미널에서 묻고, 터미널이 아니면 띄우지 않는다(종료 코드 3).
  5. 화면: 확인 전이면 모든 화면 위에 "Docker가 꺼져 있어 점검을 막아 두었습니다"와 경고, "약한 격리로 점검하기" 버튼. 약한 격리로 켜져 있으면 "약한 격리로 실행 중입니다"와 같은 경고, 확인으로 정한 것이면 "확인 취소" 버튼.
  6. CI: `release.yml`의 "Java와 Docker 없이 설치하고 켜 보기" 단계가 터미널 흉내(pty)로 no, 화면 확인, 기억된 확인, 터미널 아님(기억이 있어도 docker), 명시적 옵션, yes를 차례로 확인하고, 확인 전 점검 요청이 409인지, Origin 없는 확인이 403인지, 포트 값 거절, 손댄 JDK 파일 거절과 쓰던 JDK 보존을 본다. `windows.yml`은 터미널이 아닌 실행의 기본값이 docker인지, 명시적 옵션으로만 약한 격리가 되는지, 포트 값 거절, 해시가 다른 받아 둔 파일을 쓰지 않고 새로 받아 옛 폴더를 바꾸는지를 본다. 두 곳 모두 JDK 파일을 `actions/cache`로 보관한다.
  7. 문서: `README.md` "써 보기"에 약한 격리와 "믿을 수 있는 저장소에만" 경고, 확인 절차. `packaging/INSTALL.md` "Java"와 "Docker가 없을 때".
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈). "묻지 않고 약한 격리로 켠다"는 첫 판의 동작은 기각되어 "처음 한 번 확인받기"로 바뀌었다(김수빈 결정).
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 처음 한 번 확인받는다는 결정(김수빈, 결정 카드). 코드 내용에 대한 사람 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — (1) 맥의 `script` 명령은 표준 입력이 파이프일 때 답보다 EOF(^D)를 먼저 넘겨 `yes`가 읽히지 않았다. 가짜 java와 꺼진 docker로 시작 스크립트를 맥에서 직접 돌려 보다 확인했다. CI의 터미널 흉내를 파이썬 `pty.spawn`으로 바꿨고 맥에서 no, yes, 기억됨 세 경로가 기대대로 나왔다. (2) bash에서 `! grep …`는 `set -e`로 멈추지 않는다. 중간 확인으로 쓰던 것을 `if grep …; then exit 1; fi`로 바꿨다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew test --tests '*WeakIsolationTest' --tests '*WebAndSystemTest' --tests '*RunApiTest' --tests '*RealUseCliTest' -PlibsDir=libs-next`: 종료 0, WeakIsolationTest 5/5, RunApiTest 21/21, RealUseCliTest 13/13, WebAndSystemTest 2/2. runner `./gradlew test --tests '*IsolationOptionTest' --tests '*ExecHostTest'`: 종료 0. `npx vitest run`: 11개 파일 88건 통과(전 86건). 시작 스크립트는 맥에서 가짜 java와 꺼진 docker로 여섯 경로(터미널 아님, 명시적 process, 명시적 docker, 터미널 no, yes, 기억됨)와 잘못된 포트 값 네 가지를 돌려 넘기는 옵션과 확인 파일을 눈으로 확인했다. 확인하지 못한 것: 윈도우 터미널에서 직접 묻고 답하는 경로(CI는 터미널이 아닌 경로만 돈다), 윈도우에서 받기가 실패했을 때 쓰던 JDK가 남는지(리눅스에서만 확인), 실제 브라우저에서 확인 알림의 모양, server 전체 테스트와 notice/booking 예제 회귀는 GitHub Actions 결과로 확인한다.
- 평가 스냅샷에 미치는 영향 — backend와 inputgen은 바꾸지 않았다. 판정 코드 변경 0건. runner의 실행 동작이 한 가지 바뀌었다: `--isolation`에 `docker`나 `process`가 아닌 값을 주면 실행 전에 종료 코드 64로 멈춘다(전에는 docker가 아닌 값을 모두 process로 받아들여, 서버 설정 값이 실행기까지 새면 확인 없이 약한 격리로 돌 수 있었다). 서버의 실행 동작도 한 가지 바뀌었다: 격리 설정이 `confirm`이고 확인이 없으면 점검을 접수하지 않는다. `docker`(기본)나 `process`로 실행할 때는 실행기에 넘기는 인자와 실행 경로가 전과 같으므로 20건 평가 스냅샷과 같은 조건의 실행 결과는 달라지지 않는다.
- 실행 화면 또는 로그 경로 — 자동 검사 결과는 PR 28의 check-runs.
- 다음 작업 — 오류 안내(PR 30)에 `WEAK_ISOLATION_NOT_CONFIRMED`의 안내를 더한다. 시작 스크립트의 안내문을 오류 안내 파일에서 읽게 하는 것은 따로 다룬다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

- 덧붙임(2026-12-21, 통합 검토에서 나온 것) — (1) 약한 격리로 돌았던 실행을 "다시 실행"하면 실행기가 원래 기록의 격리 방식(process)으로 다시 띄우기 때문에, 확인을 취소한 뒤나 Docker로 켠 서버에서도 프로세스로 돌았다. `RunService.replay`가 먼저 지금의 확인 상태를 보고, 원래 실행이 process인데 지금 쓸 방식이 process가 아니면 409 `WEAK_ISOLATION_NOT_CONFIRMED`로 거절하게 고쳤다. 테스트: `WeakIsolationTest`(확인이 있으면 다시 실행되고, 취소하면 거절되며 실행기가 불리지 않는다), `RunApiTest` +1(Docker로 켠 서버에서 거절). 가짜 실행기는 진짜처럼 받은 격리 방식을 기록에 적게 했다. `./gradlew test --tests '*WeakIsolationTest' --tests '*RunApiTest' -PlibsDir=libs-next` 종료 0(5건, 22건). (2) 윈도우 검사의 "서버 켜기" 단계가 오류 문구 없이 종료 코드 1로 끝났다(실행 50750674408). 같은 실행에서 설치, 해시가 다른 JDK 파일 거절, 새 JDK로 바꾸기는 통과했다. 원인은 기록에 남지 않아 확정하지 못했다. 첫 서버를 끄고 같은 포트에 다시 켜던 것을, 끄지 않고 다른 포트(18079)에 켜 두는 방식으로 바꾸고, 단계마다 진행 상황을 적고 오류를 잡아 내용과 서버 기록을 보여 주게 했다. 리눅스 쪽(터미널 흉내로 no, 화면 확인, 기억, 터미널 아님, 명시적 옵션, yes, 손댄 JDK 거절)은 같은 실행에서 통과했다.

## 2026-12-21 INTEG-23 PR 31(MIT 라이선스)·PR 28(Java 받기, 약한 격리 확인, 브라우저 열기) 검토 뒤 병합 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 저장소에 라이선스가 없었다(PR 31). 설치본은 Java와 Docker가 없으면 시작하지 못했다(PR 28). PR 28의 첫 판은 Docker가 꺼져 있으면 묻지 않고 제한 없는 프로세스 격리로 켰다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 프로젝트의 조율 세션이 맡긴 통합 작업. 김수빈 맥의 별도 클론에서 `git`과 `gh`로 읽기만 했다. 검증은 GitHub Actions의 자동 검사.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 병합 근거 원문: (PR 31) 라이선스로 MIT를 추천하고 v0.10.0을 물은 조율 담당 메시지에 단 답 "ㄱㄱ"(16:19 KST). (PR 28) 결정 카드 "정해 주세요: Docker가 꺼져 있을 때 MergeGuard가 어떻게 켜질까요?"에서 "처음 한 번 확인받기"(16:07 KST). 검토 항목은 조율 세션 전달.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 통합 담당은 코드를 쓰지 않았다. 검토에서 낸 점 가운데 브랜치 쪽이 고친 것: 묻지 않는 약한 격리 대체(김수빈 결정으로 확인 절차 추가), "믿을 수 있는 저장소에만" 문장을 터미널·화면·README에 넣기, JDK 판과 해시 고정, 윈도우에서 옛 JDK 폴더를 먼저 지우던 것, 포트 값 검사, "다시 실행"이 확인 상태를 따르게 하기. 이 항목에서 바꾼 파일은 기록 2개다.
- 검토 결과 — PR 31: 표준 MIT 전문, 코드 변경 없음. PR 28: 확인 전에는 점검 접수, 연결 시험, 다시 실행이 모두 거절되고, 터미널이 아니면 약한 격리로 바꾸지 않는다. 자세한 판단은 STATUS.md 통합 28차.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — MIT 추가와 "처음 한 번 확인받기"는 김수빈의 결정이다. 저작권자 표기와 코드 내용에 대한 사람 검토는 아직 없음.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — PR 28 HEAD `489854b`의 윈도우 작업이 "서버 켜기"에서 종료 코드 1로 실패(실행 50750674408). 로그에 오류 문구가 없어 원인을 확인하지 못했다. 브랜치 쪽이 그 단계를 고쳐(서버를 끄지 않고 포트를 나눔, 실패 내용 출력) HEAD `8c304c7`에서 통과(50752158400). 원인 미확정.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 통합 담당이 맥에서 돌린 테스트는 없다. 자동 검사: PR 31 HEAD `a71b3cd` 통과, PR 28 HEAD `8c304c7` 11개 통과. 테스트 건수는 세지 않았다. 확인하지 못한 내용은 STATUS.md 통합 28차에 적었다.
- 관찰 — 실행기는 docker가 아닌 값을 모두 프로세스 격리로 받아들이고 있었다(이번에 막힘). 예전 실행의 "다시 실행"은 그 실행의 격리 방식을 그대로 썼다(이번에 서버가 막음). PR 27, 28, 30이 기록 파일에서 서로 충돌한다.
- 실행 화면 또는 로그 경로 — 각 PR의 check-runs. 윈도우 실행 50750674408(실패), 50752158400(통과). 근거 항목: STATUS.md 통합 28차.
- 증거 파일 또는 커밋 ID, 실행 ID — PR 31 병합 `9249538`(HEAD `a71b3cd`). PR 28 병합 `b194c53`(HEAD `8c304c7`).
- 다음 작업 — PR 27이 main에 맞춰지면 PR 30의 격리 수정과 함께 다시 검토한다.

## 2026-12-21 DEPLOY-10 설치 묶음의 제3자 라이선스 고지, 플러그인 목록의 라이선스 표시 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 저장소가 MIT 라이선스로 정해진 뒤(PR 31) 통합 검토에서 나온 두 가지. 설치 묶음에는 Spring Boot, Jackson, React 등 다른 사람의 라이브러리가 들어 있는데 그 목록과 라이선스 고지가 없었다. `plugin/.claude-plugin/marketplace.json`에는 라이선스 표시가 없었다(저장소 맨 위의 목록에는 있었다). 조율 담당이 전달.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역
  1. `packaging/ThirdPartyNotices.java`(JDK만으로 도는 한 파일짜리 도구): 묶음에 실제로 들어간 jar(서버 jar 안의 BOOT-INF/lib, runner/lib)마다 라이선스 표시를 jar 안에서 읽는다(MANIFEST의 Bundle-License, pom.xml의 licenses, LICENSE 파일의 첫머리 순). 표시를 읽은 곳을 함께 적고, jar에 든 LICENSE와 NOTICE 원문을 같은 글은 한 번씩만 붙인다. 어느 것도 없는 jar가 있으면 종료 코드 2로 끝나 묶음을 만들지 않는다.
  2. jar 안에 표시가 없는 12개(victools jsonschema 3개, kotlin 4개, okhttp, okio, opentelemetry 3개)는 Gradle이 받아 둔 Maven Central의 pom.xml(victools는 상위 pom)에서 Apache License 2.0임을 확인하고 도구 안의 표에 적었다. 표에 없는 jar가 표시 없이 들어오면 빌드가 멈추므로 그때 확인해 더한다.
  3. `packaging/third-party-web.mjs`: 화면에 묶이는 패키지(package-lock.json에서 개발용이 아닌 것: react, react-dom, scheduler)의 판과 라이선스를 각 package.json에서 읽고 LICENSE 원문을 붙인다.
  4. `packaging/build-dist.sh`: 위 둘과 머리말(`packaging/THIRD_PARTY_HEADER.txt`)로 묶음 맨 위에 `THIRD_PARTY_NOTICES`를 만든다. 설치 스크립트가 따로 받는 Temurin JDK는 묶음에 들어 있지 않다는 것과 그 고지가 있는 곳을 머리말에 적었다.
  5. `release.yml`: 설치한 폴더에 LICENSE와 THIRD_PARTY_NOTICES가 있는지, runner/lib의 모든 라이브러리가 고지에 있는지, "표시 없음"이 없는지 확인한다.
  6. `plugin/.claude-plugin/marketplace.json`에 `"license": "MIT"`. README "라이선스"에 고지 파일 설명.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `java packaging/ThirdPartyNotices.java server/build/libs-next/mergeguard-server.jar runner/build/install/mergeguard-run/lib`: 종료 0, 라이브러리 63개, 표시 없음 0개, 원문 32개. `node packaging/third-party-web.mjs web`: 종료 0, 3개 모두 MIT. 묶음 전체를 만들어 보는 것은 맥에서 하지 않았다(켜져 있는 서버가 쓰는 화면 폴더를 다시 만들게 된다). GitHub Actions의 묶음 작업으로 확인한다. 라이선스 이름은 각 프로젝트가 적은 표시를 그대로 옮긴 것이고, 법률 검토는 아니다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen, server의 동작 변경 없음.

- 덧붙임(2026-12-21, 통합 검토에서 나온 것, PR 35) — (1) 손으로 확인한 12개의 라이선스는 파일 이름(판 포함)과 sha256이 확인한 파일과 같을 때만 쓴다. 판이 다른 가짜 jar와 이름은 같고 내용이 다른 가짜 jar로 각각 종료 2가 되는 것을 확인했다. sha256은 서버 jar 안의 파일과 Gradle이 Maven Central에서 받아 둔 파일이 같은 것을 보고 적었다. (2) 윈도우 검사에서도 설치 폴더의 LICENSE와 THIRD_PARTY_NOTICES, 실행기 폴더의 모든 라이브러리가 고지에 있는지 본다(실행 50754628939 통과, 고지 178454바이트). (3) PR 28의 윈도우 검사가 오류 문구 없이 종료 코드 1로 끝났던 원인(실행 50750674408)을 확인했다. 의심했던 "서버를 끄고 같은 포트에 바로 다시 켜기"는 예전 방식 그대로 다시 해 보니 오류 없이 통과했다(실행 50754628939: 듣는 항목 1개 java.exe, 끄기 오류 없음, 첫 확인에서 포트가 비고 다시 켜짐). 실제 원인은 포트 값 확인에서 `mergeguard start --server.port=0`이 64로 끝난 뒤 그 종료 코드가 남아, PowerShell 단계가 끝날 때 러너가 그것을 단계의 결과로 삼은 것이다. 그 명령 하나와 화면 요청만 있는 확인용 단계가 "mergeguard의 종료 코드: 64"를 찍고 오류 없이 끝까지 간 뒤 "Process completed with exit code 1"로 실패하는 것을 실행 50755576360에서 확인했다(확인용 단계는 지웠다). PR 28에서 넣은 단계 끝의 `exit 0`이 맞는 수정이었고, 그 이유를 워크플로 주석에 적었다. 끄고 다시 켜기 단계는 회귀 확인으로 남겼다.

## 2026-12-21 DEPLOY-11 AI의 답이 늦을 때의 안내 문구 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 무료 모델로 자동 준비를 돌린 실행(50746691773)에서 첫 호출이 300초 제한에 걸렸을 때 "AI 서비스에 닿지 못했습니다. 주소와 네트워크를 확인해 주세요"가 나왔다. 연결은 됐고 답이 늦은 것인데 연결 문제로 읽혔다. 사용 중 어려움이 없게 하라는 요청(김수빈, 2026-12-21)의 후속으로 적어 둔 것.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `AiClient`의 호환 주소 호출에서 답을 기다리다 시간이 넘은 경우(`HttpTimeoutException`)를 연결 실패와 나눴다. "AI에 연결은 됐지만 5분 안에 답이 오지 않아 기다리기를 그만두었습니다"로 알리고, 이 PC의 모델이면 긴 요청에 오래 걸린다는 것과 할 수 있는 일(다른 프로그램 닫기, 다른 AI 연결)을 덧붙인다. 연결 자체가 시간 안에 안 된 경우(`HttpConnectTimeoutException`)와 그 밖의 입출력 오류는 예전 문구 그대로다. 오류 코드(`AI_FAILED`)와 상태(502), 기다리는 시간(5분)은 바꾸지 않았다. 테스트에서만 기다리는 시간을 짧게 줄 수 있게 생성자를 하나 더했다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew test --tests '*AiClientTimeoutTest' --tests '*ConnectTest' -PlibsDir=libs-next` 종료 0(3건, 14건). 새 테스트는 답하지 않는 가짜 서버와 닫힌 포트로 두 경우의 문구를 본다. 진짜 AI는 부르지 않았다. Anthropic 공식 SDK 경로의 시간 초과 문구는 바꾸지 않았다(SDK가 주는 예외 글을 그대로 쓴다). 확인하지 못했다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen 변경 없음. 판정과 실행 동작 변경 없음.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 INTEG-24 PR 32(제3자 고지)·PR 27(자동 준비)·PR 30(안내 화면)·PR 34(시간 초과 문구) 병합, PR 28 윈도우 실패 원인 정정 김수빈(요청)

- 해결하려던 문제와 기존 동작: 네 PR이 검토를 마치고 병합을 기다렸다. PR 27은 맡기는 버튼 앞의 안내에 AI 호출 횟수, 요금, 읽기 전의 초안으로 앱을 띄운다는 것이 없었다.
- 도구 및 확인 가능한 모델·버전: Claude Code(Fable 5.2), `gh`, `git`. 맥에서 빌드·테스트는 하지 않았고 GitHub Actions의 결과를 읽었다.
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — 수빈 님의 답이 직접 확인되면 32, 34, 27, 30 순서로 병합하고 PR 35는 포함 여부가 불분명하면 남긴다. 김수빈의 메시지 "ㄱㄱ"(18:00 KST). 결정 카드 "병합할까요: 자동 준비, 안내 화면, 라이선스 고지, 시간 초과 문구 PR 네 개?"의 답 "안내 고친 뒤 병합"은 서버의 사본으로만 받았다.
- AI가 제안한 구조·코드·테스트·문서: 없음(검토와 병합, 이 기록).
- 검토 결과: PR 27의 안내 세 가지가 버튼 위에 들어갔고 숫자가 `MAX_CALLS = 4`와 같다. 저장 경합 수정은 같은 폴더의 임시 파일과 원자적 이름 바꾸기를 쓰고 실패 시 원본이 남는다. PR 30의 시작 스크립트는 출력만 늘었다. PR 34의 새 head는 main을 합친 것뿐이다.
- 채택·수정·기각·검토 대기: 네 PR 병합은 채택(김수빈의 답). PR 35는 검토 대기(범위 미확인으로 병합하지 않음).
- 사람이 실제로 확인한 내용과 수정한 내용: 김수빈이 카드에서 "안내 고친 뒤 병합"을 고르고 18:00 KST에 "ㄱㄱ"로 답했다. 화면과 코드를 사람이 직접 본 기록은 없다.
- 발생한 오류와 해결 과정: 카드의 답이 사본으로만 와서 병합을 두 번 멈추고 직접 답을 요청했다. PR 34는 PR 32 병합 뒤 기록 파일에서 충돌해, 담당이 main을 합친 head `2ad03ac`를 올린 뒤 병합했다.
- 변경 전후에 실행한 테스트와 실제 결과: 병합 직전 네 PR의 검사 모두 통과. main `6af53f9` 7개 성공, `af219b4` 8개 성공. `c23158d`는 다음 병합으로 runner·server 테스트가 취소됐다. `d0726aa`의 main 검사는 기록 시점에 끝나지 않았다.
- 관찰: PR 28 때 윈도우 "서버 켜기"의 실패(실행 50750674408)는 CI 단계에 남은 종료 코드 64가 원인이고 제품 결함이 아니다. 실행 50755576360에서 같은 증상이 그것만으로 나왔다. INTEG-23의 "원인 미확정"을 이렇게 정정한다.
- 실행 화면 또는 로그 경로: GitHub Actions 실행 50755576360, 50754628939(서버를 끄고 같은 포트에 다시 켜기 통과).
- 증거 파일 또는 커밋 ID: 병합 커밋 `6af53f9`(PR 32), `c23158d`(PR 27), `af219b4`(PR 30), `d0726aa`(PR 34).
- 다음 작업: 맥 작업 폴더가 비면 8080의 서버를 최신 main으로 바꾸고 화면을 점검한다.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-21 AUDIT-01 전체 점검, 설치본 예제, 문서와 기록 맞추기 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 개발 중인 기능과 따로 전체가 실제로 되는지와 마감 전에 남은 일을 확인해 달라는 요청. 점검에서 설치본에 예제가 없고(프로젝트 목록이 빈 배열), 문서 몇 곳이 지금 동작과 어긋나고, STATUS 머리 부분과 결과 표가 낡은 것이 나왔다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(세션 설정상 Claude Fable 5.2), 김수빈 맥의 임시 폴더 클론. `gh`, `git`, Docker 28.3.2, OpenJDK 21.0.8.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "지금 개발하는거 말고 전체적으로 잘 되어 있는지 확인하고 더 할거 없는지 봐바"(16:08 KST). 조율 담당 전달: 설치본에서도 "예제로 써 보기"가 실제로 동작하게 고칠 것, "AI 없이 만들기" 측정은 별도 절차로 나중에 하겠다고 기록할 것.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 처음에는 문서 수정만 제안했고 보류했다(열린 PR 세 개와 같은 파일). 그 뒤 예제를 Git 묶음 파일로 담아 처음 켤 때 푸는 방식을 골라 구현했다(`Examples.java`, `build-dist.sh`). 문서 5곳과 기록을 고쳤다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 예제를 등록한 뒤에도 화면에서는 "시험할 상황"이 비어 "점검 시작"을 누를 수 없었다(통합 쪽이 새 복제본에서 발견). 원인은 화면이 예시 입력 목록을 빌드 때 따로 만드는 사본에서 읽는 것이고, 그 사본은 저장소와 설치 묶음에 없다. 이 작업은 API로만 확인해 놓쳤다. 서버가 예시를 직접 주도록 고쳤다(`GET /api/examples`). GitHub Actions가 이 브랜치로 만든 묶음(실행 50769678591)을 맥의 임시 폴더에 설치해 화면에서 확인했다(18:32 KST): "예제로 써 보기"에 예제 두 개, 실습실 예약 예제의 브랜치가 extend와 book으로 골라져 있고 "시험할 상황"에 예시 둘이 나오며, "점검 시작"을 눌러 Docker 격리로 69.7초 뒤 "지금 합치면 안 됩니다, 같은 실습실 예약이 10분 겹칩니다"(위반 3)가 나왔다. 점검 중 v0.9.0이 다른 Host 이름의 요청에 200을 돌려주는 것을 봤다. main에는 Host 검사가 있어 새 판을 내면 해결된다(아직 내지 않았다).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `./gradlew --no-daemon cleanTest test`: backend 114, runner 40, inputgen 44, server 125건 통과(새 `ExamplesTest` 5건 포함). 설치 묶음으로 예제를 끝까지 돌린 결과와 확인하지 못한 것은 PR 본문에 적는다.
- 평가 스냅샷에 미치는 영향 — backend, runner, inputgen, prompts 변경 없음.
- 증거 파일 또는 커밋 ID, 실행 ID — 점검한 main `f5460f2`의 자동 검사 50747125927. 근거 항목: STATUS.md AUDIT-01, records/DECISIONS.md AUDIT-01 두 항목.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-21 INTEG-25 PR 37(설치본 예제, 예시 입력 API) 병합, 8080 데모를 최신 main으로 교체, PR 35 보류 김수빈(요청)

- 해결하려던 문제와 기존 동작: 8080의 데모는 12/21 11:53에 켠 옛 판(api 1.5)이었다. 새로 받은 폴더와 설치본에서는 예제의 "시험할 상황"이 비어 점검을 시작할 수 없었다.
- 도구 및 확인 가능한 모델·버전: Claude Code(Fable 5.2), `gh`, `git`, Gradle, Node 22, headless Chrome(playwright-core).
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — PR 37·35를 확인해 병합하고 8080을 최신 main으로 바꿔 화면을 점검한다. 김수빈의 메시지 "진행해"(23:16 KST, 병합과 데모 교체를 묻는 글에 대한 답).
- AI가 제안한 구조·코드·테스트·문서: 없음(검토, 병합, 교체, 이 기록).
- 검토 결과: PR 37은 막는 점 없음. PR 35는 내용에 문제가 없으나 새 head `89dbb5f`의 bundle 검사가 실패해 병합하지 않았다.
- 채택·수정·기각·검토 대기: PR 37 병합과 8080 교체는 채택(김수빈의 답). PR 35는 검토 대기(검사 실패로 보류).
- 사람이 실제로 확인한 내용과 수정한 내용: 김수빈이 "진행해"로 답했다. 화면을 사람이 직접 본 기록은 없다.
- 발생한 오류와 해결 과정: PR 35의 bundle 검사 실패(실행 50820603715, `/api/projects`가 `[]`). 서버가 뜬 직후 프로젝트 목록을 묻는 확인과 그 뒤에 도는 예제 풀기 사이의 경합으로 본다. 고치지 않았고 담당에게 알렸다.
- 변경 전후에 실행한 테스트와 실제 결과: PR 37 병합 직전 검사 11개 통과, main `5e351f3` 검사 성공. 맥에서 전체 테스트는 돌리지 않았다. 8080에서 공지 예제 MERGE_ONLY 8건, 예약 예제 MERGE_ONLY 3건.
- 관찰: 교체 전 사전 점검(8096, main `3f49074`)에서는 예시 입력 목록이 비어 있었고, PR 37이 들어간 8080에서는 화면이 `/api/examples`로 목록을 채웠다.
- 실행 화면 또는 로그 경로: `records/screens/2026-12-21-integ30-01`~`08`(8080에서 찍음). 서버 로그는 작업 폴더의 `server/evidence/2026-12-21-demo-main-8080.log`.
- 증거 파일 또는 커밋 ID: 병합 커밋 `5e351f3`. 실행 ID `R20261221-142005-4038`, `R20261221-142120-c18a`(8080), `R20261221-091745-f742`, `R20261221-091855-2cf5`(8096 사전 점검). 새 서버 PID 45765, jar sha256 `b5fd6520…3696`.
- 다음 작업: 설치본 예제 확인의 경합을 고친 뒤 PR 35를 다시 보고 병합한다.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-21 INTEG-25 덧붙임 PR 35(라이선스 표 고정, 윈도우 고지 확인) 병합, PR 39 검토 김수빈(요청)

- 해결하려던 문제와 기존 동작: INTEG-25에서 PR 35를 bundle 검사 실패로 보류했다.
- 도구 및 확인 가능한 모델·버전: Claude Code(Fable 5.2), `gh`, `git`.
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — PR 39를 검토하고, 수빈 님의 답 범위에 든다고 판단되면 병합한다. 김수빈의 메시지 "진행해"(23:16 KST).
- AI가 제안한 구조·코드·테스트·문서: 없음.
- 검토 결과: PR 35는 다시 돈 bundle 작업을 포함해 검사가 모두 통과해 병합했다. PR 39는 내용에 막는 점이 없으나 승인 범위 밖으로 보아 병합하지 않았다.
- 채택·수정·기각·검토 대기: PR 35 병합은 채택(김수빈의 답). PR 39는 검토 대기.
- 사람이 실제로 확인한 내용과 수정한 내용: 없음.
- 발생한 오류와 해결 과정: bundle 작업의 실패는 재실행에서 통과했다. 원인으로 본 경합은 main에 남아 있고 PR 39가 고친다.
- 변경 전후에 실행한 테스트와 실제 결과: PR 35 검사 10개 통과(윈도우 포함). PR 39 검사 8개 통과.
- 증거 파일 또는 커밋 ID: 병합 커밋 `3cc38aa`(PR 35). 실행 50820603715.
- 다음 작업: PR 39 병합 여부를 묻는다.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-21 AUDIT-02 설치본 예제 풀기를 포트 열기 전으로 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 설치본을 켠 직후 `/api/projects`가 빈 목록을 돌려줄 수 있었다. 예제 풀기가 서버가 요청을 받기 시작한 뒤에 돌았다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2)
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 조율 담당 전달: "제품 쪽에서 예제 풀기를 포트가 열리기 전에 끝내도록 고친 PR을 새 브랜치로 올려 주세요." 근거로 받은 것은 실패한 실행 번호 50820603715.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `Examples`를 `ApplicationRunner`에서 `SmartInitializingSingleton`으로 바꿨다. 예외가 나도 서버가 켜지게 잡았다. 테스트 `ExamplesStartupTest`를 더했다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 증상은 release 워크플로 bundle 검사의 간헐 실패(`/api/projects`가 `[]`). 원인은 AUDIT-01에서 예제 풀기를 서버가 다 켜진 뒤 도는 자리에 둔 것이다. 통합 쪽이 진단했고, 고치기 전 코드에서 새 테스트가 실패하는 것으로 확인했다. 고친 뒤 통과한다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `server`에서 `./gradlew --no-daemon test --tests 'mergeguard.server.ExamplesStartupTest' --tests 'mergeguard.server.ExamplesTest' --tests 'mergeguard.server.WebAndSystemTest'`: 9건 통과. 고치기 전 코드로는 `ExamplesStartupTest`가 실패. 설치 묶음으로 직접 켜 보지는 않았다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 증거 파일 또는 커밋 ID, 실행 ID — 실패한 실행 50820603715. STATUS.md AUDIT-02.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
- 덧붙임(검토 뒤) — 포트를 열기 전에 도는 만큼 git이 응답하지 않으면 서버 시작이 늦어진다(호출마다 60초, 통합 쪽 지적). 예제 전체에 30초 한도를 두고, 넘으면 남은 예제는 다음에 켤 때 다시 하게 했다. git 출력을 파이프로 읽던 것은 멈춘 git에서 시간 제한이 듣지 않아 파일로 받게 고쳤다. `ExamplesTest`에 멈춘 git 테스트 1건을 더했다(맥에서 통과, 윈도우에서는 건너뜀). release 워크플로의 bundle 검사가 `server/**` 변경에도 돌게 했다.

## 2026-12-21 INTEG-26 PR 39(예제 풀기를 포트를 열기 전에 끝냄, 시간 한도) 병합 김수빈(요청)

- 해결하려던 문제와 기존 동작: 설치본의 예제 풀기가 서버가 요청을 받기 시작한 뒤에 돌아, 켠 직후 프로젝트 목록이 빌 수 있었다(bundle 검사 실패, 실행 50820603715).
- 도구 및 확인 가능한 모델·버전: Claude Code(Fable 5.2), `gh`, `git`.
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — PR 39가 main에 맞춰지면 추가 diff와 검사를 확인하고 병합한다. 김수빈의 결정 카드 답 "병합"(23:39 KST).
- AI가 제안한 구조·코드·테스트·문서: 없음(검토, 병합, 이 기록).
- 검토 결과: `Examples`가 SmartInitializingSingleton으로 포트를 열기 전에 돌고, 실패해도 서버는 켜지며, 전체 30초 한도가 있다. runner·backend 변경 없음.
- 채택·수정·기각·검토 대기: 병합은 채택(김수빈의 카드 답). 검토는 검토 대기.
- 사람이 실제로 확인한 내용과 수정한 내용: 김수빈이 카드에서 "병합"을 골랐다.
- 발생한 오류와 해결 과정: 없음.
- 변경 전후에 실행한 테스트와 실제 결과: 병합 직전 검사 10개 통과(bundle, 윈도우 포함). 맥에서는 돌리지 않았다.
- 증거 파일 또는 커밋 ID: 병합 커밋 `90a342c`.
- 다음 작업: v0.10.0 전에 설치 묶음을 새 폴더에 설치해 예제가 처음부터 보이는지 확인한다.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-21 AUDIT-03 판 번호 0.10.0과 맥 새 설치 확인 김수빈(요청)

- 해결하려던 문제와 기존 동작 — Releases에 있는 v0.9.0이 main보다 많이 뒤처져 있다(설치본 예제, 윈도우 설치, AI 연결, Host 검사 없음). v0.10.0 비공개 릴리스를 내려면 `VERSION`이 태그와 같아야 한다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2), 김수빈 맥의 임시 폴더. Docker 격리.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈의 답 "ㄱㄱ"(v0.10.0 비공개 릴리스 질문에 대한 답, 조율 담당 전달). 조율 담당 전달: "VERSION 0.10.0 PR을 내고, 합쳐진 뒤 설치 묶음을 맥의 새 폴더에 직접 설치해 켜 보는 확인과 윈도우 새 설치 확인을 거쳐 v0.10.0을 비공개로 태그".
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `VERSION` 한 줄. 코드 변경 없음.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 오류 없음. 통합 쪽 검토에서 맥 설치 확인이 기록에 빠졌고 PR 본문의 윈도우 설명이 사실과 다르다는 지적을 받아 고쳤다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — STATUS.md AUDIT-03의 "맥 새 설치 확인"에 명령과 결과를 적었다(묶음 0.10.0-dev.46, 실행 50826794831, 공지 예제 위반 8, 75.5초, 실행 R20261221-145626-c0eb). 태그로 만든 묶음과 윈도우는 아직 확인하지 않았다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 증거 파일 또는 커밋 ID, 실행 ID — GitHub Actions 50826794831(bundle), 50826794790(ci).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-22 INTEG-27 PR 42(판 번호 0.10.0) 검토 뒤 병합 김수빈(요청)

- 해결하려던 문제와 기존 동작: v0.10.0 비공개 릴리스를 내려면 `VERSION`이 태그와 같아야 한다. main의 `VERSION`은 0.9.0이었다.
- 도구 및 확인 가능한 모델·버전: Claude Code(Fable 5.2), `gh`, `git`.
- 주요 프롬프트 원문 또는 정확한 요약: 조율 담당 전달 — PR 42를 검토하고, 김수빈의 답이 직접 확인되면 merge commit으로 병합한다. 태그, Release, 공개 전환은 하지 않는다. 김수빈의 결정 카드 답 "병합"(12-22 00:07 KST, 카드 "병합할까요: 판 번호를 0.10.0으로 올리는 PR 42?").
- AI가 제안한 구조·코드·테스트·문서: 없음(검토, 병합, 이 기록).
- 검토 결과: 바뀐 것은 `VERSION` 한 줄과 기록뿐이다. 병합만으로 태그나 Release가 생기지 않는다(`publish`는 v 태그 push에서만). Homebrew 초안의 v0.9.0 주소는 릴리스 뒤 맞춘다. 플러그인과 web의 판 번호(0.1.0)를 제품 판과 따로 두는 것은 조율 담당(Claude)이 정한 것이고(조율 담당 전달) 김수빈의 결정은 아니다. AUDIT-03의 "통합 쪽 전달" 표현은 사실과 달라 STATUS 통합 32차에서 정정했다.
- 채택·수정·기각·검토 대기: 병합은 채택(김수빈의 카드 답). 검토는 검토 대기.
- 사람이 실제로 확인한 내용과 수정한 내용: 김수빈이 카드에서 "병합"을 골랐다.
- 발생한 오류와 해결 과정: 첫 요청 때는 병합하지 않았다. 도착한 김수빈의 말이 "ㄱㄱ"뿐이어서 무엇에 대한 답인지 직접 확인할 수 없었고, 맥 새 설치 확인의 기록이 없었다. 기록이 더해지고 카드 답이 도착한 뒤 병합했다.
- 변경 전후에 실행한 테스트와 실제 결과: 병합 직전 검사 7개 통과, `publish` 건너뜀. 병합 뒤 main 검사 6개 통과(실행 50830048187). 맥에서는 돌리지 않았다. 맥 새 설치는 다시 해 보지 않았고 윈도우는 확인되지 않았다.
- 증거 파일 또는 커밋 ID: 병합 커밋 `45f8851`, PR head `2a2d4b0`.
- 다음 작업: main `45f8851`에서 windows 워크플로를 수동으로 돌려 윈도우 새 설치를 확인한다.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-22 AUDIT-04 v0.10.0 릴리스, Homebrew 초안 맞추기 김수빈(요청)

- 해결하려던 문제와 기존 동작 — Releases에는 v0.9.0만 있었고 main보다 많이 뒤처져 있었다. Homebrew 초안은 v0.9.0 주소에 sha256 자리가 0이었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2), 김수빈 맥의 임시 폴더, GitHub Actions.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "ㄱㄱ"(v0.10.0 비공개 릴리스), "릴리즈도 올린다매", "pr 올릴 때 너무 제 3자가 하는거 같잖아, 내가 pr 올리는 것처럼 해야지", "빼자"(커밋의 Co-Authored-By 줄).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 태그와 릴리스, 릴리스 노트 초안, `packaging/homebrew/mergeguard.rb`의 주소와 sha256. 코드 변경 없음.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈). 릴리스 노트는 김수빈이 읽고 고칠 수 있게 알렸다.
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 김수빈이 PR과 커밋의 말투, Co-Authored-By 줄을 빼는 것을 정했다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 오류 없음.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — STATUS.md AUDIT-04에 적었다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 증거 파일 또는 커밋 ID, 실행 ID — 태그 `v0.10.0`(main `45f8851`), GitHub Actions 50830048187(ci), 50831141755(windows), 50833097621(release).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-22 AUDIT-05 GitHub 로그인 상태가 잠깐 어긋나던 것 김수빈(요청)

- 해결하려던 문제와 기존 동작 — `ConnectTest`의 GitHub 로그인 테스트가 가끔 실패했다. 로그인이 끝나는 순간 "연결됨"과 "코드 입력을 기다리는 중"이 같이 나올 수 있었다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2), 김수빈 맥의 임시 폴더.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "나 자는동안 계속 다 확인하면서 생각해보고 계속 개발 진행해". 받은 자료는 실패 위치(테스트 552행 부근, connected 직후 pending이 남음).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `GitHubLogin`에서 토큰 파일 쓰기와 pending 지우기를 한 잠금으로 묶고, 상태 읽기도 같은 잠금으로 했다. 기다리는 사이에 로그아웃하거나 새로 시작하면 뒤늦게 온 토큰을 저장하지 않게 했다. 테스트 1건을 더했다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 코드를 읽어 순서를 확인했다(파일 쓰기, 그다음 pending 지우기, 읽는 쪽은 잠금 없음). 흔들림 자체는 맥에서 재현하지 못했다. 로그아웃 뒤에도 토큰이 저장되는 결함은 새 테스트로 재현했다(고치기 전: `{"connected":true,"login":"octo"}`, 고친 뒤 통과).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — `server`에서 `./gradlew --no-daemon cleanTest test --tests 'mergeguard.server.ConnectTest'`: 15건 통과. 다른 테스트 하나가 여러 번 중 한 번 실패한 것은 원인을 찾지 못했다(STATUS.md AUDIT-05).
- 평가 스냅샷에 미치는 영향 — 없음.
- 증거 파일 또는 커밋 ID, 실행 ID — STATUS.md AUDIT-05.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-22 AUDIT-06 윈도우에서 Git을 방금 설치한 창에서도 Git 찾기 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 윈도우에서 Git을 방금 설치한 창은 PATH가 예전 것이라 설치 스크립트가 Git이 없다고 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2), GitHub Actions(windows-latest).
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈이 윈도우 10 PC에서 설치한 터미널 출력을 붙여 주었다(설치 성공, Java 받기 성공, winget으로 Git 설치 뒤에도 "Git이 필요합니다").
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `install.ps1`, `mergeguard.ps1`의 Git 찾기와 안내 문구, `mergeguard.cmd`의 모듈 경로, windows 워크플로의 새 단계, README와 INSTALL.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 김수빈이 실제 윈도우 PC에서 증상을 확인했다. 고친 판은 아직 사람이 확인하지 않았다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 첫 CI 실행 실패: PowerShell 7에서 5.1을 부르면 `Get-FileHash`를 못 찾음(모듈 경로). 스크립트에서 고쳤다. 둘째 실패: 일부러 실패시킨 명령의 종료 코드가 남아 단계가 실패. 단계 끝에 종료 코드를 정했다. 셋째 실행에서 통과.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — STATUS.md AUDIT-06에 적었다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 증거 파일 또는 커밋 ID, 실행 ID — GitHub Actions 50837449553(windows).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## 2026-12-22 INTEG-28 v0.10.0 릴리스 확인, PR 44·47·45 검토 뒤 병합 김수빈(요청)

- 해결하려던 문제와 기존 동작: v0.10.0 릴리스가 실제로 올라갔는지와 뒷정리 PR 44가 실제와 맞는지 확인이 필요했다. 이어 김수빈이 자는 동안 올라온 PR 47(GitHub 로그인 상태), PR 45(윈도우의 Git 찾기)를 검토해 합쳐야 했다.
- 도구 및 확인 가능한 모델·버전: Claude Code, `gh`, `git`.
- 주요 프롬프트 원문 또는 정확한 요약: 김수빈 "릴리즈도 올린다매"(12-22 00:17 KST). 김수빈의 결정 카드 답 "병합"(12-22 00:36 KST, 카드 "병합할까요: v0.10.0 릴리스 뒷정리 PR 44?"). 김수빈 "일단 난 이제 잘거니깐 너가 나 자는동안 계속 다 확인하면서 생각해보고 계속 개발 진행해, … 웬만한 모든 일들은 허락 안 받고 진행해도 되고 진짜 이건 허락 받아야 할거 같으면 따로 빼두고 아침 9시쯤에 물어봐"(12-22 00:43 KST). 조율 담당 전달 — 검토해 이상이 없고 검사가 통과하면 카드 없이 merge commit으로 병합하고, 공개 전환·새 태그와 Release·삭제·유료 결정·안전 관문을 약하게 하는 변경은 아침에 묻는다.
- AI가 제안한 구조·코드·테스트·문서: 없음(사실 확인, 검토, 병합, 이 기록, 빠진 기록 두 줄 복원).
- 검토 결과: STATUS.md 통합 33차에 적었다. 세 PR 모두 막는 점이 없었다.
- 채택·수정·기각·검토 대기: PR 44 병합은 채택(김수빈의 카드 답). PR 47·45 병합은 김수빈의 밤사이 지시에 따른 것이고 검토 대기.
- 사람이 실제로 확인한 내용과 수정한 내용: 김수빈이 카드에서 PR 44의 "병합"을 골랐다. PR 47·45는 아직 사람이 확인하지 않았다.
- 발생한 오류와 해결 과정: (1) PR 44의 첫 병합 시도는 head가 바뀌어 거절됐다. 더해진 커밋(릴리스 시각 정정)을 읽고 검사 통과 뒤 병합했다. (2) PR 44의 ci 첫 시도에서 `ConnectTest` 1건이 실패했고 그 작업만 다시 돌려 통과했다. 원인은 PR 47이 고쳤다. (3) PR 47 병합 뒤 PR 45가 기록 파일에서 충돌했고, 담당 쪽이 맞춘 뒤 병합했다. 그 과정에서 빠진 AUDIT-05의 두 줄은 이 PR에서 되살렸다. (4) 01:03 KST쯤부터 GitHub Actions 작업이 사용량 한도 사유로 시작되지 못한다. 해결하지 않았다(유료 결정이라 아침에 묻는다).
- 변경 전후에 실행한 테스트와 실제 결과: PR 44 검사 10개 통과, PR 47 검사 9개 통과, PR 45 검사 10개 통과(모두 윈도우 포함, `publish`는 건너뜀). 병합 뒤 main ci는 `d57e3c2`, `d135a0f`에서 통과, `5b9b6e1`에서는 사용량 한도로 돌지 못했다. 맥에서는 돌리지 않았다.
- 증거 파일 또는 커밋 ID: 병합 커밋 `d57e3c2`(PR 44), `d135a0f`(PR 47), `5b9b6e1`(PR 45). GitHub Actions 50834676524(ConnectTest 실패와 재실행), 50841665404(사용량 한도로 실패한 main ci).
- 다음 작업: PR 49의 초안이 풀리면 검토를 마치고 병합한다.
- 검토 담당자 및 검토 일자: 김수빈(검토 대기)

## 2026-12-22 AUDIT-07 맥과 리눅스의 Git 확인, Docker 없는 예제 점검 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 맥과 리눅스의 `mergeguard`는 Git이 없어도 켜졌다. 그러면 예제 목록이 비고 이유가 보이지 않는다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2), 김수빈 맥의 임시 폴더.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "나 자는동안 계속 다 확인하면서 생각해보고 계속 개발 진행해".
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — `packaging/mergeguard`의 `need_git`, release 워크플로의 새 단계, INSTALL 한 줄.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 이 PR의 윈도우 검사가 실패로 나왔다. 단계가 하나도 돌지 않았고 GitHub의 사유는 결제 실패 또는 지출 한도다. 코드 문제가 아니며 해결되지 않았다(김수빈 확인 필요).
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — STATUS.md AUDIT-07에 적었다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 증거 파일 또는 커밋 ID, 실행 ID — GitHub Actions 50840302166(windows, 시작 못 함). 맥 실행 R20261221-160522-49f2, R20261221-160611-1a1d(임시 폴더라 기록은 남기지 않았다).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
