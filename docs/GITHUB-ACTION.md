# GitHub Actions에서 MergeGuard 돌리기

[English](GITHUB-ACTION.en.md) | 한국어

PR이 올라오면 그 브랜치와 합칠 대상 브랜치를 MergeGuard로 점검하는 방법이다. 합친 결과에서만 규칙이 깨지면 그 단계가 실패하고, PR에 요약 댓글이 남는다.

## 저장소에 둘 파일

| 파일 | 내용 |
|---|---|
| `mergeguard/adapter.json` | 연결 파일. 네 버전에 보낼 요청과 결과를 읽을 주소. 형식은 [QUICKSTART.md](QUICKSTART.md) 3번 |
| `mergeguard/rules.json` | 지켜야 할 규칙. `{"requirement": 문장, "rule": {...}}` 하나 또는 그 배열. 형식은 [QUICKSTART.md](QUICKSTART.md) 4번 |

### 화면에서 만든 것을 그대로 내보내기

연결 파일과 규칙을 MergeGuard 화면이나 터미널에서 이미 만들고 승인했다면 손으로 옮겨 적지 않아도 된다.

```sh
mergeguard export my-shop --workflow      # 등록한 저장소 폴더에 쓴다
mergeguard export my-shop ~/work/my-shop  # 다른 폴더에 쓴다 (화면에서 GitHub 주소로 불러온 프로젝트는 직접 복제한 폴더를 꼭 적는다)
```

- `mergeguard/adapter.json`과 `mergeguard/rules.json`을 쓴다. 규칙은 **승인한 것만** 들어가고, 승인을 기다리는 초안은 빠진다.
- 프로젝트에 저장해 둔 상황(늘 돌릴 입력)이 있으면 `mergeguard/inputs/<이름>.json`으로 함께 쓴다. Action은 이 폴더의 입력을 모두 돌린다.
- `--workflow`를 주면 `.github/workflows/mergeguard.yml` 예시도 만든다. 이미 있으면 건드리지 않는다.
- 저장소에 같은 이름의 파일이 있고 내용이 다르면 아무것도 쓰지 않는다. 덮어쓰려면 `--force`를 준다.
- 연결 파일이 뼈대이거나 아직 승인하지 않은 AI 초안이면, 또는 승인한 규칙이 없으면 내보내지 않고 이유를 말한다.
- 화면에서는 프로젝트 페이지의 규칙 목록 아래 **CI용 파일 받기**에서 같은 파일을 내려받거나 복사할 수 있다.

쓴 파일을 커밋해 PR로 올린다. 명령은 파일만 쓰고 커밋이나 푸시는 하지 않는다.

### 규칙 파일이 곧 승인이다

PC에서는 사람이 화면이나 터미널에서 규칙을 승인해야 판정에 쓴다. CI에는 승인할 사람이 없으므로, **저장소에 리뷰를 거쳐 올라온 규칙 파일을 승인된 규칙으로 본다.** 그래서 `mergeguard/rules.json`을 바꾸는 PR은 사람이 읽고 합쳐야 한다. 실행 기록에는 어느 커밋의 규칙 파일을 썼는지 남는다.

PR에서는 **합칠 대상 브랜치에 있는 규칙 파일**로 점검한다. PR이 규칙 파일을 느슨하게 바꿔도 그 PR의 점검에는 쓰이지 않고, 요약에 "이 PR이 규칙 파일을 바꿨습니다"라고 나온다. 대상 브랜치에 규칙 파일이 아직 없으면(규칙을 처음 넣는 PR) 그 PR의 파일로 점검하고 경고를 남긴다. 체크아웃된 파일을 그대로 쓰려면 `rules-from: checkout`을 준다.

## 워크플로 예시

