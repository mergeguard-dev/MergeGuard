import { useState } from 'react'
import type { Analysis, Project, RunDetail, RunSummary } from '../api/types'
import { MergeRail } from '../components/MergeRail'
import { Badge, Branch, Empty, ErrorBox, Fold, GhostGraph, Loading, StatusIcon } from '../components/ui'
import { useApi, useAsync } from '../hooks'
import { formatMs, formatTime } from '../model/labels'
import { fixState, listVerdict, storyOf, type FixState } from '../model/story'
import { href, navigate } from '../router'
import { RegisterHelp } from './ProjectScreen'

type Filter = 'all' | 'bad' | 'ok' | 'other'
const FILTERS: [Filter, string][] = [
  ['all', '전체'],
  ['bad', '규칙 위반'],
  ['ok', '문제 없음'],
  ['other', '판단 못 함'],
]

/**
 * 첫 화면: 내 저장소를 불러와 점검을 시작하고, 지난 점검을 다시 연다.
 * examples면 써 보기용 예제만 보여 준다(#/examples). 첫 화면에는 예제와 그 기록이 나오지 않는다.
 */
export function RunList({ examples = false }: { examples?: boolean }) {
  const api = useApi()
  const [projects, reloadProjects] = useAsync(() => api.listProjects(), [api])
  const [runs, reload] = useAsync(() => api.listRuns(), [api])
  const [analyses] = useAsync(() => api.listAnalyses(), [api])
  const allProjects = projects.state === 'ready' ? projects.data : []
  // 예제 표시를 주지 않는 서버나 저장된 기록 보기에서는 나누지 않고 전부 보여 준다
  const split = allProjects.some((p) => p.example !== undefined)
  const exampleIds = new Set(allProjects.filter((p) => p.example).map((p) => p.id))
  const inView = (projectId: string | null) => !split || exampleIds.has(projectId ?? '') === examples
  const list = runs.state === 'ready' && projects.state !== 'loading' ? runs.data.filter((r) => inView(r.projectId)) : []
  const rechecks = list.filter((r) => r.kind === 'fixed-recheck' && r.status === 'done' && r.outcome === 'VIOLATION')
  // 목록 요약에는 수정본 결과가 없어 재검증 기록만 상세를 읽는다
  const [fixes] = useAsync(() => loadFixes(api.getRun, rechecks), [api, rechecks.map((r) => r.runId).join(',')])
  const fixOf = fixes.state === 'ready' ? fixes.data : {}
  const ai = analyses.state === 'ready' ? analyses.data : null

  const latest = [...list].sort((x, y) => (y.startedAt ?? y.createdAt ?? '').localeCompare(x.startedAt ?? x.createdAt ?? ''))[0]
  const [latestRun] = useAsync(() => (latest ? api.getRun(latest.runId) : Promise.resolve(null)), [api, latest?.runId, latest?.status])
  const projectList = allProjects.filter((p) => inView(p.id))
  const canImport = !examples && split && api.mode === 'http' && !!api.importRepo
  const startHref = examples && projectList[0] ? `/new?project=${projectList[0].id}` : '/new'

  return (
    <div className="page">
      <div className="page-head">
        {examples ? (
          <div>
            <div className="crumbs">
              <a href={href('/')}>내 저장소</a>
              <span aria-hidden>/</span>
              <span>예제</span>
            </div>
            <h1>예제로 써 보기</h1>
            <p className="lead">MergeGuard에 들어 있는 실험 저장소입니다. 내 저장소를 연결하기 전에 점검이 어떻게 흘러가는지 볼 수 있습니다.</p>
          </div>
        ) : (
          <div>
            <h1>합치기 전에, 합친 뒤를 먼저 확인하세요</h1>
            <p className="lead">두 브랜치를 실제로 합쳐서 같은 입력으로 돌려 보고, Git과 테스트가 놓친 기능 충돌을 찾습니다.</p>
          </div>
        )}
        <div className="head-actions">
          {(examples || !split || projectList.length > 0) && (
            <a className="btn btn-primary" href={href(startHref)}>
              병합 전 점검
            </a>
          )}
          {split && !examples && (
            <a className="btn" href={href('/examples')}>
              예제로 써 보기
            </a>
          )}
        </div>
      </div>

      <div className="home-top">
        <section className="block">
          <div className="block-head">
            <h2>최근 점검</h2>
            {latestRun.state === 'ready' && latestRun.data && (
              <span className="dim small">
                {projectList.find((p) => p.id === latestRun.data?.projectId)?.title ?? (latestRun.data.projectId ? `${latestRun.data.projectId} (등록 안 됨)` : '')} {formatTime(latestRun.data.startedAt ?? latestRun.data.createdAt)}
              </span>
            )}
          </div>
          {runs.state === 'error' ? (
            <ErrorBox error={runs.error} onRetry={reload} />
          ) : runs.state === 'loading' || (latest && latestRun.state === 'loading') ? (
            <Loading what="최근 점검을 불러오는 중" />
          ) : latestRun.state === 'ready' && latestRun.data ? (
            <Latest run={latestRun.data} />
          ) : (
            <div className="latest-empty">
              <GhostGraph />
              <strong>아직 점검한 적이 없습니다</strong>
              <span className="dim">
                {split && !examples && projectList.length === 0 ? (
                  <>GitHub 저장소를 불러와 두 브랜치를 점검하면 합친 결과가 여기에 그려집니다.</>
                ) : (
                  <>
                    두 브랜치를 골라 <a href={href(startHref)}>첫 점검을 시작</a>하면 합친 결과가 여기에 그려집니다.
                  </>
                )}
              </span>
            </div>
          )}
        </section>

        <section className="block">
          <h2>{examples ? '예제 저장소' : split ? '내 저장소' : '프로젝트'}</h2>
          {canImport && <ImportForm />}
          {projects.state === 'loading' && <Loading what="프로젝트를 불러오는 중" />}
          {projects.state === 'error' && <ErrorBox error={projects.error} onRetry={reloadProjects} />}
          {projects.state === 'ready' && (
            <ul className="projects flush">
              {projectList.map((p) => (
                <ProjectCard key={p.id} p={p} runs={list.filter((r) => r.projectId === p.id)} fixOf={fixOf} live={api.mode === 'http'} />
              ))}
            </ul>
          )}
          {projects.state === 'ready' && split && !examples && projectList.length === 0 && (
            <p className="hint import-empty">아직 불러온 저장소가 없습니다. Spring Boot 저장소(Gradle 또는 Maven)면 됩니다.</p>
          )}
          {!examples && (
            <div className="side-fold">
              <Fold title={split ? '이 PC에 있는 저장소 등록' : '프로젝트 추가'}>
                <RegisterHelp supported={ai !== null} />
              </Fold>
            </div>
          )}
        </section>
      </div>

      {ai && ai.filter((a) => inView(a.projectId ?? null)).length > 0 && <AnalysisList list={ai.filter((a) => inView(a.projectId ?? null))} />}

      {runs.state === 'ready' && list.length > 0 && (
        <section className="block">
          <History runs={list} fixOf={fixOf} projects={allProjects} known={projects.state === 'ready' && api.mode === 'http'} />
        </section>
      )}
    </div>
  )
}

