import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it } from 'vitest'
import App from '../App'
import type { BatchDetail, BatchRun, SavedInput } from '../api/types'
import { batchRunWord, batchVerdict } from '../model/batch'
import { fakeApi } from '../test/fakeApi'
import { detail, index, inputOf } from '../test/fixtures'

const base = detail(index()[0].runId)
const notice = (caseId: string) => ({ ...(inputOf(index()[0].runId) as object), caseId })

function row(over: Partial<BatchRun>): BatchRun {
  return { ...base, runId: 'R1', status: 'done', outcome: 'PASS', violationCount: 0, caseId: 'case', source: 'file:case.json', durationMs: 1000, reasons: [], ...over }
}

function batch(runs: BatchRun[], over: Partial<BatchDetail> = {}): BatchDetail {
  const counts: Record<string, number> = { PASS: 0, VIOLATION: 0, TEXT_CONFLICT: 0, INCONCLUSIVE: 0, INVALID_INPUT: 0, failed: 0, cancelled: 0, unfinished: 0 }
  for (const r of runs) {
    const k = r.status === 'queued' || r.status === 'running' ? 'unfinished' : r.status === 'failed' ? (r.cancelled ? 'cancelled' : 'failed') : (r.outcome ?? 'INCONCLUSIVE')
    counts[k]++
  }
  const total = runs.length
  const outcome = counts.unfinished ? null : counts.VIOLATION ? 'VIOLATION' : counts.TEXT_CONFLICT ? 'TEXT_CONFLICT' : counts.PASS === total ? 'PASS' : 'INCONCLUSIVE'
  return {
    batchId: 'B20261230-000000-abcd',
    projectId: 'notice-lab',
    domain: 'notice',
    refs: { a: 'feature/department', b: 'feature/keyword', fixed: null },
    commits: { A: 'a'.repeat(40), B: 'b'.repeat(40) },
    createdAt: '2026-12-30T00:00:00Z',
    startedAt: '2026-12-30T00:00:01Z',
    finishedAt: counts.unfinished ? null : '2026-12-30T00:01:00Z',
    durationMs: counts.unfinished ? null : 59000,
    status: counts.unfinished ? 'running' : 'done',
    total,
    finished: total - counts.unfinished,
    outcome,
    counts,
    violationCount: runs.reduce((n, r) => n + (r.violationCount ?? 0), 0),
    buildsReused: 8,
    runs,
    ...over,
  } as BatchDetail
}

it('전체 결과는 하나라도 위반이면 위반이고 판정하지 못한 입력이 있으면 문제 없음이라고 하지 않는다', () => {
  const pass = row({ runId: 'R1' })
  const bad = row({ runId: 'R2', outcome: 'VIOLATION', violationCount: 2 })
  const held = row({ runId: 'R3', outcome: 'INCONCLUSIVE', reasons: ['MERGED:BUILD_FAILED'] })
  expect(batchVerdict(batch([pass, bad, held])).word).toBe('규칙 위반')
  expect(batchVerdict(batch([pass, bad, held])).detail).toContain('입력 3개 가운데 1개에서')
  const undecided = batchVerdict(batch([pass, held]))
  expect(undecided.word).toBe('판정 보류')
  expect(undecided.detail).toContain('"문제 없음"이 아닙니다')
  expect(batchVerdict(batch([pass, row({ runId: 'R4' })])).detail).toContain('넣지 않은 입력까지 보장하지는 않습니다')
  expect(batchVerdict(batch([pass, row({ runId: 'R5', status: 'running', outcome: null })])).word).toBe('점검 중')
  expect(batchRunWord(held)).toMatchObject({ word: '판정 보류', why: 'MERGED: 빌드 실패' })
  expect(batchRunWord(row({ status: 'failed', cancelled: true, outcome: null })).word).toBe('취소됨')
})

