import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import type { Project } from '../api/types'
import type { AdapterScanResult } from '../model/adapterForm'
import { fakeApi } from '../test/fakeApi'

const mine: Project = { id: 'stockroom', domain: 'custom', title: 'acme/stockroom', branches: ['feature/cancel', 'feature/confirm', 'main'], available: true, example: false, origin: 'https://github.com/acme/stockroom' }
const skeleton = { ...mine, adapterState: { source: 'skeleton' as const }, checks: [{ name: 'adapter', ok: false, message: '뼈대 그대로' }] }
const human = { ...mine, steps: ['post_products: POST /api/products'], observe: ['products: GET /api/products'], adapterState: { source: 'human' as const }, checks: [{ name: 'adapter', ok: true, message: '연결 파일 정상' }] }
const scan: AdapterScanResult = {
  branches: ['feature/cancel', 'feature/confirm', 'main'],
  truncated: false,
  endpoints: [
    { method: 'GET', path: '/api/products', file: 'src/main/java/shop/ProductController.java', branches: ['feature/cancel', 'feature/confirm', 'main'], body: [], feature: null },
    { method: 'POST', path: '/api/products', file: 'src/main/java/shop/ProductController.java', branches: ['feature/cancel', 'feature/confirm', 'main'], body: [{ name: 'id', kind: 'string' }, { name: 'stock', kind: 'integer' }], feature: null },
    { method: 'POST', path: '/api/products/{id}/cancel', file: 'src/main/java/shop/ProductController.java', branches: ['feature/cancel'], body: [{ name: 'quantity', kind: 'integer' }], feature: { whenFile: 'src/main/java/shop/ProductController.java', whenText: '/{id}/cancel' } },
  ],
}

function setup(text: string, withScan = true) {
  const saved: unknown[] = []
  let now = text
  const api = fakeApi({}, [], {
    listProjects: async () => [mine],
    getProject: async () => (saved.length > 0 ? human : skeleton),
    getRules: async () => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [] }),
    getAdapter: async () => ({ text: now, adapterState: { source: saved.length > 0 ? 'human' : 'skeleton' } }),
    ...(withScan ? { scanAdapter: async () => scan } : {}),
    saveAdapter: async (_id, adapter) => {
      saved.push(adapter)
      now = JSON.stringify(adapter, null, 2)
      return human
    },
  })
  render(<App api={api} />)
  return saved
}

