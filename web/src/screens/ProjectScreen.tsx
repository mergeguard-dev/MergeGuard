import { useEffect, useState } from 'react'
import type { ProjectDetail, ProjectRule, RuleSet, SetupState, TrialState } from '../api/types'
import { CommandLine, DecisionLine, serviceName } from '../components/Ai'
import { CiExport } from '../components/CiExport'
import { GuideHint } from '../components/Guide'
import { ActionButton, Badge, Empty, ErrorBox, Fold, Loading } from '../components/ui'
import { currentPath } from '../guides/guides'
import { useApi, useAsync } from '../hooks'
import { href } from '../router'

/** 서버 등록 점검 항목(API.md checks[].name)의 화면 이름 */
const CHECK_LABEL: Record<string, string> = { repo: '저장소', gradle: '빌드 도구', adapter: '연결 파일', features: '기능 구분', services: '함께 띄울 서비스', exampleInput: '예시 입력', rules: '규칙' }

/** #/projects/<id>: 등록 상태와 규칙 승인 */
export function ProjectScreen({ id }: { id: string }) {
  const api = useApi()
  const [list, reload] = useAsync(() => api.listProjects(), [api])
  const [detail] = useAsync(() => api.getProject(id), [api, id])
  const [loaded] = useAsync(() => api.getRules(id), [api, id])
  const [changed, setChanged] = useState<RuleSet | null>(null)
  // 규칙을 승인하거나 거절하면 등록 상태(승인된 규칙 유무)도 달라진다. 화면을 비우지 않고 뒤에서 다시 읽어 바꾼다
  const [fresh, setFresh] = useState<ProjectDetail | null>(null)
  const onRules = (s: RuleSet) => {
    setChanged(s)
    void api.getProject(id).then((x) => x && setFresh(x), () => {})
  }
  // 자동 준비가 끝나면 연결 파일 초안과 규칙 후보가 생긴다. 둘 다 다시 읽는다
  const onSetupDone = () => {
    void api.getProject(id).then((x) => x && setFresh(x), () => {})
    void api.getRules(id).then((x) => x && setChanged(x), () => {})
  }
  if (list.state === 'loading') return <Loading what="프로젝트를 불러오는 중" />
  if (list.state === 'error')
    return (
      <div className="page">
        <ErrorBox error={list.error} onRetry={reload} />
      </div>
    )
  const p = list.data.find((x) => x.id === id)
  if (!p)
    return (
      <Empty title="등록되지 않은 프로젝트입니다">
        <a href={href('/')}>점검 이력으로</a>
      </Empty>
    )
  const rules = changed ?? (loaded.state === 'ready' ? loaded.data : null)
  const d = fresh?.id === id ? fresh : detail.state === 'ready' ? detail.data : null
  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="crumbs">
            <a href={href('/')}>내 저장소</a>
            <span aria-hidden>/</span>
            {p.example && (
              <>
                <a href={href('/examples')}>예제</a>
                <span aria-hidden>/</span>
              </>
            )}
            <span>{p.id}</span>
          </div>
          <h1>{p.title}</h1>
        </div>
        <a className="btn btn-primary" href={href(`/new?project=${p.id}`)}>
          병합 전 점검
        </a>
      </div>
      {d?.adapterState && <Prepare id={id} d={d} rules={rules} available={p.available} branches={p.branches} onChange={setFresh} onSetupDone={onSetupDone} />}
      {d?.checks && d.checks.length > 0 && (
        <section className="block">
          <h2>등록 상태</h2>
          <ul className="checks">
            {d.checks.map((c) => (
              <li key={c.name}>
                <Badge tone={c.ok ? 'ok' : 'warn'}>{CHECK_LABEL[c.name] ?? c.name}</Badge> <span>{c.message}</span>
              </li>
            ))}
          </ul>
        </section>
      )}
      {p.origin && <Origin id={id} origin={p.origin} d={d} onDone={reload} />}
      <section className="block" id="rules">
        <h2>지켜야 할 규칙</h2>
        {loaded.state === 'loading' && <Loading />}
        {loaded.state === 'error' && <ErrorBox error={loaded.error} />}
        {loaded.state === 'ready' && !rules && <p className="hint">이 서버는 프로젝트별 규칙 보기를 지원하지 않습니다.</p>}
        {rules && !rules.editable && <p>이 프로젝트의 규칙은 판정 모듈에 고정되어 있습니다. 점검 결과의 실행 근거에서 규칙별 기대와 실제를 볼 수 있습니다.</p>}
        {rules?.editable && (
          <>
            <p className="block-detail">초안은 Claude가 쓰거나 직접 써 넣을 수 있고, 사람이 승인한 규칙만 판정에 씁니다.</p>
            {rules.rules.length === 0 ? <Empty title="아직 규칙 초안이 없습니다" /> : rules.rules.map((r) => <RuleRow key={r.id} projectId={id} r={r} onChange={onRules} />)}
            {d?.adapterState && (d.observe?.length ?? 0) > 0 && (
              <div id="rule-form">
                <RuleForm id={id} tables={(d.observe ?? []).map((o) => o.split(':')[0].trim())} taken={rules.rules.map((r) => r.id)} open={rules.rules.length === 0} onAdded={onRules} />
              </div>
            )}
            {d?.adapterState && rules.rules.some((r) => r.decision.status === 'adopted') && <CiExport id={id} local={!p.origin} />}
          </>
        )}
      </section>
      <section className="block">
        <h2>브랜치 {p.branches.length}개</h2>
        <p className="branch-list">
          {p.branches.map((b) => (
            <code key={b}>{b}</code>
          ))}
        </p>
      </section>
    </div>
  )
}

