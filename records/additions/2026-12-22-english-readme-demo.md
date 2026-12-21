# 영어 README, 데모 GIF, 공개 데모에 보여 줄 기록 (2026-12-22, DOCS-EN-01)

## STATUS.md에 추가

### 2026-12-22 (영어 README와 데모, DOCS-EN-01) / Claude Code(Fable 5.2, 김수빈의 말 "너가 나 자는동안 ... 계속 개발 진행해", 조율 담당 전달) / 기준: PR 48의 `2471df3`

- 변경 파일 — `README.md`(영어로 새로 씀), `README.ko.md`(전의 한국어 README, 언어 링크 한 줄 추가), `packaging/build-dist.sh`(묶음에 두 README를 넣음), `docs/images/demo.gif`, `tools/demo/`(GIF를 찍는 스크립트와 설명), `web/scripts/sync-fixtures.mjs`(`--only`), `web/demo-runs.txt`, `.github/workflows/pages.yml`, `web/README.md`, `CONTRIBUTING.md`, `CLAUDE.md`.
- 실행 명령과 결과 — 맥에서 v0.10.0 릴리스 묶음을 `install.sh`를 파이프로 받아 임시 폴더에 설치(README에 적은 한 줄 설치와 같은 방식, 비공개라 `gh` 로그인으로 받음), 포트 8090과 새 작업 폴더로 켜고 실습실 예약 예제를 화면에서 눌러 점검했다. 실행 R20261221-161148-b202, `VIOLATION` 3건, 66초. 그 화면을 찍은 것이 `demo.gif`(24초, 2.4MB)다. 저장된 기록 보기 모드를 `--only demo-runs.txt`로 빌드해 `/MergeGuard/` 아래 주소로 열어 보았다(실행 기록 9건, 요청 실패와 콘솔 오류 없음, 결과물 940KB, 개인 경로는 자리 표시 `/Users/USER`만).
- 처음 실패한 것 — 첫 녹화의 점검(R20261221-160923-6563)은 합친 버전의 Gradle 데몬이 죽어 `INCONCLUSIVE`였다. 그때 맥에서 다른 빌드들이 함께 돌고 있었다. 다시 돌린 것이 위의 실행이다.
- 남은 문제와 미실행 검증 — web 테스트(`npm test`)와 묶음 만들기(`build-dist.sh`)는 돌리지 않았다. 디스크가 2GB까지 줄어 빌드와 테스트를 멈추라는 전달을 받았다. GitHub Actions도 결제 사유로 돌지 않는다. `sync-fixtures.mjs`의 `--only`는 직접 돌려 9건이 나오는 것만 봤다. 영어 README의 macOS, Linux 한 줄 설치와 Windows 두 줄은 저장소가 공개된 뒤에야 로그인 없이 된다. Windows 쪽은 돌려 보지 않았다. 화면과 명령 출력이 한국어라 영어 README의 GIF와 화면 캡처도 한국어다.
- 본 것 — 첫 화면의 "최근 점검" 카드는 가장 최근 실행이 고친 브랜치 재확인이면 1200px 폭에서 라벨이 한 글자씩 세로로 접힌다. 고치지 않고 알렸다. 그래서 데모 목록에서 예약의 재확인 기록을 뺐다.
- GIF 다시 찍기 — 첫 GIF는 같은 작업 폴더에서 두 번째로 돈 점검이라 첫 장에 앞선 녹화의 "판단 보류"가 보였고, 누른 자리 표시가 남은 채 화면 맨 아래에서 끝났다(조율 담당의 검토에서 나옴). 새 작업 폴더로 v0.10.0을 다시 설치해 찍었다. 첫 장은 "아직 점검한 적이 없습니다", 끝은 판정 화면 맨 위다. 실행 R20261221-162721-92fc, `VIOLATION` 3건.
- 사람이 확인할 판단 — 영어 README의 문장과 순서, 첫 줄 문구("See what the merge does before you merge."), 대회와 팀 이름을 영어 README 아래쪽에 둔 것, 데모에 보여 줄 기록 9건.
- 다음 세션의 첫 작업 하나 — 디스크가 정리되면 web 테스트와 묶음 만들기를 돌리고, README의 AI 연결 설명을 PR 46에 맞춘다.

## AI_LOG.md에 추가

## 2026-12-22 DOCS-EN-01 영어 README, 데모 GIF, 공개 데모 기록 고르기 김수빈(요청)

- 해결하려던 문제와 기존 동작 — README가 한국어뿐이었고 맨 위에 움직이는 데모가 없었다. Pages 데모는 `runs/`의 기록 58건을 다 올려 첫 화면이 개발 중 남긴 "판단 보류"로 시작했다.
- 도구 및 확인 가능한 모델·버전 — Claude Code(Fable 5.2), 김수빈 맥, Google Chrome(headless)과 playwright-core, gifenc.
- 주요 프롬프트 원문 또는 보관 위치와 제공 자료 요약 — 김수빈: "너가 나 자는동안 계속 다 확인하면서 생각해보고 계속 개발 진행해". 조율 담당 전달: 영어 README(README.md 영어 기본, README.ko.md 한국어, 서로 링크), 데모 GIF(개인 경로와 계정명 노출 금지), GitHub Pages용 정적 데모 페이지 초안.
- AI가 제안한 기능·코드와 실제로 반영한 변경 내역 — 영어 README 전체 문장, 녹화 스크립트, `--only` 옵션과 고른 기록 목록. 모두 AI가 쓰고 그대로 반영했다. 영어 README는 한국어 README를 옮긴 것이 아니라 줄여서 다시 쓴 것이다.
- 채택·수정·기각·검토 대기 — 검토 대기(김수빈).
- 사람이 실제로 확인한 요구사항 및 수정 내용 — 없음. 김수빈은 자는 중이었다.
- 발생한 오류의 증상, 원인 확인 방법, 수정한 내용과 해결 여부 — 첫 녹화가 "판단 보류"로 찍혔다. 실행 기록의 `MERGED/build.log`에서 Gradle 데몬이 죽은 것을 확인했고 다시 돌려 `VIOLATION`을 얻었다. Windows 설치를 `irm ... | iex` 한 줄로 적었다가, `install.ps1`이 `exit`를 쓰고 확인한 적도 없어 파일로 받아 실행하는 두 줄로 고쳤다.
- 변경 전후에 실행한 테스트 명령과 실제 결과, 확인하지 못한 내용 — STATUS.md DOCS-EN-01에 적었다.
- 평가 스냅샷에 미치는 영향 — 없음.
- 증거 파일 또는 커밋 ID, 실행 ID — `docs/images/demo.gif`, 실행 R20261221-161148-b202(임시 작업 폴더의 것이라 저장소에는 없다).
- 검토 담당자 및 검토 일자 — 김수빈(검토 대기)
