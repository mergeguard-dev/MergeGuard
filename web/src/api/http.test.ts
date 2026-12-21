import { afterEach, describe, expect, it, vi } from 'vitest'
import { createHttpApi } from './http'

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

/** 주소별 응답을 정해 둔 가짜 fetch. 정하지 않은 주소는 404. */
function stubFetch(routes: Record<string, () => Response>) {
  const calls: string[] = []
  vi.stubGlobal('fetch', async (input: RequestInfo | URL) => {
    const url = String(input)
    calls.push(url)
    return routes[url] ? routes[url]() : json({ error: 'NOT_FOUND', message: '없음', details: [] }, 404)
  })
  return calls
}

describe('실행 설정 화면의 예시 입력 목록', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('서버가 주는 예시를 쓴다(빌드 때 만든 사본이 없어도 된다)', async () => {
    const calls = stubFetch({ '/api/examples': () => json([{ name: 'notice-overlap', input: { caseId: 'notice-overlap', domain: 'notice' } }]) })
    const list = await createHttpApi().listExamples()
    expect(list.map((e) => e.name)).toEqual(['notice-overlap'])
    expect(await list[0].load()).toEqual({ caseId: 'notice-overlap', domain: 'notice' })
    expect(calls).toEqual(['/api/examples'])
  })

  it('목록 API가 없는 예전 서버에서는 화면에 함께 든 사본을 쓴다', async () => {
    stubFetch({
      'fixtures/examples.json': () => json(['booking-overlap.json']),
      'fixtures/examples/booking-overlap.json': () => json({ caseId: 'booking-overlap' }),
    })
    const list = await createHttpApi().listExamples()
    expect(list.map((e) => e.name)).toEqual(['booking-overlap'])
    expect(await list[0].load()).toEqual({ caseId: 'booking-overlap' })
  })

  it('어디에도 없으면 빈 목록이다', async () => {
    stubFetch({})
    expect(await createHttpApi().listExamples()).toEqual([])
  })
})
