# MergeGuard

계명대학교 AI+X WINTER CHALLENGE 2027 · 장복이들

Git이 충돌 없이 합쳐 준 두 기능이 함께 있을 때만 생기는 오류를, 합치기 전에 실제로 실행해서 찾아내는 도구다.

예를 들어 공지 알림에 구독 조건을 하나씩 더한 두 브랜치는 각각 정상이고 병합도 깨끗하게 된다. 그런데 합친 뒤에는 두 조건에 모두 해당하는 학생이 같은 공지를 두 번 받는다. MergeGuard는 이런 경우를 병합 전에 재현하고, 어떤 규칙이 병합본에서 처음 깨졌는지 근거와 함께 보여 준다.

## 어떻게 동작하나

1. 두 브랜치를 고르면 BASE, A, B, MERGED 네 버전을 각각 빌드해 격리된 환경에서 실행한다.
2. 네 버전에 같은 입력을 넣고 결과를 관측한다.
3. 사람이 먼저 정해 둔 규칙으로 판정한다. A와 B에서는 지켜지다가 MERGED에서 처음 깨진 규칙이 기능 충돌이다.
4. 수정본을 넣으면 같은 입력으로 다시 실행해 고쳐졌는지 확인한다.

AI는 시험 입력과 규칙 초안을 제안하는 데까지만 쓴다. 판정은 규칙과 독립된 검증기가 하고, 제안을 채택할지는 사람이 정한다.

## 빠르게 써 보기

Java 21, Git 2.38 이상, Docker, Node 20 이상이 필요하다.

```bash
server/bin/mergeguard start
```

실행기, 서버, 화면을 빌드해 켠다. 브라우저에서 `http://127.0.0.1:8080`을 열고 첫 화면에 GitHub 저장소 주소를 넣으면 그 저장소를 받아 와 브랜치를 고를 수 있다.

내 Spring Boot 프로젝트에 연결하는 순서와 Claude Code 플러그인 설치는 [docs/QUICKSTART.md](docs/QUICKSTART.md)에 있다.

## 폴더 구성

| 폴더 | 내용 |
|---|---|
| [backend/](backend) | 판정 모듈. 공지 알림, 실습실 예약, 사용자 정의 규칙 |
| [runner/](runner/README.md) | 네 버전을 빌드하고 실행해 관측값을 모으는 실행기 |
| [server/](server/README.md) | 화면과 플러그인이 부르는 HTTP API와 `mergeguard` 명령. API는 [server/API.md](server/API.md) |
| [web/](web/README.md) | 실행 결과를 비교하는 React 화면 |
| [inputgen/](inputgen/README.md) | AI 제안 입력 가져오기, 무작위 입력 생성, 방식별 일괄 실행과 집계 |
| [plugin/](plugin/mergeguard/README.md) | Claude Code 플러그인 (`/mergeguard:setup`, `/mergeguard:rules`, `/mergeguard:check`) |
| [lab/](lab) | 실험용 Spring Boot 저장소 네 종을 만드는 스크립트 |
| [examples/](examples/README.md), [prompts/](prompts) | 입력 스키마와 예시 입력, 입력 생성 요청문 |
| [docs/](docs) | 계획, 판정 계약, 평가 방법, 제출 일정 |
| [records/](records), [runs/](runs) | AI 활용 기록, 결정 기록, 실행 기록과 화면 캡처 |

## 테스트

모듈마다 자기 폴더에서 돌린다.

```bash
(cd backend && ./gradlew test)
(cd runner && ./gradlew test)
(cd inputgen && ./gradlew test)
(cd server && ./gradlew test)
(cd web && npm install && npm test)
```

Docker로 네 버전을 끝까지 돌려 보는 검증 스크립트는 `runner/verify-m2.sh`, `runner/verify-booking.sh`, `server/verify-server.sh`다.

## 작업 규칙

`main`에는 직접 커밋하지 않는다. `feature/server-repo-import`처럼 기능별 브랜치를 만들고 `feat(server): ...` 형식으로 커밋한 뒤 PR로 합친다. 자세한 규칙은 [CONTRIBUTING.md](CONTRIBUTING.md)에 있다.

진행 상황은 [STATUS.md](STATUS.md), Claude Code와 작업할 때의 기준은 [CLAUDE.md](CLAUDE.md)와 [START.md](START.md)를 본다.

## 범위와 주의

- 합성 데이터와 모의 알림만 쓴다. 실제 메일, 문자, 푸시는 보내지 않는다.
- 대상은 Spring Boot 프로젝트(Gradle Wrapper 또는 Maven)다. 시험하는 저장소의 코드는 바꾸지 않는다.
- 평가 정답 자료와 비밀 값은 이 저장소에 두지 않는다.
- 수행계획서, 활용보고서, 발표자료 같은 제출 문서도 저장소에 올리지 않는다. 각자 PC의 `submission/` 폴더에만 둔다.
- 팀원 이름과 실행 기록의 개인 경로가 들어 있어 비공개 저장소로 둔다. 공개로 바꾸기 전에 공개 범위를 다시 확인한다.
