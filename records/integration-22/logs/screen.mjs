import { launch, sleep } from './cdp.mjs';
const B = 'http://127.0.0.1:8095', out = process.argv[2];
const p = await launch();
const log = (...a) => console.log(new Date().toTimeString().slice(0,8), ...a);
const text = () => p.eval('document.body.innerText');
await p.goto(B + '/', 2500); await p.shot(`${out}/01-home-1440.png`);
log('home:', (await text()).replace(/\n+/g,' | ').slice(0, 500));
await p.goto(B + '/#/examples', 2500); await p.shot(`${out}/02-examples-1440.png`);
log('examples:', (await text()).replace(/\n+/g,' | ').slice(0, 700));
for (const proj of ['notice-lab', 'booking-lab']) {
  await p.goto(B + '/#/new?project=' + proj, 3000);
  const form = await p.eval(`JSON.stringify({project: document.querySelector('#f-project')?.value ?? document.querySelector('#f-project')?.innerText,
    a: document.querySelector('#f-a')?.value ?? document.querySelector('#f-a')?.innerText, b: document.querySelector('#f-b')?.value ?? document.querySelector('#f-b')?.innerText,
    situations: [...document.querySelectorAll('input[name=situation]')].map(e => e.checked + ':' + (e.closest('label')?.innerText||'').replace(/\\n/g,' / ').slice(0,60))})`);
  log(proj, 'form', form);
  await p.shot(`${out}/03-${proj}-1-setup.png`);
  const t0 = Date.now();
  const clicked = await p.eval(`(() => { const b = [...document.querySelectorAll('button')].find(x => x.innerText.trim() === '점검 시작'); if (!b || b.disabled) return 'no button ' + (b && b.disabled); b.click(); return 'clicked'; })()`);
  log(proj, clicked);
  await sleep(4000); await p.shot(`${out}/03-${proj}-2-running.png`);
  let url = '', st = '';
  for (let i = 0; i < 90; i++) {
    await sleep(3000);
    url = await p.eval('location.hash'); const m = url.match(/runs\/(R[\w-]+)/);
    if (m) { const r = await (await fetch(`${B}/api/runs/${m[1]}`)).json(); st = r.status; if (st === 'done' || st === 'failed' || st === 'error') break; }
  }
  log(proj, 'elapsed', ((Date.now() - t0) / 1000).toFixed(1) + 's', url, st);
  await sleep(2500); await p.shot(`${out}/03-${proj}-3-result-1440.png`);
  log(proj, 'result:', (await text()).replace(/\n+/g,' | ').slice(0, 900));
  log(proj, 'overflowX', await p.eval('document.documentElement.scrollWidth > innerWidth'));
  await p.size(390, 1700); await sleep(800); await p.shot(`${out}/03-${proj}-4-result-390.png`);
  log(proj, 'overflowX390', await p.eval('document.documentElement.scrollWidth > innerWidth'));
  await p.size(1440, 1700);
}
log('problems', JSON.stringify(p.problems()));
await p.close();
