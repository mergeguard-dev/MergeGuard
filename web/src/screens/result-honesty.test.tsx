import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import { ApiError } from '../api/client'
import type { RunDetail, VersionName } from '../api/types'
import { reasonLabel, reasonSummary } from '../model/labels'
import { cellState } from '../model/run'
import { expectedRefusals, failedAfterMerge, fixState, listVerdict, nextStep, storyOf, teamTestWarning } from '../model/story'
import { mockAnalysis } from '../test/analysis'
import { asFailed, asRunning, fakeApi } from '../test/fakeApi'
import { detail, findRun } from '../test/fixtures'

// 결과 화면이 "문제 없음"이나 "규칙 충족"을 말해서는 안 되는 상황들(2026-12-22 사용성 점검 5-1, 5-2, 5-7, 2-1, 2-3)

const pass = findRun((r) => r.kind === 'run' && r.outcome === 'PASS')
const go = (h: string) => {
  window.location.hash = h
}

/** 기록의 팀 테스트 결과만 바꾼 사본. 판정(outcome)은 건드리지 않는다 */
function withTests(base: RunDetail, id: string, failed: Partial<Record<VersionName, number>>): RunDetail {
  const record = structuredClone(base.record!)
  for (const v of ['BASE', 'A', 'B', 'MERGED'] as VersionName[]) {
    const n = failed[v] ?? 0
    record.executions![v]!.teamTests = { status: n ? 'FAILED' : 'PASSED', tests: 5, failed: n }
  }
  return { ...base, runId: id, record }
}

/** 실행 환경을 준비하지 못해 아무 버전도 돌리지 못한 판단 보류 */
function inconclusive(base: RunDetail, id: string, reasons: string[], environmentError?: string): RunDetail {
  const record = structuredClone(base.record!)
  delete record.executions
  Reflect.deleteProperty(record, 'checks')
  if (environmentError) record.environmentError = environmentError
  return { ...base, runId: id, outcome: 'INCONCLUSIVE', reasons, violations: [], violationCount: 0, record }
}

describe('합친 결과에서만 팀 테스트가 실패한 통과', () => {
  beforeEach(() => go(''))

  it('판정은 그대로 두되 초록 "문제 없음"으로 말하지 않는다', () => {
    const run = withTests(detail(pass), 'T-MERGED-ONLY', { MERGED: 3 })
    expect(run.outcome).toBe('PASS')
    const s = storyOf(run)
    expect(s.tone).toBe('warn')
    expect(s.word).not.toBe('문제 없음')
    expect(s.headline).toBe('규칙은 지켜졌지만, 합친 결과에서만 팀 테스트가 실패했습니다')
    expect(s.detail).toContain('5개 중 3개 실패')
    expect(teamTestWarning(run)).toMatchObject({ mergedOnly: true, failed: ['MERGED'] })
    expect(nextStep(run, [])?.action?.path).toBe('/runs/T-MERGED-ONLY/detail?v=MERGED')
  })

  it('팀 테스트가 모두 통과한 통과는 전처럼 "문제 없음"이고, "모든 버전이 기대대로"라는 말은 쓰지 않는다', () => {
    const run = withTests(detail(pass), 'T-ALL-OK', {})
    const s = storyOf(run)
    expect(s).toMatchObject({ tone: 'ok', word: '문제 없음' })
    expect(s.detail).not.toContain('기대대로')
    expect(teamTestWarning(run)).toBeNull()
  })

  it('한쪽 브랜치에서도 실패했으면 합쳐서 생긴 문제라고 하지 않고, 실패한 버전을 알린다', () => {
    const run = withTests(detail(pass), 'T-BRANCH', { A: 1, MERGED: 1 })
    const w = teamTestWarning(run)
    expect(w).toMatchObject({ mergedOnly: false, failed: ['A', 'MERGED'] })
    expect(w?.text).toContain('A, MERGED')
    expect(storyOf(run).word).toBe('문제 없음')
  })

  it('화면 맨 위에 경고가 보인다', async () => {
    const run = withTests(detail(pass), 'T-MERGED-ONLY', { MERGED: 3 })
    go('#/runs/T-MERGED-ONLY')
    render(<App api={fakeApi({ 'T-MERGED-ONLY': run })} />)
    expect(await screen.findByRole('heading', { name: '규칙은 지켜졌지만, 합친 결과에서만 팀 테스트가 실패했습니다' })).toBeInTheDocument()
    expect(screen.getByText(/합친 결과에서만 팀 테스트가 실패했습니다\(5개 중 3개 실패\)/)).toBeInTheDocument()
    expect(screen.queryByText('문제 없음')).not.toBeInTheDocument()
  })
})

