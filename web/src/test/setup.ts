import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, beforeEach } from 'vitest'

afterEach(() => cleanup())

window.scrollTo = () => {}

// 첫 실행 안내는 처음 한 번만 뜬다. 다른 화면의 테스트는 이미 본 사람으로 시작하고, 안내를 보는 테스트만 이 값을 지운다
beforeEach(() => window.localStorage.setItem('mergeguard.start.seen', '1'))

// 테스트 브라우저의 언어는 영어다. 화면 글은 한국어가 원문이므로 한국어를 고른 사람으로 시작하고, 영어를 보는 테스트만 이 값을 바꾼다
beforeEach(() => window.localStorage.setItem('mergeguard.lang', 'ko'))
