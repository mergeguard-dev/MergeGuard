import { describe, expect, it } from 'vitest'
import { idName, fillBodies, fillable, addMissingInputs, addObserve, addStep, emptyDoc, inputsOf, missingInputs, parseExample, parseLoose, problems, removeInput, setInput, showLoose, used, type ScannedEndpoint } from './adapterForm'

const post: ScannedEndpoint = { method: 'POST', path: '/api/products', file: 'src/main/java/P.java', branches: ['main', 'a'], body: [{ name: 'id', kind: 'string' }, { name: 'stock', kind: 'integer' }], feature: null }
const cancel: ScannedEndpoint = { method: 'POST', path: '/api/products/{id}/cancel', file: 'src/main/java/P.java', branches: ['a'], body: [{ name: 'quantity', kind: 'integer' }], feature: { whenFile: 'src/main/java/P.java', whenText: '/{id}/cancel' } }
const list: ScannedEndpoint = { method: 'GET', path: '/api/products', file: 'src/main/java/P.java', branches: ['main', 'a'], body: [], feature: null }

describe('찾은 주소로 연결 파일 채우기', () => {
  it('요청으로 넣으면 본문 칸, 입력 형식, 예시 입력이 함께 채워진다', () => {
    const d = addStep(emptyDoc(), post)
    expect(d.steps).toEqual([{ name: 'post_products', method: 'POST', path: '/api/products', body: { id: '$productId', stock: '$stock' } }])
    expect(d.inputSchema).toEqual({ type: 'object', required: ['productId', 'stock'], additionalProperties: false, properties: { productId: { type: 'string' }, stock: { type: 'integer' } } })
    expect(d.exampleInput).toEqual({ caseId: 'example', domain: 'custom', values: { productId: '1', stock: 1 } })
    expect(used(d, post)).toBe(true)
    expect(used(d, cancel)).toBe(false)
  })

  it('일부 브랜치에만 있는 주소는 기능 구분을 함께 넣고, 주소의 {id}는 그 자원의 id 입력으로 잇는다', () => {
    const d = addStep(addStep(emptyDoc(), post), cancel)
    expect(d.features).toEqual([{ name: 'CANCEL', whenFile: 'src/main/java/P.java', whenText: '/{id}/cancel' }])
    expect((d.steps as Record<string, unknown>[])[1]).toEqual({ name: 'post_cancel', method: 'POST', path: '/api/products/{productId}/cancel', body: { quantity: '$quantity' }, feature: 'CANCEL' })
    expect(inputsOf(d).map((i) => `${i.name}:${i.kind}`)).toEqual(['productId:string', 'stock:integer', 'quantity:integer'])
    expect(used(d, cancel)).toBe(true)
    expect(problems(addObserve(d, list))).toEqual([])
  })

  it('만들기 요청은 나중에 넣어도 이미 만든 것을 가리키는 요청보다 앞에 들어간다', () => {
    const d = addStep(addStep(emptyDoc(), cancel), post)
    expect((d.steps as Record<string, unknown>[]).map((s) => s.name)).toEqual(['post_products', 'post_cancel'])
    // 만들기 요청끼리, 가리키는 요청끼리는 넣은 순서 그대로다
    const orders: ScannedEndpoint = { ...post, path: '/api/orders', body: [{ name: 'productId', kind: 'string' }] }
    const confirm: ScannedEndpoint = { ...cancel, path: '/api/orders/{id}/confirm', body: [], feature: null }
    const all = [cancel, post, confirm, orders].reduce(addStep, emptyDoc())
    expect((all.steps as Record<string, unknown>[]).map((s) => s.path)).toEqual(['/api/products', '/api/orders', '/api/products/{productId}/cancel', '/api/orders/{orderId}/confirm'])
  })

  it('다른 것의 id를 받는 만들기 요청은 그것을 만드는 요청 뒤에 온다', () => {
    // 찾은 순서는 주문이 먼저다(파일 이름 순). 그대로 두면 첫 연결 시험이 "없는 상품"으로 실패한다
    const orders: ScannedEndpoint = { ...post, path: '/api/orders', body: [{ name: 'id', kind: 'string' }, { name: 'productId', kind: 'string' }, { name: 'qty', kind: 'integer' }] }
    const confirm: ScannedEndpoint = { ...cancel, path: '/api/orders/{id}/confirm', body: [], feature: null }
    const paths = (list: ScannedEndpoint[]) => (list.reduce(addStep, emptyDoc()).steps as Record<string, unknown>[]).map((s) => s.path)
    expect(paths([orders, post])).toEqual(['/api/products', '/api/orders'])
    expect(paths([post, orders])).toEqual(['/api/products', '/api/orders'])
    expect(paths([orders, confirm, post])).toEqual(['/api/products', '/api/orders', '/api/orders/{orderId}/confirm'])
    // 셋이 이어져도 된다: 배송은 주문을, 주문은 상품을 받는다
    const shipments: ScannedEndpoint = { ...post, path: '/api/shipments', body: [{ name: 'orderId', kind: 'string' }] }
    expect(paths([shipments, orders, post])).toEqual(['/api/products', '/api/orders', '/api/shipments'])
    expect(paths([orders, shipments, post])).toEqual(['/api/products', '/api/orders', '/api/shipments'])
    // 서로를 가리키면 순서를 정할 수 없으므로 넣은 순서 그대로 둔다
    const a: ScannedEndpoint = { ...post, path: '/api/as', body: [{ name: 'id', kind: 'string' }, { name: 'bId', kind: 'string' }] }
    const b: ScannedEndpoint = { ...post, path: '/api/bs', body: [{ name: 'id', kind: 'string' }, { name: 'aId', kind: 'string' }] }
    expect(paths([a, b])).toEqual(['/api/as', '/api/bs'])
  })

  it('같은 이름인데 종류가 다른 필드는 다른 입력으로 만든다', () => {
    const other: ScannedEndpoint = { ...post, path: '/api/x', body: [{ name: 'productId', kind: 'integer' }] }
    const d = addStep(addStep(emptyDoc(), post), other)
    expect((d.steps as Record<string, unknown>[])[1].body).toEqual({ productId: '$productId_2' })
  })

  it('자동 뼈대의 빈 본문을 찾은 필드로 채운다. 적어 둔 본문은 그대로 둔다', () => {
    const d = { ...emptyDoc(), steps: [{ name: 'a', method: 'POST', path: '/api/products', body: {} }, { name: 'b', method: 'POST', path: '/api/products/{id}/cancel', body: { quantity: 3 } }] }
    expect(fillable(d, [post, cancel, list])).toBe(1)
    const filled = fillBodies(d, [post, cancel, list])
    expect((filled.steps as Record<string, unknown>[]).map((s) => s.body)).toEqual([{ id: '$productId', stock: '$stock' }, { quantity: 3 }])
    expect(inputsOf(filled).map((i) => i.name)).toEqual(['productId', 'stock'])
    expect(fillable(filled, [post, cancel, list])).toBe(0)
  })

  it('읽을 표로 넣는다', () => {
    expect(addObserve(emptyDoc(), list).observe).toEqual([{ name: 'products', path: '/api/products' }])
  })
})

