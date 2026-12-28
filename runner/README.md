# 네 버전 실행기 (M2)

팀 실험용 저장소의 두 브랜치를 골라 BASE·A·B·MERGED(+FIXED)를 실제로 빌드하고 실행한 뒤, 관측값을 `backend/`의 판정 모듈(공지 `NoticeJudge`, 예약 `BookingJudge`)에 넘긴다. 판정 규칙은 이 폴더에 없다. `backend/`는 고치지 않고 Gradle 복합 빌드로 가져다 쓴다.

현재 지원: 공지 알림(등록 프로젝트 `notice-lab`)과 실습실 예약(`booking-lab`), 명령줄 실행. 도메인은 입력 JSON의 `domain` 값으로 고른다. `POST /api/runs` 서버는 `server/`에서 따로 만든다.

## 처음 한 번

MergeGuard 폴더에서 실행한다. JDK 21, Git, (권장) Docker가 필요하다.

```bash
# 1. 실험용 저장소 만들기. 제품 폴더 밖에 별도 Git 이력으로 생긴다. 이미 있으면 건드리지 않는다.
lab/build-notice-lab.sh ../MergeGuard-lab/notice-lab
lab/build-booking-lab.sh ../MergeGuard-lab/booking-lab

# 2. 실행기 빌드와 단위 테스트
(cd runner && ./gradlew test installDist)
```

## 실행

```bash
RUN=runner/build/install/mergeguard-run/bin/mergeguard-run

# 네 버전 실행
$RUN run --repo ../MergeGuard-lab/notice-lab --a feature/department --b feature/keyword \
         --input examples/notice-overlap.json

# 같은 조건 재실행 (저장된 커밋 ID, 입력 사본, 이미지 다이제스트 사용)
$RUN replay <실행 ID>

# 수정본 재검증 (원래 실행에 연결)
$RUN run --repo ../MergeGuard-lab/notice-lab --a feature/department --b feature/keyword \
         --fixed fix/dedupe-recipients --parent <실행 ID> --input runs/<실행 ID>/input.json

# 도중에 강제로 끝낸 실행이 남긴 컨테이너, 네트워크, 임시 폴더 치우기 (서버가 점검을 취소하거나 꺼질 때, 갑자기 꺼진 뒤 다시 켤 때 부른다)
$RUN cleanup <실행 ID>

# Docker가 없으면
$RUN run ... --isolation process

# 여덟 경우를 한 번에 돌리고 출력 남기기
runner/verify-m2.sh ../MergeGuard-lab/notice-lab docker > runner/evidence/<날짜>-m2-docker.log 2>&1

# 예약: 일곱 경우 (겹침, 재실행, 수정본, 맞닿음, 순서 반전, 정상 대조 브랜치, A·B 뒤바꿈)
runner/verify-booking.sh ../MergeGuard-lab/booking-lab docker > runner/evidence/<날짜>-booking-docker.log 2>&1
```

직접 연결한 프로젝트(`domain: custom`)는 요청과 관측을 적은 연결 파일과 사람이 승인한 규칙을 함께 준다. 형식은 [docs/QUICKSTART.md](../docs/QUICKSTART.md). 두 파일의 사본이 실행 기록에 남고 재실행은 그 사본을 쓴다. 보통은 서버가 대신 넘긴다.

```bash
$RUN run --repo ../MergeGuard-lab/shop-lab --a feature/coupon --b feature/point \
         --input <입력.json> --adapter lab/shop-lab-src/mergeguard/adapter.json --rules <승인된 규칙.json>
```

종료 코드: 0 PASS, 1 VIOLATION, 2 TEXT_CONFLICT, 3 INCONCLUSIVE, 4 INVALID_INPUT.

## 한 번의 실행에서 일어나는 일

