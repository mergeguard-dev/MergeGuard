# 영상으로 보는 사용법

하려는 일을 고르면 그 부분만 짧은 영상으로 볼 수 있습니다. 영상은 설치한 MergeGuard의 위 메뉴 도움말 > "영상으로 보는 사용법"(`#/howto`)에서 인터넷 없이 바로 나옵니다. 설치하지 않고 보려면 아래 제목을 누릅니다. [데모 사이트](https://mergeguard-dev.github.io/MergeGuard/#/howto)에서 그 영상이 바로 재생됩니다.

영상은 0.12.0 화면을 찍은 것이라 지금 화면과 문구가 조금 다를 수 있습니다. 소리는 없고, 기다리는 구간은 빠르게 돌렸습니다. 글로 된 순서는 [QUICKSTART.md](QUICKSTART.md)에 있습니다.

## 시작하기

### [설치하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/install) (22초)

1. 설치 스크립트를 실행합니다. Java가 없으면 필요한 것을 함께 받습니다.
2. `mergeguard start`로 켜면 브라우저가 열립니다.
3. `mergeguard status`로 켜져 있는지, `mergeguard list`로 등록한 저장소를 봅니다.

### [저장소 불러오기](https://mergeguard-dev.github.io/MergeGuard/#/howto/import) (9초)

1. 첫 화면의 GitHub 저장소 주소 칸에 주소를 붙여 넣습니다.
2. 불러오기를 누르면 이 PC로 받아 등록합니다.

### [비공개 저장소를 쓰려고 GitHub에 로그인하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/github-login) (8초)

1. 연결 화면 아래의 GitHub 로그인을 누릅니다.
2. 나온 코드를 GitHub 페이지에 넣고 허락합니다. 이 과정은 영상에서 뺐습니다.
3. 로그인됨으로 바뀌면 비공개 저장소도 주소로 불러올 수 있습니다.

### [새 커밋 다시 받기](https://mergeguard-dev.github.io/MergeGuard/#/howto/refresh) (5초)

1. 저장소 화면을 엽니다.
2. GitHub에서 다시 받기를 누르면 새 브랜치와 커밋을 가져옵니다.


## AI 연결 (없어도 됩니다)

### [무료 AI 모델 연결하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/free-ai) (18초)

1. 연결 화면에서 무료 모델 설치하고 연결을 누릅니다.
2. 다 받으면 연결 시험으로 답이 오는지 확인합니다.

### [Claude Code로 쓰기](https://mergeguard-dev.github.io/MergeGuard/#/howto/claude-code) (5초)

1. 저장소 폴더에서 화면에 나온 첫 번째 명령으로 Claude Code를 엽니다.
2. 열린 창에 `/mergeguard:check`를 칩니다.


## 점검 준비

### [AI에게 준비 맡기기](https://mergeguard-dev.github.io/MergeGuard/#/howto/ai-setup) (23초)

1. 저장소 화면에서 두 브랜치를 고르고, 지켜야 할 것을 한 문장으로 적습니다.
2. AI에게 준비 맡기기를 누르면 연결 파일 초안과 규칙 후보가 나옵니다.

### [연결 파일 초안을 승인하고 시험하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/approve-adapter) (20초)

1. 초안에 적힌 요청과 읽을 주소를 확인하고 승인합니다.
2. 이 브랜치로 연결 시험을 눌러 실제로 되는지 봅니다.

### [규칙 후보를 승인하거나 거절하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/approve-rule) (14초)

1. 후보의 뜻과 근거를 읽고 규칙 승인이나 거절을 누릅니다.
2. 잘못 눌렀으면 취소하고 다시 정할 수 있습니다.

### [규칙을 직접 쓰고 고치기](https://mergeguard-dev.github.io/MergeGuard/#/howto/write-rule) (35초)

1. 양식으로 규칙 쓰기를 펼칩니다.
2. 지켜야 할 것을 적고 표, 필드, 조건을 고릅니다.
3. 규칙 초안 넣기를 누른 뒤, 목록에서 읽고 승인합니다.


## 점검하기

### [두 브랜치를 골라 점검하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/check) (17초)

1. 병합 전 점검에서 브랜치 A와 B를 고릅니다.
2. 점검 시작을 누릅니다.
3. 합친 결과에만 빨간 표시가 있으면, 합쳐서 새로 생긴 문제입니다.

### [시험할 상황을 자동으로 만들기](https://mergeguard-dev.github.io/MergeGuard/#/howto/auto-cases) (28초)

1. 두 브랜치를 고르고 시험 상황 자동으로 만들기를 누릅니다.
2. 모두 점검을 누르면 상황마다 돌려 한 표로 보여 줍니다.

### [AI에게 시험할 상황을 제안받기](https://mergeguard-dev.github.io/MergeGuard/#/howto/ai-cases) (35초)

1. 두 브랜치를 고르고 연결한 AI에게 맡기기를 누릅니다.
2. 제안을 읽고 마음에 드는 상황에서 이 상황으로 점검을 누릅니다.

### [시험할 값을 직접 넣기](https://mergeguard-dev.github.io/MergeGuard/#/howto/own-input) (41초)

1. 병합 전 점검에서 다른 입력 쓰기를 펼칩니다.
2. 입력 JSON의 값을 고치거나 파일을 올리고 점검합니다.


## 결과 보고 고치기

### [실행 기록 자세히 보기](https://mergeguard-dev.github.io/MergeGuard/#/howto/log) (20초)

1. 결과 화면에서 자세한 기록을 엽니다.
2. BASE, A, B, MERGED를 눌러 버전마다 일어난 순서를 비교합니다.

### [Claude에게 원인과 수정안 받기](https://mergeguard-dev.github.io/MergeGuard/#/howto/cause) (31초)

1. 두 브랜치를 고르고 Claude에게 변경 분석 맡기기를 누릅니다.
2. 나온 명령을 Claude Code에 칩니다.
3. 원인 설명과 수정안을 읽고 맞으면 채택합니다.

### [고친 코드로 다시 점검하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/recheck) (25초)

1. 채택한 수정안에서 고친 코드로 재검증을 누릅니다.
2. 고친 결과에 초록 표시가 나오면 그 상황의 문제는 사라진 것입니다.

### [같은 조건으로 다시 돌려 보기](https://mergeguard-dev.github.io/MergeGuard/#/howto/rerun) (21초)

1. 결과 화면의 같은 조건 재실행을 누릅니다.
2. 입력, 커밋, 판정이 처음과 같은지 비교해 줍니다.

### [점검 기록 지우기](https://mergeguard-dev.github.io/MergeGuard/#/howto/delete) (7초)

1. 결과 화면 위쪽의 기록 지우기를 누릅니다.
2. 되돌릴 수 없으니 확인하고 지웁니다.


## GitHub과 터미널

### [GitHub PR마다 자동으로 점검하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/pull-request) (19초)

1. 저장소 화면에서 CI용 파일 받기를 누릅니다.
2. 받은 파일을 저장소에 넣어 PR로 합칩니다.
3. 그 뒤로는 PR마다 점검하고, 위반을 찾으면 실패로 표시합니다.

### [터미널에서 점검하기](https://mergeguard-dev.github.io/MergeGuard/#/howto/terminal) (13초)

1. `mergeguard try 저장소 브랜치`로 연결을 시험합니다.
2. `mergeguard check 저장소 브랜치A 브랜치B`로 점검합니다.


## 잘 안 될 때

### [Git 충돌이 날 때](https://mergeguard-dev.github.io/MergeGuard/#/howto/conflict) (19초)

1. Git이 두 브랜치를 합치지 못하면 어느 파일이 충돌했는지 나옵니다.
2. 충돌을 먼저 풀고 커밋한 뒤 다시 점검합니다.

### [오류 해결 방법 찾기](https://mergeguard-dev.github.io/MergeGuard/#/howto/help) (10초)

1. 위쪽의 도움말을 엽니다.
2. 자주 묻는 것과 오류별 할 일을 찾아봅니다.