describe('판정하지 못한 이유', () => {
  beforeEach(() => go(''))

  it('같은 이유가 네 버전에서 나오면 한 번만 말하고 괄호 안 설명을 살린다', () => {
    const why = 'OBSERVATION_INVALID(규칙 RULE_1, 표 products: stok 필드가 없음. 있는 필드: id, stock)'
    expect(reasonSummary(['BASE', 'A', 'B', 'MERGED'].map((v) => `${v}:${why}`))).toEqual([
      '네 버전 모두: 규칙을 적용할 수 없음: 규칙 RULE_1, 표 products: stok 필드가 없음. 있는 필드: id, stock',
    ])
    expect(reasonSummary(['B:BUILD_FAILED', 'MERGED:BUILD_FAILED', 'RULE_NOT_EVALUATED:R1'])).toEqual(['B, MERGED: 빌드 실패', 'RULE_NOT_EVALUATED R1'])
    expect(reasonLabel('B:BUILD_FAILED')).toBe('B 빌드 실패')
    expect(reasonLabel('IMAGE_UNAVAILABLE')).toBe('실행 이미지를 받지 못함')
  })

  it('이미지를 받지 못한 것을 Docker가 꺼졌다고 하지 않고, 실제 이유 한 줄과 할 일을 맨 위에 보여 준다', async () => {
    const error = '실행 이미지 eclipse-temurin:21-jre을(를) 받지 못함: toomanyrequests: You have reached your unauthenticated pull rate limit.'
    const run = inconclusive(detail(pass), 'T-IMAGE', ['IMAGE_UNAVAILABLE'], error)
    go('#/runs/T-IMAGE')
    render(<App api={fakeApi({ 'T-IMAGE': run })} />)
    expect(await screen.findByText(/^실행 이미지를 받지 못함\. 문제가 없다는 뜻이 아닙니다\.$/)).toBeInTheDocument()
    expect(screen.getByText(error)).toBeInTheDocument()
    expect(screen.queryByText(/Docker가 꺼져 있어 각 버전을/)).not.toBeInTheDocument()
    expect(screen.getByText(/^Docker는 켜져 있지만, 각 버전을 띄울 실행 이미지/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '해결 방법 보기' })).toHaveAttribute('href', expect.stringContaining('/help/errors/IMAGE_UNAVAILABLE'))
  })

  it('판정하지 못한 실행의 버전 칸은 "규칙 충족"이 아니라 "판정 못 함"이다', async () => {
    const base = detail(pass)
    const record = structuredClone(base.record!)
    Reflect.deleteProperty(record, 'checks')
    const run: RunDetail = { ...base, runId: 'T-NOCHECK', outcome: 'INCONCLUSIVE', reasons: ['MERGED:OBSERVATION_INVALID(규칙 R1, 표 t: x 필드가 없음. 있는 필드: id)'], record }
    go('#/runs/T-NOCHECK')
    render(<App api={fakeApi({ 'T-NOCHECK': run })} />)
    expect((await screen.findAllByText('판정 못 함')).length).toBe(4)
    expect(screen.queryByText('규칙 충족')).not.toBeInTheDocument()
  })
})

