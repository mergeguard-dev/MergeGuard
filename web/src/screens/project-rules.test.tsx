import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import type { Project, ProjectRule, RuleSet } from '../api/types'
import { fakeApi } from '../test/fakeApi'
import { ruleToForm } from './ProjectRules'

const mine: Project = { id: 'order-service', domain: 'custom', title: 'acme/order-service', branches: ['feature/coupon', 'feature/point', 'main'], available: true, example: false, origin: 'https://github.com/acme/order-service' }
const human = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], adapterState: { source: 'human' as const }, checks: [{ name: 'adapter', ok: true, message: '연결 파일 정상' }] }
const decided = (status: 'adopted' | 'rejected' | 'pending') => ({ status, by: status === 'pending' ? null : '김수빈', at: null, note: null, via: status === 'pending' ? null : ('web' as const) })
const typo: ProjectRule = {
  id: 'STOCK_NOT_NEGATIVE',
  requirement: '재고는 음수가 될 수 없다',
  readable: 'orders의 각 행에서 stok은(는) 0 이상이어야 한다',
  draftedBy: { tool: 'screen', model: null },
  createdAt: '2026-12-22T03:00:00Z',
  decision: decided('adopted'),
  rule: { id: 'STOCK_NOT_NEGATIVE', title: '재고는 음수가 될 수 없다', type: 'each', table: 'orders', subject: ['id'], field: 'stok', op: '>=', right: 0 },
}
const set = (rules: ProjectRule[]): RuleSet => ({ projectId: mine.id, editable: true, ruleVersion: rules.some((r) => r.decision.status === 'adopted') ? 'custom:x@1' : null, rules })

