# 2026-12-18 예약 도메인 실행기 연결 작업 기록 (병합용)

다른 작업과 편집이 겹치지 않도록 따로 쓴 파일이다. 아래 세 절을 각각 `records/AI_LOG.md`, `records/DECISIONS.md`, `STATUS.md`에 덧붙이면 된다. 모든 실행은 Claude 클라우드 환경(Ubuntu, OpenJDK 21.0.13, Git 2.43.0, Docker 29.9.3)의 사본에서 했다. 김수빈 맥에서는 아직 재현하지 않았다.

---

## AI_LOG.md에 추가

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
- 검토 담당자 및 검토 일자 — 미정

---

## DECISIONS.md에 추가

## 2026-12-18 예약 실험 앱의 병합 오류 설계

- 상태와 담당자 — 제안(Claude), 검토 대기(김수빈)
- 검토한 대안과 선택 이유 — (1) A가 연장분을 별도 테이블에 두고 B는 원래 종료 열만 읽는 방식, (2) B가 방별 예약표를 메모리에 두고 초기화 때만 DB에서 읽는 방식을 비교했다. (1)은 최종 상태 조회(관측 API)를 A가 고쳐야 해서 "기능 브랜치는 관측 인터페이스를 바꾸지 않는다"는 원칙과 어긋난다. (2)를 택했다. 두 브랜치가 서로 다른 파일만 추가해 Git이 자동 병합하고, 각자 테스트는 통과하며, 병합본에서 B가 연장 전 종료 시각을 보는 계약 예시(09:00~10:00 → 10:10 연장, 10:00 접수 확정, 10분 겹침)가 그대로 나온다.
- 영향받는 규칙, 화면, 테스트 — booking-lab의 `RoomSchedule`, `ReservationService`, `ExtensionService`. 판정 규칙은 변경 없음.
- 검증 결과와 근거 위치 — `runner/evidence/2026-12-18-booking-docker.log` 1·3·4·5번
- 재검토가 필요한 조건 — 검토에서 예약 시나리오를 다르게 정할 때

## 2026-12-18 예약 실험 앱에 메모리 내장 DB(H2) 사용

- 상태와 담당자 — 제안(Claude), 검토 대기(김수빈)
- 검토한 대안과 선택 이유 — 공지 앱처럼 자바 컬렉션만 쓰는 방법도 있었다. 계약의 "API 응답과 최종 DB 상태 일치 확인"과 "실험별로 초기화하는 내장 DB"를 실제로 보이려고 H2 메모리 DB(`jdbc:h2:mem`)와 `JdbcTemplate`을 썼다. 파일을 쓰지 않아 읽기 전용 컨테이너에서도 돌고, 컨테이너마다 새 DB다. 최종 상태는 `GET /api/lab/bookings`가 기능 코드를 거치지 않고 테이블을 바로 읽는다. 단위 테스트는 메모리 저장소를 써서 빠르게 유지했다.
- 영향받는 규칙, 화면, 테스트 — booking-lab 의존성(spring-boot-starter-jdbc, h2). 제품(backend, runner) 의존성은 늘지 않았다.
- 검증 결과와 근거 위치 — 모든 예약 실행에서 버전마다 DB 상태를 읽음(`runs/<id>/<버전>/observation.json`의 bookings)
- 재검토가 필요한 조건 — 실제 DB(MySQL 등)와의 차이를 보여야 할 때

## 2026-12-18 예약 관측 프로그램의 응답 분류와 건너뜀

- 상태와 담당자 — 제안(Claude), 검토 대기(김수빈)
- 검토한 대안과 선택 이유 — 2xx는 수락, 409는 거절, 그 밖(404·500 등)은 ERROR로 둔다. 앱이 켜졌다고 보고하지 않은 기능만 요청 없이 SKIPPED로 남기고, 실행기는 켜진 기능 목록이 버전 규격과 다르면 관측을 버린다(FEATURE_MISMATCH). 이렇게 해서 "API 누락·서버 오류를 기능 미지원으로 해석하지 않는다"를 지킨다. ERROR는 판정 모듈이 SERVER_ERROR로 보류한다.
- 영향받는 규칙, 화면, 테스트 — BookingProbe, BookingProbeTest 8건
- 검증 결과와 근거 위치 — 테스트 통과, A·B 뒤바꿈 실행이 INCONCLUSIVE
- 재검토가 필요한 조건 — 실험 앱이 409 외의 상태 코드로 거절을 표현할 때

