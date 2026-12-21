import type { Finding, NoticeCheck, NoticeDelivery, NoticeInput, VersionCheck } from '../api/types'

export function isNoticeInput(x: unknown): x is NoticeInput {
  const o = x as NoticeInput
  return !!o && o.domain === 'notice' && Array.isArray(o.students) && Array.isArray(o.department) && Array.isArray(o.keyword)
}

export function isNoticeCheck(c: VersionCheck | undefined): c is NoticeCheck {
  return !!c && typeof (c as NoticeCheck).totalDeliveries === 'number'
}

/** docs/02-contract.md "공지 알림" 표: 켜진 기능에 따라 받아야 할 학생 집합 */
export function expectedRecipients(input: NoticeInput, features: string[]): Set<string> {
  const s = new Set<string>()
  if (features.includes('DEPARTMENT')) input.department.forEach((x) => s.add(x))
  if (features.includes('KEYWORD')) input.keyword.forEach((x) => s.add(x))
  return s
}

export interface InputSummary {
  students: number
  department: number
  keyword: number
  overlap: string[]
  outside: string[]
  union: number
}

/** 미리보기용 입력 요약. 값은 모두 입력에서 계산한다. */
export function summarizeNotice(input: NoticeInput): InputSummary {
  const d = new Set(input.department)
  const k = new Set(input.keyword)
  const overlap = input.department.filter((x) => k.has(x))
  const outside = input.students.filter((x) => !d.has(x) && !k.has(x))
  return {
    students: input.students.length,
    department: d.size,
    keyword: k.size,
    overlap,
    outside,
    union: new Set([...d, ...k]).size,
  }
}

export interface DeliveryEvent extends NoticeDelivery {
  index: number
  /** 이 학생이 몇 번째로 받은 기록인지 (1부터) */
  nth: number
  expected: boolean
  /** 이 기록 때문에 위반이 생겼으면 규칙 코드 */
  violation: 'NOTICE_DUPLICATE' | 'NOTICE_NON_TARGET' | null
}

/** 발송 기록을 순서대로 훑으며 처음 위반이 생긴 지점을 찾는다. */
export function deliveryEvents(deliveries: NoticeDelivery[], expected: Set<string>): DeliveryEvent[] {
  const seen = new Map<string, number>()
  return deliveries.map((d, index) => {
    const nth = (seen.get(d.studentId) ?? 0) + 1
    seen.set(d.studentId, nth)
    const exp = expected.has(d.studentId)
    const violation = !exp ? 'NOTICE_NON_TARGET' : nth > 1 ? 'NOTICE_DUPLICATE' : null
    return { ...d, index, nth, expected: exp, violation }
  })
}

export function firstViolationIndex(events: DeliveryEvent[]) {
  return events.findIndex((e) => e.violation !== null)
}

/** 학생 한 명이 받은 경로 목록 */
export function channelsBy(deliveries: NoticeDelivery[] | undefined, studentId: string) {
  return (deliveries ?? []).filter((d) => d.studentId === studentId).map((d) => d.channel)
}

/** 규칙별로 묶기 */
export function groupFindings(findings: Finding[]) {
  const m = new Map<string, Finding[]>()
  for (const f of findings) m.set(f.rule, [...(m.get(f.rule) ?? []), f])
  return [...m.entries()].map(([rule, list]) => ({ rule, list }))
}

/** 줄 단위 비교 행: 기대·실제·충족 여부 */
export interface CheckRow {
  key: string
  label: string
  expected: string
  actual: string
  ok: boolean
  ids?: string[]
}

export function noticeRows(check: NoticeCheck, expectedCount: number | null): CheckRow[] {
  const dupIds = Object.keys(check.duplicateRecipients)
  const ntIds = Object.keys(check.nonTarget)
  const rows: CheckRow[] = []
  if (expectedCount !== null) {
    rows.push({
      key: 'recipients',
      label: '받은 학생 수',
      expected: `${expectedCount}명`,
      actual: `${check.distinctRecipients}명`,
      ok: check.distinctRecipients === expectedCount && check.missing.length === 0 && ntIds.length === 0,
    })
  }
  rows.push(
    {
      key: 'total',
      label: '총 발송',
      expected: expectedCount === null ? '—' : `${expectedCount}건`,
      actual: `${check.totalDeliveries}건`,
      ok: expectedCount === null ? check.excessDeliveries === 0 : check.totalDeliveries === expectedCount,
    },
    { key: 'dup', label: '중복 수신', expected: '0명', actual: `${dupIds.length}명 (초과 ${check.excessDeliveries}건)`, ok: dupIds.length === 0, ids: dupIds },
    { key: 'missing', label: '누락', expected: '0명', actual: `${check.missing.length}명`, ok: check.missing.length === 0, ids: check.missing },
    { key: 'nonTarget', label: '대상 밖 수신', expected: '0명', actual: `${ntIds.length}명`, ok: ntIds.length === 0, ids: ntIds },
  )
  return rows
}
