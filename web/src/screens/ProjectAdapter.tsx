import { useEffect, useState } from 'react'
import type { ObservedTable, ProjectDetail, SetupState, TrialState } from '../api/types'
import { serviceName } from '../components/Ai'
import { GuideHint } from '../components/Guide'
import { ActionButton, Badge, ErrorBox, Fold, Loading } from '../components/ui'
import { currentPath } from '../guides/guides'
import { useApi, useAsync } from '../hooks'
import { href } from '../router'
import { emptyDoc, needsProjectDir, obviousProjectDir, problems, projectDirOf, setProjectDir, type AdapterScanResult, type Doc } from '../model/adapterForm'
import { AdapterForm } from './AdapterForm'

/** 프로젝트 화면의 연결 파일 부분: 연결 시험, 직접 쓰기, 요약, AI에게 맡기기 */

const TRUNK = ['main', 'master', 'develop', 'dev', 'trunk']

/** 지금 연결 파일로 한 브랜치를 빌드해 띄우고 예시 입력을 보내 본다. AI를 부르지 않는다 */
export function TrialBox({ id, branches, onTrial }: { id: string; branches: string[]; onTrial?: (t: TrialState) => void }) {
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
  // 규칙 양식이 관측한 필드를 고르게 하려고 위로 알린다
  useEffect(() => {
    if (t) onTrial?.(t)
    // onTrial은 부모가 매번 새로 만든다
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [t])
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
      {t?.status === 'passed' && (t.observed?.length ?? 0) > 0 && (
        <div className="observed" aria-label="연결 시험에서 관측한 표">
          <p className="dim">요청을 다 보낸 뒤 읽은 표입니다. 규칙은 이 필드 이름으로 씁니다.</p>
          {t.observed!.map((o) => (
            <ObservedRows key={o.table} o={o} />
          ))}
        </div>
      )}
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

const cellText = (v: unknown) => (v === null || v === undefined ? '' : typeof v === 'object' ? JSON.stringify(v) : String(v))

/** 관측한 표 하나. 실행기가 앞의 몇 행만 알려 주므로 전체 행 수를 함께 적는다 */
export function ObservedRows({ o }: { o: ObservedTable }) {
  return (
    <div className="observed-table">
      <h4>
        <code>{o.table}</code> <span className="dim">{o.count}행{o.count > o.rows.length && o.rows.length > 0 ? `, 앞의 ${o.rows.length}행` : ''}</span>
      </h4>
      {o.rows.length === 0 ? (
        <p className="dim">행이 없습니다. 예시 입력으로는 이 표에 아무것도 생기지 않았습니다. 필드 이름을 보려면 행이 생기는 예시 입력으로 바꿔 보세요.</p>
      ) : (
        <div className="table-scroll">
          <table className="data" aria-label={`${o.table} 표의 관측한 행`}>
            <thead>
              <tr>
                {o.fields.map((f) => (
                  <th key={f} scope="col">
                    {f}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {o.rows.map((r, i) => (
                <tr key={i}>
                  {o.fields.map((f) => (
                    <td key={f}>{cellText(r[f])}</td>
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

/**
 * AI 없이 화면에서 연결 파일을 쓰고 고친다. 저장하면 직접 쓴 파일이 되어 따로 승인하지 않아도 점검에 쓴다.
 * 양식과 JSON 글상자는 같은 내용의 두 모습이다. 양식에서 고치면 글상자가, 글상자에서 고치면 양식이 따라 바뀐다.
 */
export function AdapterEditor({ id, open, onSaved }: { id: string; open: boolean; onSaved: (d: ProjectDetail) => void }) {
  const api = useApi()
  const [text, setText] = useState<string | null>(null)
  const [doc, setDoc] = useState<Doc>(emptyDoc)
  // 글상자의 글이 JSON으로 읽히지 않는 동안에는 양식을 마지막으로 읽힌 내용에 둔다
  const [syntax, setSyntax] = useState<string | null>(null)
  const [err, setErr] = useState<Error | null>(null)
  const [saved, setSaved] = useState(false)
  const [scan, setScan] = useState<AdapterScanResult | null>(null)
  const [placed, setPlaced] = useState(false)
  const load = (t: string) => {
    setText(t)
    if (t.trim() === '') {
      setDoc(emptyDoc())
      setSyntax(null)
      return
    }
    try {
      const v: unknown = JSON.parse(t)
      if (typeof v !== 'object' || v === null || Array.isArray(v)) throw new Error('연결 파일은 { }로 싸인 묶음이어야 합니다')
      setDoc(v as Doc)
      setSyntax(null)
    } catch (e) {
      setSyntax((e as Error).message)
    }
  }
  useEffect(() => {
    let live = true
    api.getAdapter?.(id).then(
      (r) => live && load(r.text ?? ''),
      (e: Error) => live && setErr(e),
    )
    // 찾은 주소는 없어도 양식을 쓸 수 있다. 예전 서버나 읽지 못한 저장소에서는 조용히 넘어간다
    api.scanAdapter?.(id).then(
      (r) => live && setScan(r),
      () => {},
    )
    return () => {
      live = false
    }
  }, [api, id])
  if (!api.getAdapter || !api.saveAdapter) return null
  const change = (d: Doc) => {
    setDoc(d)
    setText(JSON.stringify(d, null, 2))
    setSyntax(null)
    setSaved(false)
  }
  // 고를 것이 하나뿐인 하위 폴더는 넣어 둔다. 이미 채워 둔 파일은 바꾸지 않고 양식이 고르라고 알린다
  if (scan && text !== null && !syntax && !placed) {
    setPlaced(true)
    const dir = obviousProjectDir(scan)
    if (dir && text.trim() === '' && projectDirOf(doc) === null) setDoc(setProjectDir(doc, dir))
  }
  const todo = syntax ? [] : [...(needsProjectDir(doc, scan) ? ['점검할 폴더를 골라야 합니다.'] : []), ...problems(doc)]
  const save = async () => {
    setErr(null)
    setSaved(false)
    if (syntax) {
      setErr(new Error(`JSON 문법이 맞지 않습니다. ${syntax}`))
      return
    }
    try {
      onSaved(await api.saveAdapter!(id, doc))
      setSaved(true)
      const fresh = await api.getAdapter!(id)
      load(fresh.text ?? '')
    } catch (e) {
      setErr(e as Error)
    }
  }
  return (
    <Fold title="화면에서 직접 쓰기" hint="AI 없이 양식으로 연결 파일을 채웁니다" open={open || saved || !!err}>
      <p>
        저장소에서 찾은 주소를 골라 넣고, 빈 칸을 채운 뒤 저장합니다. 저장하면 직접 쓴 파일이 되어 따로 승인하지 않아도 점검에 씁니다. 형식이 틀리면 저장하지 않고 틀린 곳을 알려 드립니다.
      </p>
      {text === null && !err ? (
        <Loading what="연결 파일을 읽는 중" />
      ) : (
        <>
          {syntax ? <p className="af-warn">아래 JSON 글상자의 문법이 맞지 않아 양식을 잠시 멈췄습니다. 글상자를 고치면 다시 이어집니다.</p> : <AdapterForm doc={doc} onDoc={change} scan={scan} />}
          <Fold title="JSON으로 직접 고치기" hint="양식에 없는 항목(로그인 머리글, 환경 변수, 함께 띄울 DB 등)은 여기서 적습니다" open={!!syntax}>
            <ul className="dim">
              <li>
                <code>steps</code>: 순서대로 보낼 요청. <code>observe</code>: 결과로 읽을 표. <code>inputSchema</code>와 <code>exampleInput</code>: 입력 값의 형식과 예시. 위 양식과 같은 내용입니다.
              </li>
              <li>
                양식에 없는 항목: <code>headers</code>, <code>env</code>, <code>services</code>, 단계의 <code>save</code>와 <code>saveKey</code>, <code>resetPath</code>, <code>readyPath</code>, <code>buildSeconds</code> 등. 뜻은{' '}
                <a href="https://github.com/mergeguard-dev/MergeGuard/blob/main/docs/QUICKSTART.md#3-저장소-연결" target="_blank" rel="noreferrer">
                  QUICKSTART의 "저장소 연결" 표
                </a>
                에 있습니다. 양식은 이 항목들을 건드리지 않습니다.
              </li>
            </ul>
            <textarea
              className="json-editor"
              aria-label="연결 파일 (adapter.json)"
              spellCheck={false}
              rows={18}
              value={text ?? ''}
              onChange={(e) => {
                load(e.target.value)
                setSaved(false)
              }}
            />
            {syntax && <p className="field-error">JSON 문법: {syntax}</p>}
          </Fold>
        </>
      )}
      {todo.length > 0 && (
        <ul className="af-todo" aria-label="저장하기 전에 채울 것">
          {todo.map((t) => (
            <li key={t}>{t}</li>
          ))}
        </ul>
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

export function AdapterSummary({ d }: { d: ProjectDetail }) {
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

/**
 * 연결한 AI에게 연결 파일 초안과 규칙 후보를 맡긴다. 서버가 소스를 읽어 AI에 보내고, 두 브랜치를 실제로 띄워 시험하고,
 * 실패하면 AI에게 고치게 한다. 승인은 하지 않는다. again이면 이미 초안이 있는 상태라 결과를 먼저 보여 주고 다시 맡기기는 접어 둔다.
 */
export function AutoSetup({ id, branches, onDone, again }: { id: string; branches: string[]; onDone: () => void; again?: boolean }) {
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
        <li>사람이 읽기 전의 초안으로 이 저장소의 앱을 이 PC에서 실제로 빌드해 띄웁니다. 믿을 수 있는 저장소에서만 누르세요.</li>
      </ul>
      <div className="settings-row">
        <ActionButton className="btn btn-primary" busyLabel="시작하는 중…" run={start} disabled={!a || !b || a === b}>
          {again ? 'AI에게 다시 맡기기' : 'AI에게 준비 맡기기'}
        </ActionButton>
        {a && b && a === b && <span className="field-error">서로 다른 브랜치를 골라 주세요</span>}
      </div>
      <p className="field-help">
        누르면 이 저장소의 소스 일부(두 브랜치가 바꾼 파일, 컨트롤러와 거기서 쓰는 클래스, 설정 파일. 비밀번호나 키로 보이는 값은 가리지만 모두 찾아내지는 못합니다)를 연결한 AI({engine})에 보내고, 두 브랜치를 이 PC에서 실제로 빌드해 띄워 봅니다. 몇 분 걸립니다. AI가 쓴 초안과 규칙 후보는 직접 읽고 승인해야 점검에 쓰입니다.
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
