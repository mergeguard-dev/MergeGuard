# MergeGuard 웹 화면 (M3)

네 버전 실행 결과를 비교하는 React + TypeScript 화면. 실행 서버(`server/`, API는 `server/API.md` v1)에 붙거나, 서버 없이 `runs/`의 실제 실행 기록을 읽기 전용으로 보여 준다. 화면의 숫자는 모두 실행 기록과 입력 파일에서 읽거나 계산한다. 코드에 시연 숫자를 적지 않는다.

## 실행

Node 20 이상(검증 22.23). MergeGuard/web 에서(서버는 server/README.md, 기본 localhost:8080):

```bash
npm install
npm run dev:fixtures   # 서버 없이 runs/ 기록 보기. http://localhost:5173/?mode=fixtures
npm run dev            # 실행 서버 연결. /api 를 http://localhost:8080 으로 프록시
MERGEGUARD_API=http://localhost:9090 npm run dev   # 서버 주소가 다르면
npm test               # 컴포넌트·모델 테스트 (runs/ 사본을 먼저 만든다)
npm run build          # dist/ 정적 파일. dist/index.html?mode=fixtures 는 정적 서버로 열기
```

`npm run fixtures`는 `../runs/<실행 ID>/`의 `run.json`, `input.json`, 버전별 `observation.json`과 로그 끝 64KB를 `public/fixtures/`로 복사한다(로그의 `Picked up ...` 환경 줄은 뺀다). 새 실행을 한 뒤 다시 돌리면 화면에 나온다. `npm test`, `npm run build`, `npm run dev:fixtures`는 이 복사를 하지 않으므로, 들어 있는 표본 기록은 `npm run fixtures`를 직접 실행할 때만 바뀐다.

## 화면

디자인 기준은 [DESIGN.md](DESIGN.md).

| 주소 | 화면 | 하는 일 |
|---|---|---|
| `#/` | 프로젝트와 이력 | 가장 최근 점검의 병합 그림과 결론, 프로젝트별 마지막 결과, Claude 변경 분석, 결과로 거르는 점검 이력(재실행·재검증은 원래 점검 아래) |
| `#/projects/<id>` | 프로젝트 | 등록 상태, 규칙 초안 승인, 브랜치 |
| `#/new` | 병합 전 점검 | 프로젝트, 브랜치 A·B(·고친 브랜치)를 검색해 고르고 시험할 상황을 고른다. 기본값이 채워져 있어 바로 시작할 수 있다. `?from=<id>&recheck=1`이면 수정본 재검증 |
| `#/analyses/<id>` | 변경 분석 | 두 브랜치가 바꾼 것, 부딪힐 곳, 제안한 시험 상황·원인 설명·수정안과 채택/거절 |
| `#/runs/<id>` | 점검 결과 | 결론과 다음 할 일, 병합 그림, 영향받은 대상, Claude가 한 일, 수정 후 결과, 실행 근거 |
| `#/runs/<id>/detail?v=MERGED&s=S23` | 자세한 기록 | 최초 위반, 실제 순서, 수정본 비교, 로그, 입력 받기 |
| `#/pair?l=<id>&r=<id>` | 두 입력 비교 | 같은 브랜치에 다른 입력을 준 결과를 같은 시간축에 |

AI 작업과 프로젝트 규칙은 서버 API v1.2가 필요하다. 예전 서버(404)에서는 해당 영역이 나타나지 않는다.

상태는 색과 글자를 함께 쓴다. 대기 중·실행 중(2초 폴링)·실행 실패(`failed`)·판정 보류(`INCONCLUSIVE`)·텍스트 충돌·빌드 실패·환경 오류·기록 없음을 서로 다르게 표시하고, 빈 위반 목록을 "문제 없음"으로 보이지 않게 한다.

## 구조

- `src/api/` — `MergeGuardApi` 하나에 두 구현. `http.ts`(server/API.md v1), `fixtures.ts`(run.json → RunDetail 변환). `?mode=fixtures` 또는 `VITE_API_MODE=fixtures`로 고른다.
- `src/model/` — 화면 계산. 기대 수신자(계약 표: BASE 공집합, A=D, B=K, MERGED·FIXED=D∪K), 발송 순서와 최초 위반, 세 질문 답, 열 상태, 빠른 입력 검사. 판정 자체는 하지 않는다(판정은 backend의 NoticeJudge 결과를 그대로 쓴다).
- `src/screens/` — 화면. `src/components/ui.tsx` — 배지·패널·빈/오류/로딩 상태.

## 예약 도메인

비교 표에 요청별 응답(기대·실제·HTTP), 최종 DB 시간축과 예약별 기대·실제, 겹침, 응답과 DB 일치 여부가 나온다. 상세 화면은 요청 순서와 응답 본문, 최종 DB, 수정본 비교를 보여 준다. 판정은 실행기 `checks`와 `findings`를 그대로 쓰고, 화면은 시간축 그림과 응답↔DB 일치만 계산한다(테스트로 실행기 값과 대조).

## 서버 API v1.1 추가 경로 (없어도 동작)

- `GET /api/runs/{id}/versions/{버전}/observation` — 상세 화면의 발송 순서. 없으면 "관측 기록을 불러오지 못했습니다".
- `GET /api/runs/{id}/versions/{버전}/log?name=build|app|container` — 실패 버전 원인. 없으면 "로그 없음".
- RunDetail의 `progress`(pending·running·observed·finished) — 실행 중 버전별 진행. 없으면 네 열 모두 "실행 중".

## 데모 사이트

`.github/workflows/pages.yml`이 저장된 기록 보기 모드(`VITE_API_MODE=fixtures`)로 정적 사이트를 빌드한다. 서버 없이 `runs/`의 실제 실행 기록을 읽기 전용으로 보여 준다. PR과 main에서는 빌드만 하고 결과물 `pages-demo`를 남긴다. 저장소 변수 `PAGES_DEPLOY`를 `true`로 두면 GitHub Pages에 올린다. 데모에는 `runs/`의 기록을 다 올리지 않고 `web/demo-runs.txt`에 골라 둔 것만 넣는다(`node scripts/sync-fixtures.mjs ../runs --only demo-runs.txt`). 결과의 종류마다 하나씩이고, 첫 화면의 "최근 점검"이 예약 위반으로 시작하게 골랐다.