/**
 * 점검까지 남은 일을 순서대로: 연결 파일, 규칙, 점검. AI가 쓴 것은 AI 초안으로 표시하고 사람이 승인해야 다음으로 넘어간다.
 * AI 작업은 연결한 AI에게 이 화면에서 맡기거나(자동 준비) 사용자의 Claude Code가 한다. 초안이 오면 검토하게 한다.
 */
function Prepare({
  id,
  d,
  rules,
  available,
  branches,
  onChange,
  onSetupDone,
}: {
  id: string
  d: ProjectDetail
  rules: RuleSet | null
  available: boolean
  branches: string[]
  onChange: (d: ProjectDetail) => void
  onSetupDone: () => void
}) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const st = d.adapterState!
  const src = st.source
  const decide = (decision: 'adopted' | 'rejected' | 'pending') => async () => {
    setErr(null)
    await api.decideAdapter?.(id, decision).then(onChange, (e: Error) => setErr(e))
  }
  const adapterOk = d.checks?.find((c) => c.name === 'adapter')?.ok ?? false
  const approved = rules?.rules.filter((r) => r.decision.status === 'adopted').length ?? 0
  const pending = rules?.rules.filter((r) => r.decision.status === 'pending').length ?? 0
  const ready = available && adapterOk && approved > 0
  const needsDraft = src === 'none' || src === 'skeleton' || src === 'ai-rejected'
  const who = st.draftedBy ? draftSource(st.draftedBy) : 'AI'
  return (
    <section className="block">
      <h2>점검 준비</h2>
      <ol className="prep">
        <li className={adapterOk ? 'is-done' : 'is-now'}>
          <div className="prep-head">
            <strong>1. 연결 파일</strong>
            {src === 'ai-draft' && <Badge tone="warn">AI 초안, 승인 필요</Badge>}
            {src === 'ai-approved' && <Badge tone="ok">AI 초안을 승인함</Badge>}
            {src === 'human' && <Badge tone={adapterOk ? 'ok' : 'warn'}>{adapterOk ? '직접 쓴 파일' : '직접 쓴 파일, 고칠 곳 있음'}</Badge>}
            {src === 'skeleton' && <Badge tone="warn">자동 뼈대, 내용 없음</Badge>}
            {src === 'none' && <Badge tone="warn">아직 없음</Badge>}
            {src === 'ai-rejected' && <Badge tone="warn">초안을 거절함</Badge>}
          </div>
          <p className="dim">네 버전에 똑같이 보낼 요청과, 결과로 읽을 주소를 적은 파일입니다.</p>
          {/* 초안이 생겨 상태가 바뀌어도 같은 자리에 두어 진행과 결과가 이어지게 한다 */}
          {(needsDraft || src === 'ai-draft') && <AutoSetup id={id} branches={branches} onDone={onSetupDone} again={src === 'ai-draft'} />}
          <AdapterEditor id={id} open={needsDraft} onSaved={onChange} />
          {needsDraft && (
            <div className="prep-body">
              <p>Claude Code를 쓴다면 거기에 맡겨도 됩니다. 저장소의 소스와 두 브랜치를 읽어 초안을 쓰고 한 브랜치를 실제로 띄워 시험합니다. 초안은 여기에 올라오고, 승인해야 점검에 쓰입니다.</p>
              {d.repoDir && <CommandLine text={`cd ${d.repoDir} && claude`} />}
              <CommandLine text={`/mergeguard:setup ${id}`} />
              {d.adapterFile && (
                <p className="dim">
                  파일을 직접 열어 고쳐도 됩니다: <code>{d.adapterFile}</code>
                </p>
              )}
            </div>
          )}
          {!needsDraft && <TrialBox id={id} branches={branches} />}
          {(src === 'ai-draft' || src === 'ai-approved') && (
            <div className="prep-body">
              <p className="ai-note">
                <span className="ai-tag">AI 초안</span> {who}가 썼습니다{st.at ? ` (${new Date(st.at).toLocaleString('ko-KR')})` : ''}. 서버는 형식만 검사했습니다. 요청과 관측이 이 프로젝트에 맞는지 읽어 보세요.
                {st.note && <span className="ai-basis">AI의 메모: {st.note}</span>}
              </p>
              {(st.serverRepairs?.length ?? 0) > 0 && (
                // AI의 메모와 섞이지 않게 서버가 준 필드만 보인다. 메모 글로는 이 목록을 흉내 낼 수 없다
                <div className="ai-note" aria-label="서버가 AI 초안에서 자동으로 고친 것">
                  <strong>서버가 AI 초안에서 자동으로 고친 것</strong> <span className="dim">승인하기 전에 맞는지 보세요</span>
                  <ul>
                    {st.serverRepairs!.map((x, i) => (
                      <li key={i}>{x}</li>
                    ))}
                  </ul>
                </div>
              )}
              <AdapterSummary d={d} />
              {src === 'ai-draft' ? (
                <div className="proposal-actions">
                  <ActionButton run={decide('adopted')} busyLabel="저장 중…" className="btn btn-primary">
                    연결 파일 승인
                  </ActionButton>
                  <ActionButton run={decide('rejected')} busyLabel="저장 중…">
                    거절
                  </ActionButton>
                </div>
              ) : (
                <div className="proposal-actions">
                  <ActionButton run={decide('pending')} busyLabel="저장 중…" className="btn btn-sm">
                    승인 취소
                  </ActionButton>
                </div>
              )}
            </div>
          )}
          {src === 'human' && (
            <div className="prep-body">
              <AdapterSummary d={d} />
            </div>
          )}
          {err && <ErrorBox error={err} title="저장하지 못했습니다" />}
        </li>
        <li className={approved > 0 ? 'is-done' : adapterOk ? 'is-now' : ''}>
          <div className="prep-head">
            <strong>2. 규칙</strong>
            {approved > 0 ? <Badge tone="ok">승인한 규칙 {approved}개</Badge> : pending > 0 ? <Badge tone="warn">검토할 초안 {pending}개</Badge> : <Badge tone="warn">아직 없음</Badge>}
            {approved > 0 && pending > 0 && <span className="dim">검토할 초안 {pending}개</span>}
          </div>
          <p className="dim">합친 결과가 지켜야 할 것입니다. 사람이 승인한 규칙만 판정에 씁니다.</p>
          {pending > 0 && (
            <p>
              <a href="#rules" onClick={(e) => (e.preventDefault(), document.getElementById('rules')?.scrollIntoView({ behavior: 'smooth' }))}>
                아래에서 초안을 읽고 승인하기
              </a>
            </p>
          )}
          {approved === 0 && pending === 0 && (
            <div className="prep-body">
              <p>
                <a className="btn btn-primary btn-sm" href="#rule-form" onClick={(e) => (e.preventDefault(), openRuleForm())}>
                  양식으로 규칙 쓰러 가기
                </a>
              </p>
              <p>
                AI 없이 쓰려면 아래 "지켜야 할 규칙"의 "양식으로 규칙 쓰기"에서 종류를 고르고 칸을 채웁니다. 지켜야 할 것을 말로 적어 Claude Code에 주면 규칙 초안으로 바꿔 주고, 연결을 맡길 때 AI가 후보를
                함께 제안하기도 합니다.
              </p>
              <CommandLine text={`/mergeguard:rules ${id} <지켜야 할 것을 한 문장으로>`} />
            </div>
          )}
        </li>
        <li className={ready ? 'is-now' : ''}>
          <div className="prep-head">
            <strong>3. 점검</strong>
            {ready ? (
              <a className="btn btn-primary btn-sm" href={href(`/new?project=${id}`)}>
                두 브랜치 골라 점검
              </a>
            ) : (
              <span className="dim">위의 단계를 마치면 시작할 수 있습니다</span>
            )}
          </div>
        </li>
      </ol>
    </section>
  )
}