```yaml
name: mergeguard
on:
  pull_request:

permissions:
  contents: read
  pull-requests: write      # 결과 요약을 PR 댓글로 남긴다. 댓글이 필요 없으면 빼고 comment: "false"

jobs:
  check:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v5
        with:
          fetch-depth: 0          # 갈라지기 전 커밋을 찾으려면 전체 이력이 필요하다
      - uses: mergeguard-dev/MergeGuard@v0.15.0
        with:
          language: ko            # 요약의 언어. 빼면 영어(en)
```

PR에서 돌면 브랜치를 적지 않아도 된다. 그 PR의 브랜치와 대상 브랜치를 점검한다. 포크에서 온 PR은 `refs/pull/<번호>/head`를 `pr-<번호>`라는 이름으로 받아 점검한다.

PR이 아닌 곳(수동 실행, 일정)에서 쓰거나 다른 두 브랜치를 보려면 직접 적는다.

```yaml
      - uses: mergeguard-dev/MergeGuard@v0.15.0
        with:
          branch-a: feature/coupon
          branch-b: feature/point
```

## 병합 큐와 다른 열린 PR

PR 하나를 대상 브랜치와만 점검하면, 두 PR이 각자는 통과하고 함께 합쳐질 때만 깨지는 경우를 놓친다. 먼저 합쳐진 PR 때문에 깨지는 것은 다른 PR에 새 커밋이 올라와 다시 돌 때에야 보인다. 이를 줄이는 방법이 둘 있다. 둘 다 0.15.0 다음 판부터 된다.

**병합 큐(`merge_group`).** 저장소에서 병합 큐를 쓰면 트리거에 `merge_group`을 더한다. 큐에서는 그 PR의 커밋과 "앞에 줄 선 PR까지 합친 대상 브랜치"(`pr-<번호>`와 `queue-ahead-<번호>`)를 점검한다. 위반이면 큐에서 빠지고 합쳐지지 않는다. 규칙은 대상 브랜치의 파일을 쓰고, 결과는 그 실행의 Summary에만 남는다(큐에는 댓글을 달 PR이 없다). 큐를 쓰지 않는 저장소에서는 이 트리거가 아무 일도 하지 않는다. `mergeguard export --workflow`가 만드는 워크플로에는 들어 있다. 큐가 merge 커밋으로 합치면 그 커밋의 두 번째 부모를, squash나 rebase로 합치면 `refs/pull/<번호>/head`를 PR의 커밋으로 쓴다.

```yaml
on:
  pull_request:
  merge_group:
```

병합 큐에서 이 점검을 필수로 두려면 `merge_group`이 꼭 있어야 한다. 없으면 큐가 결과를 기다리다 멈춘다.

**다른 열린 PR과도 점검(선택).** 같은 대상 브랜치에 열린 다른 PR마다 이 PR과 합쳐 본다. 기본으로는 돌지 않고, 아래 job을 더해야 돈다. `open-prs` 액션이 목록을 만들고(최근에 고친 것부터 `limit`개, 기본 5, 최대 20), 그 목록을 matrix로 받아 PR마다 점검한다.

```yaml
jobs:
  open-prs:
    if: github.event_name == 'pull_request'
    runs-on: ubuntu-latest
    permissions:
      pull-requests: read     # 열린 PR 목록을 읽는다
    outputs:
      branches: ${{ steps.list.outputs.branches }}
    steps:
      - id: list
        uses: mergeguard-dev/MergeGuard/open-prs@v0
  with-open-prs:
    needs: open-prs
    if: needs.open-prs.outputs.branches != '[]'
    runs-on: ubuntu-latest
    permissions:
      contents: read
    strategy:
      fail-fast: false
      matrix:
        other: ${{ fromJSON(needs.open-prs.outputs.branches) }}
    steps:
      - uses: actions/checkout@v5
        with:
          fetch-depth: 0
      - uses: mergeguard-dev/MergeGuard@v0
        with:
          branch-b: ${{ matrix.other }}   # branch-a는 이 PR의 브랜치
          label: "${{ matrix.other }}와 함께"
          comment: "false"                # PR마다 댓글이 늘지 않게. 결과는 각 job의 Summary와 검사 표시
          language: ko
```

