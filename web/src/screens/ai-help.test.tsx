import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import App from '../App'
import { ApiError } from '../api/client'
import type { Analysis, Project, ProjectRule, RuleSet } from '../api/types'
import { mockAnalysis } from '../test/analysis'
import { fakeApi } from '../test/fakeApi'
import { findRun, inputOf } from '../test/fixtures'

/** 앱에 연결한 AI로 위반 원인을 묻고, 문장으로 규칙 초안을 받는 화면. AI는 부르지 않는다(가짜 API). */

const overlap = findRun((r) => r.kind === 'run' && r.outcome === 'VIOLATION' && r.caseId === 'notice-overlap')
const go = (h: string) => {
  window.location.hash = h
}
const full = mockAnalysis(overlap, inputOf(overlap))
/** 원인 설명과 수정안이 아직 없는 분석 */
const bare: Analysis = { ...full, proposals: full.proposals.filter((p) => p.type === 'input') }
const explained: Analysis = { ...full, proposals: full.proposals.filter((p) => p.type !== 'fix').map((p) => (p.type === 'explanation' ? { ...p, engine: { tool: 'openai', model: 'm' } } : p)) }
const on = { getAi: async () => ({ connected: true, provider: 'openai', title: 'OpenAI', providers: [] }) }
const off = { getAi: async () => ({ connected: false, providers: [] }) }

describe('위반 화면에서 연결한 AI에게 원인 묻기', () => {
  it('AI를 연결했으면 버튼이 나오고, 누르면 설명이 근거 확인 결과와 함께 붙는다', async () => {
    const calls: string[] = []
    go(`#/runs/${overlap}`)
    render(
      <App
        api={fakeApi({}, calls, {
          ...on,
          listAnalyses: async () => [bare],
          getRunAi: async () => bare,
          explainRun: async (id) => {
            calls.push(`explain:${id}`)
            return explained
          },
        })}
      />,
    )
    const button = await screen.findByRole('button', { name: 'AI에게 원인 묻기' })
    // 무엇이 어디로 가는지와, 판정은 바뀌지 않는다는 것을 버튼 옆에 적는다
    expect(screen.getByText(/네 버전의 실행 기록을 OpenAI에 보냅니다/)).toBeInTheDocument()
    // 누르기 전에, 가려지지 않는 것이 무엇인지 알린다
    expect(screen.getByText(/이름이나 연락처 같은 값은 가리지 않고 그대로 갑니다/)).toBeInTheDocument()
    expect(screen.getByText(/판정은 실행 결과 그대로입니다/)).toBeInTheDocument()
    expect(screen.queryByText('왜 깨졌는지 설명했습니다')).not.toBeInTheDocument()
    await userEvent.click(button)
    expect(calls).toContain(`explain:${overlap}`)
    expect(await screen.findByText('왜 깨졌는지 설명했습니다')).toBeInTheDocument()
    expect(screen.getByText(/이미 보낸 학생인지 확인하지 않습니다/)).toBeInTheDocument()
    expect(screen.getAllByText(/실제와 일치/).length).toBeGreaterThan(0)
    // 설명은 제안이다. 사람이 결정하기 전에는 검토 대기로 남는다
    expect(screen.getAllByText('검토 대기').length).toBeGreaterThan(0)
    expect(screen.getByRole('button', { name: 'AI에게 원인 다시 묻기' })).toBeInTheDocument()
  })

  it('AI를 연결하지 않았으면 버튼 없이 지금처럼 안내하고, 연결하는 길만 알려 준다', async () => {
    go(`#/runs/${overlap}`)
    render(<App api={fakeApi({}, [], { ...off, listAnalyses: async () => [bare], getRunAi: async () => bare, explainRun: async () => explained })} />)
    expect(await screen.findByText(/원인 설명과 수정안은 아직 없습니다. Claude Code에서 이어서 맡길 수 있습니다/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'AI에게 원인 묻기' })).not.toBeInTheDocument()
    expect(screen.getByText(/AI 없이도 위에서 그대로 볼 수 있습니다/)).toBeInTheDocument()
  })

  it('이 기능이 없는 예전 서버에서는 화면이 전과 같다', async () => {
    go(`#/runs/${overlap}`)
    render(<App api={fakeApi({}, [], { ...on, listAnalyses: async () => [bare], getRunAi: async () => bare })} />)
    expect(await screen.findByText(/원인 설명과 수정안은 아직 없습니다. Claude Code에서 이어서 맡길 수 있습니다/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'AI에게 원인 묻기' })).not.toBeInTheDocument()
    expect(screen.queryByText(/AI를 연결하면/)).not.toBeInTheDocument()
  })

  it('사람이 고른 입력으로 한 점검에서도 물을 수 있고, 입력은 사람이 골랐다고 적는다', async () => {
    const asked: Analysis = {
      ...explained,
      requestedBy: 'explain',
      engine: { tool: 'openai', model: 'm' },
      ai: { summary: '사람이 고른 입력으로 한 점검입니다. 시험 상황은 AI가 만들지 않았고, 위반의 원인만 AI에게 물었습니다.', changes: [], interactions: [] },
    }
    go(`#/runs/${overlap}`)
    render(<App api={fakeApi({}, [], { ...on, listAnalyses: async () => [], getRunAi: async () => null, explainRun: async () => asked })} />)
    expect(await screen.findByText('이 점검은 아직 Claude가 보지 않았습니다')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'AI에게 원인 묻기' }))
    expect(await screen.findByText('AI가 한 일')).toBeInTheDocument()
    expect(screen.getByText('사람이 고른 입력으로 점검했습니다')).toBeInTheDocument()
    expect(screen.queryByText('이 점검의 시험 상황을 제안했습니다')).not.toBeInTheDocument()
    expect(screen.getByText(/시험 상황은 사람이 골랐고, 원인 설명은 OpenAI \(m\)가 썼습니다/)).toBeInTheDocument()
  })

  it('묻지 못하면 이유를 보이고 설명이 붙은 것처럼 바꾸지 않는다', async () => {
    go(`#/runs/${overlap}`)
    render(
      <App
        api={fakeApi({}, [], {
          ...on,
          listAnalyses: async () => [bare],
          getRunAi: async () => bare,
          explainRun: async () => Promise.reject(new ApiError(502, 'AI_FAILED', 'AI의 답이 약속한 형식(JSON)이 아니었습니다.')),
        })}
      />,
    )
    await userEvent.click(await screen.findByRole('button', { name: 'AI에게 원인 묻기' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('AI의 답이 약속한 형식(JSON)이 아니었습니다.')
    expect(screen.queryByText('왜 깨졌는지 설명했습니다')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'AI에게 원인 묻기' })).toBeInTheDocument()
  })
})

