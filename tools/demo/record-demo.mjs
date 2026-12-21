// 예제 점검 흐름을 실제 서버에서 눌러 가며 찍어 GIF로 만든다.
//   node record.mjs <서버 주소> <출력.gif>
import { chromium } from 'playwright-core'
import { PNG } from 'pngjs'
import gifenc from 'gifenc'
import { writeFileSync } from 'node:fs'
const { GIFEncoder, quantize, applyPalette } = gifenc
const [base = 'http://127.0.0.1:8090', out = 'demo.gif'] = process.argv.slice(2)
const W = 960, H = 600
const frames = [] // {png: Buffer, ms}
const b = await chromium.launch({ channel: 'chrome', headless: true })
const p = await b.newPage({ viewport: { width: W, height: H }, deviceScaleFactor: 1, colorScheme: 'light' })
const shot = async (ms) => { frames.push({ png: await p.screenshot(), ms }) }
const cursor = async () => p.evaluate(() => {
  if (document.getElementById('__cur')) return
  const c = document.createElement('div'); c.id = '__cur'
  c.style.cssText = 'position:fixed;left:480px;top:300px;width:18px;height:18px;border-radius:50%;background:rgba(20,20,20,.55);border:2px solid #fff;box-shadow:0 1px 4px rgba(0,0,0,.4);z-index:99999;pointer-events:none;transform:translate(-50%,-50%)'
  document.body.appendChild(c)
})
let cx = 480, cy = 300
const moveClick = async (loc) => {
  await loc.scrollIntoViewIfNeeded(); await p.waitForTimeout(300); await cursor()
  const bb = await loc.boundingBox(); const tx = bb.x + bb.width / 2, ty = bb.y + bb.height / 2
  for (let i = 1; i <= 6; i++) {
    const x = cx + (tx - cx) * i / 6, y = cy + (ty - cy) * i / 6
    await p.evaluate(([x, y]) => { const c = document.getElementById('__cur'); c.style.left = x + 'px'; c.style.top = y + 'px' }, [x, y])
    await shot(60)
  }
  cx = tx; cy = ty
  await p.evaluate(() => { document.getElementById('__cur').style.background = 'rgba(9,105,218,.8)' })
  await shot(250)
  await loc.click()
}
await p.goto(base + '/#/examples'); await p.waitForTimeout(2000); await cursor(); await shot(1400)
await moveClick(p.getByRole('link', { name: '점검 시작' }).first())
await p.waitForTimeout(1500); await shot(1600)
await moveClick(p.getByRole('button', { name: '점검 시작' }))
await p.evaluate(() => document.getElementById('__cur')?.remove())
// 점검이 도는 동안 1.2초마다 찍고, 재생은 한 장에 0.22초로 줄인다.
const t0 = Date.now()
while (Date.now() - t0 < 6 * 60_000) {
  await p.waitForTimeout(1200); await shot(220)
  const txt = await p.locator('body').innerText()
  if (/합치면 안 됩니다|문제 없음|규칙 위반|판정 보류|실행 실패/.test(txt) && !/빌드·실행 중|대기 중|실행 중입니다/.test(txt)) break
}
console.log('run took', Math.round((Date.now() - t0) / 1000), 's', p.url())
await p.waitForTimeout(2500); await shot(3200)
const max = await p.evaluate(() => document.documentElement.scrollHeight - innerHeight)
for (let y = 0; y <= Math.min(max, 1500); y += 60) { await p.evaluate(y => scrollTo(0, y), y); await p.waitForTimeout(40); await shot(90) }
// 판정이 보이는 맨 위로 돌아와 누른 자리 표시를 지우고 끝낸다.
await p.evaluate(() => { scrollTo(0, 0); document.getElementById('__cur')?.remove() })
await p.waitForTimeout(300); await shot(4000)
await p.screenshot({ path: 'last.png' })
await p.screenshot({ path: 'first.png', clip: { x: 0, y: 0, width: W, height: H } })
await b.close()

// 같은 그림이 이어지면 한 장으로 합친다.
const merged = []
for (const f of frames) {
  const last = merged[merged.length - 1]
  if (last && last.png.equals(f.png)) last.ms += f.ms; else merged.push({ ...f })
}
const gif = GIFEncoder()
for (const f of merged) {
  const { data, width, height } = PNG.sync.read(f.png)
  const palette = quantize(data, 256)
  gif.writeFrame(applyPalette(data, palette), width, height, { palette, delay: f.ms })
}
gif.finish()
writeFileSync(out, gif.bytes())
console.log('frames', frames.length, '->', merged.length, 'total', Math.round(merged.reduce((a, f) => a + f.ms, 0) / 100) / 10, 's', 'size', Math.round(gif.bytes().length / 1024), 'KB')
