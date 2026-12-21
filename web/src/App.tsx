import { useEffect, useMemo } from 'react'
import { createApi, type MergeGuardApi } from './api'
import { ApiContext, useAsync, useTheme, type Theme } from './hooks'
import { href, navigate, useRoute } from './router'
import { AnalysisScreen } from './screens/AnalysisScreen'
import { ProjectScreen } from './screens/ProjectScreen'
import { RunCompare } from './screens/RunCompare'
import { RunDetailScreen } from './screens/RunDetail'
import { RunList } from './screens/RunList'
import { RunSetup } from './screens/RunSetup'
import { SettingsScreen } from './screens/SettingsScreen'
import { Empty, Icon } from './components/ui'
import { ErrorBoundary } from './components/Guide'
import { currentPath, guidePath, markStartSeen, rememberError, startSeen } from './guides/guides'
import { ErrorGuideScreen, HelpScreen, StartGuideScreen } from './screens/GuideScreens'
import { PairScreen } from './screens/booking'

const THEMES: [Theme, string, 'monitor' | 'sun' | 'moon'][] = [
  ['system', '시스템 설정 따르기', 'monitor'],
  ['light', '밝은 화면', 'sun'],
  ['dark', '어두운 화면', 'moon'],
]

export default function App({ api: injected }: { api?: MergeGuardApi }) {
  const api = useMemo(() => injected ?? createApi(), [injected])
  const route = useRoute()
  const [theme, setTheme] = useTheme()
  const [sys] = useAsync(() => api.getSystem?.() ?? Promise.resolve(null), [api])
  const weak = sys.state === 'ready' && sys.data?.isolation === 'process'
  // 처음 켠 사람에게는 한 번, 단계별 안내를 먼저 보여 준다. 저장된 기록만 보는 화면에는 할 일이 없으므로 띄우지 않는다
  useEffect(() => {
    if (api.mode === 'http' && route.name === 'list' && !startSeen()) {
      markStartSeen()
      navigate('/start')
    }
  }, [api, route.name])
  // 어디서도 잡지 않은 요청 오류가 조용히 사라지지 않게, 그 오류의 안내 화면으로 보낸다
  useEffect(() => {
    const on = (ev: PromiseRejectionEvent) => {
      const e = ev.reason as { code?: unknown; message?: string; details?: string[] } | null
      if (!e || typeof e.code !== 'string') return
      ev.preventDefault()
      rememberError({ code: e.code, message: e.message, details: e.details })
      navigate(guidePath(e.code, currentPath()))
    }
    window.addEventListener('unhandledrejection', on)
    return () => window.removeEventListener('unhandledrejection', on)
  }, [])
  const hash = typeof window === 'undefined' ? '' : window.location.hash.replace(/^#/, '') || '/'
  return (
    <ApiContext.Provider value={api}>
      <div className="app">
        <header className="topbar">
          <div className="topbar-in">
            <a className="brand" href={href('/')}>
              <span className="brand-mark" aria-hidden>
                <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden>
                  <path className="la" d="M3 6c6 0 6 6 12 6" />
                  <path className="lb" d="M3 18c6 0 6-6 12-6" />
                  <circle cx="18.5" cy="12" r="3" />
                </svg>
              </span>
              MergeGuard
            </a>
            <nav aria-label="주 메뉴">
              <a className={route.name === 'list' ? 'active' : ''} aria-current={route.name === 'list' ? 'page' : undefined} href={href('/')}>
                내 저장소와 이력
              </a>
              <a className={route.name === 'new' ? 'active' : ''} aria-current={route.name === 'new' ? 'page' : undefined} href={href('/new')}>
                병합 전 점검
              </a>
              {api.mode === 'http' && (
                <a className={route.name === 'settings' ? 'active' : ''} aria-current={route.name === 'settings' ? 'page' : undefined} href={href('/settings')}>
                  연결
                </a>
              )}
              {api.mode === 'http' && (
                <a
                  className={route.name === 'start' || route.name === 'help' || route.name === 'errorGuide' ? 'active' : ''}
                  aria-current={route.name === 'start' ? 'page' : undefined}
                  href={href('/start')}
                >
                  도움말
                </a>
              )}
            </nav>
            <div className="topbar-end">
              {api.mode === 'fixtures' && (
                <span className="mode" title="runs/ 실행 기록 사본을 읽기 전용으로 표시">
                  저장된 기록 보기
                </span>
              )}
              <div className="theme" role="group" aria-label="화면 테마">
                {THEMES.map(([t, label, icon]) => (
                  <button key={t} aria-pressed={theme === t} aria-label={label} title={label} onClick={() => setTheme(t)}>
                    <Icon name={icon} />
                  </button>
                ))}
              </div>
            </div>
          </div>
        </header>
        <main className="main">
          {weak && (
            <div className="banner banner-warn isolation-note" role="status">
              <strong>약한 격리로 실행 중입니다.</strong>
              <span>
                Docker가 꺼져 있어 점검하는 앱을 컨테이너 대신 이 PC의 프로세스로 실행합니다. 점검하는 앱이 네트워크와 이 PC의 파일에 닿을 수 있고, DB처럼 함께 띄울 서비스는 쓸 수
                없습니다. 컨테이너로 격리하려면 Docker를 켜고 MergeGuard를 다시 시작하세요.
              </span>
            </div>
          )}
          <ErrorBoundary resetKey={hash}>
            {route.name === 'list' && <RunList />}
            {route.name === 'examples' && <RunList examples />}
            {route.name === 'new' && <RunSetup params={route.params} />}
            {route.name === 'compare' && <RunCompare key={route.runId} runId={route.runId} />}
            {route.name === 'detail' && <RunDetailScreen key={route.runId} runId={route.runId} params={route.params} />}
            {route.name === 'pair' && <PairScreen params={route.params} />}
            {route.name === 'analysis' && <AnalysisScreen key={route.id} id={route.id} without={route.params.get('without')} />}
            {route.name === 'project' && <ProjectScreen key={route.id} id={route.id} />}
            {route.name === 'settings' && <SettingsScreen params={route.params} />}
            {route.name === 'start' && <StartGuideScreen />}
            {route.name === 'help' && <HelpScreen />}
            {route.name === 'errorGuide' && <ErrorGuideScreen key={route.code} code={route.code} params={route.params} />}
            {route.name === 'notFound' && (
              <Empty title="없는 화면입니다">
                <a href={href('/')}>처음으로</a>
              </Empty>
            )}
          </ErrorBoundary>
        </main>
      </div>
    </ApiContext.Provider>
  )
}
