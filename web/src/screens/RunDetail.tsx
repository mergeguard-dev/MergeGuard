import { CustomVersionDetail } from './custom'
import { useMemo, useState } from 'react'
import type { CaseInput, NoticeInput, Observation, RunDetail, RunSummary, VersionName } from '../api/types'
import { ActionButton, Badge, Empty, ErrorBox, IdChips, Loading, Mono, Panel } from '../components/ui'
import { useApi, useAsync, useRun } from '../hooks'
import { FEATURE, ruleLabel, shortSha } from '../model/labels'
import { deliveryEvents, expectedRecipients, firstViolationIndex, isNoticeInput, type DeliveryEvent } from '../model/notice'
import { cellState, columnsOf } from '../model/run'
import { href, navigate } from '../router'
import { sideOf } from '../model/story'
import { BookingFixedCompare, BookingVersionDetail } from './booking'
import { isBookingInput } from '../model/booking'

export function RunDetailScreen({ runId, params }: { runId: string; params: URLSearchParams }) {
  const run = useRun(runId)
  const api = useApi()
  const [input] = useAsync<CaseInput | null>(
    () =>
      api
        .getInputText(runId)
        .then((t) => JSON.parse(t) as CaseInput)
        .catch(() => null),
    [api, runId],
  )
  const [all] = useAsync(() => api.listRuns(), [api, runId])
  if (run.state === 'loading') return <Loading />
  if (run.state === 'error')
    return (
      <div className="page">
        <ErrorBox error={run.error} />
      </div>
    )
  return (
    <DetailView
      run={run.data}
      input={input.state === 'ready' ? input.data : null}
      related={all.state === 'ready' ? all.data : []}
      version={params.get('v') as VersionName | null}
      subject={params.get('s')}
    />
  )
}

function setParam(runId: string, next: { v?: string | null; s?: string | null }, cur: { v: string; s: string | null }) {
  const p = new URLSearchParams()
  const v = next.v === undefined ? cur.v : next.v
  const s = next.s === undefined ? cur.s : next.s
  if (v) p.set('v', v)
  if (s) p.set('s', s)
  navigate(`/runs/${runId}/detail?${p.toString()}`)
}

