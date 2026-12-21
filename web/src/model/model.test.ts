import { describe, expect, it } from 'vitest'
import { deliveryEvents, expectedRecipients, firstViolationIndex, noticeRows, summarizeNotice } from './notice'
import { q1Existing, q2What, q3Fixed } from './questions'
import { cellState, columnsOf } from './run'
import { quickValidate } from './validate'
import { detail, findRun, inputOf, observation, record } from '../test/fixtures'
import { asFailed, asRunning } from '../test/fakeApi'

const overlapRun = findRun((r) => r.kind === 'run' && r.outcome === 'VIOLATION' && r.caseId === 'notice-overlap')
const fixedRun = findRun((r) => r.kind === 'fixed-recheck' && r.outcome === 'VIOLATION')

describe('공지 기대값과 발송 순서', () => {
  it('켜진 기능에 따라 기대 수신자를 계산한다 (계약 표)', () => {
    const input = inputOf(overlapRun)
    expect(expectedRecipients(input, []).size).toBe(0)
    expect(expectedRecipients(input, ['DEPARTMENT']).size).toBe(new Set(input.department).size)
    expect(expectedRecipients(input, ['KEYWORD']).size).toBe(new Set(input.keyword).size)
    expect(expectedRecipients(input, ['DEPARTMENT', 'KEYWORD']).size).toBe(new Set([...input.department, ...input.keyword]).size)
  })

  it('입력 요약의 겹침은 D∩K와 같다', () => {
    const input = inputOf(overlapRun)
    const s = summarizeNotice(input)
    expect(s.overlap).toEqual(input.department.filter((x: string) => input.keyword.includes(x)))
  })

  it('MERGED 발송 기록에서 처음 위반한 기록은 판정 모듈이 찾은 중복 학생의 두 번째 수신이다', () => {
    const input = inputOf(overlapRun)
    const obs = observation(overlapRun, 'MERGED')
    const events = deliveryEvents(obs.deliveries, expectedRecipients(input, obs.features))
    const i = firstViolationIndex(events)
    expect(i).toBeGreaterThan(0)
    const dupIds = Object.keys(record(overlapRun).checks.MERGED as object as Record<string, number>)
    expect(events[i].nth).toBe(2)
    expect(detail(overlapRun).violations.map((f) => f.subjectId)).toContain(events[i].studentId)
    // 화면 계산과 실행기 검사 요약이 같은 수의 위반 기록을 가리킨다
    const check = record(overlapRun).checks.MERGED as { excessDeliveries: number }
    expect(events.filter((e) => e.violation === 'NOTICE_DUPLICATE').length).toBe(check.excessDeliveries)
    expect(dupIds.length).toBeGreaterThan(0)
  })

  it('BASE·A·B는 위반 기록이 없다', () => {
    const input = inputOf(overlapRun)
    for (const v of ['BASE', 'A', 'B']) {
      const obs = observation(overlapRun, v)
      expect(firstViolationIndex(deliveryEvents(obs.deliveries, expectedRecipients(input, obs.features)))).toBe(-1)
    }
  })

  it('규칙 행은 실행기 검사 요약과 일치한다', () => {
    const c = record(overlapRun).checks.MERGED as never
    const rows = noticeRows(c, null)
    expect(rows.find((r) => r.key === 'dup')!.ok).toBe(false)
    expect(rows.find((r) => r.key === 'missing')!.ok).toBe(true)
  })
})

describe('세 질문', () => {
  it('병합 전용 위반이면 "기존 버전에서 생기지 않음"', () => {
    const run = detail(overlapRun)
    expect(q1Existing(run).headline).toContain('처음')
    expect(q2What(run).headline).toContain(`${run.violations.length}건`)
  })
  it('브랜치 단독·기존 위반이 섞이면 "예"로 답한다', () => {
    const run = detail(overlapRun)
    const [first, ...rest] = run.violations
    const br = { ...run, violations: [{ ...first, classification: 'BRANCH_FAILURE' as const, firstSeen: 'A' as const }, ...rest] }
    expect(q1Existing(br).headline).toContain('브랜치')
    const pre = { ...run, violations: [{ ...first, classification: 'PRE_EXISTING' as const, firstSeen: 'BASE' as const }, ...rest] }
    expect(q1Existing(pre).headline).toContain('기존 버전부터')
  })
  it('수정본이 모두 해결하면 질문 3이 "예"', () => {
    const run = detail(fixedRun)
    expect(q3Fixed(run, []).tone).toBe('ok')
  })
  it('수정본이 없으면 연결된 재검증 실행을 가리킨다', () => {
    const run = detail(overlapRun)
    const child = { ...detail(fixedRun), parentRunId: overlapRun }
    expect(q3Fixed(run, [child]).link?.runId).toBe(child.runId)
    expect(q3Fixed(run, []).tone).toBe('muted')
  })
  it('판정 보류·충돌·실행 중·실패는 답하지 않는다', () => {
    const inc = detail(findRun((r) => r.outcome === 'INCONCLUSIVE'))
    const tc = detail(findRun((r) => r.outcome === 'TEXT_CONFLICT'))
    for (const r of [inc, tc]) for (const q of [q1Existing, q2What]) expect(q(r).tone).toBe('warn')
    expect(q1Existing(asRunning(detail(overlapRun))).tone).toBe('busy')
    expect(q3Fixed(asFailed(detail(overlapRun)), []).tone).toBe('bad')
  })
})

describe('열 상태', () => {
  it('빈 결과·실행 중·빌드 실패·텍스트 충돌을 서로 다르게 표시한다', () => {
    const run = detail(overlapRun)
    expect(columnsOf(run)).toEqual(['BASE', 'A', 'B', 'MERGED'])
    expect(columnsOf(detail(fixedRun))).toContain('FIXED')
    expect(cellState(run, 'MERGED').kind).toBe('executed')
    expect(cellState(asRunning(run), 'A').kind).toBe('running')
    expect(cellState(asRunning(run, 'queued'), 'A').kind).toBe('queued')
    const prog = { ...asRunning(run), progress: { BASE: 'observed' as const, A: 'running' as const, B: 'pending' as const, MERGED: 'pending' as const } }
    expect(cellState(prog, 'BASE').label).toContain('관측 완료')
    expect(cellState(prog, 'B').kind).toBe('queued')
    expect(cellState(asFailed(run), 'A').kind).toBe('run-failed')
    const bf = detail(findRun((r) => r.outcome === 'INCONCLUSIVE' && record(r.runId).verdict.reasons.some((x) => x.includes('BUILD_FAILED'))))
    expect(cellState(bf, 'MERGED')).toMatchObject({ kind: 'failed', label: '빌드 실패' })
    const tc = detail(findRun((r) => r.outcome === 'TEXT_CONFLICT'))
    expect(cellState(tc, 'MERGED')).toMatchObject({ kind: 'skipped', label: '병합 불가' })
  })
})

describe('빠른 입력 검사', () => {
  it('실제 입력은 통과하고 집합 안 중복·형식 오류를 잡는다', () => {
    expect(quickValidate(inputOf(overlapRun), 'notice')).toEqual([])
    const bad = { ...inputOf(overlapRun), department: ['S01', 'S01', 'X9'] }
    const errs = quickValidate(bad, 'notice')
    expect(errs.some((e) => e.includes('중복'))).toBe(true)
    expect(errs.some((e) => e.includes('형식'))).toBe(true)
    expect(quickValidate(inputOf(overlapRun), 'booking').some((e) => e.includes('booking'))).toBe(true)
  })
})