/** 지금 연결 파일로 한 브랜치를 빌드해 띄우고 예시 입력을 보내 본다. AI를 부르지 않는다 */
function TrialBox({ id, branches }: { id: string; branches: string[] }) {
  const api = useApi()
  const work = branches.filter((x) => !TRUNK.includes(x))
  const [branch, setBranch] = useState(work[0] ?? branches[0] ?? '')
  const [t, setT] = useState<TrialState | null>(null)
  const [error, setError] = useState<Error | null>(null)
  useEffect(() => {
    if (!api.getTrial) return
    let on = true
    void api.getTrial(id).then((x) => on && x && setT(x), () => {})
    return () => {
      on = false
    }
  }, [api, id])
  const running = t?.status === 'running'
  useEffect(() => {
    if (!running || !api.getTrial) return
    const timer = window.setInterval(() => {
      void api.getTrial!(id).then((x) => x && setT(x), () => {})
    }, 2000)
    return () => window.clearInterval(timer)
  }, [running, api, id])
  if (!api.getTrial || !api.startTrial) return null
  const start = async () => {
    setError(null)
    try {
      setT(await api.startTrial!(id, branch))
    } catch (e) {
      setError(e as Error)
    }
  }
  return (
    <div className="prep-body trial-box">
      <p>
        <strong>연결 시험</strong> 한 브랜치를 이 PC에서 빌드해 띄우고 예시 입력을 보내 봅니다. AI는 부르지 않습니다. 저장소의 빌드와 앱이 이 PC에서 돌기 때문에 믿을 수 있는 저장소에서만 누르세요. 처음에는 의존성을 받느라 몇 분 걸립니다.
      </p>
      <div className="proposal-actions">
        <select value={branch} onChange={(e) => setBranch(e.target.value)} aria-label="연결 시험 브랜치" disabled={running}>
          {branches.map((x) => (
            <option key={x} value={x}>
              {x}
            </option>
          ))}
        </select>
        <ActionButton run={start} busyLabel="시작하는 중…" className="btn" disabled={running || !branch}>
          이 브랜치로 연결 시험
        </ActionButton>
        {running && <Badge tone="busy">{t?.branch}에서 시험하는 중</Badge>}
        {t?.status === 'passed' && <Badge tone="ok">{t.branch}에서 연결 시험 통과</Badge>}
        {t?.status === 'failed' && <Badge tone="warn">{t.branch}에서 연결 시험 실패</Badge>}
      </div>
      {t?.status === 'failed' && <p className="dim">아래 출력에서 어느 요청이 몇 번 응답을 받았는지 보고 연결 파일을 고친 뒤 다시 시험합니다.</p>}
      {(t?.status === 'passed' || t?.status === 'failed') && t.output && (
        <details className="fold" open={t.status === 'failed'}>
          <summary>
            <span className="fold-title">실행기 출력</span>
          </summary>
          <pre className="setup-out">{t.output}</pre>
        </details>
      )}
      {error && <ErrorBox error={error} title="연결 시험을 시작하지 못했습니다" />}
    </div>
  )
}

/** 아래의 규칙 양식을 펼치고 그리로 옮겨 간다. 준비 단계와 양식이 멀리 떨어져 있어 처음 쓰는 사람이 찾지 못한다 */
function openRuleForm() {
  const box = document.getElementById('rule-form')
  const fold = box?.querySelector('details')
  if (fold) fold.open = true
  box?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
  box?.querySelector<HTMLInputElement>('input[aria-label="지켜야 할 것"]')?.focus({ preventScroll: true })
}