describe('승인하거나 거절한 규칙을 되돌리고 고치고 지운다', () => {
  beforeEach(() => {
    window.location.hash = '#/projects/order-service'
  })

  it('승인한 규칙의 승인을 취소하면 초안으로 돌아가고 지난 기록이 보인다', async () => {
    const calls: string[] = []
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => human,
      getRules: async () => set([typo]),
      decideRule: async (_p, rid, d) => {
        calls.push(`decide:${rid}:${d}`)
        return set([{ ...typo, decision: decided('pending'), history: [{ event: 'reopened', at: '2026-12-22T03:10:00Z', decision: decided('adopted'), readable: typo.readable }] }])
      },
    })
    render(<App api={api} />)
    const row = await screen.findByRole('article', { name: '규칙 STOCK_NOT_NEGATIVE' })
    expect(within(row).queryByRole('button', { name: '규칙 승인' })).not.toBeInTheDocument()
    await userEvent.click(within(row).getByRole('button', { name: '승인 취소' }))
    expect(calls).toContain('decide:STOCK_NOT_NEGATIVE:pending')
    const after = await screen.findByRole('article', { name: '규칙 STOCK_NOT_NEGATIVE' })
    expect(await within(after).findByRole('button', { name: '규칙 승인' })).toBeInTheDocument()
    expect(within(after).getByText('지난 기록 1건')).toBeInTheDocument()
    expect(within(after).getByText(/결정을 취소함. 그 전 상태: 승인 \(김수빈\)/)).toBeInTheDocument()
  })

  it('거절한 규칙에는 거절 취소가 나온다', async () => {
    const api = fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => human, getRules: async () => set([{ ...typo, decision: decided('rejected') }]) })
    render(<App api={api} />)
    const row = await screen.findByRole('article', { name: '규칙 STOCK_NOT_NEGATIVE' })
    expect(within(row).getByRole('button', { name: '거절 취소' })).toBeInTheDocument()
  })

  it('고치기를 누르면 양식에 그 규칙이 채워지고, 다시 넣으면 같은 id의 초안으로 바뀐다', async () => {
    const calls: string[] = []
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => human,
      getRules: async () => set([typo]),
      draftRule: async (id, requirement, rule, replace) => {
        calls.push(`rule:${id}:${requirement}:${JSON.stringify(rule)}:${replace}`)
        return set([{ ...typo, readable: 'orders의 각 행에서 stock은(는) 0 이상이어야 한다', decision: decided('pending'), rule }])
      },
    })
    render(<App api={api} />)
    const section = (await screen.findByRole('heading', { name: '지켜야 할 규칙' })).closest('section') as HTMLElement
    const row = await within(section).findByRole('article', { name: '규칙 STOCK_NOT_NEGATIVE' })
    await userEvent.click(within(row).getByRole('button', { name: '고치기' }))
    expect(await within(section).findByText('규칙 STOCK_NOT_NEGATIVE 고치기')).toBeInTheDocument()
    expect(within(section).getByText(/승인했던 규칙이라 다시 읽고 승인하기 전까지는 판정에 쓰이지 않습니다/)).toBeInTheDocument()
    expect(within(section).getByLabelText('지켜야 할 것')).toHaveValue('재고는 음수가 될 수 없다')
    expect(within(section).getByLabelText('규칙 id')).toBeDisabled()
    expect(within(section).getByLabelText('규칙 id')).toHaveValue('STOCK_NOT_NEGATIVE')
    expect(within(section).getByLabelText('비교할 값')).toHaveValue('0')
    const field = within(section).getByLabelText('확인할 필드')
    expect(field).toHaveValue('stok')
    await userEvent.clear(field)
    await userEvent.type(field, 'stock')
    await userEvent.click(within(section).getByRole('button', { name: '고친 규칙 다시 넣기' }))
    expect(calls.at(-1)).toBe('rule:order-service:재고는 음수가 될 수 없다:{"id":"STOCK_NOT_NEGATIVE","title":"재고는 음수가 될 수 없다","type":"each","table":"orders","subject":["id"],"field":"stock","op":">=","right":0}:true')
    expect(await within(section).findByText(/stock은\(는\) 0 이상이어야 한다/)).toBeInTheDocument()
    // 고치기가 끝나면 양식은 새 규칙 쓰기로 돌아간다
    expect(await within(section).findByText('양식으로 규칙 쓰기')).toBeInTheDocument()
    expect(within(section).getByLabelText('규칙 id')).not.toBeDisabled()
  })

  it('요청이 성공해야 함 규칙은 표 대신 연결 파일의 요청을 고른다', async () => {
    const calls: string[] = []
    const steps = ['로그인: POST /api/login', '지표 조회: POST /api/metrics (METRICS 기능이 켜진 버전만)']
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => ({ ...human, steps }),
      getRules: async () => set([]),
      draftRule: async (_id, requirement, rule) => {
        calls.push(`${requirement}:${JSON.stringify(rule)}`)
        return set([])
      },
    })
    render(<App api={api} />)
    await userEvent.type(await screen.findByLabelText('지켜야 할 것'), '읽기 전용 사용자도 지표를 조회할 수 있다')
    await userEvent.selectOptions(screen.getByLabelText('규칙 종류'), 'succeeds')
    expect(screen.queryByLabelText('볼 표')).not.toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('성공해야 할 요청'), '지표 조회')
    await userEvent.click(screen.getByRole('button', { name: '규칙 초안 넣기' }))
    expect(calls.at(-1)).toBe('읽기 전용 사용자도 지표를 조회할 수 있다:{"id":"RULE_1","title":"읽기 전용 사용자도 지표를 조회할 수 있다","type":"succeeds","step":"지표 조회"}')
    expect(ruleToForm({ type: 'succeeds', step: '지표 조회' })).toMatchObject({ kind: 'succeeds', f: { step: '지표 조회' } })
  })

  it('볼 행의 조건을 더하면 규칙에 where로 들어간다', async () => {
    const calls: string[] = []
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => human,
      getRules: async () => set([]),
      draftRule: async (_id, _requirement, rule) => {
        calls.push(JSON.stringify(rule))
        return set([])
      },
    })
    render(<App api={api} />)
    await userEvent.type(await screen.findByLabelText('지켜야 할 것'), '결제된 주문의 금액은 0 이상')
    await userEvent.type(screen.getByLabelText('행을 구분하는 필드'), 'id')
    await userEvent.type(screen.getByLabelText('확인할 필드'), 'payable')
    await userEvent.type(screen.getByLabelText('비교할 값'), '0')
    await userEvent.click(screen.getByRole('button', { name: '조건 더하기' }))
    await userEvent.type(screen.getByLabelText('조건 1의 필드'), 'status')
    await userEvent.type(screen.getByLabelText('조건 1의 값'), 'PAID')
    await userEvent.click(screen.getByRole('button', { name: '조건 더하기' }))
    await userEvent.type(screen.getByLabelText('조건 2의 필드'), 'cancelledAt')
    await userEvent.type(screen.getByLabelText('조건 2의 값'), 'null')
    // 같은 행의 다른 필드와 견주는 조건
    await userEvent.click(screen.getByRole('button', { name: '조건 더하기' }))
    await userEvent.type(screen.getByLabelText('조건 3의 필드'), 'paid')
    await userEvent.selectOptions(screen.getByLabelText('조건 3의 비교'), '<')
    await userEvent.selectOptions(screen.getByLabelText('조건 3에서 견줄 것'), 'field')
    await userEvent.type(screen.getByLabelText('조건 3의 값'), 'total')
    // 필드를 비운 조건은 넣지 않는다
    await userEvent.click(screen.getByRole('button', { name: '조건 더하기' }))
    await userEvent.click(screen.getByRole('button', { name: '규칙 초안 넣기' }))
    expect(JSON.parse(calls.at(-1)!)).toEqual({
      id: 'RULE_1',
      title: '결제된 주문의 금액은 0 이상',
      type: 'each',
      table: 'orders',
      subject: ['id'],
      field: 'payable',
      op: '>=',
      right: 0,
      where: [
        { field: 'status', op: '==', value: 'PAID' },
        { field: 'cancelledAt', op: '==', value: null },
        { field: 'paid', op: '<', value: { field: 'total' } },
      ],
    })
    // 조건이 없으면 where를 넣지 않는다(기존 규칙과 같은 모양)
    await userEvent.type(screen.getByLabelText('지켜야 할 것'), '금액은 0 이상')
    await userEvent.click(screen.getByRole('button', { name: '규칙 초안 넣기' }))
    expect(JSON.parse(calls.at(-1)!)).not.toHaveProperty('where')
  })

  it('두 표 비교 규칙은 견줄 표와 더할 값을 받는다', async () => {
    const calls: string[] = []
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => ({ ...human, observe: ['orderItems: GET /api/items', 'products: GET /api/products'] }),
      getRules: async () => set([]),
      draftRule: async (_id, _requirement, rule) => {
        calls.push(JSON.stringify(rule))
        return set([])
      },
    })
    render(<App api={api} />)
    await userEvent.type(await screen.findByLabelText('지켜야 할 것'), '주문 수량의 합은 재고 이하')
    await userEvent.selectOptions(screen.getByLabelText('규칙 종류'), 'compare')
    await userEvent.type(screen.getByLabelText('묶을 필드'), 'productId')
    await userEvent.selectOptions(screen.getByLabelText('셀 것'), 'sum')
    await userEvent.type(screen.getByLabelText('더할 필드'), 'quantity')
    await userEvent.selectOptions(screen.getByLabelText('조건'), '<=')
    await userEvent.selectOptions(screen.getByLabelText('견줄 표'), 'products')
    await userEvent.type(screen.getByLabelText('견줄 표에서 대상을 가리키는 필드'), 'id')
    await userEvent.selectOptions(screen.getByLabelText('견줄 표에서 셀 것'), 'sum')
    await userEvent.type(screen.getByLabelText('견줄 표에서 볼 필드'), 'stock')
    await userEvent.click(screen.getByRole('button', { name: '규칙 초안 넣기' }))
    const plain = {
      id: 'RULE_1',
      title: '주문 수량의 합은 재고 이하',
      type: 'compare',
      table: 'orderItems',
      by: ['productId'],
      aggregate: 'sum',
      field: 'quantity',
      op: '<=',
      other: { table: 'products', by: ['id'], aggregate: 'sum', field: 'stock' },
    }
    expect(JSON.parse(calls.at(-1)!)).toEqual(plain)
    await userEvent.type(screen.getByLabelText('지켜야 할 것'), '주문 수량과 재고를 더하면 입고량')
    await userEvent.click(screen.getByLabelText('왼쪽에 더할 값 쓰기'))
    await userEvent.type(screen.getByLabelText('더할 표에서 대상을 가리키는 필드'), 'id')
    await userEvent.click(screen.getByRole('button', { name: '규칙 초안 넣기' }))
    expect(JSON.parse(calls.at(-1)!)).toEqual({ ...plain, title: '주문 수량과 재고를 더하면 입고량', plus: { table: 'products', by: ['id'], aggregate: 'count' } })
    // 다른 표 대신 입력 값과 견준다
    await userEvent.type(screen.getByLabelText('지켜야 할 것'), '주문 수량과 재고를 더하면 입력한 입고량')
    await userEvent.selectOptions(screen.getByLabelText('견줄 값'), 'value')
    expect(screen.queryByLabelText('견줄 표')).not.toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('비교할 값'), '$stock')
    await userEvent.click(screen.getByRole('button', { name: '규칙 초안 넣기' }))
    const withInput = JSON.parse(calls.at(-1)!)
    expect(withInput).toMatchObject({ right: '$stock', plus: { table: 'products' } })
    expect(withInput).not.toHaveProperty('other')
    expect(ruleToForm(withInput)?.f).toMatchObject({ otherKind: 'value', right: '$stock', plusTable: 'products' })
    // 최댓값을 고르면 볼 필드를 받는다
    await userEvent.type(screen.getByLabelText('지켜야 할 것'), '가장 큰 주문 수량은 입력한 한도 이하')
    await userEvent.selectOptions(screen.getByLabelText('셀 것'), 'max')
    await userEvent.click(screen.getByRole('button', { name: '규칙 초안 넣기' }))
    expect(JSON.parse(calls.at(-1)!)).toMatchObject({ aggregate: 'max', field: 'quantity' })
  })

  it('지우기는 한 번 더 확인하고, 그만두면 지우지 않는다', async () => {
    const calls: string[] = []
    const api = fakeApi({}, calls, {
      listProjects: async () => [mine],
      getProject: async () => human,
      getRules: async () => set([typo]),
      removeRule: async (_p, rid) => {
        calls.push(`remove:${rid}`)
        return set([])
      },
    })
    render(<App api={api} />)
    const row = await screen.findByRole('article', { name: '규칙 STOCK_NOT_NEGATIVE' })
    await userEvent.click(within(row).getByRole('button', { name: '지우기' }))
    expect(within(row).getByText('지우면 이 규칙은 판정에서 빠집니다. 지울까요?')).toBeInTheDocument()
    await userEvent.click(within(row).getByRole('button', { name: '그만두기' }))
    expect(calls).toEqual([])
    await userEvent.click(within(row).getByRole('button', { name: '지우기' }))
    await userEvent.click(within(row).getByRole('button', { name: '지우기 확인' }))
    expect(calls).toEqual(['remove:STOCK_NOT_NEGATIVE'])
    expect(await screen.findByText('아직 규칙 초안이 없습니다')).toBeInTheDocument()
  })

  it('지우기를 지원하지 않는 예전 서버에서는 지우기 단추가 없다', async () => {
    const api = fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => human, getRules: async () => set([typo]) })
    render(<App api={api} />)
    const row = await screen.findByRole('article', { name: '규칙 STOCK_NOT_NEGATIVE' })
    expect(within(row).queryByRole('button', { name: '지우기' })).not.toBeInTheDocument()
    expect(within(row).queryByRole('button', { name: '고치기' })).not.toBeInTheDocument()
  })
})

