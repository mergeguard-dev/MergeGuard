import type { BookingInput, Observation, RunDetail, RunSummary, VersionName } from '../api/types'
import { Badge, Empty, ErrorBox, Loading, Mono, Panel } from '../components/ui'
import { Timeline, axisOf } from '../components/Timeline'
import { useApi, useAsync } from '../hooks'
import {
  BOOKING_KO,
  OUTCOME_KO,
  REQUEST_KO,
  violationText,
  describeBookingInput,
  hhmm,
  isBookingCheck,
  isBookingInput,
  isBookingObservation,
  responseDbGaps,
  spansOf,
  type BookingCheck,
} from '../model/booking'
import { ruleLabel } from '../model/labels'
import type { CellState } from '../model/run'
import { columnsOf } from '../model/run'
import { sideOf, type Side } from '../model/story'
import { href } from '../router'
import { OutcomeBadge } from './RunList'

const respTone = (ok: boolean): 'ok' | 'bad' => (ok ? 'ok' : 'bad')
const word = (r?: string) => (r ? (OUTCOME_KO[r.split(' ')[0]] ?? r) : '—')

function checkOf(run: RunDetail, v: VersionName): BookingCheck | null {
  const c = run.record?.checks?.[v]
  return isBookingCheck(c) ? (c as unknown as BookingCheck) : null
}

/** 예약마다 그 예약을 만든 기능의 브랜치 색을 쓴다 */
function sidesOf(run: RunDetail): Record<string, Side | null> {
  return { EXISTING: sideOf(run, 'EXTEND'), NEW: sideOf(run, 'BOOK') }
}

/** 결과 화면: 고른 버전에 실제로 남은 예약과 요청별 응답 */
export function BookingImpact({ run, version, input }: { run: RunDetail; version: VersionName; input: BookingInput }) {
  const c = checkOf(run, version)
  if (!c) return <p className="hint">이 버전의 예약 기록이 없습니다.</p>
  const range = axisOf(columnsOf(run).flatMap((v) => [...spansOf(checkOf(run, v)?.dbState), ...spansOf(checkOf(run, v)?.expectedDbState)]))
  return (
    <div className="booking-impact">
      <div>
        <h3>실습실 {input.room}에 최종 저장된 예약</h3>
        <Timeline spans={spansOf(c.dbState)} range={range} sides={sidesOf(run)} splitAt={input.existing.end} />
      </div>
      <ResponseList check={c} />
    </div>
  )
}

/** 보낸 순서대로 요청과 서버 응답 */
function ResponseList({ check }: { check: BookingCheck }) {
  return (
    <ol className="responses">
      {check.order.map((req) => {
        const exp = check.expectedResponses[req]
        const got = check.responses[req]
        const ok = exp === got
        return (
          <li key={req} className={ok ? '' : 'is-bad'}>
            <span className="resp-req">{REQUEST_KO[req] ?? req}</span>
            <Badge tone={got === 'SKIPPED' ? 'muted' : respTone(ok)}>{word(got)}</Badge>
            {!ok && <span className="bad-text">{word(exp)}해야 정상</span>}
          </li>
        )
      })}
    </ol>
  )
}

/** 수정 전후 비교 행 */
export function bookingFixRows(run: RunDetail) {
  const m = checkOf(run, 'MERGED')
  const f = checkOf(run, 'FIXED')
  if (!m || !f) return []
  const ids = [...new Set([m, f].flatMap((c) => [...Object.keys(c.expectedDbState), ...Object.keys(c.dbState)]))].sort()
  return [
    ...m.order.map((r) => ({ label: `${REQUEST_KO[r] ?? r} 요청`, before: word(m.responses[r]), after: word(f.responses[r]), was: m.responses[r] === m.expectedResponses[r], ok: f.responses[r] === f.expectedResponses[r] })),
    ...ids.map((id) => ({ label: `저장된 ${BOOKING_KO[id] ?? id}`, before: m.dbState[id] ?? '없음', after: f.dbState[id] ?? '없음', was: m.dbState[id] === m.expectedDbState[id], ok: f.dbState[id] === f.expectedDbState[id] })),
    { label: '겹치는 예약', before: m.overlaps.length ? `${m.overlaps.length}건` : '없음', after: f.overlaps.length ? `${f.overlaps.length}건` : '없음', was: m.overlaps.length === 0, ok: f.overlaps.length === 0 },
  ]
}

