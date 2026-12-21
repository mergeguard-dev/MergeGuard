import { createRequire } from 'module';
const require = createRequire('/home/user/repro/MergeGuard/web/');
const { chromium } = require('playwright-core');
const pick = process.argv[2]; // 'default' | 'overlap'
const b = await chromium.launch({ executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox','--no-proxy-server'] });
const p = await b.newPage({ viewport: { width: 1440, height: 1000 } });
p.on('console', m => { if (m.type()==='error') console.log('CONSOLE', m.text()); });
await p.goto('http://localhost:5173/#/new', { waitUntil: 'networkidle' });
await p.waitForTimeout(3000);
console.log('A', await p.locator('#f-a').inputValue(), 'B', await p.locator('#f-b').inputValue());
if (pick === 'overlap') await p.locator('label', { hasText: 'notice-overlap' }).click();
const t0 = Date.now();
await p.locator('button', { hasText: '점검 시작' }).click();
await p.waitForTimeout(4000);
console.log('URL', p.url());
await p.screenshot({ path: `/home/user/repro-logs/shots/03-${pick}-running.png`, fullPage: true });
let txt = '';
for (let i = 0; i < 80; i++) {
  await p.waitForTimeout(5000);
  txt = await p.locator('body').innerText();
  if (/수정본 재검증|위반 없음|판정할 수 없|문제 없음|다시 점검/.test(txt) && !/실행 중|진행 중|준비 중/.test(txt)) break;
}
console.log('elapsed', ((Date.now()-t0)/1000).toFixed(0)+'s', 'URL', p.url());
await p.screenshot({ path: `/home/user/repro-logs/shots/04-${pick}-result.png`, fullPage: true });
console.log(txt.slice(0, 3500));
console.log('CTRL', await p.locator('button, a').evaluateAll(els => els.map(e => (e.innerText||'').trim().slice(0,30)).filter(Boolean)));
await b.close();
