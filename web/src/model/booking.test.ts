import { describe, expect, it } from 'vitest'
import { describeBookingInput, overlapOf, parseRange, responseDbGaps, spansOf, overlapsIn, type BookingCheck } from './booking'
import { findRun, inputOf, record } from '../test/fixtures'

const overlapRun = findRun((r) => r.caseId === 'booking-overlap' && r.kind === 'run' && r.outcome === 'VIOLATION')
const boundaryRun = findRun((r) => r.caseId === 'booking-boundary' && r.outcome === 'PASS')
const check = (id: string, v: string) => record(id).checks[v as 'MERGED'] as unknown as BookingCheck

describe('예약 화면 계산', () => {
  it('시작 포함·끝 미포함: 맞닿으면 겹치지 않는다', () => {
    expect(overlapOf({ id: 'a', start: 540, end: 610 }, { id: 'b', start: 610, end: 660 })).toBeNull()
    expect(overlapOf({ id: 'a', start: 540, end: 610 }, { id: 'b', start: 600, end: 660 })).toMatchObject({ start: 600, end: 610 })
    expect(parseRange('X', '09:00~10:10')).toEqual({ id: 'X', start: 540, end: 610 })
  })
  it('화면이 그리는 겹침은 실행기 검사의 겹침 목록과 같다', () => {
    for (const id of [overlapRun, boundaryRun]) {
      const c = check(id, 'MERGED')
      expect(overlapsIn(spansOf(c.dbState)).length).toBe(c.overlaps.length)
    }
  })
  it('입력 설명: 겹침 입력은 음수 간격, 경계 입력은 0', () => {
    expect(describeBookingInput(inputOf(overlapRun)).gap).toBeLessThan(0)
    expect(describeBookingInput(inputOf(boundaryRun)).gap).toBe(0)
  })
  it('실제 MERGED 기록의 응답과 DB는 서로 일치한다(수락한 신규 예약이 DB에 있음)', () => {
    const gaps = responseDbGaps(check(overlapRun, 'MERGED'), inputOf(overlapRun))
    expect(gaps.every((g) => g.consistent)).toBe(true)
    // 응답은 수락인데 DB에 없으면 불일치로 잡는다
    const fake = { ...check(overlapRun, 'MERGED'), dbState: { EXISTING: '09:00~10:10' } }
    expect(responseDbGaps(fake, inputOf(overlapRun)).some((g) => !g.consistent)).toBe(true)
  })
})
