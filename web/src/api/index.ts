import type { MergeGuardApi } from './client'
import { createFixtureApi } from './fixtures'
import { createHttpApi } from './http'

/**
 * 모드 선택: ?mode=fixtures 또는 VITE_API_MODE=fixtures 이면 고정 기록,
 * 그 밖에는 실행 서버(/api). 시연 중 서버가 꺼져도 고정 기록으로 결과를 보여 줄 수 있다.
 */
export function createApi(): MergeGuardApi {
  const q = new URLSearchParams(window.location.search).get('mode')
  const mode = q ?? import.meta.env.VITE_API_MODE ?? 'http'
  return mode === 'fixtures' ? createFixtureApi() : createHttpApi(import.meta.env.VITE_API_BASE ?? '')
}

export type { MergeGuardApi } from './client'
export { ApiError } from './client'
