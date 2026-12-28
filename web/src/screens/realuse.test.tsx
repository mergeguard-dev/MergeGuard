import { render, screen, waitFor } from '@testing-library/react'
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
  // 등록이 첫 단계이고 화면 양식으로 이어진다. 플러그인 설치는 그 뒤의 다른 길이다
  const first = screen.getAllByRole('listitem').find((li) => li.textContent?.includes('저장소 폴더에서 등록'))!
  expect(first).toHaveTextContent('/work/MergeGuard/server/bin/mergeguard register')
  expect(first).toHaveTextContent('연결 파일이 없어도 됩니다')
  const register = screen.getByText('/work/MergeGuard/server/bin/mergeguard register')
  const plugin = screen.getByText('/plugin marketplace add /work/MergeGuard/plugin')
  expect(register.compareDocumentPosition(plugin) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
})

it('Docker 없이 약한 격리로 켜져 있으면 모든 화면 위에 알린다', async () => {
  window.location.hash = '#/'
  const sys = { cli: '/work/mergeguard', plugin: '/work/plugin' }
  const weak = render(<App api={fakeApi({}, [], { listAnalyses: async () => [], getSystem: async () => ({ ...sys, isolation: 'process' }) })} />)
  expect(await screen.findByText('약한 격리로 실행 중입니다.')).toBeInTheDocument()
  expect(screen.getByText(/Docker를 켜고 MergeGuard를 다시 시작하세요/)).toBeInTheDocument()
  weak.unmount()
  render(<App api={fakeApi({}, [], { listAnalyses: async () => [], getSystem: async () => ({ ...sys, isolation: 'docker' }) })} />)
  await screen.findByText('프로젝트 추가')
  expect(screen.queryByText('약한 격리로 실행 중입니다.')).not.toBeInTheDocument()
})

it('위치를 알려 주지 않는 서버에서는 상대 경로 명령으로 안내한다', async () => {
  window.location.hash = '#/'
  render(<App api={fakeApi({}, [], { listAnalyses: async () => [] })} />)
  await userEvent.click(await screen.findByText('프로젝트 추가'))
  expect(await screen.findByText('server/bin/mergeguard register')).toBeInTheDocument()
})

it('Docker가 꺼져 있고 확인 전이면 점검이 막혀 있다고 알리고, 화면에서 확인하면 약한 격리 알림으로 바뀐다', async () => {
  window.location.hash = '#/'
  const sys = { cli: '/work/mergeguard', plugin: '/work/plugin', isolationAsked: true }
  const calls: boolean[] = []
  const api = fakeApi({}, [], {
    listAnalyses: async () => [],
    getSystem: async () => ({ ...sys, isolation: 'unconfirmed' }),
    setWeakIsolation: async (confirm) => {
      calls.push(confirm)
      return { ...sys, isolation: confirm ? 'process' : 'unconfirmed' }
    },
  })
  render(<App api={api} />)
  expect(await screen.findByText('Docker가 꺼져 있어 점검을 막아 두었습니다.')).toBeInTheDocument()
  expect(screen.getByText(/믿을 수 있는\s+저장소에만 쓰세요/)).toBeInTheDocument()
  expect(screen.queryByText('약한 격리로 실행 중입니다.')).not.toBeInTheDocument()
  // 누르기 전에는 아무 확인도 서버로 가지 않는다
  expect(calls).toEqual([])
  await userEvent.click(screen.getByRole('button', { name: '약한 격리로 점검하기' }))
  expect(await screen.findByText('약한 격리로 실행 중입니다.')).toBeInTheDocument()
  expect(calls).toEqual([true])
  // 확인으로 정한 것이므로 취소할 수 있고, 취소하면 다시 막힌다
  await userEvent.click(screen.getByRole('button', { name: '확인 취소' }))
  expect(await screen.findByText('Docker가 꺼져 있어 점검을 막아 두었습니다.')).toBeInTheDocument()
  expect(calls).toEqual([true, false])
})

it('옵션으로 약한 격리를 고른 서버에서는 경고만 보이고 확인을 취소하는 버튼은 없다', async () => {
  window.location.hash = '#/'
  const api = fakeApi({}, [], { listAnalyses: async () => [], getSystem: async () => ({ cli: '/w/mergeguard', plugin: '/w/plugin', isolation: 'process', isolationAsked: false }), setWeakIsolation: async () => Promise.reject(new Error('부르면 안 된다')) })
  render(<App api={api} />)
  expect(await screen.findByText('약한 격리로 실행 중입니다.')).toBeInTheDocument()
  expect(screen.getByText(/믿을 수 있는 저장소에만 쓰세요/)).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: '확인 취소' })).not.toBeInTheDocument()
})

it('Git 없이 켜진 서버면 모든 화면 위에 Git이 필요하다고 알리고 안내로 이어 준다', async () => {
  window.location.hash = '#/'
  const api = fakeApi({}, [], { listAnalyses: async () => [], getSystem: async () => ({ cli: '/w/mergeguard', plugin: '/w/plugin', isolation: 'docker', git: false }) })
  render(<App api={api} />)
  expect(await screen.findByText('Git이 필요합니다.')).toBeInTheDocument()
  expect(screen.getByText('winget install Git.Git')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: '자세한 안내' }).getAttribute('href')).toBe('#/help/errors/GIT_MISSING')
})

it('Git이 있는 서버에서는 Git 안내를 띄우지 않는다', async () => {
  window.location.hash = '#/'
  const api = fakeApi({}, [], { listAnalyses: async () => [], getSystem: async () => ({ cli: '/w/mergeguard', plugin: '/w/plugin', isolation: 'docker', git: true }) })
  render(<App api={api} />)
  expect(await screen.findByText('프로젝트 추가')).toBeInTheDocument()
  expect(screen.queryByText('Git이 필요합니다.')).not.toBeInTheDocument()
})

it('켠 뒤에 Docker가 꺼지면 점검하는 화면에서 알리고, 다시 연결되면 알림을 거둔다', async () => {
  window.location.hash = '#/'
  let available = false
  const api = fakeApi({}, [], {
    listAnalyses: async () => [],
    getSystem: async () => ({ cli: '/w/mergeguard', plugin: '/w/plugin', isolation: 'docker' }),
    getDocker: async () => ({ needed: true, available }),
  })
  render(<App api={api} />)
  expect(await screen.findByText('Docker에 연결할 수 없습니다.')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: '자세한 안내' }).getAttribute('href')).toBe('#/help/errors/ISOLATION_UNAVAILABLE')
  available = true
  document.dispatchEvent(new Event('visibilitychange'))
  await waitFor(() => expect(screen.queryByText('Docker에 연결할 수 없습니다.')).not.toBeInTheDocument())
})

it('Docker를 쓰지 않는 약한 격리거나 상태를 모르면 Docker 알림을 띄우지 않는다', async () => {
  window.location.hash = '#/'
  for (const getDocker of [async () => ({ needed: false, available: null }), async () => null, async () => Promise.reject(new Error('끊김'))]) {
    const view = render(<App api={fakeApi({}, [], { listAnalyses: async () => [], getDocker })} />)
    expect(await screen.findByText('프로젝트 추가')).toBeInTheDocument()
    expect(screen.queryByText('Docker에 연결할 수 없습니다.')).not.toBeInTheDocument()
    view.unmount()
  }
})
