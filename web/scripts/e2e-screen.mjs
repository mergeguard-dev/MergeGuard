// 처음 쓰는 사람처럼 실제 화면을 눌러 AI 없이 처음부터 점검 결과까지 간다(CI의 screen-e2e).
//   node scripts/e2e-screen.mjs <서버 주소> <GitHub 주소> <연결 파일> <규칙 파일> <시험 브랜치> <브랜치 A> <브랜치 B> <기대 판정 글> <스크린숏 폴더>
// 순서: 처음 쓰는 방법 → 저장소 주소로 불러오기 → 화면에서 연결 파일 쓰기 → 연결 시험 → 양식으로 규칙 쓰기 → 승인
//       → 두 브랜치 골라 점검 → 결과 읽기. 단계마다 화면을 찍는다. API는 부르지 않고 사람이 누를 곳만 누른다.
// 규칙 파일은 lab/*/mergeguard/rules.json 꼴이고 첫 규칙만 쓴다(종류 each). 브라우저는 러너의 Chrome을 쓴다.
import { chromium } from 'playwright-core'
import { mkdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'

const [base, repo, adapterFile, rulesFile, trialBranch, branchA, branchB, expectText, outDir = 'screens'] = process.argv.slice(2)
if (!expectText) {
  console.error('사용법: node scripts/e2e-screen.mjs <서버> <GitHub 주소> <연결 파일> <규칙 파일> <시험 브랜치> <A> <B> <기대 판정 글> [스크린숏 폴더]')
  process.exit(64)
}
mkdirSync(outDir, { recursive: true })
const adapterText = readFileSync(adapterFile, 'utf8')
const { requirement, rule } = JSON.parse(readFileSync(rulesFile, 'utf8'))[0]

const browser = await chromium.launch({ channel: process.env.E2E_CHANNEL || 'chrome', headless: true })
const page = await browser.newPage({ viewport: { width: 1280, height: 900 }, deviceScaleFactor: 1, locale: 'ko-KR' })
const problems = []
page.on('pageerror', (e) => problems.push(`페이지 오류: ${e.message}`))
page.on('console', (m) => m.type() === 'error' && problems.push(`콘솔 오류: ${m.text()}`))
page.on('response', (r) => r.status() >= 500 && problems.push(`서버 ${r.status()}: ${r.request().method()} ${r.url()}`))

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
  } catch (e) {
    await shot('실패').catch(() => undefined)
    console.error(`::error::${title}: ${e.message.split('\n')[0]}`)
    const text = await page.locator('main').innerText().catch(() => '')
    console.error('----- 그때 화면의 글 -----\n' + text.slice(0, 3000))
    await browser.close()
    process.exit(1)
  }
}
// 화면에 오류 상자가 떴으면 그 내용으로 멈춘다.
const noErrorBox = async () => {
  const box = page.locator('.error-box, [role=alert].error')
  if (await box.count()) throw new Error(`화면에 오류가 떴습니다: ${(await box.first().innerText()).slice(0, 500)}`)
}
const pickBranch = async (id, name) => {
  const input = page.locator(`#${id}`)
  await input.click()
  await input.fill(name)
  await page.getByRole('option', { name: new RegExp(`^${name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}`) }).first().click()
}

await step('1. 처음 켜면 처음 쓰는 방법이 먼저 보인다', async () => {
  await page.goto(base + '/')
  await page.getByRole('heading', { name: '처음 쓰는 방법' }).waitFor({ timeout: 20_000 })
  await shot('처음-쓰는-방법')
  await page.getByRole('link', { name: '저장소 불러오러 가기' }).click()
  await page.getByLabel('GitHub 저장소 주소').waitFor()
  await shot('첫-화면')
})

