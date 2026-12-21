# notice-lab (MergeGuard 실험용 저장소)

공지 알림을 모의 발송하는 작은 Spring Boot 앱이다. 합성 학생 ID만 쓰고 실제 메일·푸시·문자는 보내지 않는다.

- `main` — 공통 구조. 발송 경로(`NoticeChannel`)가 하나도 없다.
- `feature/department` — 학과 구독자에게 보내는 `DepartmentChannel` 추가.
- `feature/keyword` — 키워드 구독자에게 보내는 `KeywordChannel` 추가.

## 관측 인터페이스 (모든 버전 공통)

| 요청 | 설명 |
|---|---|
| `GET /api/lab/features` | 켜진 발송 경로 이름 목록 |
| `POST /api/lab/reset` | 구독과 발송 기록 초기화 |
| `POST /api/subscriptions` | `{"studentId","type":"DEPARTMENT"\|"KEYWORD","value"}` |
| `POST /api/notices` | `{"id","department","title"}` 공지 발행 |
| `GET /api/lab/deliveries` | 모의 발송기 기록 `[{"noticeId","studentId","channel"}]` |