/** 비교 표의 예약 규칙 행: 요청별 응답, 최종 DB, 겹침, 응답과 DB 차이 */
export function BookingMatrixRows({ run, cols, cells, input, Dim }: { run: RunDetail; cols: VersionName[]; cells: CellState[]; input: BookingInput | null; Dim: (p: { c: CellState }) => React.ReactNode }) {
  const checks = cols.map((v) => checkOf(run, v))
  const order = checks.find(Boolean)?.order ?? []
  const allSpans = checks.flatMap((c) => [...spansOf(c?.dbState), ...spansOf(c?.expectedDbState)])
  const range = axisOf(allSpans)
  const ids = [...new Set(checks.flatMap((c) => [...Object.keys(c?.expectedDbState ?? {}), ...Object.keys(c?.dbState ?? {})]))].sort()
  const cell = (i: number, render: (c: BookingCheck, v: VersionName) => React.ReactNode) => {
    const c = checks[i]
    return <td key={cols[i]}>{cells[i].kind === 'executed' && c ? render(c, cols[i]) : <Dim c={cells[i]} />}</td>
  }
  return (
    <>
      <tr className="section-row">
        <th colSpan={cols.length + 1}>요청별 응답 · 기대 · 실제 (보낸 순서대로)</th>
      </tr>
      {order.map((req, n) => (
        <tr key={req}>
          <th scope="row" className="rowhead">
            {n + 1}. {REQUEST_KO[req] ?? req}
            <div className="rowhint">
              <Mono>{req}</Mono>
            </div>
          </th>
          {cols.map((_, i) =>
            cell(i, (c, v) => {
              const exp = c.expectedResponses[req]
              const got = c.responses[req]
              const http = run.record?.executions?.[v]?.responses as Record<string, string> | undefined
              const ok = exp === got
              return (
                <div className={`ea ${ok ? '' : 'rule-bad-inline'}`}>
                  <span className="exp">기대 {word(exp)}</span>
                  <Badge tone={respTone(ok)} size="sm">
                    실제 {word(got)}
                    {http?.[req] && /\d{3}/.test(http[req]) ? ` ${http[req].split(' ')[1]}` : ''}
                  </Badge>
                </div>
              )
            }),
          )}
        </tr>
      ))}
      <tr className="section-row">
        <th colSpan={cols.length + 1}>최종 DB 예약 상태</th>
      </tr>
      <tr>
        <th scope="row" className="rowhead">
          시간축
          <div className="rowhint">시작 포함 · 끝 미포함</div>
        </th>
        {cols.map((_, i) => cell(i, (c) => <Timeline spans={spansOf(c.dbState)} range={range} compact sides={sidesOf(run)} />))}
      </tr>
      {ids.map((id) => (
        <tr key={id}>
          <th scope="row" className="rowhead">
            {BOOKING_KO[id] ?? id}
            <div className="rowhint">
              <Mono>{id}</Mono>
            </div>
          </th>
          {cols.map((_, i) =>
            cell(i, (c) => {
              const exp = c.expectedDbState[id] ?? '없음'
              const got = c.dbState[id] ?? '없음'
              return (
                <div className="ea">
                  <span className="exp">기대 {exp}</span>
                  <Badge tone={respTone(exp === got)} size="sm">
                    실제 {got}
                  </Badge>
                </div>
              )
            }),
          )}
        </tr>
      ))}
      <tr>
        <th scope="row" className="rowhead">
          겹치는 확정 예약
        </th>
        {cols.map((_, i) =>
          cell(i, (c) =>
            c.overlaps.length === 0 ? (
              <Badge tone="ok" size="sm">
                겹침 없음
              </Badge>
            ) : (
              <span className="bad-text small">{c.overlaps.join(', ')}</span>
            ),
          ),
        )}
      </tr>
      <tr>
        <th scope="row" className="rowhead">
          응답과 DB 일치
          <div className="rowhint">수락했으면 DB에 반영됐나</div>
        </th>
        {cols.map((_, i) =>
          cell(i, (c) => {
            const gaps = responseDbGaps(c, isBookingInput(input) ? input : null).filter((g) => g.response && g.response !== 'SKIPPED')
            if (gaps.length === 0) return <span className="dim">보낸 요청 없음</span>
            const bad = gaps.filter((g) => !g.consistent)
            return bad.length === 0 ? (
              <Badge tone="ok" size="sm">
                일치
              </Badge>
            ) : (
              <span className="bad-text small">{bad.map((g) => `${REQUEST_KO[g.request] ?? g.request} ${word(g.response)}인데 ${g.db}`).join(', ')}</span>
            )
          }),
        )}
      </tr>
    </>
  )
}

