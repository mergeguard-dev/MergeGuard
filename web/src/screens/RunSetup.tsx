import { useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import type { BookingInput, Project, RunDetail, RunSummary } from '../api/types'
import { BranchPicker } from '../components/BranchPicker'
import { Timeline } from '../components/Timeline'
import { ActionButton, Badge, Empty, ErrorBox, IdChips, KV, Loading, Mono } from '../components/ui'
import { useApi, useAsync } from '../hooks'
import { REQUEST_KO, describeBookingInput, isBookingInput } from '../model/booking'
import { isCustomInput, tablesOf } from '../model/custom'
import { formatMs, formatTime } from '../model/labels'
import { isNoticeInput, summarizeNotice } from '../model/notice'
import { quickValidate } from '../model/validate'
import { href, navigate } from '../router'
import { DataTables } from './custom'

/**
 * 병합 전 점검. 위에서 아래로 한 번 읽으면 끝나게 한다: 합칠 브랜치, 시험할 상황, 시작 단추.
 * 브랜치와 상황에는 기본값을 넣어 두어서 그대로 시작할 수 있고, 막힌 이유는 해당 칸 바로 아래에 적는다.
 */
import { AI_DOWN, rememberError } from '../guides/guides'

export function RunSetup({ params }: { params: URLSearchParams }) {
  const api = useApi()
  const fromId = params.get('from')
  const recheck = params.get('recheck') === '1'
  const [projects, reloadProjects] = useAsync(() => api.listProjects(), [api])
  const [runs] = useAsync(() => api.listRuns(), [api])
  const [examples] = useAsync(() => api.listExamples(), [api])
  const [from] = useAsync<RunDetail | null>(() => (fromId ? api.getRun(fromId) : Promise.resolve(null)), [api, fromId])

  const [projectId, setProjectId] = useState(params.get('project') ?? '')
  const [a, setA] = useState(params.get('a') ?? '')
  const [b, setB] = useState(params.get('b') ?? '')
  const [fixed, setFixed] = useState('')
  const [sourceLabel, setSourceLabel] = useState('')
  const [text, setText] = useState('')
  const [submitErr, setSubmitErr] = useState<Error | null>(null)
  // 한 번에 함께 돌릴 입력. 비어 있으면 위에서 고른 입력 하나로 점검한다
  const [basket, setBasket] = useState<Picked[]>([])
  const [basketNote, setBasketNote] = useState<string[]>([])
  // 프로젝트에 저장해 둔 "늘 돌릴 상황"
  const [saved, reloadSaved] = useAsync(() => (projectId && api.listSavedInputs ? api.listSavedInputs(projectId).catch(() => []) : Promise.resolve([])), [api, projectId])
  const savedList = saved.state === 'ready' ? saved.data : []
  const [analyses] = useAsync(() => api.listAnalyses().catch(() => null), [api])
  const [ai] = useAsync(() => (api.getAi ? api.getAi().catch(() => null) : Promise.resolve(null)), [api])
  const aiStatus = ai.state === 'ready' ? ai.data : null
  const [detail] = useAsync(() => (projectId ? api.getProject(projectId).catch(() => null) : Promise.resolve(null)), [api, projectId])
  const aiReady = analyses.state === 'ready' && analyses.data !== null

  const everyProject = projects.state === 'ready' ? projects.data : []
  const project: Project | undefined = everyProject.find((p) => p.id === projectId)
  // 내 저장소를 점검할 때는 예제를, 예제를 볼 때는 내 저장소를 고르는 목록에 섞지 않는다. 고른 것이 없으면 내 저장소 쪽이다
  const projectList = everyProject.filter((p) => !!p.example === !!project?.example)
  const runList = runs.state === 'ready' ? runs.data : []
  const projectRuns = useMemo(() => runList.filter((r) => r.projectId === projectId), [runList, projectId])

  // 첫 프로젝트 / 이전 실행 값으로 채우기
  useEffect(() => {
    if (!projectId && projectList.length) setProjectId(projectList[0].id)
  }, [projectList, projectId])
  useEffect(() => {
    if (from.state !== 'ready' || !from.data) return
    const r = from.data
    if (r.projectId) setProjectId(r.projectId)
    setA(r.refs.a ?? '')
    setB(r.refs.b ?? '')
    api.getInputText(r.runId).then((t) => {
      setText(pretty(t))
      setSourceLabel(`run:${r.runId}`)
    })
  }, [from, api])
  // 브랜치 기본값: 서버가 권하는 두 브랜치, 없으면 마지막으로 끝까지 실행한 두 브랜치, 그것도 없으면 feature/ 로 시작하는 처음 두 개
  useEffect(() => {
    if (!project || a || b || fromId || runs.state === 'loading') return
    const last = projectRuns.find((r) => r.kind === 'run' && r.status === 'done' && r.outcome !== 'TEXT_CONFLICT' && project.branches.includes(r.refs.a ?? '') && project.branches.includes(r.refs.b ?? ''))
    const br = project.branches.filter((x) => x.startsWith('feature/'))
    const hint = project.suggested
    if (hint && project.branches.includes(hint.a) && project.branches.includes(hint.b)) {
      setA(hint.a)
      setB(hint.b)
    } else if (last?.refs.a && last.refs.b) {
      setA(last.refs.a)
      setB(last.refs.b)
    } else if (br.length >= 2) {
      setA(br[0])
      setB(br[1])
    }
  }, [project, a, b, fromId, runs.state, projectRuns])
  useEffect(() => {
    if (recheck && project && !fixed) {
      const f = project.branches.find((x) => x.startsWith('fix/'))
      if (f) setFixed(f)
    }
  }, [recheck, project, fixed])

  const exampleList = examples.state === 'ready' && project ? examples.data.filter((e) => e.name.startsWith(project.domain)) : []
  const projectExample = project?.domain === 'custom' && detail.state === 'ready' ? detail.data?.exampleInput : undefined
  const loadExample = async (name: string, load: () => Promise<unknown>) => {
    // 고른 표시는 바로 바꾸고 내용은 읽히는 대로 채운다
    setSourceLabel(`example:${name}`)
    setText(JSON.stringify(await load(), null, 2))
  }
  const pickProjectExample = () => {
    setText(JSON.stringify(projectExample, null, 2))
    setSourceLabel('project-example')
  }
  // 상황 기본값: 프로젝트마다 한 번, 첫 예시를 골라 둔다. 사용자가 지운 뒤에는 다시 채우지 않는다
  const autoPicked = useRef<string | null>(null)
  useEffect(() => {
    if (fromId || !project || text || autoPicked.current === project.id) return
    if (examples.state !== 'ready' || (project.domain === 'custom' && detail.state === 'loading')) return
    // 기능 충돌이 드러나는 겹치는 예시를 먼저 고른다. 안내서대로 바로 시작하면 위반이 재현돼야 한다
    const first = exampleList.find((e) => e.name.endsWith('-overlap')) ?? exampleList[0]
    if (first) void loadExample(first.name, first.load)
    else if (projectExample != null) pickProjectExample()
    else return
    autoPicked.current = project.id
  }, [fromId, project, text, examples.state, detail.state, exampleList, projectExample])

  const parsed = useMemo(() => {
    if (!text.trim()) return { value: null as unknown, error: null as string | null }
    try {
      return { value: JSON.parse(text) as unknown, error: null }
    } catch (e) {
      return { value: null, error: `JSON 형식 오류: ${(e as Error).message}` }
    }
  }, [text])
  const problems = parsed.value ? quickValidate(parsed.value, project?.domain) : []
  const sameBranch = !!a && !!b && a === b
  // 승인한 규칙이 없으면 서버가 NO_APPROVED_RULES로 거절하므로 미리 알린다
  const [rules] = useAsync(() => (project?.domain === 'custom' ? api.getRules(project.id).catch(() => null) : Promise.resolve(null)), [api, project?.id, project?.domain])
  const ruleSet = rules.state === 'ready' ? rules.data : null
  const needsRule = !!ruleSet?.editable && !ruleSet.rules.some((r) => r.decision.status === 'adopted')
  const branchesReady = !!project?.available && !!a && !!b && !sameBranch

  // 시작할 수 없는 이유를 위에서부터 하나만 고른다. 없으면 시작할 수 있다
  const blocked = api.mode !== 'http'
    ? '실행 서버가 연결되지 않아 새 점검을 시작할 수 없습니다.'
    : !project
      ? '프로젝트를 고르세요.'
      : !project.available
        ? '이 프로젝트의 저장소 폴더를 찾을 수 없습니다.'
        : needsRule
          ? '승인한 규칙이 없어 아직 점검할 수 없습니다.'
          : !a || !b
            ? '브랜치 A와 B를 고르세요.'
            : sameBranch
              ? 'A와 B에 서로 다른 브랜치를 고르세요.'
              : recheck && !fixed
                ? '고친 브랜치를 고르세요.'
                : basket.length
                  ? null
                  : !text.trim()
                    ? '시험할 상황을 고르세요.'
                    : parsed.error || problems.length
                      ? '입력에 고칠 곳이 있습니다.'
                      : null

  // 입력 여러 개 담기. 형식이 맞는 것만 담고, 내용이 같은 입력은 한 번만 담는다
  const canBatch = !!api.createBatch && !recheck
  const addToBasket = (items: Picked[], skipped: string[] = []) => {
    const notes = [...skipped]
    setBasket((old) => {
      const next = [...old]
      for (const it of items) {
        const bad = quickValidate(it.value, project?.domain)
        if (bad.length) notes.push(`${it.label}: ${bad[0]}`)
        else if (next.some((x) => JSON.stringify(x.value) === JSON.stringify(it.value))) notes.push(`${it.label}: 이미 담은 입력과 내용이 같습니다`)
        else if (next.length >= MAX_INPUTS) notes.push(`${it.label}: 한 번에 ${MAX_INPUTS}개까지 담을 수 있습니다`)
        else next.push(it)
      }
      return next
    })
    setBasketNote(notes)
  }
  const currentOk = parsed.value != null && !parsed.error && problems.length === 0
  const addCurrent = () => addToBasket([{ label: caseIdOf(parsed.value) ?? '직접 넣은 입력', source: sourceLabel || 'manual', value: parsed.value }])
  const addExamples = async () => {
    const loaded = await Promise.all(exampleList.map(async (e) => ({ label: e.name, source: `example:${e.name}`, value: await e.load() })))
    addToBasket(loaded)
  }
  const addSaved = () => addToBasket(savedList.map((x) => ({ label: x.name, source: `saved:${x.name}`, value: x.input })))
  const saveCurrent = async () => {
    setSubmitErr(null)
    try {
      await api.saveInput!(projectId, { input: parsed.value })
      reloadSaved()
    } catch (e) {
      setSubmitErr(e as Error)
    }
  }
  const removeSaved = async (name: string) => {
    setSubmitErr(null)
    try {
      await api.removeSavedInput!(projectId, name)
      reloadSaved()
    } catch (e) {
      setSubmitErr(e as Error)
    }
  }
  const addFiles = async (files: File[]) => {
    const items: Picked[] = []
    const skipped: string[] = []
    for (const f of files) {
      try {
        items.push({ label: f.name, source: f.name.toLowerCase().includes('claude') ? `claude-code:${f.name}` : `file:${f.name}`, value: JSON.parse(await f.text()) as unknown })
      } catch (e) {
        skipped.push(`${f.name}: JSON 형식 오류 (${(e as Error).message})`)
      }
    }
    addToBasket(items, skipped)
  }

  const resolved = projectRuns.find((r) => r.refs.a === a && r.refs.b === b && r.status === 'done') ?? null
  const usual = median(projectRuns.filter((r) => r.kind === 'run' && r.status === 'done' && r.durationMs).map((r) => r.durationMs as number))
  const versions = fixed ? '다섯 버전(갈라지기 전, A, B, 합친 결과, 고친 결과)' : '네 버전(갈라지기 전, A, B, 합친 결과)'

  const submit = async () => {
    setSubmitErr(null)
    try {
      if (basket.length > 1 && api.createBatch) {
        const made = await api.createBatch({ projectId, a, b, fixed: fixed || null, inputs: basket.map((x) => ({ input: x.value, source: x.source })) })
        navigate(`/batches/${made.batchId}`)
        return
      }
      const one = basket.length === 1 ? basket[0] : null
      const r = await api.createRun({
        projectId,
        a,
        b,
        fixed: fixed || null,
        parentRunId: fixed && fromId ? fromId : null,
        source: one ? one.source : sourceLabel || 'manual',
        input: one ? one.value : parsed.value,
      })
      navigate(`/runs/${r.runId}`)
    } catch (e) {
      setSubmitErr(e as Error)
    }
  }
  const askClaude = async () => {
    setSubmitErr(null)
    try {
      const n = await api.createAnalysis({ projectId, a, b })
      navigate(`/analyses/${n.id}`)
    } catch (e) {
      setSubmitErr(e as Error)
    }
  }
  const generate = async () => {
    setSubmitErr(null)
    try {
      const n = await api.createAnalysis({ projectId, a, b, engine: 'builtin' })
      navigate(`/analyses/${n.id}`)
    } catch (e) {
      setSubmitErr(e as Error)
    }
  }
  const askConnected = async () => {
    setSubmitErr(null)
    try {
      const n = await api.createAnalysis({ projectId, a, b, engine: 'connected' })
      navigate(`/analyses/${n.id}`)
    } catch (e) {
      const code = (e as { code?: string }).code ?? ''
      if (!AI_DOWN.has(code)) return setSubmitErr(e as Error)
      // AI가 없거나 답하지 못해도 멈추지 않는다. AI 없이 만드는 길로 이어 가고, 그렇게 했다는 것을 다음 화면에 알린다
      try {
        const n = await api.createAnalysis({ projectId, a, b, engine: 'builtin' })
        rememberError(e as Error & { code?: string })
        navigate(`/analyses/${n.id}?without=${encodeURIComponent(code)}`)
      } catch (e2) {
        setSubmitErr(e2 as Error)
      }
    }
  }
  const chooseProject = (id: string) => {
    setProjectId(id)
    setA('')
    setB('')
    setFixed('')
    setText('')
    setSourceLabel('')
    setBasket([])
    setBasketNote([])
  }

  const ownInput = !!text.trim() && !sourceLabel.startsWith('example:') && sourceLabel !== 'project-example' && sourceLabel !== `run:${fromId}`

  return (
    <div className="page setup">
      <div className="page-head">
        <div>
          <div className="crumbs">
            <a href={href('/')}>점검 이력</a>
            <span aria-hidden>/</span>
            <span>{recheck ? '수정본 재검증' : '병합 전 점검'}</span>
          </div>
          <h1>{recheck ? '고친 브랜치로 다시 점검' : '병합 전 점검'}</h1>
          <p className="lead">
            {recheck ? (
              <>
                <a href={href(`/runs/${fromId}`)}>원래 점검</a>과 같은 입력과 브랜치에 고친 브랜치를 더해 다시 실행합니다. 원래 기록은 바뀌지 않습니다.
              </>
            ) : (
              '두 브랜치를 실제로 합친 뒤, 합치기 전 버전들과 같은 입력으로 실행해서 결과를 비교합니다.'
            )}
          </p>
        </div>
      </div>

      {api.mode === 'fixtures' && (
        <div className="banner banner-info">
          <strong>저장된 기록 보기</strong> 실행 서버가 연결되지 않아 새 점검은 시작할 수 없습니다. 설정과 입력 미리보기는 볼 수 있습니다.
        </div>
      )}

      <section className="block">
        <h2>합칠 브랜치</h2>
        {projects.state === 'loading' && <Loading />}
        {projects.state === 'error' && <ErrorBox error={projects.error} onRetry={reloadProjects} />}
        {projects.state === 'ready' && projectList.length === 0 && (
          <Empty title="아직 불러온 저장소가 없습니다">
            <a href={href('/')}>첫 화면</a>에서 GitHub 저장소를 불러오거나 <a href={href('/examples')}>예제로 써 볼</a> 수 있습니다.
          </Empty>
        )}
        {project && (
          <div>
            <Field
              id="f-project"
              label="프로젝트"
              help={`${project.id}, 브랜치 ${project.branches.length}개`}
              error={
                !project.available && api.mode === 'http' ? (
                  '이 프로젝트의 저장소 폴더를 찾을 수 없어 점검을 시작할 수 없습니다.'
                ) : needsRule ? (
                  <>
                    승인한 규칙이 없어 아직 점검할 수 없습니다. <a href={href(`/projects/${projectId}`)}>{ruleSet?.rules.some((r) => r.decision.status === 'pending') ? '규칙 초안 검토하기' : '규칙 만들기 안내'}</a>
                  </>
                ) : null
              }
            >
              <select id="f-project" value={projectId} onChange={(e) => chooseProject(e.target.value)}>
                {projectList.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.title}
                  </option>
                ))}
              </select>
            </Field>
            <Field id="f-a" label="브랜치 A" mark="A">
              <BranchPicker id="f-a" value={a} onChange={setA} branches={project.branches} taken={[b]} takenNote="브랜치 B로 고름" />
            </Field>
            <Field
              id="f-b"
              label="브랜치 B"
              mark="B"
              error={sameBranch ? 'A와 B는 서로 다른 브랜치여야 합니다.' : null}
              help={
                resolved && !sameBranch ? (
                  <>
                    이 두 브랜치는 {formatTime(resolved.startedAt ?? resolved.createdAt)}에 점검한 적이 있습니다. <a href={href(`/runs/${resolved.runId}`)}>지난 결과 보기</a>
                  </>
                ) : null
              }
            >
              <BranchPicker id="f-b" value={b} onChange={setB} branches={project.branches} taken={[a]} takenNote="브랜치 A로 고름" invalid={sameBranch} />
            </Field>
            <Field
              id="f-fixed"
              label="고친 브랜치"
              mark="FIXED"
              optional={!recheck}
              error={recheck && !fixed ? '재검증하려면 고친 브랜치를 고르세요.' : null}
              help="문제를 고친 브랜치가 있으면 같은 입력으로 함께 실행해서, 고치면 사라지는지 확인합니다."
            >
              <BranchPicker id="f-fixed" value={fixed} onChange={setFixed} branches={project.branches} optional taken={[a, b]} takenNote="합칠 브랜치" invalid={recheck && !fixed} />
            </Field>
          </div>
        )}
      </section>

      <section className="block">
        <h2>시험할 상황</h2>
        <div className="situations flush" role="radiogroup" aria-label="시험할 상황">
          {examples.state === 'loading' && (
            <div className="situation">
              <Loading />
            </div>
          )}
          {from.state === 'ready' && from.data && (
            <Situation
              on={sourceLabel === `run:${from.data.runId}`}
              title={`원래 점검과 같은 입력 (${from.data.caseId})`}
              sub="비교하려면 같은 입력을 써야 합니다."
              src={from.data.runId}
              onPick={() => {
                const r = from.data
                if (!r) return
                setSourceLabel(`run:${r.runId}`)
                void api.getInputText(r.runId).then((t) => setText(pretty(t)))
              }}
            />
          )}
          {exampleList.map((e) => (
            <ExampleSituation key={e.name} name={e.name} load={e.load} on={sourceLabel === `example:${e.name}`} onPick={() => loadExample(e.name, e.load)} />
          ))}
          {projectExample != null && <Situation on={sourceLabel === 'project-example'} title="프로젝트에 등록한 예시" sub={describe(projectExample)} src={`${projectId} 예시`} onPick={pickProjectExample} />}
          {ownInput && <Situation on title="직접 넣은 입력" sub={parsed.value ? describe(parsed.value) : '아래에서 고치는 중입니다.'} src={sourceLabel || 'manual'} onPick={() => undefined} />}
          {examples.state === 'ready' && project && !exampleList.length && projectExample == null && !ownInput && !fromId && (
            <div className="situation">
              <span />
              <span className="dim">이 프로젝트에는 공개 예시가 없습니다. 아래 "다른 입력 쓰기"에서 입력을 넣으세요.</span>
            </div>
          )}
          {aiReady && !recheck && (
            <div className="ask-claude">
              <p>
                <strong>어떤 상황을 시험할지 모르겠다면</strong>
                두 브랜치의 변경을 읽어 시험할 상황을 만들어 줍니다. AI 없이도 되고, AI를 쓰면 변경의 뜻까지 읽어 제안합니다. 실행할지는 제안을 보고
                정합니다.{' '}
                {aiStatus && !aiStatus.connected && <a href={href('/settings')}>가진 AI 연결하기</a>}
              </p>
              <span className="ask-actions">
                <ActionButton run={generate} busyLabel="만드는 중…" className="btn" disabled={!branchesReady}>
                  시험 상황 자동으로 만들기
                </ActionButton>
                {aiStatus?.connected && (
                  <ActionButton run={askConnected} busyLabel="요청 중…" className="btn" disabled={!branchesReady} title="입력 형식, 승인한 규칙, 두 브랜치의 변경 내용을 연결한 AI 서비스로 보냅니다. 비밀번호나 키로 보이는 값은 가리지만 모두 찾아내지는 못합니다">
                    연결한 AI에게 맡기기 ({aiStatus.title})
                  </ActionButton>
                )}
                <ActionButton run={askClaude} busyLabel="요청 중…" className="btn" disabled={!branchesReady}>
                  Claude에게 변경 분석 맡기기
                </ActionButton>
              </span>
            </div>
          )}
        </div>

        <div>
          {parsed.value != null && problems.length === 0 && (
            <details className="fold">
              <summary>
                <span className="fold-title">고른 입력 자세히 보기</span>
                <span className="dim">{describe(parsed.value)}</span>
              </summary>
              <div className="fold-body">
                <InputPreview value={parsed.value} />
              </div>
            </details>
          )}
          <details className="fold" open={ownInput || !!parsed.error || undefined}>
            <summary>
              <span className="fold-title">다른 입력 쓰기</span>
              <span className="dim">이전 점검의 입력, JSON 파일, 직접 입력</span>
            </summary>
            <div className="fold-body other-input">
              <div>
                <h3>이전 점검에서 쓴 입력</h3>
                <PreviousInputs runs={runList.filter((r) => !project || (project.domain === 'custom' ? r.projectId === project.id : r.domain === project.domain))} active={sourceLabel} onPick={(id, t) => (setText(pretty(t)), setSourceLabel(`run:${id}`))} />
              </div>
              <div>
                <h3>
                  <label htmlFor="f-file">JSON 파일</label>
                </h3>
                <input
                  id="f-file"
                  type="file"
                  accept="application/json,.json"
                  onChange={async (e) => {
                    const f = e.target.files?.[0]
                    if (!f) return
                    setText(pretty(await f.text()))
                    setSourceLabel(f.name.toLowerCase().includes('claude') ? `claude-code:${f.name}` : `file:${f.name}`)
                  }}
                />
              </div>
              <div>
                <h3>
                  <label htmlFor="f-json">입력 JSON</label>
                </h3>
                <textarea
                  id="f-json"
                  className="json-editor"
                  spellCheck={false}
                  value={text}
                  aria-invalid={!!parsed.error || undefined}
                  onChange={(e) => {
                    setText(e.target.value)
                    setSourceLabel('manual')
                  }}
                  placeholder='{"caseId": "...", "domain": "notice", ...}'
                />
                {parsed.error && (
                  <p className="field-error" role="alert">
                    {parsed.error}
                  </p>
                )}
                {problems.length > 0 && (
                  <div className="banner banner-warn" role="alert">
                    <strong>입력에 고칠 곳 {problems.length}건</strong>
                    <ul>
                      {problems.map((p) => (
                        <li key={p}>{p}</li>
                      ))}
                    </ul>
                  </div>
                )}
                <p className="field-help">고른 상황의 내용이 여기에 들어 있습니다. 고치면 직접 넣은 입력으로 바뀝니다. 최종 검사는 서버가 합니다.</p>
              </div>
            </div>
          </details>
          {canBatch && (
            <details className="fold" open={basket.length > 0 || undefined}>
              <summary>
                <span className="fold-title">입력 여러 개로 한 번에 점검</span>
                <span className="dim">
                  {basket.length ? `담은 입력 ${basket.length}개` : savedList.length ? `저장한 상황 ${savedList.length}개` : '입력을 담아 두면 점검 한 번에 모두 돌립니다'}
                </span>
              </summary>
              <div className="fold-body basket">
                <p className="field-help">
                  담은 입력을 차례로 모두 돌리고, 입력별 결과와 전체 결과를 한 화면에 보여 줍니다. 하나라도 규칙 위반이면 전체가 규칙 위반입니다. 빌드는 한 번만 하고
                  앱은 입력마다 새로 띄웁니다. 한 번에 {MAX_INPUTS}개까지 담을 수 있습니다.
                </p>
                <div className="basket-actions">
                  <button type="button" className="btn btn-sm" onClick={addCurrent} disabled={!currentOk}>
                    지금 고른 입력 담기
                  </button>
                  {exampleList.length > 1 && (
                    <ActionButton run={addExamples} busyLabel="담는 중…" className="btn btn-sm">
                      예시 {exampleList.length}개 모두 담기
                    </ActionButton>
                  )}
                  {savedList.length > 0 && (
                    <button type="button" className="btn btn-sm" onClick={addSaved}>
                      저장한 상황 {savedList.length}개 모두 담기
                    </button>
                  )}
                  <label htmlFor="f-files">JSON 파일 여러 개 담기</label>
                  <input
                    id="f-files"
                    type="file"
                    multiple
                    accept="application/json,.json"
                    onChange={(e) => {
                      const files = [...(e.target.files ?? [])]
                      e.target.value = ''
                      if (files.length) void addFiles(files)
                    }}
                  />
                </div>
                {basket.length > 0 && (
                  <ol className="basket-list" aria-label="담은 입력">
                    {basket.map((x, i) => (
                      <li key={`${x.source}-${i}`}>
                        <span className="basket-what">
                          <strong>{caseIdOf(x.value) ?? x.label}</strong> <span className="dim">{describe(x.value)}</span>
                        </span>
                        <span className="sit-src">{x.source}</span>
                        <button type="button" className="link" aria-label={`${i + 1}번째 입력 ${caseIdOf(x.value) ?? x.label} 빼기`} onClick={() => setBasket(basket.filter((_, j) => j !== i))}>
                          빼기
                        </button>
                      </li>
                    ))}
                  </ol>
                )}
                {basketNote.length > 0 && (
                  <div className="banner banner-warn" role="alert">
                    <strong>담지 않은 입력 {basketNote.length}건</strong>
                    <ul>
                      {basketNote.map((n) => (
                        <li key={n}>{n}</li>
                      ))}
                    </ul>
                  </div>
                )}
                {basket.length === 1 && <p className="field-help">하나만 담으면 그 입력 하나로 점검합니다. 여러 개로 점검하려면 더 담으세요.</p>}
                {api.saveInput && (
                  <div className="basket">
                    <h3>늘 돌릴 상황</h3>
                    <p className="field-help">
                      위반을 찾은 입력이나 꼭 확인할 입력을 이 프로젝트에 저장해 두면, 다음 점검에서 한 번에 담아 모두 돌릴 수 있습니다. 터미널은{' '}
                      <code>mergeguard check {projectId} {a || 'A'} {b || 'B'} --saved</code>, GitHub Action은 내보낸 <code>mergeguard/inputs/</code> 폴더의 입력을 모두
                      돌립니다. 입력일 뿐이고, 무엇이 위반인지는 승인한 규칙이 정합니다.
                    </p>
                    <div className="basket-actions">
                      <ActionButton run={saveCurrent} busyLabel="저장하는 중…" className="btn btn-sm" disabled={!currentOk}>
                        지금 고른 입력 저장
                      </ActionButton>
                    </div>
                    {savedList.length > 0 && (
                      <ul className="basket-list" aria-label="저장한 상황">
                        {savedList.map((x) => (
                          <li key={x.name}>
                            <span className="basket-what">
                              <strong>{x.caseId}</strong> <span className="dim">{describe(x.input)}</span>
                            </span>
                            <span className="sit-src">{formatTime(x.savedAt)} 저장</span>
                            {api.removeSavedInput && (
                              <button type="button" className="link" aria-label={`저장한 상황 ${x.caseId} 지우기`} onClick={() => void removeSaved(x.name)}>
                                지우기
                              </button>
                            )}
                          </li>
                        ))}
                      </ul>
                    )}
                  </div>
                )}
              </div>
            </details>
          )}
        </div>
      </section>

      <div className="submit-row">
        <ActionButton run={submit} busyLabel="접수 중…" className="btn btn-primary btn-lg" disabled={!!blocked}>
          {basket.length > 1 ? `입력 ${basket.length}개로 점검 시작` : recheck || fixed ? '고친 브랜치까지 점검' : '점검 시작'}
        </ActionButton>
        {blocked ? (
          <p className="submit-note is-blocked">{blocked}</p>
        ) : basket.length > 1 ? (
          <p className="submit-note">
            {versions}을 담은 입력 {basket.length}개로 차례로 실행합니다. 위에서 고른 입력이 아니라 담은 입력을 씁니다.
            {usual ? ` 이 프로젝트의 지난 점검은 입력 하나에 보통 ${formatMs(usual)} 걸렸습니다.` : ''}
          </p>
        ) : (
          <p className="submit-note">
            {versions}을 같은 입력으로 실행합니다.{usual ? ` 이 프로젝트의 지난 점검은 보통 ${formatMs(usual)} 걸렸습니다.` : ''}
          </p>
        )}
      </div>
      {submitErr && <ErrorBox error={submitErr} title="요청을 접수하지 못했습니다" />}
    </div>
  )
}

