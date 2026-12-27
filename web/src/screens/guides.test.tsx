import { readFileSync, readdirSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import App from '../App'
import { ApiError } from '../api/client'
import type { Analysis, ProjectDetail, RuleSet } from '../api/types'
import { AI_DOWN, GUIDES, detectOs, fillPort, findGuide, hasGuide } from '../guides/guides'
import { initialLang } from '../i18n'
import { mockAnalysis } from '../test/analysis'
import { fakeApi } from '../test/fakeApi'

const analysis = () => mockAnalysis('R1', {})
const mine = { id: 'shop', domain: 'custom', title: 'shop', branches: ['main', 'feature/a', 'feature/b'], available: true, example: false }
const detail = (source: string): ProjectDetail => ({ ...mine, adapterState: { source } } as ProjectDetail)
const rules = (status: string): RuleSet => ({ projectId: 'shop', editable: true, ruleVersion: null, rules: [{ id: 'R1', decision: { status } }] } as unknown as RuleSet)

function sources(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const p = join(dir, name)
    if (statSync(p).isDirectory()) return sources(p)
    return /\.tsx?$/.test(name) && !/\.test\.tsx?$/.test(name) && !p.includes('/test/') ? [p] : []
  })
}

it('안내는 코드마다 원인과 할 일이 있고 바로 가기는 화면이 아는 곳만 가리킨다', () => {
  expect(GUIDES.length).toBeGreaterThan(70)
  expect(new Set(GUIDES.map((g) => g.code)).size).toBe(GUIDES.length)
  for (const g of GUIDES) {
    expect(g.cause.length, g.code).toBeGreaterThan(10)
    expect(g.steps.length, g.code).toBeGreaterThan(0)
    expect(['api', 'run', 'start', 'web'], g.code).toContain(g.kind)
    if (g.action) {
      expect(g.action.label.length, g.code).toBeGreaterThan(1)
      if (g.action.href) expect(g.action.href, g.code).toMatch(/^https:\/\//)
      else expect(['settings', 'home', 'project', 'new', 'retry'], g.code).toContain(g.action.to)
    }
    for (const os of Object.keys(g.stepsByOs ?? {})) expect(['mac', 'windows', 'linux'], g.code).toContain(os)
  }
})

it('화면이 스스로 만드는 오류 코드에도 안내가 빠짐없이 있다', () => {
  const found = new Set<string>()
  for (const file of sources(join(process.cwd(), 'src'))) {
    const text = readFileSync(file, 'utf8')
    for (const m of text.matchAll(/new ApiError\(\s*[^,]+,\s*'([A-Z][A-Z0-9_]*)'/g)) found.add(m[1])
    for (const m of text.matchAll(/code[=:]\s*["']([A-Z][A-Z0-9_]{3,})["']/g)) found.add(m[1])
  }
  expect([...found]).toContain('SERVER_UNREACHABLE')
  expect([...found].filter((c) => !hasGuide(c))).toEqual([])
  for (const code of AI_DOWN) expect(hasGuide(code), code).toBe(true)
})

it('모르는 코드도 빈 화면 대신 공통 안내를 받고 운영체제에 맞는 할 일을 고른다', () => {
  expect(findGuide('HTTP_500').code).toBe('HTTP_ERROR')
  expect(findGuide('Internal Server Error').code).toBe('HTTP_ERROR')
  expect(findGuide('SOMETHING_NEW').code).toBe('UNKNOWN')
  expect(findGuide(undefined).code).toBe('UNKNOWN')
  expect(detectOs('Mozilla/5.0 (Windows NT 10.0; Win64; x64)')).toBe('windows')
  expect(detectOs('Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7)')).toBe('mac')
  expect(detectOs('Mozilla/5.0 (X11; Linux x86_64)')).toBe('linux')
})

beforeEach(() => {
  window.location.hash = '#/'
})

it('처음 켜면 단계별 안내가 먼저 뜨고, 닫은 뒤에는 다시 끼어들지 않는다', async () => {
  window.localStorage.removeItem('mergeguard.start.seen')
  const first = render(<App api={fakeApi({}, [], { listAnalyses: async () => [] })} />)
  expect(await screen.findByRole('heading', { name: '처음 쓰는 방법' })).toBeInTheDocument()
  expect(window.location.hash).toBe('#/start')
  for (const step of ['1. GitHub 로그인', '2. AI 연결', '3. 저장소 불러오기', '4. 연결 파일과 규칙 승인', '5. 첫 점검']) expect(screen.getByText(step)).toBeInTheDocument()
  // 불러온 저장소가 없으니 지금 할 일은 3단계다
  await waitFor(() => expect(screen.getByText('3. 저장소 불러오기').closest('li')).toHaveClass('is-now'))
  await userEvent.click(screen.getByText('안내 닫고 첫 화면으로'))
  await screen.findByText('프로젝트 추가')
  first.unmount()
  window.location.hash = '#/'
  render(<App api={fakeApi({}, [], { listAnalyses: async () => [] })} />)
  await screen.findByText('프로젝트 추가')
  expect(window.location.hash).toBe('#/')
})

it('첫 실행 안내는 AI와 GitHub 상태를 못 읽어도 그대로 보이고 AI 없이 다음 단계로 이어진다', async () => {
  window.location.hash = '#/start'
  const api = fakeApi({}, [], {
    listProjects: async () => [mine],
    getAi: async () => Promise.reject(new ApiError(500, 'AI_SETTINGS_BROKEN', 'AI 설정을 읽지 못했습니다')),
    getGithub: async () => Promise.reject(new ApiError(0, 'SERVER_UNREACHABLE', '끊김')),
    getProject: async () => detail('skeleton'),
    getRules: async () => rules('pending'),
    listRuns: async () => [],
  })
  render(<App api={api} />)
  await waitFor(() => expect(screen.getByText('4. 연결 파일과 규칙 승인').closest('li')).toHaveClass('is-now'))
  expect(screen.getAllByText('상태를 확인하지 못했습니다')).toHaveLength(2)
  expect(screen.getByText('3. 저장소 불러오기').closest('li')).toHaveClass('is-done')
  expect(screen.getByText('프로젝트 화면에서 준비하기')).toHaveAttribute('href', '#/projects/shop')
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

it('첫 실행 안내는 승인까지 끝나면 첫 점검으로 보낸다', async () => {
  window.location.hash = '#/start'
  const api = fakeApi({}, [], {
    listProjects: async () => [mine],
    getAi: async () => ({ connected: false, providers: [] }),
    getGithub: async () => ({ connected: true, login: 'someone' }),
    getProject: async () => detail('human'),
    getRules: async () => rules('adopted'),
    listRuns: async () => [],
  })
  render(<App api={api} />)
  await waitFor(() => expect(screen.getByText('5. 첫 점검').closest('li')).toHaveClass('is-now'))
  expect(screen.getByText('someone로 로그인됨')).toBeInTheDocument()
  expect(screen.getByText('AI 없이 쓰는 중')).toBeInTheDocument()
  expect(screen.getByText('첫 점검 하러 가기')).toHaveAttribute('href', '#/new?project=shop')
})

it('요청 오류는 그 자리에서 원인을 보여 주고 그 오류의 안내 화면으로 이어진다', async () => {
  window.location.hash = '#/analyses/A404'
  const api = fakeApi({}, [], { getAnalysis: async () => Promise.reject(new ApiError(409, 'NO_APPROVED_RULES', '승인한 규칙이 없습니다', ['규칙 0개'])) })
  render(<App api={api} />)
  expect(await screen.findByText('승인한 규칙이 없습니다')).toBeInTheDocument()
  expect(screen.getByText(/사람이 승인한 규칙이 하나도 없어/)).toBeInTheDocument()
  await userEvent.click(screen.getByText('해결 방법 보기'))
  expect(await screen.findByRole('heading', { name: '문제가 생겼을 때 할 일' })).toBeInTheDocument()
  expect(window.location.hash).toBe('#/help/errors/NO_APPROVED_RULES?from=%2Fanalyses%2FA404')
  // 방금 난 오류의 문장과 세부 항목이 안내 화면에 그대로 온다
  expect(screen.getByText('방금 난 오류')).toBeInTheDocument()
  expect(screen.getByText('규칙 0개')).toBeInTheDocument()
  expect(screen.getByText(/"점검 준비" 2단계/)).toBeInTheDocument()
  expect(screen.getByText('오류가 난 화면으로 돌아가기')).toHaveAttribute('href', '#/analyses/A404')
})

it('안내 화면은 주소만으로도 열리고 모르는 코드에도 할 일을 보여 준다', async () => {
  window.location.hash = '#/help/errors/ISOLATION_UNAVAILABLE'
  const one = render(<App api={fakeApi()} />)
  expect(await screen.findByText(/Docker가 꺼져 있어 각 버전을 컨테이너로 띄우지 못했습니다/)).toBeInTheDocument()
  expect(screen.getByText('Docker Desktop 받기')).toHaveAttribute('href', 'https://www.docker.com/products/docker-desktop/')
  one.unmount()
  window.location.hash = '#/help/errors/NEVER_SEEN'
  render(<App api={fakeApi()} />)
  expect(await screen.findByText(/맞춘 안내가 아직 없어/)).toBeInTheDocument()
  expect(screen.getByText('이렇게 하세요')).toBeInTheDocument()
})

it('도움말 화면은 모든 오류 안내를 묶어 보여 준다', async () => {
  window.location.hash = '#/help'
  render(<App api={fakeApi()} />)
  expect(await screen.findByRole('heading', { name: '도움말' })).toBeInTheDocument()
  for (const code of ['START_PORT_IN_USE', 'BUILD_FAILED', 'GITHUB_LOGIN', 'AI_FAILED', 'INVALID_ADAPTER', 'SERVER_UNREACHABLE']) expect(screen.getByText(code)).toBeInTheDocument()
})

it('도움말 화면은 개념 설명과 자주 묻는 것을 오류 목록보다 먼저 보여 준다', async () => {
  window.location.hash = '#/help'
  render(<App api={fakeApi()} />)
  const concepts = await screen.findByRole('heading', { name: '먼저 알아 둘 것' })
  for (const title of ['MergeGuard가 하는 일', '어떤 저장소가 되나', '연결 파일(adapter.json)이란', '규칙 종류 일곱 가지', '결과 읽는 법'])
    expect(screen.getByRole('heading', { name: title })).toBeInTheDocument()
  // 규칙 종류 일곱 가지가 모두 표에 있다
  for (const kind of ['each', 'unique', 'group', 'perInput', 'noOverlap', 'compare', 'succeeds']) expect(screen.getByText(new RegExp(`\\(${kind}\\)`))).toBeInTheDocument()
  expect(screen.getByText('AI가 꼭 있어야 하나요?')).toBeInTheDocument()
  const errors = screen.getByRole('heading', { name: '오류가 났을 때 할 일' })
  const faq = screen.getByRole('heading', { name: '자주 묻는 것' })
  expect(concepts.compareDocumentPosition(faq) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  expect(faq.compareDocumentPosition(errors) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  // 오류 코드는 종류별로 접혀 있다
  const group = screen.getByText('START_PORT_IN_USE').closest('details')!.parentElement!.closest('details')!
  expect(group).not.toHaveAttribute('open')
  expect(within(group).getByText('MergeGuard를 켤 때')).toBeInTheDocument()
})

it('언어를 English로 바꾸면 메뉴와 도움말이 영어로 보이고 다음에도 기억한다', async () => {
  window.location.hash = '#/help'
  const first = render(<App api={fakeApi()} />)
  await screen.findByRole('heading', { name: '도움말' })
  await userEvent.click(screen.getByRole('button', { name: 'English' }))
  expect(await screen.findByRole('heading', { name: 'Help' })).toBeInTheDocument()
  expect(screen.getByRole('heading', { name: 'The seven kinds of rule' })).toBeInTheDocument()
  expect(screen.getByText('Do I need an AI?')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'Check before merge' })).toHaveAttribute('href', '#/new')
  expect(document.documentElement.lang).toBe('en')
  expect(window.localStorage.getItem('mergeguard.lang')).toBe('en')
  first.unmount()
  // 다시 열어도 영어다. 아직 옮기지 않은 화면에서는 그렇다고 알린다
  window.location.hash = '#/start'
  const second = render(<App api={fakeApi()} />)
  expect(await screen.findByRole('heading', { name: 'Getting started' })).toBeInTheDocument()
  expect(screen.queryByRole('note')).not.toBeInTheDocument()
  second.unmount()
  window.location.hash = '#/help/errors/BUILD_FAILED'
  render(<App api={fakeApi()} />)
  expect(await screen.findByRole('note')).toHaveTextContent(/still in Korean/)
  await userEvent.click(screen.getByRole('button', { name: '한국어' }))
  expect(await screen.findByRole('heading', { name: '문제가 생겼을 때 할 일' })).toBeInTheDocument()
  expect(screen.queryByRole('note')).not.toBeInTheDocument()
})

it('고른 언어가 없으면 브라우저 언어가 한국어일 때만 한국어로 시작한다', () => {
  window.localStorage.removeItem('mergeguard.lang')
  const lang = vi.spyOn(window.navigator, 'language', 'get')
  lang.mockReturnValue('ko-KR')
  expect(initialLang()).toBe('ko')
  lang.mockReturnValue('en-US')
  expect(initialLang()).toBe('en')
  lang.mockRestore()
})

it('잡지 못한 요청 오류도 조용히 사라지지 않고 안내 화면으로 간다', async () => {
  render(<App api={fakeApi({}, [], { listAnalyses: async () => [] })} />)
  await screen.findByText('프로젝트 추가')
  const ev = new Event('unhandledrejection') as Event & { reason?: unknown }
  ev.reason = new ApiError(502, 'GITHUB_LOGIN', 'GitHub이 답하지 않았습니다')
  window.dispatchEvent(ev)
  expect(await screen.findByText(/GitHub 로그인을 끝내지 못했습니다/)).toBeInTheDocument()
  expect(screen.getByText('GitHub이 답하지 않았습니다')).toBeInTheDocument()
})

it('화면을 그리다 난 오류는 빈 화면 대신 안내를 보여 준다', async () => {
  window.location.hash = '#/analyses/BROKEN'
  const quiet = console.error
  console.error = () => {}
  try {
    // 꼭 있어야 하는 값이 빠진 응답: 화면이 그리다 넘어진다
    render(<App api={fakeApi({}, [], { getAnalysis: async () => ({ id: 'BROKEN', status: 'done' }) as unknown as Analysis })} />)
    expect(await screen.findByText(/화면을 그리는 중에 오류가 났습니다/)).toBeInTheDocument()
    expect(screen.getByText('첫 화면으로')).toBeInTheDocument()
  } finally {
    console.error = quiet
  }
})

it('AI가 연결돼 있지 않거나 답하지 못하면 멈추지 않고 AI 없이 만든 결과로 이어 간다', async () => {
  window.location.hash = '#/new?project=shop&a=feature/a&b=feature/b'
  const calls: string[] = []
  const made = { ...analysis(), id: 'B1', projectId: 'shop', domain: 'custom', status: 'done', engine: { tool: 'mergeguard', model: 'builtin-1' } } as Analysis
  const api = fakeApi({}, [], {
    listProjects: async () => [mine],
    listAnalyses: async () => [],
    getAi: async () => ({ connected: true, provider: 'openrouter', title: 'OpenRouter', model: 'm', providers: [] }),
    getProject: async () => detail('human'),
    getRules: async () => rules('adopted'),
    createAnalysis: async (req) => {
      calls.push(req.engine ?? 'claude-code')
      if (req.engine === 'connected') throw new ApiError(502, 'AI_FAILED', 'AI 서비스가 답하지 않았습니다')
      return made
    },
    getAnalysis: async () => made,
  })
  render(<App api={api} />)
  await userEvent.click(await screen.findByRole('button', { name: /연결한 AI에게 맡기기/ }))
  expect(await screen.findByText('AI 없이 만들었습니다.')).toBeInTheDocument()
  expect(calls).toEqual(['connected', 'builtin'])
  expect(window.location.hash).toBe('#/analyses/B1?without=AI_FAILED')
  expect(screen.getByText('AI가 왜 답하지 못했는지 보기')).toHaveAttribute('href', '#/help/errors/AI_FAILED?from=%2Fanalyses%2FB1')
  expect(screen.queryByRole('alert')).not.toBeInTheDocument()
})

it('AI와 상관없는 오류는 AI 없는 길로 넘기지 않고 그대로 알린다', async () => {
  window.location.hash = '#/new?project=shop&a=feature/a&b=feature/b'
  const calls: string[] = []
  const api = fakeApi({}, [], {
    listProjects: async () => [mine],
    listAnalyses: async () => [],
    getAi: async () => ({ connected: true, provider: 'openrouter', title: 'OpenRouter', model: 'm', providers: [] }),
    getProject: async () => detail('human'),
    getRules: async () => rules('adopted'),
    createAnalysis: async (req) => {
      calls.push(req.engine ?? 'claude-code')
      throw new ApiError(409, 'BRANCH_MOVED', '브랜치에 새 커밋이 올라왔습니다')
    },
  })
  render(<App api={api} />)
  await userEvent.click(await screen.findByRole('button', { name: /연결한 AI에게 맡기기/ }))
  expect(await screen.findByText('브랜치에 새 커밋이 올라왔습니다')).toBeInTheDocument()
  expect(calls).toEqual(['connected'])
  expect(screen.getByText('해결 방법 보기')).toBeInTheDocument()
})

it('연결한 AI의 분석이 나중에 실패해도 같은 브랜치로 AI 없이 이어 갈 수 있다', async () => {
  window.location.hash = '#/analyses/F1'
  const calls: string[] = []
  const failed = { ...analysis(), id: 'F1', projectId: 'shop', domain: 'custom', status: 'failed', engine: { tool: 'openrouter', model: 'm' }, error: { code: 'AI_FAILED', message: 'AI의 답이 약속한 형식(JSON)이 아니었습니다' }, proposals: [] } as unknown as Analysis
  const made = { ...analysis(), id: 'B2', projectId: 'shop', domain: 'custom', status: 'done', engine: { tool: 'mergeguard', model: 'builtin-1' } } as Analysis
  const api = fakeApi({}, [], {
    getAnalysis: async (id) => (id === 'F1' ? failed : made),
    getRules: async () => rules('adopted'),
    createAnalysis: async (req) => {
      calls.push(`${req.engine}:${req.a}:${req.b}`)
      return made
    },
  })
  render(<App api={api} />)
  expect(await screen.findByText(/AI 서비스가 답하지 않았거나/)).toBeInTheDocument()
  await userEvent.click(screen.getByRole('button', { name: 'AI 없이 이어 가기' }))
  expect(await screen.findByText('AI 없이 만들었습니다.')).toBeInTheDocument()
  expect(calls).toEqual([`builtin:${failed.refs.a}:${failed.refs.b}`])
})

it('안내 글의 포트는 화면이 열린 포트로 채우고, 포트가 없는 주소에서는 8080을 쓴다', () => {
  expect(fillPort('http://127.0.0.1:{port}, --server.port={otherPort}', '8090')).toBe('http://127.0.0.1:8090, --server.port=8091')
  expect(fillPort('lsof -iTCP:{port}', '')).toBe('lsof -iTCP:8080')
  // 화면에 나가는 안내에는 채우지 않은 자리가 남지 않는다
  for (const g of GUIDES) {
    const text = [g.cause, ...g.steps, ...Object.values(g.stepsByOs ?? {}).flat()].join('\n')
    expect(text, g.code).not.toMatch(/\{(port|otherPort)\}/)
  }
})
