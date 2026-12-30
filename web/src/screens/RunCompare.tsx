import { useEffect, useState } from 'react'
import type { Analysis, CaseInput, FailedAfterMerge, NoticeInput, RunDetail, RunSummary, VersionName } from '../api/types'
import { AiSection } from '../components/AiSection'
import { MergeRail } from '../components/MergeRail'
import { Recipients } from '../components/Recipients'
import { hasGuide } from '../guides/guides'
import { GuideHint } from '../components/Guide'
import { CancelRun } from '../components/CancelRun'
import { DeleteRun } from '../components/DeleteRun'
import { ActionButton, Badge, Branch, Empty, ErrorBox, Fold, IdChips, KV, Loading, Mono, StatusIcon } from '../components/ui'
import { useApi, useAsync, useRun } from '../hooks'
import {
  CLASSIFICATION,
  FEATURE,
  KIND,
  VERSION_ROLE,
  formatMs,
  formatTime,
  reasonSummary,
  ruleLabel,
  shortSha,
  type Tone,
} from '../model/labels'
import { expectedRecipients, isNoticeCheck, isNoticeInput, noticeRows } from '../model/notice'
import { q1Existing, q2What, q3Fixed } from '../model/questions'
import { cellState, columnsOf, type CellState } from '../model/run'
import { href, navigate } from '../router'
import { expectedRefusals, failedAfterMerge, followOnRefusals, refusedEverywhere, nextStep, pendingRulesNote, storyOf, teamTestWarning, unexplainedRefusals, versionOk } from '../model/story'
import { BookingImpact, BookingMatrixRows, BookingSiblings, bookingFixRows } from './booking'
import { CustomImpact } from './custom'
import { isBookingCheck, isBookingInput } from '../model/booking'

export function RunCompare({ runId }: { runId: string }) {
  const run = useRun(runId)
  const api = useApi()
  const [all] = useAsync(() => api.listRuns(), [api, runId])
  const related = all.state === 'ready' ? all.data : []
  const [input] = useAsync<CaseInput | null>(
    () =>
      api
        .getInputText(runId)
        .then((t) => JSON.parse(t) as CaseInput)
        .catch(() => null),
    [api, runId],
  )

  if (run.state === 'loading') return <Loading what="실행 결과를 불러오는 중" />
  if (run.state === 'error')
    return (
      <div className="page">
        <ErrorBox error={run.error} />
      </div>
    )
  return <CompareView run={run.data} related={related} input={input.state === 'ready' ? input.data : null} />
}

/** 실제로 돈 방식대로 말한다. 격리를 준비하지 못했거나 기록이 없으면 방식은 말하지 않는다. */
function howRun(run: RunDetail): string {
  const isolation = run.record?.environment?.isolation
  if (isolation === 'docker') return '같은 입력과 규칙을 버전마다 새 컨테이너에서 실행'
  if (isolation === 'process') return '같은 입력과 규칙을 버전마다 이 PC의 새 프로세스에서 실행 (약한 격리)'
  return '버전마다 같은 입력과 규칙을 사용'
}

export function CompareView({ run, related, input }: { run: RunDetail; related: RunSummary[]; input: CaseInput | null }) {
  const [ai, setAi] = useState<Analysis | null>(null)
  return (
    <div className="page">
      <Verdict run={run} related={related} ai={ai} />
      <ReplayBanner run={run} related={related} />
      <ImpactSection run={run} input={input} related={related} />
      <AiSection run={run} onLoad={setAi} />
      <FixSection run={run} related={related} />
      <section className="evidence">
        <h2>실행 근거</h2>
        <Fold title="네 버전 나란히 비교" hint={howRun(run)} open={run.status !== 'done' || run.outcome === 'INCONCLUSIVE'}>
          <Matrix run={run} input={input} />
        </Fold>
        <Findings run={run} />
        <EnvironmentPanel run={run} />
      </section>
    </div>
  )
}

/**
 * 합친 결과에서만 거절된 요청을 사람이 보고 정상이라고 확인한다. 이유를 적어야 하고, 규칙 목록에 승인한 기록으로 남는다.
 * 똑같은 상황에만 쓰이므로 무엇을 확인하는지 그대로 보여 준다.
 */