describe('id가 가리키는 것', () => {
  it('주소의 자원 이름으로 입력 이름을 만든다', () => {
    expect(idName('/api/products')).toBe('productId')
    expect(idName('/api/orders/{id}/cancel')).toBe('orderId')
    expect(idName('/api/categories/{id}')).toBe('categoryId')
    expect(idName('/api/order-lines')).toBe('orderlineId')
    expect(idName('/{id}')).toBe('id')
  })
})

describe('입력 값', () => {
  it('요청이 쓰는데 없는 입력을 찾아 채운다. 반복에 쓰는 이름은 목록이 된다', () => {
    const d = { ...emptyDoc(), steps: [{ name: 's', method: 'POST', path: '/api/orders/{orderId}', forEach: '$lines', body: { sku: '$item.sku', qty: '$qty', token: '$saved.token' } }] }
    expect(missingInputs(d)).toEqual(['qty', 'lines', 'orderId'])
    const filled = addMissingInputs(d)
    expect(missingInputs(filled)).toEqual([])
    expect(inputsOf(filled).find((i) => i.name === 'lines')?.kind).toBe('array')
  })

  it('종류가 그대로면 적어 둔 범위를 지키고, 지우면 형식과 예시에서 함께 빠진다', () => {
    const d = { ...emptyDoc(), inputSchema: { type: 'object', properties: { stock: { type: 'integer', minimum: 0, maximum: 50 } } } }
    const kept = setInput(d, 'stock', 'integer', 3)
    expect((kept.inputSchema as { properties: unknown }).properties).toEqual({ stock: { type: 'integer', minimum: 0, maximum: 50 } })
    const changed = setInput(kept, 'stock', 'string', 'x')
    expect((changed.inputSchema as { properties: unknown }).properties).toEqual({ stock: { type: 'string' } })
    const gone = removeInput(changed, 'stock')
    expect(inputsOf(gone)).toEqual([])
  })

  it('빠진 것을 저장 전에 알린다', () => {
    expect(problems(emptyDoc())).toEqual(['보낼 요청이 하나 이상 있어야 합니다.', '결과로 읽을 표가 하나 이상 있어야 합니다.'])
    const d = { ...emptyDoc(), steps: [{ name: 's', method: 'POST', path: '/a', body: { x: '$x' }, feature: 'F' }], observe: [{ name: 'a', path: '/a' }] }
    expect(problems(d)).toEqual(['요청이 쓰는 입력 값이 아직 없습니다: x', '요청 s의 기능 F이(가) 기능 구분에 없습니다.'])
  })
})

describe('글상자의 값', () => {
  it('본문 값은 입력 참조, 숫자, 글자를 구분한다', () => {
    expect(parseLoose('$price')).toBe('$price')
    expect(parseLoose('10')).toBe(10)
    expect(parseLoose('"10"')).toBe('10')
    expect(parseLoose('hello')).toBe('hello')
    expect(parseLoose('{"a": 1}')).toEqual({ a: 1 })
    for (const v of ['$price', 10, '10', 'hello', true, { a: 1 }, '']) expect(parseLoose(showLoose(v))).toEqual(v)
  })
  it('예시 값은 종류에 맞아야 한다', () => {
    expect(parseExample('integer', '3')).toEqual({ ok: true, value: 3 })
    expect(parseExample('integer', '3.5').ok).toBe(false)
    expect(parseExample('array', '[{"id":"a"}]')).toEqual({ ok: true, value: [{ id: 'a' }] })
    expect(parseExample('array', '{').ok).toBe(false)
    expect(parseExample('string', ' a ')).toEqual({ ok: true, value: ' a ' })
  })
})
