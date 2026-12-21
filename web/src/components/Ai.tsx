import { useState } from 'react'
import type { Analysis, BookingInput, Evidence, Proposal, RunSummary } from '../api/types'
import { useApi } from '../hooks'
import { describeBookingInput, hhmm, isBookingInput } from '../model/booking'
import { isCustomInput, showValue } from '../model/custom'
import { ruleLabel, shortSha } from '../model/labels'
import { isNoticeInput, summarizeNotice } from '../model/notice'
import { listVerdict } from '../model/story'
import { href, navigate } from '../router'
import { ActionButton, Badge, ErrorBox, Mono } from './ui'

const DECISION = {
  pending: { tone: 'muted', label: '검토 대기' },
  adopted: { tone: 'ok', label: '채택함' },
  modified: { tone: 'info', label: '고쳐서 사용' },
  rejected: { tone: 'muted', label: '거절함' },
} as const
const VIA: Record<string, string> = { web: '웹에서', terminal: '터미널에서', run: '실행하면서' }

/** 설정에서 연결한 AI 서비스의 이름 */
const SERVICE: Record<string, string> = { openrouter: 'OpenRouter', anthropic: 'Claude', openai: 'OpenAI', gemini: 'Gemini', local: '이 PC의 모델', compatible: '연결한 AI' }

/** 연결한 AI 서비스의 화면 이름. 모르는 이름은 그대로 돌려준다 */
export function serviceName(tool: string) {
  return SERVICE[tool] ?? tool
}

export function engineName(a: Analysis) {
  if (!a.engine) return 'Claude Code'
  const tool = a.engine.tool === 'claude-code' ? 'Claude Code' : a.engine.tool === 'mergeguard' ? 'MergeGuard 내장 생성기' : (SERVICE[a.engine.tool] ?? a.engine.tool)
  return a.engine.model ? `${tool} (${a.engine.model})` : tool
}

/** AI가 든 근거. 서버가 저장소나 실행 기록과 맞춰 본 결과를 함께 적는다. */
export function EvidenceList({ items }: { items: Evidence[] }) {
  if (items.length === 0) return <p className="hint">제시한 근거가 없습니다.</p>
  return (
    <ul className="evd">
      {items.map((e, i) => (
        <li key={i}>
          <div className="evd-head">
            {e.kind === 'code' ? (
              <Mono>
                {e.version} {e.path}
                {e.line ? `:${e.line}` : ''}
              </Mono>
            ) : (
              <span>
                {e.version} 실행 기록{' '}
                {e.match && (
                  <Mono>
                    {Object.entries(e.match)
                      .map(([k, v]) => `${k}=${showValue(v)}`)
                      .join(' ')}
                  </Mono>
                )}{' '}
                {e.count != null && `${e.count}건`}
              </span>
            )}
            <Badge tone={e.verified ? 'ok' : 'warn'} size="sm">
              {e.verified ? `실제와 일치${e.found ? `, ${e.found}` : ''}` : `확인 안 됨${e.found ? `, ${e.found}` : ''}`}
            </Badge>
          </div>
          {e.quote && <pre className="evd-quote">{e.quote}</pre>}
        </li>
      ))}
    </ul>
  )
}

export function DecisionLine({ d }: { d: Proposal['decision'] }) {
  const x = DECISION[d.status] ?? DECISION.pending
  return (
    <span className="decision">
      <Badge tone={x.tone}>{x.label}</Badge>
      {d.status !== 'pending' && (
        <span className="dim">
          {[d.by, d.via ? VIA[d.via] ?? d.via : null].filter(Boolean).join(', ')}
          {d.note ? ` "${d.note}"` : ''}
        </span>
      )}
    </span>
  )
}

function inputGist(input: unknown): string {
  if (isNoticeInput(input)) {
    const s = summarizeNotice(input)
    return `학생 ${s.students}명, 두 조건 모두 해당 ${s.overlap.length}명`
  }
  if (isBookingInput(input)) {
    const b = input as BookingInput
    return `신규 예약 ${hhmm(b.newBooking.start)}~${hhmm(b.newBooking.end)}, ${describeBookingInput(b).relation}`
  }
  if (isCustomInput(input)) return customGist(input.values)
  return ''
}

/** 직접 등록한 프로젝트의 입력 한 줄 요약. 어떤 값이 어느 항목인지 알 수 있게 항목 이름을 늘 붙이고, 빈 목록도 "없음"으로 적는다. */
export function customGist(values: Record<string, unknown>): string {
  const one = (r: unknown) =>
    r && typeof r === 'object'
      ? Object.entries(r)
          .map(([f, x]) => `${f} ${showValue(x)}`)
          .join(' ')
      : showValue(r)
  return Object.entries(values)
    .map(([k, v]) => `${k} ${Array.isArray(v) ? (v.length === 0 ? '없음' : v.map(one).join(' / ')) : showValue(v)}`)
    .join(', ')
}