function ConfirmRefusal({ projectId, runId, confirm }: { projectId: string; runId: string; confirm: NonNullable<FailedAfterMerge['confirm']> }) {
  const api = useApi()
  const [why, setWhy] = useState('')
  const [saved, setSaved] = useState(false)
  const [err, setErr] = useState<Error | null>(null)
  if (!api.draftRule) return null
  const save = async () => {
    setErr(null)
    try {
      await api.draftRule!(projectId, why.trim(), { ...confirm, title: why.trim() }, true)
      await api.decideRule(projectId, confirm.id, 'adopted')
      setSaved(true)
    } catch (e) {
      setErr(e as Error)
    }
  }
  if (saved)
    return (
      <p className="verdict-detail" role="status">
        정상적인 거절로 확인했습니다. 이 결과는 그대로 남고, <a href={href(`/new?from=${runId}`)}>새로 점검</a>하면 확인한 거절로 표시합니다. <a href={href(`/projects/${projectId}`)}>규칙 목록</a>에서 취소할 수 있습니다.
      </p>
    )
  const { seen } = confirm
  return (
    <Fold title={`"${confirm.step}" 요청이 거절되는 게 정상인가요?`} hint="이유를 적어 확인합니다">
      <div className="confirm-refusal">
        <p className="dim">
          입력 <Mono>{seen.case}</Mono>(으)로 <Mono>{seen.a}</Mono>와 <Mono>{seen.b}</Mono>을(를) 합칠 때 본 응답만 확인합니다: BASE {seen.responses.BASE}, A {seen.responses.A}, B {seen.responses.B}, 합친 결과 {seen.responses.MERGED}. 입력, 연결 파일, 브랜치 이름, 응답 가운데 하나라도 달라지면 다시 알립니다. 브랜치에 새 커밋이 들어와도 응답이 같으면 확인한 거절로 보고, 그 사이 코드가 바뀌었으면 함께 적습니다.
        </p>
        <label className="rule-field">
          <span>정상인 이유</span>
          <input type="text" value={why} maxLength={200} onChange={(e) => setWhy(e.target.value)} placeholder="재고가 하나뿐이라 두 번째 주문은 거절돼야 한다" aria-label="정상인 이유" />
        </label>
        <div className="proposal-actions">
          <ActionButton run={save} busyLabel="저장 중…" disabled={!why.trim()}>
            정상적인 거절로 확인
          </ActionButton>
        </div>
        {err && <ErrorBox error={err} title="저장하지 못했습니다" />}
      </div>
    </Fold>
  )
}