const mine: Project = { id: 'order-service', domain: 'custom', title: 'acme/order-service', branches: ['feature/coupon', 'feature/point', 'main'], available: true, example: false, origin: 'https://github.com/acme/order-service' }
const human = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], adapterState: { source: 'human' as const }, checks: [{ name: 'adapter', ok: true, message: '연결 파일 정상' }] }
const none: RuleSet = { projectId: mine.id, editable: true, ruleVersion: null, rules: [] }
const draft: ProjectRule = {
  id: 'PAYABLE_NOT_NEGATIVE',
  requirement: '결제 금액은 음수가 되면 안 된다',
  readable: 'orders의 각 행에서 payable은(는) 0 이상이어야 한다',
  draftedBy: { tool: 'openai', model: 'm' },
  createdAt: '2026-12-28T03:00:00Z',
  decision: { status: 'pending', by: null, at: null, note: null, via: null },
  rule: { id: 'PAYABLE_NOT_NEGATIVE', title: '결제 금액은 0 이상', type: 'each', table: 'orders', subject: ['id'], field: 'payable', op: '>=', right: 0 },
}

describe('위반 화면에서 연결한 AI에게 수정안 받기', () => {
  const fixed: Analysis = { ...full, proposals: full.proposals.map((p) => (p.type === 'input' ? p : { ...p, engine: { tool: 'openai', model: 'm' } })) }

  it('원인 설명이 있으면 버튼이 나오고, 누르면 수정안이 채택 전 제안으로 붙는다', async () => {
    const calls: string[] = []
    go(`#/runs/${overlap}`)
    render(
      <App
        api={fakeApi({}, calls, {
          ...on,
          listAnalyses: async () => [explained],
          getRunAi: async () => explained,
          explainRun: async () => explained,
          fixRun: async (id) => {
            calls.push(`fix:${id}`)
            return fixed
          },
        })}
      />,
    )
    const button = await screen.findByRole('button', { name: 'AI에게 수정안 받기' })
    // 누르기 전에 무엇이 어디로 가는지, 받은 뒤에 무엇이 사람 몫인지 적는다
    expect(screen.getByText(/두 브랜치가 바꾼 소스 파일의 합친 내용과 위의 원인 설명을 OpenAI에 보냅니다/)).toBeInTheDocument()
    expect(screen.getByText(/변경을 읽고 채택해야 새 브랜치가 생기고/)).toBeInTheDocument()
    expect(screen.queryByText('고칠 코드를 제안했습니다')).not.toBeInTheDocument()
    await userEvent.click(button)
    expect(calls).toContain(`fix:${overlap}`)
    expect(await screen.findByText('고칠 코드를 제안했습니다')).toBeInTheDocument()
    expect(screen.getByText('채널별 대상을 하나의 집합으로 합친 뒤 발송합니다.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '수정안 채택' })).toBeInTheDocument()
    // 채택하기 전에는 고친 코드를 실행하는 버튼이 없다
    expect(screen.queryByRole('button', { name: '고친 코드로 재검증' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'AI에게 수정안 다시 받기' })).toBeInTheDocument()
  })

  it('원인 설명이 아직 없거나 AI를 연결하지 않았거나 예전 서버면 버튼이 없다', async () => {
    go(`#/runs/${overlap}`)
    const first = render(<App api={fakeApi({}, [], { ...on, listAnalyses: async () => [bare], getRunAi: async () => bare, explainRun: async () => explained, fixRun: async () => fixed })} />)
    expect(await screen.findByRole('button', { name: 'AI에게 원인 묻기' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'AI에게 수정안 받기' })).not.toBeInTheDocument()
    first.unmount()
    const second = render(<App api={fakeApi({}, [], { ...off, listAnalyses: async () => [explained], getRunAi: async () => explained, fixRun: async () => fixed })} />)
    expect(await screen.findByText('왜 깨졌는지 설명했습니다')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'AI에게 수정안 받기' })).not.toBeInTheDocument()
    second.unmount()
    render(<App api={fakeApi({}, [], { ...on, listAnalyses: async () => [explained], getRunAi: async () => explained, explainRun: async () => explained })} />)
    expect(await screen.findByText('왜 깨졌는지 설명했습니다')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'AI에게 수정안 받기' })).not.toBeInTheDocument()
  })

  it('AI가 수정안을 내지 못하면 이유를 보여 주고 화면은 그대로다', async () => {
    go(`#/runs/${overlap}`)
    render(
      <App
        api={fakeApi({}, [], {
          ...on,
          listAnalyses: async () => [explained],
          getRunAi: async () => explained,
          fixRun: async () => Promise.reject(new ApiError(502, 'AI_FAILED', 'AI가 낸 수정안을 병합본에 적용할 수 없었습니다.')),
        })}
      />,
    )
    await userEvent.click(await screen.findByRole('button', { name: 'AI에게 수정안 받기' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('AI가 낸 수정안을 병합본에 적용할 수 없었습니다.')
    expect(screen.queryByText('고칠 코드를 제안했습니다')).not.toBeInTheDocument()
  })
})

describe('규칙 양식에서 문장으로 AI에게 초안 맡기기', () => {
  const base = { listProjects: async () => [mine], getProject: async () => human, getRules: async () => none, draftRule: async () => none }
  const section = async () => (await screen.findByRole('heading', { name: '지켜야 할 규칙' })).closest('section') as HTMLElement

  it('문장을 적고 누르면 초안이 목록에 들어가고 승인은 사람이 한다', async () => {
    const calls: string[] = []
    go('#/projects/order-service')
    render(
      <App
        api={fakeApi({}, calls, {
          ...base,
          ...on,
          draftRuleFromSentence: async (id, requirement) => {
            calls.push(`sentence:${id}:${requirement}`)
            return { rules: { ...none, rules: [draft] }, drafted: { id: draft.id, readable: draft.readable }, note: '모든 주문의 payable을 봅니다.', warnings: ['연결 시험에서 본 orders 표에는 payable 필드가 없습니다(있는 필드: id, price).'] }
          },
        })}
      />,
    )
    const s = await section()
    await userEvent.click(await within(s).findByText('양식으로 규칙 쓰기'))
    const button = await within(s).findByRole('button', { name: '이 문장으로 AI에게 초안 맡기기' })
    expect(button).toBeDisabled()
    // 무엇을 보내고 무엇을 보내지 않는지 적는다
    expect(within(s).getByText(/소스\s+코드와 행의 값은 보내지 않습니다/)).toBeInTheDocument()
    await userEvent.type(within(s).getByLabelText('지켜야 할 것'), '결제 금액은 음수가 되면 안 된다')
    await userEvent.click(button)
    expect(calls).toContain('sentence:order-service:결제 금액은 음수가 되면 안 된다')
    const row = await within(s).findByRole('article', { name: '규칙 PAYABLE_NOT_NEGATIVE' })
    // 초안일 뿐이다: 승인 버튼은 사람이 누른다
    expect(within(row).getByRole('button', { name: '규칙 승인' })).toBeInTheDocument()
    expect(within(row).getByText('초안: OpenAI (m)')).toBeInTheDocument()
    expect(within(s).getByText(/같은 뜻인지 읽어 보고 승인하거나 거절하세요/)).toBeInTheDocument()
    expect(within(s).getByText(/AI의 메모: 모든 주문의 payable을 봅니다/)).toBeInTheDocument()
    expect(within(s).getByText(/payable 필드가 없습니다/)).toBeInTheDocument()
  })

  it('AI가 규칙으로 옮기지 못하면 그렇게 알리고 양식으로 쓰게 한다', async () => {
    go('#/projects/order-service')
    render(<App api={fakeApi({}, [], { ...base, ...on, draftRuleFromSentence: async () => ({ rules: none, drafted: null, note: '응답 시간은 규칙으로 적을 수 없습니다.', warnings: [] }) })} />)
    const s = await section()
    await userEvent.click(await within(s).findByText('양식으로 규칙 쓰기'))
    await userEvent.type(within(s).getByLabelText('지켜야 할 것'), '주문은 1초 안에 끝나야 한다')
    await userEvent.click(await within(s).findByRole('button', { name: '이 문장으로 AI에게 초안 맡기기' }))
    expect(await within(s).findByText(/AI가 이 문장을 규칙으로 옮기지 못했습니다. 응답 시간은 규칙으로 적을 수 없습니다/)).toBeInTheDocument()
    // 적은 문장은 남아 있어 그대로 양식으로 이어 쓴다
    expect(within(s).getByLabelText('지켜야 할 것')).toHaveValue('주문은 1초 안에 끝나야 한다')
    expect(within(s).getByRole('button', { name: '규칙 초안 넣기' })).toBeEnabled()
  })

  it('AI를 연결하지 않아도 양식은 그대로 쓰고, 버튼 대신 연결하는 길만 알려 준다', async () => {
    go('#/projects/order-service')
    render(<App api={fakeApi({}, [], { ...base, ...off, draftRuleFromSentence: async () => ({ rules: none, drafted: null, note: null, warnings: [] }) })} />)
    const s = await section()
    await userEvent.click(await within(s).findByText('양식으로 규칙 쓰기'))
    expect(await within(s).findByText(/연결하지 않아도 아래 양식으로 모든 규칙을 쓸 수 있습니다/)).toBeInTheDocument()
    expect(within(s).queryByRole('button', { name: '이 문장으로 AI에게 초안 맡기기' })).not.toBeInTheDocument()
    expect(within(s).getByRole('button', { name: '규칙 초안 넣기' })).toBeInTheDocument()
  })
})
