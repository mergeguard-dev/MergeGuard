import type { BookingInput, VersionCheck } from '../api/types'
import { ruleLabel } from './labels'

/** 실행기 예약 검사 요약(run.json checks.<버전>) */
export interface BookingCheck {
  passed: boolean
  order: string[]
  responses: Record<string, string>
  expectedResponses: Record<string, string>
  dbState: Record<string, string>
  expectedDbState: Record<string, string>
  overlaps: string[]
  violations: string[]
}

export interface BookingCall {
  request: string
  outcome: string
  httpStatus: number
  body: string
}

export interface BookingObservation {
  status: string
  detail: string
  features: string[]
  calls: BookingCall[]
  bookings: { id: string; room: string; start: number; end: number }[]
  steps: string[]
}

export function isBookingCheck(c: VersionCheck | undefined): c is BookingCheck & VersionCheck {
  return !!c && typeof (c as unknown as BookingCheck).expectedResponses === 'object' && typeof (c as unknown as BookingCheck).dbState === 'object'
}

export function isBookingObservation(o: unknown): o is BookingObservation {
  return !!o && Array.isArray((o as BookingObservation).calls) && Array.isArray((o as BookingObservation).bookings)
}

export function isBookingInput(x: unknown): x is BookingInput {
  const o = x as BookingInput
  return !!o && o.domain === 'booking' && !!o.existing && !!o.newBooking
}

export interface Span {
  id: string
  start: number
  end: number
}

/** "09:00~10:10" → 분 단위 구간 */
export function parseRange(id: string, s: string): Span | null {
  const m = /^(\d{1,2}):(\d{2})~(\d{1,2}):(\d{2})$/.exec(s.trim())
  if (!m) return null
  return { id, start: +m[1] * 60 + +m[2], end: +m[3] * 60 + +m[4] }
}

export function spansOf(state: Record<string, string> | undefined): Span[] {
  return Object.entries(state ?? {})
    .map(([id, r]) => parseRange(id, r))
    .filter((x): x is Span => !!x)
}

export function hhmm(m: number) {
  return `${String(Math.floor(m / 60)).padStart(2, '0')}:${String(m % 60).padStart(2, '0')}`
}

/** 시작 포함·끝 미포함 구간의 겹침(docs/02-contract.md). 맞닿으면 겹치지 않는다. */
export function overlapOf(a: Span, b: Span): Span | null {
  const s = Math.max(a.start, b.start)
  const e = Math.min(a.end, b.end)
  return s < e ? { id: `${a.id}+${b.id}`, start: s, end: e } : null
}

export function overlapsIn(spans: Span[]): Span[] {
  const out: Span[] = []
  for (let i = 0; i < spans.length; i++) for (let j = i + 1; j < spans.length; j++) {
    const o = overlapOf(spans[i], spans[j])
    if (o) out.push(o)
  }
  return out
}

export const OUTCOME_KO: Record<string, string> = { ACCEPTED: '수락', REJECTED: '거절', SKIPPED: '건너뜀(기능 없음)' }
export const REQUEST_KO: Record<string, string> = { EXTEND: '기존 예약 연장', BOOK: '신규 예약' }
export const BOOKING_KO: Record<string, string> = { EXISTING: '기존 예약', NEW: '신규 예약' }

export interface ResponseDbGap {
  request: string
  response: string
  db: string
  consistent: boolean
}

/**
 * API 응답과 최종 DB 상태가 서로 맞는지 본다.
 * 신규 예약: 수락이면 NEW가 DB에 있어야 하고 거절이면 없어야 한다.
 * 연장: 수락이면 EXISTING 끝이 입력의 연장 시각이어야 하고 거절이면 원래 끝이어야 한다.
 */
export function responseDbGaps(check: BookingCheck, input: BookingInput | null): ResponseDbGap[] {
  const db = check.dbState ?? {}
  return check.order.map((req) => {
    const resp = (check.responses[req] ?? '').split(' ')[0]
    if (resp === 'SKIPPED' || !resp) return { request: req, response: resp, db: '—', consistent: true }
    if (req === 'BOOK') {
      const has = 'NEW' in db
      return { request: req, response: resp, db: has ? `NEW ${db.NEW}` : 'NEW 없음', consistent: (resp === 'ACCEPTED') === has }
    }
    if (req === 'EXTEND' && input) {
      const ex = parseRange('EXISTING', db.EXISTING ?? '')
      const extended = input.existing.end + input.extendMinutes
      const isExt = ex?.end === extended
      return { request: req, response: resp, db: ex ? `EXISTING ${db.EXISTING}` : 'EXISTING 없음', consistent: (resp === 'ACCEPTED') === isExt }
    }
    return { request: req, response: resp, db: '—', consistent: true }
  })
}

/** 입력에서 바로 보이는 상황: 연장 후 끝과 신규 시작의 관계 */
export function describeBookingInput(input: BookingInput) {
  const extendedEnd = input.existing.end + input.extendMinutes
  const gap = input.newBooking.start - extendedEnd
  const relation = gap < 0 ? `연장하면 ${-gap}분 겹침` : gap === 0 ? '연장하면 정확히 맞닿음(겹침 아님)' : `연장해도 ${gap}분 떨어짐`
  return { extendedEnd, gap, relation }
}

/** 검사기가 남긴 위반 한 줄("BOOKING_STATE NEW: 기대 없음, 실제 10:00~11:00")을 화면 용어로 바꾼다. 형식이 다르면 원문 그대로 */
export function violationText(line: string): string {
  const m = /^(BOOKING_[A-Z_]+) ([A-Z+]+): (.*)$/.exec(line)
  if (!m) return line
  const ko = (s: string) => s.replace(/EXISTING|NEW|EXTEND|BOOK|ACCEPTED|REJECTED|SKIPPED/g, (k) => BOOKING_KO[k] ?? REQUEST_KO[k] ?? OUTCOME_KO[k] ?? k)
  return `${ruleLabel(m[1])}, ${ko(m[2]).replace('+', '과 ')}: ${ko(m[3])}`
}
