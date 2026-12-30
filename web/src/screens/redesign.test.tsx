import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import { ApiError } from '../api/client'
import { violationText } from '../model/booking'
import { nextStep, storyOf } from '../model/story'
import { mockAnalysis } from '../test/analysis'
import { asFailed, asRunning, fakeApi } from '../test/fakeApi'
import { detail, findRun, inputOf } from '../test/fixtures'

const overlap = findRun((r) => r.kind === 'run' && r.outcome === 'VIOLATION' && r.caseId === 'notice-overlap')
const fixed = findRun((r) => r.kind === 'fixed-recheck' && r.outcome === 'VIOLATION' && r.caseId === 'notice-overlap')
const booking = findRun((r) => r.kind === 'run' && r.outcome === 'VIOLATION' && r.caseId === 'booking-overlap')
const go = (h: string) => {
  window.location.hash = h
}

describe('판정 문장', () => {
  it('위반 인원과 횟수를 기록에서 센다', () => {
    const run = detail(overlap)
    expect(storyOf(run)).toMatchObject({ tone: 'bad', word: '지금 합치면 안 됩니다', headline: `합치면 학생 ${run.violations.length}명이 같은 알림을 2번 받습니다` })
    expect(nextStep(run, [])?.action?.path).toBe(`/new?from=${overlap}&recheck=1`)
  })
  it('수정본에서 해결되면 문제가 남은 것처럼 쓰지 않는다', () => {
    const s = storyOf(detail(fixed))
    expect(s.tone).toBe('ok')
    expect(s.headline).toBe('고친 브랜치에서는 중복 알림이 사라졌습니다')
    expect(s.detail).toContain('고치기 전 결과는')
  })
  it('대기·실패·판단 보류·Git 충돌은 어느 것도 통과로 보이지 않는다', () => {
    const inconclusive = detail(findRun((r) => r.outcome === 'INCONCLUSIVE'))
    const conflict = detail(findRun((r) => r.outcome === 'TEXT_CONFLICT'))
    for (const run of [asRunning(detail(overlap)), asRunning(detail(overlap), 'queued'), asFailed(detail(overlap)), inconclusive, conflict]) expect(storyOf(run).tone).not.toBe('ok')
  })
  it('예약 위반 줄을 화면 용어로 바꾸고 모르는 형식은 그대로 둔다', () => {
    expect(violationText('BOOKING_RESPONSE BOOK: 기대 REJECTED, 실제 ACCEPTED')).toMatch(/, 신규 예약: 기대 거절, 실제 수락$/)
    expect(violationText('알 수 없는 줄')).toBe('알 수 없는 줄')
  })
})

describe('병합 그림과 대상', () => {
  beforeEach(() => go(''))
  it('학생마다 받은 횟수만큼 표시가 있고 위반 학생만 강조된다', async () => {
    go(`#/runs/${overlap}`)
    const { container } = render(<App api={fakeApi()} />)
    await screen.findByText('학과 구독만')
    const input = inputOf(overlap) as { students: string[] }
    expect(container.querySelectorAll('.rcp')).toHaveLength(input.students.length)
    const bad = [...container.querySelectorAll('.rcp.is-bad')]
    expect(bad).toHaveLength(detail(overlap).violations.length)
    for (const el of bad) expect(el.querySelectorAll('.pip')).toHaveLength(2)
    expect(container.querySelectorAll('.rail-node.is-broken')).toHaveLength(1)
    expect(container.querySelector('.node-MERGED')).toHaveClass('is-broken')
  })
  it('예약은 겹친 구간을 시간축에 표시한다', async () => {
    go(`#/runs/${booking}`)
    const { container } = render(<App api={fakeApi()} />)
    await screen.findByText('어떤 규칙이 깨졌나요?')
    expect((await screen.findAllByText(/겹침$/)).length).toBeGreaterThan(0)
    expect(container.querySelector('.tl-overlap')).not.toBeNull()
  })
})

