import { useEffect, useState } from 'react'
import type { Analysis, Proposal, RunSummary, StateAccess } from '../api/types'
import { CommandLine, EvidenceList, ProposalCard, engineName } from '../components/Ai'
import { GuideHint } from '../components/Guide'
import { ActionButton, Badge, Branch, Empty, ErrorBox, Fold, Loading, StatusIcon } from '../components/ui'
import { guidePath } from '../guides/guides'
import { useAnalysis, useApi, useAsync } from '../hooks'
import { formatMs, formatTime } from '../model/labels'
import { listVerdict } from '../model/story'
import { href, navigate } from '../router'
import { CancelAnalysis } from './RunList'

/** #/analyses/<id>: Claude가 두 브랜치를 읽고 제안한 것과 사람이 정할 것 */
export function AnalysisScreen({ id, without = null }: { id: string; without?: string | null }) {
  const [a, set] = useAnalysis(id)
  if (a.state === 'loading') return <Loading what="분석을 불러오는 중" />
  if (a.state === 'error')
    return (
      <div className="page">
        <ErrorBox error={a.error} />
      </div>
    )
  return <AnalysisView a={a.data} onChange={set} without={without} />
}

export function AnalysisView({ a, onChange, without = null }: { a: Analysis; onChange: (a: Analysis) => void; without?: string | null }) {
  const api = useApi()
  const [fallbackErr, setFallbackErr] = useState<Error | null>(null)
  // 연결한 AI가 답하지 못했을 때 같은 두 브랜치로 AI 없이 이어 간다
  const goWithoutAi = async () => {
    setFallbackErr(null)
    try {
      const n = await api.createAnalysis({ projectId: a.projectId, a: a.refs.a, b: a.refs.b, engine: 'builtin' })
      navigate(`/analyses/${n.id}?without=${encodeURIComponent(a.error?.code ?? 'AI_FAILED')}`)
    } catch (e) {
      setFallbackErr(e as Error)
    }
  }
  // 제안으로 돌린 점검의 결과를 제안 옆에 적기 위해 이력을 읽는다. 못 읽어도 화면은 그대로 쓴다
  const [runList] = useAsync(() => api.listRuns().catch(() => []), [api, a.proposals.map((p) => p.runIds.join()).join('|')])
  // "모두 점검"이 진행 상황을 다시 읽을 때마다 아래 제안 줄도 같은 목록을 쓴다(위 표만 바뀌고 줄에는 "점검 중"이 남던 것)
  const [polled, setPolled] = useState<RunSummary[] | null>(null)
  const runs = polled ?? (runList.state === 'ready' ? runList.data : undefined)
  // 직접 등록한 프로젝트는 사람이 승인한 규칙이 있어야 점검할 수 있다. 없으면 실행 버튼 대신 할 일을 알려 준다
  const [rules] = useAsync(() => (a.domain === 'custom' ? api.getRules(a.projectId).catch(() => null) : Promise.resolve(null)), [api, a.projectId, a.domain])
  const ruleSet = rules.state === 'ready' ? rules.data : null
  const needsRule = !!ruleSet?.editable && !ruleSet.rules.some((r) => r.decision.status === 'adopted')
  const inputs = a.proposals.filter((p) => p.type === 'input')
  const rest = a.proposals.filter((p) => p.type !== 'input')
  // AI 없이 서버가 만든 것(engine.tool이 mergeguard)은 AI가 한 일처럼 적지 않는다.
  const builtin = a.engine?.tool === 'mergeguard'
  // 설정에서 연결한 AI는 서버가 직접 부른다. Claude Code처럼 변경 요약을 내지 않고 시험 상황만 제안한다.
  const connected = !!a.engine && !builtin && a.engine.tool !== 'claude-code'
  const head = connected && a.status !== 'failed' ? (a.status === 'done'
    ? { tone: 'info' as const, word: '제안 준비', title: `연결한 AI가 시험할 상황 ${inputs.length}개를 제안했습니다` }
    : { tone: 'busy' as const, word: '만드는 중', title: '연결한 AI가 두 브랜치의 변경을 읽고 있습니다' })
    : builtin && a.status === 'done' ? { tone: 'info' as const, word: '입력 준비', title: `시험할 상황 ${inputs.length}개를 자동으로 만들었습니다` } : {
    requested: { tone: 'busy', word: '시작 대기', title: 'Claude Code에서 분석을 시작하세요' },
    in_progress: { tone: 'busy', word: '분석 중', title: 'Claude가 두 브랜치의 변경을 읽고 있습니다' },
    failed: { tone: 'bad', word: '분석 실패', title: '분석을 끝내지 못했습니다' },
    done: { tone: 'info', word: '분석 완료', title: a.ai?.interactions.length ? `함께 켜지면 부딪힐 수 있는 곳 ${a.ai.interactions.length}곳을 찾았습니다` : '부딪힐 만한 곳을 찾지 못했습니다' },
  }[a.status] as { tone: 'busy' | 'bad' | 'info'; word: string; title: string }
  return (
    <div className="page">
      <section className={`verdict verdict-${head.tone}`}>
        <div className="crumbs">
          <a href={href('/')}>점검 이력</a>
          <span aria-hidden>/</span>
          <span>변경 분석</span>
          <span className="dim">
            {formatTime(a.createdAt)}
            {a.durationMs != null && `, ${formatMs(a.durationMs)}`}
          </span>
        </div>
        <div className="verdict-main">
          <p className="verdict-word">
            {a.status === 'in_progress' ? <span className="spinner" aria-hidden /> : <StatusIcon tone={head.tone} />}
            {head.word}
          </p>
          <h1>{head.title}</h1>
          {a.ai && <p className="verdict-detail">{a.ai.summary}</p>}
          {a.error && <p className="verdict-detail">{a.error.message}</p>}
          <p className="verdict-branches">
            <Branch side="A" name={a.refs.a} />
            <span className="dim">와</span>
            <Branch side="B" name={a.refs.b} />
          </p>
        </div>
        {a.status === 'requested' && (
          <div className="handoff">
            <p>이 프로젝트 폴더에서 Claude Code를 열고 아래 명령을 실행하면 이어집니다. 이 화면은 자동으로 바뀝니다.</p>
            <CommandLine text={`/mergeguard:check ${a.id}`} />
            <p className="hint">
              Claude Code를 쓰지 않으려면 이 대기 항목을 지울 수 있습니다. <CancelAnalysis a={a} onDone={() => navigate('/')} label="대기 취소하고 지우기" />
            </p>
          </div>
        )}
      </section>

      {without && a.status !== 'failed' && (
        <div className="banner banner-warn" role="status">
          <strong>AI 없이 만들었습니다.</strong>
          <span>
            AI가 답하지 못해 멈추지 않고 MergeGuard가 직접 시험 입력을 만들었습니다. 판정은 어느 쪽이든 실행 결과로 합니다. <a href={href(guidePath(without, `/analyses/${a.id}`))}>AI가 왜 답하지 못했는지 보기</a>
          </span>
        </div>
      )}
      {a.status === 'failed' && (
        <div className="fail-next">
          {a.error?.code && <GuideHint code={a.error.code} from={`/analyses/${a.id}`} />}
          <div className="proposal-actions">
            {connected && (
              <ActionButton run={goWithoutAi} busyLabel="만드는 중…" className="btn btn-primary">
                AI 없이 이어 가기
              </ActionButton>
            )}
            <a className={connected ? 'btn' : 'btn btn-primary'} href={href(`/new?project=${a.projectId}&a=${encodeURIComponent(a.refs.a)}&b=${encodeURIComponent(a.refs.b)}`)}>
              다시 맡기기
            </a>
          </div>
          {fallbackErr && <ErrorBox error={fallbackErr} title="AI 없이 만들지 못했습니다" />}
        </div>
      )}

      {(a.git || a.ai) && (
        <section className="block">
          <div className="block-head">
            <h2>두 브랜치가 바꾼 것</h2>
            {a.git && (
              <Badge tone={a.git.merge === 'clean' ? 'ok' : 'warn'}>{a.git.merge === 'clean' ? 'Git 충돌 없음' : `Git 충돌 파일 ${a.git.conflictFiles.length}개`}</Badge>
            )}
          </div>
          <div className="sides">
            {(['A', 'B'] as const).map((side) => {
              const g = a.git?.changes.find((c) => c.side === side)
              const x = a.ai?.changes.find((c) => c.side === side)
              return (
                <div key={side} className={`side-col side-col-${side}`}>
                  <h3>
                    <Branch side={side} name={side === 'A' ? a.refs.a : a.refs.b} />
                  </h3>
                  {x && <p>{x.summary}</p>}
                  {x && <Access title="읽는 상태" list={x.reads ?? []} />}
                  {x && <Access title="쓰는 상태" list={x.writes ?? []} />}
                  {g && (
                    <Fold title={`바뀐 파일 ${g.files.length}개`}>
                      <ul className="files">
                        {g.files.map((f) => (
                          <li key={f.path}>
                            <code>{f.path}</code>
                            <span className="num">
                              +{f.added} −{f.removed}
                            </span>
                          </li>
                        ))}
                      </ul>
                    </Fold>
                  )}
                </div>
              )
            })}
          </div>
        </section>
      )}

      {a.ai && a.ai.interactions.length > 0 && (
        <section className="block">
          <h2>부딪힐 수 있는 곳</h2>
          <ul className="interactions">
            {a.ai.interactions.map((i) => (
              <li key={i.id}>
                <h3>{i.title}</h3>
                <p>{i.reason}</p>
                <p className="dim">두 브랜치가 함께 건드리는 상태: {i.state}</p>
                {i.evidence?.length > 0 && (
                  <Fold title={`근거 ${i.evidence.length}개`}>
                    <EvidenceList items={i.evidence} />
                  </Fold>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}

      {(a.status === 'done' || a.proposals.length > 0) && (
        <section className="block">
          <div className="block-head">
            <h2>{builtin ? '자동으로 만든 시험 상황' : connected ? 'AI가 제안한 시험 상황' : 'Claude가 제안한 시험 상황'}</h2>
            <span className="dim">
              {builtin ? '실제로 돌려 봐야 문제인지 알 수 있습니다. AI를 쓰지 않고 정해진 방법으로 만들었습니다.' : '실제로 돌려 봐야 문제인지 알 수 있습니다. 판정은 AI가 하지 않습니다.'}
            </span>
          </div>
          {inputs.length === 0 ? (
            <Empty title="제안한 상황이 없습니다">
              <a href={href(`/new?project=${a.projectId}`)}>직접 입력을 골라 점검하기</a>
            </Empty>
          ) : (
            <>
              {needsRule && (
                <p className="banner banner-warn" role="status">
                  <span>
                    <strong>아직 점검할 수 없습니다.</strong> 이 프로젝트에는 승인한 규칙이 없습니다. 규칙을 승인하면 아래 상황으로 점검할 수 있습니다.
                  </span>
                  <a href={href(`/projects/${a.projectId}`)}>{ruleSet?.rules.some((r) => r.decision.status === 'pending') ? '규칙 초안 검토하기' : '규칙 만들기 안내'}</a>
                </p>
              )}
              <RunAll a={a} inputs={inputs} blocked={needsRule} onChange={onChange} onRuns={setPolled} />
              <div className="proposals">
                {inputs.map((p) => (
                  <ProposalCard key={p.id} analysis={a} p={p} onChange={onChange} runs={runs} blocked={needsRule} />
                ))}
              </div>
            </>
          )}
        </section>
      )}
      {rest.length > 0 && (
        <section className="block">
          <h2>원인 설명과 수정안</h2>
          <div className="proposals">
            {rest.map((p) => (
              <ProposalCard key={p.id} analysis={a} p={p} onChange={onChange} runs={runs} />
            ))}
          </div>
        </section>
      )}
      {a.engine && <p className="hint">{builtin ? `만든 방법: MergeGuard 내장 생성기 (${a.engine.model}), AI 아님` : `분석한 도구: ${engineName(a)}`}</p>}
    </div>
  )
}

/** 바로 점검할 수 있는 시험 상황인가(형식이 맞고, 기각하지 않았고, 다른 제안으로 바뀌지 않음) */
function runnableInput(p: Proposal) {
  return p.type === 'input' && p.check.status === 'valid' && !p.supersededBy && p.decision.status !== 'rejected'
}

/**
 * 시험 상황을 한 번에 점검하고 결과를 한 표로 모아 보여 준다.
 * 하나씩 누르고 결과 화면을 오가지 않아도 된다. 서버는 점검을 한 번에 하나씩 차례로 돌린다.
 */
function RunAll({ a, inputs, blocked, onChange, onRuns }: { a: Analysis; inputs: Proposal[]; blocked: boolean; onChange: (a: Analysis) => void; onRuns?: (l: RunSummary[]) => void }) {
  const api = useApi()
  const [busy, setBusy] = useState<string | null>(null)
  const [err, setErr] = useState<Error | null>(null)
  const [runs, setRuns] = useState<RunSummary[]>([])
  const todo = inputs.filter((p) => runnableInput(p) && p.runIds.length === 0)
  const ran = inputs.filter((p) => p.runIds.length > 0)
  const lastOf = (p: Proposal) => runs.find((r) => r.runId === p.runIds[p.runIds.length - 1])
  const waiting = ran.some((p) => {
    const r = lastOf(p)
    return !r || r.status === 'queued' || r.status === 'running'
  })
  const key = ran.map((p) => p.runIds[p.runIds.length - 1]).join('|')
  // 돌린 점검이 끝날 때까지 이력을 다시 읽는다. 다 끝나면 멈춘다
  useEffect(() => {
    if (!key) return
    let alive = true
    const load = () =>
      api.listRuns().then(
        (l) => {
          if (!alive) return
          setRuns(l)
          onRuns?.(l)
        },
        () => undefined,
      )
    load()
    const t = waiting ? window.setInterval(load, 3000) : undefined
    return () => {
      alive = false
      window.clearInterval(t)
    }
  }, [api, key, waiting])

  const runAll = async () => {
    setErr(null)
    try {
      for (let i = 0; i < todo.length; i++) {
        setBusy(`${i + 1}/${todo.length} 접수 중…`)
        await api.runProposal(a.id, todo[i].id)
      }
    } catch (e) {
      setErr(e as Error)
    } finally {
      setBusy(null)
      // 접수한 점검 번호가 제안에 붙도록 분석을 다시 읽는다. 중간에 멈췄어도 접수된 것까지는 보인다
      await api.getAnalysis(a.id).then(onChange, () => undefined)
    }
  }

  const verdicts = ran.map((p) => ({ p, r: lastOf(p) }))
  const count = (tone: string) => verdicts.filter(({ r }) => r && r.status === 'done' && listVerdict(r).tone === tone).length
  const running = verdicts.filter(({ r }) => !r || r.status === 'queued' || r.status === 'running').length
  const untested = verdicts.filter(({ r }) => r && r.status === 'done' && r.outcome === 'PASS' && r.untested && !r.needsReview).length
  const other = verdicts.length - count('ok') - count('bad') - running - untested
  // 하나만 돌렸으면 그 결과는 아래 제안 줄에 이미 있다. 둘 이상일 때 한 표로 모은다
  if (todo.length < 2 && ran.length < 2) return null
  return (
    <div className="run-all">
      {!blocked && todo.length >= 2 && (
        <p className="run-all-start">
          <button className="btn btn-primary" onClick={runAll} disabled={busy !== null}>
            {busy ?? `아직 점검하지 않은 상황 ${todo.length}개 모두 점검`}
          </button>
          <span className="dim">차례로 하나씩 돌립니다. 상황마다 1~2분쯤 걸리고, 이 화면을 떠나도 계속됩니다. 눌러서 점검한 상황은 채택한 것으로 기록합니다.</span>
        </p>
      )}
      {err && <ErrorBox error={err} title="모두 접수하지 못했습니다. 접수된 것까지는 아래에 보입니다" />}
      {ran.length >= 2 && (
        <>
          <p className="run-all-summary" role="status">
            <strong>점검한 상황 {ran.length}개:</strong> 위반 {count('bad')}개, 문제 없음 {count('ok')}개
            {untested > 0 && `, 거절돼 시험이 되지 않음 ${untested}개`}
            {other > 0 && `, 판정 못 함 ${other}개`}
            {running > 0 && `, 진행 중 ${running}개`}
          </p>
          <table className="table">
            <thead>
              <tr>
                <th>시험 상황</th>
                <th>결과</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {verdicts.map(({ p, r }) => {
                const v = r ? listVerdict(r) : null
                return (
                  <tr key={p.id}>
                    <td>{p.title}</td>
                    <td>{v ? <Badge tone={v.tone}>{v.word}</Badge> : <span className="dim">확인 중</span>}</td>
                    <td>
                      <a href={href(`/runs/${p.runIds[p.runIds.length - 1]}`)}>결과 보기</a>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </>
      )}
    </div>
  )
}

function Access({ title, list }: { title: string; list: StateAccess[] }) {
  if (list.length === 0) return null
  return (
    <div className="access">
      <h4>{title}</h4>
      <ul>
        {list.map((s) => {
          const ok = s.evidence?.length > 0 && s.evidence.every((e) => e.verified)
          return (
            <li key={s.state}>
              {s.state}{' '}
              <Badge tone={ok ? 'ok' : 'muted'} size="sm">
                {ok ? '코드에서 확인됨' : s.evidence?.length ? '일부 확인 안 됨' : '근거 없음'}
              </Badge>
            </li>
          )
        })}
      </ul>
    </div>
  )
}