describe('연결 시험에서 본 표와 필드', () => {
  beforeEach(() => {
    window.location.hash = '#/projects/order-service'
  })
  const passed = {
    status: 'passed' as const,
    branch: 'feature/coupon',
    output: '결과: 연결이 동작합니다.',
    observed: [
      { table: 'orders', count: 5, fields: ['id', 'stock'], rows: [{ id: 'o1', stock: 3 }, { id: 'o2', stock: 0 }] },
      { table: 'empty', count: 0, fields: [], rows: [] },
    ],
  }

  it('통과한 연결 시험의 관측한 행을 표로 보여 준다', async () => {
    const api = fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => human, getRules: async () => set([]), getTrial: async () => passed, startTrial: async () => passed })
    render(<App api={api} />)
    const table = await screen.findByRole('table', { name: 'orders 표의 관측한 행' })
    expect(within(table).getAllByRole('columnheader').map((h) => h.textContent)).toEqual(['id', 'stock'])
    expect(within(table).getAllByRole('row')).toHaveLength(3)
    expect(screen.getByText('5행, 앞의 2행')).toBeInTheDocument()
    expect(screen.getByText(/예시 입력으로는 이 표에 아무것도 생기지 않았습니다/)).toBeInTheDocument()
  })

  it('규칙 양식은 관측한 필드를 알려 주고, 없는 필드를 적으면 넣기 전에 알린다', async () => {
    const api = fakeApi({}, [], {
      listProjects: async () => [mine],
      getProject: async () => human,
      getRules: async () => set([]),
      getTrial: async () => passed,
      startTrial: async () => passed,
      draftRule: async () => set([]),
    })
    render(<App api={api} />)
    const section = (await screen.findByRole('heading', { name: '지켜야 할 규칙' })).closest('section') as HTMLElement
    expect(await within(section).findByText('연결 시험(feature/coupon)에서 본 필드: id, stock')).toBeInTheDocument()
    await userEvent.type(within(section).getByLabelText('행을 구분하는 필드'), 'id')
    await userEvent.type(within(section).getByLabelText('확인할 필드'), 'stok')
    expect(within(section).getByRole('alert')).toHaveTextContent('orders 표에는 stok 필드가 없습니다. 있는 필드: id, stock.')
    await userEvent.clear(within(section).getByLabelText('확인할 필드'))
    await userEvent.type(within(section).getByLabelText('확인할 필드'), 'stock')
    expect(within(section).queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('준비가 안 된 프로젝트의 점검 단추', () => {
  beforeEach(() => {
    window.location.hash = '#/projects/order-service'
  })
  it('승인한 규칙이 없으면 꺼 두고 이유를 적는다. 승인한 규칙이 있으면 켠다', async () => {
    const first = render(<App api={fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => human, getRules: async () => set([]) })} />)
    expect(await screen.findByRole('button', { name: '병합 전 점검' })).toBeDisabled()
    expect(screen.getByText('아래 2단계에서 규칙을 하나 이상 승인해야 합니다')).toBeInTheDocument()
    first.unmount()
    render(<App api={fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => human, getRules: async () => set([typo]) })} />)
    await screen.findByRole('link', { name: '두 브랜치 골라 점검' })
    expect(screen.getAllByRole('link', { name: '병합 전 점검' }).map((l) => l.getAttribute('href'))).toContain('#/new?project=order-service')
    expect(screen.queryByRole('button', { name: '병합 전 점검' })).not.toBeInTheDocument()
  })
})