export function DetailView({
  run,
  input,
  related,
  version,
  subject,
}: {
  run: RunDetail
  input: CaseInput | null
  related: RunSummary[]
  version: VersionName | null
  subject: string | null
}) {
  const api = useApi()
  const cols = columnsOf(run)
  const firstFinding = run.violations[0]
  const v: VersionName = version && cols.includes(version) ? version : (firstFinding?.firstSeen ?? 'MERGED')
  const cur = { v, s: subject }
  const [replayErr, setReplayErr] = useState<Error | null>(null)

  // 수정본: 이 실행 안의 FIXED, 없으면 연결된 수정본 재검증 실행의 FIXED
  const recheck = related.find((r) => r.kind === 'fixed-recheck' && r.parentRunId === run.runId && r.status === 'done')
  const recheckId = recheck?.runId ?? null
  const [fixedRun] = useAsync(() => (recheckId ? api.getRun(recheckId) : Promise.resolve(null)), [api, recheckId])
  const fixedSource = run.record?.executions?.FIXED ? { runId: run.runId, own: true } : recheck ? { runId: recheck.runId, own: false } : null

  const [obs] = useAsync(() => loadObservations(api.getObservation, run.runId, cols), [api, run.runId, run.status])
  const [fixedObs] = useAsync(
    () => (fixedSource && !fixedSource.own ? api.getObservation(fixedSource.runId, 'FIXED') : Promise.resolve(null)),
    [api, fixedSource?.runId],
  )

  const replay = async () => {
    setReplayErr(null)
    try {
      const r = await api.replay(run.runId)
      navigate(`/runs/${r.runId}`)
    } catch (e) {
      setReplayErr(e as Error)
    }
  }

  const notice = isNoticeInput(input) ? input : null
  const observations = obs.state === 'ready' ? obs.data : null
  const fixedObservation = fixedSource?.own ? (observations?.FIXED ?? null) : fixedObs.state === 'ready' ? fixedObs.data : null

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="crumbs">
            <a href={href('/')}>점검 이력</a>
            <span aria-hidden>/</span>
            <a href={href(`/runs/${run.runId}`)}>점검 결과</a>
            <span aria-hidden>/</span>
            <span>자세한 기록</span>
          </div>
          <h1>어디서 처음 깨졌나요?</h1>
          <p className="lead">버전을 골라 실제로 일어난 순서를 따라가 보세요.</p>
        </div>
        <div className="head-actions">
          <ActionButton run={replay} busyLabel="접수 중…" disabled={run.status !== 'done'}>
            같은 조건 재실행
          </ActionButton>
          <a className="btn" href={api.inputDownloadUrl(run.runId)} download={`${run.runId}-input.json`}>
            입력 파일 받기
          </a>
        </div>
      </div>
      {replayErr && <ErrorBox error={replayErr} title="재실행을 접수하지 못했습니다" />}

      <div className="tabs" role="tablist" aria-label="버전 선택">
        {cols.map((c) => {
          const st = cellState(run, c)
          const nViol = run.violations.filter((f) => f.violatedIn.includes(c)).length
          return (
            <button key={c} role="tab" aria-selected={c === v} className={`tab ${c === v ? 'active' : ''}`} onClick={() => setParam(run.runId, { v: c }, cur)}>
              <span className="tab-name">{c}</span>
              <span className="tab-meta">
                {st.kind === 'executed' ? (nViol > 0 ? <Badge tone="bad" size="sm">위반 {nViol}</Badge> : <Badge tone="ok" size="sm">충족</Badge>) : <Badge tone={st.tone} size="sm">{st.label}</Badge>}
              </span>
            </button>
          )
        })}
      </div>

      {run.status !== 'done' && <Empty title="실행이 끝나면 자세한 기록을 볼 수 있습니다" />}
      {run.status === 'done' && obs.state === 'loading' && <Loading what="실행 기록을 불러오는 중" />}
      {run.status === 'done' && obs.state === 'ready' && (
        <VersionDetail run={run} version={v} obs={observations?.[v] ?? null} input={input} notice={notice} subject={subject} onSubject={(s) => setParam(run.runId, { s }, cur)} />
      )}

      {run.status === 'done' && isBookingInput(input) && <BookingFixedCompare run={run} fixedRun={fixedRun.state === 'ready' ? fixedRun.data : null} />}
      {run.status === 'done' && notice && observations && (
        <FixedCompare
          run={run}
          notice={notice}
          merged={observations.MERGED ?? null}
          fixed={fixedObservation}
          fixedSource={fixedSource}
          subject={subject}
          onSubject={(s) => setParam(run.runId, { s }, cur)}
        />
      )}
      {run.status === 'done' && notice && observations && subject && <SubjectAcross run={run} notice={notice} observations={observations} subject={subject} fixed={fixedObservation} />}
    </div>
  )
}

async function loadObservations(get: (id: string, v: VersionName) => Promise<Observation | null>, runId: string, cols: VersionName[]) {
  const out: Partial<Record<VersionName, Observation | null>> = {}
  await Promise.all(cols.map(async (c) => (out[c] = await get(runId, c).catch(() => null))))
  return out
}