/** 가장 최근 점검을 병합 그림으로 보여 준다. 문장과 그림은 그 점검의 기록에서 만든다. */
function Latest({ run }: { run: RunDetail }) {
  const s = storyOf(run)
  return (
    <a className="latest" href={href(`/runs/${run.runId}`)}>
      <MergeRail run={run} compact />
      <span className="latest-verdict">
        <Badge tone={s.tone}>{s.word}</Badge>
        <strong>{s.headline}</strong>
        <span className="latest-go">결과 보기</span>
      </span>
    </a>
  )
}

/** GitHub 저장소 주소를 넣어 이 PC로 받아 오고 등록한다. 끝나면 그 프로젝트의 준비 상태 화면으로 간다. */
function ImportForm() {
  const api = useApi()
  const [url, setUrl] = useState('')
  const [busy, setBusy] = useState(false)
  const [err, setErr] = useState<Error | null>(null)
  const run = () => {
    if (busy || !url.trim() || !api.importRepo) return
    setBusy(true)
    setErr(null)
    api
      .importRepo(url.trim())
      .then((r) => navigate(`/projects/${r.id}`), (e: Error) => setErr(e))
      .finally(() => setBusy(false))
  }
  return (
    <form
      className="import"
      onSubmit={(e) => {
        e.preventDefault()
        run()
      }}
    >
      <label htmlFor="f-import">GitHub 저장소 주소</label>
      <div className="import-row">
        <input id="f-import" type="text" inputMode="url" autoComplete="off" spellCheck={false} placeholder="https://github.com/소유자/저장소" value={url} onChange={(e) => setUrl(e.target.value)} disabled={busy} />
        <button type="submit" className="btn btn-primary" disabled={busy || !url.trim()} aria-busy={busy}>
          {busy ? (
            <>
              <span className="spinner" aria-hidden /> 받는 중…
            </>
          ) : (
            '불러오기'
          )}
        </button>
      </div>
      <p className="hint">이 PC로 받아 와 등록합니다. 저장소를 바꾸거나 어디로 올리지 않습니다. 비공개 저장소는 이 PC의 git에 로그인되어 있어야 받을 수 있습니다.</p>
      {err && <ErrorBox error={err} title="불러오지 못했습니다" />}
    </form>
  )
}

