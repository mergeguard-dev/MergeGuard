import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import { storyOf } from '../model/story'
import { fakeApi } from '../test/fakeApi'
import { detail, findRun, index, inputOf } from '../test/fixtures'

const go = (h: string) => {
  window.location.hash = h
}
const all = () => index().map((r) => detail(r.runId))
const when = (r: { startedAt?: string | null; createdAt?: string | null }) => r.startedAt ?? r.createdAt ?? ''

describe('첫 화면', () => {
  beforeEach(() => go(''))

  it('가장 최근 점검을 그 기록의 병합 그림과 판정 문장으로 보여 준다', async () => {
    const latest = all().sort((x, y) => when(y).localeCompare(when(x)))[0]
    const { container } = render(<App api={fakeApi()} />)
    await screen.findByText(storyOf(latest).headline)
    const card = container.querySelector('a.latest')
    expect(card).toHaveAttribute('href', `#/runs/${latest.runId}`)
    expect(card).toHaveTextContent(storyOf(latest).headline)
    const expected = latest.refs.fixed || latest.versions.FIXED ? 5 : 4
    expect(container.querySelectorAll('.latest .rail-node')).toHaveLength(expected)
    // 카드 전체가 링크라서 그림 안에는 링크를 두지 않는다
    expect(container.querySelectorAll('.latest a')).toHaveLength(0)
  })

  it('점검한 적이 없으면 꾸민 결과 대신 빈 상태를 보여 준다', async () => {
    const { container } = render(<App api={fakeApi({}, [], { listRuns: async () => [] })} />)
    expect((await screen.findAllByText('아직 점검한 적이 없습니다')).length).toBeGreaterThan(0)
    expect(container.querySelector('.latest-empty')).not.toBeNull()
    expect(container.querySelectorAll('.rail-node')).toHaveLength(0)
  })

  it('프로젝트 카드의 최근 흐름은 그 프로젝트의 점검 수만큼만 그린다', async () => {
    const { container } = render(<App api={fakeApi()} />)
    await waitFor(() => expect(container.querySelector('a.latest')).not.toBeNull())
    const mine = all().filter((r) => r.projectId === 'notice-lab').length
    expect(container.querySelectorAll('.project-card .pc-trail a')).toHaveLength(mine > 1 ? Math.min(mine, 8) : 0)
  })

  it('테마 단추로 밝은 화면과 어두운 화면을 바꾼다', async () => {
    render(<App api={fakeApi()} />)
    const dark = screen.getByRole('button', { name: '어두운 화면' })
    await userEvent.click(dark)
    expect(dark).toHaveAttribute('aria-pressed', 'true')
    expect(document.documentElement.dataset.theme).toBe('dark')
    await userEvent.click(screen.getByRole('button', { name: '시스템 설정 따르기' }))
    expect(document.documentElement.dataset.theme).toBeUndefined()
  })
})

describe('두 입력 비교', () => {
  beforeEach(() => go(''))
  const overlap = findRun((r) => r.kind === 'run' && r.outcome === 'VIOLATION' && r.caseId === 'booking-overlap')
  const boundary = findRun((r) => r.caseId === 'booking-boundary')

  it('같은 브랜치일 때만 입력 차이라고 말한다', async () => {
    go(`#/pair?l=${overlap}&r=${boundary}`)
    render(<App api={fakeApi()} />)
    expect(await screen.findByText(/합친 브랜치가 같고 입력만 다릅니다/)).toBeInTheDocument()
  })

  it('브랜치가 다르면 입력 때문이라고 단정하지 않는다', async () => {
    const base = detail(overlap)
    const other = { ...base, runId: 'OTHER', refs: { ...base.refs, b: 'feature/other' } }
    go(`#/pair?l=OTHER&r=${boundary}`)
    render(<App api={fakeApi({ OTHER: other })} />)
    expect(await screen.findByRole('heading', { name: '서로 다른 브랜치를 합친 두 점검입니다' })).toBeInTheDocument()
    expect(screen.queryByText(/입력만 다릅니다/)).toBeNull()
  })
})

