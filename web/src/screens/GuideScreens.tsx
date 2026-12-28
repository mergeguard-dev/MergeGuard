import { ErrorGuide, GuideBody } from '../components/Guide'
import { Badge } from '../components/ui'
import { GUIDES, KIND_TITLE, markStartSeen, type Guide } from '../guides/guides'
import { CONCEPTS, FAQS, type Concept } from '../guides/help'
import { useApi, useAsync } from '../hooks'
import { useLang, useT } from '../i18n'
import { href } from '../router'
import type { MergeGuardApi } from '../api/client'

/** #/help/errors/<코드>: 오류 하나의 원인, 할 일, 바로 가기 */
export function ErrorGuideScreen({ code, params }: { code: string; params: URLSearchParams }) {
  const from = params.get('from')
  const t = useT()
  return (
    <div className="page">
      <div className="crumbs">
        <a href={href('/help')}>{t('도움말', 'Help')}</a>
        <span aria-hidden>/</span>
        <span>{t('오류 안내', 'Error guide')}</span>
      </div>
      <h1>{t('문제가 생겼을 때 할 일', 'What to do when something goes wrong')}</h1>
      <ErrorGuide code={code} from={from} />
      <p className="guide-foot">
        {from && <a href={href(from)}>{t('오류가 난 화면으로 돌아가기', 'Back to the screen with the error')}</a>}
        <a href={href('/help')}>{t('도움말 전체 보기', 'All of Help')}</a>
        <a href={href('/start')}>{t('처음 쓰는 방법 보기', 'Getting started')}</a>
      </p>
    </div>
  )
}

const KINDS: Guide['kind'][] = ['start', 'api', 'run', 'web']
const KIND_TITLE_EN: Record<Guide['kind'], string> = {
  start: 'When starting MergeGuard',
  api: 'When you press something on a screen',
  run: 'When a check cannot finish',
  web: 'Problems with the screen itself',
}