describe('AI 없이 양식으로 연결 파일 쓰기', () => {
  beforeEach(() => {
    window.location.hash = '#/projects/stockroom'
  })

  it('찾은 주소를 골라 넣으면 본문, 입력 값, 기능 구분이 채워지고 그대로 저장된다', async () => {
    const saved = setup('{"schemaVersion": 1, "steps": [], "observe": [], "inputSchema": {"type": "object"}, "exampleInput": {"caseId": "example", "domain": "custom", "values": {}}}')
    const found = await screen.findByRole('region', { name: '저장소에서 찾은 주소' })
    expect(within(found).getByText(/feature\/cancel에만 있음, 본문 quantity/)).toBeInTheDocument()
    expect(screen.getByRole('list', { name: '저장하기 전에 채울 것' })).toHaveTextContent('보낼 요청이 하나 이상 있어야 합니다.')

    await userEvent.click(within(found).getByRole('button', { name: 'POST /api/products 요청으로 넣기' }))
    await userEvent.click(within(found).getByRole('button', { name: 'POST /api/products/{id}/cancel 요청으로 넣기' }))
    await userEvent.click(within(found).getByRole('button', { name: 'GET /api/products 읽을 표로 넣기' }))
    expect(within(found).getAllByText('넣음')).toHaveLength(3)
    expect(screen.queryByRole('list', { name: '저장하기 전에 채울 것' })).not.toBeInTheDocument()

    // 본문 칸은 요청 타입의 필드로, 값은 같은 이름의 입력으로 이어진다
    expect(screen.getByLabelText('요청 1 본문 2 이름')).toHaveValue('stock')
    expect(screen.getByLabelText('요청 1 본문 2 값')).toHaveValue('$stock')
    expect(screen.getByLabelText('요청 2 있는 버전')).toHaveValue('CANCEL')
    expect(screen.getByLabelText('기능 1 글자')).toHaveValue('/{id}/cancel')

    // 예시 값을 고친다. 종류에 맞지 않으면 알려 주고 넣지 않는다
    const stock = screen.getByLabelText('입력 값 stock 예시')
    await userEvent.clear(stock)
    await userEvent.type(stock, '5개')
    expect(screen.getByText('정수를 적습니다')).toBeInTheDocument()
    await userEvent.clear(stock)
    await userEvent.type(stock, '5')
    await userEvent.type(screen.getByLabelText('요청 2 거절로 받아들일 응답'), '409')

    await userEvent.click(screen.getByRole('button', { name: '저장' }))
    expect(await screen.findByText('저장했습니다. 직접 쓴 파일로 점검에 씁니다.')).toBeInTheDocument()
    expect(saved[0]).toEqual({
      schemaVersion: 1,
      steps: [
        { name: 'post_products', method: 'POST', path: '/api/products', body: { id: '$productId', stock: '$stock' } },
        { name: 'post_cancel', method: 'POST', path: '/api/products/{productId}/cancel', body: { quantity: '$quantity' }, feature: 'CANCEL', accept: [409] },
      ],
      observe: [{ name: 'products', path: '/api/products' }],
      inputSchema: { type: 'object', required: ['productId', 'stock', 'quantity'], additionalProperties: false, properties: { productId: { type: 'string' }, stock: { type: 'integer' }, quantity: { type: 'integer' } } },
      exampleInput: { caseId: 'example', domain: 'custom', values: { productId: '1', stock: 5, quantity: 1 } },
      features: [{ name: 'CANCEL', whenFile: 'src/main/java/shop/ProductController.java', whenText: '/{id}/cancel' }],
    })
  })

  it('양식에 없는 항목은 그대로 두고, 손으로 더한 요청의 빠진 입력 값을 채워 준다', async () => {
    const saved = setup(
      JSON.stringify({
        schemaVersion: 1,
        headers: { Authorization: 'Bearer {saved.token}' },
        services: [{ name: 'db', image: 'postgres:16-alpine', port: 5432 }],
        steps: [{ name: 'login', method: 'POST', path: '/api/login', body: { user: 'demo' }, save: { token: 'token' } }],
        observe: [{ name: 'orders', path: '/api/orders', rowsAt: 'content' }],
        inputSchema: { type: 'object', properties: { price: { type: 'integer', minimum: 0, maximum: 100000 } } },
        exampleInput: { caseId: 'example', domain: 'custom', values: { price: 1000 } },
      }),
      false,
    )
    expect(await screen.findByLabelText('요청 1 주소')).toHaveValue('/api/login')
    expect(screen.queryByRole('region', { name: '저장소에서 찾은 주소' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('읽을 표 1 목록이 든 필드')).toHaveValue('content')

    await userEvent.click(screen.getByRole('button', { name: '요청 직접 더하기' }))
    const path = screen.getByLabelText('요청 2 주소')
    await userEvent.clear(path)
    await userEvent.type(path, '/api/orders/{{orderId}')
    await userEvent.click(screen.getByRole('button', { name: '요청 2 본문 칸 더하기' }))
    const key = screen.getByLabelText('요청 2 본문 1 이름')
    await userEvent.clear(key)
    await userEvent.type(key, 'price')
    const value = screen.getByLabelText('요청 2 본문 1 값')
    await userEvent.clear(value)
    await userEvent.type(value, '$price')
    expect(screen.getByRole('status')).toHaveTextContent('요청이 쓰는데 아직 없는 입력 값: orderId')
    await userEvent.click(screen.getByRole('button', { name: '빠진 입력 값 채우기' }))
    expect(screen.getByLabelText('입력 값 orderId 예시')).toHaveValue('1')

    // JSON 글상자는 양식과 같은 내용을 보여 준다
    expect((screen.getByLabelText('연결 파일 (adapter.json)') as HTMLTextAreaElement).value).toContain('"/api/orders/{orderId}"')

    await userEvent.click(screen.getByRole('button', { name: '저장' }))
    expect(await screen.findByText('저장했습니다. 직접 쓴 파일로 점검에 씁니다.')).toBeInTheDocument()
    const doc = saved[0] as Record<string, unknown>
    expect(doc.headers).toEqual({ Authorization: 'Bearer {saved.token}' })
    expect(doc.services).toEqual([{ name: 'db', image: 'postgres:16-alpine', port: 5432 }])
    expect((doc.steps as unknown[])[0]).toEqual({ name: 'login', method: 'POST', path: '/api/login', body: { user: 'demo' }, save: { token: 'token' } })
    expect((doc.steps as unknown[])[1]).toEqual({ name: 'step2', method: 'POST', path: '/api/orders/{orderId}', body: { price: '$price' } })
    // 종류가 그대로인 입력은 적어 둔 범위를 지킨다
    expect((doc.inputSchema as { properties: Record<string, unknown> }).properties.price).toEqual({ type: 'integer', minimum: 0, maximum: 100000 })
    expect((doc.exampleInput as { values: unknown }).values).toEqual({ price: 1000, orderId: '1' })
  })

  it('JSON 글상자의 문법이 틀린 동안에는 양식을 멈추고, 고치면 다시 이어진다', async () => {
    setup('{"schemaVersion": 1, "steps": [{"name": "a", "method": "POST", "path": "/api/a"}], "observe": []}')
    const box = (await screen.findByLabelText('연결 파일 (adapter.json)')) as HTMLTextAreaElement
    expect(screen.getByLabelText('요청 1 주소')).toHaveValue('/api/a')
    await userEvent.clear(box)
    await userEvent.click(box)
    await userEvent.paste('{"steps": [')
    expect(screen.getByText(/양식을 잠시 멈췄습니다/)).toBeInTheDocument()
    expect(screen.queryByLabelText('요청 1 주소')).not.toBeInTheDocument()
    await userEvent.clear(box)
    await userEvent.click(box)
    await userEvent.paste('{"schemaVersion": 1, "steps": [{"name": "b", "method": "PUT", "path": "/api/b"}], "observe": []}')
    expect(screen.getByLabelText('요청 1 주소')).toHaveValue('/api/b')
    expect(screen.getByLabelText('요청 1 방식')).toHaveValue('PUT')
  })
})