- 같은 저장소의 브랜치에서 온 PR만 넣는다. 포크에서 온 PR은 빼고 몇 개를 뺐는지 알린다. 같은 저장소의 PR에서 도는 job은 쓰기 토큰과 비밀 값을 가질 수 있으므로, 거기서 포크의 코드를 빌드하고 실행하지 않는다. 포크에서 온 이 PR 자신은 읽기 권한만으로 돈다.
- 초안 PR은 기본으로 뺀다(`include-drafts: true`로 넣는다).
- 규칙은 `branch-b`(다른 PR)가 아니라 이 PR의 대상 브랜치의 파일을 쓴다. 다른 PR이 규칙을 느슨하게 바꿔도 이 점검에 쓰이지 않는다.
- 두 PR을 합친 결과를 보는 것이므로, 이 점검의 실패는 "둘 중 나중에 합칠 쪽이 먼저 합친 쪽을 받은 뒤 다시 확인해야 한다"는 뜻이다.
- 기본 점검(`check` job)의 권한과 동작은 바뀌지 않는다. 더하는 job은 `pull-requests: read`와 `contents: read`만 쓴다.

## 어느 판으로 부를까

`uses: mergeguard-dev/MergeGuard@` 뒤에 적는 것으로 Action의 단계와 설치할 MergeGuard의 판이 함께 정해진다.

| 적는 것 | 뜻 | 쓰는 때 |
|---|---|---|
| `@v0.15.0` | 그 릴리스 그대로. 다음 릴리스가 나와도 바뀌지 않는다 | 기본으로 권한다. 올릴 때는 번호만 바꾼다 |
| `@v0` | 0.x의 가장 최근 릴리스로 옮겨 가는 태그 | 새 릴리스를 자동으로 따라가고 싶을 때. 1.0 전이라 릴리스 사이에 동작이 달라질 수 있다 |
| `@<커밋 ID 40자>` | 그 커밋 그대로. 태그가 옮겨져도 바뀌지 않는다 | 조직 규칙이 Action을 커밋으로 고정하게 할 때 |
| `@main` | Action의 단계는 main의 것, 설치하는 MergeGuard는 마지막 릴리스 | 권하지 않는다. 고치는 중인 단계가 그대로 쓰인다 |

`@v0` 태그는 릴리스 워크플로가 판 태그를 올릴 때 함께 옮긴다. 이 단계는 0.11.1에서 처음 돌았으므로 `@v0`는 0.11.1부터 있다.

릴리스 목록은 <https://github.com/mergeguard-dev/MergeGuard/releases> 에 있다.

## PR에 남는 요약

같은 내용이 그 실행의 요약(Summary)에도 붙는다. 같은 PR에 다시 돌면 댓글을 새로 달지 않고 전에 단 것을 고친다.

- 제목: 통과, 규칙 위반은 없지만 확인 필요, 규칙 위반 건수, Git 충돌, 점검을 끝내지 못함 중 하나. "확인 필요"는 프로젝트의 테스트가 합친 결과에서만 실패했거나, 브랜치에서 되던 요청이 합친 결과에서는 성공하지 못했을 때다. 앱의 결과 화면과 같은 기준이고, `verdict`는 `PASS` 그대로라 단계는 실패하지 않는다
- 합친 결과에서만 성공하지 못한 요청과 버전마다 받은 응답. 그 거절이 `accept`에 없고 `succeeds` 규칙이나 확인한 기록도 없으며 다른 위반도 없으면 `verdict`는 `ERROR`이고, 요약 제목이 "판정을 미뤘습니다"로 나온다. 정상적인 거절이면 점검 출력에 나온 JSON에 이유를 적어 **대상 브랜치의** `mergeguard/rules.json`에 넣는다. PR 스스로 넣은 것은 다른 규칙처럼 그 PR의 점검에 쓰이지 않는다. 똑같은 상황에만 쓰이고, 그 뒤 코드가 바뀐 브랜치가 있으면 요약에 적는다. 확인한 기록을 넣는 것처럼 `mergeguard/` 폴더의 JSON만 바뀐 것은 세지 않는다. 확인할 때의 커밋을 찾을 수 없으면 바뀐 것으로 적는다([QUICKSTART.md](QUICKSTART.md) 4번)
- 네 버전(갈라지기 전, A, B, 합친 결과)의 커밋, 실행 상태, 프로젝트의 테스트 결과
- 위반한 규칙마다 대상, 기대한 값, 실제 값, 합친 결과에서만 생겼는지
- 접어 둔 점검 출력