describe('끝내지 못한 점검을 다시 돌렸을 때', () => {
  beforeEach(() => go(''))

  it('원래 점검이 판단 보류였으면 "다른 점이 있습니다"가 아니라 끝내지 못했다고 알린다', async () => {
    const parent = inconclusive(detail(pass), 'T-PARENT', ['IMAGE_UNAVAILABLE'])
    const child: RunDetail = { ...detail(pass), runId: 'T-CHILD', kind: 'replay', parentRunId: 'T-PARENT', comparedToParent: { sameInput: true, sameVersions: true, sameObservations: false, sameVerdict: false } }
    go('#/runs/T-CHILD')
    render(<App api={fakeApi({ 'T-PARENT': parent, 'T-CHILD': child })} />)
    expect(await screen.findByText('원래 점검은 끝내지 못했고, 이번에는 판정까지 갔습니다')).toBeInTheDocument()
    expect(screen.queryByText('원래 점검과 다른 점이 있습니다')).not.toBeInTheDocument()
  })

  it('원래 점검이 판정까지 갔는데 결과가 다르면 전처럼 다른 점을 알린다', async () => {
    const child: RunDetail = { ...detail(pass), runId: 'T-CHILD2', kind: 'replay', parentRunId: pass, comparedToParent: { sameInput: true, sameVersions: true, sameObservations: false, sameVerdict: false } }
    go('#/runs/T-CHILD2')
    render(<App api={fakeApi({ 'T-CHILD2': child })} />)
    expect(await screen.findByText('원래 점검과 다른 점이 있습니다')).toBeInTheDocument()
  })
})

describe('점검 기록 지우기', () => {
  beforeEach(() => go(''))

  it('결과 화면에서 한 번 더 물은 뒤 지우고 첫 화면으로 돌아간다', async () => {
    const deleted: string[] = []
    go(`#/runs/${pass}`)
    render(<App api={fakeApi({}, [], { deleteRun: async (id) => void deleted.push(id) })} />)
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: `${pass} 기록 지우기` }))
    expect(deleted).toEqual([])
    expect(screen.getByText('이 점검의 기록과 로그를 지웁니다. 되돌릴 수 없습니다.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '지우기' }))
    expect(deleted).toEqual([pass])
    await waitFor(() => expect(window.location.hash).toBe('#/'))
  })

  it('서버가 거절하면 이유를 보여 주고 기록은 그대로 둔다', async () => {
    go(`#/runs/${pass}`)
    render(<App api={fakeApi({}, [], { deleteRun: async () => Promise.reject(new ApiError(409, 'RUN_IN_USE', '이 점검을 다시 돌린 기록이 있어 지우지 않았습니다. 먼저 지울 기록: R1')) })} />)
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: `${pass} 기록 지우기` }))
    await user.click(screen.getByRole('button', { name: '지우기' }))
    expect(await screen.findByText('기록을 지우지 못했습니다')).toBeInTheDocument()
    expect(window.location.hash).toBe(`#/runs/${pass}`)
  })

  it('지우기를 지원하지 않는 서버에서는 단추가 없다', async () => {
    go(`#/runs/${pass}`)
    render(<App api={fakeApi()} />)
    await screen.findByText('실행 근거')
    expect(screen.queryByRole('button', { name: /기록 지우기/ })).not.toBeInTheDocument()
  })
})

describe('점검 취소', () => {
  beforeEach(() => go(''))

  it('돌고 있는 점검에서 누르면 서버에 취소를 보내고 다시 누르지 못하게 한다', async () => {
    const run = asRunning(detail(pass))
    const sent: string[] = []
    go(`#/runs/${run.runId}`)
    render(<App api={fakeApi({ [run.runId]: run }, [], { cancelRun: async (id) => (sent.push(id), { ...run, cancelling: true }) })} />)
    await userEvent.setup().click(await screen.findByRole('button', { name: '점검 취소' }))
    expect(sent).toEqual([run.runId])
    expect(await screen.findByRole('button', { name: '취소하는 중…' })).toBeDisabled()
  })

  it('취소한 점검은 실패나 통과가 아니라 취소로 보여 준다', async () => {
    const run: RunDetail = { ...asFailed(detail(pass)), cancelled: true, error: { code: 'RUN_CANCELLED', message: '사용자가 점검을 취소했습니다' } }
    go(`#/runs/${run.runId}`)
    render(<App api={fakeApi({ [run.runId]: run }, [], { cancelRun: async () => run })} />)
    expect(await screen.findByText('점검을 취소했습니다')).toBeInTheDocument()
    expect(screen.queryByText('점검 실패')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '점검 취소' })).not.toBeInTheDocument()
    expect(listVerdict(run)).toEqual({ tone: 'warn', word: '취소함' })
  })

  it('취소를 지원하지 않는 서버에서는 단추가 없다', async () => {
    const run = asRunning(detail(pass))
    go(`#/runs/${run.runId}`)
    render(<App api={fakeApi({ [run.runId]: run })} />)
    await screen.findByText('점검 중')
    expect(screen.queryByRole('button', { name: '점검 취소' })).not.toBeInTheDocument()
  })
})

