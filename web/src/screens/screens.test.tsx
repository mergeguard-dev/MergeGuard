import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import { asFailed, asRunning, fakeApi } from '../test/fakeApi'
import { detail, findRun, record } from '../test/fixtures'

const overlapRun = findRun((r) => r.kind === 'run' && r.outcome === 'VIOLATION' && r.caseId === 'notice-overlap')
const fixedRun = findRun((r) => r.kind === 'fixed-recheck' && r.outcome === 'VIOLATION')
const go = (h: string) => {
  window.location.hash = h
}

describe('비교 화면', () => {
  beforeEach(() => go(''))

  it('네 버전과 위반 대상, 세 질문을 기록에서 그린다', async () => {
    go(`#/runs/${overlapRun}`)
    render(<App api={fakeApi()} />)
    expect(await screen.findByText('기존 버전에서도 생겼나요?')).toBeInTheDocument()
    const run = detail(overlapRun)
    for (const v of ['BASE', 'A', 'B', 'MERGED']) expect(screen.getAllByText(v).length).toBeGreaterThan(0)
    expect(screen.getByText(`위반 목록 · ${run.violations.length}건`)).toBeInTheDocument()
    // 실제 총 발송 건수(기록 값)가 MERGED 열에 보인다
    const total = (record(overlapRun).checks.MERGED as { totalDeliveries: number }).totalDeliveries
    expect(await screen.findByText(`실제 ${total}건`)).toBeInTheDocument()
    expect(screen.getByText('Git 자동 병합 성공 · 충돌 파일 0개')).toBeInTheDocument()
  })

  it('실행 중이면 진행 표시와 함께 결과를 비워 둔다', async () => {
    const running = asRunning(detail(overlapRun))
    go(`#/runs/${running.runId}`)
    render(<App api={fakeApi({ [running.runId]: running })} />)
    expect(await screen.findByText(/각 버전을 새 컨테이너에서 빌드하고 실행합니다/)).toBeInTheDocument()
    expect(screen.getAllByText('실행 중').length).toBeGreaterThanOrEqual(4)
    expect(screen.queryByText(/위반 목록/)).not.toBeInTheDocument()
  })

  it('실행 실패를 통과와 구분해 보여 준다', async () => {
    const failed = asFailed(detail(overlapRun))
    go(`#/runs/${failed.runId}`)
    render(<App api={fakeApi({ [failed.runId]: failed })} />)
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('RUNNER_TIMEOUT')
    expect(alert).toHaveTextContent('"통과"로 보지 않습니다')
  })

  it('판정 보류 실행은 빌드 실패 열과 "문제 없음이 아님" 안내를 보인다', async () => {
    const id = findRun((r) => r.outcome === 'INCONCLUSIVE' && record(r.runId).verdict.reasons.some((x) => x.includes('BUILD_FAILED')))
    go(`#/runs/${id}`)
    render(<App api={fakeApi()} />)
    expect((await screen.findAllByText('빌드 실패')).length).toBeGreaterThan(0)
    expect(screen.getByText(/빈 목록은 "문제 없음"이 아닙니다/)).toBeInTheDocument()
  })

  it('재실행 버튼은 같은 실행 ID로 replay를 요청한다', async () => {
    const calls: string[] = []
    go(`#/runs/${overlapRun}`)
    render(<App api={fakeApi({}, calls)} />)
    await userEvent.click(await screen.findByRole('button', { name: '같은 조건 재실행' }))
    await waitFor(() => expect(calls).toContain(`replay:${overlapRun}`))
    await waitFor(() => expect(window.location.hash).toBe('#/runs/REPLAY'))
  })
})

describe('상세 화면', () => {
  it('최초 위반 기록과 수정본 비교를 보여 준다', async () => {
    go(`#/runs/${fixedRun}/detail`)
    render(<App api={fakeApi()} />)
    const first = (await screen.findAllByText('최초 위반'))[0]
    expect(first).toBeInTheDocument()
    const run = detail(fixedRun)
    expect(await screen.findByText('수정본과 비교 (MERGED ↔ FIXED)')).toBeInTheDocument()
    const table = screen.getByText('수정본과 비교 (MERGED ↔ FIXED)').closest('section')!
    expect(within(table).getAllByText('해결').length).toBe(run.violations.length)
  })
})

describe('실행 설정 화면', () => {
  it('입력을 붙여 넣으면 요약을 보이고 서버에 실행을 요청한다', async () => {
    const calls: string[] = []
    go('#/new')
    render(<App api={fakeApi({}, calls)} />)
    await screen.findByText('notice-lab', { exact: false })
    const box = screen.getByLabelText('입력 JSON')
    await userEvent.click(box)
    await userEvent.paste('{"caseId":"t-1","domain":"notice","noticeId":"N01","students":["S01","S02","S03"],"department":["S01","S02"],"keyword":["S02"]}')
    expect(await screen.findByText('D ∩ K (두 조건 모두)')).toBeInTheDocument()
    const run = screen.getByRole('button', { name: '점검 시작' })
    await waitFor(() => expect(run).toBeEnabled())
    await userEvent.click(run)
    await waitFor(() => expect(calls.some((c) => c.startsWith('create:') && c.includes('"a":"feature/department"') && c.includes('"source":"manual"'))).toBe(true))
  })
})

describe('예약 화면', () => {
  it('비교 화면에 요청별 응답과 DB 상태, 다른 입력 링크가 나온다', async () => {
    const id = findRun((r) => r.caseId === 'booking-overlap' && r.kind === 'run' && r.outcome === 'VIOLATION')
    go(`#/runs/${id}`)
    render(<App api={fakeApi()} />)
    expect(await screen.findByText('1. 기존 예약 연장')).toBeInTheDocument()
    expect(screen.getByText('최종 DB 예약 상태')).toBeInTheDocument()
    expect(await screen.findByText('같은 브랜치, 다른 입력과 나란히 보기')).toBeInTheDocument()
  })
  it('두 입력 나란히: 겹침과 맞닿음을 구별한다', async () => {
    const a = findRun((r) => r.caseId === 'booking-overlap' && r.kind === 'run' && r.outcome === 'VIOLATION')
    const b = findRun((r) => r.caseId === 'booking-boundary' && r.outcome === 'PASS')
    go(`#/pair?l=${a}&r=${b}`)
    render(<App api={fakeApi()} />)
    expect(await screen.findByText(/연장하면 \d+분 겹침/)).toBeInTheDocument()
    expect(screen.getByText('연장하면 정확히 맞닿음(겹침 아님)')).toBeInTheDocument()
  })
})