포크에서 온 PR에는 GitHub이 워크플로의 댓글을 허락하지 않는다. 그때는 댓글을 시도하지 않고 "결과는 이 실행의 Summary에 있다"는 알림만 남긴다. 점검 결과는 그대로다.

## GitHub Marketplace

이 저장소는 Marketplace 목록의 조건을 갖췄다: 공개 저장소, 맨 위의 `action.yml` 하나, 이름(`MergeGuard check`), 125자 안의 설명, 아이콘과 색(`branding`). 목록에 올리는 것은 사람이 한다. 저장소 주인이 Marketplace 개발자 약관에 동의하고 2단계 인증을 켠 뒤, 릴리스를 만들 때 "Publish this Action to the GitHub Marketplace"를 고른다. 아직 올리지 않았다.

## 입력

| 이름 | 기본값 | 뜻 |
|---|---|---|
| `branch-a`, `branch-b` | PR에서는 그 PR의 브랜치와 대상 브랜치 | 점검할 두 브랜치. PR이 아니면 꼭 적는다 |
| `project-dir` | `.` | 점검할 저장소 폴더 |
| `project-id` | `project` | 프로젝트 ID |
| `adapter` | 저장소의 `mergeguard/adapter.json` | 연결 파일 경로 |
| `rules` | 저장소의 `mergeguard/rules.json` | 규칙 파일 경로. `mergeguard export`로 만들 수 있다 |
| `rules-from` | `base` | `base`면 PR에서 대상 브랜치의 규칙 파일을 쓴다. `checkout`이면 체크아웃된 파일을 쓴다 |
| `input` | 연결 파일의 `exampleInput` | 입력 파일 경로 |
| `inputs-dir` | `mergeguard/inputs`에 입력이 있으면 그 폴더 | 입력 폴더. 그 안의 `.json`을 한 번에 모두 돌리고 하나라도 위반이면 실패한다. `input`과 함께 쓰지 않는다 |
| `fixed` | 없음 | 고친 브랜치. 주면 위반이 사라졌는지도 본다 |
| `fail-on-violation` | `true` | 위반이나 Git 충돌이면 단계를 실패로 끝낸다 |
| `fail-on-inconclusive` | 비움 | 점검을 끝내지 못했을 때(판정 보류, 오류). 비워 두면 실패로 끝낸다(망가진 점검이 통과처럼 보이지 않게). 다만 "이 PR에는 해당 없음"(`not-applicable`)이면 경고만 남긴다. `true`면 그때도 실패한다(연결 파일의 `whenFile`, `whenText` 오타도 단계를 모든 버전에서 건너뛰게 만들므로, 늘 초록으로 보이는 것을 막고 싶을 때). `false`면 언제나 경고만 |
| `comment` | `true` | PR이면 요약을 댓글로 남긴다 |
| `language` | `en` | 요약의 제목과 표 머리글 언어. `en` 또는 `ko`. 규칙 이름과 점검 출력은 바뀌지 않는다. 단계 이름과 오류 안내(annotation)는 영어다 |
| `label` | 없음 | 요약 제목에 붙일 이름. 한 PR에서 점검을 여러 개 돌릴 때 구분한다(이때 `project-id`도 서로 다르게 준다) |
| `version` | 이 Action과 같은 판 | 쓸 MergeGuard 판(예 `0.13.1`). `source`면 소스에서 빌드한다 |
| `token` | `github.token` | 릴리스 묶음을 받고 댓글을 남길 때 쓰는 토큰 |
| `port` | `8080` | MergeGuard 서버 포트 |