function VersionDetail({
  run,
  version,
  obs,
  input,
  notice,
  subject,
  onSubject,
}: {
  run: RunDetail
  version: VersionName
  obs: Observation | null
  input: CaseInput | null
  notice: NoticeInput | null
  subject: string | null
  onSubject: (s: string | null) => void
}) {
  const st = cellState(run, version)
  const [filter, setFilter] = useState<'all' | 'violations'>('violations')
  const events = useMemo(() => {
    if (!obs?.deliveries || !notice) return null
    const exec = run.record?.executions?.[version]
    return deliveryEvents(obs.deliveries, expectedRecipients(notice, exec?.expectedFeatures ?? obs.features))
  }, [obs, notice, run, version])

  if (st.kind === 'failed') return <FailedVersion run={run} version={version} detail={st.exec.detail} label={st.label} />
  if (st.kind === 'skipped' || st.kind === 'run-failed')
    return (
      <Panel title={`${version} — ${st.label}`}>
        <Empty title={st.label}>{st.why}</Empty>
      </Panel>
    )
  if (!obs) return <Panel title={`${version} 실행 기록`}><Empty title="관측 기록을 불러오지 못했습니다">서버에 버전별 관측 기록 경로가 없거나 파일이 없습니다.</Empty></Panel>
  if (obs && isBookingInput(input)) return <BookingVersionDetail run={run} version={version} obs={obs} input={input} />
  if (run.domain === 'custom') return <CustomVersionDetail run={run} version={version} obs={obs} />
  if (!events) return <Panel title={`${version} 관측 기록`}><pre className="pre">{JSON.stringify(obs, null, 2)}</pre></Panel>

  const first = firstViolationIndex(events)
  const firstEvent = first >= 0 ? events[first] : null
  const prior = firstEvent ? events.find((e) => e.studentId === firstEvent.studentId && e.nth === 1) : null
  const onlyBad = filter === 'violations' && first >= 0
  let shown = onlyBad ? events.filter((e) => e.violation || events.some((x) => x.violation && x.studentId === e.studentId)) : events
  if (subject) shown = shown.filter((e) => e.studentId === subject)

  return (
    <>
      <div className="first-violation">
        {firstEvent ? (
          <>
            <div className="fv-label">
              <Badge tone="bad">최초 위반</Badge> {version}의 발송 기록 #{firstEvent.index + 1} / {events.length}
            </div>
            <p className="fv-text">
              <strong>
                <Mono>{firstEvent.studentId}</Mono>
              </strong>
              {firstEvent.violation === 'NOTICE_DUPLICATE' ? (
                <>
                  {' '}
                  학생이 <strong>{FEATURE[firstEvent.channel] ?? firstEvent.channel}</strong> 경로로 {firstEvent.nth}번째 알림을 받았습니다.
                  {prior && (
                    <>
                      {' '}
                      첫 알림은 #{prior.index + 1} <strong>{FEATURE[prior.channel] ?? prior.channel}</strong> 경로였습니다.
                    </>
                  )}{' '}
                  규칙: {ruleLabel(firstEvent.violation)} (기대 1회)
                </>
              ) : (
                <> 학생은 수신 대상이 아닌데 {FEATURE[firstEvent.channel] ?? firstEvent.channel} 경로로 알림을 받았습니다. 규칙: {ruleLabel('NOTICE_NON_TARGET')}</>
              )}
            </p>
            <button className="btn btn-sm" onClick={() => onSubject(firstEvent.studentId)}>
              {firstEvent.studentId}만 보기
            </button>
          </>
        ) : (
          <div className="fv-label">
            <Badge tone="ok">발송 순서상 위반 없음</Badge> {version}의 발송 기록 {events.length}건에서 중복·대상 밖 수신이 없습니다.
            <MissingNote run={run} version={version} />
          </div>
        )}
      </div>

      <Panel
        title={`${version} 발송 기록 순서 · ${events.length}건`}
        aside={
          <div className="seg">
            <button className={!onlyBad ? 'active' : ''} onClick={() => setFilter('all')}>
              전체
            </button>
            <button disabled={first < 0} className={onlyBad ? 'active' : ''} onClick={() => setFilter('violations')}>
              위반 관련만
            </button>
            {subject && (
              <button className="active" onClick={() => onSubject(null)} title="학생 필터 해제">
                {subject}만 보는 중, 해제
              </button>
            )}
          </div>
        }
      >
        <p className="hint">
          관측 순서: 초기화 → 구독 등록 → 공지 {notice?.noticeId} 발행 → 모의 발송기 기록 조회. 아래는 조회한 기록의 순서 그대로입니다. 켜진 기능:{' '}
          {obs.features.map((f) => FEATURE[f] ?? f).join(', ') || '없음'}
        </p>
        <DeliveryStrip run={run} events={events} first={first} />
        {events.length === 0 ? (
          <Empty title="발송 기록 0건">이 버전에서 켜진 발송 경로가 없습니다.</Empty>
        ) : (
          <ol className="events">
            {shown.map((e) => (
              <EventRow key={e.index} e={e} side={sideOf(run, e.channel)} first={e.index === first} onPick={() => onSubject(e.studentId)} />
            ))}
          </ol>
        )}
      </Panel>
    </>
  )
}

function MissingNote({ run, version }: { run: RunDetail; version: VersionName }) {
  const c = run.record?.checks?.[version] as { missing?: string[] } | undefined
  if (!c?.missing?.length) return null
  return (
    <div>
      누락 학생: <IdChips ids={c.missing} />
    </div>
  )
}

