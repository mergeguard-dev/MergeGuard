# MergeGuard 작업 규칙

이 규칙은 사람과 AI 모두에게 똑같이 적용한다.

## 브랜치

- 저장소는 GitHub 조직 `mergeguard-dev` 의 `MergeGuard` 다(2026-12-21에 개인 계정에서 옮겼다).
- `main` 에는 PR 로만 합친다. 2026-12-22에 저장소를 공개하면서 브랜치 보호를 걸었다. `ci`의 여섯 작업(공개 점검, backend·runner·inputgen·server 테스트, web 테스트와 빌드)이 통과해야 하고, 강제 푸시와 삭제는 막혀 있다. `main 직접 푸시 감시`는 그대로 둔다.
- 저장소를 공개하면서 이력을 다시 만들었다(맥 계정 경로와 개인 메일을 지웠다). 그 전에 받은 복제본은 지우고 새로 받는다. 예전 복제본에서 푸시하면 지운 이력이 다시 올라간다. 커밋 메일은 GitHub의 noreply 주소로 둔다(`git config --local user.email <숫자+아이디@users.noreply.github.com>`).
- 모든 작업은 `main` 에서 새 브랜치를 만들어 시작한다.
- 이름은 `<종류>/<영역>-<주제>` 로 쓴다. 영문 소문자와 하이픈만 쓴다.

| 종류 | 쓰는 때 | 예 |
| --- | --- | --- |
| `feature/` | 기능 추가 | `feature/server-run-history` |
| `fix/` | 버그 수정 | `fix/runner-timeout` |
| `docs/` | 문서, 제출물, 기록 | `docs/records-eval-run` |
| `chore/` | 설정, 빌드, 정리 | `chore/repo-setup` |
| `refactor/` | 동작이 같은 구조 변경 | `refactor/backend-verdict-model` |
| `test/` | 테스트만 추가하거나 고침 | `test/inputgen-schema` |

영역은 폴더와 맞춘다: `backend`, `runner`, `lab`, `server`, `web`, `inputgen`, `plugin`, `docs`, `submission`, `records`, `repo`.

## 커밋

Conventional Commits 형식을 쓴다. 설명은 한국어나 영어 어느 쪽이든 좋다.

```
<종류>(<영역>): <무엇을 했는지 한 줄>

왜 바꿨는지, 무엇을 확인했는지 (필요할 때)
```

- 종류: `feat`, `fix`, `docs`, `chore`, `refactor`, `test`, `build`
- 한 커밋에는 한 가지 일만 담는다. 서로 다른 영역의 변경은 커밋을 나눈다.
- 제목은 72자 안쪽으로 쓴다.
- 커밋 날짜는 실제 커밋한 시각 그대로 둔다. 과거 날짜로 고치지 않는다.

예: `feat(runner): 두 변경을 차례로 적용해 재현하는 실행기 추가`

## 병합

1. 브랜치를 푸시한다.
2. `main` 으로 가는 PR 을 연다.
3. 해당 영역의 검증 스크립트나 테스트가 통과한 것을 PR 에 적는다.
4. 바꾼 내용 때문에 `README.md`에서 달라져야 할 부분(기능 설명, 필요한 것, 설치와 사용 순서, 범위와 주의)이 있으면 같은 PR 에서 함께 고친다. 고칠 것이 없으면 그대로 둔다. README는 영어 `README.md`와 한국어 `README.ko.md` 둘이다. 한쪽을 고치면 다른 쪽도 같은 내용으로 고친다.
   영어판이 따로 있는 문서도 같다. `packaging/INSTALL.md`, `docs/QUICKSTART.md`, `docs/GITHUB-ACTION.md`, `docs/PRIVACY.md`를 고치면 옆의 `.en.md`를, `docs/AI-SETUP.ko.md`를 고치면 `docs/AI-SETUP.md`를 같은 PR에서 함께 고친다.
5. 병합 커밋을 남기는 방식(merge commit)으로 합친다. 기능 단위가 이력에 보이게 하기 위해서다.

## 올리지 않는 것

- 비밀 값 (`.env`, 토큰, 키)
- 제출 문서 (`submission/` 전체: 수행계획서, 활용보고서, 발표자료, 시연 대본, 점검표와 그 생성 스크립트, 결과물)
- 평가 정답지와 비공개 평가 자료 (`private-evaluation/`, `MergeGuard-eval-private`)
- 빌드 결과물 (`build/`, `dist/`, `*.jar`), `node_modules/`, `.gradle/` 같은 캐시
- 실행 중 생기는 데이터 (`server/data/`, `workspaces/`, `runtime-data/`)

## 공개 점검

올리기 전에 `tools/check_public.sh`를 돌린다. 추적 중인 파일에 개인 PC 경로(`/Users/<계정>`), 메일 주소, 비밀 값 모양의 글자, 올리면 안 되는 파일이 있으면 실패한다. PR마다 자동으로도 돈다(`.github/workflows/ci.yml`).

실행 기록과 로그에 계정 이름이 찍히면 `/Users/USER`처럼 자리 표시 이름으로 바꿔서 올린다. 그 밖의 내용은 고치지 않는다.