async function loadFixes(get: (id: string) => Promise<RunDetail>, list: RunSummary[]) {
  const out: Record<string, FixState> = {}
  await Promise.all(list.map((r) => get(r.runId).then((d) => void (out[r.runId] = fixState(d)), () => undefined)))
  return out
}

/** 저장소 폴더가 없는 프로젝트를 다시 쓰려면 무엇을 하면 되는지 */
function howToEnable(p: Project) {
  const lab = p.domain === 'notice' ? 'notice' : p.domain === 'booking' ? 'booking' : null
  if (lab) {
    return (
      <>
        실험 저장소를 만들면 쓸 수 있습니다. MergeGuard 폴더에서 <code>lab/build-{lab}-lab.sh ../MergeGuard-lab/{lab}-lab</code>
      </>
    )
  }
  return (
    <>
      저장소 폴더를 옮겼다면 그 폴더에서 <code>mergeguard register {p.id}</code>로 다시 등록합니다.
    </>
  )
}

function ProjectCard({ p, runs, fixOf, live }: { p: Project; runs: RunSummary[]; fixOf: Record<string, FixState>; live: boolean }) {
  const latest = runs[0]
  const v = latest && listVerdict(latest, fixOf[latest.runId])
  // 오래된 점검이 왼쪽에 오도록 최근 여덟 번을 뒤집는다
  const trail = runs.slice(0, 8).reverse()
  return (
    <li className="project-card">
      <a className="pc-title" href={href(`/projects/${p.id}`)}>
        {p.title}
      </a>
      {p.available ? (
        <a className="btn btn-sm pc-go" href={href(`/new?project=${p.id}`)}>
          점검 시작
        </a>
      ) : (
        <span className="pc-off">{live ? '지금은 점검할 수 없음' : '기록만 보기'}</span>
      )}
      {latest && v ? (
        <a className="pc-last" href={href(`/runs/${latest.runId}`)}>
          <Badge tone={v.tone} size="sm">
            {v.word}
          </Badge>
          <span className="dim">{formatTime(latest.startedAt ?? latest.createdAt)}</span>
        </a>
      ) : (
        <span className="pc-last dim">{p.available ? '아직 점검한 적이 없습니다' : '저장소 폴더를 찾을 수 없습니다'}</span>
      )}
      {!p.available && live && <span className="pc-how">{howToEnable(p)}</span>}
      {trail.length > 1 && (
        <div className="pc-trail">
          <span>최근 {trail.length}번</span>
          {trail.map((r) => {
            const t = listVerdict(r, fixOf[r.runId])
            return (
              <a key={r.runId} href={href(`/runs/${r.runId}`)} title={`${formatTime(r.startedAt ?? r.createdAt)} ${t.word}`} aria-label={`${formatTime(r.startedAt ?? r.createdAt)} ${t.word}`}>
                <StatusIcon tone={t.tone} />
              </a>
            )
          })}
        </div>
      )}
    </li>
  )
}

const ANALYSIS_STATUS = {
  requested: { tone: 'busy', label: 'Claude Code 실행 대기' },
  in_progress: { tone: 'busy', label: '분석 중' },
  done: { tone: 'info', label: '분석 완료' },
  failed: { tone: 'bad', label: '분석 실패' },
} as const

function AnalysisList({ list }: { list: Analysis[] }) {
  return (
    <section className="block">
      <h2>Claude 변경 분석</h2>
      <ul className="history flush">
        {list.slice(0, 5).map((a) => {
          const s = ANALYSIS_STATUS[a.status] ?? ANALYSIS_STATUS.requested
          const waiting = a.proposals.filter((p) => p.decision.status === 'pending' && p.check.status === 'valid' && !p.supersededBy).length
          return (
            <li key={a.id}>
              <a className="hist-row" href={href(`/analyses/${a.id}`)}>
                <Badge tone={s.tone}>{s.label}</Badge>
                <span className="hist-branches">
                  <Branch side="A" name={a.refs.a} />
                  <Branch side="B" name={a.refs.b} />
                </span>
                <span className="hist-case">{a.status === 'done' ? (waiting ? `검토할 제안 ${waiting}개` : `제안 ${a.proposals.length}개, 검토 끝`) : ''}</span>
                <span className="hist-time">{formatTime(a.createdAt)}</span>
              </a>
            </li>
          )
        })}
      </ul>
    </section>
  )
}