await step('2. 저장소 주소를 넣어 불러온다', async () => {
  await page.getByLabel('GitHub 저장소 주소').fill(repo)
  await page.getByRole('button', { name: '불러오기' }).click()
  await page.waitForURL(/#\/projects\//, { timeout: 180_000 })
  await page.getByRole('heading', { name: '점검 준비' }).waitFor({ timeout: 30_000 })
  await shot('불러온-프로젝트')
})

await step('3. 화면에서 연결 파일을 쓰고 저장한다', async () => {
  // 양식이 먼저 나오고, 준비해 둔 연결 파일 글은 그 아래 접힌 JSON 글상자에 넣는다
  const editor = page.getByLabel('연결 파일 (adapter.json)')
  const json = page.getByText('JSON으로 직접 고치기')
  if (!(await json.isVisible())) await page.getByText('화면에서 직접 쓰기').click()
  await page.getByRole('region', { name: '보낼 요청' }).waitFor()
  if (!(await editor.isVisible())) await json.click()
  await editor.waitFor()
  await shot('연결-파일-뼈대')
  await editor.fill(adapterText)
  await page.getByRole('button', { name: '저장', exact: true }).click()
  await page.getByText('저장했습니다. 직접 쓴 파일로 점검에 씁니다.').waitFor({ timeout: 30_000 })
  await noErrorBox()
  await page.getByText('직접 쓴 파일', { exact: true }).waitFor({ timeout: 10_000 })
  await shot('연결-파일-저장')
})

await step(`4. ${trialBranch}로 연결 시험`, async () => {
  await page.getByLabel('연결 시험 브랜치').selectOption(trialBranch)
  await page.getByRole('button', { name: '이 브랜치로 연결 시험' }).click()
  const done = page.getByText(new RegExp(`${trialBranch}에서 연결 시험 (통과|실패)`))
  await done.waitFor({ timeout: 20 * 60_000 })
  await shot('연결-시험')
  if (/실패/.test(await done.innerText())) {
    console.error(await page.locator('pre.setup-out').innerText().catch(() => ''))
    throw new Error('연결 시험이 실패했습니다')
  }
})

await step('5. 양식으로 규칙 초안을 넣는다', async () => {
  if (!(await page.getByLabel('지켜야 할 것').isVisible())) await page.getByText('양식으로 규칙 쓰기').click()
  await page.getByLabel('지켜야 할 것').fill(requirement)
  await page.getByLabel('규칙 종류').selectOption(rule.type)
  await page.getByLabel('볼 표').selectOption(rule.table)
  await page.getByLabel('행을 구분하는 필드').fill(rule.subject.join(', '))
  await page.getByLabel('확인할 필드').fill(rule.field)
  await page.getByLabel('조건').selectOption(rule.op)
  await page.getByLabel('비교할 값').fill(String(rule.right))
  await page.getByLabel('규칙 id').fill(rule.id)
  await shot('규칙-양식')
  await page.getByRole('button', { name: '규칙 초안 넣기' }).click()
  await page.getByText(`${rule.id}를 넣었습니다`).waitFor({ timeout: 30_000 })
  await noErrorBox()
  await shot('규칙-초안')
})

await step('6. 규칙을 읽고 승인한다', async () => {
  await page.getByRole('button', { name: '규칙 승인' }).first().click()
  await page.getByText('승인한 규칙 1개').waitFor({ timeout: 30_000 })
  await noErrorBox()
  await shot('규칙-승인')
})

await step(`7. 두 브랜치(${branchA}, ${branchB})를 골라 점검을 시작한다`, async () => {
  await page.getByRole('link', { name: '두 브랜치 골라 점검' }).click()
  await page.getByRole('heading', { name: '시험할 상황' }).waitFor({ timeout: 30_000 })
  await pickBranch('f-a', branchA)
  await pickBranch('f-b', branchB)
  const example = page.getByText('프로젝트에 등록한 예시')
  if (await example.count()) await example.first().click()
  await shot('점검-설정')
  await page.getByRole('button', { name: '점검 시작' }).click()
  await page.waitForURL(/#\/runs\//, { timeout: 60_000 })
  await shot('점검-접수')
})

await step('8. 결과를 읽는다', async () => {
  const until = Date.now() + 30 * 60_000
  let text = ''
  while (Date.now() < until) {
    text = await page.locator('main').innerText()
    if (/합치면 안 됩니다|문제 없음|규칙 위반|판정 보류|실행 실패/.test(text) && !/빌드·실행 중|대기 중|실행 중입니다/.test(text)) break
    await page.waitForTimeout(5000)
  }
  // 결과의 그림은 천천히 그려지므로, 다 그려진 뒤에 찍는다(헤드리스에서 일찍 찍으면 반만 그려져 보인다).
  await page.waitForTimeout(5000)
  await shot('결과')
  text = await page.locator('main').innerText()
  console.log('----- 결과 화면 앞부분 -----\n' + text.slice(0, 1500))
  if (!text.includes(expectText)) throw new Error(`결과 화면에 "${expectText}"가 없습니다`)
  if (!text.includes(rule.id)) throw new Error(`결과 화면에 규칙 ${rule.id}가 보이지 않습니다`)
})

await browser.close()
if (problems.length) {
  console.log('----- 화면을 누르는 동안 난 오류 -----')
  for (const p of problems) console.log(`::warning::${p}`)
}
console.log('화면으로 처음부터 결과까지: 통과')