## 2026-12-18 실행기의 도메인 선택과 구조

- 상태와 담당자 — 제안(Claude), 검토 대기(김수빈)
- 검토한 대안과 선택 이유 — 명령줄 옵션 `--domain`을 추가하는 대신 입력 JSON의 `domain` 값으로 고른다(입력 스키마에 이미 있는 값이라 서로 어긋날 수 없다). 공지 전용 코드는 `NoticeDomain`으로 옮기고 실행 흐름(복제, 병합, 빌드, 격리, 기록)은 한 곳에 남겼다. `server/`가 실행기를 부를 때도 입력 파일만 넘기면 된다.
- 영향받는 규칙, 화면, 테스트 — FourVersionRunner, Isolation, Report. run.json에 예약일 때 checks.<버전>에 responses, expectedResponses, dbState, expectedDbState, overlaps, violations가 들어간다(화면 담당이 읽을 필드).
- 검증 결과와 근거 위치 — 공지 리팩터링 전 실행을 새 코드로 재실행해 관측·판정 해시가 같음(`runner/evidence/2026-12-18-notice-regression.log`)
- 재검토가 필요한 조건 — 세 번째 도메인을 추가할 때

## 2026-12-18 정상 대조 사례

- 상태와 담당자 — 제안(Claude), 검토 대기(김수빈)
- 검토한 대안과 선택 이유 — 입력 대조(10:10 시작, 맞닿음)와 코드 대조(B만 다른 구현 `feature/book-db-check`) 둘 다 둔다. 같은 겹침 입력과 같은 A에서 B 구현만 바꾸면 PASS가 나오므로, 판정이 입력 숫자가 아니라 실제 동작을 본다는 근거가 된다. 순서 반전 입력은 `examples/`를 건드리지 않으려고 `lab/inputs/`에 두었다.
- 검증 결과와 근거 위치 — `runner/evidence/2026-12-18-booking-docker.log` 4·5·6번 모두 PASS

---

## STATUS.md에 추가

### 2026-12-18 / Claude Code(Opus 5.5, 김수빈 요청) / 예약 도메인 실행기 연결, 기준: M2 실행기 결과물(공지)

- 변경 파일 — 신규 `lab/booking-lab-src/`, `lab/build-booking-lab.sh`, `lab/inputs/booking-overlap-reversed.json`, `runner/verify-booking.sh`, runner 신규 소스 6개·테스트 2개, `records/additions/2026-12-18-booking-runner.md`. 변경 `runner/` FourVersionRunner·Isolation·NoticeProbe·Report·Main·README. `backend/` 변경 없음.
- 실행 명령·결과·증거 위치 — 위 AI_LOG 항목 M2-BOOKING-01의 표. 실행기 테스트 21건 통과, Docker 실제 실행 7가지 + 공지 회귀 3건.
- 상태표 갱신 제안 — M2 행: "공지·예약 두 도메인 명령줄 실행기 동작(검토 대기). 서버 API는 server/ 담당". 현재 보유에 booking-lab 추가. "실행된 제품 검증"의 "예약은 수작업 관측값 단위 테스트만"을 "예약도 실제 네 버전 Git 실행과 Docker 격리 실행 결과 있음(클라우드)"으로.
- 남은 문제와 미실행 검증 — 맥 재현 안 함. 예약의 프로세스 격리 실행 안 함. 예약 시나리오(방 1개, 요청 2개)는 김수빈 검토 전. 화면 캡처 없음.
- 사람이 확인할 판단 — 위 DECISIONS 5개 항목.
- 다음 세션 첫 작업 — 맥에서 `lab/build-booking-lab.sh ../MergeGuard-lab/booking-lab`과 `runner/verify-booking.sh ../MergeGuard-lab/booking-lab docker`를 돌려 같은 커밋 ID(main 3d9a76f, fix 9eed0ea)와 같은 판정이 나오는지 확인한다.