/** AI 없이 화면에서 연결 파일을 쓰고 고친다. 저장하면 직접 쓴 파일이 되어 따로 승인하지 않아도 점검에 쓴다 */
function AdapterEditor({ id, open, onSaved }: { id: string; open: boolean; onSaved: (d: ProjectDetail) => void }) {
  const api = useApi()
  const [text, setText] = useState<string | null>(null)
  const [err, setErr] = useState<Error | null>(null)
  const [saved, setSaved] = useState(false)
  useEffect(() => {
    let live = true
    api.getAdapter?.(id).then(
      (r) => live && setText(r.text ?? ''),
      (e: Error) => live && setErr(e),
    )
    return () => {
      live = false
    }
  }, [api, id])
  if (!api.getAdapter || !api.saveAdapter) return null
  const save = async () => {
    setErr(null)
    setSaved(false)
    let value: unknown
    try {
      value = JSON.parse(text ?? '')
    } catch (e) {
      setErr(new Error(`JSON 문법이 맞지 않습니다. ${(e as Error).message}`))
      return
    }
    try {
      onSaved(await api.saveAdapter!(id, value))
      setSaved(true)
      const fresh = await api.getAdapter!(id)
      setText(fresh.text ?? '')
    } catch (e) {
      setErr(e as Error)
    }
  }
  return (
    <Fold title="화면에서 직접 쓰기" hint="AI 없이 연결 파일을 고칩니다" open={open || saved || !!err}>
      <p>
        아래 내용을 채우고 저장합니다. 저장하면 직접 쓴 파일이 되어 따로 승인하지 않아도 점검에 씁니다. 형식이 틀리면 저장하지 않고 틀린 곳을 알려 드립니다.
      </p>
      <ul className="dim">
        <li>
          <code>steps</code>: 순서대로 보낼 요청. <code>name</code>, <code>method</code>, <code>path</code>, <code>body</code>. 본문의 <code>"$price"</code>는 입력의 price 값으로 바뀝니다.
        </li>
        <li>
          <code>observe</code>: 결과로 읽을 표 이름과 GET 주소. 응답은 행의 배열이어야 합니다.
        </li>
        <li>
          <code>inputSchema</code>: 입력 값(<code>values</code>)마다 종류와 범위. <code>exampleInput</code>: 모든 요청이 한 번은 나가는 예시 입력.
        </li>
        <li>다른 항목과 자세한 뜻은 docs/QUICKSTART.md의 "저장소 연결" 표에 있습니다.</li>
      </ul>
      {text === null && !err ? (
        <Loading what="연결 파일을 읽는 중" />
      ) : (
        <textarea
          className="json-editor"
          aria-label="연결 파일 (adapter.json)"
          spellCheck={false}
          rows={18}
          value={text ?? ''}
          onChange={(e) => {
            setText(e.target.value)
            setSaved(false)
          }}
        />
      )}
      <div className="proposal-actions">
        <ActionButton run={save} busyLabel="저장 중…" className="btn btn-primary" disabled={text === null}>
          저장
        </ActionButton>
        {saved && <span className="dim">저장했습니다. 직접 쓴 파일로 점검에 씁니다.</span>}
      </div>
      {err && <ErrorBox error={err} title="저장하지 못했습니다" />}
    </Fold>
  )
}

function AdapterSummary({ d }: { d: ProjectDetail }) {
  return (
    <div className="adapter-sum">
      {d.steps && d.steps.length > 0 && (
        <div>
          <h3>보낼 요청</h3>
          <ol>
            {d.steps.map((s) => (
              <li key={s}>
                <code>{s}</code>
              </li>
            ))}
          </ol>
        </div>
      )}
      {d.observe && d.observe.length > 0 && (
        <div>
          <h3>결과로 읽을 표</h3>
          <ul>
            {d.observe.map((s) => (
              <li key={s}>
                <code>{s}</code>
              </li>
            ))}
          </ul>
        </div>
      )}
      {d.features && d.features.length > 0 && (
        <div>
          <h3>기능 구분</h3>
          <ul>
            {d.features.map((s) => (
              <li key={s}>
                <code>{s}</code>
              </li>
            ))}
          </ul>
        </div>
      )}
      {d.exampleInput != null && (
        <Fold title="예시 입력">
          <pre className="pre">{JSON.stringify(d.exampleInput, null, 2)}</pre>
        </Fold>
      )}
    </div>
  )
}

/** GitHub에서 받아 온 프로젝트: 어디서 왔는지, 이 PC의 어디에 있는지, 새로 받기 */
function Origin({ id, origin, d, onDone }: { id: string; origin: string; d: ProjectDetail | null; onDone: () => void }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const [done, setDone] = useState(false)
  const refresh = async () => {
    setErr(null)
    setDone(false)
    await api.refreshProject?.(id).then(
      () => {
        setDone(true)
        onDone()
      },
      (e: Error) => setErr(e),
    )
  }
  return (
    <section className="block">
      <div className="block-head">
        <h2>GitHub 저장소</h2>
        {api.refreshProject && (
          <ActionButton run={refresh} busyLabel="받는 중…" className="btn btn-sm">
            GitHub에서 다시 받기
          </ActionButton>
        )}
      </div>
      <dl className="origin">
        <dt>주소</dt>
        <dd>
          <code>{origin}</code>
        </dd>
        {d?.repoDir && (
          <>
            <dt>받아 둔 폴더</dt>
            <dd>
              <code>{d.repoDir}</code>
            </dd>
          </>
        )}
        {d?.adapterFile && (
          <>
            <dt>연결 파일</dt>
            <dd>
              <code>{d.adapterFile}</code>
            </dd>
          </>
        )}
      </dl>
      <p className="hint">새 브랜치나 커밋이 올라왔으면 다시 받으세요. 연결 파일은 이 PC에만 두고 저장소에는 넣지 않습니다. 고치면 이 화면의 등록 상태에 바로 반영됩니다.</p>
      {done && <p className="hint">다시 받았습니다.</p>}
      {err && <ErrorBox error={err} title="받지 못했습니다" />}
    </section>
  )
}

