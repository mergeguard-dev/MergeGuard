# booking-lab (MergeGuard 실험용 저장소)

실습실 예약을 처리하는 작은 Spring Boot 앱이다. 메모리 내장 DB(H2)를 쓰고 실행마다 새로 시작한다. 합성 예약 ID만 쓴다.

- `main` — 공통 구조. 예약 기능(`BookingFeature`)이 하나도 없다.
- `feature/extend` — 기존 예약의 종료 연장 (`ExtensionService`).
- `feature/book` — 신규 예약 접수 (`ReservationService`, 방별 예약표를 메모리에 둔다).

## 관측 인터페이스 (모든 버전 공통)

| 요청 | 설명 |
|---|---|
| `GET /api/lab/features` | 켜진 기능 이름 목록 (`EXTEND`, `BOOK`) |
| `POST /api/lab/reset` | `{"bookings":[{"id","room","start","end"}]}` 로 DB를 비우고 초기 예약을 넣는다 |
| `GET /api/lab/bookings` | DB의 확정 예약 `[{"id","room","start","end"}]` (기능 코드를 거치지 않음) |

## 기능 API (기능 브랜치가 추가)

| 요청 | 응답 |
|---|---|
| `POST /api/bookings/{id}/extension` `{"minutes"}` | 200 연장됨, 409 다른 예약과 겹침, 404 없는 예약 |
| `POST /api/bookings` `{"id","room","start","end"}` | 201 접수됨, 409 겹침 |