/** 발송 순서 전체를 한 줄로. 색은 보낸 기능의 브랜치, 아래 표시는 위반 */
function DeliveryStrip({ run, events, first }: { run: RunDetail; events: DeliveryEvent[]; first: number }) {
  if (events.length === 0) return null
  const bad = events.filter((e) => e.violation).length
  return (
    <div className="strip" role="img" aria-label={`발송 ${events.length}건 중 위반 ${bad}건${first >= 0 ? `, 처음 깨진 곳은 ${first + 1}번째` : ''}`}>
      {events.map((e) => (
        <i key={e.index} className={`pip-${sideOf(run, e.channel) ?? 'none'} ${e.violation ? 'is-bad' : ''} ${e.index === first ? 'is-first' : ''}`} title={`${e.index + 1}번째, ${e.studentId}, ${FEATURE[e.channel] ?? e.channel}`} />
      ))}
    </div>
  )
}

function EventRow({ e, side, first, onPick }: { e: DeliveryEvent; side: 'A' | 'B' | null; first: boolean; onPick: () => void }) {
  return (
    <li className={`event ${e.violation ? 'event-bad' : ''} ${first ? 'event-first' : ''}`}>
      <span className="ev-idx">#{e.index + 1}</span>
      <button className="link ev-student" onClick={onPick}>
        {e.studentId}
      </button>
      <span className="ev-channel">
        <i className={`pip pip-${side ?? 'none'}`} /> {FEATURE[e.channel] ?? e.channel}</span>
      <span className="ev-nth">{e.nth}번째 수신</span>
      <span className="ev-verdict">
        {e.violation ? <Badge tone="bad" size="sm">{ruleLabel(e.violation)}</Badge> : <Badge tone="ok" size="sm">정상</Badge>}
        {first && <strong className="first-tag">최초 위반</strong>}
      </span>
    </li>
  )
}

function FailedVersion({ run, version, detail, label }: { run: RunDetail; version: VersionName; detail?: string; label: string }) {
  const api = useApi()
  const [log] = useAsync(async () => {
    for (const n of ['build', 'app', 'container'] as const) {
      const t = await api.getVersionLog(run.runId, version, n)
      if (t) return { name: n, text: t }
    }
    return null
  }, [api, run.runId, version])
  return (
    <Panel title={`${version} — ${label}`}>
      <div className="banner banner-warn">
        <strong>{label}</strong> {detail} <span className="dim">이 버전의 관측값은 판정에 쓰지 않았습니다.</span>
      </div>
      {log.state === 'loading' && <Loading what="로그를 불러오는 중" />}
      {log.state === 'ready' && !log.data && <Empty title="로그 없음" />}
      {log.state === 'ready' && log.data && (
        <>
          <div className="hint">{log.data.name}.log 끝부분</div>
          <pre className="pre pre-log">{tail(log.data.text, 40)}</pre>
        </>
      )}
    </Panel>
  )
}

function tail(t: string, n: number) {
  const lines = t.trimEnd().split('\n')
  return lines.slice(-n).join('\n')
}

function countBy(obs: Observation | null | undefined, id: string) {
  const list = (obs?.deliveries ?? []).filter((d) => d.studentId === id)
  return { n: list.length, channels: list.map((d) => d.channel) }
}

