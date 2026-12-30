import { useEffect, useMemo, useState } from 'react'
import { createApi, type MergeGuardApi } from './api'
import type { SystemInfo } from './api/client'
import { ApiContext, useAsync, useDockerOff, useTheme, type Theme } from './hooks'
import { href, navigate, useRoute } from './router'
import { AnalysisScreen } from './screens/AnalysisScreen'
import { ProjectScreen } from './screens/ProjectScreen'
import { RunCompare } from './screens/RunCompare'
import { BatchScreen } from './screens/BatchScreen'
import { RunDetailScreen } from './screens/RunDetail'
import { RunList } from './screens/RunList'
import { RunSetup } from './screens/RunSetup'
import { SettingsScreen } from './screens/SettingsScreen'
import { ActionButton, Empty, ErrorBox, Icon } from './components/ui'
import { ErrorBoundary } from './components/Guide'
import { currentPath, guidePath, markStartSeen, rememberError, startSeen } from './guides/guides'
import { ErrorGuideScreen, HelpScreen, StartGuideScreen } from './screens/GuideScreens'
import { HowtoScreen } from './screens/HowtoScreen'
import { PairScreen } from './screens/booking'
import { LANGS, LangProvider, useLang, useT } from './i18n'

const THEMES: [Theme, string, string, 'monitor' | 'sun' | 'moon'][] = [
  ['system', '시스템 설정 따르기', 'Follow system setting', 'monitor'],
  ['light', '밝은 화면', 'Light', 'sun'],
  ['dark', '어두운 화면', 'Dark', 'moon'],
]

export default function App({ api }: { api?: MergeGuardApi }) {
  return (
    <LangProvider>
      <Shell api={api} />
    </LangProvider>
  )
}