1. 입력 JSON을 `runs/<실행 ID>/input.json`에 복사하고 SHA-256을 남긴 뒤 `NoticeCaseParser`로 검증한다.
2. 원본 저장소에서 A·B의 커밋 ID와 공통 조상(BASE)을 읽는다. 공통 조상이 하나가 아니면 INCONCLUSIVE.
3. 새 임시 폴더에 원본을 복제해 A에 B를 병합한다. Git이 충돌을 보고하면 TEXT_CONFLICT로 끝내고 아무것도 실행하지 않는다.
4. 버전마다 새 복제본에서 `sh gradlew --no-daemon bootJar test --continue`로 빌드한다. `build/libs/app.jar`가 없으면 BUILD_FAILED.
5. 버전마다 새 컨테이너(`--network none`, 읽기 전용 루트, 메모리 768MB, 관리자가 아닌 계정, `--cap-drop ALL`, `--security-opt no-new-privileges`)에서 앱을 띄우고, 같은 컨테이너 안의 관측 프로그램이 같은 요청을 보낸다.
   - 공지(`NoticeProbe`): 초기화 → 구독 등록 → 공지 발행 → 발송 기록 조회.
   - 예약(`BookingProbe`): 초기화(기존 예약 1건) → 입력 `order` 순서대로 연장·신규 접수 → DB 예약 조회. 앱이 켜졌다고 보고하지 않은 기능은 요청하지 않고 SKIPPED로 남긴다. 켜졌다고 보고한 기능이 404·500을 내면 ERROR(판정 보류)다. 2xx는 수락, 409는 거절.
   - 예약의 최종 상태는 기능 코드를 거치지 않고 DB에서 바로 읽는다(`GET /api/lab/bookings`). API 응답과 DB가 다르면 판정 모듈이 BOOKING_STATE 위반으로 남긴다.
6. 켜진 기능 목록이 버전의 기대와 다르면 관측을 버린다(FEATURE_MISMATCH). API 오류도 "기능 없음"으로 보지 않는다.
7. 관측값을 도메인의 판정 모듈(`NoticeJudge.judge` 또는 `BookingJudge.judge`)에 넘겨 판정하고 `runs/<실행 ID>/run.json`에 기록한다. 임시 폴더를 지우고 원본 저장소 상태가 실행 전과 같은지 확인한다.

## 기록 (`runs/<실행 ID>/`)

- `run.json` — runId, parentRunId, kind, caseId, 입력 해시, 브랜치 이름과 네 버전 커밋 ID, 병합 출력, 격리 방식과 이미지 다이제스트, 버전별 실행 상태·소요 시간·팀 테스트 결과, 버전별 검사 요약, 판정과 위반 목록, 관측·판정 해시, 원본 불변 여부.
- `<버전>/build.log`, `app.log`, `container.log`, `observation.json`(실제 발송 기록).

"팀테스트" 열은 실험 저장소가 원래 가진 단위 테스트 결과다. 판정에는 쓰지 않는다. MERGED에서 팀 테스트가 모두 통과해도 규칙 위반이 나올 수 있다는 점을 보여 주려고 남긴다.

## 실험 저장소 `notice-lab`의 브랜치

| 브랜치 | 내용 |
|---|---|
| `main` | 공통 구조. 발송 경로 없음 |
| `feature/department` | `DepartmentChannel.java`와 그 테스트만 추가 |
| `feature/keyword` | `KeywordChannel.java`와 그 테스트만 추가 |
| `fix/dedupe-recipients` | 두 기능을 병합한 뒤 `NoticeService`가 학생마다 한 번만 보내게 수정 |
| `demo/department-audit`, `demo/keyword-strip` | 같은 줄을 다르게 고침(텍스트 충돌 확인용) |
| `demo/keyword-broken` | 컴파일 오류(빌드 실패 확인용) |

소스는 `lab/notice-lab-src/`에 단계별로 있고, `lab/build-notice-lab.sh`가 작성자와 날짜를 고정해 커밋하므로 어느 PC에서 만들어도 커밋 ID가 같다.

## 실험 저장소 `booking-lab`의 브랜치

| 브랜치 | 내용 |
|---|---|
| `main` | 공통 구조, 내장 DB(H2, 실행마다 새로), 관측 API. 예약 기능 없음 |
| `feature/extend` | `ExtensionService` 추가: 다른 예약과 겹치지 않으면 DB의 종료 시각을 늘린다 |
| `feature/book` | `ReservationService`·`RoomSchedule` 추가: 방별 예약표를 메모리에 두고 초기화 때만 DB에서 읽는다 |
| `feature/book-db-check` | 정상 대조용 B: 접수 때마다 DB를 읽어 겹침을 검사한다 |
| `fix/book-checks-db` | 두 기능을 병합한 뒤 접수의 겹침 검사를 DB 기준으로 바꾸고 `RoomSchedule` 삭제 |

`feature/extend`와 `feature/book`은 서로 다른 파일만 추가하므로 Git이 자동 병합한다. 둘 다 자기 브랜치의 테스트는 통과한다. 병합본에서는 연장이 DB만 고치고 접수는 메모리 예약표(연장 전 종료 시각)를 보므로, 09:00~10:00을 10:10까지 늘린 뒤 10:00 시작 예약도 확정해 10분이 겹친다. 소스는 `lab/booking-lab-src/`에 단계별로 있다.
