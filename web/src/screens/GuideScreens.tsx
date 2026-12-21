import { ErrorGuide, GuideBody } from '../components/Guide'
import { Badge } from '../components/ui'
import { GUIDES, KIND_TITLE, markStartSeen, type Guide } from '../guides/guides'
import { useApi, useAsync } from '../hooks'
import { href } from '../router'
import type { MergeGuardApi } from '../api/client'

/** #/help/errors/<코드>: 오류 하나의 원인, 할 일, 바로 가기 */
export function ErrorGuideScreen({ code, params }: { code: string; params: URLSearchParams }) {
  const from = params.get('from')
  return (
    <div className="page">
      <div className="crumbs">
        <a href={href('/help')}>도움말</a>
        <span aria-hidden>/</span>
        <span>오류 안내</span>
      </div>
      <h1>문제가 생겼을 때 할 일</h1>
      <ErrorGuide code={code} from={from} />
      <p className="guide-foot">
        {from && <a href={href(from)}>오류가 난 화면으로 돌아가기</a>}
        <a href={href('/help')}>다른 오류 안내 보기</a>
        <a href={href('/start')}>처음 쓰는 방법 보기</a>
      </p>
    </div>
  )
}

const KINDS: Guide['kind'][] = ['start', 'api', 'run', 'web']

/** #/help: 오류 안내 전체 목록 */
export function HelpScreen() {
  return (
    <div className="page">
      <h1>도움말</h1>
      <p className="block-detail">
        처음이라면 <a href={href('/start')}>처음 쓰는 방법</a>부터 보세요. 아래는 MergeGuard가 낼 수 있는 오류마다 왜 생기는지와 할 일을 적은 것입니다. 오류가 나면 그 자리에서 맞는
        안내로 이어집니다.
      </p>
      {KINDS.map((kind) => {
        const list = GUIDES.filter((g) => g.kind === kind && g.code !== 'UNKNOWN')
        return (
          <section className="block" key={kind}>
            <div className="block-head">
              <h2>{KIND_TITLE[kind]}</h2>
              <span className="dim">{list.length}개</span>
            </div>
            <div className="guide-list">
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
          </section>
        )
      })}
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
      <h1>처음 쓰는 방법</h1>
      <p className="block-detail">
        직접 할 일은 저장소를 불러오고, 준비된 내용을 읽어 승인하고, 점검을 누르는 것입니다. GitHub 로그인과 AI 연결은 필요할 때만 하면 됩니다. AI를 연결하지 않아도 끝까지 쓸 수 있습니다.
      </p>
      <section className="block">
        <div className="block-head">
          <h2>단계별 안내</h2>
          <button className="btn btn-sm" onClick={reload} disabled={loading}>
            {loading ? '확인하는 중…' : '상태 다시 확인'}
          </button>
        </div>
        <ol className="prep">
          <li className={st.github?.connected ? 'is-done' : ''}>
            <div className="prep-head">
              <strong>1. GitHub 로그인</strong>
              <Badge tone="info">필요할 때만</Badge>
              {st.github?.connected && <Badge tone="ok">{st.github.login ? `${st.github.login}로 로그인됨` : '로그인됨'}</Badge>}
              {st.github && !st.github.connected && <span className="dim">로그인 안 함</span>}
              {!loading && !st.github && <span className="dim">상태를 확인하지 못했습니다</span>}
            </div>
            <p className="dim">비공개 저장소를 불러올 때만 필요합니다. 공개 저장소만 쓴다면 건너뛰세요. 비밀번호나 토큰은 이 화면에 넣지 않습니다.</p>
            {!st.github?.connected && (
              <p>
                <a className="btn" href={href('/settings')}>
                  GitHub 로그인하기
                </a>
              </p>
            )}
          </li>
          <li className={st.ai?.connected ? 'is-done' : ''}>
            <div className="prep-head">
              <strong>2. AI 연결</strong>
              <Badge tone="info">없어도 됩니다</Badge>
              {st.ai?.connected && <Badge tone="ok">{st.ai.name ? `${st.ai.name} 연결됨` : '연결됨'}</Badge>}
              {st.ai && !st.ai.connected && <span className="dim">AI 없이 쓰는 중</span>}
              {!loading && !st.ai && <span className="dim">상태를 확인하지 못했습니다</span>}
            </div>
            <p className="dim">
              연결하면 연결 파일 초안, 규칙 후보, 시험 입력을 AI가 써 줍니다. 계정이나 키가 없어도 버튼 하나로 이 PC에 무료 모델을 설치해 쓸 수 있습니다(zstd가 없는 리눅스와 소스 폴더에서 켠 서버에서는 Ollama를 먼저 직접 설치해 켜 둡니다). 연결하지 않거나 AI가 답하지 못해도 직접 쓰기와 "시험 상황 자동으로
              만들기"로 같은 일을 할 수 있습니다.
            </p>
            {!st.ai?.connected && (
              <p>
                <a className="btn" href={href('/settings')}>
                  AI 연결하기
                </a>
              </p>
            )}
          </li>
          <li className={cls(3, hasProject)}>
            <div className="prep-head">
              <strong>3. 저장소 불러오기</strong>
              {hasProject && <Badge tone="ok">{st.project!.title}</Badge>}
              {now === 3 && !loading && <Badge tone="warn">지금 할 차례</Badge>}
            </div>
            <p className="dim">GitHub 저장소 주소를 넣으면 이 PC로 받아 등록합니다. 저장소를 바꾸거나 어디로 올리지 않습니다.</p>
            {!hasProject && (
              <p>
                <a className="btn btn-primary" href={href('/')}>
                  저장소 불러오러 가기
                </a>
              </p>
            )}
          </li>
          <li className={cls(4, !!st.prepared)}>
            <div className="prep-head">
              <strong>4. 연결 파일과 규칙 승인</strong>
              {st.prepared && <Badge tone="ok">승인함</Badge>}
              {now === 4 && <Badge tone="warn">지금 할 차례</Badge>}
            </div>
            <p className="dim">
              어떤 요청을 보내고 무엇을 지켜야 하는지 정하는 단계입니다. AI가 쓴 초안과 규칙 후보는 사람이 읽고 승인해야 쓰입니다. AI가 없으면 프로젝트 화면에 나온 파일을 직접 채웁니다.
            </p>
            {hasProject && !st.prepared && (
              <p>
                <a className="btn btn-primary" href={href(projectPath)}>
                  프로젝트 화면에서 준비하기
                </a>
              </p>
            )}
          </li>
          <li className={cls(5, !!st.checked)}>
            <div className="prep-head">
              <strong>5. 첫 점검</strong>
              {st.checked && <Badge tone="ok">점검해 봄</Badge>}
              {now === 5 && <Badge tone="warn">지금 할 차례</Badge>}
            </div>
            <p className="dim">두 브랜치를 고르고 점검을 누르면 합치기 전, 각 브랜치, 합친 뒤를 같은 입력으로 돌려 규칙이 깨지는지 봅니다. 처음에는 몇 분 걸립니다.</p>
            {hasProject && st.prepared && !st.checked && (
              <p>
                <a className="btn btn-primary" href={href(`/new?project=${encodeURIComponent(st.project!.id)}`)}>
                  첫 점검 하러 가기
                </a>
              </p>
            )}
          </li>
        </ol>
      </section>
      <p className="guide-foot">
        <a href={href('/')} onClick={markStartSeen}>
          안내 닫고 첫 화면으로
        </a>
        <a href={href('/examples')}>예제로 먼저 써 보기</a>
        <a href={href('/help')}>오류가 났을 때 할 일</a>
      </p>
    </div>
  )
}