function ConceptBlock({ c }: { c: Concept }) {
  const { lang } = useLang()
  return (
    <div className="help-concept" id={`help-${c.id}`}>
      <h3>{c.title[lang]}</h3>
      {c.body.map((p) => (
        <p key={p.ko}>{p[lang]}</p>
      ))}
      {c.table && (
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                {c.table.head.map((h) => (
                  <th key={h.ko}>{h[lang]}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {c.table.rows.map((row) => (
                <tr key={row[0].ko}>
                  {row.map((cell, n) => (
                    <td key={n}>{cell[lang]}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}

/** #/help: 개념 설명, 자주 묻는 것, 그 아래에 접어 둔 오류 안내 전체 목록 */
export function HelpScreen() {
  const t = useT()
  const { lang } = useLang()
  return (
    <div className="page">
      <h1>{t('도움말', 'Help')}</h1>
      <p className="block-detail">
        {t('처음이라면 ', 'New here? Start with ')}
        <a href={href('/start')}>{t('처음 쓰는 방법', 'Getting started')}</a>
        {t(
          '부터 보세요. 이 화면은 MergeGuard를 쓸 때 알아야 할 것, 자주 묻는 것, 오류마다 할 일을 차례로 적은 것입니다.',
          '. This screen explains what you need to know to use MergeGuard, answers common questions, and lists what to do for each error.',
        )}{' '}
        <a href={href('/howto')}>{t('영상으로 보는 사용법', 'How-to videos')}</a>
      </p>
      <section className="block" aria-labelledby="help-concepts">
        <div className="block-head">
          <h2 id="help-concepts">{t('먼저 알아 둘 것', 'What to know first')}</h2>
        </div>
        <ul className="help-toc">
          {CONCEPTS.map((c) => (
            <li key={c.id}>
              <a
                href={`#help-${c.id}`}
                onClick={(e) => {
                  // 주소의 # 뒤는 화면 경로로 쓰므로 주소는 그대로 두고 그 자리로만 옮긴다
                  e.preventDefault()
                  document.getElementById(`help-${c.id}`)?.scrollIntoView?.({ behavior: 'smooth' })
                }}
              >
                {c.title[lang]}
              </a>
            </li>
          ))}
        </ul>
        {CONCEPTS.map((c) => (
          <ConceptBlock key={c.id} c={c} />
        ))}
      </section>
      <section className="block" aria-labelledby="help-faq">
        <div className="block-head">
          <h2 id="help-faq">{t('자주 묻는 것', 'Common questions')}</h2>
        </div>
        <div className="guide-list">
          {FAQS.map((f) => (
            <details key={f.id} className="fold">
              <summary>
                <span className="fold-title">{f.q[lang]}</span>
              </summary>
              <div className="fold-body">
                <p className="block-detail">{f.a[lang]}</p>
              </div>
            </details>
          ))}
        </div>
      </section>
      <section className="block" aria-labelledby="help-errors">
        <div className="block-head">
          <h2 id="help-errors">{t('오류가 났을 때 할 일', 'What to do about an error')}</h2>
        </div>
        <p className="block-detail">
          {t(
            '오류가 나면 그 자리에서 맞는 안내로 이어지므로 여기서 찾을 일은 드뭅니다. 코드로 직접 찾고 싶을 때 아래를 펼치세요.',
            'An error takes you straight to its own guide, so you rarely need to look here. Open a group below to find a guide by its code. The guides themselves are in Korean for now.',
          )}
        </p>
        <div className="guide-list">
          {KINDS.map((kind) => {
            const list = GUIDES.filter((g) => g.kind === kind && g.code !== 'UNKNOWN')
            return (
              <details className="fold" key={kind}>
                <summary>
                  <span className="fold-title">{t(KIND_TITLE[kind], KIND_TITLE_EN[kind])}</span>
                  <span className="dim">{t(`오류 ${list.length}개`, `${list.length} errors`)}</span>
                </summary>
                <div className="fold-body guide-list">
                  {list.map((g) => (
                    <details key={g.code} className="fold">
                      <summary>
                        <span className="fold-title">
                          <code>{g.code}</code>
                        </span>
                        <span className="dim">{g.cause}</span>
                      </summary>
                      <div className="fold-body">
                        <GuideBody guide={g} />
                      </div>
                    </details>
                  ))}
                </div>
              </details>
            )
          })}
        </div>
      </section>
    </div>
  )
}

interface StartState {
  /** null이면 확인하지 못했다. 그래도 안내는 그대로 보인다 */
  github: { connected: boolean; login?: string | null } | null
  ai: { connected: boolean; name?: string } | null
  /** 불러온 내 저장소 가운데 첫 번째. 없으면 null, 목록을 못 읽었으면 undefined */
  project: { id: string; title: string } | null | undefined
  prepared: boolean | null
  checked: boolean | null
}

/** 무엇 하나가 실패해도 나머지 단계는 보이도록 따로따로 읽는다 */
async function quiet<T>(fn: () => Promise<T> | undefined): Promise<T | null> {
  try {
    return (await fn()) ?? null
  } catch {
    return null
  }
}

async function loadStart(api: MergeGuardApi): Promise<StartState> {
  const [github, ai, projects, runs] = await Promise.all([
    quiet(() => api.getGithub?.()),
    quiet(() => api.getAi?.()),
    quiet(() => api.listProjects()),
    quiet(() => api.listRuns()),
  ])
  const mine = projects?.find((p) => !p.example && p.domain === 'custom') ?? null
  let prepared: boolean | null = null
  if (mine) {
    const [detail, rules] = await Promise.all([quiet(() => api.getProject(mine.id)), quiet(() => api.getRules(mine.id))])
    const src = detail?.adapterState?.source
    if (detail && rules) prepared = (src === 'human' || src === 'ai-approved') && rules.rules.some((r) => r.decision.status === 'adopted')
  }
  return {
    github: github ? { connected: github.connected, login: github.login } : null,
    ai: ai ? { connected: ai.connected, name: ai.title ?? ai.provider } : null,
    project: projects ? (mine ? { id: mine.id, title: mine.title } : null) : undefined,
    prepared,
    checked: mine && runs ? runs.some((r) => r.projectId === mine.id) : null,
  }
}

/** #/start: 처음 켰을 때 보이는 단계별 안내. 고정된 글이고 AI 없이 끝까지 따라갈 수 있다 */
export function StartGuideScreen() {
  const api = useApi()
  const t = useT()
  const [s, reload] = useAsync(() => loadStart(api), [api])
  const st: StartState = s.state === 'ready' ? s.data : { github: null, ai: null, project: undefined, prepared: null, checked: null }
  const loading = s.state === 'loading'
  const hasProject = !!st.project
  // 꼭 해야 하는 세 단계 가운데 지금 할 차례
  const now = !hasProject ? 3 : !st.prepared ? 4 : !st.checked ? 5 : 0
  const projectPath = st.project ? `/projects/${encodeURIComponent(st.project.id)}` : '/'
  const cls = (n: number, done: boolean) => (done ? 'is-done' : now === n ? 'is-now' : '')
  return (
    <div className="page start-guide">
      <h1>{t('처음 쓰는 방법', 'Getting started')}</h1>
      <p className="block-detail">
        {t(
          '직접 할 일은 저장소를 불러오고, 준비된 내용을 읽어 승인하고, 점검을 누르는 것입니다. GitHub 로그인과 AI 연결은 필요할 때만 하면 됩니다. AI를 연결하지 않아도 끝까지 쓸 수 있습니다.',
          'Your part is to import a repository, read and approve what was prepared, and press check. GitHub login and an AI connection are only needed in some cases. You can go all the way without an AI.',
        )}
      </p>
      <section className="block">
        <div className="block-head">
          <h2>{t('단계별 안내', 'Step by step')}</h2>
          <button className="btn btn-sm" onClick={reload} disabled={loading}>
            {loading ? t('확인하는 중…', 'Checking…') : t('상태 다시 확인', 'Refresh status')}
          </button>
        </div>
        <ol className="prep">
          <li className={st.github?.connected ? 'is-done' : ''}>
            <div className="prep-head">
              <strong>{t('1. GitHub 로그인', '1. GitHub login')}</strong>
              <Badge tone="info">{t('필요할 때만', 'Only if needed')}</Badge>
              {st.github?.connected && <Badge tone="ok">{st.github.login ? t(`${st.github.login}로 로그인됨`, `Logged in as ${st.github.login}`) : t('로그인됨', 'Logged in')}</Badge>}
              {st.github && !st.github.connected && <span className="dim">{t('로그인 안 함', 'Not logged in')}</span>}
              {!loading && !st.github && <span className="dim">{t('상태를 확인하지 못했습니다', 'Could not check the status')}</span>}
            </div>
            <p className="dim">
              {t(
                '비공개 저장소를 불러올 때만 필요합니다. 공개 저장소만 쓴다면 건너뛰세요. 비밀번호나 토큰은 이 화면에 넣지 않습니다.',
                'Needed only to import a private repository. Skip it if you only use public ones. You never type a password or token into this screen.',
              )}
            </p>
            {!st.github?.connected && (
              <p>
                <a className="btn" href={href('/settings')}>
                  {t('GitHub 로그인하기', 'Log in to GitHub')}
                </a>
              </p>
            )}
          </li>
          <li className={st.ai?.connected ? 'is-done' : ''}>
            <div className="prep-head">
              <strong>{t('2. AI 연결', '2. Connect an AI')}</strong>
              <Badge tone="info">{t('없어도 됩니다', 'Optional')}</Badge>
              {st.ai?.connected && <Badge tone="ok">{st.ai.name ? t(`${st.ai.name} 연결됨`, `${st.ai.name} connected`) : t('연결됨', 'Connected')}</Badge>}
              {st.ai && !st.ai.connected && <span className="dim">{t('AI 없이 쓰는 중', 'Using without AI')}</span>}
              {!loading && !st.ai && <span className="dim">{t('상태를 확인하지 못했습니다', 'Could not check the status')}</span>}
            </div>
            <p className="dim">
              {t(
                '연결하면 연결 파일 초안, 규칙 후보, 시험 입력을 AI가 써 줍니다. 계정이나 키가 없어도 버튼 하나로 이 PC에 무료 모델을 설치해 쓸 수 있습니다(zstd가 없는 리눅스와 소스 폴더에서 켠 서버에서는 Ollama를 먼저 직접 설치해 켜 둡니다). 연결하지 않거나 AI가 답하지 못해도 직접 쓰기와 "시험 상황 자동으로 만들기"로 같은 일을 할 수 있습니다.',
                'Once connected, an AI drafts the connection file, rule candidates and test inputs. With no account or key you can still install a free model on this computer with one button (on Linux without zstd, or when the server was started from the source folder, install and start Ollama yourself first). Without a connection, or when the AI cannot answer, you can do the same work by writing it yourself and with "시험 상황 자동으로 만들기" (build test situations automatically).',
              )}
            </p>
            {!st.ai?.connected && (
              <p>
                <a className="btn" href={href('/settings')}>
                  {t('AI 연결하기', 'Connect an AI')}
                </a>
              </p>
            )}
          </li>
          <li className={cls(3, hasProject)}>
            <div className="prep-head">
              <strong>{t('3. 저장소 불러오기', '3. Import a repository')}</strong>
              {hasProject && <Badge tone="ok">{st.project!.title}</Badge>}
              {now === 3 && !loading && <Badge tone="warn">{t('지금 할 차례', 'Your next step')}</Badge>}
            </div>
            <p className="dim">
              {t(
                'GitHub 저장소 주소를 넣으면 이 PC로 받아 등록합니다. 저장소를 바꾸거나 어디로 올리지 않습니다.',
                'Enter a GitHub repository address and it is cloned to this computer and registered. The repository is never changed or pushed anywhere.',
              )}
            </p>
            {!hasProject && (
              <p>
                <a className="btn btn-primary" href={href('/')}>
                  {t('저장소 불러오러 가기', 'Go import a repository')}
                </a>
              </p>
            )}
          </li>
          <li className={cls(4, !!st.prepared)}>
            <div className="prep-head">
              <strong>{t('4. 연결 파일과 규칙 승인', '4. Approve the connection file and rules')}</strong>
              {st.prepared && <Badge tone="ok">{t('승인함', 'Approved')}</Badge>}
              {now === 4 && <Badge tone="warn">{t('지금 할 차례', 'Your next step')}</Badge>}
            </div>
            <p className="dim">
              {t(
                '어떤 요청을 보내고 무엇을 지켜야 하는지 정하는 단계입니다. AI가 쓴 초안과 규칙 후보는 사람이 읽고 승인해야 쓰입니다. AI가 없으면 프로젝트 화면의 양식에서 소스에서 찾은 주소를 골라 넣습니다.',
                'This step decides which requests are sent and what must stay true. Drafts and rule candidates written by an AI are used only after a person reads and approves them. Without an AI, you fill in the file shown on the project screen yourself.',
              )}{' '}
              <a href={href('/help')}>{t('연결 파일과 규칙이 무엇인지 보기', 'What the connection file and rules are')}</a>
            </p>
            {hasProject && !st.prepared && (
              <p>
                <a className="btn btn-primary" href={href(projectPath)}>
                  {t('프로젝트 화면에서 준비하기', 'Prepare on the project screen')}
                </a>
              </p>
            )}
          </li>
          <li className={cls(5, !!st.checked)}>
            <div className="prep-head">
              <strong>{t('5. 첫 점검', '5. First check')}</strong>
              {st.checked && <Badge tone="ok">{t('점검해 봄', 'Checked once')}</Badge>}
              {now === 5 && <Badge tone="warn">{t('지금 할 차례', 'Your next step')}</Badge>}
            </div>
            <p className="dim">
              {t(
                '두 브랜치를 고르고 점검을 누르면 합치기 전, 각 브랜치, 합친 뒤를 같은 입력으로 돌려 규칙이 깨지는지 봅니다. 처음에는 몇 분 걸립니다.',
                'Pick two branches and press check. The version before the merge, each branch and the merged result run with the same input to see whether a rule breaks. The first run takes a few minutes.',
              )}
            </p>
            {hasProject && st.prepared && !st.checked && (
              <p>
                <a className="btn btn-primary" href={href(`/new?project=${encodeURIComponent(st.project!.id)}`)}>
                  {t('첫 점검 하러 가기', 'Go to your first check')}
                </a>
              </p>
            )}
          </li>
        </ol>
      </section>
      <p className="guide-foot">
        <a href={href('/')} onClick={markStartSeen}>
          {t('안내 닫고 첫 화면으로', 'Close the guide')}
        </a>
        <a href={href('/examples')}>{t('예제로 먼저 써 보기', 'Try an example first')}</a>
        <a href={href('/howto')}>{t('영상으로 보는 사용법', 'How-to videos')}</a>
        <a href={href('/help')}>{t('도움말: 개념 설명과 오류 안내', 'Help: concepts and error guides')}</a>
      </p>
    </div>
  )
}
