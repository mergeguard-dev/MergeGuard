import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import { ApiError } from '../api/client'
import type { Project } from '../api/types'
import { fakeApi } from '../test/fakeApi'

const go = (h: string) => {
  window.location.hash = h
}
const example: Project = { id: 'notice-lab', domain: 'notice', title: '공지 알림 실험 저장소', branches: ['feature/department', 'feature/keyword', 'main'], available: true, example: true, origin: null }
const example2: Project = { id: 'booking-lab', domain: 'booking', title: '예약 실험 저장소', branches: ['feature/book', 'feature/extend', 'main'], available: true, example: true, origin: null }
const mine: Project = { id: 'order-service', domain: 'custom', title: 'acme/order-service', branches: ['feature/coupon', 'feature/point', 'main'], available: true, example: false, origin: 'https://github.com/acme/order-service' }

describe('첫 화면은 내 저장소, 예제는 따로', () => {
  beforeEach(() => go(''))

  it('불러온 저장소가 없으면 주소 입력만 보이고 예제와 그 기록은 나오지 않는다', async () => {
    render(<App api={fakeApi({}, [], { listProjects: async () => [example, example2], importRepo: async () => Promise.reject(new Error('x')) })} />)
    expect(await screen.findByLabelText('GitHub 저장소 주소')).toBeInTheDocument()
    expect(screen.getByText(/아직 불러온 저장소가 없습니다/)).toBeInTheDocument()
    expect(screen.queryByText('공지 알림 실험 저장소')).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: '점검 이력' })).not.toBeInTheDocument()
    expect(screen.getByText('아직 점검한 적이 없습니다')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '예제로 써 보기' })).toHaveAttribute('href', '#/examples')
  })

  it('예제 화면에는 예제 저장소와 그 기록이 있고 주소 입력은 없다', async () => {
    go('#/examples')
    render(<App api={fakeApi({}, [], { listProjects: async () => [example, mine], importRepo: async () => Promise.reject(new Error('x')) })} />)
    expect(await screen.findByRole('heading', { name: '예제로 써 보기' })).toBeInTheDocument()
    expect((await screen.findAllByText('공지 알림 실험 저장소')).length).toBeGreaterThan(0)
    expect(screen.queryByText('acme/order-service')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('GitHub 저장소 주소')).not.toBeInTheDocument()
    expect(await screen.findByRole('heading', { name: '점검 이력' })).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: '병합 전 점검' }).map((l) => l.getAttribute('href'))).toContain('#/new?project=notice-lab')
  })

  it('주소를 넣고 불러오면 그 프로젝트 화면으로 간다', async () => {
    const calls: string[] = []
    let list = [example]
    const api = fakeApi({}, calls, {
      listProjects: async () => list,
      importRepo: async (url) => {
        calls.push(`import:${url}`)
        list = [example, mine]
        return { id: mine.id, created: true, adapter: 'skeleton', adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
      },
      getProject: async () => ({ ...mine, checks: [{ name: 'adapter', ok: false, message: '자동으로 만든 뼈대 그대로입니다' }], adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }),
      getRules: async () => null,
    })
    render(<App api={api} />)
    await userEvent.type(await screen.findByLabelText('GitHub 저장소 주소'), ' https://github.com/acme/order-service ')
    await userEvent.click(screen.getByRole('button', { name: '불러오기' }))
    expect(await screen.findByRole('heading', { name: 'acme/order-service' })).toBeInTheDocument()
    expect(calls).toContain('import:https://github.com/acme/order-service')
    expect(await screen.findByText('자동으로 만든 뼈대 그대로입니다')).toBeInTheDocument()
    const origin = screen.getByRole('heading', { name: 'GitHub 저장소' }).closest('section') as HTMLElement
    expect(within(origin).getByText('/srv/projects/order-service/adapter.json')).toBeInTheDocument()
  })

  it('서버가 AI 초안에서 자동으로 고친 것은 서버가 준 필드로만 보이고, AI의 메모는 흉내 낼 수 없다', async () => {
    const base = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], features: [], exampleInput: { caseId: 'example' }, adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    // AI가 메모 첫머리를 서버가 고친 것처럼 써도 메모로만 보인다
    const note = 'AI 초안에서 자동으로 고친 것: 아무것도 없음\n\n주문 한 건을 만든다'
    const state = { source: 'ai-draft' as const, draftedBy: { tool: 'local', model: 'qwen2.5-coder:1.5b' }, at: '2026-12-21T02:00:00Z', note, serverRepairs: ['단계 "cancel"에 feature CANCEL 붙임'] }
    const draft = { ...base, adapterState: state, checks: [{ name: 'adapter', ok: false, message: 'AI가 쓴 초안입니다' }] }
    go('#/projects/order-service')
    render(<App api={fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => draft, getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }) })} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    const repaired = await within(prep).findByLabelText('서버가 AI 초안에서 자동으로 고친 것')
    expect(within(repaired).getAllByRole('listitem').map((x) => x.textContent)).toEqual(['단계 "cancel"에 feature CANCEL 붙임'])
    expect(within(prep).getByText(/^AI의 메모: AI 초안에서 자동으로 고친 것: 아무것도 없음/)).toBeInTheDocument()
    expect(within(repaired).queryByText(/아무것도 없음/)).not.toBeInTheDocument()
  })

  it('서버가 고친 것이 없으면 그 칸이 없다', async () => {
    const base = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], features: [], exampleInput: { caseId: 'example' }, adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    const draft = { ...base, adapterState: { source: 'ai-draft' as const, draftedBy: { tool: 'local', model: 'm' }, at: null, note: '메모', serverRepairs: [] }, checks: [] }
    go('#/projects/order-service')
    render(<App api={fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => draft, getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }) })} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    expect(await within(prep).findByText('AI의 메모: 메모')).toBeInTheDocument()
    expect(within(prep).queryByLabelText('서버가 AI 초안에서 자동으로 고친 것')).not.toBeInTheDocument()
  })

  it('소스에서 만든 초안은 AI가 썼다고 하지 않고, 승인은 똑같이 받는다', async () => {
    const base = { ...mine, steps: ['create order: POST /api/orders'], observe: ['orders: GET /api/orders'], features: [], exampleInput: { caseId: 'example' }, adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    const draft = { ...base, adapterState: { source: 'ai-draft' as const, draftedBy: { tool: 'source', model: null }, at: null, note: '소스에서 찾은 주소와 필드로 만든 초안입니다.' }, checks: [] }
    go('#/projects/order-service')
    render(<App api={fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => draft, getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }) })} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    expect(await within(prep).findByText('소스에서 만든 초안, 승인 필요')).toBeInTheDocument()
    expect(within(prep).getByText('만든 내용: 소스에서 찾은 주소와 필드로 만든 초안입니다.')).toBeInTheDocument()
    expect(within(prep).queryByText(/AI의 메모/)).not.toBeInTheDocument()
    expect(within(prep).getByRole('button', { name: '연결 파일 승인' })).toBeInTheDocument()
  })

  it('AI가 쓴 연결 파일은 초안으로 표시되고 승인해야 점검 버튼이 열린다', async () => {
    const calls: string[] = []
    const base = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], features: [], exampleInput: { caseId: 'example' }, adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    const draft = { ...base, adapterState: { source: 'ai-draft' as const, draftedBy: { tool: 'claude-code', model: 'test-model' }, at: '2026-12-21T02:00:00Z', note: '주문 한 건을 만든다' }, checks: [{ name: 'adapter', ok: false, message: 'AI가 쓴 초안입니다' }] }
    const approved = { ...base, adapterState: { ...draft.adapterState, source: 'ai-approved' as const }, checks: [{ name: 'adapter', ok: true, message: '연결 파일 정상' }] }
    const rule = { id: 'PRICE_NOT_NEGATIVE', requirement: '주문 금액은 음수가 될 수 없다', readable: 'orders의 각 행에서 price는 0 이상', draftedBy: { tool: 'claude-code', model: 'test-model', inferred: true, basis: '금액은 0 이상이라는 상식' }, createdAt: null, decision: { status: 'adopted' as const, by: null, at: null, note: null, via: null } }
    go('#/projects/order-service')
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => draft,
      getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [rule] }),
      decideAdapter: async (id, d) => {
        calls.push(`adapter:${id}:${d}`)
        return approved
      },
    })
    render(<App api={api} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    expect(within(prep).getByText('AI 초안, 승인 필요')).toBeInTheDocument()
    expect(within(prep).getByText(/Claude Code \(test-model\)가 썼습니다/)).toBeInTheDocument()
    expect(within(prep).getByText(/AI의 메모: 주문 한 건을 만든다/)).toBeInTheDocument()
    expect(within(prep).getByText('create: POST /api/orders')).toBeInTheDocument()
    expect(within(prep).queryByRole('link', { name: '두 브랜치 골라 점검' })).not.toBeInTheDocument()
    expect(screen.getByText(/AI가 코드를 읽고 제안했습니다/)).toBeInTheDocument()
    expect(screen.getByText(/근거: 금액은 0 이상이라는 상식/)).toBeInTheDocument()
    await userEvent.click(within(prep).getByRole('button', { name: '연결 파일 승인' }))
    expect(await within(prep).findByText('AI 초안을 승인함')).toBeInTheDocument()
    expect(calls).toContain('adapter:order-service:adopted')
    expect(within(prep).getByRole('link', { name: '두 브랜치 골라 점검' })).toHaveAttribute('href', '#/new?project=order-service')
  })

  it('연결 파일이 없으면 Claude Code에 맡기는 명령을 보여 준다', async () => {
    go('#/projects/order-service')
    const api = fakeApi({}, [], {
      listProjects: async () => [mine],
      getProject: async () => ({ ...mine, adapterState: { source: 'skeleton' }, checks: [{ name: 'adapter', ok: false, message: '뼈대 그대로' }], adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }),
      getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
    })
    render(<App api={api} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    expect(within(prep).getByText('/mergeguard:setup order-service')).toBeInTheDocument()
    expect(within(prep).getByText('cd /srv/data/repos/order-service && claude')).toBeInTheDocument()
    expect(within(prep).getByText('위의 단계를 마치면 시작할 수 있습니다')).toBeInTheDocument()
  })

  it('AI 없이 화면에서 연결 파일을 쓰고, 틀리면 틀린 곳을 보여 주고, 맞으면 직접 쓴 파일로 점검에 쓴다', async () => {
    go('#/projects/order-service')
    const calls: string[] = []
    const skeleton = { ...mine, adapterState: { source: 'skeleton' as const }, checks: [{ name: 'adapter', ok: false, message: '뼈대 그대로' }], adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    const human = { ...skeleton, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], adapterState: { source: 'human' as const }, checks: [{ name: 'adapter', ok: true, message: '연결 파일 정상' }] }
    let text = '{"schemaVersion": 1, "steps": [], "observe": [{"name": "orders", "path": "/api/orders"}]}'
    let tries = 0
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => skeleton,
      getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
      getAdapter: async () => ({ text, adapterState: { source: tries > 1 ? 'human' : 'skeleton' } }),
      saveAdapter: async (id, adapter) => {
        tries++
        calls.push(`save:${id}:${JSON.stringify(adapter)}`)
        if (tries === 1) throw new ApiError(400, 'INVALID_ADAPTER', '연결 파일이 형식에 맞지 않아 저장하지 않았습니다', ['steps: 요청이 하나 이상 필요하다'])
        text = JSON.stringify(adapter, null, 2)
        return human
      },
    })
    render(<App api={api} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    const box = (await within(prep).findByLabelText('연결 파일 (adapter.json)')) as HTMLTextAreaElement
    expect(box.value).toContain('/api/orders')

    // JSON 문법이 틀리면 서버에 보내지 않는다
    const write = async (v: string) => {
      await userEvent.clear(box)
      await userEvent.click(box)
      await userEvent.paste(v)
    }
    await write('{"steps":')
    await userEvent.click(within(prep).getByRole('button', { name: '저장' }))
    expect(await within(prep).findByText(/JSON 문법이 맞지 않습니다/)).toBeInTheDocument()
    expect(calls.filter((c) => c.startsWith('save:'))).toEqual([])

    // 서버가 거절하면 틀린 곳을 하나씩 보여 준다
    await write('{"schemaVersion":1}')
    await userEvent.click(within(prep).getByRole('button', { name: '저장' }))
    expect(await within(prep).findByText('steps: 요청이 하나 이상 필요하다')).toBeInTheDocument()

    // 맞으면 저장되고 직접 쓴 파일이 되어 점검 버튼이 열린다(규칙은 아직 없어 닫혀 있다)
    await write('{"schemaVersion":1,"steps":[{"name":"create","method":"POST","path":"/api/orders","body":{"price":"$price"}}]}')
    await userEvent.click(within(prep).getByRole('button', { name: '저장' }))
    expect(await within(prep).findByText('직접 쓴 파일')).toBeInTheDocument()
    expect(within(prep).getByText(/저장했습니다/)).toBeInTheDocument()
    expect(calls.at(-1)).toBe('save:order-service:{"schemaVersion":1,"steps":[{"name":"create","method":"POST","path":"/api/orders","body":{"price":"$price"}}]}')
  })

  it('AI 없이 화면에서 한 브랜치로 연결 시험을 하고 실패하면 출력을 보여 준다', async () => {
    go('#/projects/order-service')
    const calls: string[] = []
    const human = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], adapterState: { source: 'human' as const }, checks: [{ name: 'adapter', ok: true, message: '연결 파일 정상' }], adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    let reads = 0
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => human,
      getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
      getAdapter: async () => ({ text: '{}', adapterState: { source: 'human' } }),
      saveAdapter: async () => human,
      getTrial: async () => (reads++ === 0 ? { status: 'idle' } : { status: 'failed', branch: 'feature/point', output: 'create: 500 Internal Server Error' }),
      startTrial: async (id, branch) => {
        calls.push(`trial:${id}:${branch}`)
        return { status: 'running', branch }
      },
    })
    render(<App api={api} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    expect(await within(prep).findByText(/AI는 부르지 않습니다/)).toBeInTheDocument()
    await userEvent.selectOptions(within(prep).getByLabelText('연결 시험 브랜치'), 'feature/point')
    await userEvent.click(within(prep).getByRole('button', { name: '이 브랜치로 연결 시험' }))
    expect(await within(prep).findByText('feature/point에서 시험하는 중')).toBeInTheDocument()
    expect(calls).toContain('trial:order-service:feature/point')
    expect(await within(prep).findByText('feature/point에서 연결 시험 실패', {}, { timeout: 4000 })).toBeInTheDocument()
    expect(within(prep).getByText('create: 500 Internal Server Error')).toBeInTheDocument()
  })

  it('규칙이 없으면 준비 단계에서 아래의 규칙 양식으로 바로 옮겨 간다', async () => {
    go('#/projects/order-service')
    const human = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], adapterState: { source: 'human' as const }, checks: [{ name: 'adapter', ok: true, message: '연결 파일 정상' }], adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    const api = fakeApi({}, [], {
      listProjects: async () => [mine],
      getProject: async () => human,
      getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
      draftRule: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
    })
    render(<App api={api} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    const fold = (await screen.findByLabelText('지켜야 할 것')).closest('details') as HTMLDetailsElement
    fold.open = false
    await userEvent.click(within(prep).getByRole('link', { name: '양식으로 규칙 쓰러 가기' }))
    expect(fold.open).toBe(true)
    expect(screen.getByLabelText('지켜야 할 것')).toHaveFocus()
  })

  it('AI 없이 양식으로 규칙을 넣으면 초안이 되고, 문장을 읽고 승인한다', async () => {
    go('#/projects/order-service')
    const calls: string[] = []
    const human = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], adapterState: { source: 'human' as const }, checks: [{ name: 'adapter', ok: true, message: '연결 파일 정상' }], adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    const drafted = { id: 'RULE_1', requirement: '결제 금액은 음수가 될 수 없다', readable: 'orders의 각 행에서 payable은(는) 0 이상이어야 한다', draftedBy: { tool: 'screen', model: null }, createdAt: null, decision: { status: 'pending' as const, by: null, at: null, note: null, via: null } }
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => human,
      getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
      draftRule: async (id, requirement, rule) => {
        calls.push(`rule:${id}:${requirement}:${JSON.stringify(rule)}`)
        if (calls.filter((c) => c.startsWith('rule:')).length === 1) throw new ApiError(400, 'INVALID_RULE', '규칙 초안이 형식에 맞지 않습니다', ['field: 필드 이름 형식이 아니다'])
        return { projectId: mine.id, editable: true, ruleVersion: null, rules: [drafted] }
      },
    })
    render(<App api={api} />)
    const section = (await screen.findByRole('heading', { name: '지켜야 할 규칙' })).closest('section') as HTMLElement
    await userEvent.type(await within(section).findByLabelText('지켜야 할 것'), '결제 금액은 음수가 될 수 없다')
    await userEvent.type(within(section).getByLabelText('행을 구분하는 필드'), 'id')
    // 처음에는 필드를 비워 서버가 거절한 이유를 보여 준다
    await userEvent.click(within(section).getByRole('button', { name: '규칙 초안 넣기' }))
    expect(await within(section).findByText('field: 필드 이름 형식이 아니다')).toBeInTheDocument()
    await userEvent.type(within(section).getByLabelText('확인할 필드'), 'payable')
    await userEvent.type(within(section).getByLabelText('비교할 값'), '0')
    await userEvent.click(within(section).getByRole('button', { name: '규칙 초안 넣기' }))
    expect(await within(section).findByText('검사 방법: orders의 각 행에서 payable은(는) 0 이상이어야 한다')).toBeInTheDocument()
    expect(within(section).getByText(/RULE_1를 넣었습니다/)).toBeInTheDocument()
    expect(calls.at(-1)).toBe('rule:order-service:결제 금액은 음수가 될 수 없다:{"id":"RULE_1","title":"결제 금액은 음수가 될 수 없다","type":"each","table":"orders","subject":["id"],"field":"payable","op":">=","right":0}')
    expect(within(section).getByText(/직접 작성\(화면에서 넣음\)/)).toBeInTheDocument()
  })

  it('AI를 연결했으면 화면에서 바로 준비를 맡기고, 끝나면 초안을 사람이 승인하게 한다', async () => {
    go('#/projects/order-service')
    const calls: string[] = []
    const skeleton = { ...mine, adapterState: { source: 'skeleton' as const }, checks: [{ name: 'adapter', ok: false, message: '뼈대 그대로' }], adapterFile: '/srv/projects/order-service/adapter.json', repoDir: '/srv/data/repos/order-service' }
    const draft = { ...skeleton, steps: ['order: POST /api/orders'], observe: ['orders: GET /api/orders'], adapterState: { source: 'ai-draft' as const, draftedBy: { tool: 'openrouter', model: 'some-model' }, at: '2026-12-21T06:00:00Z', note: '쿠폰과 포인트를 같은 주문에 쓴다' } }
    let done = false
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => (done ? draft : skeleton),
      getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
      getAi: async () => ({ connected: true, provider: 'openrouter', title: 'OpenRouter', model: 'some-model', providers: [] }),
      getSetup: async () => ({ status: 'idle' }),
      startSetup: async (id, a, b, requirement) => {
        calls.push(`setup:${id}:${a}:${b}:${requirement ?? ''}`)
        done = true
        return {
          status: 'done',
          a,
          b,
          trialPassed: true,
          filesSent: 4,
          filesNotSent: 1,
          aiCalls: 2,
          trials: [
            { branch: a, ok: true, output: '결과: 연결이 동작합니다.' },
            { branch: b, ok: true, output: '결과: 연결이 동작합니다.' },
          ],
          rules: [
            { id: 'PAYABLE_NOT_NEGATIVE', readable: 'orders의 각 행에서 payable은 0 이상', status: 'pending' },
            { id: 'NO_SUCH_TABLE', status: 'refused', reason: 'table: 연결 파일에 없는 표' },
          ],
        }
      },
    })
    render(<App api={api} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    // 무엇이 어디로 나가는지와 실제로 빌드해 띄운다는 것을 누르기 전에 알린다. Claude Code에 맡기는 길도 그대로 있다.
    expect(await within(prep).findByText(/소스 일부.*연결한 AI\(OpenRouter, some-model\)에 보내고.*실제로 빌드해 띄워 봅니다/)).toBeInTheDocument()
    // 버튼 바로 위에서: AI를 몇 번까지 부르는지와 요금, 읽기 전의 초안으로 앱을 띄운다는 것
    const know = within(prep).getByRole('list', { name: '누르기 전에 알아 둘 것' })
    expect(within(know).getByText(/연결한 AI를 최대 4번 부릅니다.*유료 서비스면 그만큼 요금이 나갈 수 있습니다/)).toBeInTheDocument()
    expect(within(know).getByText(/사람이 읽기 전의 초안으로 이 저장소의 앱을 이 PC에서 실제로 빌드해 띄웁니다/)).toBeInTheDocument()
    expect(within(prep).getByText('/mergeguard:setup order-service')).toBeInTheDocument()
    expect(within(prep).getByLabelText('자동 준비 브랜치 A')).toHaveValue('feature/coupon')
    expect(within(prep).getByLabelText('자동 준비 브랜치 B')).toHaveValue('feature/point')
    await userEvent.type(within(prep).getByPlaceholderText(/결제 금액은 음수가/), '결제 금액은 음수가 되면 안 된다')
    await userEvent.click(within(prep).getByRole('button', { name: 'AI에게 준비 맡기기' }))
    expect(calls).toContain('setup:order-service:feature/coupon:feature/point:결제 금액은 음수가 되면 안 된다')
    // 끝나면 초안이 올라오고, 시험 결과와 넣지 못한 규칙 후보를 보여 준다. 승인은 사람이 누른다.
    expect(await within(prep).findByText('AI 초안, 승인 필요')).toBeInTheDocument()
    expect(within(prep).getByText('연결 시험 통과')).toBeInTheDocument()
    expect(within(prep).getByText(/AI에 보낸 소스 파일 4개, 보내지 않은 파일 1개, AI 호출 2번/)).toBeInTheDocument()
    expect(within(prep).getByText(/NO_SUCH_TABLE.*넣지 않았습니다/)).toBeInTheDocument()
    expect(within(prep).getByRole('button', { name: '연결 파일 승인' })).toBeInTheDocument()
    expect(calls.filter((c) => c.startsWith('adapter:'))).toEqual([])
  })

  it('AI를 연결하지 않았으면 연결하러 가는 길을 보여 주고 맡기는 버튼은 없다', async () => {
    go('#/projects/order-service')
    const api = fakeApi({}, [], {
      listProjects: async () => [mine],
      getProject: async () => ({ ...mine, adapterState: { source: 'skeleton' }, checks: [{ name: 'adapter', ok: false, message: '뼈대 그대로' }] }),
      getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
      getAi: async () => ({ connected: false, providers: [] }),
      getSetup: async () => ({ status: 'idle' }),
      startSetup: async () => Promise.reject(new Error('x')),
    })
    render(<App api={api} />)
    const prep = (await screen.findByRole('heading', { name: '점검 준비' })).closest('section') as HTMLElement
    expect(await within(prep).findByRole('link', { name: 'AI 연결하기' })).toHaveAttribute('href', '#/settings')
    expect(within(prep).queryByRole('button', { name: 'AI에게 준비 맡기기' })).not.toBeInTheDocument()
    expect(within(prep).getByText('/mergeguard:setup order-service')).toBeInTheDocument()
  })

  it('받지 못하면 서버가 말한 이유를 보여 주고 첫 화면에 남는다', async () => {
    const api = fakeApi({}, [], { listProjects: async () => [example], importRepo: async () => Promise.reject(new ApiError(502, 'IMPORT', '저장소를 받지 못했습니다. 주소가 틀렸거나 비공개 저장소입니다')) })
    render(<App api={api} />)
    await userEvent.type(await screen.findByLabelText('GitHub 저장소 주소'), 'https://github.com/acme/none')
    await userEvent.click(screen.getByRole('button', { name: '불러오기' }))
    expect(await screen.findByText(/주소가 틀렸거나 비공개 저장소입니다/)).toBeInTheDocument()
    expect(screen.getByLabelText('GitHub 저장소 주소')).toHaveValue('https://github.com/acme/none')
  })

  it('점검 시작 화면은 내 저장소가 없으면 예제를 대신 고르지 않는다', async () => {
    go('#/new')
    render(<App api={fakeApi({}, [], { listProjects: async () => [example] })} />)
    expect(await screen.findByText('아직 불러온 저장소가 없습니다')).toBeInTheDocument()
    expect(screen.queryByLabelText('프로젝트')).not.toBeInTheDocument()
    // 프로젝트가 없는데 "이 프로젝트에는 공개 예시가 없습니다"라고 하지 않는다
    expect(screen.queryByText(/공개 예시가 없습니다/)).not.toBeInTheDocument()
  })
})
