# AUDIT-22 하위 폴더 프로젝트 점검 (사용성 점검 2-2)

## AI_LOG.md에 추가

### 2026-12-22 AUDIT-22 저장소 하위 폴더에 든 프로젝트를 projectDir로 점검 김수빈(요청)

- 해결하려던 문제와 기존 동작 — 빌드 파일을 저장소 맨 위에서만 찾았다. 프로젝트가 `complete/`나 `services/order/` 같은 하위 폴더에 있으면 "빌드 도구를 찾지 못함"으로 끝났고, 불러오기 화면은 "하위 폴더에 든 프로젝트는 아직 점검하지 못합니다"라고만 했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(claude-fable-5-2), 클라우드 리눅스 컨테이너(JDK 21).
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 —
  1. 연결 파일에 선택 항목 `projectDir`(저장소 안의 상대 경로, `..`와 절대 경로와 역슬래시는 거절)을 더했다(`backend` `custom/Adapter`).
  2. 실행기는 그 폴더에서 빌드 명령을 고르고 빌드하며, 실행 jar와 팀 테스트 결과도 그 폴더에서 찾는다(`Domain.projectRoot`, `CustomDomain`, `FourVersionRunner`, `Smoke`). 적지 않으면 지금까지와 똑같이 저장소 맨 위다. `features`의 `whenFile`은 서버의 Git 확인과 맞추려고 저장소 맨 위 기준 그대로 뒀다.
  3. 빌드 도구를 못 찾았을 때의 문구가 `projectDir`을 알려 준다. 서버의 준비 확인(`doctor`, 화면의 점검 준비)은 `projectDir`이 있으면 그 폴더를 보고, 없는데 하위 폴더에 `gradlew`나 `pom.xml`이 있으면 폴더 이름과 적을 내용을 알려 준다. 저장소 불러오기의 "점검하지 못하는 이유"도 같다(`CustomProjects`, `RepoImporter.projectFolders`).
- 제안과 실제 변경의 차이 — 하위 폴더를 자동으로 골라 주지는 않는다. 폴더가 여럿일 수 있어(예: `initial`, `complete`) 후보만 보여 주고 사람이 적는다. AI 자동 설정(`SetupSource`)과 화면의 연결 파일 양식에는 이 항목을 아직 넣지 않았다(JSON으로 적는다).
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈)
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 아직 없음
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — 새 테스트 4건(`AdapterTest`, `CustomDomainTest`, `ImportTest`의 단언 추가, `RealUseCliTest`). 실제 확인: `lab/stockroom-src`를 `services/stock/` 아래에 넣은 저장소를 만들어 `mergeguard-run try`와 `run`을 process 격리로 돌렸다. `projectDir` 없이는 안내 문구와 함께 실패, 적으면 연결 시험 통과. 네 버전 점검 결과는 맨 위에 둔 원래 stockroom과 같았다(BASE 2/2, A 4/4, B 3/3, MERGED 3/5, MERGE_ONLY `STOCK_NOT_ABOVE_INITIAL` 1건, 판정 VIOLATION). Docker 격리와 Maven 하위 폴더, Windows는 돌려 보지 않았다.
- 평가 스냅샷에 미치는 영향 — 판정 코드(`verdict`, `RuleChecker`) 변경 없음. 실행기의 공통 실행 경로(`FourVersionRunner`)가 바뀌었지만 `projectDir`이 없으면 빌드 폴더가 이전과 같은 경로다. 공지·예약 예제는 `projectRoot`가 저장소 맨 위를 돌려준다. 12/18 평가 20건은 이 변경 뒤에 다시 돌리지 않았다.
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)

## STATUS.md에 추가

### 2026-12-22 (사용성 점검 2-2: 하위 폴더 프로젝트) / Claude Code

- 변경 파일 — `backend/.../custom/Adapter.java`, `runner/.../Domain.java`, `CustomDomain.java`, `FourVersionRunner.java`, `Smoke.java`, `server/.../CustomProjects.java`, `RepoImporter.java`, 테스트 4개, `docs/QUICKSTART.md`, `docs/QUICKSTART.en.md`, `README.md`, `README.ko.md`.
- 한 것 — 연결 파일 `projectDir`로 하위 폴더 프로젝트를 빌드하고 점검한다. 못 찾았을 때 폴더 후보를 알려 준다.
- 남은 것 — AI 자동 설정과 연결 파일 양식에서 `projectDir` 다루기, Docker 격리와 Maven 하위 폴더 실제 확인, 통합 뒤 Docker 회귀(공지 8, 예약 7).