/** 한 번에 받는 입력 수. 서버의 한도와 같다 */
const MAX_INPUTS = 20

/** 함께 돌리려고 담아 둔 입력 하나 */
interface Picked {
  label: string
  source: string
  value: unknown
}

function caseIdOf(input: unknown): string | null {
  const id = (input as { caseId?: unknown } | null)?.caseId
  return typeof id === 'string' && id ? id : null
}

/** 이름표는 왼쪽, 칸은 오른쪽. 오류와 도움말은 칸 바로 아래에 둔다 */
function Field({ id, label, mark, optional, help, error, children }: { id: string; label: string; mark?: 'A' | 'B' | 'FIXED'; optional?: boolean; help?: ReactNode; error?: ReactNode; children: ReactNode }) {
  return (
    <div className="field">
      <label className="field-label" htmlFor={id}>
        {mark && <i className={`pip-${mark}`} aria-hidden />}
        {label}
        {optional && <small>선택</small>}
      </label>
      <div className="field-body">
        {children}
        {error && (
          <p className="field-error" role="alert">
            {error}
          </p>
        )}
        {help && <p className="field-help">{help}</p>}
      </div>
    </div>
  )
}

function Situation({ on, title, sub, src, onPick }: { on: boolean; title: string; sub?: string; src: string; onPick: () => void }) {
  return (
    <label className={`situation ${on ? 'is-on' : ''}`}>
      <input type="radio" name="situation" checked={on} onChange={onPick} />
      <span className="sit-title">{title}</span>
      <span className="sit-src">{src}</span>
      {sub && <span className="sit-sub">{sub}</span>}
    </label>
  )
}