describe('규칙 내용을 양식의 칸으로 되돌리기', () => {
  it('종류마다 칸을 채운다', () => {
    expect(ruleToForm({ type: 'group', table: 't', by: ['roomId', 'day'], aggregate: 'sum', field: 'amount', op: '<=', right: '$limit' })).toEqual({
      kind: 'group',
      table: 't',
      f: { op: '<=', aggregate: 'sum', field: 'amount', by: 'roomId, day', right: '$limit' },
      conds: [],
    })
    expect(ruleToForm({ type: 'noOverlap', table: 'b', by: ['roomId'], subject: ['id'], start: 's', end: 'e' })?.f).toMatchObject({ by: 'roomId', subject: 'id', start: 's', end: 'e' })
  })
  it('행 조건과 두 표 비교도 칸으로 되돌린다', () => {
    expect(
      ruleToForm({ type: 'unique', table: 't', by: ['id'], where: [{ field: 'status', op: '==', value: 'PAID' }, { field: 'n', op: '>', value: 3 }, { field: 'gone', op: '!=', value: null }, { field: 'on', op: '==', value: true }] })?.conds,
    ).toEqual([
      { field: 'status', op: '==', value: 'PAID' },
      { field: 'n', op: '>', value: '3' },
      { field: 'gone', op: '!=', value: 'null' },
      { field: 'on', op: '==', value: 'true' },
    ])
    expect(ruleToForm({ type: 'unique', table: 't', by: ['id'], where: [{ field: 'paid', op: '<', value: { field: 'total' } }] })?.conds).toEqual([{ field: 'paid', op: '<', value: 'total', byField: true }])
    const other = { table: 'products', by: ['id'], aggregate: 'sum', field: 'stock' }
    expect(ruleToForm({ type: 'compare', table: 'items', by: ['productId'], aggregate: 'sum', field: 'qty', op: '<=', other, plus: { table: 'products', by: ['id'], aggregate: 'count' } })?.f).toMatchObject({
      by: 'productId',
      aggregate: 'sum',
      field: 'qty',
      op: '<=',
      otherTable: 'products',
      otherBy: 'id',
      otherAggregate: 'sum',
      otherField: 'stock',
      plusTable: 'products',
      plusAggregate: 'count',
    })
  })
  it('양식으로 다시 적으면 값이 달라지는 규칙은 고칠 수 없다', () => {
    // 글자 "3"은 양식에서 숫자 3이 된다. 다른 표에 붙은 조건은 양식에 칸이 없다
    expect(ruleToForm({ type: 'unique', table: 't', by: ['id'], where: [{ field: 'code', op: '==', value: '3' }] })).toBeNull()
    expect(ruleToForm({ type: 'compare', table: 'a', aggregate: 'count', op: '==', other: { table: 'b', aggregate: 'count', where: [{ field: 'x', op: '==', value: 1 }] } })).toBeNull()
  })
  it('양식이 모르는 종류는 고칠 수 없다', () => {
    expect(ruleToForm({ type: 'custom-script' })).toBeNull()
    expect(ruleToForm(null)).toBeNull()
  })
})