/** 상세 화면의 예약 버전: 호출 순서, 최초 위반, 최종 DB */
export function BookingVersionDetail({ run, version, obs, input }: { run: RunDetail; version: VersionName; obs: Observation; input: BookingInput | null }) {
  if (!isBookingObservation(obs)) return <pre className="pre">{JSON.stringify(obs, null, 2)}</pre>
  const check = checkOf(run, version)
  const firstBad = check ? obs.calls.findIndex((c) => check.expectedResponses[c.request] !== c.outcome) : -1
  const finding = run.violations.find((f) => f.violatedIn.includes(version))
  const spans = obs.bookings.map((b) => ({ id: b.id, start: b.start, end: b.end }))
  return (
    <>
      <div className={`first-violation ${check?.passed ? 'fv-ok' : ''}`}>
        {check && !check.passed ? (
          <>
            <div className="fv-label">
              <Badge tone="bad">최초 위반</Badge>
              {firstBad >= 0 ? `${version}의 요청 ${firstBad + 1}번째` : `${version}의 최종 DB 상태`}
            </div>
            <p className="fv-text">
              {firstBad >= 0 ? (
                <>
                  <strong>{REQUEST_KO[obs.calls[firstBad].request] ?? obs.calls[firstBad].request}</strong> 요청을 서버가{' '}
                  <strong>{word(obs.calls[firstBad].outcome)}</strong>({obs.calls[firstBad].httpStatus})했습니다. 기대는 {word(check.expectedResponses[obs.calls[firstBad].request])}입니다.
                </>
              ) : (
                finding && `${ruleLabel(finding.rule)} ${finding.subjectId}: 기대 ${finding.expected}, 실제 ${finding.actual}`
              )}
            </p>
            <ul className="violation-lines">
              {check.violations.map((v) => (
                <li key={v}>{violationText(v)}</li>
              ))}
            </ul>
          </>
        ) : (
          <div className="fv-label">
            <Badge tone="ok">위반 없음</Badge> {version}의 응답과 최종 DB가 모두 기대와 같습니다.
          </div>
        )}
      </div>
      <div className="two-col">
        <Panel title={`${version} 요청 순서 · ${obs.calls.length}건`}>
          <ol className="events">
            {obs.steps.map((s, i) => (
              <li key={i} className="event event-step">
                <span className="ev-idx">#{i + 1}</span>
                <Mono>{s}</Mono>
              </li>
            ))}
          </ol>
          <table className="table compact calls">
            <thead>
              <tr>
                <th>요청</th>
                <th>기대</th>
                <th>실제 응답</th>
                <th>본문</th>
              </tr>
            </thead>
            <tbody>
              {obs.calls.map((c, i) => {
                const exp = check?.expectedResponses[c.request]
                const ok = exp === c.outcome
                return (
                  <tr key={i} className={i === firstBad ? 'row-bad' : ''}>
                    <td>
                      {REQUEST_KO[c.request] ?? c.request} <Mono>{c.request}</Mono>
                    </td>
                    <td>{word(exp)}</td>
                    <td>
                      <Badge tone={respTone(ok)} size="sm">
                        {word(c.outcome)} {c.httpStatus || ''}
                      </Badge>
                    </td>
                    <td>
                      <Mono>{c.body || '—'}</Mono>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </Panel>
        <Panel title="최종 DB (관측)">
          <Timeline spans={spans} sides={sidesOf(run)} splitAt={input?.existing.end} />
          {check && (
            <table className="table compact">
              <thead>
                <tr>
                  <th>예약</th>
                  <th>기대</th>
                  <th>실제</th>
                </tr>
              </thead>
              <tbody>
                {[...new Set([...Object.keys(check.expectedDbState), ...Object.keys(check.dbState)])].sort().map((id) => {
                  const e = check.expectedDbState[id] ?? '없음'
                  const g = check.dbState[id] ?? '없음'
                  return (
                    <tr key={id}>
                      <td>{BOOKING_KO[id] ?? id}</td>
                      <td>{e}</td>
                      <td className={e === g ? '' : 'bad-text'}>{g}</td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          )}
          {input && <p className="hint">입력: {describeBookingInput(input).relation}</p>}
        </Panel>
      </div>
    </>
  )
}

/** 수정본과 비교: 응답과 DB를 MERGED와 FIXED로 나란히 */
export function BookingFixedCompare({ run, fixedRun }: { run: RunDetail; fixedRun: RunDetail | null }) {
  const src = run.record?.executions?.FIXED ? run : fixedRun
  if (!src) {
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
  const m = checkOf(run, 'MERGED')
  const f = checkOf(src, 'FIXED')
  if (!m || !f) return null
  const range = axisOf([...spansOf(m.dbState), ...spansOf(f.dbState)])
  return (
    <Panel title="수정본과 비교 (MERGED ↔ FIXED)" aside={src !== run && <a href={href(`/runs/${src.runId}`)}>재검증 실행 <Mono>{src.runId}</Mono></a>}>
      <div className="fixed-summary">
        <Badge tone={f.passed ? 'ok' : 'bad'}>{f.passed ? '수정본: 응답과 DB 모두 기대와 일치' : `수정본: 위반 ${f.violations.length}건 남음`}</Badge>
        <span className="dim">수정 브랜치 {src.refs.fixed}</span>
      </div>
      <div className="two-col">
        {(
          [
            ['MERGED', m],
            ['FIXED', f],
          ] as const
        ).map(([v, c]) => (
          <div key={v} className={`side ${c.passed ? '' : 'side-bad'}`}>
            <div className="vname">{v}</div>
            <Timeline spans={spansOf(c.dbState)} range={range} sides={sidesOf(run)} />
            <table className="table compact">
              <tbody>
                {c.order.map((req) => (
                  <tr key={req}>
                    <td>{REQUEST_KO[req] ?? req}</td>
                    <td>
                      <Badge tone={respTone(c.responses[req] === c.expectedResponses[req])} size="sm">
                        {word(c.responses[req])}
                      </Badge>
                    </td>
                    <td className="dim">기대 {word(c.expectedResponses[req])}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ))}
      </div>
    </Panel>
  )
}

/** 같은 브랜치에 다른 입력을 넣은 예약 실행들. 10:00과 10:10 같은 경계값을 나란히 볼 수 있게 한다. */
export function BookingSiblings({ run, related }: { run: RunDetail; related: RunSummary[] }) {
  const sibs = related.filter(
    (r) => r.runId !== run.runId && r.domain === 'booking' && r.status === 'done' && r.kind === 'run' && r.refs.a === run.refs.a && r.refs.b === run.refs.b && r.inputSha256 !== run.inputSha256,
  )
  const seen = new Set<string>()
  const unique = sibs.filter((r) => r.inputSha256 && !seen.has(r.inputSha256) && (seen.add(r.inputSha256), true))
  if (unique.length === 0) return null
  return (
    <div className="siblings">
      <h3>같은 브랜치, 다른 입력과 나란히 보기</h3>
      {unique.map((r) => (
        <a key={r.runId} className="sibling" href={href(`/pair?l=${run.runId}&r=${r.runId}`)}>
          <strong>{r.caseId}</strong>
          <OutcomeBadge run={r} size="sm" />
          <span className="sibling-go">나란히 보기</span>
        </a>
      ))}
    </div>
  )
}

/** #/pair?l=&r= : 두 실행의 입력과 MERGED 결과를 나란히 */
export function PairScreen({ params }: { params: URLSearchParams }) {
  const api = useApi()
  const ids = [params.get('l'), params.get('r')].filter(Boolean) as string[]
  const [data] = useAsync(
    () =>
      Promise.all(
        ids.map(async (id) => ({
          run: await api.getRun(id),
          input: await api
            .getInputText(id)
            .then((t) => JSON.parse(t) as unknown)
            .catch(() => null),
        })),
      ),
    [api, ids.join(',')],
  )
  if (ids.length !== 2) return <Empty title="비교할 두 실행이 필요합니다" />
  if (data.state === 'loading') return <Loading what="두 점검을 불러오는 중" />
  if (data.state === 'error')
    return (
      <div className="page">
        <ErrorBox error={data.error} />
      </div>
    )
  const all = data.data
  // 입력만 다르다고 말하려면 두 점검이 같은 브랜치를 합친 것이어야 한다
  const sameBranches = all[0].run.refs.a === all[1].run.refs.a && all[0].run.refs.b === all[1].run.refs.b
  const range = axisOf(all.flatMap(({ run }) => columnsOf(run).flatMap((v) => spansOf(checkOf(run, v)?.dbState))))
  return (
    <div className="page">
      <div className="page-head">
        <div>
          <div className="crumbs">
            <a href={href('/')}>점검 이력</a>
            <span aria-hidden>/</span>
            <span>두 입력 비교</span>
          </div>
          <h1>{sameBranches ? pairHeadline(all) : '서로 다른 브랜치를 합친 두 점검입니다'}</h1>
          <p className="lead">
            {sameBranches
              ? '두 점검은 합친 브랜치가 같고 입력만 다릅니다. 같은 시간축에 놓고 합친 결과를 비교합니다.'
              : '합친 브랜치가 달라서 결과 차이가 입력 때문인지 가릴 수 없습니다. 같은 브랜치를 합친 점검끼리 비교하세요.'}
          </p>
        </div>
      </div>
      <div className="pair">
        {all.map(({ run, input }) => {
          const b = isBookingInput(input) ? input : null
          const d = b ? describeBookingInput(b) : null
          const merged = checkOf(run, 'MERGED')
          const tone = run.outcome === 'VIOLATION' ? 'bad' : run.outcome === 'PASS' ? 'ok' : 'warn'
          return (
            <section key={run.runId} className={`pair-row pair-${tone}`}>
              <header>
                <OutcomeBadge run={run} size="lg" />
                {b && d && (
                  <>
                    <h2>신규 예약 {hhmm(b.newBooking.start)} 시작</h2>
                    <p className={d.gap < 0 ? 'bad-text' : ''}>{d.relation}</p>
                    <p className="dim">
                      기존 예약 {hhmm(b.existing.start)}~{hhmm(b.existing.end)}을 {hhmm(d.extendedEnd)}까지 연장한 뒤 신규 예약 {hhmm(b.newBooking.start)}~{hhmm(b.newBooking.end)}을 보냈습니다.
                    </p>
                  </>
                )}
                <a href={href(`/runs/${run.runId}`)}>{run.caseId} 결과 보기</a>
              </header>
              <div className="pair-body">
                {merged ? (
                  <>
                    <Timeline spans={spansOf(merged.dbState)} range={range} sides={sidesOf(run)} splitAt={b?.existing.end} />
                    <ResponseList check={merged} />
                  </>
                ) : (
                  <Empty title="합친 결과의 예약 기록이 없습니다" />
                )}
              </div>
            </section>
          )
        })}
      </div>
    </div>
  )
}

/** 두 입력의 차이와 결과를 기록에서 계산해 한 문장으로 */
function pairHeadline(all: { run: RunDetail; input: unknown }[]): string {
  const [x, y] = all
  if (isBookingInput(x.input) && isBookingInput(y.input) && x.run.outcome !== y.run.outcome) {
    const diff = Math.abs(x.input.newBooking.start - y.input.newBooking.start)
    if (diff > 0) return `신규 예약 시작이 ${diff}분 다르면 결과가 달라집니다`
  }
  return '같은 브랜치, 다른 입력'
}