/** 예시의 내용을 읽어 어떤 상황인지 말로 보여 준다. 파일 이름은 오른쪽에 작게 둔다. */
function ExampleSituation({ name, load, on, onPick }: { name: string; load: () => Promise<unknown>; on: boolean; onPick: () => void }) {
  const [input] = useAsync(() => load(), [name])
  return <Situation on={on} title={input.state === 'ready' ? situationOf(input.data) : name} sub={input.state === 'ready' ? describe(input.data) : undefined} src={name} onPick={onPick} />
}

/** 입력 한 건을 한 줄로 요약한다. 숫자는 모두 입력에서 센다 */
function describe(input: unknown): string {
  if (isNoticeInput(input)) {
    const s = summarizeNotice(input)
    return `학생 ${s.students}명, 학과 구독 ${s.department}명, 키워드 구독 ${s.keyword}명, 둘 다 ${s.overlap.length}명`
  }
  if (isBookingInput(input)) {
    const t = (m: number) => `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`
    return `기존 예약 ${t(input.existing.start)}~${t(input.existing.end)}을 ${input.extendMinutes}분 연장, 신규 예약 ${t(input.newBooking.start)}~${t(input.newBooking.end)}`
  }
  if (isCustomInput(input)) {
    // 표로 된 값은 건수로, 낱개 값은 이름과 값으로 적는다
    const parts = Object.entries(input.values as Record<string, unknown>).map(([k, v]) => (Array.isArray(v) ? `${k} ${v.length}건` : v !== null && typeof v === 'object' ? k : `${k} ${String(v)}`))
    return parts.length ? parts.slice(0, 6).join(', ') : '직접 만든 입력'
  }
  return '직접 만든 입력'
}

