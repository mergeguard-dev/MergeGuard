import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react'
import type { MergeGuardApi } from './api'
import type { Analysis, RunDetail } from './api/types'
import { isTerminal } from './model/run'

export const ApiContext = createContext<MergeGuardApi | null>(null)

export function useApi(): MergeGuardApi {
  const api = useContext(ApiContext)
  if (!api) throw new Error('ApiContext 없음')
  return api
}

export type Async<T> = { state: 'loading' } | { state: 'error'; error: Error } | { state: 'ready'; data: T }

export function useAsync<T>(fn: () => Promise<T>, deps: unknown[]): [Async<T>, () => void] {
  const [s, setS] = useState<Async<T>>({ state: 'loading' })
  const [tick, setTick] = useState(0)
  useEffect(() => {
    let alive = true
    setS({ state: 'loading' })
    fn().then(
      (data) => alive && setS({ state: 'ready', data }),
      (error: Error) => alive && setS({ state: 'error', error }),
    )
    return () => {
      alive = false
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, tick])
  return [s, useCallback(() => setTick((t) => t + 1), [])]
}

/** server/API.md: 끝날 때까지 2초 간격으로 다시 읽는다. */
export const POLL_MS = 2000

export function useRun(runId: string): Async<RunDetail> {
  const api = useApi()
  const [s, setS] = useState<Async<RunDetail>>({ state: 'loading' })
  const timer = useRef<number | undefined>(undefined)
  useEffect(() => {
    let alive = true
    setS({ state: 'loading' })
    const load = () =>
      api.getRun(runId).then(
        (data) => {
          if (!alive) return
          setS({ state: 'ready', data })
          if (!isTerminal(data)) timer.current = window.setTimeout(load, POLL_MS)
        },
        (error: Error) => alive && setS({ state: 'error', error }),
      )
    load()
    return () => {
      alive = false
      window.clearTimeout(timer.current)
    }
  }, [api, runId])
  return s
}

/** 분석은 Claude Code가 밖에서 채우므로 끝날 때까지 다시 읽는다. 결정 뒤에는 set으로 서버 응답을 바로 반영한다. */
export function useAnalysis(id: string): [Async<Analysis>, (a: Analysis) => void] {
  const api = useApi()
  const [s, setS] = useState<Async<Analysis>>({ state: 'loading' })
  useEffect(() => {
    let alive = true
    let timer: number | undefined
    setS({ state: 'loading' })
    const load = () =>
      api.getAnalysis(id).then(
        (data) => {
          if (!alive) return
          setS({ state: 'ready', data })
          // done 뒤에도 원인 설명과 수정안이 더 붙을 수 있어 천천히 확인한다
          if (data.status !== 'failed') timer = window.setTimeout(load, data.status === 'done' ? POLL_MS * 5 : POLL_MS)
        },
        (error: Error) => alive && setS({ state: 'error', error }),
      )
    load()
    return () => {
      alive = false
      window.clearTimeout(timer)
    }
  }, [api, id])
  return [s, useCallback((data: Analysis) => setS({ state: 'ready', data }), [])]
}

export const DOCKER_POLL_MS = 15_000

/**
 * 점검에 필요한 Docker가 꺼져 있는가. on인 동안 되풀이해 묻고, 다른 창을 보다 돌아오면 바로 다시 묻는다.
 * 묻지 못했으면(예전 서버, 서버가 꺼짐) 꺼졌다고 말하지 않는다.
 */
export function useDockerOff(api: MergeGuardApi, on: boolean): boolean {
  const [off, setOff] = useState(false)
  useEffect(() => {
    if (!on || !api.getDocker) {
      setOff(false)
      return
    }
    let alive = true
    const ask = () => {
      if (document.hidden) return
      api.getDocker!().then(
        (d) => alive && setOff(!!d?.needed && d.available === false),
        () => alive && setOff(false),
      )
    }
    ask()
    const timer = window.setInterval(ask, DOCKER_POLL_MS)
    document.addEventListener('visibilitychange', ask)
    return () => {
      alive = false
      window.clearInterval(timer)
      document.removeEventListener('visibilitychange', ask)
    }
  }, [api, on])
  return off
}

export type Theme = 'system' | 'light' | 'dark'
export function useTheme(): [Theme, (t: Theme) => void] {
  const [t, setT] = useState<Theme>(() => {
    const v = window.localStorage?.getItem('mergeguard-theme')
    return v === 'light' || v === 'dark' ? v : 'system'
  })
  useEffect(() => {
    if (t === 'system') {
      document.documentElement.removeAttribute('data-theme')
      window.localStorage?.removeItem('mergeguard-theme')
    } else {
      document.documentElement.dataset.theme = t
      window.localStorage?.setItem('mergeguard-theme', t)
    }
  }, [t])
  return [t, setT]
}