it('묶음 점검 화면은 전체 결과와 입력별 결과를 함께 보여 주고 입력마다 그 점검으로 간다', async () => {
  window.location.hash = '#/batches/B20261230-000000-abcd'
  const b = batch([row({ runId: 'R1', caseId: 'no-overlap' }), row({ runId: 'R2', caseId: 'overlap', outcome: 'VIOLATION', violationCount: 3 }), row({ runId: 'R3', caseId: 'broken', outcome: 'INCONCLUSIVE', reasons: ['B:BUILD_FAILED'] })])
  render(<App api={fakeApi({}, [], { getBatch: async () => b })} />)
  expect(await screen.findByRole('heading', { name: '입력 3개로 한 번에 점검' })).toBeInTheDocument()
  const overall = screen.getByRole('region', { name: '전체 결과' })
  expect(overall.querySelector('.badge')).toHaveTextContent('규칙 위반')
  expect(within(overall).getByText(/입력 3개 가운데 1개에서 규칙 위반이 나왔습니다\(모두 3건\)/)).toBeInTheDocument()
  expect(within(overall).getByText(/같은 커밋의 빌드는 한 번만 하고 다시 썼습니다\(8번\)/)).toBeInTheDocument()
  const rows = screen.getAllByRole('row')
  expect(rows).toHaveLength(4)
  expect(rows[1]).toHaveTextContent('no-overlap')
  expect(rows[1]).toHaveTextContent('문제 없음')
  expect(rows[2]).toHaveTextContent('규칙 위반 3건')
  expect(rows[3]).toHaveTextContent('판정 보류')
  expect(rows[3]).toHaveTextContent('B: 빌드 실패')
  expect(screen.getByRole('link', { name: '2번째 입력 overlap 결과 보기' })).toHaveAttribute('href', '#/runs/R2')
})

it('끝나지 않은 묶음 점검은 전체 결과를 말하지 않고 남은 점검을 취소할 수 있다', async () => {
  window.location.hash = '#/batches/B20261230-000000-abcd'
  const calls: string[] = []
  const b = batch([row({ runId: 'R1' }), row({ runId: 'R2', status: 'queued', outcome: null })])
  render(<App api={fakeApi({}, [], { getBatch: async () => b, cancelBatch: async (id) => (calls.push(id), b) })} />)
  const overall = await screen.findByRole('region', { name: '전체 결과' })
  expect(overall.querySelector('.badge')).toHaveTextContent('점검 중')
  expect(overall.querySelector('.badge')).not.toHaveTextContent('문제 없음')
  expect(screen.getByText('차례를 기다리는 중')).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: '남은 점검 취소' }))
  expect(calls).toEqual(['B20261230-000000-abcd'])
})

it('입력을 여러 개 담으면 한 번에 점검하고, 담지 않으면 지금처럼 입력 하나로 점검한다', async () => {
  window.location.hash = '#/new?project=notice-lab&a=feature/department&b=feature/keyword'
  const calls: string[] = []
  const examples = [
    { name: 'notice-overlap', load: async () => notice('notice-overlap') },
    { name: 'notice-disjoint', load: async () => notice('notice-disjoint') },
  ]
  const api = fakeApi({}, calls, {
    listExamples: async () => examples,
    createBatch: async (req) => {
      calls.push(`batch:${req.inputs?.map((i) => (i.input as { caseId: string }).caseId + '@' + i.source).join(',')}`)
      return batch([row({})])
    },
    getBatch: async () => batch([row({})]),
  })
  render(<App api={api} />)
  const start = await screen.findByRole('button', { name: '점검 시작' })
  await waitFor(() => expect(start).toBeEnabled())
  await userEvent.click(screen.getByText('입력 여러 개로 한 번에 점검'))
  await userEvent.click(screen.getByRole('button', { name: '예시 2개 모두 담기' }))
  const list = await screen.findByRole('list', { name: '담은 입력' })
  expect(within(list).getAllByRole('listitem')).toHaveLength(2)
  // 같은 내용을 다시 담으면 담지 않고 이유를 알린다
  await userEvent.click(screen.getByRole('button', { name: '지금 고른 입력 담기' }))
  expect(await screen.findByText(/이미 담은 입력과 내용이 같습니다/)).toBeInTheDocument()
  expect(within(list).getAllByRole('listitem')).toHaveLength(2)
  await userEvent.click(screen.getByRole('button', { name: '입력 2개로 점검 시작' }))
  await waitFor(() => expect(calls).toEqual(['batch:notice-overlap@example:notice-overlap,notice-disjoint@example:notice-disjoint']))
  await waitFor(() => expect(window.location.hash).toBe('#/batches/B20261230-000000-abcd'))
})