function median(xs: number[]): number | null {
  if (!xs.length) return null
  const s = [...xs].sort((x, y) => x - y)
  return s[Math.floor(s.length / 2)]
}

function situationOf(input: unknown): string {
  if (isNoticeInput(input)) {
    const both = input.department.filter((s) => input.keyword.includes(s)).length
    return both ? `두 구독이 겹치는 학생 ${both}명` : '두 구독이 겹치는 학생 없음'
  }
  if (isBookingInput(input)) return describeBookingInput(input).relation
  return '직접 만든 입력'
}

function pretty(t: string) {
  try {
    return JSON.stringify(JSON.parse(t), null, 2)
  } catch {
    return t
  }
}

function PreviousInputs({ runs, active, onPick }: { runs: RunSummary[]; active: string; onPick: (runId: string, text: string) => void }) {
  const api = useApi()
  const seen = new Set<string>()
  const unique = runs.filter((r) => r.inputSha256 && !seen.has(r.inputSha256) && (seen.add(r.inputSha256), true))
  if (unique.length === 0) return <p className="hint">이전 실행이 없습니다.</p>
  return (
    <div className="example-list">
      {unique.map((r) => (
        <button key={r.runId} className={`choice ${active === `run:${r.runId}` ? 'active' : ''}`} aria-pressed={active === `run:${r.runId}`} onClick={() => api.getInputText(r.runId).then((t) => onPick(r.runId, t))} title={`입력 SHA-256 ${r.inputSha256}`}>
          {r.caseId} <span className="dim">{r.inputSha256?.slice(0, 8)}</span>
        </button>
      ))}
      <p className="hint">입력 해시가 다른 것만 보여 줍니다.</p>
    </div>
  )
}

