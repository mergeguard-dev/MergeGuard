import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it } from 'vitest'
import App from '../App'
import { recordToDetail } from '../api/fixtures'
import type { Analysis, Observation, RuleSet, RunRecord } from '../api/types'
import { q1Existing, q2What, q3Fixed } from '../model/questions'
import { storyOf } from '../model/story'
import { quickValidate } from '../model/validate'
import { fakeApi } from '../test/fakeApi'

// 직접 등록한 shop-lab을 실제로 실행한 기록 (server/evidence)
const evidence = (p: string) => JSON.parse(readFileSync(resolve(process.cwd(), '../server/evidence', p), 'utf8'))
const run = (id: string) => ({ ...recordToDetail(evidence(`ax-shop-runs/${id}.json`) as RunRecord), projectId: 'shop-lab' })
const over = run('R20261218-075337-746b')
const within2 = run('R20261218-075544-ceea')
const fixed = run('R20261218-075544-0d3c')
const analysis = evidence('2026-12-18-ax-shop-analysis.json') as Analysis
// 관측 표는 증거 폴더에 없어 판정 기록의 실제 값(-1000)에 맞춰 적었다
const obs = { features: ['COUPON', 'POINT'], tables: { orders: [{ id: 'O1', price: 10000, payable: -1000 }] } } as unknown as Observation
const api = () =>
  fakeApi({ [over.runId]: over, [within2.runId]: within2, [fixed.runId]: fixed }, [], {
    getInputText: async () => JSON.stringify(analysis.proposals[0].input),
    getObservation: async () => obs,
  })

it('custom 위반·통과·해결을 공지용 말 없이 설명한다', () => {
  expect(storyOf(over)).toMatchObject({ tone: 'bad', headline: expect.stringContaining('O1의 payable 값이 규칙을 벗어납니다 (실제 -1000, 기대 payable >= 0)') })
  expect(storyOf(within2).tone).toBe('ok')
  expect(storyOf(fixed).tone).toBe('ok')
  for (const r of [over, within2, fixed]) {
    const s = storyOf(r)
    const text = [s.headline, s.detail, ...[q1Existing(r), q2What(r), q3Fixed(r, [])].flatMap((a) => [a.headline, a.detail])].join(' ')
    expect(text).not.toMatch(/학생|수신|알림|받았|명\b/)
  }
})

it('결과 화면은 깨진 값과 버전별 응답을 보여 주고 없는 기능을 실패로 쓰지 않는다', async () => {
  window.location.hash = `#/runs/${over.runId}`
  const { container } = render(<App api={api()} />)
  await screen.findByText('마지막에 저장된 값')
  const impact = within(container.querySelector('.custom-impact') as HTMLElement)
  expect(await impact.findByText('-1000')).toBeInTheDocument()
  expect(impact.getByText('포인트 사용')).toBeInTheDocument()
  expect(impact.getAllByText('HTTP 200')).toHaveLength(2)
})

it('자세한 기록은 버전별 응답을 표로 보여 준다', async () => {
  window.location.hash = `#/runs/${over.runId}/detail?v=MERGED`
  render(<App api={api()} />)
  expect(await screen.findByText('버전별 요청과 응답')).toBeInTheDocument()
  expect(screen.getAllByText('이 버전에 없는 기능')).toHaveLength(4)
})

it('custom 입력을 받아들이고 values가 없으면 막는다', () => {
  expect(quickValidate(analysis.proposals[0].input, 'custom')).toEqual([])
  expect(quickValidate({ caseId: 'x', domain: 'custom' }, 'custom')).toHaveLength(1)
})

it('승인한 규칙이 없으면 점검을 막고 규칙 초안으로 안내한다', async () => {
  window.location.hash = '#/new?project=shop-lab'
  const pending = { projectId: 'shop-lab', editable: true, ruleVersion: null, rules: [{ id: 'R', requirement: '규칙', readable: '', decision: { status: 'pending' } }] }
  const shop = { id: 'shop-lab', domain: 'custom', title: '쇼핑몰', branches: ['feature/coupon', 'feature/point'], available: true }
  render(<App api={fakeApi({}, [], { listProjects: async () => [shop], getRules: async () => pending as never })} />)
  expect(await screen.findByRole('link', { name: '규칙 초안 검토하기' })).toHaveAttribute('href', '#/projects/shop-lab')
  expect(screen.getByRole('button', { name: '점검 시작' })).toBeDisabled()
})

it('승인한 규칙이 없으면 분석 화면에서 실행 버튼 대신 할 일을 알려 준다', async () => {
  const pendingInputs = { ...analysis, proposals: analysis.proposals.map((p) => ({ ...p, runIds: [], decision: { ...p.decision, status: 'pending' as const } })) }
  const rule = { decision: { status: 'pending' } } as unknown as RuleSet['rules'][number]
  window.location.hash = `#/analyses/${analysis.id}`
  render(<App api={fakeApi({}, [], { getAnalysis: async () => pendingInputs, getRules: async () => ({ projectId: 'shop-lab', editable: true, ruleVersion: null, rules: [rule] }) })} />)
  expect(await screen.findByText('아직 점검할 수 없습니다.')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: '규칙 초안 검토하기' })).toHaveAttribute('href', '#/projects/shop-lab')
  expect(screen.queryByRole('button', { name: '이 상황으로 점검' })).not.toBeInTheDocument()
})