/** 첫 화면: 결론, 병합 그림, 다음 할 일 */
function Verdict({ run, related, ai }: { run: RunDetail; related: RunSummary[]; ai: Analysis | null }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const story = storyOf(run)
  const next = nextStep(run, related, ai)
  const done = run.status === 'done'
  const busy = story.tone === 'busy'
  const q1 = q1Existing(run)
  const testWarning = teamTestWarning(run)
  const replay = async () => {
    setErr(null)
    try {
      const r = await api.replay(run.runId)
      navigate(`/runs/${r.runId}`)
    } catch (e) {
      setErr(e as Error)
    }
  }
  return (
    <>
      <section className={`verdict verdict-${story.tone}`}>
        <div className="crumbs">
          <a href={href('/')}>점검 이력</a>
          <span aria-hidden>/</span>
          <span>{KIND[run.kind] ?? run.kind}</span>
          <span className="dim">
            {formatTime(run.startedAt ?? run.createdAt)}, {formatMs(run.durationMs)}
          </span>
          <DeleteRun runId={run.runId} finished={done || run.status === 'failed'} onDeleted={() => navigate('/')} />
        </div>
        <RunExtras run={run} />
        <div className="verdict-top">
          <div className="verdict-main" role={run.status === 'failed' && !run.cancelled ? 'alert' : busy ? 'status' : undefined}>
            <p className="verdict-word">
              {busy ? <span className="spinner" aria-hidden /> : <StatusIcon tone={story.tone} />}
              {story.word}
            </p>
            <h1>{story.headline}</h1>
            <p className="verdict-detail">{story.detail}</p>
            {busy && <Elapsed since={run.status === 'running' ? (run.startedAt ?? run.createdAt) : run.createdAt} waiting={run.status === 'queued'} />}
            {busy && <CancelRun run={run} />}
            {done && run.outcome === 'INCONCLUSIVE' && run.record?.environmentError && (
              <p className="verdict-detail">
                실제 이유: <Mono>{run.record.environmentError}</Mono>
              </p>
            )}
            {done && run.outcome === 'INCONCLUSIVE' && reasonCodes(run).map((code) => <GuideHint key={code} code={code} from={`/runs/${run.runId}`} />)}
            {done &&
              failedAfterMerge(run).map((text) => (
                <p key={text} className="verdict-warning" role="status">
                  <StatusIcon tone="warn" /> {text}
                </p>
              ))}
            {done && run.projectId && unexplainedRefusals(run).map((m) => m.confirm && <ConfirmRefusal key={m.confirm.id} projectId={run.projectId!} runId={run.runId} confirm={m.confirm} />)}
            {done &&
              expectedRefusals(run).map((text) => (
                <p key={text} className="verdict-detail">
                  확인한 거절: {text}
                </p>
              ))}
            {done &&
              refusedEverywhere(run).map((text) => (
                <p key={text} className="verdict-detail">
                  {text}
                </p>
              ))}
            {done &&
              followOnRefusals(run).map((text) => (
                <p key={text} className="verdict-detail">
                  {text}
                </p>
              ))}
            {done && pendingRulesNote(run) && (
              <p className="verdict-warning" role="status">
                <StatusIcon tone="warn" />
                <span>
                  {pendingRulesNote(run)}. {run.projectId && <a href={href(`/projects/${run.projectId}`)}>규칙 후보를 읽고 승인하거나 거절하기</a>}
                </span>
              </p>
            )}
            {done && testWarning && (
              <p className="verdict-warning" role="status">
                <StatusIcon tone="warn" /> {testWarning.text}
              </p>
            )}
            {run.status === 'failed' && (
              <p className="verdict-detail">
                {run.error?.message ?? '실행기가 기록을 남기지 못했습니다.'} {run.error?.code && <Mono>{run.error.code}</Mono>} 판정이 없으므로 "통과"로 보지 않습니다.
              </p>
            )}
            {run.status === 'failed' && !run.cancelled && run.error?.code && <GuideHint code={run.error.code} from={`/runs/${run.runId}`} />}
            <p className="verdict-branches">
              <Branch side="A" name={run.refs.a} />
              <span className="dim">와</span>
              <Branch side="B" name={run.refs.b} />
              {run.refs.fixed && (
                <>
                  <span className="dim">고친 브랜치</span>
                  <Branch side="FIXED" name={run.refs.fixed} />
                </>
              )}
            </p>
          </div>
          {next && (
            <aside className="next">
              <h2>다음 할 일</h2>
              <p className="next-title">{next.title}</p>
              <p className="next-why">{next.why}</p>
              <div className="next-actions">
                {next.toAi && (
                  <button className="btn btn-primary" onClick={() => document.getElementById('ai-work')?.scrollIntoView()}>
                    수정안 보기
                  </button>
                )}
                {next.action && (
                  <a className="btn btn-primary" href={href(next.action.path)}>
                    {next.action.label}
                  </a>
                )}
                <ActionButton run={replay} busyLabel="접수 중…" disabled={!done} title={done ? '같은 입력과 커밋으로 새로 실행' : '끝난 점검만 재실행할 수 있습니다'}>
                  같은 조건 재실행
                </ActionButton>
              </div>
            </aside>
          )}
        </div>
        <div className="verdict-rail">
          <div className="section-q">
            <h2>기존 버전에서도 생겼나요?</h2>
            <p>
              <Badge tone={q1.tone}>{q1.headline}</Badge>
            </p>
          </div>
          <MergeRail run={run} />
        </div>
      </section>
      {err && <ErrorBox error={err} title="재실행을 접수하지 못했습니다" />}
    </>
  )
}

/** 점검이 도는 동안 지난 시간을 1초마다 다시 그린다. 서버를 다시 묻는 간격과 무관하게 화면이 멈춰 보이지 않게 한다 */
function Elapsed({ since, waiting }: { since?: string | null; waiting: boolean }) {
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    const t = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(t)
  }, [])
  const start = since ? Date.parse(since) : NaN
  if (Number.isNaN(start)) return null
  const sec = Math.max(0, Math.floor((now - start) / 1000))
  return (
    <p className="verdict-detail" role="timer" aria-live="off">
      {waiting ? '기다린 시간' : '지난 시간'} {sec >= 60 ? `${Math.floor(sec / 60)}분 ` : ''}
      {sec % 60}초
    </p>
  )
}

function ReplayBanner({ run, related }: { run: RunDetail; related: RunSummary[] }) {
  const c = run.comparedToParent
  if (!c) return null
  const items: [string, boolean][] = [
    ['입력', c.sameInput],
    ['네 버전 커밋', c.sameVersions],
    ['관측값', c.sameObservations],
    ['판정', c.sameVerdict],
  ]
  const allSame = items.every(([, v]) => v)
  const parent = related.find((r) => r.runId === run.parentRunId)
  // 원래 점검이 끝까지 가지 못했으면(판단 보류, 실행 실패) 관측값과 판정이 다른 것이 당연하다. 수상한 차이처럼 보이지 않게 따로 말한다
  const parentUnfinished = !!parent && (parent.status === 'failed' || parent.outcome === 'INCONCLUSIVE')
  const nowJudged = run.status === 'done' && run.outcome !== 'INCONCLUSIVE'
  if (!allSame && parentUnfinished && c.sameInput && c.sameVersions)
    return (
      <div className="banner">
        <strong>{nowJudged ? '원래 점검은 끝내지 못했고, 이번에는 판정까지 갔습니다' : '원래 점검은 끝내지 못했습니다'}</strong>
        <span className="banner-items">
          <Badge tone="ok" size="sm">입력 같음</Badge>
          <Badge tone="ok" size="sm">네 버전 커밋 같음</Badge>
        </span>
        <span className="dim">원래 점검에 판정이 없어 관측값과 판정은 비교하지 않았습니다.</span>
        {run.parentRunId && <a href={href(`/runs/${run.parentRunId}`)}>원래 점검 보기</a>}
      </div>
    )
  return (
    <div className={`banner ${allSame ? 'banner-ok' : 'banner-warn'}`}>
      <strong>{allSame ? '다시 돌려도 결과가 같습니다' : '원래 점검과 다른 점이 있습니다'}</strong>
      <span className="banner-items">
        {items.map(([k, v]) => (
          <Badge key={k} tone={v ? 'ok' : 'warn'} size="sm">
            {k} {v ? '같음' : '다름'}
          </Badge>
        ))}
      </span>
      {run.parentRunId && <a href={href(`/runs/${run.parentRunId}`)}>원래 점검 보기</a>}
    </div>
  )
}

