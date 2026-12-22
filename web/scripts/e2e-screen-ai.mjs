// 처음 쓰는 사람처럼 실제 화면을 눌러, 이 PC의 무료 모델로 AI 초안을 받아 점검 결과까지 간다(CI의 screen-e2e-ai).
//   node scripts/e2e-screen-ai.mjs <서버 주소> <GitHub 주소> <브랜치 A> <브랜치 B> <지켜야 할 것> <스크린숏 폴더>
// 순서: 연결 화면에서 "무료 모델 설치하고 연결" 한 번 → 저장소 불러오기 → "AI에게 준비 맡기기"
//       → AI가 쓴 연결 파일 초안을 읽고 승인 → AI가 낸 규칙 후보를 읽고 승인 → 두 브랜치 골라 점검 → 결과.
// 작은 모델이라 초안의 품질은 합격 조건이 아니라 기록할 대상이다(auto-setup-live와 같다).
// E2E_AI=env면 서버를 켤 때 환경 변수(MERGEGUARD_AI_API_KEY)로 이미 연결된 AI(Claude API 등)를 쓴다(CI의 screen-e2e-claude).
//   키는 이 스크립트에 들어오지 않는다. 연결 화면에 연결된 것만 확인하고 찍는다.
//   - 화면이 멈추거나, 버튼이 없거나, 오류 상자가 뜨거나, 승인 전에 초안이 점검에 쓰이면 실패(종료 코드 1).
//   - 모델이 쓸 만한 초안을 못 써 자동 준비가 AI_FAILED로 끝나면 그 화면을 찍고 기록한 뒤 0으로 끝낸다.
//   - 연결 시험을 통과한 초안이면 승인해 실제 점검까지 가고, 판정은 무엇이든 기록한다.
import { chromium } from 'playwright-core'
import { mkdirSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'

const [base, repo, branchA, branchB, requirement, outDir = 'screens-ai'] = process.argv.slice(2)
if (!requirement) {
  console.error('사용법: node scripts/e2e-screen-ai.mjs <서버> <GitHub 주소> <A> <B> <지켜야 할 것> [스크린숏 폴더]')
  process.exit(64)
}
mkdirSync(outDir, { recursive: true })
const report = []
const note = (line) => {
  report.push(line)
  console.log(`AI-E2E ${line}`)
}

const browser = await chromium.launch({ channel: process.env.E2E_CHANNEL || 'chrome', headless: true })
const page = await browser.newPage({ viewport: { width: 1280, height: 900 }, deviceScaleFactor: 1, locale: 'ko-KR' })
const problems = []
page.on('pageerror', (e) => problems.push(`페이지 오류: ${e.message}`))
page.on('response', (r) => r.status() >= 500 && problems.push(`서버 ${r.status()}: ${r.request().method()} ${r.url()}`))

let n = 0
const shot = async (name) => {
  n += 1
  const file = join(outDir, `${String(n).padStart(2, '0')}-${name}.png`)
  await page.screenshot({ path: file, fullPage: true })
  console.log(`  화면: ${file}`)
}
const finish = async (code) => {
  await browser.close()
  for (const p of problems) console.log(`::warning::${p}`)
  writeFileSync(join(outDir, 'report.txt'), report.join('\n') + '\n')
  process.exit(code)
}
const step = async (title, fn) => {
  console.log(`== ${title}`)
  try {
    return await fn()
  } catch (e) {
    await shot('실패').catch(() => undefined)
    console.error(`::error::${title}: ${e.message.split('\n')[0]}`)
    console.error('----- 그때 화면의 글 -----\n' + (await page.locator('main').innerText().catch(() => '')).slice(0, 3000))
    note(`실패: ${title}`)
    await finish(1)
  }
}
const pickBranch = async (id, name) => {
  const input = page.locator(`#${id}`)
  await input.click()
  await input.fill(name)
  await page.getByRole('option', { name: new RegExp(`^${name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}`) }).first().click()
}
const project = () => page.getByRole('heading', { name: '점검 준비' }).locator('xpath=ancestor::section[1]')

const viaEnv = process.env.E2E_AI === 'env'
const who = viaEnv ? '연결한 AI' : '작은 모델'

if (viaEnv) {
  await step('1. 서버를 켤 때 준 환경 변수로 AI가 연결돼 있다', async () => {
    await page.goto(base + '/#/settings')
    const badge = page.getByText(/^연결됨: /).first()
    await badge.waitFor({ timeout: 30_000 })
    await page.getByText(/환경 변수\(MERGEGUARD_AI_API_KEY\)로 연결돼 있습니다/).waitFor({ timeout: 10_000 })
    note(`AI 연결: ${await badge.innerText()}`)
    await shot('AI-연결됨')
  })
} else await step('1. 연결 화면에서 무료 모델을 버튼 하나로 설치하고 연결한다', async () => {
  await page.goto(base + '/#/settings')
  const one = page.getByRole('button', { name: '무료 모델 설치하고 연결' })
  await one.waitFor({ timeout: 30_000 })
  await shot('연결-화면')
  const t0 = Date.now()
  await one.click()
  const connected = page.getByText(/모델로 연결돼 있습니다/)
  await connected.waitFor({ timeout: 30 * 60_000 })
  note(`무료 모델 연결: ${Math.round((Date.now() - t0) / 1000)}초, ${(await connected.innerText()).split(' ')[0]}`)
  await shot('무료-모델-연결됨')
})

await step('2. 저장소 주소를 넣어 불러온다', async () => {
  await page.goto(base + '/#/')
  // 첫 화면 대신 처음 쓰는 방법 안내가 나올 수 있다. 둘 중 먼저 나온 것을 보고 안내면 닫는다
  const close = page.getByRole('link', { name: '안내 닫고 첫 화면으로' })
  const input = page.getByLabel('GitHub 저장소 주소')
  await close.or(input).first().waitFor({ timeout: 30_000 })
  if (await close.isVisible()) await close.click()
  await input.fill(repo)
  await page.getByRole('button', { name: '불러오기' }).click()
  await page.waitForURL(/#\/projects\//, { timeout: 180_000 })
  await page.getByRole('heading', { name: '점검 준비' }).waitFor({ timeout: 30_000 })
  await shot('불러온-프로젝트')
})

const outcome = await step('3. AI에게 준비를 맡기고 끝날 때까지 기다린다', async () => {
  await page.getByLabel('자동 준비 브랜치 A').selectOption(branchA)
  await page.getByLabel('자동 준비 브랜치 B').selectOption(branchB)
  await page.getByPlaceholder(/쿠폰과 포인트를 함께 써도/).fill(requirement)
  await shot('AI-준비-맡기기')
  const t0 = Date.now()
  await page.getByRole('button', { name: 'AI에게 준비 맡기기' }).click()
  await page.locator('.setup [role=status]').first().waitFor({ timeout: 30_000 })
  await shot('AI-준비-중')
  await page.locator('.setup [role=status]').waitFor({ state: 'detached', timeout: 150 * 60_000 })
  await page.waitForTimeout(2000)
  note(`자동 준비: ${Math.round((Date.now() - t0) / 1000)}초`)
  await shot('AI-준비-끝')
  const text = await project().innerText()
  if (/자동 준비를 끝내지 못했습니다/.test(text)) {
    note(`자동 준비가 실패로 끝남(모델 품질로 기록): ${(text.match(/자동 준비를 끝내지 못했습니다[^\n]*/) || [''])[0]}`)
    return 'failed'
  }
  note(`연결 시험: ${/연결 시험 통과/.test(text) ? '통과' : '실패'}`)
  return /연결 시험 통과/.test(text) ? 'passed' : 'trial-failed'
})

if (outcome === 'failed') {
  // 실패를 알리고 AI 없이 이어 갈 길을 보여 주는지만 본다
  await step('3-1. 실패해도 AI 없이 이어 갈 길을 보여 준다', async () => {
    await page.getByText('AI 없이도 이어 갈 수 있습니다').waitFor()
    await page.getByText('화면에서 직접 쓰기').first().waitFor()
  })
  note(`결과: 모델이 쓸 만한 초안을 쓰지 못해 점검까지 가지 않음(${who}의 한계로 기록)`)
  await finish(0)
}

await step('4. AI가 쓴 연결 파일 초안은 승인 전에는 점검에 쓰이지 않고, 읽고 승인한다', async () => {
  const prep = project()
  await prep.getByText('AI 초안, 승인 필요').waitFor({ timeout: 10_000 })
  if (await page.getByRole('link', { name: '두 브랜치 골라 점검' }).count()) throw new Error('승인 전인데 점검을 시작할 수 있습니다')
  await prep.getByRole('button', { name: '연결 파일 승인' }).click()
  await prep.getByText('AI 초안을 승인함').waitFor({ timeout: 30_000 })
  await shot('연결-파일-승인')
})

const rules = await step('5. AI가 낸 규칙 후보를 읽고 승인한다', async () => {
  const section = page.getByRole('heading', { name: '지켜야 할 규칙' }).locator('xpath=ancestor::section[1]')
  const approve = section.getByRole('button', { name: '규칙 승인' })
  const count = await approve.count()
  note(`규칙 후보: ${count}개`)
  if (count === 0) return 0
  await shot('규칙-후보')
  await approve.first().click()
  await page.getByText(/승인한 규칙 1개/).waitFor({ timeout: 30_000 })
  await shot('규칙-승인')
  return count
})

if (outcome !== 'passed' || rules === 0) {
  note(`결과: ${outcome !== 'passed' ? '초안이 연결 시험을 통과하지 못해' : '규칙 후보가 없어'} 점검까지 가지 않음(${who}의 한계로 기록)`)
  await finish(0)
}

await step(`6. 두 브랜치(${branchA}, ${branchB})를 골라 점검하고 결과를 읽는다`, async () => {
  await page.getByRole('link', { name: '두 브랜치 골라 점검' }).click()
  await page.getByRole('heading', { name: '시험할 상황' }).waitFor({ timeout: 30_000 })
  await pickBranch('f-a', branchA)
  await pickBranch('f-b', branchB)
  const example = page.getByText('프로젝트에 등록한 예시')
  if (await example.count()) await example.first().click()
  await shot('점검-설정')
  await page.getByRole('button', { name: '점검 시작' }).click()
  await page.waitForURL(/#\/runs\//, { timeout: 60_000 })
  const until = Date.now() + 30 * 60_000
  let text = ''
  while (Date.now() < until) {
    text = await page.locator('main').innerText()
    if (/합치면 안 됩니다|문제 없음|규칙 위반|판정 보류|실행 실패|합쳐도 됩니다/.test(text) && !/빌드·실행 중|대기 중|실행 중입니다/.test(text)) break
    await page.waitForTimeout(5000)
  }
  await page.waitForTimeout(5000)
  await shot('결과')
  note(`판정 화면 첫 줄: ${text.split('\n').filter((l) => l.trim()).slice(2, 5).join(' / ')}`)
})

note(`결과: ${viaEnv ? '연결한 AI' : '무료 모델'}로 초안을 받고 사람이 승인해 점검까지 끝남`)
await finish(0)