describe('병합 전 점검 폼', () => {
  beforeEach(() => go(''))
  const overlapRun = findRun((r) => r.kind === 'run' && r.outcome === 'VIOLATION' && r.caseId === 'notice-overlap')
  const examples = { listExamples: async () => [{ name: 'notice-overlap', load: async () => inputOf(overlapRun) }] }
  const project = { id: 'notice-lab', domain: 'notice', title: '공지 알림 실험 저장소', branches: ['feature/department', 'feature/keyword', 'fix/dedupe-recipients', 'main'], available: true }

  it('예시가 여럿이면 겹치는 예시를 기본으로 고른다', async () => {
    const calls: string[] = []
    const two = { listExamples: async () => [{ name: 'notice-disjoint', load: async () => ({ ...(inputOf(overlapRun) as object), caseId: 'notice-disjoint' }) }, ...(await examples.listExamples())] }
    go('#/new')
    render(<App api={fakeApi({}, calls, two)} />)
    const start = await screen.findByRole('button', { name: '점검 시작' })
    await waitFor(() => expect(start).toBeEnabled())
    await userEvent.click(start)
    await waitFor(() => expect(calls.some((c) => c.startsWith('create:') && c.includes('"source":"example:notice-overlap"'))).toBe(true))
  })
  it('분석과 이어지지 않은 점검은 AI 기록을 요청하지 않는다', async () => {
    let asked = 0
    go(`#/runs/${overlapRun}`)
    render(<App api={fakeApi({}, [], { listAnalyses: async () => [], getRunAi: async () => (asked++, null), getAi: async () => ({ connected: true, title: 'Claude', providers: [] }) })} />)
    expect(await screen.findByText('이 점검은 아직 Claude가 보지 않았습니다')).toBeInTheDocument()
    expect(asked).toBe(0)
  })
  it('AI를 연결하지 않았으면 분석 안내를 접어 두고, 펼치면 맡기기 버튼이 있다', async () => {
    go(`#/runs/${overlapRun}`)
    render(<App api={fakeApi({}, [], { listAnalyses: async () => [], getRunAi: async () => null, getAi: async () => ({ connected: false, providers: [] }) })} />)
    expect(await screen.findByText('AI를 연결하면 변경 분석도 받을 수 있어요')).toBeInTheDocument()
    expect(screen.queryByText('이 점검은 아직 Claude가 보지 않았습니다')).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'AI 연결하기' })).toHaveAttribute('href', '#/settings')
    // 맡기기 버튼은 Claude Code에 넘기는 길이라 AI 연결 없이도 쓸 수 있다. 접힌 곳 안에 있다
    await userEvent.click(screen.getByText('AI를 연결하면 변경 분석도 받을 수 있어요'))
    const button = screen.getByRole('button', { name: 'Claude에게 변경 분석 맡기기' })
    expect(button.closest('details')).toHaveAttribute('open')
  })
  it('브랜치와 상황에 기본값이 있어서 한 번 눌러 시작할 수 있다', async () => {
    const calls: string[] = []
    go('#/new')
    render(<App api={fakeApi({}, calls, examples)} />)
    const start = await screen.findByRole('button', { name: '점검 시작' })
    await waitFor(() => expect(start).toBeEnabled())
    expect(screen.getByRole('radio', { name: /두 구독이 겹치는 학생/ })).toBeChecked()
    await userEvent.click(start)
    await waitFor(() => expect(calls.some((c) => c.startsWith('create:') && c.includes('"source":"example:notice-overlap"'))).toBe(true))
  })

  it('서버가 권하는 브랜치가 있으면 그것을 처음 값으로 쓴다', async () => {
    go('#/new')
    render(<App api={fakeApi({}, [], { listProjects: async () => [{ ...project, suggested: { a: 'main', b: 'feature/keyword' } }] })} />)
    await waitFor(() => expect(screen.getByRole('combobox', { name: '브랜치 A' })).toHaveValue('main'))
    expect(screen.getByRole('combobox', { name: '브랜치 B' })).toHaveValue('feature/keyword')
  })

  it('브랜치 이름을 치면 목록이 걸러지고, 반대쪽에서 고른 브랜치는 고를 수 없다', async () => {
    go('#/new')
    render(<App api={fakeApi()} />)
    const a = await screen.findByRole('combobox', { name: '브랜치 A' })
    await waitFor(() => expect(a).not.toHaveValue(''))
    const b = screen.getByRole('combobox', { name: '브랜치 B' }) as HTMLInputElement
    await userEvent.click(a)
    const all = within(screen.getByRole('listbox')).getAllByRole('option')
    expect(all).toHaveLength(project.branches.length)
    expect(all.find((o) => o.textContent?.startsWith(b.value))).toHaveAttribute('aria-disabled', 'true')
    await userEvent.keyboard('fix')
    expect(within(screen.getByRole('listbox')).getAllByRole('option')).toHaveLength(1)
    await userEvent.keyboard('{Enter}')
    expect(a).toHaveValue('fix/dedupe-recipients')
    expect(screen.queryByRole('listbox')).toBeNull()
  })

  it('같은 브랜치를 고르면 그 칸 아래에 이유를 적고 시작을 막는다', async () => {
    go('#/new?a=main&b=main')
    render(<App api={fakeApi({}, [], examples)} />)
    expect(await screen.findByText('A와 B는 서로 다른 브랜치여야 합니다.')).toBeInTheDocument()
    expect(screen.getByRole('combobox', { name: '브랜치 B' })).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByRole('button', { name: '점검 시작' })).toBeDisabled()
    expect(screen.getByText('A와 B에 서로 다른 브랜치를 고르세요.')).toBeInTheDocument()
  })
})