function InputPreview({ value }: { value: unknown }) {
  return (
    <div className="preview">
      <Badge tone="ok">형식이 맞는 입력입니다. 최종 검사는 서버가 합니다</Badge>
      {isNoticeInput(value) && <NoticePreview input={value} />}
      {isCustomInput(value) && <DataTables tables={tablesOf(value.values)} />}
      {(value as BookingInput)?.domain === 'booking' && <BookingPreview input={value as BookingInput} />}
    </div>
  )
}

function NoticePreview({ input }: { input: import('../api/types').NoticeInput }) {
  const s = summarizeNotice(input)
  return (
    <div className="notice-preview">
      <div className="stat-row">
        <Stat n={s.students} label="학생" />
        <Stat n={s.department} label="학과 구독 D" />
        <Stat n={s.keyword} label="키워드 구독 K" />
        <Stat n={s.overlap.length} label="D ∩ K (두 조건 모두)" tone={s.overlap.length ? 'warn' : undefined} />
        <Stat n={s.union} label="합친 결과의 기대 수신자 (D ∪ K)" />
        <Stat n={s.outside.length} label="구독 밖 학생" />
      </div>
      <KV
        items={[
          ['공지', <Mono key="n">{input.noticeId}</Mono>],
          ['겹치는 학생', <IdChips key="o" ids={s.overlap} tone="warn" max={20} />],
          ['구독 밖 학생', <IdChips key="x" ids={s.outside} tone="muted" max={20} />],
        ]}
      />
      <p className="hint">기대 수신자는 docs/02-contract.md 표(BASE 공집합, A=D, B=K, MERGED=D∪K)에 따라 입력에서 계산한 값입니다.</p>
    </div>
  )
}