function FixedCompare({
  run,
  notice,
  merged,
  fixed,
  fixedSource,
  subject,
  onSubject,
}: {
  run: RunDetail
  notice: NoticeInput
  merged: Observation | null
  fixed: Observation | null
  fixedSource: { runId: string; own: boolean } | null
  subject: string | null
  onSubject: (s: string) => void
}) {
  if (!fixedSource) {
    if (run.violations.length === 0) return null
    return (
      <Panel title="수정본과 비교">
        <Empty title="아직 수정본으로 재검증하지 않았습니다">
          <a className="btn btn-primary" href={href(`/new?from=${run.runId}&recheck=1`)}>
            같은 입력으로 수정본 재검증
          </a>
        </Empty>
      </Panel>
    )
  }
  if (!merged || !fixed) return <Panel title="수정본과 비교"><Loading what="수정본 기록을 불러오는 중" /></Panel>

  const expected = expectedRecipients(notice, ['DEPARTMENT', 'KEYWORD'])
  // 위반 대상 + 대상 집합 전체에서 MERGED/FIXED가 다른 학생
  const ids = new Set<string>(run.violations.map((f) => f.subjectId))
  for (const s of notice.students) if (countBy(merged, s).n !== countBy(fixed, s).n) ids.add(s)
  const rows = [...ids].sort()
  const fixedTotal = fixed.deliveries?.length ?? 0
  const fixedDistinct = new Set((fixed.deliveries ?? []).map((d) => d.studentId)).size
  const fixedBad = notice.students.filter((s) => countBy(fixed, s).n !== (expected.has(s) ? 1 : 0))
  return (
    <Panel
      title="수정본과 비교 (MERGED ↔ FIXED)"
      aside={
        !fixedSource.own && (
          <a href={href(`/runs/${fixedSource.runId}`)}>
            재검증 실행 <Mono>{fixedSource.runId}</Mono>
          </a>
        )
      }
    >
      <div className="fixed-summary">
        <Badge tone={fixedBad.length === 0 ? 'ok' : 'bad'}>
          {fixedBad.length === 0 ? '수정본: 학생별 수신 횟수 모두 기대와 일치' : `수정본: 기대와 다른 학생 ${fixedBad.length}명`}
        </Badge>
        <span className="dim">
          학생 {notice.students.length}명 각각 확인 · 수정본 총 발송 {fixedTotal}건, 받은 학생 {fixedDistinct}명{fixedSource.own && <> · 커밋 {shortSha(run.versions.FIXED)}</>}
        </span>
      </div>
      {rows.length === 0 ? (
        <Empty title="두 버전의 학생별 수신 횟수가 같습니다" />
      ) : (
        <table className="table compact">
          <thead>
            <tr>
              <th>학생</th>
              <th>기대</th>
              <th>MERGED</th>
              <th>FIXED</th>
              <th>결과</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((s) => {
              const m = countBy(merged, s)
              const f = countBy(fixed, s)
              const exp = expected.has(s) ? 1 : 0
              return (
                <tr key={s} className={subject === s ? 'row-focus' : ''}>
                  <td>
                    <button className="link" onClick={() => onSubject(s)}>
                      <Mono>{s}</Mono>
                    </button>
                  </td>
                  <td>{exp}회</td>
                  <td className={m.n !== exp ? 'bad-text' : ''}>
                    {m.n}회 <span className="dim">{m.channels.map((c) => FEATURE[c] ?? c).join(' + ')}</span>
                  </td>
                  <td className={f.n !== exp ? 'bad-text' : ''}>
                    {f.n}회 <span className="dim">{f.channels.map((c) => FEATURE[c] ?? c).join(' + ')}</span>
                  </td>
                  <td>{f.n === exp ? <Badge tone="ok" size="sm">해결</Badge> : <Badge tone="bad" size="sm">남음</Badge>}</td>
                </tr>
              )
            })}
          </tbody>
        </table>
      )}
    </Panel>
  )
}

function SubjectAcross({
  run,
  notice,
  observations,
  subject,
  fixed,
}: {
  run: RunDetail
  notice: NoticeInput
  observations: Partial<Record<VersionName, Observation | null>>
  subject: string
  fixed: Observation | null
}) {
  const cols = columnsOf(run)
  const inD = notice.department.includes(subject)
  const inK = notice.keyword.includes(subject)
  return (
    <Panel title={`학생 ${subject} — 버전별 수신`}>
      <p className="hint">
        구독: {inD ? '학과' : ''}
        {inD && inK ? ' + ' : ''}
        {inK ? '키워드' : ''}
        {!inD && !inK ? '없음 (수신 대상 아님)' : ''}
      </p>
      <div className="across">
        {[...cols, ...(cols.includes('FIXED') || !fixed ? [] : (['FIXED'] as const))].map((v) => {
          const o = v === 'FIXED' ? (observations.FIXED ?? fixed) : observations[v]
          const exec = run.record?.executions?.[v]
          const feats = exec?.expectedFeatures ?? o?.features ?? []
          const exp = expectedRecipients(notice, feats).has(subject) ? 1 : 0
          const got = o ? countBy(o, subject) : null
          return (
            <div key={v} className={`across-cell ${got && got.n !== exp ? 'is-bad' : ''}`}>
              <div className="vname">{v}</div>
              {got ? (
                <>
                  <div className="across-n">{got.n}회</div>
                  <div className="dim">기대 {exp}회</div>
                  <div className="dim">{got.channels.map((c) => FEATURE[c] ?? c).join(' + ') || '—'}</div>
                  <Badge tone={got.n === exp ? 'ok' : 'bad'} size="sm">
                    {got.n === exp ? '정상' : got.n > exp ? '초과' : '누락'}
                  </Badge>
                </>
              ) : (
                <div className="dim">관측 없음</div>
              )}
            </div>
          )
        })}
      </div>
    </Panel>
  )
}
