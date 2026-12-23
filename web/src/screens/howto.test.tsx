import { existsSync, readFileSync, readdirSync } from 'node:fs'
import { join } from 'node:path'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it } from 'vitest'
import App from '../App'
import { HOWTO_ITEMS } from '../guides/howto'
import { fakeApi } from '../test/fakeApi'

const VIDEOS = join(process.cwd(), 'public', 'howto')

beforeEach(() => {
  window.localStorage.clear()
  window.localStorage.setItem('mergeguard.lang', 'ko')
})

it('사용법마다 영상 파일이 있고, 남는 영상도 문서에서 빠진 항목도 없다', () => {
  const ids = HOWTO_ITEMS.map((x) => x.id)
  expect(new Set(ids).size).toBe(ids.length)
  expect(readdirSync(VIDEOS).filter((f) => f.endsWith('.mp4')).sort()).toEqual(ids.map((id) => `${id}.mp4`).sort())
  const doc = readFileSync(join(process.cwd(), '..', 'docs', 'HOWTO.md'), 'utf8')
  for (const x of HOWTO_ITEMS) {
    expect(/^[a-z-]+$/.test(x.id)).toBe(true)
    expect(existsSync(join(VIDEOS, `${x.id}.mp4`))).toBe(true)
    expect(x.steps.length).toBeGreaterThan(1)
    expect(doc).toContain(`web/public/howto/${x.id}.mp4`)
    expect(doc).toContain(x.title.ko)
  }
})

it('목록에서 고른 사용법의 영상과 순서만 보여 주고 앞뒤 항목으로 갈 수 있다', async () => {
  window.location.hash = '#/howto/check'
  render(<App api={fakeApi()} />)
  expect(await screen.findByRole('heading', { name: '영상으로 보는 사용법' })).toBeInTheDocument()
  const video = screen.getByLabelText('두 브랜치를 골라 점검하기')
  expect(video.tagName).toBe('VIDEO')
  expect(video.getAttribute('src')).toMatch(/howto\/check\.mp4$/)
  expect(document.querySelectorAll('video')).toHaveLength(1)
  expect(screen.getByText('점검 시작을 누릅니다.')).toBeInTheDocument()
  const list = screen.getByRole('navigation', { name: '사용법 목록' })
  expect(within(list).getAllByRole('link')).toHaveLength(HOWTO_ITEMS.length)
  expect(within(list).getByRole('link', { current: 'page' })).toHaveTextContent('두 브랜치를 골라 점검하기')
  expect(screen.getByRole('link', { name: '이전: 규칙을 직접 쓰고 고치기' })).toHaveAttribute('href', '#/howto/write-rule')
  expect(screen.getByRole('link', { name: '다음: 시험할 상황을 자동으로 만들기' })).toHaveAttribute('href', '#/howto/auto-cases')
})

it('고르기 전이나 없는 항목이면 영상 없이 목록에서 고르라고 알린다', async () => {
  window.location.hash = '#/howto'
  const first = render(<App api={fakeApi()} />)
  expect(await screen.findByText('목록에서 하려는 일을 골라 주세요.')).toBeInTheDocument()
  expect(document.querySelector('video')).toBeNull()
  first.unmount()
  window.location.hash = '#/howto/nothing'
  render(<App api={fakeApi()} />)
  expect(await screen.findByText('없는 사용법입니다. 목록에서 골라 주세요.')).toBeInTheDocument()
})

it('도움말과 처음 쓰는 방법에서 영상 사용법으로 갈 수 있고 영어로도 보인다', async () => {
  window.location.hash = '#/help'
  const help = render(<App api={fakeApi()} />)
  expect(await screen.findByRole('link', { name: '영상으로 보는 사용법' })).toHaveAttribute('href', '#/howto')
  help.unmount()
  window.localStorage.setItem('mergeguard.lang', 'en')
  window.location.hash = '#/howto/install'
  render(<App api={fakeApi()} />)
  expect(await screen.findByRole('heading', { name: 'How-to videos' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'Install' })).toBeInTheDocument()
  expect(screen.queryByRole('note')).toBeNull()
})

it('저장된 기록 보기에서는 위 메뉴로 들어가고, 설치본에만 맞는 말은 하지 않는다', async () => {
  window.location.hash = '#/'
  render(<App api={{ ...fakeApi(), mode: 'fixtures' }} />)
  const link = await screen.findByRole('link', { name: '사용법 영상' })
  expect(link).toHaveAttribute('href', '#/howto')
  await userEvent.click(link)
  expect(await screen.findByRole('heading', { name: '영상으로 보는 사용법' })).toBeInTheDocument()
  expect(screen.queryByText(/이 PC에 함께 설치된/)).toBeNull()
  expect(screen.queryByRole('link', { name: '글로 된 도움말 보기' })).toBeNull()
})