it('제안으로 돌린 점검의 결과를 제안 옆에 적는다', async () => {
  const p0 = analysis.proposals.find((p) => p.type === 'input')!
  const ran = { ...analysis, proposals: analysis.proposals.map((p) => (p.id === p0.id ? { ...p, runIds: [over.runId] } : { ...p, runIds: [] })) }
  window.location.hash = `#/analyses/${analysis.id}`
  render(<App api={fakeApi({ [over.runId]: over }, [], { getAnalysis: async () => ran })} />)
  const row = (await screen.findByText(p0.title)).closest('article') as HTMLElement
  expect(await within(row).findByText(/^규칙 위반/)).toBeInTheDocument()
  expect(within(row).getByRole('link', { name: '점검 결과 보기' })).toHaveAttribute('href', `#/runs/${over.runId}`)
})

it('AI 없이 만든 시험 상황은 Claude가 한 일처럼 적지 않는다', async () => {
  const builtin = {
    ...analysis,
    engine: { tool: 'mergeguard', model: 'targeted-v1' },
    ai: { summary: 'AI 없이 만든 시험 입력입니다.', changes: [], interactions: [] },
    proposals: analysis.proposals.filter((p) => p.type === 'input').map((p) => ({ ...p, runIds: [] })),
  }
  window.location.hash = `#/analyses/${analysis.id}`
  render(<App api={fakeApi({}, [], { getAnalysis: async () => builtin as never })} />)
  expect(await screen.findByRole('heading', { name: '자동으로 만든 시험 상황' })).toBeInTheDocument()
  expect(screen.getByText(/MergeGuard 내장 생성기 \(targeted-v1\), AI 아님/)).toBeInTheDocument()
  expect(screen.queryByText(/Claude가 제안한/)).not.toBeInTheDocument()
})

it('연결한 AI가 만든 시험 상황은 어느 서비스가 만들었는지 적는다', async () => {
  const connected = {
    ...analysis,
    engine: { tool: 'openrouter', model: 'openrouter/auto' },
    ai: { summary: '쿠폰과 포인트를 한 주문에 함께 쓰는 상황을 만들었습니다.', changes: [], interactions: [] },
    proposals: analysis.proposals.filter((p) => p.type === 'input').map((p) => ({ ...p, runIds: [] })),
  }
  window.location.hash = `#/analyses/${analysis.id}`
  render(<App api={fakeApi({}, [], { getAnalysis: async () => connected as never })} />)
  expect(await screen.findByRole('heading', { name: 'AI가 제안한 시험 상황' })).toBeInTheDocument()
  expect(screen.getByText(/연결한 AI가 시험할 상황 \d+개를 제안했습니다/)).toBeInTheDocument()
  expect(screen.getByText(/분석한 도구: OpenRouter \(openrouter\/auto\)/)).toBeInTheDocument()
  expect(screen.queryByText(/Claude가 제안한/)).not.toBeInTheDocument()
})

it('시험 상황을 한 번에 모두 점검하고 결과를 한 표로 모아 보여 준다', async () => {
  const inputs = analysis.proposals.filter((p) => p.type === 'input' && p.check.status === 'valid')
  expect(inputs.length).toBeGreaterThanOrEqual(2)
  let current = { ...analysis, proposals: inputs.map((p) => ({ ...p, runIds: [] as string[], supersededBy: null, decision: { ...p.decision, status: 'pending' as const } })) }
  const results = [over, within2]
  const started: string[] = []
  window.location.hash = `#/analyses/${analysis.id}`
  render(
    <App
      api={fakeApi({ [over.runId]: over, [within2.runId]: within2 }, [], {
        getAnalysis: async () => current as never,
        runProposal: async (_id, pid) => {
          const r = results[started.length % results.length]
          started.push(pid)
          current = { ...current, proposals: current.proposals.map((p) => (p.id === pid ? { ...p, runIds: [r.runId] } : p)) }
          return r
        },
      })}
    />,
  )
  const user = userEvent.setup()
  await user.click(await screen.findByRole('button', { name: `아직 점검하지 않은 상황 ${inputs.length}개 모두 점검` }))
  // 하나씩 누르지 않아도 전부 접수되고, 결과 화면으로 떠나지 않는다
  await waitFor(() => expect(started).toEqual(inputs.map((p) => p.id)))
  expect(window.location.hash).toBe(`#/analyses/${analysis.id}`)
  const summary = await screen.findByText(new RegExp(`점검한 상황 ${inputs.length}개:`))
  await waitFor(() => expect(summary.parentElement?.textContent).toMatch(/위반 [1-9]/))
  const table = summary.parentElement!.parentElement!.querySelector('table') as HTMLElement
  expect(within(table).getAllByRole('link', { name: '결과 보기' })).toHaveLength(inputs.length)
  expect(screen.queryByRole('button', { name: /모두 점검/ })).not.toBeInTheDocument()
})

it('규칙이 없어 점검할 수 없으면 모두 점검 단추도 없다', async () => {
  const pendingInputs = { ...analysis, proposals: analysis.proposals.map((p) => ({ ...p, runIds: [], decision: { ...p.decision, status: 'pending' as const } })) }
  const rule = { decision: { status: 'pending' } } as unknown as RuleSet['rules'][number]
  window.location.hash = `#/analyses/${analysis.id}`
  render(<App api={fakeApi({}, [], { getAnalysis: async () => pendingInputs, getRules: async () => ({ projectId: 'shop-lab', editable: true, ruleVersion: null, rules: [rule] }) })} />)
  expect(await screen.findByText('아직 점검할 수 없습니다.')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: /모두 점검/ })).not.toBeInTheDocument()
})