function Shell({ api: injected }: { api?: MergeGuardApi }) {
  const t = useT()
  const { lang, setLang } = useLang()
  const api = useMemo(() => injected ?? createApi(), [injected])
  const route = useRoute()
  const [theme, setTheme] = useTheme()
  const [sys] = useAsync(() => api.getSystem?.() ?? Promise.resolve(null), [api])
  // 확인하거나 취소한 뒤에는 서버가 돌려준 새 상태를 바로 쓴다
  const [decided, setDecided] = useState<SystemInfo | null>(null)
  const [weakErr, setWeakErr] = useState<Error | null>(null)
  const system = decided ?? (sys.state === 'ready' ? sys.data : null)
  const isolation = system?.isolation
  const asked = !!system?.isolationAsked
  // 점검을 시작할 수 있는 화면에서만 알린다. 지난 결과를 읽을 때는 Docker가 필요 없다
  const dockerOff = useDockerOff(api, ['list', 'examples', 'new', 'project'].includes(route.name))
  const decideWeak = (confirm: boolean) => async () => {
    setWeakErr(null)
    try {
      setDecided(await api.setWeakIsolation!(confirm))
    } catch (e) {
      setWeakErr(e as Error)
    }
  }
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
            <nav aria-label={t('주 메뉴', 'Main menu')}>
              <a className={route.name === 'list' ? 'active' : ''} aria-current={route.name === 'list' ? 'page' : undefined} href={href('/')}>
                {t('내 저장소와 이력', 'My repositories')}
              </a>
              <a className={route.name === 'new' ? 'active' : ''} aria-current={route.name === 'new' ? 'page' : undefined} href={href('/new')}>
                {t('병합 전 점검', 'Check before merge')}
              </a>
              {api.mode === 'http' && (
                <a className={route.name === 'settings' ? 'active' : ''} aria-current={route.name === 'settings' ? 'page' : undefined} href={href('/settings')}>
                  {t('연결', 'Connections')}
                </a>
              )}
              {api.mode === 'http' && (
                <a
                  className={route.name === 'start' || route.name === 'help' || route.name === 'howto' || route.name === 'errorGuide' ? 'active' : ''}
                  aria-current={route.name === 'start' ? 'page' : undefined}
                  href={href('/start')}
                >
                  {t('도움말', 'Help')}
                </a>
              )}
              {api.mode === 'fixtures' && (
                <a className={route.name === 'howto' ? 'active' : ''} aria-current={route.name === 'howto' ? 'page' : undefined} href={href('/howto')}>
                  {t('사용법 영상', 'How-to videos')}
                </a>
              )}
            </nav>
            <div className="topbar-end">
              {api.mode === 'fixtures' && (
                <span className="mode" title={t('runs/ 실행 기록 사본을 읽기 전용으로 표시', 'Read-only copy of the run records in runs/')}>
                  {t('저장된 기록 보기', 'Saved records')}
                </span>
              )}
              <div className="lang" role="group" aria-label={t('화면 언어', 'Language')}>
                {LANGS.map(([l, name]) => (
                  <button key={l} lang={l} aria-pressed={lang === l} aria-label={name} title={name} onClick={() => setLang(l)}>
                    {l === 'ko' ? '한' : 'EN'}
                  </button>
                ))}
              </div>
              <div className="theme" role="group" aria-label={t('화면 테마', 'Theme')}>
                {THEMES.map(([th, ko, en, icon]) => (
                  <button key={th} aria-pressed={theme === th} aria-label={t(ko, en)} title={t(ko, en)} onClick={() => setTheme(th)}>
                    <Icon name={icon} />
                  </button>
                ))}
              </div>
            </div>
          </div>
        </header>
        <main className="main">
          {lang === 'en' && route.name !== 'start' && route.name !== 'help' && route.name !== 'howto' && (
            <p className="lang-note" role="note">
              English covers the menu, the getting-started guide and Help so far. Other screens and error guides are still in Korean.
            </p>
          )}
          {system?.git === false && (
            <div className="banner banner-warn git-note" role="alert">
              <strong>Git이 필요합니다.</strong>
              <span>
                이 PC에서 Git을 찾지 못했습니다. 화면과 설정, AI 연결은 그대로 쓸 수 있지만, 저장소를 불러오거나 점검하려면 Git이 있어야 합니다. Windows는{' '}
                <code>winget install Git.Git</code>, macOS는 <code>xcode-select --install</code>, Linux는 배포판의 git 꾸러미로 설치한 뒤 MergeGuard를 다시 시작하세요.
              </span>
              <a className="btn btn-sm" href={`#${guidePath('GIT_MISSING')}`}>
                자세한 안내
              </a>
            </div>
          )}
          {dockerOff && (
            <div className="banner banner-warn docker-note" role="alert">
              <strong>{t('Docker에 연결할 수 없습니다.', 'Cannot reach Docker.')}</strong>
              <span>
                {t(
                  '점검은 Docker 컨테이너에서 돌기 때문에 지금 시작하면 끝내지 못합니다. Docker가 꺼져 있으면 켜세요. 연결되면 이 알림은 저절로 사라지고, MergeGuard를 다시 시작할 필요는 없습니다.',
                  'Checks run in Docker containers, so a check started now cannot finish. If Docker is off, start it. This notice goes away by itself once Docker is reachable, and you do not need to restart MergeGuard.',
                )}
              </span>
              <a className="btn btn-sm" href={`#${guidePath('ISOLATION_UNAVAILABLE')}`}>
                {t('자세한 안내', 'Details')}
              </a>
            </div>
          )}
          {isolation === 'process' && (
            <div className="banner banner-warn isolation-note" role="status">
              <strong>{t('약한 격리로 실행 중입니다.', 'Running with weak isolation.')}</strong>
              <span>
                {t(
                  'Docker가 꺼져 있어 점검하는 앱을 컨테이너 대신 이 PC의 프로세스로 실행합니다. 네트워크, 이 PC의 파일, 자원 사용에 제한이 없고 DB처럼 함께 띄울 서비스는 쓸 수 없습니다. 믿을 수 있는 저장소에만 쓰세요. 컨테이너로 격리하려면 Docker를 켜고 MergeGuard를 다시 시작하세요.',
                  'Docker is off, so the app under check runs as a process on this computer instead of in a container. Nothing limits its network, file or resource use, and companion services such as a database are unavailable. Use it only on repositories you trust. To isolate with containers, start Docker and restart MergeGuard.',
                )}
              </span>
              {asked && api.setWeakIsolation && (
                <ActionButton className="btn btn-sm" busyLabel={t('취소하는 중…', 'Cancelling…')} run={decideWeak(false)}>
                  {t('확인 취소', 'Withdraw confirmation')}
                </ActionButton>
              )}
              {weakErr && <ErrorBox error={weakErr} title={t('바꾸지 못했습니다', 'Could not change it')} />}
            </div>
          )}
          {isolation === 'unconfirmed' && (
            <div className="banner banner-warn isolation-note" role="alert">
              <strong>{t('Docker가 꺼져 있어 점검을 막아 두었습니다.', 'Docker is off, so checks are blocked.')}</strong>
              <span>
                {t(
                  'Docker 없이도 점검할 수 있지만 격리가 약합니다. 점검하는 앱이 컨테이너 대신 이 PC의 프로세스로 돌고, 네트워크, 이 PC의 파일, 자원 사용에 제한이 없습니다. 믿을 수 있는 저장소에만 쓰세요. 확인하면 이 PC에 기억하고 다음부터 묻지 않습니다. 컨테이너로 격리하려면 확인하지 말고 Docker를 켠 뒤 MergeGuard를 다시 시작하세요.',
                  'You can check without Docker, but isolation is weak: the app under check runs as a process on this computer, with no limit on its network, file or resource use. Use it only on repositories you trust. Your confirmation is remembered on this computer and you are not asked again. To isolate with containers, do not confirm; start Docker and restart MergeGuard.',
                )}{' '}
                {t('Docker가 없다면', 'If you do not have Docker, install')}{' '}
                <a href="https://docs.docker.com/desktop/" target="_blank" rel="noreferrer">
                  Docker Desktop
                </a>
                {t('을 설치하세요.', '.')}
              </span>
              {api.setWeakIsolation && (
                <ActionButton className="btn" busyLabel={t('적는 중…', 'Saving…')} run={decideWeak(true)}>
                  {t('약한 격리로 점검하기', 'Check with weak isolation')}
                </ActionButton>
              )}
              {weakErr && <ErrorBox error={weakErr} title={t('확인을 적지 못했습니다', 'Could not save your confirmation')} />}
            </div>
          )}
          <ErrorBoundary resetKey={hash}>
            {route.name === 'list' && <RunList />}
            {route.name === 'examples' && <RunList examples />}
            {route.name === 'new' && <RunSetup params={route.params} />}
            {route.name === 'compare' && <RunCompare key={route.runId} runId={route.runId} />}
            {route.name === 'detail' && <RunDetailScreen key={route.runId} runId={route.runId} params={route.params} />}
            {route.name === 'batch' && <BatchScreen key={route.id} id={route.id} />}
            {route.name === 'pair' && <PairScreen params={route.params} />}
            {route.name === 'analysis' && <AnalysisScreen key={route.id} id={route.id} without={route.params.get('without')} />}
            {route.name === 'project' && <ProjectScreen key={route.id} id={route.id} />}
            {route.name === 'settings' && <SettingsScreen params={route.params} />}
            {route.name === 'start' && <StartGuideScreen />}
            {route.name === 'help' && <HelpScreen />}
            {route.name === 'howto' && <HowtoScreen id={route.id} />}
            {route.name === 'errorGuide' && <ErrorGuideScreen key={route.code} code={route.code} params={route.params} />}
            {route.name === 'notFound' && (
              <Empty title={t('없는 화면입니다', 'This screen does not exist')}>
                <a href={href('/')}>{t('처음으로', 'Back to the first screen')}</a>
              </Empty>
            )}
          </ErrorBoundary>
        </main>
      </div>
    </ApiContext.Provider>
  )
}