## 출력

| 이름 | 값 |
|---|---|
| `verdict` | `PASS`, `VIOLATION`, `TEXT_CONFLICT`, `ERROR` |
| `not-applicable` | 판정 보류의 이유가 "입력의 단계가 네 버전 모두에서 건너뛰어짐"뿐이면 `true`. 그 기능이 비교한 두 브랜치 어디에도 없어 이 입력이 이 PR에 맞지 않는다는 뜻이다. 이때는 건너뛴 단계 이름과 함께 "이 PR에는 해당 없음, 확인 필요" 경고를 남기고, 연결 파일의 `whenFile`, `whenText`에 오타가 없는지 보라고 알린다. `fail-on-inconclusive: true`가 아니면 실패하지 않는다. 그래서 PR의 검사 표시는 초록이지만, 요약 댓글의 제목은 "점검하지 못했습니다. 검사 표시가 초록이어도 통과가 아닙니다"라고 말한다. 모든 PR이 실제로 점검되어야 하는 저장소라면 `fail-on-inconclusive: true`를 준다. 판정(`verdict`)은 `ERROR` 그대로다 |
| `exit-code` | `mergeguard check`의 종료 코드. 0 통과, 1 위반, 2 Git 충돌, 3 시작 못 함 |
| `run-id` | 점검의 실행 ID |
| `summary-file` | 요약(Markdown) 파일의 경로 |
| `installed-from` | `release`(릴리스 묶음) 또는 `source`(소스에서 빌드) |

## MergeGuard를 어디서 받나

Action은 자기 저장소의 `VERSION` 파일에 적힌 판의 릴리스 묶음을 GitHub Releases에서 받아 설치한다. sha256을 대조한다.

- `@main`으로 불러도 마찬가지다. 지금 main의 `VERSION`은 0.15.0이고 그 릴리스가 있으므로 **v0.15.0 묶음**을 받는다. 그래서 `@main`이어도 점검에 쓰이는 MergeGuard(서버, 실행기, 판정)는 마지막 릴리스의 것이고, main에 그 뒤로 들어간 변경은 들어 있지 않다. Action의 단계(`action.yml`, `packaging/action/`)만 main의 것이다.
- main의 최신 소스로 돌리려면 `version: source`를 준다. Action 저장소의 소스를 빌드하므로 몇 분이 더 걸린다.
- `version: 0.13.1`처럼 판을 적으면 그 판만 쓰고, 받지 못하면 실패한다. 0.13.0 이하 판은 릴리스 묶음을 내렸으므로(2026-12-24) 적으면 실패한다.
- `@v0.13.0` 이하의 태그로 고정해 부르면(`version`은 적지 않고) 묶음이 없으므로 그 태그의 소스에서 빌드한다. 몇 분이 더 걸린다. `@v0.15.0`이나 `@v0`로 올리기를 권한다.
- 판을 적지 않았는데 묶음을 받지 못하면 소스에서 빌드한다. `VERSION`만 먼저 올리고 릴리스는 아직 없는 동안, 또는 MergeGuard 저장소가 비공개인 동안 다른 저장소에서 쓸 때(그 저장소의 토큰으로는 릴리스를 읽을 수 없다) 그렇게 된다.

어느 쪽으로 설치했는지는 출력 `installed-from`으로 알 수 있다.

## 쓰면 안 되는 트리거

