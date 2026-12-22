import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import { ApiError } from '../api/client'
import type { Project, ProjectRule } from '../api/types'
import { fakeApi } from '../test/fakeApi'

const mine: Project = { id: 'order-service', domain: 'custom', title: 'acme/order-service', branches: ['feature/coupon', 'feature/point', 'main'], available: true, example: false, origin: null }
const detail = { ...mine, steps: ['create: POST /api/orders'], observe: ['orders: GET /api/orders'], features: [], exampleInput: { caseId: 'example' }, adapterState: { source: 'human' as const }, checks: [] }
const rule = (status: 'adopted' | 'pending'): ProjectRule =>
  ({
    id: 'PAY_NOT_NEGATIVE',
    requirement: '결제 금액은 0보다 작아질 수 없다',
    readable: 'orders의 모든 행에서 payable >= 0',
    rule: { id: 'PAY_NOT_NEGATIVE' },
    draftedBy: { tool: 'screen', model: null },
    createdAt: '2026-12-22T00:00:00Z',
    decision: { status, by: null, via: null, note: null, at: null },
  }) as unknown as ProjectRule
const rules = (status: 'adopted' | 'pending') => ({ projectId: mine.id, editable: true, ruleVersion: null, rules: [rule(status)] })
const bundle = {
  files: [
    { path: 'mergeguard/adapter.json', content: '{"schemaVersion":1}\n' },
    { path: 'mergeguard/rules.json', content: '[ { "requirement" : "결제 금액은 0보다 작아질 수 없다" } ]\n' },
    { path: '.github/workflows/mergeguard.yml', content: 'name: mergeguard\n' },
  ],
  approved: 1,
  pending: 2,
}

describe('프로젝트 화면의 CI용 파일 받기', () => {
  beforeEach(() => {
    window.location.hash = '#/projects/order-service'
  })

  it('승인한 규칙이 있으면 저장소에 둘 파일 셋과 터미널 명령을 보인다', async () => {
    const calls: string[] = []
    render(
      <App
        api={fakeApi({}, calls, {
          listProjects: async () => [mine],
          getProject: async () => detail as never,
          getRules: async () => rules('adopted') as never,
          getExport: async (id) => {
            calls.push(`export:${id}`)
            return bundle
          },
        })}
      />,
    )
    await userEvent.click(await screen.findByRole('button', { name: 'CI용 파일 받기' }))
    expect(calls).toContain('export:order-service')
    const box = screen.getByRole('heading', { name: 'GitHub Actions에서 PR마다 점검하기' }).closest('div') as HTMLElement
    expect(within(box).getByText(/승인한 규칙 1개를 담았습니다. 승인을 기다리는 초안 2개는 넣지 않았습니다/)).toBeInTheDocument()
    for (const f of bundle.files) expect(within(box).getByText(f.path)).toBeInTheDocument()
    expect(within(box).getAllByRole('button', { name: '내려받기' })).toHaveLength(3)
    expect(within(box).getByText('mergeguard export order-service --workflow')).toBeInTheDocument()
  })

  it('승인한 규칙이 없으면 보이지 않는다', async () => {
    render(<App api={fakeApi({}, [], { listProjects: async () => [mine], getProject: async () => detail as never, getRules: async () => rules('pending') as never, getExport: async () => bundle })} />)
    expect(await screen.findByText('결제 금액은 0보다 작아질 수 없다')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'CI용 파일 받기' })).not.toBeInTheDocument()
  })

  it('준비가 덜 됐으면 서버가 말한 이유를 보인다', async () => {
    const notReady = Object.assign(new ApiError(409, 'EXPORT_NOT_READY', '아직 CI용 파일을 만들 수 없습니다'), { details: ['연결 파일이 AI가 쓴 초안입니다'] })
    render(
      <App
        api={fakeApi({}, [], {
          listProjects: async () => [{ ...mine, origin: 'https://github.com/acme/order-service' }],
          getProject: async () => detail as never,
          getRules: async () => rules('adopted') as never,
          getExport: async () => {
            throw notReady
          },
        })}
      />,
    )
    await userEvent.click(await screen.findByRole('button', { name: 'CI용 파일 받기' }))
    expect(await screen.findByText('연결 파일이 AI가 쓴 초안입니다')).toBeInTheDocument()
  })
})