describe('Claude가 한 일', () => {
  beforeEach(() => go(''))
  const a = mockAnalysis(overlap, inputOf(overlap))

  it('검토할 수정안이 있으면 다음 할 일이 그 수정안을 가리킨다', () => {
    expect(nextStep(detail(overlap), [], a)).toMatchObject({ title: 'Claude가 낸 수정안을 검토하세요', toAi: true })
    const off = { ...a, proposals: a.proposals.map((p) => ({ ...p, decision: { ...p.decision, status: 'rejected' as const } })) }
    expect(nextStep(detail(overlap), [], off)?.toAi).toBeUndefined()
  })
  it('AI 작업을 지원하지 않는 서버에서는 영역을 만들지 않는다', async () => {
    go(`#/runs/${overlap}`)
    render(<App api={fakeApi()} />)
    await screen.findByText('학과 구독만')
    expect(screen.queryByText('Claude가 한 일')).not.toBeInTheDocument()
  })
  it('결과 화면에 설명과 수정안을 보이고, 채택 전에는 재검증할 수 없다', async () => {
    const decided: string[] = []
    const decideProposal = async (_: string, pid: string, d: 'adopted' | 'rejected') => {
      decided.push(`${pid}:${d}`)
      return { ...a, proposals: a.proposals.map((p) => (p.id === pid ? { ...p, decision: { ...p.decision, status: d } } : p)) }
    }
    go(`#/runs/${overlap}`)
    render(<App api={fakeApi({}, [], { listAnalyses: async () => [a], getRunAi: async () => a, decideProposal })} />)
    expect(await screen.findByText('Claude가 한 일')).toBeInTheDocument()
    expect(screen.getByText(/원인이 맞다는 증명은 아니므로/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '고친 코드로 재검증' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '수정안 채택' }))
    expect(await screen.findByRole('button', { name: '고친 코드로 재검증' })).toBeInTheDocument()
    expect(decided).toEqual(['P4:adopted'])
  })
  it('저장에 실패하면 채택한 것처럼 바꾸지 않고 이유를 보인다', async () => {
    go('#/analyses/AN-MOCK')
    render(<App api={fakeApi({}, [], { getAnalysis: async () => a, decideProposal: async () => Promise.reject(new ApiError(409, 'PATCH_FAILED', '적용할 수 없습니다')) })} />)
    await userEvent.click(await screen.findByRole('button', { name: '수정안 채택' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('적용할 수 없습니다')
    expect(screen.getByRole('button', { name: '수정안 채택' })).toBeInTheDocument()
  })
  it('서버 검사에서 걸린 제안은 실행 버튼이 없다', async () => {
    go('#/analyses/AN-MOCK')
    render(<App api={fakeApi({}, [], { getAnalysis: async () => a })} />)
    const card = (await screen.findByText('[모의] 구독자가 없는 공지')).closest('article')!
    expect(within(card).getByText(/서버 검사에서 걸림/)).toBeInTheDocument()
    expect(within(card).queryByRole('button', { name: '이 상황으로 점검' })).not.toBeInTheDocument()
  })
  it('요청만 한 분석은 이어서 실행할 명령을 보인다', async () => {
    go('#/analyses/AN-MOCK')
    render(<App api={fakeApi({}, [], { getAnalysis: async () => ({ ...a, status: 'requested', ai: null, git: null, proposals: [] }) })} />)
    expect(await screen.findByText('/mergeguard:check AN-MOCK')).toBeInTheDocument()
  })
})

describe('이력과 프로젝트', () => {
  beforeEach(() => go(''))
  it('이력을 결과로 거른다', async () => {
    const { container } = render(<App api={fakeApi()} />)
    await screen.findByText('점검 이력')
    const before = container.querySelectorAll('.hist-row').length
    await userEvent.click(await screen.findByRole('button', { name: /^문제 없음/ }))
    const after = container.querySelectorAll('.hist-row').length
    expect(after).toBeGreaterThan(0)
    expect(after).toBeLessThan(before)
  })
  it('규칙 초안은 사람이 승인해야 바뀐다', async () => {
    const pending = { status: 'pending' as const, by: null, via: null, note: null, at: null }
    const rule = { id: 'R1', requirement: '재고는 음수가 되지 않는다', readable: 'stock >= 0', draftedBy: null, createdAt: null, decision: pending }
    const set = { projectId: 'notice-lab', editable: true, ruleVersion: null, rules: [rule] }
    go('#/projects/notice-lab')
    render(<App api={fakeApi({}, [], { getRules: async () => set, decideRule: async (_p, _r, d) => ({ ...set, rules: [{ ...rule, decision: { ...pending, status: d } }] }) })} />)
    expect(await screen.findByText('검토 대기')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '규칙 승인' }))
    expect(await screen.findByText('채택함')).toBeInTheDocument()
  })
  it('저장소 폴더가 없는 프로젝트는 점검 단추 대신 쓰는 방법을 알려 준다', async () => {
    const projects = [
      { id: 'notice-lab', domain: 'notice', title: '공지', branches: ['main'], available: true },
      { id: 'booking-lab', domain: 'booking', title: '예약', branches: [], available: false },
      { id: 'my-shop', domain: 'custom', title: '내 쇼핑몰', branches: [], available: false },
    ]
    go('#/')
    render(<App api={fakeApi({}, [], { listProjects: async () => projects })} />)
    await screen.findAllByText('지금은 점검할 수 없음')
    const cards = screen.getAllByRole('listitem').filter((li) => li.className === 'project-card')
    expect(within(cards[0]).getByRole('link', { name: '점검 시작' })).toBeInTheDocument()
    expect(within(cards[1]).queryByRole('link', { name: '점검 시작' })).toBeNull()
    expect(within(cards[1]).getByText('지금은 점검할 수 없음')).toBeInTheDocument()
    expect(within(cards[1]).getByText('lab/build-booking-lab.sh ../MergeGuard-lab/booking-lab')).toBeInTheDocument()
    expect(within(cards[2]).getByText('mergeguard register my-shop')).toBeInTheDocument()
  })
  it('준비가 덜 된 프로젝트는 점검 시작 대신 남은 준비로 보낸다', async () => {
    const projects = [
      { id: 'ready-shop', domain: 'custom', title: '준비된 곳', branches: ['main'], available: true, ready: true },
      { id: 'new-shop', domain: 'custom', title: '막 불러온 곳', branches: ['main'], available: true, ready: false },
      { id: 'old-server', domain: 'custom', title: '예전 서버', branches: ['main'], available: true },
    ]
    go('#/')
    render(<App api={fakeApi({}, [], { listProjects: async () => projects })} />)
    await screen.findByRole('link', { name: '점검 준비 마치기' })
    const cards = screen.getAllByRole('listitem').filter((li) => li.className === 'project-card')
    expect(within(cards[0]).getByRole('link', { name: '점검 시작' })).toHaveAttribute('href', '#/new?project=ready-shop')
    expect(within(cards[1]).getByRole('link', { name: '점검 준비 마치기' })).toHaveAttribute('href', '#/projects/new-shop')
    expect(within(cards[1]).queryByRole('link', { name: '점검 시작' })).toBeNull()
    expect(within(cards[2]).getByRole('link', { name: '점검 시작' })).toBeInTheDocument()
  })
  it('등록되지 않은 프로젝트의 이력은 그렇다고 적는다', async () => {
    go('#/')
    render(<App api={fakeApi()} />)
    expect(await screen.findByText(/booking-lab의 기록은 이 서버에 등록되지 않은 프로젝트의 것입니다/)).toBeInTheDocument()
    expect(screen.getAllByText('booking-lab (등록 안 됨)').length).toBeGreaterThan(0)
  })
  it('실행 중인 병합 그림의 마디는 잘리지 않는 짧은 말을 쓴다', async () => {
    const running = { ...asRunning(detail(overlap)), progress: { BASE: 'observed' as const, A: 'running' as const, B: 'pending' as const, MERGED: 'pending' as const } }
    go(`#/runs/${overlap}`)
    render(<App api={fakeApi({ [overlap]: running })} />)
    const rail = (await screen.findAllByTitle('관측 완료 · 판정 대기'))[0]
    expect(rail).toHaveTextContent(/^관측 완료$/)
  })
  it('직접 써 넣은 규칙 초안은 AI가 쓴 것으로 표시하지 않는다', async () => {
    const pending = { status: 'pending' as const, by: null, via: null, note: null, at: null }
    const base = { requirement: '재고는 음수가 되지 않는다', readable: 'stock >= 0', createdAt: null, decision: pending }
    const rules = [
      { ...base, id: 'R1', draftedBy: { tool: 'terminal', model: null } },
      { ...base, id: 'R2', requirement: '결제 금액은 0 이상이다', draftedBy: { tool: 'claude-code', model: 'm-1' } },
    ]
    go('#/projects/notice-lab')
    render(<App api={fakeApi({}, [], { getRules: async () => ({ projectId: 'notice-lab', editable: true, ruleVersion: null, rules }) })} />)
    expect(await screen.findByText('초안: 직접 작성(터미널에서 넣음)')).toBeInTheDocument()
    expect(screen.getByText('초안: Claude Code (m-1)')).toBeInTheDocument()
    expect(screen.queryByText(/Claude가 초안을 쓰고 사람이/)).toBeNull()
  })
  it('규칙을 승인하면 등록 상태 줄도 바로 바뀐다', async () => {
    const pending = { status: 'pending' as const, by: null, via: null, note: null, at: null }
    const rule = { id: 'R1', requirement: '재고는 음수가 되지 않는다', readable: 'stock >= 0', draftedBy: null, createdAt: null, decision: pending }
    const set = { projectId: 'notice-lab', editable: true, ruleVersion: null, rules: [rule] }
    let approved = false
    const getProject = async () => ({ id: 'notice-lab', domain: 'custom', title: 't', branches: [], available: true, checks: [{ name: 'rules', ok: approved, message: approved ? '승인된 규칙 1개' : '승인된 규칙이 없습니다' }] }) as never
    const decideRule = async (_p: string, _r: string, d: 'adopted' | 'rejected') => ((approved = true), { ...set, rules: [{ ...rule, decision: { ...pending, status: d } }] })
    go('#/projects/notice-lab')
    render(<App api={fakeApi({}, [], { getRules: async () => set, getProject, decideRule })} />)
    expect(await screen.findByText('승인된 규칙이 없습니다')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: '규칙 승인' }))
    expect(await screen.findByText('승인된 규칙 1개')).toBeInTheDocument()
    expect(screen.queryByText('승인된 규칙이 없습니다')).not.toBeInTheDocument()
  })
})