describe('변경 분석 대기 항목', () => {
  beforeEach(() => go(''))

  it('시작되지 않은 분석은 첫 화면에서 취소해 지울 수 있고, 제목은 "변경 분석"이다', async () => {
    const waiting = { ...mockAnalysis(pass, {}), id: 'A-WAIT', status: 'requested' as const, proposals: [] }
    let list = [waiting]
    const cancelled: string[] = []
    go('#/examples')
    render(
      <App
        api={fakeApi({}, [], {
          listAnalyses: async () => list,
          cancelAnalysis: async (id) => {
            cancelled.push(id)
            list = []
          },
        })}
      />,
    )
    const user = userEvent.setup()
    expect(await screen.findByRole('heading', { name: '변경 분석' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'A-WAIT 대기 취소' }))
    expect(cancelled).toEqual(['A-WAIT'])
    await waitFor(() => expect(screen.queryByRole('heading', { name: '변경 분석' })).not.toBeInTheDocument())
  })
})

describe('점검이 도는 동안', () => {
  beforeEach(() => go(''))

  it('어느 버전의 어느 단계인지와 지난 시간을 보여 주고 "보통 1분 안팎"이라고 단정하지 않는다', async () => {
    const run: RunDetail = {
      ...asRunning(detail(pass)),
      runId: 'T-RUNNING',
      startedAt: new Date(Date.now() - 85_000).toISOString(),
      progress: { BASE: 'observed', A: 'running', B: 'pending', MERGED: 'pending' },
      progressStage: { A: 'build' },
    }
    expect(storyOf(run).detail).toContain('지금 A 버전을 빌드하고 팀 테스트를 돌리는 중입니다(4개 중 1개 끝남)')
    expect(storyOf(run).detail).not.toContain('1분 안팎')
    expect(cellState(run, 'A').label).toBe('빌드와 팀 테스트 중')
    expect(cellState({ ...run, progressStage: { A: 'run' } }, 'A').label).toBe('앱 실행과 관측 중')
    go('#/runs/T-RUNNING')
    render(<App api={fakeApi({ 'T-RUNNING': run })} />)
    expect((await screen.findByRole('timer')).textContent).toMatch(/^지난 시간 1분 2[5-9]초$/)
  })
})

