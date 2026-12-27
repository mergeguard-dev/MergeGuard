// 도움말 화면 첫머리에 보이는 개념 설명과 자주 묻는 것. 고정된 글이고 AI를 부르지 않는다.
// 내용의 원본은 docs/QUICKSTART.md다. 거기서 달라지면 여기도 같이 고친다.

import type { Lang } from '../i18n'

export type Text = Record<Lang, string>

export interface Concept {
  id: string
  title: Text
  /** 문단 하나가 항목 하나 */
  body: Text[]
  /** 문단 아래에 붙는 표. 첫 줄이 머리글 */
  table?: { head: Text[]; rows: Text[][] }
}

const same = (s: string): Text => ({ ko: s, en: s })

export const CONCEPTS: Concept[] = [
  {
    id: 'what',
    title: { ko: 'MergeGuard가 하는 일', en: 'What MergeGuard does' },
    body: [
      {
        ko: 'Git이 충돌 없이 합쳐 준 두 브랜치도, 함께 있으면 규칙을 깨뜨릴 수 있습니다. MergeGuard는 같은 입력을 네 버전(합치기 전, 브랜치 A, 브랜치 B, 합친 결과)에 똑같이 보내고, 합친 결과에서만 깨지는 규칙을 찾아 근거와 함께 보여 줍니다.',
        en: 'Two branches that Git merges without a conflict can still break a rule once they run together. MergeGuard sends the same input to four versions (before the merge, branch A, branch B, and the merged result) and shows, with evidence, the rules that break only in the merged result.',
      },
      {
        ko: '네 버전은 이 PC에서 실제로 빌드해 띄웁니다. 저장소를 바꾸거나 어디로 올리지 않습니다.',
        en: 'The four versions are really built and started on this computer. MergeGuard never changes your repository or pushes anything.',
      },
    ],
  },
  {
    id: 'repos',
    title: { ko: '어떤 저장소가 되나', en: 'Which repositories work' },
    body: [
      {
        ko: 'JSON API를 가진 Spring Boot 프로젝트(Gradle Wrapper 또는 Maven)입니다. 첫 화면에서 https://github.com/… 주소로 불러오거나, 이 PC에 받아 둔 폴더를 터미널의 mergeguard register로 등록합니다.',
        en: 'Spring Boot projects with a JSON API, built with the Gradle Wrapper or Maven. Import one from the first screen with an https://github.com/… address, or register a folder already on this computer with mergeguard register in a terminal.',
      },
      {
        ko: '아직 안 되는 것: 화면을 서버에서 그려 주는(HTML 폼) 앱, 메일이나 결제 같은 외부 서비스가 있어야 켜지는 앱(시험용 프로필에서 가짜 구현으로 바꿔야 합니다). DB가 필요한 앱은 연결 파일에 DB 컨테이너를 적으면 되고, 이때는 Docker가 켜져 있어야 합니다.',
        en: 'Not supported yet: apps that render HTML forms on the server, and apps that cannot start without an outside service such as mail or payments (swap those for fakes in a test profile). Apps that need a database work if you list the database container in the connection file, which requires Docker.',
      },
    ],
  },
  {
    id: 'adapter',
    title: { ko: '연결 파일(adapter.json)이란', en: 'What the connection file (adapter.json) is' },
    body: [
      {
        ko: 'MergeGuard가 여러분의 앱을 어떻게 시험할지 적은 파일입니다. 네 버전에 똑같이 보낼 요청과, 그 뒤에 결과를 읽어 올 주소를 적습니다. 앱이 원래 가진 API만 쓰므로 저장소에 MergeGuard용 코드를 넣지 않아도 됩니다.',
        en: 'A file that tells MergeGuard how to exercise your app: the requests to send to all four versions, and the addresses to read the result from afterwards. It only uses the API your app already has, so you add no MergeGuard code to your repository.',
      },
    ],
    table: {
      head: [
        { ko: '항목', en: 'Part' },
        { ko: '적는 것', en: 'What goes in it' },
      ],
      rows: [
        [same('steps'), { ko: '순서대로 보낼 요청(주소, 본문). 예: 주문 넣기, 취소하기', en: 'The requests to send, in order (address and body). For example: place an order, cancel it' }],
        [same('observe'), { ko: '요청을 다 보낸 뒤 읽을 GET 주소. 읽어 온 행들이 규칙으로 검사할 "표"가 됩니다', en: 'The GET addresses to read after the requests. The rows that come back are the "tables" your rules check' }],
        [same('exampleInput'), { ko: '예시 입력. 연결 시험과 첫 점검에 씁니다', en: 'An example input, used by the connection test and your first check' }],
        [same('features'), { ko: '한쪽 브랜치에만 있는 기능을 구분하는 방법. 그 기능의 요청은 그 기능이 있는 버전에만 보냅니다', en: 'How to tell which versions have a feature that only one branch adds. Requests for that feature go only to versions that have it' }],
      ],
    },
  },
  {
    id: 'rules',
    title: { ko: '규칙 종류 일곱 가지', en: 'The seven kinds of rule' },
    body: [
      {
        ko: '규칙은 "무엇이 지켜져야 하는가"를 적은 것입니다. 사람이 읽고 승인한 규칙만 판정에 쓰입니다. AI가 제안한 후보도 승인 전에는 쓰이지 않습니다.',
        en: 'A rule states what must stay true. Only rules that a person has read and approved are used for the verdict. Candidates suggested by AI are not used until you approve them.',
      },
      {
        ko: '표를 보는 규칙에는 "볼 행의 조건"을 붙일 수 있습니다. 그러면 조건이 모두 맞는 행만 봅니다. 예: 상태가 PAID인 주문만.',
        en: 'A rule that reads a table can carry row conditions. It then looks only at the rows that meet every condition, for example only orders whose status is PAID.',
      },
    ],
    table: {
      head: [
        { ko: '종류', en: 'Kind' },
        { ko: '뜻', en: 'Meaning' },
        { ko: '예', en: 'Example' },
      ],
      rows: [
        [{ ko: '각 행의 값 비교 (each)', en: 'Compare a value in every row (each)' }, { ko: '모든 행의 한 필드가 조건을 만족한다', en: 'One field satisfies a condition in every row' }, { ko: '모든 주문의 결제 금액은 0 이상이다', en: 'Every order has a payable amount of 0 or more' }],
        [{ ko: '중복 없음 (unique)', en: 'No duplicates (unique)' }, { ko: '같은 값을 가진 행이 둘 이상 없다', en: 'No two rows share the same values' }, { ko: '같은 학생에게 같은 알림이 두 번 가지 않는다', en: 'A student never gets the same notice twice' }],
        [{ ko: '묶어서 개수·합계 비교 (group)', en: 'Compare a count or sum per group (group)' }, { ko: '행을 묶어 센 개수나 합이 조건을 만족한다', en: 'The count or sum of each group of rows satisfies a condition' }, { ko: '상품별 예약 수량의 합은 재고 이하다', en: 'Reserved quantity per product stays within stock' }],
        [{ ko: '입력의 대상마다 행 수 비교 (perInput)', en: 'Compare rows per input item (perInput)' }, { ko: '입력에 넣은 대상마다 행이 정해진 수만큼 있다', en: 'Each item in the input has the expected number of rows' }, { ko: '입력한 주문마다 결제 기록이 정확히 하나다', en: 'Every order in the input has exactly one payment record' }],
        [{ ko: '구간 겹침 없음 (noOverlap)', en: 'No overlapping ranges (noOverlap)' }, { ko: '같은 대상의 시작~끝 구간이 서로 겹치지 않는다', en: 'Start-to-end ranges for the same subject never overlap' }, { ko: '같은 방의 예약 시간은 겹치지 않는다', en: 'Bookings for the same room never overlap' }],
        [{ ko: '두 표 비교 (compare)', en: 'Compare two tables (compare)' }, { ko: '한 표를 대상별로 묶은 합계, 행 수, 최댓값, 최솟값이 다른 표의 같은 대상과 조건을 만족한다', en: 'A per-item sum, row count, largest or smallest value in one table satisfies a condition against the same item in another table' }, { ko: '상품별 주문 수량의 합은 그 상품의 재고 이하다', en: 'Ordered quantity per product stays within that product\'s stock' }],
        [{ ko: '요청이 성공해야 함 (succeeds)', en: 'A request must succeed (succeeds)' }, { ko: '고른 요청은 보낼 때마다 성공(2xx)한다. 거절(404를 뺀 4xx)되면 위반이다', en: 'The chosen request gets a 2xx response every time. A refusal (4xx except 404) is a violation' }, { ko: '읽기 전용 사용자도 지표를 조회할 수 있다', en: 'A read-only user can still query metrics' }],
      ],
    },
  },
  {
    id: 'results',
    title: { ko: '결과 읽는 법', en: 'How to read a result' },
    body: [
      {
        ko: '위반이 나오면 어느 버전에서 처음 깨졌는지도 함께 나옵니다. 합치기 전과 두 브랜치는 통과했는데 합친 결과에서만 깨졌다면, 두 변경이 만나서 생긴 문제입니다.',
        en: 'A violation also tells you which version broke first. If the version before the merge and both branches pass and only the merged result fails, the problem comes from the two changes meeting.',
      },
    ],
    table: {
      head: [
        { ko: '결과', en: 'Result' },
        { ko: '뜻', en: 'Meaning' },
      ],
      rows: [
        [{ ko: '문제 없음', en: '문제 없음 (no problem)' }, { ko: '시험한 입력에서는 승인한 규칙이 모두 지켜졌습니다. 다른 입력까지 안전하다는 뜻은 아닙니다', en: 'Every approved rule held for the input that was tried. It does not mean other inputs are safe' }],
        [{ ko: '규칙 위반', en: '규칙 위반 (rule violation)' }, { ko: '승인한 규칙이 하나 이상 깨졌습니다. 어느 버전에서 처음 깨졌는지와 근거가 되는 행을 보여 줍니다', en: 'At least one approved rule broke. You see which version broke first and the rows that prove it' }],
        [{ ko: '판단 보류', en: '판단 보류 (inconclusive)' }, { ko: '빌드나 실행이 끝나지 못해 네 버전을 비교할 수 없었습니다. 문제가 없다는 뜻이 아닙니다. 화면의 "해결 방법 보기"를 따라 고친 뒤 다시 점검합니다', en: 'A build or run did not finish, so the four versions could not be compared. It does not mean there is no problem. Follow "해결 방법 보기" (how to fix) on the screen and check again' }],
        [{ ko: 'Git 충돌', en: 'Git 충돌 (Git conflict)' }, { ko: 'Git이 두 브랜치를 합치지 못했습니다. 충돌을 먼저 풀어야 점검할 수 있습니다', en: 'Git could not merge the two branches. Resolve the conflict first, then check' }],
      ],
    },
  },
]

