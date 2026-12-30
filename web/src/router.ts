import { useEffect, useState } from 'react'

/** 의존성 없이 쓰는 해시 라우터. 정적 파일로 열어도 새로고침에 안전하다. */
export type Route =
  | { name: 'list' }
  | { name: 'examples' }
  | { name: 'new'; params: URLSearchParams }
  | { name: 'compare'; runId: string }
  | { name: 'detail'; runId: string; params: URLSearchParams }
  | { name: 'batch'; id: string }
  | { name: 'pair'; params: URLSearchParams }
  | { name: 'analysis'; id: string; params: URLSearchParams }
  | { name: 'project'; id: string }
  | { name: 'settings'; params: URLSearchParams }
  | { name: 'start' }
  | { name: 'help' }
  | { name: 'howto'; id?: string }
  | { name: 'errorGuide'; code: string; params: URLSearchParams }
  | { name: 'notFound' }

export function parseRoute(hash: string): Route {
  const raw = hash.replace(/^#/, '') || '/'
  const [path, query = ''] = raw.split('?')
  const params = new URLSearchParams(query)
  const parts = path.split('/').filter(Boolean).map(decodeURIComponent)
  if (parts.length === 0 || (parts.length === 1 && parts[0] === 'runs')) return { name: 'list' }
  if (parts[0] === 'examples' && parts.length === 1) return { name: 'examples' }
  if (parts[0] === 'new') return { name: 'new', params }
  if (parts[0] === 'pair') return { name: 'pair', params }
  if (parts[0] === 'settings' && parts.length === 1) return { name: 'settings', params }
  if (parts[0] === 'start' && parts.length === 1) return { name: 'start' }
  if (parts[0] === 'help' && parts.length === 1) return { name: 'help' }
  if (parts[0] === 'howto' && parts.length <= 2) return { name: 'howto', id: parts[1] }
  if (parts[0] === 'help' && parts[1] === 'errors' && parts.length === 3) return { name: 'errorGuide', code: parts[2], params }
  if (parts[0] === 'analyses' && parts.length === 2) return { name: 'analysis', id: parts[1], params }
  if (parts[0] === 'projects' && parts.length === 2) return { name: 'project', id: parts[1] }
  if (parts[0] === 'batches' && parts.length === 2) return { name: 'batch', id: parts[1] }
  if (parts[0] === 'runs' && parts.length === 2) return { name: 'compare', runId: parts[1] }
  if (parts[0] === 'runs' && parts.length === 3 && parts[2] === 'detail') return { name: 'detail', runId: parts[1], params }
  return { name: 'notFound' }
}

export function href(path: string) {
  return `#${path}`
}

export function navigate(path: string) {
  window.location.hash = path
}

export function useRoute(): Route {
  const [route, setRoute] = useState(() => parseRoute(window.location.hash))
  useEffect(() => {
    const on = () => {
      setRoute(parseRoute(window.location.hash))
      window.scrollTo(0, 0)
    }
    window.addEventListener('hashchange', on)
    return () => window.removeEventListener('hashchange', on)
  }, [])
  return route
}