describe('결과가 보지 않은 것을 말한다', () => {
  it('승인하지 않은 규칙 후보가 남아 있으면 통과해도 알리고 검토하러 보낸다', async () => {
    const run: RunDetail = { ...detail(pass), runId: 'T-PENDING', projectId: 'shop', pendingRules: [{ id: 'STOCK', title: '재고는 음수가 아니다' }] }
    expect(nextStep(run, [])).toMatchObject({ title: '남은 규칙 후보를 검토하세요', action: { path: '/projects/shop' } })
    go('#/runs/T-PENDING')
    render(<App api={fakeApi({ 'T-PENDING': run })} />)
    expect(await screen.findByText(/승인하지 않은 규칙 후보 1개는 이 결과에 들어 있지 않습니다: 재고는 음수가 아니다/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '규칙 후보를 읽고 승인하거나 거절하기' })).toHaveAttribute('href', '#/projects/shop')
    for (const none of [[], null, undefined]) expect(nextStep({ ...run, pendingRules: none }, [])?.title).toBe('다른 상황도 시험해 보세요')
  })

  it('모든 버전이 똑같이 거절한 요청은 판정을 바꾸지 않고 화면에 적는다', async () => {
    const note = [
      { step: '주문', responses: '409,201', refused: 1, sent: 2, versions: ['BASE', 'A', 'B', 'MERGED'] as VersionName[], answer: '재고 부족' },
      { step: '확정', responses: '403', refused: 1, sent: 1, versions: ['B', 'MERGED'] as VersionName[] },
    ]
    const run: RunDetail = { ...detail(pass), runId: 'T-EVERYWHERE', record: { ...structuredClone(detail(pass).record!), refusedEverywhere: note } }
    go('#/runs/T-EVERYWHERE')
    render(<App api={fakeApi({ 'T-EVERYWHERE': run })} />)
    expect(await screen.findByText(/요청 "주문"은\(는\) 이 입력에서 네 버전 모두가 똑같이 거절했습니다\(응답 409,201, 2번 중 1번\).*앱의 답: 재고 부족/)).toBeInTheDocument()
    expect(screen.getByText(/요청 "확정"은\(는\) 이 입력에서 받은 버전\(B, MERGED\) 모두가 똑같이 거절했습니다\(응답 403\)/)).toBeInTheDocument()
    expect(storyOf(run).headline).toBe(storyOf(detail(pass)).headline)
  })

  it('요청이 거의 다 거절돼 시험이 되지 않은 통과는 목록과 결과 화면에서 "문제 없음"이라고 하지 않는다', async () => {
    const run: RunDetail = { ...detail(pass), runId: 'T-UNTESTED', untested: true, untestedSteps: ['주문', '취소'] }
    // 판정은 그대로 PASS다. 표시만 다르다
    expect(run.outcome).toBe('PASS')
    expect(listVerdict(run)).toEqual({ tone: 'warn', word: '시험이 되지 않음' })
    expect(listVerdict({ ...run, untested: false })).toEqual({ tone: 'ok', word: '문제 없음' })
    expect(listVerdict({ ...run, untested: undefined })).toEqual({ tone: 'ok', word: '문제 없음' })
    expect(storyOf(run)).toMatchObject({ tone: 'warn', word: '시험이 되지 않음', headline: '요청이 거절돼 이 상황으로는 시험하지 못했습니다' })
    expect(storyOf(run).detail).toContain('요청 "주문", "취소"이(가) 받은 모든 버전에서 한 번도 성공하지 못했습니다')
    expect(nextStep(run, [])).toMatchObject({ title: '요청이 성공하는 입력으로 다시 점검하세요', action: { path: '/new?from=T-UNTESTED' } })
    go('#/runs/T-UNTESTED')
    render(<App api={fakeApi({ 'T-UNTESTED': run })} />)
    expect(await screen.findByRole('heading', { name: '요청이 거절돼 이 상황으로는 시험하지 못했습니다' })).toBeInTheDocument()
    expect(screen.queryByText('이 상황에서는 합쳐도 규칙이 지켜집니다')).not.toBeInTheDocument()
  })

  it('통과했어도 확인할 것이 남은 점검은 이력에서 초록색 "문제 없음"이 아니다', () => {
    const run = detail(pass)
    expect(listVerdict({ ...run, needsReview: true })).toEqual({ tone: 'warn', word: '위반 없음 · 확인 필요' })
    // 둘 다면 합쳐서 생겼을 수 있는 쪽을 먼저 말한다
    expect(listVerdict({ ...run, needsReview: true, untested: true }).word).toBe('시험이 되지 않음 · 확인 필요')
    expect(listVerdict({ ...run, outcome: 'VIOLATION', violationCount: 2, needsReview: true, untested: true }).tone).toBe('bad')
  })

  it('앞 요청이 거절돼 뒤따라 거절된 요청은 이 상황으로 알 수 없다고 적는다', async () => {
    const run: RunDetail = { ...detail(pass), runId: 'T-FOLLOW', record: { ...structuredClone(detail(pass).record!), followOnRefusals: [{ step: '확정', cause: '주문', versions: { B: '400', MERGED: 'NOT_SENT' } }] } }
    go('#/runs/T-FOLLOW')
    render(<App api={fakeApi({ 'T-FOLLOW': run })} />)
    expect(await screen.findByText(/요청 "확정"은\(는\) 앞의 "주문"이\(가\) 거절돼 대상이 없었습니다\(B 400, MERGED 보내지 않음\)/)).toBeInTheDocument()
  })
})

