# GitHub Actions에서 MergeGuard 돌리기

PR이 올라오면 그 브랜치와 합칠 대상 브랜치를 MergeGuard로 점검하는 방법이다. 합친 결과에서만 규칙이 깨지면 그 단계가 실패한다.

## 저장소에 둘 파일

| 파일 | 내용 |
|---|---|
| `mergeguard/adapter.json` | 연결 파일. 네 버전에 보낼 요청과 결과를 읽을 주소. 형식은 [QUICKSTART.md](QUICKSTART.md) 3번 |
| `mergeguard/rules.json` | 지켜야 할 규칙. `{"requirement": 문장, "rule": {...}}` 하나 또는 그 배열. 형식은 [QUICKSTART.md](QUICKSTART.md) 4번 |

PC에서는 사람이 화면이나 터미널에서 규칙을 승인해야 판정에 쓴다. CI에는 승인할 사람이 없으므로, **저장소에 리뷰를 거쳐 올라온 규칙 파일을 승인된 규칙으로 본다.** 그래서 `mergeguard/rules.json`을 바꾸는 PR은 사람이 읽고 합쳐야 한다. 실행 기록에는 어느 커밋의 규칙 파일을 썼는지 남는다.

## 워크플로 예시

```yaml
name: mergeguard
on:
  pull_request:

jobs:
  check:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
        with:
          fetch-depth: 0          # 갈라지기 전 커밋을 찾으려면 전체 이력이 필요하다
      - uses: mergeguard-dev/MergeGuard@main
        with:
          branch-a: ${{ github.head_ref }}
          branch-b: ${{ github.base_ref }}
```

## 입력

| 이름 | 기본값 | 뜻 |
|---|---|---|
| `branch-a`, `branch-b` | 필수 | 점검할 두 브랜치 |
| `project-dir` | `.` | 점검할 저장소 폴더 |
| `project-id` | `project` | 프로젝트 ID |
| `adapter` | 저장소의 `mergeguard/adapter.json` | 연결 파일 경로 |
| `rules` | 저장소의 `mergeguard/rules.json` | 규칙 파일 경로 |
| `input` | 연결 파일의 `exampleInput` | 입력 파일 경로 |
| `fixed` | 없음 | 고친 브랜치. 주면 위반이 사라졌는지도 본다 |
| `fail-on-violation` | `true` | 위반이나 Git 충돌이면 단계를 실패로 끝낸다 |
| `port` | `8080` | MergeGuard 서버 포트 |

## 출력

| 이름 | 값 |
|---|---|
| `verdict` | `PASS`, `VIOLATION`, `TEXT_CONFLICT`, `ERROR` |
| `exit-code` | `mergeguard check`의 종료 코드. 0 통과, 1 위반, 2 Git 충돌, 3 시작 못 함 |

점검 결과 글은 그 실행의 요약(Summary)에도 붙는다.

## 알아 둘 점

- 지금은 Action을 쓸 때마다 MergeGuard를 소스에서 빌드한다. 그만큼 몇 분이 더 걸린다.
- 네 버전을 각각 빌드하고 실행하므로 대상 저장소의 빌드 시간의 네 배쯤이 든다.
- MergeGuard 저장소가 비공개인 동안에는 다른 저장소에서 `uses:`로 불러올 수 없다. 이 저장소 안의 자체 시험(`.github/workflows/action-selftest.yml`)으로만 확인했다.
- 한 번에 입력 하나로 점검한다. 이 입력에서 통과했다고 다른 입력까지 보장하지는 않는다.