/** 누가 무엇을 겪는지. 공지는 학생 칸, 예약은 시간축으로 보여 준다. */
function ImpactSection({ run, input, related }: { run: RunDetail; input: CaseInput | null; related: RunSummary[] }) {
  const api = useApi()
  const cols = columnsOf(run)
  const executed = cols.filter((v) => cellState(run, v).kind === 'executed')
  const [picked, setPicked] = useState<VersionName | null>(null)
  const v = picked ?? (executed.includes('MERGED') ? 'MERGED' : (executed[0] ?? null))
  const notice = isNoticeInput(input) ? input : null
  const booking = isBookingInput(input) ? input : null
  const want = run.status === 'done' && !!notice && !!v
  const [obs] = useAsync(() => (want && v ? api.getObservation(run.runId, v) : Promise.resolve(null)), [api, run.runId, want, v])
  if (run.status !== 'done' || !v) return null
  const a = q2What(run)
  return (
    <section className="block">
      <div className="block-head">
        <div className="section-q">
          <h2>{run.domain === 'notice' ? '누구에게 어떤 규칙이 깨졌나요?' : '어떤 규칙이 깨졌나요?'}</h2>
          <p>
            <Badge tone={a.tone}>{a.headline}</Badge>
          </p>
        </div>
        <div className="seg" role="group" aria-label="어느 버전의 결과를 볼지">
          {executed.map((x) => (
            <button key={x} className={x === v ? 'active' : ''} aria-pressed={x === v} onClick={() => setPicked(x)}>
              {VERSION_PLAIN[x]}
              {versionOk(run, x) === false && <StatusIcon tone="bad" />}
            </button>
          ))}
        </div>
      </div>
      {notice && obs.state === 'loading' && <Loading what="발송 기록을 불러오는 중" />}
      {notice && obs.state === 'ready' && obs.data && <Recipients run={run} version={v} input={notice} obs={obs.data} />}
      {notice && ((obs.state === 'ready' && !obs.data) || obs.state === 'error') && <p className="hint">이 버전의 발송 기록을 불러오지 못했습니다. 아래 실행 근거의 요약은 볼 수 있습니다.</p>}
      {booking && <BookingImpact run={run} version={v} input={booking} />}
      {run.domain === 'custom' && <CustomImpact run={run} version={v} />}
      {!notice && !booking && run.domain !== 'custom' && <p className="hint">{a.detail}</p>}
      {run.domain === 'booking' && <BookingSiblings run={run} related={related} />}
    </section>
  )
}