/** 제안 한 줄. `runs`를 주면 이 제안으로 돌린 점검의 결과를 함께 적는다. */
export function ProposalCard({ analysis, p, onChange, runs, blocked }: { analysis: Analysis; p: Proposal; onChange: (a: Analysis) => void; runs?: RunSummary[]; blocked?: boolean }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const guard = (fn: () => Promise<void>) => async () => {
    setErr(null)
    await fn().catch((e: Error) => setErr(e))
  }
  const decide = (d: 'adopted' | 'rejected') => guard(async () => onChange(await api.decideProposal(analysis.id, p.id, d)))
  const start = guard(async () => {
    const r = await api.runProposal(analysis.id, p.id)
    navigate(`/runs/${r.runId}`)
  })
  const valid = p.check.status === 'valid'
  const pending = p.decision.status === 'pending' && !p.supersededBy
  const lastRun = p.runIds[p.runIds.length - 1]
  const ran = runs?.find((r) => r.runId === lastRun)
  const result = ran ? listVerdict(ran) : null
  const runnable = !blocked && valid && !p.supersededBy && (p.type === 'input' ? p.decision.status !== 'rejected' : p.type === 'fix' && p.decision.status === 'adopted')
  const gist = p.type === 'input' ? inputGist(p.input) : ''
  return (
    <article className={`proposal proposal-${p.type} ${p.decision.status === 'rejected' || p.supersededBy ? 'is-off' : ''}`}>
      <div className="proposal-main">
        <header>
          <h3>{p.title}</h3>
          <DecisionLine d={p.decision} />
        </header>
        {p.type === 'explanation' && p.explanation ? <p className="cause">{p.explanation.cause}</p> : p.fix ? <p className="cause">{p.fix.summary}</p> : null}
        {p.reason && <p className="proposal-reason">{p.reason}</p>}
        {gist && <p className="dim">{gist}</p>}
        {p.explanation && (
          <>
            <p className="dim">
              {ruleLabel(p.explanation.rule)} 위반, 대상 <Mono>{p.explanation.subjectId}</Mono>
            </p>
            <EvidenceList items={p.explanation.evidence ?? []} />
          </>
        )}
        {p.fix && <Diff text={p.fix.diff} />}
        <div className="proposal-check">
          {valid ? (
            <Badge tone="ok" size="sm">
              {p.type === 'explanation' ? '근거가 실행 기록과 일치' : p.type === 'fix' ? '합친 코드에 적용 가능' : '실행할 수 있는 입력'}
            </Badge>
          ) : (
            <Badge tone="warn" size="sm">
              서버 검사에서 걸림: {p.check.reasons.join(', ') || '이유 없음'}
            </Badge>
          )}
          {p.type === 'explanation' && valid && <span className="dim">원인이 맞다는 증명은 아니므로 직접 읽고 판단하세요.</span>}
          {p.supersededBy && <span className="dim">{p.supersededBy} 제안으로 바뀌었습니다.</span>}
          {p.fix?.branchCreated && (
            <span className="dim">
              브랜치 <Mono>{p.fix.branch}</Mono> {shortSha(p.fix.commit)}
            </span>
          )}
        </div>
      </div>
      <div className="proposal-side">
        {lastRun && (
          <p className="proposal-result">
            {result ? <Badge tone={result.tone}>{result.word}</Badge> : <span className="dim">이 제안으로 점검함</span>}
            <a href={href(`/runs/${lastRun}`)}>점검 결과 보기</a>
            {p.runIds.length > 1 && <span className="dim">모두 {p.runIds.length}번 점검</span>}
          </p>
        )}
        <div className="proposal-actions">
          {runnable && (
            <ActionButton run={start} busyLabel="접수 중…" className={lastRun && p.type === 'input' ? 'btn' : 'btn btn-primary'}>
              {p.type === 'fix' ? '고친 코드로 재검증' : lastRun ? '다시 점검' : '이 상황으로 점검'}
            </ActionButton>
          )}
          {pending && valid && p.type !== 'input' && (
            <ActionButton run={decide('adopted')} busyLabel="저장 중…" className={p.type === 'fix' ? 'btn btn-primary' : 'btn'}>
              {p.type === 'fix' ? '수정안 채택' : '설명 채택'}
            </ActionButton>
          )}
          {pending && (
            <ActionButton run={decide('rejected')} busyLabel="저장 중…">
              거절
            </ActionButton>
          )}
        </div>
        {p.type === 'fix' && pending && valid && <p className="hint">채택하면 등록된 저장소에 새 브랜치 하나를 만듭니다. 기존 브랜치는 바뀌지 않습니다.</p>}
        {err && <ErrorBox error={err} title="처리하지 못했습니다" />}
      </div>
    </article>
  )
}

export function Diff({ text }: { text: string }) {
  const cls = (l: string) =>
    /^(diff|index|---|\+\+\+|new file|deleted)/.test(l) ? 'd-meta' : l.startsWith('@@') ? 'd-hunk' : l.startsWith('+') ? 'd-add' : l.startsWith('-') ? 'd-del' : ''
  return (
    <pre className="diff" tabIndex={0} aria-label="수정안 코드 차이">
      {text
        .trimEnd()
        .split('\n')
        .map((l, i) => (
          <span key={i} className={cls(l)}>
            {l || ' '}
            {'\n'}
          </span>
        ))}
    </pre>
  )
}

/** 복사해서 Claude Code에 붙여 넣을 명령 */
export function CommandLine({ text }: { text: string }) {
  const [done, setDone] = useState(false)
  const copy = () =>
    navigator.clipboard?.writeText(text).then(
      () => {
        setDone(true)
        window.setTimeout(() => setDone(false), 1500)
      },
      () => setDone(false),
    )
  return (
    <div className="cmd">
      <code>{text}</code>
      <button className="btn btn-sm" onClick={copy}>
        {done ? '복사됨' : '복사'}
      </button>
    </div>
  )
}
