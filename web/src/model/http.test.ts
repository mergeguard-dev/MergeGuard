import { describe, expect, it } from 'vitest'
import { normalize } from '../api/http'
import type { RunDetail } from '../api/types'
import { cellState } from './run'
import { q1Existing } from './questions'

describe('실행 서버 응답 정규화', () => {
  it('판정 전 null 목록(실제 서버 응답 모양)을 빈 목록으로 바꾼다', () => {
    // 2026-12-18 실제 서버 GET /api/runs/{id} running 응답에서 가져온 모양
    const raw = {
      runId: 'R1', parentRunId: null, kind: 'run', status: 'running', projectId: 'notice-lab', domain: 'notice', caseId: 'c', source: 'example:x',
      inputSha256: 'h', refs: { a: 'a', b: 'b', fixed: null }, createdAt: null, startedAt: null, finishedAt: null, durationMs: null, outcome: null,
      violationCount: null, versions: { BASE: null }, ruleVersion: null, seed: null, logPath: null, runnerRunId: null, error: null,
      progress: { BASE: 'observed', A: 'running', B: 'pending', MERGED: 'pending' }, violations: null, reasons: null, comparedToParent: null, record: null,
    } as unknown as RunDetail
    const d = normalize(raw)
    expect(d.violations).toEqual([])
    expect(d.reasons).toEqual([])
    expect(cellState(d, 'A').label).toBe('실행 중')
    expect(q1Existing(d).tone).toBe('busy')
  })
})
