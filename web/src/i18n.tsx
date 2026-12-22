import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'

/** 화면 언어. 한국어가 원문이고 영어는 옮긴 것이다 */
export type Lang = 'ko' | 'en'
export const LANGS: [Lang, string][] = [
  ['ko', '한국어'],
  ['en', 'English'],
]

const KEY = 'mergeguard.lang'

/** 고른 적이 있으면 그 언어, 없으면 브라우저 언어가 한국어일 때만 한국어, 그 밖에는 영어 */
export function initialLang(): Lang {
  try {
    const v = window.localStorage.getItem(KEY)
    if (v === 'ko' || v === 'en') return v
  } catch {
    // 저장소를 못 쓰는 브라우저에서는 브라우저 언어만 본다
  }
  const nav = typeof navigator === 'undefined' ? '' : navigator.language || ''
  return /^ko\b/i.test(nav) ? 'ko' : 'en'
}

interface LangState {
  lang: Lang
  setLang: (l: Lang) => void
}
// Provider 밖(화면 하나만 그리는 테스트 등)에서는 원문인 한국어로 보인다
const LangContext = createContext<LangState>({ lang: 'ko', setLang: () => {} })

export function LangProvider({ children }: { children: ReactNode }) {
  const [lang, set] = useState<Lang>(initialLang)
  useEffect(() => {
    document.documentElement.lang = lang
  }, [lang])
  const setLang = useCallback((l: Lang) => {
    set(l)
    try {
      window.localStorage.setItem(KEY, l)
    } catch {
      // 저장하지 못해도 이번에 켠 동안은 고른 언어로 보인다
    }
  }, [])
  const value = useMemo(() => ({ lang, setLang }), [lang, setLang])
  return <LangContext.Provider value={value}>{children}</LangContext.Provider>
}

export function useLang(): LangState {
  return useContext(LangContext)
}

/** 글을 쓰는 자리에서 두 언어를 나란히 적는다: t('도움말', 'Help'). 영어를 아직 옮기지 않은 화면은 이 함수를 쓰지 않고 한국어로 남는다 */
export function useT(): <T>(ko: T, en: T) => T {
  const { lang } = useLang()
  return useCallback(<T,>(ko: T, en: T): T => (lang === 'en' ? en : ko), [lang])
}
