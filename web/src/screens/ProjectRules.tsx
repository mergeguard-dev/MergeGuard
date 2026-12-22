import { useState } from 'react'
import type { ProjectRule, RuleSet } from '../api/types'
import { DecisionLine, serviceName } from '../components/Ai'
import { ActionButton, ErrorBox, Fold } from '../components/ui'
import { useApi } from '../hooks'

/** 프로젝트 화면의 규칙 부분: 양식으로 쓰기, 초안 목록과 승인 */

/** 아래의 규칙 양식을 펼치고 그리로 옮겨 간다. 준비 단계와 양식이 멀리 떨어져 있어 처음 쓰는 사람이 찾지 못한다 */
export function openRuleForm() {
  const box = document.getElementById('rule-form')
  const fold = box?.querySelector('details')
  if (fold) fold.open = true
  box?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
  box?.querySelector<HTMLInputElement>('input[aria-label="지켜야 할 것"]')?.focus({ preventScroll: true })
}

/** 초안을 누가 넣었는지. 터미널에서 직접 넣은 규칙을 AI가 쓴 것처럼 보이지 않게 한다. */
export function draftSource(by: { tool: string; model?: string | null }): string {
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
export function RuleForm({ id, tables, taken, open, onAdded }: { id: string; tables: string[]; taken: string[]; open: boolean; onAdded: (s: RuleSet) => void }) {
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

export function RuleRow({ projectId, r, onChange }: { projectId: string; r: ProjectRule; onChange: (s: RuleSet) => void }) {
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
