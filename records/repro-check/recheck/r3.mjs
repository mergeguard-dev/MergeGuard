import { createRequire } from 'module';
const require = createRequire('/home/user/repro3/MergeGuard/web/');
const { chromium } = require('playwright-core');
const b = await chromium.launch({ executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox','--no-proxy-server'] });
const p = await b.newPage({ viewport: { width: 1440, height: 1000 } });
p.on('console', m => { if (m.type()==='error') console.log('CONSOLE-ERROR', m.text()); });
p.on('response', r => { if (r.status() >= 400) console.log('HTTP', r.status(), r.url()); if (/\/ai$/.test(r.url())) console.log('AI-STATUS', r.status()); });
const strip = t => t.replace(/\nS\d+(?=\n)/g,'');
for (const proj of ['notice-lab','booking-lab']) {
  await p.goto('http://localhost:5173/#/new', { waitUntil: 'networkidle' }); await p.waitForTimeout(3000);
  if (proj !== 'notice-lab') { await p.locator('#f-project').selectOption(proj); await p.waitForTimeout(3000); }
  console.log('==', proj, 'A', await p.locator('#f-a').inputValue(), 'B', await p.locator('#f-b').inputValue());
  console.log('checked:', await p.locator('input[name=situation]').evaluateAll(els => els.map(e => e.checked + ':' + (e.closest('label')?.innerText||'').replace(/\n/g,' | ').slice(0,60))));
  const t0 = Date.now();
  await p.locator('button', { hasText: '점검 시작' }).click();
  let t=''; for (let i=0;i<60;i++){ await p.waitForTimeout(5000); t = await p.locator('body').innerText(); if (/같은 조건 재실행/.test(t) && !/점검 중/.test(t)) break; }
  console.log('elapsed', ((Date.now()-t0)/1000).toFixed(0)+'s', p.url());
  await p.screenshot({ path: `/home/user/repro-logs/r3/shots/${proj}-default.png`, fullPage: true });
  console.log(strip(t).split('\n').filter(Boolean).slice(5, 22).join(' / '));
}
await b.close();
