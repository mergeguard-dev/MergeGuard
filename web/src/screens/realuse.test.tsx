import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it } from 'vitest'
import App from '../App'
import { customGist } from '../components/Ai'
import { fakeApi } from '../test/fakeApi'

it('직접 등록한 프로젝트의 입력 요약은 항목 이름을 붙이고 빈 목록도 적는다', () => {
  expect(customGist({ productId: 'P1', stock: 10, orders: [{ id: 'O1', qty: 6 }], cancels: ['O1'], confirms: [] })).toBe(
    'productId P1, stock 10, orders id O1 qty 6, cancels O1, confirms 없음',
  )
  expect(customGist({ orders: [{ id: 'O1' }, { id: 'O2' }] })).toBe('orders id O1 / id O2')
})

it('프로젝트 추가는 서버가 알려 준 위치로 그대로 붙여 넣을 명령을 보여 준다', async () => {
  window.location.hash = '#/'
  const api = fakeApi({}, [], {
    listAnalyses: async () => [],
    getSystem: async () => ({ cli: '/work/MergeGuard/server/bin/mergeguard', plugin: '/work/MergeGuard/plugin' }),
  })
  render(<App api={api} />)
  await userEvent.click(await screen.findByText('프로젝트 추가'))
  expect(await screen.findByText('/plugin marketplace add /work/MergeGuard/plugin')).toBeInTheDocument()
  expect(screen.getByText('/mergeguard:setup')).toBeInTheDocument()
  expect(screen.getByText('/work/MergeGuard/server/bin/mergeguard register')).toBeInTheDocument()
  expect(screen.getByText(/저장소 코드는 바꾸지 않고/)).toBeInTheDocument()
})

it('위치를 알려 주지 않는 서버에서는 상대 경로 명령으로 안내한다', async () => {
  window.location.hash = '#/'
  render(<App api={fakeApi({}, [], { listAnalyses: async () => [] })} />)
  await userEvent.click(await screen.findByText('프로젝트 추가'))
  expect(await screen.findByText('server/bin/mergeguard register')).toBeInTheDocument()
})