it('저장한 상황을 모두 담아 점검하고, 지금 고른 입력을 저장할 수 있다', async () => {
  window.location.hash = '#/new?project=notice-lab&a=feature/department&b=feature/keyword'
  const calls: string[] = []
  const saved: SavedInput[] = [
    { name: 'kept-1', caseId: 'kept-1', sha256: 'x', savedAt: '2026-12-30T00:00:00Z', input: notice('kept-1') },
    { name: 'kept-2', caseId: 'kept-2', sha256: 'y', savedAt: '2026-12-30T00:00:00Z', input: notice('kept-2') },
  ]
  const api = fakeApi({}, calls, {
    listExamples: async () => [{ name: 'notice-overlap', load: async () => notice('notice-overlap') }],
    listSavedInputs: async () => saved,
    saveInput: async (_id, what) => (calls.push(`save:${(('input' in what ? what.input : null) as { caseId: string }).caseId}`), saved[0]),
    removeSavedInput: async (_id, name) => void calls.push(`remove:${name}`),
    createBatch: async (req) => (calls.push(`batch:${req.inputs?.map((i) => i.source).join(',')}`), batch([row({})])),
    getBatch: async () => batch([row({})]),
  })
  render(<App api={api} />)
  await waitFor(async () => expect(await screen.findByRole('button', { name: '점검 시작' })).toBeEnabled())
  await userEvent.click(screen.getByText('입력 여러 개로 한 번에 점검'))
  expect(within(screen.getByRole('list', { name: '저장한 상황' })).getAllByRole('listitem')).toHaveLength(2)
  await userEvent.click(screen.getByRole('button', { name: '지금 고른 입력 저장' }))
  await userEvent.click(screen.getByRole('button', { name: '저장한 상황 kept-2 지우기' }))
  await userEvent.click(screen.getByRole('button', { name: '저장한 상황 2개 모두 담기' }))
  await userEvent.click(await screen.findByRole('button', { name: '입력 2개로 점검 시작' }))
  await waitFor(() => expect(calls).toEqual(['save:notice-overlap', 'remove:kept-2', 'batch:saved:kept-1,saved:kept-2']))
})

it('묶음에 든 점검의 결과 화면은 전체 결과로 가는 길을 보여 주고 입력을 저장할 수 있다', async () => {
  const id = index()[0].runId
  window.location.hash = `#/runs/${id}`
  const calls: string[] = []
  const api = fakeApi({ [id]: { ...detail(id), batch: { batchId: 'B20261230-000000-abcd', index: 2, total: 5 } } }, calls, {
    saveInput: async (_p, what) => (calls.push(JSON.stringify(what)), { name: 'kept', caseId: 'kept', sha256: 'x', savedAt: '', input: {} }),
  })
  render(<App api={api} />)
  expect(await screen.findByText(/입력 5개를 한 번에 돌린 점검의 2번째 입력입니다/)).toBeInTheDocument()
  expect(screen.getByRole('link', { name: '전체 결과 보기' })).toHaveAttribute('href', '#/batches/B20261230-000000-abcd')
  await userEvent.click(screen.getByRole('button', { name: '이 입력을 늘 돌릴 상황으로 저장' }))
  expect(await screen.findByText(/늘 돌릴 상황으로 저장했습니다\(kept\)/)).toBeInTheDocument()
  expect(calls).toEqual([JSON.stringify({ runId: id })])
})