function BookingPreview({ input }: { input: BookingInput }) {
  const t = (m: number) => `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`
  const d = describeBookingInput(input)
  return (
    <div className="notice-preview">
      <Timeline
        spans={[
          { id: 'EXISTING', start: input.existing.start, end: d.extendedEnd },
          { id: 'NEW', start: input.newBooking.start, end: input.newBooking.end },
        ]}
        label="두 요청이 모두 받아들여졌다고 가정한 시간축"
      />
      <p className={d.gap < 0 ? 'bad-text' : 'hint'}>두 요청을 모두 받아들이면: {d.relation}. 먼저 확정된 요청을 유지하고 겹치는 뒤 요청을 거절해야 정상입니다.</p>
    <KV
      items={[
        ['실습실', input.room],
        ['기존 예약', `${t(input.existing.start)}~${t(input.existing.end)}`],
        ['연장', `${input.extendMinutes}분 → ${t(input.existing.end + input.extendMinutes)}까지`],
        ['신규 예약', `${t(input.newBooking.start)}~${t(input.newBooking.end)}`],
        ['요청 순서', input.order.map((o) => REQUEST_KO[o] ?? o).join(', ')],
      ]}
    />
    </div>
  )
}

function Stat({ n, label, tone }: { n: number; label: string; tone?: 'warn' }) {
  return (
    <div className={`stat ${tone ? `stat-${tone}` : ''}`}>
      <div className="stat-n">{n}</div>
      <div className="stat-label">{label}</div>
    </div>
  )
}