describe('브랜치에서 되던 요청이 합친 결과에서만 거절됨', () => {
  const note = (rules: string[]) => [{ step: '지표 조회', before: { BASE: 'SKIPPED', A: 'SKIPPED', B: '200' }, merged: '403', rules }]
  const withNote = (id: string, rules: string[] = []): RunDetail => ({ ...detail(pass), runId: id, record: { ...structuredClone(detail(pass).record!), failedAfterMerge: note(rules) } })

  it('규칙이 없어 통과해도 초록 "문제 없음"으로 말하지 않고 화면에 알린다', async () => {
    const run = withNote('T-REFUSED')
    expect(storyOf(run)).toMatchObject({ tone: 'warn', word: '규칙 위반 없음 · 확인 필요' })
    go('#/runs/T-REFUSED')
    render(<App api={fakeApi({ 'T-REFUSED': run })} />)
    expect(await screen.findByText(/요청 "지표 조회": B에서는 성공했는데 합친 결과에서는 응답 403입니다/)).toBeInTheDocument()
  })

  const confirm = { id: 'REFUSAL_OK_1', type: 'refusalExpected', step: '지표 조회', seen: { case: 'one', setup: '0123456789abcdef', a: 'fa', b: 'fb', responses: { BASE: 'SKIPPED', A: 'SKIPPED', B: '200', MERGED: '403' }, commits: { A: '1111111111111111111111111111111111111111', B: '2222222222222222222222222222222222222222' } } }

  it('정상적인 거절이면 이유를 적어 확인하고, 이유 없이는 확인할 수 없다', async () => {
    const run = withNote('T-CONFIRM')
    run.record!.failedAfterMerge![0].confirm = confirm
    const calls: string[] = []
    const none = { projectId: 'p', editable: true, ruleVersion: null, rules: [] }
    const api = fakeApi({ 'T-CONFIRM': run }, [], {
      draftRule: async (_id, requirement, rule) => (calls.push(`${requirement}:${JSON.stringify(rule)}`), none),
      decideRule: async (_id, rid, d) => (calls.push(`${rid}:${d}`), none),
    })
    go('#/runs/T-CONFIRM')
    render(<App api={api} />)
    await userEvent.click(await screen.findByText('"지표 조회" 요청이 거절되는 게 정상인가요?'))
    expect(screen.getByText(/BASE SKIPPED, A SKIPPED, B 200, 합친 결과 403/)).toBeInTheDocument()
    const button = screen.getByRole('button', { name: '정상적인 거절로 확인' })
    expect(button).toBeDisabled()
    await userEvent.type(screen.getByLabelText('정상인 이유'), '관리자 전용')
    await userEvent.click(button)
    expect(await screen.findByText(/정상적인 거절로 확인했습니다/)).toBeInTheDocument()
    expect(calls).toEqual([`관리자 전용:${JSON.stringify({ ...confirm, title: '관리자 전용' })}`, 'REFUSAL_OK_1:adopted'])
  })

  it('설명되지 않은 거절로 미룬 판정은 환경 오류라고 하지 않고 바로 확인할 수 있다', async () => {
    const run = { ...withNote('T-HELD'), outcome: 'INCONCLUSIVE' as const, reasons: ['MERGED:REFUSED_AFTER_MERGE(요청 "지표 조회" 응답 403)'] }
    run.record!.failedAfterMerge![0].confirm = confirm
    expect(storyOf(run)).toMatchObject({ tone: 'warn', word: '판단 보류 · 확인 필요', headline: '브랜치에서 되던 요청이 합친 결과에서 거절됐습니다' })
    expect(nextStep(run, [])).toMatchObject({ title: '거절된 요청이 정상인지 확인하세요', action: { path: '/runs/T-HELD/detail?v=MERGED' } })
    go('#/runs/T-HELD')
    render(<App api={fakeApi({ 'T-HELD': run }, [], { draftRule: async () => ({ projectId: 'p', editable: true, ruleVersion: null, rules: [] }) })} />)
    expect(await screen.findByText('"지표 조회" 요청이 거절되는 게 정상인가요?')).toBeInTheDocument()
    expect(screen.getByText('요청 거절됨')).toBeInTheDocument()
    expect(screen.getByText(/합치기 전 브랜치에서는 되던 요청을/)).toBeInTheDocument()
    expect(screen.queryByText(/점검 환경의 문제입니다|판정에 쓰지 않아/)).not.toBeInTheDocument()
    // 다른 버전이 돌지 않았으면 거절만의 문제가 아니다
    expect(storyOf({ ...run, reasons: ['B:BUILD_FAILED', ...run.reasons] }).word).toBe('판단 보류')
  })

  it('고친 브랜치에서 거절됐으면 고쳐졌다고 하지 않는다', () => {
    const run = withNote('T-FIXED-REFUSED')
    run.record!.executions!.FIXED = { ...run.record!.executions!.MERGED! }
    run.record!.checks.FIXED = { passed: true }
    expect(fixState(run)).toBe('resolved')
    const held = { ...run, outcome: 'INCONCLUSIVE' as const, reasons: ['FIXED:REFUSED_AFTER_MERGE(요청 "지표 조회" 응답 403)'] }
    expect(fixState(held)).toBe('unknown')
    expect(storyOf(held).headline).toBe('브랜치에서 되던 요청이 고친 브랜치에서 거절됐습니다')
  })

  it('확인해 둔 거절은 제목을 바꾸지 않지만 화면에 적는다', async () => {
    const run = withNote('T-EXPECTED')
    run.record!.failedAfterMerge![0].expectedBy = [{ id: 'REFUSAL_OK_1', title: '관리자 전용' }]
    expect(storyOf(run)).toMatchObject({ tone: 'ok', word: '문제 없음' })
    expect(expectedRefusals(run)[0]).not.toContain('코드가 바뀌었습니다')
    run.record!.failedAfterMerge![0].expectedBy![0].changed = ['fb']
    expect(storyOf(run)).toMatchObject({ tone: 'ok', word: '문제 없음' })
    go('#/runs/T-EXPECTED')
    render(<App api={fakeApi({ 'T-EXPECTED': run })} />)
    expect(await screen.findByText(/확인한 거절: 요청 "지표 조회".*관리자 전용 \(REFUSAL_OK_1\)\. 확인한 뒤 코드가 바뀌었습니다\(새 커밋: fb\)/)).toBeInTheDocument()
  })

  it('규칙이 잡은 위반은 요청 이름과 응답으로 말하고 같은 알림을 되풀이하지 않는다', () => {
    const run: RunDetail = {
      ...withNote('T-CAUGHT', ['READ']),
      outcome: 'VIOLATION',
      violationCount: 1,
      violations: [{ rule: 'READ', subjectId: '지표 조회', classification: 'MERGE_ONLY', firstSeen: 'MERGED', violatedIn: ['MERGED'], presentInMerged: true, resolvedInFixed: null, expected: '성공(2xx)', actual: '응답 403' }],
    }
    expect(storyOf(run).headline).toBe('합치면 "지표 조회" 요청이 거절됩니다 (응답 403)')
    expect(failedAfterMerge(run)).toEqual([])
  })
})