`pull_request_target`에서는 쓰지 않는다. Action이 그 트리거를 만나면 바로 실패한다. 이 Action은 PR의 코드를 빌드하고 실행하는데, `pull_request_target`은 쓰기 토큰과 비밀 값이 있는 채로 돌기 때문에 포크에서 온 코드가 그 권한을 쓸 수 있다. `on: pull_request`로 돌린다. 그러면 포크에서 온 PR은 읽기 권한만 받아 점검은 되고 댓글만 남지 않는다.

## 확인한 것

이 저장소의 자체 시험(`.github/workflows/action-selftest.yml`)이 Action이나 판정, 실행, 서버 코드를 고치는 PR마다 예제 저장소 stockroom으로 아래를 돌린다.

| 시험 | 보는 것 |
|---|---|
| 요약 만들기 | 저장해 둔 실행 기록으로 위반, Git 충돌, 통과, 기록 없음의 요약이 맞게 나오는지 (`packaging/action/summary-test.sh`) |
| 병합 큐와 대상 브랜치 | 만든 `merge_group` 이벤트와 저장소로, merge와 squash 큐에서 PR의 커밋과 앞에 줄 선 것을 맞게 고르는지, `branch-b`에 다른 PR을 줘도 규칙은 대상 브랜치에서 읽는지 (`packaging/action/merge-queue-test.sh`) |
| 열린 PR 목록 | 같은 저장소의 브랜치만, 이 PR과 초안과 포크를 빼고, 최근 것부터 고르는지, 권한이 없으면 알리는지 (`packaging/action/open-prs-test.sh`) |
| 예제 저장소 점검 (source) | 지금 소스에서 빌드해 설치하고 두 브랜치를 점검하면 `VIOLATION`이 나오는지 |
| 예제 저장소 점검 (release) | 가장 최근 릴리스의 묶음을 받아 설치해도 같은 결과인지 |
| 합친 결과에서만 거절되는 요청 | 규칙 위반 없이 합친 결과에서만 거절되는 요청이 있으면 요약이 "확인 필요"라고 하는지, 이유를 적어 대상 브랜치의 규칙 파일에 넣고 다시 돌리면 확인해 둔 요청으로 나오는지. 둘 다 `PASS`다 |
| PR에서 쓰는 경로 | 브랜치를 적지 않아도 PR의 브랜치와 대상 브랜치를 고르는지, PR이 느슨하게 바꾼 규칙 대신 대상 브랜치의 규칙으로 점검하는지, 요약 댓글이 하나만 남는지 |

"PR에서 쓰는 경로"는 예제 저장소의 원격에 그 PR과 같은 이름의 브랜치를 만들어 놓고 돌린다. 그래서 이 시험이 도는 PR에는 "Action 자체 시험"이라고 적힌 요약 댓글이 하나 달린다. 그 댓글은 예제 저장소의 결과이고 그 PR의 점검 결과가 아니다.

다른 저장소에서 불러 쓰는 것과 포크에서 온 PR은 공개 시험 저장소 [mergeguard-action-sample](https://github.com/mergeguard-dev/mergeguard-action-sample)에서 확인했다(2026-12-22). 같은 저장소의 PR은 결과 댓글이 남고, 포크에서 온 PR은 위반을 잡고 결과가 Summary에만 남는다.

## 알아 둘 점

- 네 버전을 각각 빌드하고 실행하므로 대상 저장소의 빌드 시간의 네 배쯤이 든다.
- Action이 쓰는 `actions/setup-java`와 `actions/setup-node`는 커밋 ID로 고정해 두었다.
- 입력 폴더(`inputs-dir`, 또는 저장소의 `mergeguard/inputs/`)가 있으면 그 안의 입력을 모두 돌리고, 하나라도 위반이면 실패로 끝낸다. 요약의 표는 위반이 나온 첫 입력의 것이고, 입력별 결과와 전체 결과는 그 아래 점검 출력에 모두 있다. 통과는 넣은 입력에서 문제가 없었다는 뜻이고, 넣지 않은 입력까지 보장하지는 않는다.
