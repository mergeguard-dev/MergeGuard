import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it } from 'vitest'
import App from '../App'
import { ApiError } from '../api/client'
import type { Project } from '../api/types'
import { fakeApi } from '../test/fakeApi'

const example: Project = { id: 'notice-lab', domain: 'notice', title: '공지 알림 실험', available: true, branches: ['main'], example: true }
const mine: Project = { id: 'legacy-app', domain: 'custom', title: 'acme/legacy-app', available: true, branches: ['main'], example: false, origin: 'https://github.com/acme/legacy-app' }

async function submit(url: string) {
  await userEvent.type(await screen.findByLabelText('GitHub 저장소 주소'), url)
  await userEvent.click(screen.getByRole('button', { name: '불러오기' }))
}

describe('저장소 불러오기', () => {
  beforeEach(() => {
    window.location.hash = '#/'
  })

  it('비공개 저장소라 받지 못하면 원인 한 줄과 GitHub 로그인으로 가는 단추를 보여 준다', async () => {
    const message = '저장소를 찾지 못했습니다. 주소가 틀렸거나 비공개 저장소입니다. 비공개 저장소는 GitHub에 로그인하면 받을 수 있습니다'
    const api = fakeApi({}, [], {
      listProjects: async () => [example],
      importRepo: async () => Promise.reject(new ApiError(502, 'IMPORT_AUTH', message, ['remote: Repository not found.'])),
    })
    render(<App api={api} />)
    await submit('github.com/acme/private')
    const box = (await screen.findByText(message)).closest('[role=alert]') as HTMLElement
    expect(within(box).getByRole('link', { name: 'GitHub 로그인하기' })).toHaveAttribute('href', '#/settings')
    expect(within(box).getByRole('link', { name: '해결 방법 보기' })).toBeInTheDocument()
    // 같은 말을 여러 겹으로 쌓지 않는다: 오류 코드, git이 남긴 글, 안내 요약은 여기 없다
    expect(box.textContent).not.toContain('IMPORT_AUTH')
    expect(box.textContent).not.toContain('Repository not found')
    expect(box.querySelectorAll('p')).toHaveLength(1)
    expect(screen.getByLabelText('GitHub 저장소 주소')).toHaveValue('github.com/acme/private')
  })

  it('주소로 읽지 못하면 로그인 단추 없이 원인만 말한다', async () => {
    const api = fakeApi({}, [], {
      listProjects: async () => [example],
      importRepo: async () => Promise.reject(new ApiError(400, 'IMPORT_URL', 'GitHub 저장소 주소로 읽지 못했습니다')),
    })
    render(<App api={api} />)
    await submit('https://gitlab.com/acme/app')
    const box = (await screen.findByText('GitHub 저장소 주소로 읽지 못했습니다')).closest('[role=alert]') as HTMLElement
    expect(within(box).queryByRole('link', { name: 'GitHub 로그인하기' })).not.toBeInTheDocument()
  })

  it('첫 화면의 안내가 연결 화면의 GitHub 로그인을 알려 준다', async () => {
    render(<App api={fakeApi({}, [], { listProjects: async () => [example], importRepo: async () => Promise.reject(new Error('x')) })} />)
    expect(await screen.findByRole('link', { name: '연결 화면에서 GitHub에 로그인' })).toHaveAttribute('href', '#/settings')
  })

  it('점검할 수 없는 저장소면 넘어가지 않고 이유를 보여 주며, 그 자리에서 지울 수 있다', async () => {
    const calls: string[] = []
    let list = [example]
    const api = fakeApi({}, calls, {
      listProjects: async () => list,
      importRepo: async () => {
        list = [example, mine]
        return {
          id: mine.id,
          created: true,
          adapter: 'none',
          adapterFile: '/srv/projects/legacy-app/adapter.json',
          repoDir: '/srv/data/repos/legacy-app',
          unsupported: ['빌드 파일에서 Spring Boot를 찾지 못했습니다. 지금은 Spring Boot로 만든 서버만 띄워 점검합니다'],
        }
      },
      removeProject: async (id) => {
        calls.push(`remove:${id}`)
        list = [example]
        return { id, removed: true }
      },
    })
    render(<App api={api} />)
    await submit('https://github.com/acme/legacy-app')
    const box = (await screen.findByText('이 저장소는 아직 점검하지 못합니다')).closest('[role=alert]') as HTMLElement
    expect(within(box).getByText(/Spring Boot를 찾지 못했습니다/)).toBeInTheDocument()
    expect(within(box).getByRole('link', { name: '그래도 열어 보기' })).toHaveAttribute('href', '#/projects/legacy-app')
    // 프로젝트 화면으로 넘어가지 않았고, 받아 온 것은 목록에 보인다
    expect(window.location.hash).toBe('#/')
    expect(await screen.findByText('acme/legacy-app')).toBeInTheDocument()

    await userEvent.click(within(box).getByRole('button', { name: '이 PC에서 지우기' }))
    expect(await screen.findByText('받아 온 저장소를 이 PC에서 지웠습니다.')).toBeInTheDocument()
    expect(calls.filter((c) => c.startsWith('remove:'))).toEqual(['remove:legacy-app'])
    expect(screen.queryByText('이 저장소는 아직 점검하지 못합니다')).not.toBeInTheDocument()
    expect(screen.queryByText('acme/legacy-app')).not.toBeInTheDocument()
  })
})