describe('네 버전을 어떻게 돌렸는지 적은 글', () => {
  beforeEach(() => go(''))

  const ran = (id: string, isolation: string): RunDetail => {
    const record = structuredClone(detail(pass).record!)
    record.environment = { ...record.environment!, isolation }
    return { ...detail(pass), runId: id, record }
  }
  const text = async (run: RunDetail) => {
    go(`#/runs/${run.runId}`)
    const view = render(<App api={fakeApi({ [run.runId]: run }, [])} />)
    await screen.findByText('네 버전 나란히 비교')
    const all = view.container.textContent ?? ''
    view.unmount()
    return all
  }

  it('컨테이너로 돌았을 때만 컨테이너라고 말한다', async () => {
    expect(await text(ran('T-DOCKER', 'docker'))).toContain('버전마다 새 컨테이너에서 실행')
    const weak = await text(ran('T-PROCESS', 'process'))
    expect(weak).toContain('이 PC의 새 프로세스에서 실행 (약한 격리)')
    expect(weak).not.toContain('새 컨테이너에서 실행')
    const none = inconclusive(detail(pass), 'T-NONE', ['ISOLATION_UNAVAILABLE'])
    delete none.record!.environment
    expect(await text(none)).not.toContain('새 컨테이너에서 실행')
  })
})