/** 수정본 전후 비교 */
function FixSection({ run, related }: { run: RunDetail; related: RunSummary[] }) {
  if (run.status !== 'done' || run.violations.length === 0) return null
  const a = q3Fixed(run, related)
  const m = run.record?.checks?.MERGED
  const f = run.record?.checks?.FIXED
  let rows: { label: string; before: string; after: string; was: boolean; ok: boolean }[] = []
  if (isNoticeCheck(m) && isNoticeCheck(f)) {
    const after = noticeRows(f, null)
    rows = noticeRows(m, null).map((r, i) => ({ label: r.label, before: r.actual, after: after[i].actual, was: r.ok, ok: after[i].ok }))
  } else if (m && f) rows = bookingFixRows(run)
  return (
    <section className="block">
      <div className="section-q">
        <h2>고치면 사라지나요?</h2>
        <p>
          <Badge tone={a.tone}>{a.headline}</Badge>
        </p>
      </div>
      <p className="block-detail">
        {a.detail} {a.link && <a href={href(`/runs/${a.link.runId}`)}>{a.link.label}</a>}
      </p>
      {rows.length > 0 && (
        <table className="table fix-table">
          <thead>
            <tr>
              <th>확인한 것</th>
              <th>합친 결과</th>
              <th>고친 결과</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((r) => (
              <tr key={r.label}>
                <td>{r.label}</td>
                <td>
                  <Badge tone={r.was ? 'ok' : 'bad'}>{r.before}</Badge>
                </td>
                <td>
                  <Badge tone={r.ok ? 'ok' : 'bad'}>{r.after}</Badge>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}

const VERSION_PLAIN: Record<VersionName, string> = { BASE: '갈라지기 전', A: '브랜치 A', B: '브랜치 B', MERGED: '합친 결과', FIXED: '고친 결과' }

const ROW_TONE = (ok: boolean): Tone => (ok ? 'ok' : 'bad')

function Matrix({ run, input }: { run: RunDetail; input: CaseInput | null }) {
  const cols = columnsOf(run)
  const cells = cols.map((v) => [v, cellState(run, v)] as const)
  const notice = isNoticeInput(input) ? input : null
  const findingsByVersion = (v: VersionName) => run.violations.filter((f) => f.violatedIn.includes(v))
  const fixedOnly = run.record?.verdict?.fixedOnlyViolations ?? []

  // 규칙 행 이름은 첫 번째 공지 검사 결과에서 가져온다
  const sampleCheck = cols.map((v) => run.record?.checks?.[v]).find(isNoticeCheck)
  const isBooking = cols.some((v) => isBookingCheck(run.record?.checks?.[v]))
  const ruleRowKeys = sampleCheck ? noticeRows(sampleCheck, notice ? 0 : null).map((r) => [r.key, r.label] as const) : []

  const refOf: Record<VersionName, string | null> = {
    BASE: '공통 조상',
    A: run.refs.a,
    B: run.refs.b,
    MERGED: run.refs.a && run.refs.b ? `${run.refs.a} + ${run.refs.b}` : null,
    FIXED: run.refs.fixed,
  }

  return (
    <>
      <div className="matrix-wrap">
        <table className="matrix" style={{ ['--cols' as string]: cols.length }}>
          <thead>
            <tr>
              <th className="rowhead" scope="col">
                항목
              </th>
              {cells.map(([v, c]) => (
                <th key={v} scope="col" className={`vcol vcol-${v} ${v === 'MERGED' ? 'is-merged' : ''}`}>
                  <div className="vname">{v}</div>
                  <div className="vrole">{VERSION_ROLE[v]}</div>
                  <div className="vref">
                    <Mono title={run.versions[v] ?? undefined}>{shortSha(run.versions[v])}</Mono>
                    {refOf[v] && v !== 'BASE' && <span className="vbranch">{refOf[v]}</span>}
                  </div>
                  <div className="vstatus">
                    <CellBadge c={c} />
                  </div>
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            <tr>
              <th scope="row" className="rowhead">
                켜진 기능
              </th>
              {cells.map(([v, c]) => (
                <td key={v}>{'exec' in c ? (
                    c.exec.features ? (
                      featureList(c.exec.features)
                    ) : (
                      <span>
                        <span className="dim">기대: </span>
                        {featureList(c.exec.expectedFeatures)}
                      </span>
                    )
                  ) : (
                    <Dim c={c} />
                  )}</td>
              ))}
            </tr>
            <tr>
              <th scope="row" className="rowhead">
                팀 단위 테스트
                <div className="rowhint">판정에는 쓰지 않음</div>
              </th>
              {cells.map(([v, c]) => (
                <td key={v}>{'exec' in c ? <TeamTests t={c.exec.teamTests} /> : <Dim c={c} />}</td>
              ))}
            </tr>
            <tr>
              <th scope="row" className="rowhead">
                빌드 · 실행 시간
              </th>
              {cells.map(([v, c]) => (
                <td key={v} className="num-cell">
                  {'exec' in c ? `${formatMs(c.exec.buildMs)} · ${formatMs(c.exec.runMs)}` : <Dim c={c} />}
                </td>
              ))}
            </tr>
            {cells.some(([, c]) => c.kind === 'failed') && (
              <tr>
                <th scope="row" className="rowhead">
                  실패 원인
                </th>
                {cells.map(([v, c]) => (
                  <td key={v}>{c.kind === 'failed' ? <span className="fail-detail">{c.exec.detail || c.label}</span> : <span className="dim">—</span>}</td>
                ))}
              </tr>
            )}
            {ruleRowKeys.length > 0 && (
              <tr className="section-row">
                <th colSpan={cols.length + 1}>규칙별 기대 · 실제</th>
              </tr>
            )}
            {ruleRowKeys.map(([key, label]) => (
              <tr key={key}>
                <th scope="row" className="rowhead">
                  {label}
                </th>
                {cells.map(([v, c]) => {
                  const check = run.record?.checks?.[v]
                  if (c.kind !== 'executed' || !isNoticeCheck(check)) return <td key={v}>{<Dim c={c} />}</td>
                  const exp = notice ? expectedRecipients(notice, c.exec.expectedFeatures ?? []).size : null
                  const row = noticeRows(check, exp).find((r) => r.key === key)
                  if (!row) return <td key={v} />
                  return (
                    <td key={v} className={`rule-cell rule-${row.ok ? 'ok' : 'bad'}`}>
                      <div className="ea">
                        <span className="exp">기대 {row.expected}</span>
                        <span className="act">
                          <Badge tone={ROW_TONE(row.ok)} size="sm">
                            실제 {row.actual}
                          </Badge>
                        </span>
                      </div>
                      {row.ids && row.ids.length > 0 && (
                        <IdChips ids={row.ids} max={8} onPick={(id) => navigate(`/runs/${run.runId}/detail?v=${v}&s=${id}`)} />
                      )}
                    </td>
                  )
                })}
              </tr>
            ))}
            {isBooking && <BookingMatrixRows run={run} cols={cols} cells={cells.map(([, c]) => c)} input={isBookingInput(input) ? input : null} Dim={Dim} />}
            {ruleRowKeys.length === 0 && !isBooking && run.status === 'done' && run.record && (
              <GenericCheckRows run={run} cols={cols} cells={cells.map(([, c]) => c)} />
            )}
            <tr className="section-row">
              <th colSpan={cols.length + 1}>버전 판정</th>
            </tr>
            <tr>
              <th scope="row" className="rowhead">
                이 버전의 위반
              </th>
              {cells.map(([v, c]) => {
                if (c.kind !== 'executed') return <td key={v}>{<Dim c={c} />}</td>
                const list = v === 'FIXED' ? fixedOnly : findingsByVersion(v)
                const unresolvedInFixed = v === 'FIXED' ? run.violations.filter((f) => f.resolvedInFixed === false) : []
                const n = list.length + unresolvedInFixed.length
                const passed = run.record?.checks?.[v]?.passed
                return (
                  <td key={v}>
                    {n === 0 && passed === true && run.outcome === 'INCONCLUSIVE' ? (
                      <Badge tone="muted" title="이 버전만 보면 위반이 없지만, 전체 판정은 위의 이유로 보류입니다">
                        이 버전은 위반 없음 · 전체 판정 보류
                      </Badge>
                    ) : n === 0 && run.outcome === 'INCONCLUSIVE' && passed == null ? (
                      <Badge tone="warn" title="이 버전에는 규칙을 적용하지 못했습니다. 규칙을 지켰다는 뜻이 아닙니다">
                        판정 못 함
                      </Badge>
                    ) : n === 0 && passed !== false ? (
                      <Badge tone="ok">규칙 충족</Badge>
                    ) : n === 0 && run.outcome === 'INCONCLUSIVE' ? (
                      <Badge tone="warn" title="다른 버전의 관측이 없어 병합 전용 여부를 분류하지 않았습니다">
                        검사 실패 · 분류 보류
                      </Badge>
                    ) : (
                      <Badge tone="bad">위반 {n || '있음'}</Badge>
                    )}
                  </td>
                )
              })}
            </tr>
          </tbody>
        </table>
      </div>
      {!notice && ruleRowKeys.length > 0 && <p className="hint">입력 파일을 읽지 못해 기대 수신자 수는 표시하지 않았습니다.</p>}
    </>
  )
}

function GenericCheckRows({ run, cols, cells }: { run: RunDetail; cols: VersionName[]; cells: CellState[] }) {
  const keys = new Set<string>()
  cols.forEach((v) => Object.keys(run.record?.checks?.[v] ?? {}).forEach((k) => k !== 'passed' && keys.add(k)))
  if (keys.size === 0) return null
  return (
    <>
      <tr className="section-row">
        <th colSpan={cols.length + 1}>검사 결과 (원문)</th>
      </tr>
      {[...keys].map((k) => (
        <tr key={k}>
          <th scope="row" className="rowhead">
            <Mono>{k}</Mono>
          </th>
          {cols.map((v, i) => {
            const val = (run.record?.checks?.[v] as Record<string, unknown> | undefined)?.[k]
            return <td key={v}>{val === undefined ? <Dim c={cells[i]} /> : <Mono>{JSON.stringify(val)}</Mono>}</td>
          })}
        </tr>
      ))}
    </>
  )
}

function CellBadge({ c }: { c: CellState }) {
  return (
    <Badge tone={c.tone} title={'why' in c ? c.why : undefined}>
      {c.label}
    </Badge>
  )
}

function Dim({ c }: { c: CellState }) {
  if (c.kind === 'running' || c.kind === 'queued')
    return (
      <span className="skeleton" aria-label={c.label}>
        &nbsp;
      </span>
    )
  if (c.kind === 'failed') return <span className="dim">관측 없음</span>
  if (c.kind === 'skipped' || c.kind === 'run-failed') return <span className="dim" title={c.why}>—</span>
  return <span className="dim">—</span>
}

function featureList(f?: string[]) {
  if (!f || f.length === 0) return <span className="dim">없음</span>
  return (
    <span className="chips">
      {f.map((x) => (
        <span key={x} className="chip chip-info">
          {FEATURE[x] ?? x}
        </span>
      ))}
    </span>
  )
}

function TeamTests({ t }: { t?: { status: string; tests?: number; failed?: number } }) {
  if (!t) return <span className="dim">—</span>
  if (t.status === 'NOT_RUN') return <Badge tone="muted">실행 안 됨</Badge>
  const ok = t.status === 'PASSED'
  return (
    <Badge tone={ok ? 'ok' : 'bad'}>
      {ok ? '통과' : '실패'} {t.tests != null && `${(t.tests ?? 0) - (t.failed ?? 0)}/${t.tests}`}
    </Badge>
  )
}

/** 판정하지 못한 이유에서 안내가 있는 코드만, 겹치지 않게. "B:BUILD_FAILED"처럼 버전이 붙은 것도 읽는다 */
function reasonCodes(run: RunDetail) {
  if (run.outcome === 'TEXT_CONFLICT') return ['TEXT_CONFLICT']
  // "MERGED:BUILD_FAILED", "RULE_NOT_EVALUATED:R1", "B:OBSERVATION_INVALID(...)"처럼 코드가 놓인 자리가 제각각이다
  const codes = run.reasons.map((r) => r.split(/[:( ]/).find((part) => hasGuide(part)))
  return [...new Set(codes.filter((c): c is string => !!c))]
}

function Findings({ run }: { run: RunDetail }) {
  if (run.status !== 'done') return null
  const fixedOnly = run.record?.verdict?.fixedOnlyViolations ?? []
  const hasFixed = !!run.record?.executions?.FIXED
  if (run.violations.length === 0 && fixedOnly.length === 0) {
    if (run.outcome === 'PASS') return <Fold title="위반 목록" hint="없음"><Empty title="위반 없음">모든 버전이 규칙을 지켰습니다.</Empty></Fold>
    return (
      <Fold title="위반 목록" hint="판정할 수 없음" open>
        <Empty title="판정할 수 있는 위반 없음">
          {run.outcome === 'TEXT_CONFLICT'
            ? `Git 텍스트 충돌로 실행하지 않았습니다 (${run.reasons.join(', ')})`
            : run.reasons.length > 0
              ? `이유: ${reasonSummary(run.reasons).join(' / ')}`
              : '관측값이 부족합니다'}. 빈 목록은 "문제 없음"이 아닙니다.
        </Empty>
      </Fold>
    )
  }
  return (
    <Fold title={`위반 목록 · ${run.violations.length}건`} hint="대상을 누르면 어떤 순서로 깨졌는지 봅니다">
      <div className="table-wrap">
        <table className="table">
          <thead>
            <tr>
              <th>규칙</th>
              <th>대상</th>
              <th>분류</th>
              <th>처음 발견</th>
              <th>위반 버전</th>
              <th>기대</th>
              <th>실제</th>
              {hasFixed && <th>수정본</th>}
            </tr>
          </thead>
          <tbody>
            {run.violations.map((f) => {
              const c = CLASSIFICATION[f.classification]
              return (
                <tr key={`${f.rule}/${f.subjectId}`}>
                  <td>{ruleLabel(f.rule)}</td>
                  <td>
                    <a href={href(`/runs/${run.runId}/detail?v=${f.firstSeen}&s=${encodeURIComponent(f.subjectId)}`)}>
                      <Mono>{f.subjectId}</Mono>
                    </a>
                  </td>
                  <td>
                    <Badge tone={c?.tone ?? 'muted'} size="sm" title={c?.hint}>
                      {c?.label ?? f.classification}
                    </Badge>
                  </td>
                  <td>{f.firstSeen}</td>
                  <td>{f.violatedIn.join(', ')}</td>
                  <td>{f.expected}</td>
                  <td className="bad-text">{f.actual}</td>
                  {hasFixed && (
                    <td>
                      {f.resolvedInFixed === true && <Badge tone="ok" size="sm">해결</Badge>}
                      {f.resolvedInFixed === false && <Badge tone="bad" size="sm">남음</Badge>}
                      {f.resolvedInFixed == null && <span className="dim">—</span>}
                    </td>
                  )}
                </tr>
              )
            })}
            {fixedOnly.map((f) => (
              <tr key={`fixed/${f.rule}/${f.subjectId}`} className="fixed-only">
                <td>{ruleLabel(f.rule)}</td>
                <td>
                  <Mono>{f.subjectId}</Mono>
                </td>
                <td>
                  <Badge tone="bad" size="sm">수정본에서 새로 생김</Badge>
                </td>
                <td>FIXED</td>
                <td>FIXED</td>
                <td>{f.expected}</td>
                <td className="bad-text">{f.actual}</td>
                {hasFixed && <td />}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Fold>
  )
}

function EnvironmentPanel({ run }: { run: RunDetail }) {
  const api = useApi()
  const r = run.record
  const [inputOpen, setInputOpen] = useState(false)
  if (!r) return null
  const env = r.environment
  return (
    <Fold title="실행 조건" hint="같은 결과를 다시 만들 때 필요한 값">
      <KV
        items={[
          ['점검 번호', <Mono key="id">{run.runId}</Mono>],
          ['입력 SHA-256', <Mono key="h" title={r.inputSha256}>{r.inputSha256 ? `${r.inputSha256.slice(0, 16)}…` : '—'}</Mono>],
          ['입력 출처', run.source ?? r.source],
          ['규칙 버전', <Mono key="rv">{r.ruleVersion}</Mono>],
          ['격리', env ? `${env.isolation} · ${env.timezone}` : '기록 없음'],
          ['실행 이미지', env ? <Mono key="img" title={env.id}>{env.id.length > 40 ? env.id.slice(0, 40) + '…' : env.id}</Mono> : '—'],
          ['난수 시드', env ? (env.seed ?? env.seedNote ?? '없음') : '—'],
          ['원본 저장소 변경', r.sourceRepoUnchanged === undefined ? '—' : r.sourceRepoUnchanged ? '없음 (확인함)' : '변경됨!'],
          ['임시 작업 폴더', r.workspaceRemoved === undefined ? '—' : r.workspaceRemoved ? '삭제함' : '남아 있음'],
        ]}
      />
      <button className="link" onClick={() => setInputOpen((o) => !o)} aria-expanded={inputOpen}>
        {inputOpen ? '입력 접기' : '입력 원문 보기'}
      </button>
      <a className="link" href={api.inputDownloadUrl(run.runId)} download={`${run.runId}-input.json`}>
        입력 파일 받기
      </a>
      {inputOpen && <InputText runId={run.runId} />}
    </Fold>
  )
}

function InputText({ runId }: { runId: string }) {
  const api = useApi()
  const [t, setT] = useState<string | null>(null)
  useEffect(() => {
    api.getInputText(runId).then(setT, (e: Error) => setT(`불러오지 못함: ${e.message}`))
  }, [api, runId])
  return <pre className="pre">{t ?? '불러오는 중…'}</pre>
}

export type { NoticeInput }

/**
 * 입력 여러 개를 한 번에 돌린 점검의 한 건이면 전체 결과로 가는 길을, 끝난 점검이면 이 입력을 늘 돌릴 상황으로 저장하는 단추를 둔다.
 * 저장은 입력만 넣는다. 판정과 규칙은 바뀌지 않는다.
 */
function RunExtras({ run }: { run: RunDetail }) {
  const api = useApi()
  const [saved, setSaved] = useState<string | null>(null)
  const [err, setErr] = useState<Error | null>(null)
  const canSave = !!api.saveInput && !!run.projectId && run.status === 'done' && run.outcome !== 'INVALID_INPUT'
  if (!run.batch && !canSave) return null
  const save = async () => {
    setErr(null)
    try {
      const s = await api.saveInput!(run.projectId as string, { runId: run.runId })
      setSaved(s.name)
    } catch (e) {
      setErr(e as Error)
    }
  }
  return (
    <div className="run-extras">
      {run.batch && (
        <span>
          입력 {run.batch.total}개를 한 번에 돌린 점검의 {run.batch.index}번째 입력입니다. <a href={href(`/batches/${run.batch.batchId}`)}>전체 결과 보기</a>
        </span>
      )}
      {canSave &&
        (saved ? (
          <span role="status">
            늘 돌릴 상황으로 저장했습니다({saved}). <a href={href(`/new?project=${encodeURIComponent(run.projectId as string)}`)}>저장한 상황으로 점검하기</a>
          </span>
        ) : (
          <ActionButton run={save} busyLabel="저장하는 중…" className="btn btn-sm" title="이 입력을 프로젝트에 저장해 두고 다음 점검에서도 함께 돌립니다. 판정과 규칙은 바뀌지 않습니다">
            이 입력을 늘 돌릴 상황으로 저장
          </ActionButton>
        ))}
      {err && <ErrorBox error={err} title="저장하지 못했습니다" />}
    </div>
  )
}
