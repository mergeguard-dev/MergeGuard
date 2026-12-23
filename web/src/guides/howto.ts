import type { Lang } from '../i18n'

/** 한국어와 영어로 적은 글 */
type Text = Record<Lang, string>
export interface Howto {
  /** 주소(#/howto/<id>)와 영상 파일(public/howto/<id>.mp4)의 이름 */
  id: string
  title: Text
  /** 영상 길이(초) */
  seconds: number
  /** 영상에서 하는 순서. `명령`은 글자 그대로 치는 것이다 */
  steps: Text[]
}
export interface HowtoGroup {
  title: Text
  items: Howto[]
}

const h = (id: string, seconds: number, ko: string, en: string, steps: [string, string][]): Howto => ({
  id,
  seconds,
  title: { ko, en },
  steps: steps.map(([k, e]) => ({ ko: k, en: e })),
})

/**
 * 사용법 영상 목록. 영상은 0.12.0 화면을 찍은 것이고 설명 띠는 한국어다.
 * 항목을 더하면 같은 이름의 영상을 web/public/howto/ 에 넣고 docs/HOWTO.md 에도 적는다(테스트가 확인한다).
 */
export const HOWTO: HowtoGroup[] = [
  {
    title: { ko: '시작하기', en: 'Getting started' },
    items: [
      h('install', 22, '설치하기', 'Install', [
        ['설치 스크립트를 실행합니다. Java가 없으면 필요한 것을 함께 받습니다.', 'Run the install script. If Java is missing, it downloads what it needs.'],
        ['`mergeguard start`로 켜면 브라우저가 열립니다.', 'Start it with `mergeguard start`. Your browser opens.'],
        ['`mergeguard status`로 켜져 있는지, `mergeguard list`로 등록한 저장소를 봅니다.', 'Use `mergeguard status` to see if it is running and `mergeguard list` to see registered repositories.'],
      ]),
      h('import', 9, '저장소 불러오기', 'Import a repository', [
        ['첫 화면의 GitHub 저장소 주소 칸에 주소를 붙여 넣습니다.', 'Paste the address into the GitHub repository address field on the first screen.'],
        ['불러오기를 누르면 이 PC로 받아 등록합니다.', 'Press Import. The repository is downloaded to this PC and registered.'],
      ]),
      h('github-login', 8, '비공개 저장소를 쓰려고 GitHub에 로그인하기', 'Sign in to GitHub for private repositories', [
        ['연결 화면 아래의 GitHub 로그인을 누릅니다.', 'Press GitHub sign-in at the bottom of the Connections screen.'],
        ['나온 코드를 GitHub 페이지에 넣고 허락합니다. 이 과정은 영상에서 뺐습니다.', 'Enter the code on the GitHub page and allow access. The video leaves this part out.'],
        ['로그인됨으로 바뀌면 비공개 저장소도 주소로 불러올 수 있습니다.', 'Once it shows you are signed in, you can import private repositories by address.'],
      ]),
      h('refresh', 5, '새 커밋 다시 받기', 'Fetch new commits', [
        ['저장소 화면을 엽니다.', 'Open the repository screen.'],
        ['GitHub에서 다시 받기를 누르면 새 브랜치와 커밋을 가져옵니다.', 'Press Fetch again from GitHub to get new branches and commits.'],
      ]),
    ],
  },
  {
    title: { ko: 'AI 연결 (없어도 됩니다)', en: 'Connecting an AI (optional)' },
    items: [
      h('free-ai', 18, '무료 AI 모델 연결하기', 'Connect the free AI model', [
        ['연결 화면에서 무료 모델 설치하고 연결을 누릅니다.', 'On the Connections screen, press Install and connect the free model.'],
        ['다 받으면 연결 시험으로 답이 오는지 확인합니다.', 'When the download finishes, press Test connection to see that it answers.'],
      ]),
      h('claude-code', 5, 'Claude Code로 쓰기', 'Use it with Claude Code', [
        ['저장소 폴더에서 화면에 나온 첫 번째 명령으로 Claude Code를 엽니다.', 'In the repository folder, open Claude Code with the first command shown on the screen.'],
        ['열린 창에 `/mergeguard:check`를 칩니다.', 'Type `/mergeguard:check` there.'],
      ]),
    ],
  },
  {
    title: { ko: '점검 준비', en: 'Preparing a check' },
    items: [
      h('ai-setup', 23, 'AI에게 준비 맡기기', 'Let the AI prepare', [
        ['저장소 화면에서 두 브랜치를 고르고, 지켜야 할 것을 한 문장으로 적습니다.', 'On the repository screen, pick two branches and write what must hold in one sentence.'],
        ['AI에게 준비 맡기기를 누르면 연결 파일 초안과 규칙 후보가 나옵니다.', 'Press Let the AI prepare. You get a connection file draft and rule candidates.'],
      ]),
      h('approve-adapter', 20, '연결 파일 초안을 승인하고 시험하기', 'Approve and test the connection file draft', [
        ['초안에 적힌 요청과 읽을 주소를 확인하고 승인합니다.', 'Read the requests and the addresses in the draft, then approve it.'],
        ['이 브랜치로 연결 시험을 눌러 실제로 되는지 봅니다.', 'Press Test connection on this branch to see that it really works.'],
      ]),
      h('approve-rule', 14, '규칙 후보를 승인하거나 거절하기', 'Approve or reject rule candidates', [
        ['후보의 뜻과 근거를 읽고 규칙 승인이나 거절을 누릅니다.', 'Read what a candidate means and why, then press Approve or Reject.'],
        ['잘못 눌렀으면 취소하고 다시 정할 수 있습니다.', 'If you pressed the wrong one, undo it and decide again.'],
      ]),
      h('write-rule', 35, '규칙을 직접 쓰고 고치기', 'Write and edit a rule yourself', [
        ['양식으로 규칙 쓰기를 펼칩니다.', 'Open Write a rule with the form.'],
        ['지켜야 할 것을 적고 표, 필드, 조건을 고릅니다.', 'Write what must hold and choose the table, field and condition.'],
        ['규칙 초안 넣기를 누른 뒤, 목록에서 읽고 승인합니다.', 'Press Add rule draft, then read it in the list and approve it.'],
      ]),
    ],
  },
  {
    title: { ko: '점검하기', en: 'Running a check' },
    items: [
      h('check', 17, '두 브랜치를 골라 점검하기', 'Check two branches', [
        ['병합 전 점검에서 브랜치 A와 B를 고릅니다.', 'On Check before merge, pick branch A and branch B.'],
        ['점검 시작을 누릅니다.', 'Press Start check.'],
        ['합친 결과에만 빨간 표시가 있으면, 합쳐서 새로 생긴 문제입니다.', 'A red mark only on the merged result means the problem appears only after merging.'],
      ]),
      h('auto-cases', 28, '시험할 상황을 자동으로 만들기', 'Generate test situations automatically', [
        ['두 브랜치를 고르고 시험 상황 자동으로 만들기를 누릅니다.', 'Pick two branches and press Generate test situations.'],
        ['모두 점검을 누르면 상황마다 돌려 한 표로 보여 줍니다.', 'Press Check all. Each situation runs and the results appear in one table.'],
      ]),
      h('ai-cases', 35, 'AI에게 시험할 상황을 제안받기', 'Get test situations from the AI', [
        ['두 브랜치를 고르고 연결한 AI에게 맡기기를 누릅니다.', 'Pick two branches and press Ask the connected AI.'],
        ['제안을 읽고 마음에 드는 상황에서 이 상황으로 점검을 누릅니다.', 'Read the suggestions and press Check with this situation on the one you want.'],
      ]),
      h('own-input', 41, '시험할 값을 직접 넣기', 'Enter your own test values', [
        ['병합 전 점검에서 다른 입력 쓰기를 펼칩니다.', 'On Check before merge, open Use another input.'],
        ['입력 JSON의 값을 고치거나 파일을 올리고 점검합니다.', 'Edit the values in the input JSON or upload a file, then run the check.'],
      ]),
    ],
  },
  {
    title: { ko: '결과 보고 고치기', en: 'Reading results and fixing' },
    items: [
      h('log', 20, '실행 기록 자세히 보기', 'Look at the run records in detail', [
        ['결과 화면에서 자세한 기록을 엽니다.', 'Open the detailed records from the result screen.'],
        ['BASE, A, B, MERGED를 눌러 버전마다 일어난 순서를 비교합니다.', 'Press BASE, A, B and MERGED to compare what happened in each version.'],
      ]),
      h('cause', 31, 'Claude에게 원인과 수정안 받기', 'Get the cause and a fix from Claude', [
        ['두 브랜치를 고르고 Claude에게 변경 분석 맡기기를 누릅니다.', 'Pick two branches and press Ask Claude to analyze the changes.'],
        ['나온 명령을 Claude Code에 칩니다.', 'Type the command shown into Claude Code.'],
        ['원인 설명과 수정안을 읽고 맞으면 채택합니다.', 'Read the cause and the proposed fix, and accept the fix if it is right.'],
      ]),
      h('recheck', 25, '고친 코드로 다시 점검하기', 'Check again with the fixed code', [
        ['채택한 수정안에서 고친 코드로 재검증을 누릅니다.', 'On the accepted fix, press Re-verify with the fixed code.'],
        ['고친 결과에 초록 표시가 나오면 그 상황의 문제는 사라진 것입니다.', 'A green mark on the fixed result means the problem is gone for that situation.'],
      ]),
      h('rerun', 21, '같은 조건으로 다시 돌려 보기', 'Run again under the same conditions', [
        ['결과 화면의 같은 조건 재실행을 누릅니다.', 'Press Re-run with the same conditions on the result screen.'],
        ['입력, 커밋, 판정이 처음과 같은지 비교해 줍니다.', 'It compares the input, commits and verdict with the first run.'],
      ]),
      h('delete', 7, '점검 기록 지우기', 'Delete a check record', [
        ['결과 화면 위쪽의 기록 지우기를 누릅니다.', 'Press Delete record at the top of the result screen.'],
        ['되돌릴 수 없으니 확인하고 지웁니다.', 'It cannot be undone, so confirm before you delete.'],
      ]),
    ],
  },
  {
    title: { ko: 'GitHub과 터미널', en: 'GitHub and the terminal' },
    items: [
      h('pull-request', 19, 'GitHub PR마다 자동으로 점검하기', 'Check every GitHub pull request', [
        ['저장소 화면에서 CI용 파일 받기를 누릅니다.', 'On the repository screen, press Get the CI files.'],
        ['받은 파일을 저장소에 넣어 PR로 합칩니다.', 'Add the files to your repository and merge them with a pull request.'],
        ['그 뒤로는 PR마다 점검하고, 위반을 찾으면 실패로 표시합니다.', 'After that every pull request is checked, and a violation marks it as failed.'],
      ]),
      h('terminal', 13, '터미널에서 점검하기', 'Check from the terminal', [
        ['`mergeguard try 저장소 브랜치`로 연결을 시험합니다.', 'Test the connection with `mergeguard try <repository> <branch>`.'],
        ['`mergeguard check 저장소 브랜치A 브랜치B`로 점검합니다.', 'Run a check with `mergeguard check <repository> <branchA> <branchB>`.'],
      ]),
    ],
  },
  {
    title: { ko: '잘 안 될 때', en: 'When something goes wrong' },
    items: [
      h('conflict', 19, 'Git 충돌이 날 때', 'When Git reports a conflict', [
        ['Git이 두 브랜치를 합치지 못하면 어느 파일이 충돌했는지 나옵니다.', 'If Git cannot merge the two branches, the screen shows which file conflicts.'],
        ['충돌을 먼저 풀고 커밋한 뒤 다시 점검합니다.', 'Resolve the conflict, commit, and check again.'],
      ]),
      h('help', 10, '오류 해결 방법 찾기', 'Find how to fix an error', [
        ['위쪽의 도움말을 엽니다.', 'Open Help at the top.'],
        ['자주 묻는 것과 오류별 할 일을 찾아봅니다.', 'Look through the common questions and what to do for each error.'],
      ]),
    ],
  },
]

export const HOWTO_ITEMS: Howto[] = HOWTO.flatMap((g) => g.items)
export const howtoVideo = (id: string) => `${import.meta.env.BASE_URL}howto/${id}.mp4`