/** 재실행과 수정본 재검증은 원래 점검 아래에 묶는다 */
function History({ runs, fixOf, projects, known }: { runs: RunSummary[]; fixOf: Record<string, FixState>; projects: Project[]; known: boolean }) {
  const [filter, setFilter] = useState<Filter>('all')
  const kind = (r: RunSummary): Filter => {
    const t = listVerdict(r, fixOf[r.runId])
    return r.status !== 'done' ? 'other' : t.tone === 'bad' ? 'bad' : t.tone === 'ok' ? 'ok' : 'other'
  }
  const ids = new Set(runs.map((r) => r.runId))
  const children = (id: string) => runs.filter((r) => r.parentRunId === id)
  const roots = runs.filter((r) => !r.parentRunId || !ids.has(r.parentRunId))
  const shown = filter === 'all' ? roots : runs.filter((r) => kind(r) === filter)
  // 이 서버에 등록되지 않은 프로젝트의 기록(다른 곳에서 가져온 이력)은 그렇다고 적는다
  const title = (id: string | null) => projects.find((p) => p.id === id)?.title ?? (id ? (known ? `${id} (등록 안 됨)` : id) : '')
  const orphans = known ? [...new Set(runs.map((r) => r.projectId).filter((id): id is string => !!id && !projects.some((p) => p.id === id)))] : []
  return (
    <>
      <div className="block-head">
        <h2>점검 이력</h2>
        <div className="seg" role="group" aria-label="결과로 거르기">
          {FILTERS.map(([k, l]) => (
            <button key={k} className={filter === k ? 'active' : ''} aria-pressed={filter === k} onClick={() => setFilter(k)}>
              {l} <span className="num">{k === 'all' ? runs.length : runs.filter((r) => kind(r) === k).length}</span>
            </button>
          ))}
        </div>
      </div>
      {orphans.length > 0 && (
        <p className="hint">
          {orphans.join(', ')}의 기록은 이 서버에 등록되지 않은 프로젝트의 것입니다. 결과는 볼 수 있지만 다시 점검하려면 그 저장소를 등록해야 합니다.
        </p>
      )}
      {shown.length === 0 ? (
        <Empty title="이 결과에 해당하는 점검이 없습니다" />
      ) : (
        <ul className="history flush">
          {shown.map((r) => (
            <li key={r.runId}>
              <HistoryRow r={r} fix={fixOf[r.runId]} project={title(r.projectId)} />
              {filter === 'all' && children(r.runId).map((c) => <HistoryRow key={c.runId} r={c} fix={fixOf[c.runId]} project="" child />)}
            </li>
          ))}
        </ul>
      )}
    </>
  )
}

function HistoryRow({ r, fix, project, child }: { r: RunSummary; fix?: FixState; project: string; child?: boolean }) {
  const v = listVerdict(r, fix)
  return (
    <a className={`hist-row ${child ? 'is-child' : ''}`} href={href(`/runs/${r.runId}`)} title={r.runId}>
      <Badge tone={v.tone}>{v.word}</Badge>
      <span className="hist-branches">
        {child ? (
          <>
            <span>{r.kind === 'fixed-recheck' ? '수정본 재검증' : '같은 조건 재실행'}</span>
            {r.refs.fixed && <Branch side="FIXED" name={r.refs.fixed} />}
          </>
        ) : (
          <>
            <Branch side="A" name={r.refs.a} />
            <Branch side="B" name={r.refs.b} />
          </>
        )}
      </span>
      <span className="hist-case">
        {child ? '' : r.caseId}
        {!child && project && <span className="dim">{project}</span>}
      </span>
      <span className="hist-time">
        {formatTime(r.startedAt ?? r.createdAt)}
        <span className="dim">{formatMs(r.durationMs)}</span>
      </span>
    </a>
  )
}

export function OutcomeBadge({ run, size }: { run: Pick<RunSummary, 'status' | 'outcome'> & Partial<RunSummary>; size?: 'sm' | 'md' | 'lg' }) {
  const v = listVerdict(run as RunSummary)
  return (
    <Badge tone={v.tone} size={size}>
      {v.word}
    </Badge>
  )
}
