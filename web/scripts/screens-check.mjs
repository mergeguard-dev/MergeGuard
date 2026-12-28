// 켜져 있는 서버의 화면을 그 PC의 브라우저로 열어 보고 찍는다(윈도우 CI에서 Edge로 쓴다). 아무것도 바꾸지 않는다.
//   node scripts/screens-check.mjs <서버 주소> <기대 판정 글> [스크린숏 폴더]
// 순서: 첫 화면(프로젝트 목록) → 프로젝트 화면 → 가장 최근 점검의 결과 화면 → 사용법 → 도움말.
// 먼저 점검을 한 번 끝낸 서버여야 한다(tools/e2e-noai.sh 뒤). 브라우저는 E2E_CHANNEL(기본 chrome, 윈도우에서는 msedge).
// 화면이 뜨지 않거나, 페이지 오류나 서버 5xx가 나거나, 결과 화면에 기대한 판정 글이 없으면 실패한다.
import { chromium } from 'playwright-core'
import { mkdirSync } from 'node:fs'
import { join } from 'node:path'

const [base, expectText, outDir = 'screens'] = process.argv.slice(2)
if (!expectText) {
  console.error('사용법: node scripts/screens-check.mjs <서버 주소> <기대 판정 글> [스크린숏 폴더]')
  process.exit(64)
}
mkdirSync(outDir, { recursive: true })

const runs = await (await fetch(`${base}/api/runs`)).json()
const done = runs.filter((r) => r.status === "done")
if (done.length === 0) {
  console.error('::error::끝난 점검이 없습니다. 점검을 한 번 끝낸 뒤에 돌립니다')
  process.exit(1)
}
const run = done.sort((a, b) => String(b.runId).localeCompare(String(a.runId)))[0]

const browser = await chromium.launch({ channel: process.env.E2E_CHANNEL || 'chrome', headless: true })
const page = await browser.newPage({ viewport: { width: 1280, height: 900 }, deviceScaleFactor: 1, locale: 'ko-KR' })
const fatal = []
const warnings = []
page.on('pageerror', (e) => fatal.push(`페이지 오류: ${e.message}`))
page.on('response', (r) => r.status() >= 500 && fatal.push(`서버 ${r.status()}: ${r.request().method()} ${r.url()}`))
page.on('console', (m) => m.type() === 'error' && warnings.push(`콘솔 오류: ${m.text()}`))

let n = 0
const shot = async (name) => {
  n += 1
  const file = join(outDir, `${String(n).padStart(2, '0')}-${name}.png`)
  await page.screenshot({ path: file, fullPage: true })
  console.log(`  화면: ${file}`)
}
const step = async (title, fn) => {
  console.log(`== ${title}`)
  try {
    await fn()
    const box = page.locator('.error-box, [role=alert].error')
    if (await box.count()) throw new Error(`화면에 오류가 떴습니다: ${(await box.first().innerText()).slice(0, 500)}`)
  } catch (e) {
    await shot('실패').catch(() => undefined)
    console.error(`::error::${title}: ${e.message.split('\n')[0]}`)
    const text = await page.locator('body').innerText().catch(() => '')
    console.error('----- 그때 화면의 글 -----\n' + text.slice(0, 3000))
    await browser.close()
    process.exit(1)
  }
}

console.log(`브라우저: ${browser.version()} / ${await page.evaluate(() => navigator.userAgent)}`)

await step('1. 첫 화면에 프로젝트가 보인다', async () => {
  await page.goto(`${base}/#/`)
  // 처음 켠 브라우저에는 "처음 쓰는 방법"이 먼저 나온다. 목록으로 간다.
  await page.locator('ul.projects li, h1, h2').first().waitFor({ timeout: 30_000 })
  await page.goto(`${base}/#/`)
  await page.locator('ul.projects li').first().waitFor({ timeout: 30_000 })
  await shot('첫-화면')
})

await step(`2. 프로젝트 화면 (${run.projectId})`, async () => {
  await page.goto(`${base}/#/projects/${encodeURIComponent(run.projectId)}`)
  await page.getByRole('heading', { name: '점검 준비' }).waitFor({ timeout: 30_000 })
  await shot('프로젝트')
})

await step(`3. 결과 화면 (${run.runId})`, async () => {
  await page.goto(`${base}/#/runs/${encodeURIComponent(run.runId)}`)
  await page.locator('section.verdict:not(.verdict-busy)').waitFor({ timeout: 60_000 })
  // 결과의 그림은 천천히 그려지므로 다 그려진 뒤에 찍는다.
  await page.waitForTimeout(5000)
  await shot('결과')
  const text = await page.locator('main .page').innerText()
  console.log('----- 결과 화면 앞부분 -----\n' + text.slice(0, 800))
  if (!text.includes(expectText)) throw new Error(`결과 화면에 "${expectText}"가 없습니다`)
  // 한글이 깨지지 않았는지: 글자가 물음표나 대체 문자로 바뀌지 않아야 한다
  if (text.includes('\uFFFD')) throw new Error('결과 화면의 글자가 깨졌습니다')
})

for (const [name, path] of [['사용법', '/howto'], ['도움말', '/help']]) {
  await step(`${name} 화면`, async () => {
    await page.goto(`${base}/#${path}`)
    await page.locator('main h1, main h2').first().waitFor({ timeout: 30_000 })
    const text = await page.locator('main').innerText()
    if (text.trim().length < 200) throw new Error(`${name} 화면이 비어 있습니다`)
    await shot(name)
  })
}

await browser.close()
for (const w of warnings) console.log(`::warning::${w}`)
if (fatal.length) {
  for (const f of fatal) console.error(`::error::${f}`)
  process.exit(1)
}
console.log(`화면 ${n}장 확인: 통과`)
