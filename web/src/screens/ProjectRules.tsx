import { useState } from 'react'
import type { ObservedTable, ProjectRule, RuleSet, SentenceRuleResult } from '../api/types'
import { DecisionLine, serviceName } from '../components/Ai'
import { ActionButton, ErrorBox, Fold } from '../components/ui'
import { useApi, useAsync } from '../hooks'
import { href } from '../router'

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
  if (by.tool === 'repo') return '저장소의 규칙 파일에서 가져옴'
  if (by.tool === 'source') return 'MergeGuard(소스에서 읽어 만듦)'
  if (by.tool === 'screen') return '직접 작성(화면에서 넣음)'
  if (by.tool === 'claude-code') return by.model ? `Claude Code (${by.model})` : 'Claude Code'
  const tool = serviceName(by.tool)
  return by.model ? `${tool} (${by.model})` : tool
}

type RuleKind = 'each' | 'unique' | 'group' | 'perInput' | 'noOverlap' | 'compare' | 'succeeds'
const RULE_KINDS: { kind: RuleKind; label: string; hint: string }[] = [
  { kind: 'each', label: '각 행의 값 비교', hint: '표의 모든 행에서 한 필드가 조건을 지켜야 합니다. 예: 결제 금액은 0 이상' },
  { kind: 'unique', label: '중복 없음', hint: '고른 필드 조합이 표에 한 번만 나와야 합니다. 예: 같은 학생에게 같은 공지는 한 번' },
  { kind: 'group', label: '묶어서 개수·합계 비교', hint: '같은 값끼리 묶은 행 수나 합계가 조건을 지켜야 합니다. 예: 방마다 예약은 3건 이하' },
  { kind: 'perInput', label: '입력의 대상마다 행 수 비교', hint: '입력에 적은 대상마다 일치하는 행 수가 조건을 지켜야 합니다. 예: 신청한 학생마다 알림 1건' },
  { kind: 'noOverlap', label: '구간 겹침 없음', hint: '같은 대상의 시작~끝 구간이 서로 겹치면 안 됩니다(맞닿는 것은 허용). 예: 한 방의 예약 시간' },
  { kind: 'compare', label: '두 표 비교', hint: '한 표를 대상별로 묶은 합계나 행 수를 다른 표의 같은 대상과 비교합니다. 한쪽 표에 없는 대상은 0으로 봅니다. 예: 상품별 주문 수량의 합은 그 상품의 재고 이하' },
  { kind: 'succeeds', label: '요청이 성공해야 함', hint: '고른 요청은 보낼 때마다 성공(2xx)해야 합니다. 합친 뒤 권한이나 조건에 막혀 거절되면 위반입니다. 예: 읽기 전용 사용자도 지표를 조회할 수 있다' },
]
/** 서버가 준 요청 목록("이름: POST /주소 (…)")에서 이름만 꺼낸다 */
export const stepNames = (steps: string[]): string[] => steps.map((s) => /^(.*): (?:GET|POST|PUT|PATCH|DELETE) \//.exec(s)?.[1] ?? s)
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

/** 볼 행의 조건 하나. 값은 칸에 적은 글자 그대로 둔다. byField면 값 칸에 적은 것이 같은 행의 다른 필드 이름이다 */
export type Cond = { field: string; op: string; value: string; byField?: boolean }
const MAX_CONDS = 5
/** 두 표 비교에서 셀 것. 묶어서 비교(group)는 앞의 둘만 쓴다 */
const AGGREGATES = [
  { value: 'count', label: '행 수' },
  { value: 'sum', label: '필드 합계' },
  { value: 'max', label: '필드 최댓값' },
  { value: 'min', label: '필드 최솟값' },
]
const usesField = (aggregate: string | undefined) => aggregate === 'sum' || aggregate === 'max' || aggregate === 'min'
/** 조건의 값: null, true, false는 그 뜻으로, 나머지는 비교할 값과 같게 읽는다 */
const condValue = (t: string): unknown => {
  const x = t.trim()
  return x === 'null' ? null : x === 'true' ? true : x === 'false' ? false : rightValue(x)
}
const whereOf = (conds: Cond[]) => {
  const w = conds.filter((c) => c.field.trim()).map((c) => ({ field: c.field.trim(), op: c.op, value: c.byField ? { field: c.value.trim() } : condValue(c.value) }))
  return w.length ? { where: w } : {}
}
/** 규칙의 where를 양식의 조건으로. 양식으로 다시 적었을 때 같은 값이 되지 않으면 null */
function condsOf(where: unknown): Cond[] | null {
  if (where === undefined) return []
  if (!Array.isArray(where)) return null
  const out: Cond[] = []
  for (const c of where as Record<string, unknown>[]) {
    const ref = c?.value && typeof c.value === 'object' ? (c.value as Record<string, unknown>).field : undefined
    if (typeof ref === 'string' && typeof c.field === 'string' && typeof c.op === 'string') {
      out.push({ field: c.field, op: c.op, value: ref, byField: true })
      continue
    }
    const value = c?.value === null ? 'null' : String(c?.value)
    if (typeof c?.field !== 'string' || typeof c.op !== 'string' || condValue(value) !== c.value) return null
    out.push({ field: c.field, op: c.op, value })
  }
  return out
}
/** 두 표 비교의 한쪽(other, plus)을 양식의 칸으로. 그쪽에 따로 붙은 조건은 양식에 칸이 없다 */
function sideToForm(side: unknown, prefix: string, f: Record<string, string>): boolean {
  const s = side as Record<string, unknown> | null
  if (!s || typeof s !== 'object' || s.where !== undefined || typeof s.table !== 'string') return false
  f[`${prefix}Table`] = s.table
  f[`${prefix}Aggregate`] = typeof s.aggregate === 'string' ? s.aggregate : 'count'
  if (Array.isArray(s.by)) f[`${prefix}By`] = (s.by as unknown[]).join(', ')
  if (typeof s.field === 'string') f[`${prefix}Field`] = s.field
  return true
}

/** 규칙 내용을 양식의 칸으로 되돌린다. 양식이 모르는 종류나 모양이면 null(양식으로 고칠 수 없다) */
export function ruleToForm(rule: Record<string, unknown> | null | undefined): { kind: RuleKind; table: string; f: Record<string, string>; conds: Cond[] } | null {
  if (!rule || !RULE_KINDS.some((k) => k.kind === rule.type)) return null
  const conds = condsOf(rule.where)
  if (!conds) return null
  const f: Record<string, string> = { op: '>=', aggregate: 'count' }
  if (rule.type === 'compare') {
    // 견줄 값이 다른 표가 아니라 숫자나 입력 값이면 "비교할 값" 칸으로
    if (rule.other === undefined) f.otherKind = 'value'
    else if (!sideToForm(rule.other, 'other', f)) return null
    if (rule.plus !== undefined && !sideToForm(rule.plus, 'plus', f)) return null
  }
  for (const k of ['field', 'op', 'aggregate', 'values', 'itemField', 'start', 'end', 'step']) if (typeof rule[k] === 'string') f[k] = rule[k] as string
  for (const k of ['subject', 'by']) if (Array.isArray(rule[k])) f[k] = (rule[k] as unknown[]).join(', ')
  if (rule.right !== undefined && rule.right !== null) f.right = String(rule.right)
  return { kind: rule.type as RuleKind, table: typeof rule.table === 'string' ? rule.table : '', f, conds }
}

/**
 * AI 없이 양식으로 규칙을 쓴다. 넣으면 초안이 되고, 서버가 만든 문장을 읽어 보고 승인한다.
 * editing이 있으면 그 규칙을 고치는 중이다. 같은 id의 새 초안으로 바꿔 넣고, 승인했던 규칙도 다시 승인해야 한다.
 */
export function RuleForm({
  id,
  tables,
  steps,
  taken,
  open,
  onAdded,
  editing,
  onCancelEdit,
  observed,
  observedOn,
}: {
  id: string
  tables: string[]
  /** 연결 파일의 요청 이름. "요청이 성공해야 함" 규칙이 고를 것 */
  steps: string[]
  taken: string[]
  open: boolean
  onAdded: (s: RuleSet) => void
  editing?: ProjectRule | null
  onCancelEdit?: () => void
  /** 마지막으로 통과한 연결 시험에서 관측한 표. 필드 이름을 여기서 고르게 한다 */
  observed?: ObservedTable[]
  observedOn?: string
}) {
  const api = useApi()
  const from = editing ? ruleToForm(editing.rule) : null
  const [kind, setKind] = useState<RuleKind>(from?.kind ?? 'each')
  const [requirement, setRequirement] = useState(editing?.requirement ?? '')
  const [ruleId, setRuleId] = useState(editing?.id ?? '')
  const [table, setTable] = useState(from?.table || (tables[0] ?? ''))
  const [f, setF] = useState<Record<string, string>>(from?.f ?? { op: '>=', aggregate: 'count' })
  const [conds, setConds] = useState<Cond[]>(from?.conds ?? [])
  const [err, setErr] = useState<Error | null>(null)
  const [added, setAdded] = useState<string | null>(null)
  const [byAi, setByAi] = useState<SentenceRuleResult | null>(null)
  // 연결한 AI가 있을 때만 "문장으로 초안" 버튼을 보인다. 없어도 양식은 그대로 쓴다
  const [ai] = useAsync(() => (api.getAi && api.draftRuleFromSentence ? api.getAi().catch(() => null) : Promise.resolve(null)), [api])
  if (!api.draftRule) return null
  const connected = ai.state === 'ready' && ai.data?.connected ? ai.data : null
  const askAi = async () => {
    setErr(null)
    setAdded(null)
    setByAi(null)
    try {
      const res = await api.draftRuleFromSentence!(id, requirement.trim())
      setByAi(res)
      onAdded(res.rules)
      if (res.drafted) setRequirement('')
    } catch (e) {
      setErr(e as Error)
    }
  }
  const set = (k: string) => (e: { target: { value: string } }) => setF((x) => ({ ...x, [k]: e.target.value }))
  const v = (k: string) => (f[k] ?? '').trim()
  const auto = `RULE_${taken.length + 1}`
  const build = (): Record<string, unknown> => {
    const id2 = ruleId.trim() || (taken.includes(auto) ? `RULE_${Date.now() % 100000}` : auto)
    const base: Record<string, unknown> = { id: id2, title: requirement.trim().slice(0, 200), type: kind, ...(kind === 'succeeds' ? {} : { table, ...whereOf(conds) }) }
    const side = (p: string) => ({
      table: f[`${p}Table`] ?? tables[0],
      ...(list(v(`${p}By`)).length ? { by: list(v(`${p}By`)) } : {}),
      aggregate: f[`${p}Aggregate`] ?? 'count',
      ...(usesField(f[`${p}Aggregate`]) ? { field: v(`${p}Field`) } : {}),
    })
    switch (kind) {
      case 'each':
        return { ...base, subject: list(v('subject')), field: v('field'), op: v('op'), right: rightValue(v('right')) }
      case 'unique':
        return { ...base, by: list(v('by')) }
      case 'group':
        // 최댓값과 최솟값은 두 표 비교에만 있다. 거기서 고른 채로 종류를 바꿨으면 행 수로 둔다
        return { ...base, by: list(v('by')), aggregate: v('aggregate') === 'sum' ? 'sum' : 'count', ...(v('aggregate') === 'sum' ? { field: v('field') } : {}), op: v('op'), right: rightValue(v('right')) }
      case 'perInput':
        return { ...base, values: v('values'), ...(v('itemField') ? { itemField: v('itemField') } : {}), field: v('field'), op: v('op'), right: rightValue(v('right')) }
      case 'noOverlap':
        return { ...base, by: list(v('by')), subject: list(v('subject')), start: v('start'), end: v('end') }
      case 'compare':
        return {
          ...base,
          ...(list(v('by')).length ? { by: list(v('by')) } : {}),
          aggregate: v('aggregate'),
          ...(usesField(v('aggregate')) ? { field: v('field') } : {}),
          ...(f.plusTable ? { plus: side('plus') } : {}),
          op: v('op'),
          ...(f.otherKind === 'value' ? { right: rightValue(v('right')) } : { other: side('other') }),
        }
      case 'succeeds':
        return { ...base, step: f.step ?? steps[0] }
    }
  }
  const save = async () => {
    setErr(null)
    setAdded(null)
    setByAi(null)
    try {
      const rule = build()
      onAdded(await api.draftRule!(id, requirement.trim(), rule, editing ? true : undefined))
      setAdded(String(rule.id))
      if (editing) {
        onCancelEdit?.()
        return
      }
      setRequirement('')
      setRuleId('')
      setConds([])
    } catch (e) {
      setErr(e as Error)
    }
  }
  // 표의 필드를 적는 칸. 나머지 칸(비교할 값, 입력의 대상)은 표의 필드가 아니다
  const TABLE_FIELDS: Record<RuleKind, string[]> = { each: ['subject', 'field'], unique: ['by'], group: v('aggregate') === 'sum' ? ['by', 'field'] : ['by'], perInput: ['field'], noOverlap: ['by', 'subject', 'start', 'end'], compare: usesField(v('aggregate')) ? ['by', 'field'] : ['by'], succeeds: [] }
  const fieldsOf = (t: string) => {
    const o = observed?.find((x) => x.table === t)
    return o && o.fields.length > 0 ? o.fields : null
  }
  const known = fieldsOf(table)
  const written = kind === 'succeeds' ? [] : [...TABLE_FIELDS[kind].flatMap((k) => list(v(k))), ...conds.flatMap((c) => (c.field.trim() ? [c.field.trim(), ...(c.byField ? [c.value.trim()] : [])] : [])).filter(Boolean)]
  const unknown = known ? [...new Set(written)].filter((name) => !known.includes(name)) : []
  // 두 표 비교의 다른 표에 적은 필드도 그 표에서 본 필드와 맞춰 본다
  const otherUnknown = (kind === 'compare' ? [...(f.otherKind === 'value' ? [] : ['other']), ...(f.plusTable ? ['plus'] : [])] : []).flatMap((p) => {
    const t = f[`${p}Table`] ?? tables[0]
    const has = fieldsOf(t)
    const names = [...list(v(`${p}By`)), ...(usesField(f[`${p}Aggregate`]) ? list(v(`${p}Field`)) : [])].filter((name) => has && !has.includes(name))
    return names.length ? [{ table: t, names: [...new Set(names)], has: has! }] : []
  })
  const fieldList = `rule-fields-${id}`
  const field = (k: string, label: string, help: string, placeholder = '') => (
    <label className="rule-field" key={k}>
      <span>{label}</span>
      <input type="text" value={f[k] ?? ''} onChange={set(k)} placeholder={placeholder} aria-label={label} list={known && TABLE_FIELDS[kind].includes(k) ? fieldList : undefined} />
      <small className="dim">{help}</small>
    </label>
  )
  const sideFields = (p: string, what: string) => (
    <>
      <label className="rule-field">
        <span>{what} 표</span>
        <select value={f[`${p}Table`] ?? tables[0]} onChange={set(`${p}Table`)} aria-label={`${what} 표`}>
          {tables.map((t) => (
            <option key={t} value={t}>
              {t}
            </option>
          ))}
        </select>
        <small className="dim">{fieldsOf(f[`${p}Table`] ?? tables[0]) ? `본 필드: ${fieldsOf(f[`${p}Table`] ?? tables[0])!.join(', ')}` : '같은 표를 골라도 됩니다'}</small>
      </label>
      {field(`${p}By`, `${what} 표에서 대상을 가리키는 필드`, '위의 "묶을 필드"와 같은 수만큼, 같은 순서로. 값이 같은 것끼리 견줍니다', 'id')}
      <label className="rule-field">
        <span>{what} 표에서 셀 것</span>
        <select value={f[`${p}Aggregate`] ?? 'count'} onChange={set(`${p}Aggregate`)} aria-label={`${what} 표에서 셀 것`}>
          {AGGREGATES.map((a) => (
            <option key={a.value} value={a.value}>
              {a.label}
            </option>
          ))}
        </select>
        <small className="dim">대상마다 행이 하나인 표에서는 합계가 그 행의 값입니다</small>
      </label>
      {usesField(f[`${p}Aggregate`]) && field(`${p}Field`, `${what} 표에서 볼 필드`, '숫자 필드', 'stock')}
    </>
  )
  const setCond = (i: number, k: 'field' | 'op' | 'value') => (e: { target: { value: string } }) => setConds((cs) => cs.map((c, j) => (j === i ? { ...c, [k]: e.target.value } : c)))
  const where = kind !== 'succeeds' && (
    <fieldset className="rule-where">
      <legend>볼 행의 조건 (선택)</legend>
      <small className="dim">
        적으면 조건이 모두 맞는 행만 이 규칙이 봅니다. 예: status 같음 PAID. 값이 비어 있는 행은 값 칸에 null을 적습니다. "같은 행의 필드"를 고르면 값 칸에 필드 이름을 적어 그 행의 두 필드를 견줍니다.{kind === 'compare' && ' 위에서 고른 첫 표의 행에만 적용됩니다.'}
      </small>
      {conds.map((c, i) => (
        <div className="rule-cond" key={i}>
          <input type="text" value={c.field} onChange={setCond(i, 'field')} placeholder="status" aria-label={`조건 ${i + 1}의 필드`} list={known ? fieldList : undefined} />
          <select value={c.op} onChange={setCond(i, 'op')} aria-label={`조건 ${i + 1}의 비교`}>
            {OPS.map((o) => (
              <option key={o.op} value={o.op}>
                {o.label}
              </option>
            ))}
          </select>
          <select value={c.byField ? 'field' : 'value'} onChange={(e) => setConds((cs) => cs.map((x, j) => (j === i ? { ...x, byField: e.target.value === 'field' } : x)))} aria-label={`조건 ${i + 1}에서 견줄 것`}>
            <option value="value">값</option>
            <option value="field">같은 행의 필드</option>
          </select>
          <input type="text" value={c.value} onChange={setCond(i, 'value')} placeholder={c.byField ? 'total' : 'PAID'} aria-label={`조건 ${i + 1}의 값`} list={known && c.byField ? fieldList : undefined} />
          <button type="button" className="btn" onClick={() => setConds((cs) => cs.filter((_, j) => j !== i))} aria-label={`조건 ${i + 1} 빼기`}>
            빼기
          </button>
        </div>
      ))}
      {conds.length < MAX_CONDS && (
        <button type="button" className="btn" onClick={() => setConds((cs) => [...cs, { field: '', op: '==', value: '' }])}>
          조건 더하기
        </button>
      )}
    </fieldset>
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
    <Fold title={editing ? `규칙 ${editing.id} 고치기` : '양식으로 규칙 쓰기'} hint={editing ? '고쳐 넣으면 초안이 됩니다' : 'AI 없이 종류를 고르고 칸을 채웁니다'} open={open || !!editing || !!added || !!err || !!byAi}>
      {editing && (
        <p className="ai-note" role="status">
          <strong>{editing.id}</strong>를 고치는 중입니다. 다시 넣으면 지금 규칙이 이 내용의 초안으로 바뀝니다.
          {editing.decision.status === 'adopted' && ' 승인했던 규칙이라 다시 읽고 승인하기 전까지는 판정에 쓰이지 않습니다.'} 고치기 전 내용은 기록에 남습니다.
        </p>
      )}
      <div className="rule-form">
        <label className="rule-field">
          <span>지켜야 할 것</span>
          <input type="text" value={requirement} maxLength={500} onChange={(e) => setRequirement(e.target.value)} placeholder="예: 결제 금액은 음수가 될 수 없다" aria-label="지켜야 할 것" />
          <small className="dim">한 문장으로 적습니다. 규칙의 제목이 됩니다.</small>
        </label>
        {!editing && api.draftRuleFromSentence && (
          <div className="rule-field rule-ai" aria-label="문장으로 AI에게 초안 맡기기">
            {connected ? (
              <>
                <ActionButton
                  run={askAi}
                  busyLabel={connected.provider === 'local' ? 'AI가 쓰는 중… 이 PC의 모델은 몇 분 걸릴 수 있습니다' : 'AI가 쓰는 중…'}
                  className="btn"
                  disabled={!requirement.trim()}
                  title={requirement.trim() ? undefined : '위에 지켜야 할 것을 한 문장으로 먼저 적어 주세요'}
                >
                  이 문장으로 AI에게 초안 맡기기
                </ActionButton>
                <small className="dim">
                  아래 칸을 채우는 대신 위 문장을 {connected.title ?? serviceName(connected.provider ?? '')}에 보내 규칙 초안을 받습니다. 문장과 함께 연결 파일의 요청 이름과 주소, 표 이름, 입력 형식, 연결 시험이나 점검에서 본 필드 이름이 갑니다. 소스
                  코드와 행의 값은 보내지 않습니다. 받은 초안은 위 목록에 들어가고, 승인하기 전에는 판정에 쓰이지 않습니다.
                </small>
              </>
            ) : (
              <small className="dim">
                <a href={href('/settings')}>AI를 연결하면</a> 아래 칸을 채우지 않고 문장만으로 초안을 받을 수 있습니다. 연결하지 않아도 아래 양식으로 모든 규칙을 쓸 수 있습니다.
              </small>
            )}
          </div>
        )}
        {byAi && (
          <div className="rule-field rule-ai-result" role="status">
            {byAi.drafted ? (
              <p className="ai-note">
                <span className="ai-tag">AI가 쓴 초안</span> <code className="rule-id">{byAi.drafted.id}</code>를 넣었습니다. 검사 방법: {byAi.drafted.readable} 위 목록에서 이 문장이 적은 요구사항과 같은 뜻인지 읽어 보고 승인하거나 거절하세요.
                {byAi.note && <span className="ai-basis">AI의 메모: {byAi.note}</span>}
              </p>
            ) : (
              <p className="af-warn">AI가 이 문장을 규칙으로 옮기지 못했습니다. {byAi.note} 아래 양식으로 직접 쓸 수 있습니다.</p>
            )}
            {byAi.warnings.map((w) => (
              <p className="af-warn" role="alert" key={w}>
                {w}
              </p>
            ))}
          </div>
        )}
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
        {kind === 'succeeds' ? (
          <label className="rule-field">
            <span>요청</span>
            <select value={f.step ?? steps[0]} onChange={set('step')} aria-label="성공해야 할 요청">
              {[...new Set([...steps, ...(f.step ? [f.step] : [])])].map((s) => (
                <option key={s} value={s}>
                  {s}
                </option>
              ))}
            </select>
            <small className="dim">
              연결 파일의 요청 가운데 하나입니다. 한쪽 브랜치에만 있는 요청이면 연결 파일의 기능 구분(features)도 적어 두세요. 그래야 그 기능이 없는 버전의 거절을 원래 있던 문제로 읽지 않습니다. 404와 5xx는 위반이 아니라 실행 실패(판단 보류)로 남습니다.
            </small>
          </label>
        ) : (
          <label className="rule-field">
            <span>표</span>
            <select value={table} onChange={(e) => setTable(e.target.value)} aria-label="볼 표">
              {tables.map((t) => (
                <option key={t} value={t}>
                  {t}
                </option>
              ))}
            </select>
            <small className="dim">
              {known
                ? `연결 시험(${observedOn ?? '마지막'})에서 본 필드: ${known.join(', ')}`
                : '결과로 읽을 표입니다. 위 1단계의 연결 시험을 통과시키면 이 표의 필드 이름을 여기서 고를 수 있습니다.'}
            </small>
          </label>
        )}
        {known && (
          <datalist id={fieldList}>
            {known.map((name) => (
              <option key={name} value={name} />
            ))}
          </datalist>
        )}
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
        {kind === 'compare' && (
          <>
            {field('by', '묶을 필드', '쉼표로 여러 개. 비우면 표 전체를 한 번에 견줍니다', 'productId')}
            <label className="rule-field">
              <span>셀 것</span>
              <select value={f.aggregate} onChange={set('aggregate')} aria-label="셀 것">
                {AGGREGATES.map((a) => (
                  <option key={a.value} value={a.value}>
                    {a.label}
                  </option>
                ))}
              </select>
            </label>
            {usesField(v('aggregate')) && field('field', v('aggregate') === 'sum' ? '더할 필드' : '볼 필드', '숫자 필드', 'qty')}
            <label className="rule-field">
              <span>조건</span>
              <select value={f.op} onChange={set('op')} aria-label="조건">
                {OPS.map((o) => (
                  <option key={o.op} value={o.op}>
                    {o.label}
                  </option>
                ))}
              </select>
              <small className="dim">위에서 센 값이 아래 견줄 값보다 어떠해야 하는지</small>
            </label>
            <label className="rule-field">
              <span>견줄 값</span>
              <select value={f.otherKind ?? 'table'} onChange={set('otherKind')} aria-label="견줄 값">
                <option value="table">다른 표의 값</option>
                <option value="value">숫자나 입력 값</option>
              </select>
              <small className="dim">숫자나 입력 값은 아래 "더할 값"으로 두 표를 더해 견줄 때 씁니다</small>
            </label>
            {f.otherKind === 'value' ? field('right', '비교할 값', '숫자 또는 입력 값("$이름")', '$stock') : sideFields('other', '견줄')}
            <label className="rule-field rule-check">
              <span>
                <input
                  type="checkbox"
                  checked={!!f.plusTable}
                  onChange={(e) => setF((x) => ({ ...x, plusTable: e.target.checked ? (x.otherTable ?? tables[0]) : '' }))}
                  aria-label="왼쪽에 더할 값 쓰기"
                />{' '}
                왼쪽에 더할 값 쓰기
              </span>
              <small className="dim">예: 주문 수량의 합에 남은 재고를 더한 값이 입고량과 같아야 할 때</small>
            </label>
            {!!f.plusTable && sideFields('plus', '더할')}
          </>
        )}
        {where}
        <label className="rule-field">
          <span>규칙 id</span>
          <input type="text" value={ruleId} onChange={(e) => setRuleId(e.target.value.toUpperCase())} placeholder={auto} aria-label="규칙 id" disabled={!!editing} />
          <small className="dim">{editing ? '고치는 동안에는 id를 바꾸지 않습니다. 다른 id로 쓰려면 지우고 새로 넣습니다.' : `대문자, 숫자, _만. 비우면 ${auto}`}</small>
        </label>
      </div>
      {unknown.length > 0 && (
        <p className="af-warn" role="alert">
          연결 시험에서 본 <code>{table}</code> 표에는 <code>{unknown.join(', ')}</code> 필드가 없습니다. 있는 필드: {known!.join(', ')}. 다른 브랜치에서만 생기는 필드가 아니라면 오타입니다. 없는 필드를 가리키는 규칙을 승인하면 점검이 판단 보류로
          끝납니다.
        </p>
      )}
      {otherUnknown.map((u) => (
        <p className="af-warn" role="alert" key={u.table + u.names.join()}>
          연결 시험에서 본 <code>{u.table}</code> 표에는 <code>{u.names.join(', ')}</code> 필드가 없습니다. 있는 필드: {u.has.join(', ')}.
        </p>
      ))}
      <div className="proposal-actions">
        <ActionButton run={save} busyLabel="넣는 중…" className="btn btn-primary" disabled={!requirement.trim() || (kind === 'succeeds' ? steps.length === 0 : !table)}>
          {editing ? '고친 규칙 다시 넣기' : '규칙 초안 넣기'}
        </ActionButton>
        {editing && (
          <button type="button" className="btn" onClick={onCancelEdit}>
            고치기 그만두기
          </button>
        )}
        {added && <span className="dim">{added}를 넣었습니다. 위 목록에서 문장을 읽어 보고 승인하세요.</span>}
      </div>
      {err && <ErrorBox error={err} title="규칙을 넣지 못했습니다" />}
    </Fold>
  )
}

const HISTORY_EVENT: Record<string, string> = { reopened: '결정을 취소함', replaced: '고쳐서 다시 넣음' }
const STATUS_WORD: Record<string, string> = { adopted: '승인', rejected: '거절', pending: '초안' }

/**
 * 규칙 하나. 초안은 승인하거나 거절하고, 이미 결정한 규칙도 결정을 취소하거나 고치거나 지울 수 있다.
 * 오타 난 규칙을 승인하면 그 프로젝트의 점검이 모두 판단 보류가 되므로 되돌릴 길이 화면에 있어야 한다.
 */
export function RuleRow({ projectId, r, onChange, onEdit }: { projectId: string; r: ProjectRule; onChange: (s: RuleSet) => void; onEdit?: (r: ProjectRule) => void }) {
  const api = useApi()
  const [err, setErr] = useState<Error | null>(null)
  const [asking, setAsking] = useState(false)
  const decide = (d: 'adopted' | 'rejected' | 'pending') => async () => {
    setErr(null)
    await api.decideRule(projectId, r.id, d).then(onChange, setErr)
  }
  const remove = async () => {
    setErr(null)
    await api.removeRule!(projectId, r.id).then(onChange, setErr)
  }
  const status = r.decision.status
  const canEdit = !!onEdit && !!api.draftRule && !!ruleToForm(r.rule)
  return (
    <article className="proposal" aria-label={`규칙 ${r.id}`}>
      <header>
        <h3>{r.requirement}</h3>
        <DecisionLine d={r.decision} />
      </header>
      <p className="dim">
        검사 방법: {r.readable} <code className="rule-id">{r.id}</code>
      </p>
      {r.draftedBy && <p className="dim">초안: {draftSource(r.draftedBy)}</p>}
      {r.draftedBy?.inferred && (
        <p className="ai-note">
          {r.draftedBy.tool === 'source' ? (
            <>
              <span className="ai-tag">자동 후보</span> 사람이 말한 요구사항이 아니라 연결 시험의 결과에서 지켜진 조건입니다. 이 프로젝트가 정말 지켜야 하는 것만 승인하고 나머지는 거절하세요.
            </>
          ) : (
            <>
              <span className="ai-tag">AI가 제안한 후보</span> 사람이 말한 요구사항이 아니라 AI가 코드를 읽고 제안했습니다. 이 프로젝트가 정말 지켜야 하는 것인지 확인하고 승인하세요.
            </>
          )}
          {r.draftedBy.basis && <span className="ai-basis">근거: {r.draftedBy.basis}</span>}
        </p>
      )}
      <div className="proposal-actions">
        {status === 'pending' ? (
          <>
            <ActionButton run={decide('adopted')} busyLabel="저장 중…" className="btn btn-primary">
              규칙 승인
            </ActionButton>
            <ActionButton run={decide('rejected')} busyLabel="저장 중…">
              거절
            </ActionButton>
          </>
        ) : (
          <ActionButton run={decide('pending')} busyLabel="저장 중…" className="btn btn-sm">
            {status === 'adopted' ? '승인 취소' : '거절 취소'}
          </ActionButton>
        )}
        {canEdit && (
          <button type="button" className="btn btn-sm" onClick={() => onEdit!(r)}>
            고치기
          </button>
        )}
        {api.removeRule &&
          (asking ? (
            <span className="confirm" role="group" aria-label={`${r.id} 지우기 확인`}>
              <span>{status === 'adopted' ? '지우면 이 규칙은 판정에서 빠집니다. 지울까요?' : '이 규칙을 지울까요?'}</span>
              <ActionButton run={remove} busyLabel="지우는 중…" className="btn btn-sm btn-danger">
                지우기 확인
              </ActionButton>
              <button type="button" className="btn btn-sm" onClick={() => setAsking(false)}>
                그만두기
              </button>
            </span>
          ) : (
            <button type="button" className="btn btn-sm" onClick={() => setAsking(true)}>
              지우기
            </button>
          ))}
      </div>
      {status !== 'pending' && <p className="dim">{status === 'adopted' ? '잘못 승인했으면 승인 취소로 초안으로 되돌리거나, 고쳐서 다시 넣거나, 지울 수 있습니다.' : '거절한 규칙은 판정에 쓰이지 않습니다.'}</p>}
      {(r.history?.length ?? 0) > 0 && (
        <Fold title={`지난 기록 ${r.history!.length}건`} hint="취소한 결정과 고치기 전 내용">
          <ul className="rule-history">
            {r.history!.map((h, i) => (
              <li key={i}>
                {new Date(h.at).toLocaleString('ko-KR')} {HISTORY_EVENT[h.event] ?? h.event}. 그 전 상태: {STATUS_WORD[h.decision?.status ?? 'pending'] ?? h.decision?.status}
                {h.decision?.by ? ` (${h.decision.by})` : ''}
                {h.readable ? `, 검사 방법: ${h.readable}` : ''}
              </li>
            ))}
          </ul>
        </Fold>
      )}
      {err && <ErrorBox error={err} title="저장하지 못했습니다" />}
    </article>
  )
}
