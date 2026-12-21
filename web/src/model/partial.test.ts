import { describe, expect, it } from 'vitest'
import { recordToDetail } from '../api/fixtures'
import type { RunRecord } from '../api/types'
import { q1Existing, q3Fixed } from './questions'
import { cellState } from './run'

describe('판정이 없는 실행 기록', () => {
  it('실패로 보이고 예외 없이 처리된다', () => {
    const partial = { runId: 'R-PARTIAL', parentRunId: null, kind: 'run', startedAt: '2026-12-18T06:16:49Z', domain: 'notice', caseId: 'x', project: { repo: '/x/notice-lab', refA: 'a', refB: 'b', refFixed: null } } as unknown as RunRecord
    const d = recordToDetail(partial)
    expect(d.status).toBe('failed')
    expect(cellState(d, 'MERGED').kind).toBe('run-failed')
    expect(q1Existing(d).tone).toBe('bad')
    expect(q3Fixed(d, []).tone).toBe('bad')
  })
})