export interface Faq {
  id: string
  q: Text
  a: Text
}

export const FAQS: Faq[] = [
  {
    id: 'ai',
    q: { ko: 'AI가 꼭 있어야 하나요?', en: 'Do I need an AI?' },
    a: {
      ko: '아니요. 연결 파일과 규칙은 프로젝트 화면에서 직접 쓸 수 있고, 시험할 입력은 "시험 상황 자동으로 만들기"가 AI 없이 만듭니다. AI를 연결하면 연결 파일 초안, 규칙 후보, 시험 입력, 원인 설명을 대신 써 줍니다. 어느 쪽이든 실행과 판정은 AI가 아니라 실행기가 합니다.',
      en: 'No. You can write the connection file and rules yourself on the project screen, and "시험 상황 자동으로 만들기" builds test inputs without AI. If you connect an AI it drafts the connection file, rule candidates, test inputs and explanations for you. Either way the runs and the verdict come from the runner, not from an AI.',
    },
  },
  {
    id: 'privacy',
    q: { ko: '내 코드가 밖으로 나가나요?', en: 'Does my code leave this computer?' },
    a: {
      ko: '연결 화면에서 외부 AI 서비스를 직접 연결하고, 화면에서 맡기는 버튼을 눌렀을 때만 변경 내용이 그 서비스로 갑니다. 연결하지 않았거나 이 PC의 무료 모델을 쓰면 밖으로 나가지 않습니다. 키와 토큰은 이 PC의 파일에만 저장됩니다.',
      en: 'Only if you connect an outside AI service yourself on the connection screen and then press a button that hands work to it. With no AI connected, or with the free model that runs on this computer, nothing leaves. Keys and tokens are stored only in files on this computer.',
    },
  },
  {
    id: 'docker',
    q: { ko: 'Docker가 없으면 못 쓰나요?', en: 'Can I use it without Docker?' },
    a: {
      ko: '쓸 수 있습니다. 다만 점검하는 앱이 컨테이너 대신 이 PC의 프로세스로 도는 "약한 격리"가 되고, 처음 한 번 확인을 받습니다. 네트워크와 파일 접근에 제한이 없으므로 믿을 수 있는 저장소에만 쓰세요. DB처럼 함께 띄우는 서비스는 Docker가 있어야 합니다.',
      en: 'Yes, but the app under check then runs as a process on this computer instead of in a container ("weak isolation"), and you are asked to confirm once. Nothing limits its network or file access, so use it only on repositories you trust. Companion services such as a database need Docker.',
    },
  },
  {
    id: 'time',
    q: { ko: '점검 한 번에 얼마나 걸리나요?', en: 'How long does a check take?' },
    a: {
      ko: '보통 1~3분입니다. 네 버전을 각각 빌드하기 때문이고, 처음에는 의존성을 받느라 더 걸립니다. 한 번에 한 건씩 실행합니다.',
      en: 'Usually one to three minutes, because each of the four versions is built. The first run takes longer while dependencies download. Checks run one at a time.',
    },
  },
  {
    id: 'safe',
    q: { ko: '"문제 없음"이면 합쳐도 안전한가요?', en: 'Is it safe to merge when the result says no problem?' },
    a: {
      ko: '시험한 입력과 승인한 규칙 안에서만 그렇습니다. 다른 입력에서 깨질 수 있고, 규칙으로 적지 않은 것은 보지 않습니다. 상황을 여러 개 만들어 점검하고, 중요한 요구사항은 규칙으로 적어 두세요.',
      en: 'Only for the inputs that were tried and the rules you approved. Another input may still break, and anything you have not written as a rule is not checked. Check several situations and write your important requirements as rules.',
    },
  },
  {
    id: 'inconclusive',
    q: { ko: '점검이 "판단 보류"로 끝났어요.', en: 'My check ended as inconclusive (판단 보류).' },
    a: {
      ko: '네 버전 가운데 하나라도 빌드나 실행이 끝나지 못한 것입니다. 결과 화면의 "해결 방법 보기"가 원인과 할 일을 알려 줍니다. 네 버전을 다 돌리기 전에 프로젝트 화면의 연결 시험으로 한 브랜치만 먼저 띄워 보면 빨리 찾을 수 있습니다.',
      en: 'At least one of the four versions failed to build or run. "해결 방법 보기" on the result screen gives the cause and what to do. The connection test on the project screen starts a single branch, which finds the cause faster than running all four.',
    },
  },
  {
    id: 'fields',
    q: { ko: '규칙에 쓸 필드 이름은 어디서 보나요?', en: 'Where do I find the field names for a rule?' },
    a: {
      ko: '프로젝트 화면에서 연결 시험을 돌리면 관측한 행이 나옵니다. 그 행에 있는 이름이 규칙에 쓸 수 있는 필드입니다. 없는 이름을 적으면 점검이 판단 보류로 끝납니다.',
      en: 'Run the connection test on the project screen. The observed rows it shows carry the field names you can use in a rule. A name that is not there makes the check end as inconclusive.',
    },
  },
  {
    id: 'limits',
    q: { ko: '일곱 가지 규칙으로 표현할 수 없는 요구사항은요?', en: 'What about requirements the seven kinds cannot express?' },
    a: {
      ko: '비율이나 날짜 수처럼 계산해서 나오는 값, 다른 표의 값으로 행을 거르는 조건, 같은 표의 다른 행을 가리키는 것, 시간에 따른 변화를 보는 규칙은 아직 판정하지 못합니다.',
      en: 'Rules that need computed values such as ratios and day counts, that filter rows by a value in another table, that refer to other rows of the same table, or that look at change over time cannot be judged yet.',
    },
  },
  {
    id: 'remove',
    q: { ko: '지우려면 어떻게 하나요?', en: 'How do I uninstall it?' },
    a: {
      ko: '설치 폴더(~/.local/share/mergeguard, 윈도우는 %LOCALAPPDATA%\\MergeGuard)를 지웁니다. 맥과 리눅스는 ~/.local/bin/mergeguard도 지웁니다. 등록한 프로젝트와 실행 기록까지 지우려면 ~/.mergeguard도 지웁니다.',
      en: 'Delete the install folder (~/.local/share/mergeguard, or %LOCALAPPDATA%\\MergeGuard on Windows). On macOS and Linux also delete ~/.local/bin/mergeguard. To remove your registered projects and run records too, delete ~/.mergeguard.',
    },
  },
]