/** 초안을 누가 넣었는지. 터미널에서 직접 넣은 규칙을 AI가 쓴 것처럼 보이지 않게 한다. */
const TRUNK = ['main', 'master', 'develop', 'dev', 'trunk']

/**
 * 연결한 AI에게 연결 파일 초안과 규칙 후보를 맡긴다. 서버가 소스를 읽어 AI에 보내고, 두 브랜치를 실제로 띄워 시험하고,
 * 실패하면 AI에게 고치게 한다. 승인은 하지 않는다. again이면 이미 초안이 있는 상태라 결과를 먼저 보여 주고 다시 맡기기는 접어 둔다.
 */
function AutoSetup({ id, branches, onDone, again }: { id: string; branches: string[]; onDone: () => void; again?: boolean }) {
  const api = useApi()
  const supported = !!api.getSetup && !!api.startSetup && !!api.getAi
  const [ai] = useAsync(() => (api.getAi ? api.getAi() : Promise.resolve(null)), [api])
  const [s, setS] = useState<SetupState | null>(null)
  const work = branches.filter((x) => !TRUNK.includes(x))
  const [a, setA] = useState(work[0] ?? '')
  const [b, setB] = useState(work[1] ?? '')
  const [requirement, setRequirement] = useState('')
  const [error, setError] = useState<Error | null>(null)
  useEffect(() => {
    if (!api.getSetup) return
    let on = true
    void api.getSetup(id).then((x) => on && x && setS(x), () => {})
    return () => {
      on = false
    }
  }, [api, id])
  const running = s?.status === 'running'
  useEffect(() => {
    if (!running || !api.getSetup) return
    const t = window.setInterval(() => {
      void api.getSetup!(id).then((x) => {
        if (!x) return
        setS(x)
        if (x.status !== 'running') onDone()
      }, () => {})
    }, 2000)
    return () => window.clearInterval(t)
    // onDone은 부모가 매번 새로 만든다. 진행 중일 때만 주기를 건다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [running, api, id])
  if (!supported || ai.state !== 'ready' || !ai.data) return null
  const start = async () => {
    setError(null)
    try {
      const x = await api.startSetup!(id, a, b, requirement.trim() || undefined)
      setS(x)
      if (x.status !== 'running') onDone()
    } catch (e) {
      setError(e as Error)
    }
  }
  const engine = ai.data.connected ? `${serviceName(ai.data.provider ?? '')}${ai.data.model ? `, ${ai.data.model}` : ''}` : null
  const last = s?.log?.[s.log.length - 1]?.text
  const form = (
    <div className="setup-form">
      <div className="setup-pick">
        <label>
          <span>브랜치 A</span>
          <select value={a} onChange={(e) => setA(e.target.value)} aria-label="자동 준비 브랜치 A">
            <option value="">고르기</option>
            {branches.map((x) => (
              <option key={x} value={x}>
                {x}
              </option>
            ))}
          </select>
        </label>
        <label>
          <span>브랜치 B</span>
          <select value={b} onChange={(e) => setB(e.target.value)} aria-label="자동 준비 브랜치 B">
            <option value="">고르기</option>
            {branches.map((x) => (
              <option key={x} value={x}>
                {x}
              </option>
            ))}
          </select>
        </label>
      </div>
      <label className="setup-req">
        <span>
          지켜야 할 것 <small>적지 않아도 됩니다</small>
        </span>
        <input type="text" value={requirement} maxLength={500} onChange={(e) => setRequirement(e.target.value)} placeholder="예: 쿠폰과 포인트를 함께 써도 결제 금액은 음수가 되면 안 된다" />
      </label>
      <ul className="setup-know" aria-label="누르기 전에 알아 둘 것">
        <li>
          한 번 누르면 연결한 AI를 최대 {s?.maxAiCalls ?? 4}번 부릅니다.{' '}
          {ai.data.provider === 'local' ? '지금 연결한 것은 이 PC의 모델이라 요금은 나가지 않습니다.' : '유료 서비스면 그만큼 요금이 나갈 수 있습니다.'}
        </li>
        <li>사람이 읽기 전의 AI 초안으로 이 저장소의 앱을 이 PC에서 실제로 빌드해 띄웁니다. 믿을 수 있는 저장소에서만 누르세요.</li>
      </ul>
      <div className="settings-row">
        <ActionButton className="btn btn-primary" busyLabel="시작하는 중…" run={start} disabled={!a || !b || a === b}>
          {again ? 'AI에게 다시 맡기기' : 'AI에게 준비 맡기기'}
        </ActionButton>
        {a && b && a === b && <span className="field-error">서로 다른 브랜치를 골라 주세요</span>}
      </div>
      <p className="field-help">
        누르면 이 저장소의 소스 일부(두 브랜치가 바꾼 파일, 컨트롤러와 거기서 쓰는 클래스, 설정 파일. 설정의 비밀 값은 가립니다)를 연결한 AI({engine})에 보내고, 두 브랜치를 이 PC에서 실제로 빌드해 띄워 봅니다. 몇 분 걸립니다. AI가 쓴 초안과 규칙 후보는 직접 읽고 승인해야 점검에 쓰입니다.
      </p>
      {error && <ErrorBox error={error} title="시작하지 못했습니다" />}
    </div>
  )
  return (
    <div className="setup">
      {!again && <strong>앱에서 바로 준비하기</strong>}
      {!ai.data.connected && (
        <p>
          AI를 연결해 두면 이 화면에서 버튼 하나로 연결 파일 초안과 규칙 후보를 받을 수 있습니다. <a href={href('/settings')}>AI 연결하기</a>
        </p>
      )}
      {running && (
        <p role="status">
          <span className="spinner" aria-hidden /> {last ?? '준비하는 중'}
          <span className="dim"> {s?.a} 와 {s?.b}</span>
        </p>
      )}
      {!running && s && s.status !== 'idle' && <SetupResult s={s} />}
      {ai.data.connected && !running && (again ? <Fold title="AI에게 다시 맡기기" hint="지금 초안을 새 초안으로 바꿉니다">{form}</Fold> : form)}
    </div>
  )
}

/** 마지막 자동 준비가 어떻게 끝났는지: 연결 시험 결과와 규칙 후보 */
function SetupResult({ s }: { s: SetupState }) {
  if (s.status === 'failed')
    return (
      <div className="fail-next" role="alert">
        <p className="field-error">자동 준비를 끝내지 못했습니다. {s.error?.message}</p>
        {s.error?.code && <GuideHint code={s.error.code} from={currentPath()} />}
        <p>AI 없이도 이어 갈 수 있습니다. 아래에 나온 파일을 직접 채우면 같은 단계로 넘어갑니다.</p>
      </div>
    )
  const refused = s.rules?.filter((r) => r.status === 'refused') ?? []
  const drafted = s.rules?.filter((r) => r.status === 'pending') ?? []
  return (
    <div className="setup-result">
      <p>
        <Badge tone={s.trialPassed ? 'ok' : 'warn'}>{s.trialPassed ? '연결 시험 통과' : '연결 시험 실패'}</Badge>{' '}
        {s.trialPassed
          ? `${s.a} 와 ${s.b} 를 실제로 띄워 예시 입력을 보냈고 요청과 관측이 모두 동작했습니다.`
          : '초안은 썼지만 실제로 띄워 보니 동작하지 않았습니다. 아래 출력을 보고 다시 맡기거나 연결 파일을 직접 고쳐 주세요.'}
        {s.filesSent != null && (
          <span className="ai-basis">
            AI에 보낸 소스 파일 {s.filesSent}개{s.filesNotSent ? `, 보내지 않은 파일 ${s.filesNotSent}개` : ''}, AI 호출 {s.aiCalls ?? 0}번
          </span>
        )}
      </p>
      {s.trials?.map((t) => (
        <Fold key={t.branch} title={`${t.branch} 시험 출력`} hint={t.ok ? '통과' : '실패'} open={!t.ok}>
          <pre className="setup-out">{t.output}</pre>
        </Fold>
      ))}
      {drafted.length > 0 && <p>규칙 후보 {drafted.length}개를 초안으로 넣었습니다. 2단계에서 읽고 승인해 주세요.</p>}
      {refused.map((r, i) => (
        <p key={i} className="dim">
          규칙 후보 {r.id ?? ''} 은(는) 연결 파일과 맞지 않아 넣지 않았습니다: {r.reason}
        </p>
      ))}
    </div>
  )
}

function draftSource(by: { tool: string; model?: string | null }): string {
  if (by.tool === 'terminal') return '직접 작성(터미널에서 넣음)'
  if (by.tool === 'screen') return '직접 작성(화면에서 넣음)'
  if (by.tool === 'claude-code') return by.model ? `Claude Code (${by.model})` : 'Claude Code'
  const tool = serviceName(by.tool)
  return by.model ? `${tool} (${by.model})` : tool
}

type RuleKind = 'each' | 'unique' | 'group' | 'perInput' | 'noOverlap'
const RULE_KINDS: { kind: RuleKind; label: string; hint: string }[] = [
  { kind: 'each', label: '각 행의 값 비교', hint: '표의 모든 행에서 한 필드가 조건을 지켜야 합니다. 예: 결제 금액은 0 이상' },
  { kind: 'unique', label: '중복 없음', hint: '고른 필드 조합이 표에 한 번만 나와야 합니다. 예: 같은 학생에게 같은 공지는 한 번' },
  { kind: 'group', label: '묶어서 개수·합계 비교', hint: '같은 값끼리 묶은 행 수나 합계가 조건을 지켜야 합니다. 예: 방마다 예약은 3건 이하' },
  { kind: 'perInput', label: '입력의 대상마다 행 수 비교', hint: '입력에 적은 대상마다 일치하는 행 수가 조건을 지켜야 합니다. 예: 신청한 학생마다 알림 1건' },
  { kind: 'noOverlap', label: '구간 겹침 없음', hint: '같은 대상의 시작~끝 구간이 서로 겹치면 안 됩니다(맞닿는 것은 허용). 예: 한 방의 예약 시간' },
]
const OPS: { op: string; label: string }[] = [
  { op: '>=', label: '이상 (>=)' },
  { op: '<=', label: '이하 (<=)' },
  { op: '==', label: '같음 (==)' },
  { op: '!=', label: '다름 (!=)' },
  { op: '>', label: '초과 (>)' },
  { op: '<', label: '미만 (<)' },
]
const list = (t: string) =>
  t
    .split(',')
    .map((x) => x.trim())
    .filter(Boolean)
/** 비교할 값: 숫자면 숫자, "$이름"이면 입력 값, 나머지는 글자 그대로 */
const rightValue = (t: string): unknown => (t.trim() !== '' && !Number.isNaN(Number(t.trim())) ? Number(t.trim()) : t.trim())

/** AI 없이 양식으로 규칙을 쓴다. 넣으면 초안이 되고, 서버가 만든 문장을 읽어 보고 승인한다 */
function RuleForm({ id, tables, taken, open, onAdded }: { id: string; tables: string[]; taken: string[]; open: boolean; onAdded: (s: RuleSet) => void }) {
  const api = useApi()
  const [kind, setKind] = useState<RuleKind>('each')
  const [requirement, setRequirement] = useState('')
  const [ruleId, setRuleId] = useState('')
  const [table, setTable] = useState(tables[0] ?? '')
  const [f, setF] = useState<Record<string, string>>({ op: '>=', aggregate: 'count' })
  const [err, setErr] = useState<Error | null>(null)
  const [added, setAdded] = useState<string | null>(null)
  if (!api.draftRule) return null
  const set = (k: string) => (e: { target: { value: string } }) => setF((x) => ({ ...x, [k]: e.target.value }))
  const v = (k: string) => (f[k] ?? '').trim()
  const auto = `RULE_${taken.length + 1}`
  const build = (): Record<string, unknown> => {
    const id2 = ruleId.trim() || (taken.includes(auto) ? `RULE_${Date.now() % 100000}` : auto)
    const base: Record<string, unknown> = { id: id2, title: requirement.trim().slice(0, 200), type: kind, table }
    switch (kind) {
      case 'each':
        return { ...base, subject: list(v('subject')), field: v('field'), op: v('op'), right: rightValue(v('right')) }
      case 'unique':
        return { ...base, by: list(v('by')) }
      case 'group':
        return { ...base, by: list(v('by')), aggregate: v('aggregate'), ...(v('aggregate') === 'sum' ? { field: v('field') } : {}), op: v('op'), right: rightValue(v('right')) }
      case 'perInput':
        return { ...base, values: v('values'), ...(v('itemField') ? { itemField: v('itemField') } : {}), field: v('field'), op: v('op'), right: rightValue(v('right')) }
      case 'noOverlap':
        return { ...base, by: list(v('by')), subject: list(v('subject')), start: v('start'), end: v('end') }
    }
  }
  const save = async () => {
    setErr(null)
    setAdded(null)
    try {
      const rule = build()
      onAdded(await api.draftRule!(id, requirement.trim(), rule))
      setAdded(String(rule.id))
      setRequirement('')
      setRuleId('')
    } catch (e) {
      setErr(e as Error)
    }
  }
  const field = (k: string, label: string, help: string, placeholder = '') => (
    <label className="rule-field" key={k}>
      <span>{label}</span>
      <input type="text" value={f[k] ?? ''} onChange={set(k)} placeholder={placeholder} aria-label={label} />
      <small className="dim">{help}</small>
    </label>
  )
  const compare = (
    <>
      <label className="rule-field">
        <span>조건</span>
        <select value={f.op} onChange={set('op')} aria-label="조건">
          {OPS.map((o) => (
            <option key={o.op} value={o.op}>
              {o.label}
            </option>
          ))}
        </select>
      </label>
      {field('right', '비교할 값', '숫자, 글자, 또는 입력 값("$이름")', '0')}
    </>
  )
  return (
    <Fold title="양식으로 규칙 쓰기" hint="AI 없이 종류를 고르고 칸을 채웁니다" open={open || !!added || !!err}>
      <div className="rule-form">
        <label className="rule-field">
          <span>지켜야 할 것</span>
          <input type="text" value={requirement} maxLength={500} onChange={(e) => setRequirement(e.target.value)} placeholder="예: 결제 금액은 음수가 될 수 없다" aria-label="지켜야 할 것" />
          <small className="dim">한 문장으로 적습니다. 규칙의 제목이 됩니다.</small>
        </label>
        <label className="rule-field">
          <span>종류</span>
          <select value={kind} onChange={(e) => setKind(e.target.value as RuleKind)} aria-label="규칙 종류">
            {RULE_KINDS.map((k) => (
              <option key={k.kind} value={k.kind}>
                {k.label}
              </option>
            ))}
          </select>
          <small className="dim">{RULE_KINDS.find((k) => k.kind === kind)?.hint}</small>
        </label>
        <label className="rule-field">
          <span>표</span>
          <select value={table} onChange={(e) => setTable(e.target.value)} aria-label="볼 표">
            {tables.map((t) => (
              <option key={t} value={t}>
                {t}
              </option>
            ))}
          </select>
          <small className="dim">연결 파일 observe의 표입니다. 필드 이름은 연결 시험 출력의 행에서 볼 수 있습니다.</small>
        </label>
        {kind === 'each' && (
          <>
            {field('subject', '행을 구분하는 필드', '쉼표로 여러 개. 위반 행을 가리킬 때 씁니다', 'id')}
            {field('field', '확인할 필드', '그 행에서 조건을 볼 필드', 'payable')}
            {compare}
          </>
        )}
        {kind === 'unique' && field('by', '겹치면 안 되는 필드', '쉼표로 여러 개. 이 조합이 한 번만 나와야 합니다', 'studentId, noticeId')}
        {kind === 'group' && (
          <>
            {field('by', '묶을 필드', '쉼표로 여러 개', 'roomId')}
            <label className="rule-field">
              <span>셀 것</span>
              <select value={f.aggregate} onChange={set('aggregate')} aria-label="셀 것">
                <option value="count">행 수</option>
                <option value="sum">필드 합계</option>
              </select>
            </label>
            {v('aggregate') === 'sum' && field('field', '더할 필드', '합계를 낼 숫자 필드', 'amount')}
            {compare}
          </>
        )}
        {kind === 'perInput' && (
          <>
            {field('values', '입력의 대상 목록', '입력 값 이름을 "$이름"으로', '$students')}
            {field('itemField', '대상에서 꺼낼 필드', '대상이 객체일 때만. 비워도 됩니다', 'id')}
            {field('field', '표에서 맞춰 볼 필드', '대상과 같은 값이 든 표의 필드', 'studentId')}
            {compare}
          </>
        )}
        {kind === 'noOverlap' && (
          <>
            {field('by', '같은 대상으로 볼 필드', '쉼표로 여러 개. 이 값이 같은 행끼리 봅니다', 'roomId')}
            {field('subject', '행을 구분하는 필드', '쉼표로 여러 개', 'id')}
            {field('start', '시작 필드', '구간의 시작', 'start')}
            {field('end', '끝 필드', '구간의 끝', 'end')}
          </>
        )}
        <label className="rule-field">
          <span>규칙 id</span>
          <input type="text" value={ruleId} onChange={(e) => setRuleId(e.target.value.toUpperCase())} placeholder={auto} aria-label="규칙 id" />
          <small className="dim">대문자, 숫자, _만. 비우면 {auto}</small>
        </label>
      </div>
      <div className="proposal-actions">
        <ActionButton run={save} busyLabel="넣는 중…" className="btn btn-primary" disabled={!requirement.trim() || !table}>
          규칙 초안 넣기
        </ActionButton>
        {added && <span className="dim">{added}를 넣었습니다. 위 목록에서 문장을 읽어 보고 승인하세요.</span>}
      </div>
      {err && <ErrorBox error={err} title="규칙을 넣지 못했습니다" />}
    </Fold>
  )
}

function RuleRow({ projectId, r, onChange }: { projectId: string; r: ProjectRule; onChange: (s: RuleSet) => void }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const decide = (d: 'adopted' | 'rejected') => async () => {
    setErr(null)
    await api.decideRule(projectId, r.id, d).then(onChange, setErr)
  }
  return (
    <article className="proposal">
      <header>
        <h3>{r.requirement}</h3>
        <DecisionLine d={r.decision} />
      </header>
      <p className="dim">검사 방법: {r.readable}</p>
      {r.draftedBy && <p className="dim">초안: {draftSource(r.draftedBy)}</p>}
      {r.draftedBy?.inferred && (
        <p className="ai-note">
          <span className="ai-tag">AI가 제안한 후보</span> 사람이 말한 요구사항이 아니라 AI가 코드를 읽고 제안했습니다. 이 프로젝트가 정말 지켜야 하는 것인지 확인하고 승인하세요.
          {r.draftedBy.basis && <span className="ai-basis">근거: {r.draftedBy.basis}</span>}
        </p>
      )}
      {r.decision.status === 'pending' && (
        <div className="proposal-actions">
          <ActionButton run={decide('adopted')} busyLabel="저장 중…" className="btn btn-primary">
            규칙 승인
          </ActionButton>
          <ActionButton run={decide('rejected')} busyLabel="저장 중…">
            거절
          </ActionButton>
        </div>
      )}
      {err && <ErrorBox error={err} title="저장하지 못했습니다" />}
    </article>
  )
}

/**
 * 내 저장소를 연결하는 순서. 저장소 경로는 화면에서 받지 않으므로 이 컴퓨터의 터미널과 Claude Code에서 한다.
 * 서버가 자기 위치를 알려 주면(API v1.3 /api/system) 그대로 붙여 넣을 수 있는 명령을 보여 준다.
 */
export function RegisterHelp({ supported }: { supported: boolean }) {
  const api = useApi()
  const [sys] = useAsync(() => api.getSystem?.() ?? Promise.resolve(null), [api])
  if (!supported)
    return (
      <div className="register">
        <p className="hint">지금 켜진 서버는 터미널 등록을 지원하지 않습니다. 서버 설정(application.yml)의 projects에 추가하세요.</p>
      </div>
    )
  const s = sys.state === 'ready' ? sys.data : null
  const cli = s?.cli ?? 'server/bin/mergeguard'
  return (
    <div className="register">
      <p>Spring Boot 저장소면 됩니다(Gradle 또는 Maven). 저장소 코드는 바꾸지 않고, 등록하면 이 목록에 나타납니다.</p>
      <ol className="steps">
        <li>
          <strong>Claude Code 안에서 MergeGuard 플러그인 설치</strong> <span className="dim">처음 한 번</span>
          <CommandLine text={`/plugin marketplace add ${s?.plugin ?? '<MergeGuard 폴더>/plugin'}`} />
          <CommandLine text="/plugin install mergeguard@mergeguard-local" />
        </li>
        <li>
          <strong>내 저장소에서 Claude Code를 열고 입력</strong>
          <CommandLine text="/mergeguard:setup" />
          <span className="dim">Claude가 API와 두 브랜치를 읽고 연결 파일을 만들어 등록하고, 한 브랜치를 실제로 띄워 연결을 확인합니다.</span>
        </li>
        <li>
          <strong>지켜야 할 규칙을 말로 적기</strong>
          <CommandLine text="/mergeguard:rules 재고는 입고한 수량보다 많아질 수 없다" />
          <span className="dim">Claude가 초안을 쓰고, 이 화면에서 읽고 승인한 규칙만 판정에 씁니다. 규칙을 직접 썼다면 mergeguard draft-rule로 넣습니다.</span>
        </li>
      </ol>
      <p className="dim">연결 파일을 직접 썼다면 저장소 폴더에서 등록하고 연결을 시험합니다.</p>
      <CommandLine text={`${cli} register`} />
      <CommandLine text={`${cli} try <프로젝트 ID> <브랜치>`} />
    </div>
  )
}
