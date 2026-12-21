// 의존성 없는 CDP 도우미 (Node 22 내장 WebSocket). 뷰포트만 찍는다.
import { spawn } from 'node:child_process';
import { writeFileSync, mkdtempSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

export const sleep = ms => new Promise(r => setTimeout(r, ms));

export async function launch({ port = 9345, width = 1440, height = 1700 } = {}) {
  const profile = mkdtempSync(join(tmpdir(), 'mg-integ22-chrome.'));
  const proc = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', [
    '--headless=new', `--remote-debugging-port=${port}`, `--user-data-dir=${profile}`,
    '--no-first-run', '--no-default-browser-check', '--disable-extensions', 'about:blank',
  ], { stdio: 'ignore' });
  let target;
  for (let i = 0; i < 50; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${port}/json`)).json();
      target = list.find(t => t.type === 'page');
      if (target) break;
    } catch {}
    await sleep(200);
  }
  if (!target) throw new Error('chrome did not start');
  const ws = new WebSocket(target.webSocketDebuggerUrl);
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  let id = 0; const pending = new Map(); const events = [];
  ws.onmessage = ev => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) { const { res, rej } = pending.get(m.id); pending.delete(m.id); m.error ? rej(new Error(JSON.stringify(m.error))) : res(m.result); }
    else if (m.method) events.push(m);
  };
  const send = (method, params = {}) => new Promise((res, rej) => { const i = ++id; pending.set(i, { res, rej }); ws.send(JSON.stringify({ id: i, method, params })); });
  await send('Page.enable'); await send('Runtime.enable'); await send('Network.enable'); await send('Log.enable');
  const page = {
    profile, events,
    async size(w, h) { await send('Emulation.setDeviceMetricsOverride', { width: w, height: h, deviceScaleFactor: 1, mobile: false }); },
    async goto(url, wait = 2000) { await send('Page.navigate', { url }); await sleep(wait); },
    async eval(expr) {
      const r = await send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true });
      if (r.exceptionDetails) throw new Error(r.exceptionDetails.exception?.description || r.exceptionDetails.text);
      return r.result.value;
    },
    async shot(path) { await sleep(1600); const r = await send('Page.captureScreenshot', { format: 'png' }); writeFileSync(path, Buffer.from(r.data, 'base64')); },
    problems() {
      const out = [];
      for (const e of events) {
        if (e.method === 'Runtime.consoleAPICalled' && e.params.type === 'error') out.push('console.error ' + e.params.args.map(a => a.value ?? a.description).join(' '));
        if (e.method === 'Runtime.exceptionThrown') out.push('exception ' + (e.params.exceptionDetails.exception?.description || e.params.exceptionDetails.text));
        if (e.method === 'Log.entryAdded' && e.params.entry.level === 'error') out.push('log.error ' + e.params.entry.text + ' ' + (e.params.entry.url || ''));
        if (e.method === 'Network.responseReceived' && e.params.response.status >= 400) out.push('http ' + e.params.response.status + ' ' + e.params.response.url);
        if (e.method === 'Network.loadingFailed' && !e.params.canceled) out.push('failed ' + e.params.errorText);
      }
      return out;
    },
    async close() { try { await send('Browser.close'); } catch {} proc.kill(); },
  };
  await page.size(width, height);
  return page;
}
