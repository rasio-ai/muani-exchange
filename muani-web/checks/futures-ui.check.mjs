// Run after build: node checks/futures-ui.check.mjs "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe"
// Set MUANI_FIXTURE_ENTRY=1 to run just the delayed Market Long/Short regression.
// The fixture is browser-only. No session, settings, or order POST ever reaches the gateway.
import assert from 'node:assert/strict';
import { spawn } from 'node:child_process';
import { mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { setTimeout as wait } from 'node:timers/promises';

const origin = process.env.MUANI_FIXTURE_ORIGIN ?? 'http://127.0.0.1:38100';
assert.match(origin, /^http:\/\/127\.0\.0\.1:\d+$/);
const [executable, captureDir] = process.argv.slice(2);
assert(executable, 'Pass the path to a Chrome executable.');
const profile = await mkdtemp(join(tmpdir(), 'muani-futures-ui-'));
const chrome = spawn(executable, ['--headless=new', '--disable-extensions', '--disable-background-networking', '--disable-sync',
  '--no-first-run', '--remote-debugging-address=127.0.0.1', '--remote-debugging-port=0', `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore' });
let childError;
chrome.on('error', error => { childError = error; });
async function until(fn, label) {
  const deadline = Date.now() + 20_000;
  while (Date.now() < deadline) {
    if (childError) throw childError;
    const value = await fn();
    if (value) return value;
    await wait(75);
  }
  throw new Error(`Timed out: ${label}`);
}
let ws;
try {
  const port = await until(() => readFile(join(profile, 'DevToolsActivePort'), 'utf8').then(text => Number(text.split('\n')[0]), () => 0), 'Chrome port');
  const pages = await fetch(`http://127.0.0.1:${port}/json/list`).then(r => r.json());
  ws = new WebSocket(pages.find(page => page.type === 'page' && page.url === 'about:blank').webSocketDebuggerUrl);
  await new Promise((done, fail) => { ws.addEventListener('open', done, { once: true }); ws.addEventListener('error', fail, { once: true }); });
  const calls = new Map();
  const errors = [], writes = [];
  let seq = 0;
  const call = (method, params = {}) => new Promise((resolve, reject) => { const id = ++seq; calls.set(id, { resolve, reject }); ws.send(JSON.stringify({ id, method, params })); });
  const catalog = await fetch(`${origin}/swap/symbol`, { signal: AbortSignal.timeout(5000) }).then(r => r.json());
  const coin = catalog.find(row => row.symbol === 'BTC/USDT');
  assert(coin?.id, 'BTC Futures contract is unavailable');
  const mark = 58765.4321;
  const wallet = {
    id: 1, contractCoin: { ...coin, currentPrice: mark }, usdtBalance: 350, usdtFrozenBalance: 12,
    usdtBuyPosition: 20, usdtSellPosition: 0, usdtFrozenBuyPosition: 3, usdtFrozenSellPosition: 0,
    usdtBuyPrice: 58000.125, usdtSellPrice: 0, usdtBuyLeverage: 20, usdtSellLeverage: 20,
    usdtShareNumber: Number(coin.shareNumber), usdtPattern: 'CROSSED', usdtBuyPrincipalAmount: 1, usdtSellPrincipalAmount: 0,
    usdtBuyTp: null, usdtBuySl: null, usdtSellTp: null, usdtSellSl: null,
  };
  const order = { id: 17, symbol: coin.symbol, type: 'LIMIT_PRICE', direction: 'BUY', entrustType: 'OPEN', status: 'ENTRUST_ING',
    entrustPrice: '58000.1250', tradedPrice: 0, volume: 11281117, tradedVolume: 0, shareNumber: wallet.usdtShareNumber, createTime: Date.now(), profitAndLoss: 0 };
  const largeWallet = { ...wallet, id: 2, usdtBuyPosition: 11281117, usdtFrozenBuyPosition: 0, usdtBalance: 0 };
  const pooledContracts = ['BTC/USDT', 'ETH/USDT', 'LTC/USDT', 'SOL/USDT'].map(symbol => {
    const contract = catalog.find(row => row.symbol === symbol);
    assert(contract?.id, `${symbol} Futures contract is unavailable`);
    return contract;
  });
  const otherWallets = pooledContracts.slice(1).map((contractCoin, i) => ({ ...wallet, id: 3 + i, contractCoin,
    usdtBalance: 900, usdtBuyPosition: 0, usdtFrozenBuyPosition: 0, usdtBuyPrincipalAmount: 0, usdtShareNumber: Number(contractCoin.shareNumber) }));
  let showLarge = false, canceled = false, pooled = false, riskMissing = false, poolFailed = false, poolEmpty = false, spotCanceled = false, noFreshMark = false;
  let extraWallets = [], delayedOrder, postAckWalletReads = 0, settled = false, delayedEntry = false;
  const poolReads = [], backendCalls = [];
  const pooledWallets = [wallet, ...otherWallets].map(row => ({ ...row, usdtBalance: 0, usdtFrozenBalance: 0 }));
  const ok = data => ({ code: 0, data });
  const spotOrder = { orderId: 'fixture-spot-btc', symbol: 'BTC/USDT', direction: 'BUY', type: 'LIMIT_PRICE', time: Date.now(),
    price: '58000', amount: '0.1', tradedAmount: '0', turnover: '0', status: 'TRADING' };
  const filledSpotOrder = { ...spotOrder, orderId: 'fixture-spot-bch', symbol: 'BCH/USDT', direction: 'SELL', status: 'COMPLETED', tradedAmount: '0.1',
    detail: [{ tradeId: 'fixture-fill', price: '250', amount: '0.1', turnover: '25', fee: '0.01', time: spotOrder.time }] };
  const reads = {
    '/swap/symbol': catalog, '/uc/asset/wallet': ok([{ coin: { unit: 'USDT' }, balance: 200, frozenBalance: 0 }]),
    '/uc/check/login': ok(true), '/uc/member/my-info': ok({ id: 1, username: 'Fixture', promotionCode: 'INVITE-FIXTURE' }),
    '/uc/approve/security/setting': ok({ loginVerified: 1, fundsVerified: 0, googleStatus: 1, realAuditing: 1 }),
    '/uc/asset/transfers': ok([]), '/market/ctc-usdt': ok({ buy: 16000 }),
    '/uc/asset/transaction/all': ok({ content: [] }),
    '/market/symbol-thumb-trend': [{ symbol: 'BCH/USDT', close: 250, chg: .01, high: 251, low: 245, volume: 200, turnover: 50000 }],
  };
  const publicReads = new Set(['/market/symbol', '/market/symbol-thumb-trend', '/market/indicative-spot', '/market/ctc-usdt', '/swap/history', '/swap/symbol-info', '/swap/latest-trade']);
  const fundingFixture = [
    { id: 201, symbol: 'USDT', amount: '25.12345678', fee: '0', createTime: '2026-12-01 08:00:00' },
    { id: 202, symbol: 'BTC', amount: '0.01234567', fee: '0.0001', createTime: '2026-12-01 09:00:00' },
  ];
  const transferFixture = [{ id: 203, symbol: 'USDT', from: 'SPOT', to: 'SWAP', amount: '2.12345678', createTime: '2026-12-01 10:00:00' }];
  let fundingFixtureEnabled = false, fundingFixtureError = false;
  const replayStart = Math.floor(Date.now() / 60_000) * 60_000 - 9 * 60_000;
  const replayFill = { id: 51, contractId: coin.id, symbol: coin.symbol, direction: 'BUY', entrustType: 'OPEN', type: 'MARKET_PRICE', status: 'ENTRUST_SUCCESS',
    volume: 23, tradedVolume: 23, tradedPrice: wallet.usdtBuyPrice, shareNumber: wallet.usdtShareNumber, profitAndLoss: 0, isBlast: 0, isFromSpot: 0, createTime: replayStart };
  const oldEntry = { ...replayFill, id: 49, createTime: replayStart - 8 * 60_000 };
  const oldExit = { ...replayFill, id: 50, direction: 'SELL', entrustType: 'CLOSE', createTime: replayStart - 4 * 60_000, tradedPrice: 59000,
    profitAndLoss: (59000 - oldEntry.tradedPrice) * oldEntry.tradedVolume * oldEntry.shareNumber };
  const replayFills = [replayFill, oldExit, oldEntry];
  let replayReads = 0;
  const book = Object.fromEntries(['ask', 'bid'].map(side => [side, { symbol: coin.symbol,
    items: Array.from({ length: 10 }, (_, i) => ({
      price: i === 0 ? (side === 'ask' ? 58765.54321 : 58765.123456) : Number((mark + (side === 'ask' ? 1 : -1) * (i + 1) * 1.5).toFixed(4)),
      amount: (side === 'ask' ? .345678 : .234567) * (i + 1),
    })) }]));
  ws.addEventListener('message', ({ data }) => {
    const message = JSON.parse(data);
    if (message.id) {
      const pending = calls.get(message.id); calls.delete(message.id);
      if (message.error) pending?.reject(new Error(message.error.message)); else pending?.resolve(message.result);
      return;
    }
    if (message.method === 'Runtime.exceptionThrown') errors.push(message.params.exceptionDetails.exception?.description ?? message.params.exceptionDetails.text);
    if (message.method !== 'Fetch.requestPaused') return;
    const { request, requestId } = message.params;
    const { origin: host, pathname, searchParams } = new URL(request.url);
    const forward = () => call('Fetch.continueRequest', { requestId });
    const block = () => call('Fetch.failRequest', { requestId, errorReason: 'BlockedByClient' });
    const fulfill = body => call('Fetch.fulfillRequest', { requestId, responseCode: 200,
      responseHeaders: [{ name: 'Content-Type', value: 'application/json' }], body: Buffer.from(JSON.stringify(body)).toString('base64') });
    if (host === origin && /^\/(market|swap|uc|exchange)\//.test(pathname) && pathname !== '/uc/check/login') backendCalls.push(pathname);
    let action;
    if (host !== origin) action = block();
    else if (pathname === '/swap/symbol-thumb') action = fulfill(pooledContracts.map(item => ({ symbol: item.symbol, close: mark, chg: .037, high: 60000, low: 57000, volume: 177, turnover: 9950000, markPrice: mark, markTime: Date.now() - (noFreshMark ? 40_000 : 0) })));
    else if (pathname === '/swap/exchange-plate-mini') action = fulfill(book);
    else if (pathname === '/swap/latest-trade') action = fulfill([]);
    else if (pathname === '/swap/order/history') {
      if (new URLSearchParams(request.postData).get('pageSize') === '200') replayReads++;
      action = delayedEntry ? wait(9_000).then(() => fulfill({ content: [], totalElements: 0, last: true }))
        : fulfill({ content: replayFills, totalElements: replayFills.length, last: true });
    }
    else if (pathname === '/swap/history' && searchParams.get('resolution') === '1') {
      const from = Number(searchParams.get('from')), to = Number(searchParams.get('to'));
      action = fulfill(Array.from({ length: 20 }, (_, i) => {
        const price = i % 2 ? 58550 : 58200;
        return [replayStart + (i - 8) * 60_000, 58400, 58700, 58000, price, 1];
      }).filter(bar => bar[0] >= from && bar[0] <= to));
    }
    else if (pathname === '/swap/wallet/list') {
      const emptyAfterAck = !!delayedOrder && !settled;
      action = fulfill(ok([...(pooled ? pooledWallets : [...otherWallets, showLarge ? largeWallet : wallet]), ...extraWallets]));
      if (emptyAfterAck) action = action.then(() => { postAckWalletReads++; });
    }
    else if (pathname === '/swap/wallet/usdt-account') {
      poolReads.push(pathname);
      action = fulfill(poolFailed ? { code: 5030 } : ok(pooled
        ? { enabled: true, balance: poolEmpty ? '0' : '20', reserved: poolEmpty ? '0' : '4', available: riskMissing ? null : poolEmpty ? '0' : '17.23456789' }
        : { enabled: false }));
    }
    else if (pathname === '/swap/order/current') action = fulfill({ content: delayedEntry ? delayedOrder && !settled ? [delayedOrder] : [] : canceled ? [] : [order] });
    else if (pathname === '/exchange/order/personal/current') action = fulfill({ content: spotCanceled ? [] : [spotOrder] });
    else if (pathname === '/exchange/order/personal/history') action = fulfill({ content: [filledSpotOrder] });
    else if (request.method === 'POST' && pathname === `/exchange/order/cancel/${spotOrder.orderId}`) {
      writes.push([pathname]);
      spotCanceled = true;
      action = fulfill(ok(null));
    }
    else if (fundingFixtureEnabled && pathname === '/uc/asset/transaction/all') {
      const row = fundingFixture[Number(new URLSearchParams(request.postData).get('type'))];
      action = fulfill(fundingFixtureError ? { code: 5030 } : ok({ content: row ? [row] : [] }));
    }
    else if (fundingFixtureEnabled && pathname === '/uc/asset/transfers') action = fulfill(ok(transferFixture));
    else if (Object.hasOwn(reads, pathname)) action = fulfill(reads[pathname]);
    else if (request.method === 'POST' && ['/swap/order/open', '/swap/order/close', '/swap/order/cancel', '/swap/wallet/trans'].includes(pathname)) {
      const form = Object.fromEntries(new URLSearchParams(request.postData));
      writes.push([pathname, form]);
      if (pathname === '/swap/order/cancel') canceled = true;
      if (delayedEntry && pathname === '/swap/order/open' && form.type === 'MARKET_PRICE') {
        delayedOrder = { ...order, id: writes.length + 1000, type: form.type, direction: form.direction, volume: Number(form.volume), entrustPrice: 0 };
        action = fulfill(ok(delayedOrder));
      } else action = fulfill(ok(null));
    }
    else if (request.method === 'GET' && (publicReads.has(pathname) || !/^\/(market|swap|uc|exchange)\//.test(pathname))) action = forward();
    else { if (request.method !== 'GET') writes.push([pathname]); action = block(); }
    // Navigation or effect cleanup can cancel an intercepted read before it is fulfilled.
    void action.catch(error => {
      if (error.message !== 'Invalid InterceptionId.' || /\/swap\/(?:order\/(?:open|close|cancel)|wallet\/trans)$/.test(pathname)) errors.push(error.message);
    });
  });
  const screenshot = async name => {
    if (!captureDir) return;
    const { data } = await call('Page.captureScreenshot', { format: 'png' });
    await writeFile(join(captureDir, `muani-futures-${name}.png`), Buffer.from(data, 'base64'), { flag: 'wx' });
  };
  const js = async fn => {
    const { result, exceptionDetails } = await call('Runtime.evaluate', { expression: `(${fn})()`, returnByValue: true, awaitPromise: true });
    if (exceptionDetails) throw new Error(exceptionDetails.exception?.description ?? exceptionDetails.text);
    return result.value;
  };
  const click = (text, scope = 'body') => js(`() => { const button = [...document.querySelector(${JSON.stringify(scope)}).querySelectorAll('button')].find(b => b.getClientRects().length && b.textContent.trim() === ${JSON.stringify(text)}); if (!button || button.disabled) throw Error('Unavailable button: ' + ${JSON.stringify(text)}); button.click(); }`);
  const press = selector => js(`() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el || el.disabled || !el.getClientRects().length) throw Error('Unavailable control: ' + ${JSON.stringify(selector)}); el.click(); }`);
  const field = (selector, value) => js(`() => { const el = document.querySelector(${JSON.stringify(selector)}); Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(el, ${JSON.stringify(value)}); el.dispatchEvent(new Event('input', { bubbles: true })); }`);
  const choose = (selector, value) => js(`() => { const el = document.querySelector(${JSON.stringify(selector)}); if (!el || el.disabled || ![...el.options].some(o => o.value === ${JSON.stringify(value)})) throw Error('Unavailable option: ' + ${JSON.stringify(`${selector}: ${value}`)}); el.value = ${JSON.stringify(value)}; el.dispatchEvent(new Event('change', { bubbles: true })); }`);
  const style = (selector, ...props) => js(`() => { const s = getComputedStyle(document.querySelector(${JSON.stringify(selector)})); return ${JSON.stringify(props)}.map(p => s[p]); }`);
  const open = selector => until(() => js(`() => !!document.querySelector(${JSON.stringify(`${selector}[open]`)})`), selector);
  await call('Runtime.enable');
  await call('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
  await call('Page.enable');
  await call('Fetch.enable', { patterns: [{ urlPattern: '*' }] });
  // Disable STOMP in this isolated page so real ticks cannot replace fixture quotes or levels.
  await call('Page.addScriptToEvaluateOnNewDocument', { source: `if (location.origin === ${JSON.stringify(origin)}) { window.WebSocket = undefined; localStorage.setItem('muani.session', 'ui-fixture-only'); localStorage.setItem('muani-futures-preferences', '1111'); }` });
  await call('Emulation.setDeviceMetricsOverride', { width: 1440, height: 950, deviceScaleFactor: 1, mobile: false });
  const confirmation = 'dialog[data-kind="confirm"]';
  if (process.env.MUANI_FIXTURE_ENTRY === '1') {
    await checkDelayedEntry();
    assert.deepEqual(errors, []);
    console.log('Delayed MARKET Long/Short passed. All writes intercepted.');
  } else {
  await call('Page.navigate', { url: `${origin}/pro/id/trade/futures` });
  await until(() => js(() => document.querySelectorAll('.terminal-level').length > 1 && !!document.querySelector('.order-preview-submissions')), 'book and authenticated ticket');
  assert(await js(() => document.querySelector('body > header img[alt="Muani"]') !== null));
  assert.match((await style('body > header', 'boxShadow'))[0], /rgb\(36, 38, 41\).*inset/);
  async function assertSurfaceMatch(expected) {
    for (const selector of ['body > header', '.muani-futures-terminal', '.order-preview', '.futures-account-terminal']) {
      assert.equal((await style(selector, 'backgroundColor'))[0], expected, selector);
    }
  }
  await assertSurfaceMatch('rgb(2, 2, 3)');
  const long = '.order-preview-submissions button[data-side="Long"]';
  const short = '.order-preview-submissions button[data-side="Short"]';
  assert.deepEqual(await style(long, 'backgroundColor', 'borderRadius', 'height'), ['rgb(38, 201, 155)', '8px', '42px']);
  assert.deepEqual(await style(short, 'backgroundColor', 'height'), ['rgb(241, 73, 63)', '42px']);
  assert(await js(() => {
    const bounds = name => document.querySelector(`[data-panel="${name}"]`).getBoundingClientRect();
    return Math.abs(bounds('positions').right - bounds('order').left) <= 2 && Math.abs(bounds('positions').top - bounds('chart').bottom) <= 2;
  }), 'positions must stop at the desktop rail');
  assert.equal(await js(() => document.querySelector('.terminal-last').textContent), '58,765.4');
  const chartBar = '.terminal-chart-bar';
  const canvas = () => js(() => document.querySelector('.terminal-chart-frame canvas')?.getBoundingClientRect().width > 0);
  const chartLayout = () => js(() => {
    const chart = document.querySelector('.terminal-chart');
    const rail = chart.querySelector('.terminal-scroll-row [role="group"]');
    const views = chart.querySelector('.spot-chart-views');
    const row = chart.querySelector('.terminal-chart-bar').getBoundingClientRect();
    const left = rail.getBoundingClientRect(), right = views.getBoundingClientRect();
    return !!views.querySelector('select') && chart.textContent.includes('Depth') && row.height > 0 && left.right <= right.left + 1 && right.right <= row.right + 1;
  });
  await until(canvas, 'desktop chart');
  assert(await chartLayout(), 'Spot-style chart toolbar');
  assert.deepEqual(await style(`${chartBar} .terminal-scroll-row [aria-pressed="true"]`, 'color'), ['rgb(15, 123, 255)']);
  await click('5m', chartBar);
  await click('Depth', chartBar);
  assert(await js(() => document.querySelector('.terminal-chart-frame svg[role="img"]')?.getAttribute('aria-label').includes('USDT')));
  await click('Depth', chartBar);
  assert.equal(await js(() => document.querySelector('.terminal-chart-bar .terminal-scroll-row [aria-pressed="true"]').textContent), '5m');
  await click('15m', chartBar);
  await until(canvas, 'chart restored');
  assert.equal(await js(() => document.querySelector('.order-preview-form > .order-preview-available').innerText.replace(/\s+/g, ' ')), 'Tersedia BTC 350 USDT');
  await click('Pasar', '.order-preview-tabs');
  assert.equal(await js(() => document.querySelector('.order-preview-number[data-kind="price"] output').textContent), '58,765.4 USDT');
  await click('Limit', '.order-preview-tabs');
  await js(() => document.fonts.ready.then(() => true));
  await screenshot('desktop');
  const settings = '.order-preview-settings button';
  const margin = '.order-preview-confirm[data-kind="margin"]';
  const leverage = '.order-preview-confirm[data-kind="leverage"]';
  await press(`${settings}:first-child`);
  await open(margin);
  assert.deepEqual(await style(margin, 'backgroundColor', 'width', 'padding'), ['rgb(23, 24, 26)', '480px', '32px']);
  assert.deepEqual(await style(`${margin} .order-preview-choice`, 'backgroundColor', 'height', 'borderRadius'), ['rgb(22, 22, 24)', '40px', '8px']);
  assert(await js(() => document.querySelector('.order-preview-margin-options [aria-label="Isolated"]').getBoundingClientRect().left < document.querySelector('.order-preview-margin-options [aria-label="Cross"]').getBoundingClientRect().left));
  await screenshot('desktop-margin');
  await press(`${margin} .order-preview-choice[aria-label="Isolated"]`);
  assert(await js(() => document.querySelector('[data-kind="margin"] .order-preview-dialog-buttons button').disabled), 'open positions must prevent settings writes');
  await press(`${margin} .order-preview-dismiss`);
  await until(() => js(() => !document.querySelector('.order-preview-confirm[data-kind="margin"]')), 'margin closed');
  await press(`${settings}:nth-child(2)`);
  await open(leverage);
  assert.deepEqual(await style(leverage, 'backgroundColor', 'padding'), ['rgb(23, 24, 26)', '40px 32px']);
  await field(`${leverage} input[inputmode="numeric"]`, '999');
  assert.equal(await js(() => document.querySelector('.order-preview-leverage-value input').getAttribute('aria-invalid')), 'true');
  await field(`${leverage} input[inputmode="numeric"]`, '20');
  assert.equal(await js(() => document.querySelector('.order-preview-leverage-value input').getAttribute('aria-invalid')), 'false');
  await screenshot('desktop-leverage');
  await click('Batalkan', leverage);
  await until(() => js(() => !document.querySelector('.order-preview-confirm[data-kind="leverage"]')), 'leverage closed');
  await press('.terminal-levels.bid button');
  assert.equal(await until(() => js(() => document.querySelector('.order-preview-number[data-kind="price"] input')?.value), 'limit prefill'), '58765.123456');
  await press('.order-preview-field button[aria-label="Naikkan harga"]');
  assert.equal(await js(() => document.querySelector('.order-preview-number[data-kind="price"] input').value), '58765.223456');
  await press('.order-preview-field button[aria-label="Turunkan harga"]');
  assert.equal(await js(() => document.querySelector('.order-preview-number[data-kind="price"] input').value), '58765.123456');
  assert.match(await js(() => document.querySelector('.order-preview-number[data-kind="amount"] button').textContent), /BTC/);
  await field('.order-preview-number[data-kind="amount"] input', '0.00004');
  for (const [label, side] of [['Buka short', 'short'], ['Buka long', 'long']]) {
    await click(label);
    await open(confirmation);
    assert.match(await js(() => document.querySelector('dialog[open]').innerText), /58,765\.123456 USDT/);
    assert(await js(() => document.activeElement.hasAttribute('data-cancel')));
    assert.deepEqual(await style(confirmation, 'backgroundColor', 'width'), ['rgb(23, 24, 26)', '480px']);
    await screenshot(`desktop-confirm-${side}`);
    if (side === 'short') {
      await click('Batalkan', confirmation);
      await until(() => js(() => !document.querySelector('dialog[data-kind="confirm"] [data-cancel]')), 'short canceled');
    }
  }
  await click('Batalkan', confirmation);
  await until(() => js(() => !document.querySelector('dialog[data-kind="confirm"] [data-cancel]')), 'canceled preview cleared');
  assert.equal(writes.length, 0);
  await click('Buka long');
  await until(() => js(() => !!document.querySelector('dialog[data-kind="confirm"][open]')), 'reopened preview');
  await click('Konfirmasi');
  await until(() => writes.length, 'intercepted order');
  assert.deepEqual(writes, [['/swap/order/open', { contractCoinId: String(coin.id), direction: 'BUY', type: 'LIMIT_PRICE', volume: '4', entrustPrice: '58765.123456', leverage: '20' }]]);
  await until(() => js(() => !!document.querySelector('.fa-position-card') && !!document.querySelector('.order-preview-submissions')), 'positions after refresh');
  const pencil = '.fa-position-tools button:first-child';
  const shareButton = '.fa-position-tools button:last-child';
  const positionLeverage = 'dialog[data-position-leverage]';
  const shareSheet = '.fa-dialog[data-sheet="share"]';
  await press(pencil);
  await open(positionLeverage);
  assert.match(await js(() => document.querySelector('dialog[data-position-leverage]').innerText), /BTCUSDT.*Cross[\s\S]*20x[\s\S]*Leverage tidak bisa diubah/);
  assert.equal(await js(() => document.querySelector('dialog[data-position-leverage] input') === null), true);
  await click('Tutup', positionLeverage);
  await until(() => js(() => !document.querySelector('dialog[data-position-leverage]')), 'position leverage closes');
  const shareAction = (label) => press(`${shareSheet} button[aria-label="${label}"]`);
  const shareReady = () => until(() => js(() => document.querySelector('.fa-share-name')?.textContent === 'Fixture'), 'signed-in name on share card');
  const toggle = index => press(`${shareSheet} fieldset label:nth-child(${index}) input`);
  await js(`() => document.querySelector(${JSON.stringify(shareButton)}).focus()`);
  await call('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Enter', code: 'Enter', text: '\r', unmodifiedText: '\r', windowsVirtualKeyCode: 13 });
  await call('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Enter', code: 'Enter', windowsVirtualKeyCode: 13 });
  await open(shareSheet);
  await shareReady();
  const preview = await js(() => {
    const card = document.querySelector('.fa-share-preview');
    const name = card.querySelector('.fa-share-name');
    const logo = card.querySelector('img[alt="Muani"]');
    return { text: card.innerText, width: card.clientWidth, nameLeft: name.getBoundingClientRect().left,
      logoLeft: logo.getBoundingClientRect().left, caption: card.querySelector('footer').textContent,
      metrics: [...card.querySelectorAll('dd')].flatMap(node => Array.from(node.childNodes, child => child.textContent)) };
  });
  assert.equal(preview.width, 480);
  assert(preview.nameLeft < preview.logoLeft);
  assert.match(preview.text, /BTC\/USDT\s+Cross · Long · 20x/);
  assert.deepEqual(preview.metrics, ['+17.6%', '+0.18 USDT', '(+ IDR 2.816)', '58,000.13 USDT', '58,765.4321 USDT']);
  assert.match(preview.caption, /Muani/);
  await screenshot('desktop-share');
  await js(() => { Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: async () => { throw Error('clipboard blocked in fixture'); } } }); });
  await shareAction('Salin ringkasan');
  const copy = await until(() => js(() => document.querySelector('.fa-share-text')?.value), 'private copy fallback');
  for (const text of ['Fixture', 'BTC/USDT · Cross · Long · 20x', preview.caption, ...preview.metrics]) assert(copy.includes(text));
  await toggle(2);
  await toggle(3);
  await toggle(4);
  await shareAction('Salin ringkasan');
  assert.doesNotMatch(await until(() => js(() => document.querySelector('.fa-share-text')?.value), 'filtered copy'), /Fixture|Harga entri|Harga sekarang|PnL|\bIDR\s+\d|350 USDT|ui-fixture-only/);
  await js(() => {
    window.cardExport = {};
    const fillText = CanvasRenderingContext2D.prototype.fillText;
    CanvasRenderingContext2D.prototype.fillText = function (...args) {
      if (this.canvas.width === 960 && this.canvas.height === 520) (window.cardExport.lines ??= []).push(args[0]);
      return fillText.apply(this, args);
    };
    const drawImage = CanvasRenderingContext2D.prototype.drawImage;
    CanvasRenderingContext2D.prototype.drawImage = function (...args) {
      if (this.canvas.width === 960 && this.canvas.height === 520) (window.cardExport.images ??= []).push(args[0].getAttribute('src'));
      return drawImage.apply(this, args);
    };
    const click = HTMLAnchorElement.prototype.click;
    HTMLAnchorElement.prototype.click = function () {
      if (this.download === 'muani-ringkasan-posisi.png') {
        window.cardExport.png = this.href.startsWith('data:image/png;base64,');
        return;
      }
      return click.call(this);
    };
  });
  await shareAction('Unduh PNG');
  const filtered = await until(() => js(() => window.cardExport.png && window.cardExport), 'filtered PNG');
  assert(filtered.lines.includes('BTC/USDT · Cross · Long · 20x'));
  assert(!filtered.lines.some(line => /Fixture|Harga entri|Harga sekarang|PnL|\bIDR\s+\d|350 USDT|ui-fixture-only/.test(line)));
  await toggle(2);
  await toggle(3);
  await toggle(4);
  await js(() => { window.cardExport = {}; });
  await shareAction('Unduh PNG');
  const card = await until(() => js(() => window.cardExport.png && window.cardExport), 'PNG with full preview');
  for (const text of ['Fixture', preview.caption, ...preview.metrics]) assert(card.lines.includes(text));
  assert.deepEqual(card.images, ['/assets/position-share-arrow.png', '/assets/rasio/svg/muani-light.svg']);
  await call('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 });
  await call('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 });
  await until(() => js(() => !document.querySelector('.fa-dialog[data-sheet="share"]')), 'escape closes share');
  assert.equal(await js(() => document.activeElement.getAttribute('aria-label')), 'Bagikan posisi BTC/USDT Long');
  await press(shareButton);
  await open(shareSheet);
  assert.notEqual(await js(() => document.querySelector('.fa-share-preview footer').textContent), preview.caption);
  const replaySheet = 'dialog[data-sheet="replay"]';
  await shareAction('Replay posisi');
  await open(replaySheet);
  await until(() => js(() => !!document.querySelector('.fa-replay-seek')), 'open-position candles');
  assert.equal(replayReads, 1);
  assert.match(await js(() => document.querySelector('dialog[data-sheet="replay"]').innerText), /Entri/);
  await click('Putar', replaySheet);
  await until(() => js(() => document.querySelector('.fa-replay-seek').valueAsNumber > 0), 'candle replay advances');
  await click('Jeda', replaySheet);
  assert.match(await js(() => document.querySelector('.fa-replay-readout').innerText), /High[\s\S]*Low[\s\S]*Close/);
  await field('.fa-replay-seek', '6');
  await screenshot('desktop-replay');
  await field('.fa-replay-seek', '0');
  assert.match(await js(() => document.querySelector('.fa-replay-readout').innerText), /Entri/);
  await click('Unduh video', replaySheet);
  await until(() => js(() => document.querySelector('dialog[data-sheet="replay"]').innerText.includes('Unduhan dimulai.')), 'local WebM encoded');
  await press(`${replaySheet} .fa-dismiss`);
  await until(() => js(() => !document.querySelector('dialog[data-sheet="replay"]')), 'open replay closes');
  await press('.fa-tabs [role="tab"]:nth-child(4)');
  await until(() => js(() => !!document.querySelector('.fa-replay-button')), 'history loads independently of positions');
  await press('.fa-replay-button');
  await open(replaySheet);
  await until(() => js(() => !!document.querySelector('.fa-replay-seek')), 'closed-position candles');
  const finalFrame = await js(() => document.querySelector('.fa-replay-seek').max);
  await field('.fa-replay-seek', finalFrame);
  assert.match(await js(() => document.querySelector('.fa-replay-readout').innerText), /Tutup[\s\S]*\+0\.23 USDT/);
  await press(`${replaySheet} .fa-dismiss`);
  await until(() => js(() => !document.querySelector('dialog[data-sheet="replay"]')), 'closed replay closes');
  await press('.fa-tabs [role="tab"]:first-child');
  assert.equal(replayReads, 2);
  assert.equal(writes.length, 1, 'replay does not submit settings or orders');
  const closeSheet = '.fa-dialog[data-sheet="market"]';
  await press('.fa-position-card button[data-action="market"]');
  await open(closeSheet);
  assert.equal(await js(() => document.querySelector('.fa-close-amount input').value), '0.0002');
  await field('.fa-close-amount input', '0.02');
  await click('Tinjau', closeSheet);
  assert(await js(() => !!document.querySelector('.fa-dialog[open] [role="alert"]')), 'oversize close must be rejected');
  await field('.fa-close-amount input', '0.00007');
  await click('Tinjau', closeSheet);
  assert.match(await js(() => document.querySelector('.fa-dialog[open]').innerText), /0\.00007 BTC/);
  assert.equal(writes.length, 1, 'close review is read-only');
  await click('Konfirmasi', closeSheet);
  await until(() => writes.length === 2, 'intercepted close');
  assert.deepEqual(writes[1], ['/swap/order/close', { contractCoinId: String(coin.id), direction: 'SELL', type: 'MARKET_PRICE', volume: '7', entrustPrice: '0' }]);
  await until(() => js(() => !!document.querySelector('.fa-position-card')), 'position after close');
  showLarge = true;
  await press('.fa-refresh');
  assert.match(await until(() => js(() => document.querySelector('.fa-position-card .fa-desktop-metrics')?.innerText?.includes('112.81 BTC') && document.querySelector('.fa-position-card .fa-desktop-metrics').innerText), 'rounded large position'), /6,629,397\.15 USDT/);
  assert(!((await js(() => document.querySelector('.fa-position-card').innerText)).includes('kontrak')));
  await until(() => js(() => document.querySelector('.order-preview-form > .order-preview-available').innerText.replace(/\s+/g, ' ') === 'Tersedia BTC 0 USDT'), 'refresh ticket without adding other wallets');
  await js(() => document.querySelector('.fa-position-card').scrollIntoView({block:'center'}));
  await screenshot('desktop-position');
  await press('.fa-view button:last-child');
  assert(!((await js(() => document.querySelector('.fa-table').innerText)).includes('11,281,117')));
  assert.equal(await js(() => document.querySelectorAll('.fa-table .fa-position-tools button').length), 2);
  await press('.fa-view button:first-child');
  await press('.fa-tabs [role="tab"]:nth-child(2)');
  assert.match(await js(() => document.querySelector('.fa-open-card').innerText), /112\.81 BTC/);
  const cancel = '.fa-dialog[data-sheet="cancel"]';
  await press('.fa-open-card button[aria-label^="Batalkan #17"]');
  await open(cancel);
  assert.match(await js(() => document.querySelector('.fa-dialog[open]').innerText), /#17/);
  assert(await js(() => document.activeElement.hasAttribute('data-dismiss')));
  await screenshot('desktop-cancel');
  await click('Kembali', cancel);
  await until(() => js(() => !document.querySelector('.fa-dialog[data-sheet="cancel"] form')), 'dismiss cancellation');
  assert.equal(writes.length, 2, 'dismissing cancellation sends nothing');
  await press('.fa-tabs [role="tab"]:first-child');
  await call('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await until(() => js(() => innerWidth <= 916), 'phone viewport');
  assert.equal(await js(() => getComputedStyle(document.querySelector('.terminal-phone-nav')).display), 'flex', 'mobile navigation');
  assert.equal(await js(() => getComputedStyle(document.querySelector('.trade-ticker')).display), 'none', 'hide the trade ticker on mobile');
  assert(await js(() => {
    const controls = [...document.querySelectorAll('.futures-account-terminal .fa-toolbar :is(button, select)')].map(el => el.getBoundingClientRect());
    return controls.length === 4 && controls.every(box => box.height >= 44 && Math.abs(box.y + box.height / 2 - controls[0].y - controls[0].height / 2) < 1);
  }), 'phone position controls share one row with touch-sized targets');
  await choose('.terminal-book-view', 'trades');
  await until(() => js(() => document.querySelector('.terminal-book')?.dataset.tape === 'true'), 'mobile trades view');
  await choose('.terminal-book-view', 'both');
  await until(() => js(() => document.querySelector('.terminal-book')?.dataset.tape === 'false'), 'mobile book view');
  assert.equal(await js(() => getComputedStyle(document.querySelector('.terminal-book .terminal-tabs')).display), 'none', 'hide desktop book tabs');
  await until(() => js(() => document.querySelector('[data-panel="order"]')?.dataset.slot === 'order' && document.querySelector('[data-panel="book"]')?.dataset.slot === 'book'), 'phone panel order');
  const geometry = await js(() => {
    const box = selector => document.querySelector(selector).getBoundingClientRect();
    const order = box('[data-panel="order"]'), book = box('[data-panel="book"]');
    return { scroll: document.documentElement.scrollWidth, viewport: document.documentElement.clientWidth,
      orderTop: order.top, bookTop: book.top, unitRight: box('.order-preview-number[data-kind="amount"] button').right, orderRight: order.right };
  });
  assert(geometry.scroll === geometry.viewport && Math.abs(geometry.orderTop - geometry.bookTop) <= 1 && geometry.unitRight <= geometry.orderRight,
    `mobile book/ticket overflow: ${JSON.stringify(geometry)}`);
  await js(() => window.scrollTo(0, 0));
  assert.deepEqual(await style(short, 'backgroundColor', 'height'), ['rgb(244, 95, 79)', '40px']);
  await assertSurfaceMatch('rgb(2, 2, 3)');
  assert.equal((await style('.terminal-phone-nav', 'backgroundColor'))[0], 'rgb(2, 2, 3)');
  await screenshot('mobile');
  await press(`${settings}:first-child`);
  await open(margin);
  assert.deepEqual(await style(margin, 'width', 'borderRadius'), ['390px', '16px 16px 0px 0px']);
  assert(await js(() => document.querySelector('.order-preview-margin-options [aria-label="Cross"]').getBoundingClientRect().top < document.querySelector('.order-preview-margin-options [aria-label="Isolated"]').getBoundingClientRect().top));
  await screenshot('mobile-margin');
  await press(`${margin} .order-preview-dismiss`);
  await until(() => js(() => !document.querySelector('.order-preview-confirm[data-kind="margin"]')), 'mobile margin closed');
  await press(`${settings}:nth-child(2)`);
  await open(leverage);
  assert.deepEqual(await style(leverage, 'width', 'padding'), ['390px', '28px 16px 24px']);
  await screenshot('mobile-leverage');
  await click('Batalkan', leverage);
  await until(() => js(() => !document.querySelector('.order-preview-confirm[data-kind="leverage"]')), 'mobile leverage closed');
  await press(`${settings}:last-child`);
  await open('.order-preview-confirm[data-kind="unit"]');
  await screenshot('mobile-unit');
  await click('Batalkan', '.order-preview-confirm[data-kind="unit"]');
  await until(() => js(() => !document.querySelector('.order-preview-confirm[data-kind="unit"]')), 'mobile unit closed');
  await js(() => document.querySelector('.terminal-pair-trigger').click());
  await until(() => js(() => !!document.querySelector('.market-picker-panel:popover-open')), 'mobile picker');
  await until(() => js(() => Math.abs(document.querySelector('.market-picker-panel:popover-open').getBoundingClientRect().bottom - innerHeight) < 1), 'picker sheet alignment');
  await screenshot('market-picker');
  await js(() => document.querySelector('.market-picker-heading button').click());
  await press(shareButton);
  await open(shareSheet);
  await shareReady();
  assert.deepEqual(await style(shareSheet, 'width', 'borderRadius'), ['390px', '16px 16px 0px 0px']);
  await call('Emulation.setDeviceMetricsOverride', { width: 320, height: 650, deviceScaleFactor: 1, mobile: true });
  assert(await js(() => {
    const d = document.querySelector('.fa-dialog[data-sheet="share"]');
    const card = d.querySelector('.fa-share-preview');
    const roe = card.querySelector('.fa-share-roe');
    const compactInputs = [...d.querySelectorAll('input[type="checkbox"]')].every(input => input.offsetWidth === 16 && input.offsetHeight === 16);
    return Math.abs(d.getBoundingClientRect().bottom - innerHeight) <= 1 && d.scrollWidth === d.clientWidth && card.scrollWidth === card.clientWidth &&
      card.querySelectorAll('dd').length === 4 && roe.offsetHeight < 24 && compactInputs;
  }), 'the full preview fits on a narrow phone');
  await screenshot('mobile-share');
  await call('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await press(`${shareSheet} .fa-dismiss`);
  await until(() => js(() => !document.querySelector('.fa-dialog[data-sheet="share"]')), 'mobile share closed');
  await press('.fa-position-card button[data-action="market"]');
  await open(closeSheet);
  assert.equal(await js(() => document.querySelector('.fa-close-range input').max), '11281117');
  await screenshot('mobile-close');
  await click('Batalkan', closeSheet);
  await until(() => js(() => !document.querySelector('.fa-dialog[data-sheet="market"] form')), 'mobile close dismissed');
  await js(() => document.querySelector('.fa-position-card').scrollIntoView({block:'center'}));
  await screenshot('mobile-position');
  await press('.fa-tabs [role="tab"]:nth-child(2)');
  await press('.fa-open-card button[aria-label^="Batalkan #17"]');
  await open(cancel);
  assert.deepEqual(await style(cancel, 'width', 'borderRadius', 'backgroundColor'), ['390px', '16px 16px 0px 0px', 'rgb(23, 24, 26)']);
  await screenshot('mobile-cancel');
  await click('Konfirmasi', cancel);
  await until(() => writes.length === 3, 'intercepted cancel');
  assert.deepEqual(writes[2], ['/swap/order/cancel', { entrustId: '17' }]);
  await until(() => js(() => !document.querySelector('.fa-open-card') && document.querySelector('.fa-empty')?.innerText.includes('Tidak ada order terbuka')), 'canceled order removed');
  assert.doesNotMatch(await js(() => document.querySelector('.futures-account-terminal').innerText), /Permintaan dikirim\. Periksa status di panel/);
  await js(() => document.querySelector('.demo-workspace__views button:last-child').click());
  await until(canvas, 'mobile chart');
  assert(await chartLayout(), 'mobile chart toolbar');
  await until(() => js(() => !!document.querySelector('.terminal-chart-bar button.order-last[aria-disabled="false"]')), 'chart interval overflow');
  await press('.terminal-chart-bar button.order-last');
  assert(await js(() => document.querySelector('.terminal-chart-bar .terminal-scroll-row [role="group"]').scrollLeft > 0));
  await js(() => { document.documentElement.dataset.theme = 'light'; });
  assert(await js(() => getComputedStyle(document.querySelector('.muani-futures-terminal')).backgroundColor === 'rgb(255, 255, 255)'));
  await js(() => document.querySelector('.demo-workspace__views button:first-child').click());
  await assertSurfaceMatch('rgb(255, 255, 255)');
  for (const selector of ['.terminal-phone-nav', '.demo-workspace__grid']) {
    assert.equal((await style(selector, 'backgroundColor'))[0], 'rgb(255, 255, 255)', selector);
  }
  assert.equal(writes.length, 3, 'only the intercepted open, close, and cancel are expected');

  pooled = true;
  await call('Emulation.setDeviceMetricsOverride', { width: 1440, height: 950, deviceScaleFactor: 1, mobile: false });
  for (const { symbol } of pooledContracts) {
    await call('Page.navigate', { url: `${origin}/pro/id/trade/futures?symbol=${encodeURIComponent(symbol)}` });
    await until(() => js(`() => location.search === ${JSON.stringify(`?symbol=${encodeURIComponent(symbol)}`)} && document.querySelector('.terminal-pair-trigger')?.innerText.includes(${JSON.stringify(symbol.split('/')[0])}) && document.querySelector('.order-preview-form > .order-preview-available')?.innerText.replace(/\\s+/g, ' ') === 'Tersedia Futures USDT bersama 17.23 USDT'`), `${symbol} sees the shared balance`);
  }
  const transfer = '.asset-transfer-form';
  const reviewTransfer = '.asset-transfer-review';
  const transferReady = from => js(`() => document.querySelector('.asset-transfer-accounts select')?.value === ${JSON.stringify(from)} && !document.querySelector('.asset-transfer-form fieldset').disabled && document.querySelector('.asset-transfer-available output').innerText !== '— USDT'`);
  const confirmTransfer = async () => {
    await click('Tinjau transfer', transfer);
    await open(reviewTransfer);
    await click('Konfirmasi', reviewTransfer);
  };
  await call('Page.navigate', { url: `${origin}/pro/id/dashboard` });
  await until(() => js(() => document.querySelector('.asset-value')?.innerText.includes('3.584.000')), 'account overview with real Spot and Futures values');
  assert.equal(await js(() => document.querySelector('.asset-sidebar [aria-current="page"]').innerText.trim()), 'Dashboard');
  await screenshot('dashboard');
  const originalWallets = reads['/uc/asset/wallet'];
  const walletRow = (unit, balance, frozenBalance = 0) => ({ coin: { unit }, balance, frozenBalance });
  const allUnpriced = ok([walletRow('UNPRICEDFIXTURE', 7), walletRow('ZEROFIXTURE', 0)]);
  const refreshDashboard = async value => {
    reads['/uc/asset/wallet'] = value;
    const before = poolReads.length;
    await until(() => js(() => !!document.querySelector('.asset-heading button:enabled')), 'Dashboard refresh enabled');
    await click('Perbarui', '.asset-heading');
    await until(() => poolReads.length > before, 'same dashboard refresh reads shared balance');
    await until(() => js(() => !!document.querySelector('.asset-heading button:enabled')), 'Dashboard refresh settled');
  };
  const mixedWallets = ok([walletRow('BCH', 1.5, .5), ...allUnpriced.data]);
  pooledWallets[0].usdtBalance = 900;
  pooledWallets[0].usdtFrozenBalance = null; // Stale per-pair amounts do not participate in the pooled total.
  riskMissing = true;
  await refreshDashboard(mixedWallets);
  await until(() => js(() => document.querySelector('#overview-total')?.textContent === 'Subtotal nilai dompet dengan harga'), 'priced Spot and Futures subtotal');
  assert.match(await js(() => document.querySelector('.asset-summary').innerText), /8\.384\.000[\s\S]*Belum dihitung karena harga tidak tersedia: UNPRICEDFIXTURE\./);
  assert.match(await js(() => document.querySelector('section[aria-labelledby="overview-spot"]').innerText), /8\.000\.000[\s\S]*Subtotal aset Spot dengan harga/);
  assert.match(await js(() => document.querySelector('section[aria-labelledby="overview-futures"]').innerText), /384\.000[\s\S]*24 USDT/);
  await screenshot('dashboard-subtotal');
  Object.assign(pooledWallets[0], { usdtBalance: 0, usdtFrozenBalance: 0 });
  const originalQuotes = reads['/market/symbol-thumb-trend'];
  reads['/market/symbol-thumb-trend'] = [];
  await refreshDashboard(mixedWallets);
  assert.equal(await js(() => document.querySelector('.asset-value').innerText.replace(/\s+/g, ' ')), 'Rp 384.000');
  assert.match(await js(() => document.querySelector('.asset-summary').innerText), /Belum dihitung karena harga tidak tersedia: BCH, UNPRICEDFIXTURE\./);
  reads['/market/symbol-thumb-trend'] = originalQuotes;
  await refreshDashboard(mixedWallets);
  await press('button[aria-label="Sembunyikan saldo"]');
  assert.doesNotMatch(await js(() => document.querySelector('.asset-main').innerText), /8\.384\.000|8\.000\.000|UNPRICEDFIXTURE|Subtotal/);
  await press('button[aria-label="Sembunyikan saldo"]');
  await refreshDashboard(allUnpriced);
  await until(() => js(() => document.querySelector('.asset-value')?.innerText.includes('384.000')), 'valued Futures only, no fake Spot total');
  assert.match(await js(() => document.querySelector('section[aria-labelledby="overview-spot"]').innerText), /Spot[^\n]*\n+—/);
  poolEmpty = true;
  await refreshDashboard(allUnpriced);
  await until(() => js(() => document.querySelector('.asset-summary')?.innerText.includes('Estimasi nilai pasar belum tersedia.')), 'all funded assets are unpriced');
  assert.equal(await js(() => document.querySelector('.asset-value').innerText), '—');
  poolEmpty = false;
  riskMissing = true;
  await refreshDashboard({ code: 5030 });
  await until(() => js(() => document.querySelector('.asset-summary')?.innerText.includes('Estimasi tidak tersedia: saldo akun tidak tersedia.')), 'failed Spot read differs from unpriced Spot');
  assert.equal(await js(() => document.querySelector('.asset-value').innerText), '—');
  assert.match(await js(() => document.querySelector('section[aria-labelledby="overview-futures"]').innerText), /384\.000/);
  riskMissing = false;
  await refreshDashboard(originalWallets);
  await until(() => js(() => document.querySelector('.asset-value')?.innerText.includes('3.584.000')), 'Dashboard recovered');
  await press('.asset-heading a[href$="/asset/transfer"]');
  await until(() => transferReady('SPOT'), 'Dashboard opens Transfer page');
  assert.equal(await js(() => location.pathname), '/pro/id/asset/transfer');
  await screenshot('transfer');
  await call('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await until(() => js(() => innerWidth <= 916), 'mobile transfer viewport');
  assert(await js(() => document.documentElement.scrollWidth === document.documentElement.clientWidth));
  await screenshot('mobile-transfer');
  await call('Emulation.setDeviceMetricsOverride', { width: 1440, height: 950, deviceScaleFactor: 1, mobile: false });
  await press('.asset-crumb a[href$="/wallet"]');
  await until(() => js(() => document.querySelector('h1')?.textContent === 'Akun Spot'), 'Spot account default');
  await until(() => js(() => document.querySelector('.asset-value')?.innerText.includes('3.200.000')), 'Spot total excludes Futures');
  await screenshot('wallet-spot');
  await press('button[aria-label="Sembunyikan saldo"]');
  assert(await js(() => !/3\.200\.000|\b200\b/.test(document.querySelector('.asset-main').innerText)), 'masked balances not in page text');
  await press('button[aria-label="Sembunyikan saldo"]');
  await call('Emulation.setDeviceMetricsOverride', { width: 390, height: 844, deviceScaleFactor: 1, mobile: true });
  await until(() => js(() => innerWidth <= 916), 'mobile wallet viewport');
  assert(await js(() => document.documentElement.scrollWidth === document.documentElement.clientWidth && !!document.querySelector('.asset-sidebar a[href$="asset=futures"]')?.getBoundingClientRect().width));
  await screenshot('mobile-wallet');
  await call('Emulation.setDeviceMetricsOverride', { width: 1440, height: 950, deviceScaleFactor: 1, mobile: false });
  reads['/uc/asset/wallet'] = ok([walletRow('USDT', 200), ...allUnpriced.data]);
  await click('Muat ulang', '.asset-heading');
  await until(() => js(() => document.querySelector('.asset-summary h2')?.textContent === 'Subtotal aset Spot dengan harga'), 'partial Spot estimate');
  assert.match(await js(() => document.querySelector('.asset-summary').innerText), /3\.200\.000 IDR[\s\S]*Belum dihitung karena harga tidak tersedia: UNPRICEDFIXTURE\./);
  await field('input[type="search"]', 'unpricedfixture');
  assert.equal(await js(() => document.querySelector('.asset-spot-table tbody').rows.length), 1);
  assert.match(await js(() => document.querySelector('.asset-value').innerText), /3\.200\.000 IDR/);
  await press('.asset-check input');
  await press('.asset-spot-table thead button');
  assert.match(await js(() => document.querySelector('.asset-value').innerText), /3\.200\.000 IDR/);
  await press('button[aria-label="Sembunyikan saldo"]');
  assert.doesNotMatch(await js(() => document.querySelector('.asset-summary').innerText), /3\.200\.000|Subtotal|UNPRICEDFIXTURE/);
  assert.equal(await js(() => document.querySelector('.asset-spot-table tbody td:last-child [aria-hidden]')?.textContent), '••••••');
  await press('button[aria-label="Sembunyikan saldo"]');
  reads['/uc/asset/wallet'] = allUnpriced;
  await click('Muat ulang', '.asset-heading');
  await until(() => js(() => document.querySelector('.asset-summary').innerText.includes('Estimasi belum tersedia.')), 'no fake zero subtotal for unpriced balances');
  assert.equal(await js(() => document.querySelector('.asset-value').innerText), '—');
  reads['/uc/asset/wallet'] = originalWallets;
  const walletUrl = `${origin}/pro/id/wallet?asset=futures`;
  const walletValue = () => js(() => document.querySelector('.fw-value')?.innerText.replace(/\s+/g, ' '));
  const walletRows = () => js(() => [...document.querySelectorAll('.fw-table tbody th .fw-coin > span:last-child')].map(cell => cell.innerText.trim().replace(/\s+/g, ' ')));
  const waitBalance = value => until(async () => await walletValue() === value, `Futures wallet: ${value}`);
  await press('.asset-sidebar a[href$="?asset=futures"]');
  await waitBalance('24 USDT');
  assert.equal(await js(() => document.querySelector('h1')?.textContent), 'Futures USDT-M');
  assert.deepEqual(await walletRows(), ['USDT Saldo bersama · BTC / ETH / LTC / SOL']);
  assert.equal(await js(() => document.querySelector('.fw-table tbody td:nth-child(3)').innerText), '17,23456789');
  assert.deepEqual(await style('.fw-summary', 'borderRadius', 'minHeight'), ['16px', '314px']);
  assert.equal((await style('.fw-table tbody td:last-child', 'position'))[0], 'sticky');
  await screenshot('wallet-futures-pooled');

  const extra = { ...otherWallets[0], id: 81, contractCoin: { ...coin, symbol: 'BCH/USDT' }, usdtBalance: 7, usdtFrozenBalance: 2 };
  const zero = { ...extra, id: 82, contractCoin: { ...extra.contractCoin, symbol: 'LINK/USDT' }, usdtBalance: 0, usdtFrozenBalance: 0 };
  extraWallets = [extra, zero];
  pooledWallets[0].usdtBalance = 900;
  pooledWallets[0].usdtFrozenBalance = null;
  riskMissing = true;
  noFreshMark = true;
  await call('Page.reload');
  await waitBalance('33 USDT');
  assert.deepEqual(await walletRows(), ['USDT Saldo bersama · BTC / ETH / LTC / SOL', 'BCH/USDT', 'LINK/USDT']);
  assert.deepEqual(await js(() => [...document.querySelectorAll('.fw-table tbody tr:first-child td')].slice(1, 5).map(td => td.innerText)), ['—', '1', '4', '—']);
  assert.match(await js(() => document.querySelector('.fw-notice').innerText), /Saldo USDT yang bisa dipakai belum tersedia/);
  assert.match(await js(() => document.querySelector('.fw-stats div:last-child dd').innerText), /— USDT/);
  await press('.fw-assets-head input');
  assert.deepEqual(await walletRows(), ['USDT Saldo bersama · BTC / ETH / LTC / SOL', 'BCH/USDT']);
  await press('.fw-summary button');
  assert.deepEqual(await walletRows(), ['USDT Saldo bersama · BTC / ETH / LTC / SOL', 'BCH/USDT', 'LINK/USDT']);
  assert.match(await walletValue(), /^••••••[^\d]*USDT$/);
  assert(await js(() => document.querySelector('.fw-assets-head input').disabled && document.querySelectorAll('.fw-estimate').length === 0 && [...document.querySelectorAll('.fw-table tbody td:not(:last-child)')].every(td => !!td.querySelector('[aria-hidden="true"]'))));
  await press('.fw-summary button');
  await press('.fw-assets-head input');
  poolFailed = true;
  await click('Muat ulang', '.fw-secondary');
  await until(() => js(() => document.querySelector('.fw-notice')?.innerText.includes('Saldo Futures belum tersedia')), 'wallet fails closed without pool state');
  assert.equal(await walletValue(), '— USDT');
  assert.deepEqual(await walletRows(), ['BCH/USDT', 'LINK/USDT']);
  Object.assign(pooledWallets[0], { usdtBalance: 0, usdtFrozenBalance: 0 });
  poolFailed = riskMissing = noFreshMark = pooled = showLarge = false;
  extraWallets = [];
  await call('Page.navigate', { url: walletUrl });
  await waitBalance('3.098 USDT');
  assert((await walletRows()).includes('BTC/USDT'));
  await until(() => js(() => /\+0\.18 USDT/.test(document.querySelector('.fw-stats div:last-child dd')?.innerText)), 'fresh engine mark values Futures PnL');
  await screenshot('wallet-futures-legacy');
  await call('Emulation.setDeviceMetricsOverride', { width: 320, height: 844, deviceScaleFactor: 1, mobile: true });
  await until(() => js(() => innerWidth === 320 && document.querySelector('.fw-mobile-assets')?.getClientRects().length), 'mobile Futures wallet cards');
  assert.equal((await style('.asset-sidebar', 'display'))[0], 'none');
  assert.equal((await style('.fw-table-scroll', 'display'))[0], 'none');
  assert.equal((await style('.fw-summary', 'borderTopWidth'))[0], '0px');
  assert.equal(await js(() => document.querySelector('.fw-search').getBoundingClientRect().width), 288);
  await field('.fw-search input', 'eth');
  assert.equal(await js(() => document.querySelector('.fw-mobile-assets').children.length), 1);
  assert.match(await js(() => document.querySelector('.fw-mobile-assets h3').innerText), /ETH\/USDT/);
  assert.equal(await walletValue(), '3.098 USDT');
  assert(await js(() => document.documentElement.scrollWidth === document.documentElement.clientWidth));
  await field('.fw-search input', 'BTC');
  await js(() => { document.documentElement.dataset.theme = 'light'; });
  await screenshot('mobile-wallet-futures');
  await call('Emulation.setDeviceMetricsOverride', { width: 1440, height: 950, deviceScaleFactor: 1, mobile: false });
  await until(async () => (await walletRows()).length === 4, 'mobile search does not hide desktop rows');
  pooled = true;
  await call('Page.navigate', { url: `${origin}/pro/en/wallet?asset=futures` });
  await waitBalance('24 USDT');
  assert.deepEqual(await walletRows(), ['USDT Shared balance · BTC / ETH / LTC / SOL']);
  assert.equal(await js(() => document.querySelector('.fw-actions a[href*="transfer"]').pathname), '/pro/en/asset/transfer');
  assert.deepEqual(await js(() => [...document.querySelectorAll('.fw-secondary a')].map(link => link.pathname)),
    ['/pro/en/asset/deposit', '/pro/en/asset/withdraw', '/pro/en/history/funding/depositwithdraw']);
  await call('Page.navigate', { url: walletUrl });
  await waitBalance('24 USDT');
  assert.equal(writes.length, 3, 'Wallet inspection and toggles write nothing');
  await press('.fw-actions a[href$="transfer?from=futures"]');
  await until(() => transferReady('SWAP'), 'Futures Wallet opens transfer with Futures as source');
  assert.equal(await js(() => document.querySelectorAll('.asset-transfer-form select').length), 2, 'no pair selector for one wallet');
  await click('MAX', transfer);
  assert.equal(await js(() => document.querySelector('.asset-transfer-form input[inputmode="decimal"]').value), '17.23456789');
  await click('Tinjau transfer', transfer);
  await open(reviewTransfer);
  assert.match(await js(() => document.querySelector('.asset-transfer-review').innerText), /Futures USDT-M[\s\S]*Spot[\s\S]*17\.23456789 USDT/);
  assert.equal(writes.length, 3, 'preview does not move funds');
  await click('Batalkan', reviewTransfer);
  await until(() => js(() => !document.querySelector('.asset-transfer-review[open]')), 'transfer review canceled');
  await confirmTransfer();
  await until(() => writes.length === 4, 'intercepted shared withdrawal');
  assert.deepEqual(writes[3], ['/swap/wallet/trans', { unit: 'USDT', from: 'SWAP', to: 'SPOT', amount: '17.23456789' }]);
  await until(() => transferReady('SWAP'), 'shared balance refreshed');
  await press('.asset-transfer-form button[aria-label="Balik arah transfer"]');
  await field('.asset-transfer-form input[inputmode="decimal"]', '1');
  await confirmTransfer();
  await until(() => writes.length === 5, 'intercepted shared deposit');
  assert.deepEqual(writes[4], ['/swap/wallet/trans', { unit: 'USDT', from: 'SPOT', to: 'SWAP', amount: '1' }]);
  await until(() => transferReady('SPOT'), 'shared internal transfer refreshed');

  await call('Page.navigate', { url: `${origin}/pro/en/wallet?asset=futures#transfer` });
  await until(() => transferReady('SWAP'), 'old EN Futures hash opens transfer');
  assert.equal(await js(() => location.pathname + location.search), '/pro/en/asset/transfer?from=futures');
  riskMissing = true;
  await call('Page.navigate', { url: `${origin}/pro/id/wallet#transfer` });
  await until(() => transferReady('SPOT'), 'old ID Spot hash opens transfer despite missing futures risk');
  await press('.asset-transfer-form button[aria-label="Balik arah transfer"]');
  assert.equal(await transferReady('SWAP'), false, 'withdrawal blocked without fresh Cross marks');
  poolFailed = true;
  const beforeFailure = poolReads.length;
  await call('Page.reload');
  await until(() => poolReads.length > beforeFailure, 'failed shared endpoint');
  await until(() => js(() => document.querySelector('.asset-transfer-form [role="status"]')?.textContent.includes('Saldo transfer belum tersedia')), 'transfer fails closed');
  assert.equal(await transferReady('SPOT'), false);

  await call('Page.navigate', { url: `${origin}/pro/id/wallet` });
  await until(() => js(() => document.querySelector('h1')?.textContent === 'Akun Spot'), 'Wallet renders funding links');
  await press('.asset-heading a[href$="/asset/deposit"]');
  const noOverflow = () => js(() => document.documentElement.scrollWidth === document.documentElement.clientWidth);
  const viewport = (width, mobile) => call('Emulation.setDeviceMetricsOverride', { width, height: mobile ? 844 : 950, deviceScaleFactor: 1, mobile });
  const key = async (name, code) => {
    for (const type of ['keyDown', 'keyUp']) await call('Input.dispatchKeyEvent', { type, key: name, code: name, windowsVirtualKeyCode: code });
  };
  await until(() => js(() => document.querySelector('.funding-preview h1')?.textContent === 'Deposit'), 'Wallet opens Deposit');
  const fundingCalls = backendCalls.length;
  for (const [locale, width] of [['id', 1440], ['en', 320]]) {
    const en = locale === 'en';
    await viewport(width, en);
    await call('Page.navigate', { url: `${origin}/pro/${locale}/asset/deposit` });
    await until(() => js(`() => document.documentElement.lang === '${locale}' && document.querySelector('.deposit-preview-coin-picker select')?.value === 'USDT'`), `${locale} Deposit preview`);
    assert.match(await js(() => document.querySelector('.deposit-preview-warning').innerText), en ? /do not send funds[\s\S]*No deposit address or QR/ : /jangan kirim dana[\s\S]*Alamat deposit dan kode QR tidak tersedia/);
    assert.equal(await js(() => document.querySelectorAll('.funding-preview input, .funding-preview form, .funding-preview img[alt*="QR"]').length), 0);
    const network = '.deposit-preview-steps > li:nth-child(2) select';
    await choose(network, 'TRC20');
    await until(() => js(() => document.querySelector('.deposit-preview-details')?.innerText.includes('TRC20')), 'preview network details');
    await choose('.deposit-preview-coin-picker select', 'BTC');
    await until(() => js(() => !document.querySelector('.deposit-preview-details')), 'changing deposit coin resets network');
    await choose('.deposit-preview-filter select', 'ETH');
    await until(() => js(() => document.querySelector('.deposit-preview-empty [role="status"]')?.innerText.includes('ETH')), 'deposit history coin filter');
    await press('.deposit-preview-faq summary');
    assert(await js(() => document.querySelector('.deposit-preview-faq details').open));
    assert(await noOverflow(), `${locale} Deposit fits the viewport`);
    await screenshot(en ? 'mobile-deposit' : 'deposit');

    if (en) await press('.funding-mobile summary');
    await press(`${en ? '.funding-mobile .funding-nav' : '.funding-preview > .funding-nav'} a[href$="/asset/withdraw"]`);
    await until(() => js(`() => location.pathname === '/pro/${locale}/asset/withdraw' && !!document.querySelector('.withdraw-preview h1')`), `${locale} Withdrawal preview`);
    assert(await js(() => document.querySelector('.funding-fields select').disabled && document.querySelectorAll('.funding-fields :is(input, button):disabled').length === 2));
    assert.deepEqual(await js(() => [...document.querySelector('.withdraw-steps > li:first-child select').options].map(option => option.textContent)),
      [en ? 'Select coin' : 'Pilih koin', 'USDT', 'BTC', 'ETH', 'SOL', 'XRP', 'DOGE']);
    await choose('.withdraw-steps > li:first-child select', 'USDT');
    await choose('.funding-fields select', 'ERC20');
    assert.equal(await js(() => document.querySelectorAll('.funding-fields :is(input, button):disabled').length), 2);
    await screenshot(en ? 'mobile-withdraw' : 'withdraw');
    await js(() => document.querySelector('.funding-tabs [aria-selected="true"]').focus());
    await key('ArrowRight', 39);
    await until(() => js(() => document.querySelector('.funding-internal a').getBoundingClientRect().height > 0), 'withdrawal internal tab via keyboard');
    assert.equal(await js(() => document.querySelector('.funding-internal a').pathname), `/pro/${locale}/asset/transfer`);
    assert(await noOverflow(), `${locale} Withdrawal fits the viewport`);
  }
  assert.deepEqual(backendCalls.slice(fundingCalls), [], 'funding previews make no account-data or transaction requests except header session check');
  assert.equal(writes.length, 5, 'funding previews make no writes');

  const panel = '.asset-order-panel';
  const filters = `${panel} .asset-order-filters`;
  const orderText = () => js(() => document.querySelector('.asset-order-panel tbody')?.innerText);
  await viewport(1440, false);
  await call('Page.navigate', { url: `${origin}/pro/id/history/spot/openorders` });
  await until(async () => (await orderText())?.includes('fixture-spot-btc'), 'loaded Spot order');
  assert.equal((await style(panel, 'borderRadius'))[0], '16px');
  assert.equal(await js(() => document.querySelector('.asset-sidebar [aria-current="page"]').pathname), '/pro/id/history/spot/openorders');
  await choose(`${filters} label:first-child select`, 'MARKET_PRICE');
  assert.match(await orderText(), /fixture-spot-btc/);
  await click('Cari', filters);
  await until(() => js(() => document.querySelector('.asset-order-empty')?.innerText === 'Tidak ada hasil yang cocok.'), 'filter excludes Spot order');
  await click('Atur ulang filter', filters);
  assert.match(await orderText(), /fixture-spot-btc/);
  await screenshot('spot-orders');
  await js(() => document.querySelector('.asset-order-tabs [aria-selected="true"]').focus());
  await key('ArrowRight', 39);
  await until(async () => (await orderText())?.includes('fixture-spot-bch'), 'Spot order history');
  await key('End', 35);
  await until(async () => (await orderText())?.includes('fixture-fill'), 'Spot trade history');

  canceled = pooled = poolFailed = riskMissing = false;
  await call('Page.navigate', { url: `${origin}/pro/id/history/futures/openorders` });
  await until(() => js(() => !!document.querySelector('.asset-order-panel button[aria-label^="Batalkan #17"]')), 'loaded Futures order');
  await choose(`${filters} label:nth-child(2) select`, 'MARKET_PRICE');
  await until(() => js(() => document.querySelector('.asset-order-empty')?.innerText.includes('Tidak ada order yang cocok dengan filter')), 'filter excludes Futures order');
  await click('Atur ulang filter', filters);
  assert.match(await orderText(), /112\.81 BTC/);
  assert.doesNotMatch(await orderText(), /11,281,117/);
  await screenshot('futures-orders');
  await js(() => { document.documentElement.dataset.theme = 'light'; });
  await press(`${panel} [role="tab"]:first-child`);
  const historyPosition = `${panel} .fa-position-card`;
  await until(() => js(() => {
    const card = document.querySelector('.asset-order-panel .fa-position-card');
    return card?.innerText.includes('58,765.4') && /0\.18\s+USDT/.test(card.innerText) && !!card.querySelector('.fa-pnl-idr');
  }), 'history position shows live-mark comparison and PnL');
  const historyText = await js(() => document.querySelector('.asset-order-panel .fa-position-card').innerText);
  assert.match(historyText, /0\.00023 BTC/);
  assert.doesNotMatch(historyText, /58,000\.125|\bkontrak\b/);
  assert.equal((await style(`${historyPosition} .fa-phone-metrics`, 'display'))[0], 'none');
  assert(await js(() => {
    let surface = document.querySelector('.asset-order-panel .fa-position-card');
    while (getComputedStyle(surface).backgroundColor === 'rgba(0, 0, 0, 0)') surface = surface.parentElement;
    return getComputedStyle(surface).backgroundColor === getComputedStyle(document.querySelector('body > header')).backgroundColor;
  }), 'history position surface matches the Muani theme');
  await screenshot('futures-history-position-light');
  await click('Versi Ringan', `${panel} .fa-view`);
  await until(() => js(() => document.querySelector('.asset-order-panel .fa-position-table')?.innerText.includes('BTC')), 'history Lite position layout');
  await click('Detail', `${panel} .fa-view`);
  await press(`${historyPosition} button[aria-label^="Tutup market BTC/USDT"]`);
  await open('.asset-order-panel dialog[data-sheet="market"]');
  await key('Escape', 27);
  await until(() => js(() => !document.querySelector('.asset-order-panel dialog[open]')), 'history close dismissed');
  assert.equal(writes.length, 5, 'opening the history position dialog writes nothing');
  await js(() => { delete document.documentElement.dataset.theme; });
  await viewport(390, true);
  await until(() => js(() => innerWidth === 390), 'history position mobile viewport');
  assert(await noOverflow());
  assert.equal((await style(`${historyPosition} .fa-desktop-metrics`, 'display'))[0], 'none');
  assert(await js(() => {
    const tabs = document.querySelector('.futures-account-history .fa-tabs').getBoundingClientRect();
    const refresh = document.querySelector('.futures-account-history .fa-refresh').getBoundingClientRect();
    return refresh.top < tabs.bottom && refresh.left >= tabs.right - 1 && refresh.width >= 44;
  }), 'mobile refresh shares the history tab row');
  await screenshot('mobile-futures-history-position');
  await viewport(1440, false);
  noFreshMark = true;
  await call('Page.reload');
  await until(() => js(() => !!document.querySelector('.asset-order-panel button[aria-label^="Batalkan #17"]')), 'Futures order reloaded');
  await press(`${panel} [role="tab"]:first-child`);
  await until(() => js(() => !!document.querySelector('.fa-mark-notice')), 'history marks must be fresh');
  assert(await js(() => !document.querySelector('.asset-order-panel .fa-pnl-idr')));
  noFreshMark = false;
  await press(`${panel} [role="tab"]:nth-child(2)`);
  const cancelHistory = `${panel} dialog[data-sheet="cancel"]`;
  await press(`${panel} button[aria-label^="Batalkan #17"]`);
  await open(cancelHistory);
  await click('Kembali', cancelHistory);
  await until(() => js(() => !document.querySelector('.asset-order-panel dialog[data-sheet="cancel"][open]')), 'dismissed Futures history cancellation');
  assert.equal(writes.length, 5, 'browsing history and dismissing cancel do not write');
  await press(`${panel} button[aria-label^="Batalkan #17"]`);
  await open(cancelHistory);
  await click('Konfirmasi', cancelHistory);
  await until(() => writes.length === 6, 'intercepted Futures history cancellation');
  assert.deepEqual(writes[5], ['/swap/order/cancel', { entrustId: '17' }]);
  await viewport(320, true);
  for (const page of ['futures', 'spot']) {
    await call('Page.navigate', { url: `${origin}/pro/en/history/${page}/openorders` });
    await until(() => js(`() => location.pathname === '/pro/en/history/${page}/openorders' && !!document.querySelector('.asset-order-tabs [aria-selected="true"]')`), `mobile EN ${page} history`);
    assert.match(await js(() => document.querySelector('.asset-order-tabs [aria-selected="true"]').innerText), /^Open Orders/);
    assert.equal((await style('.asset-sidebar', 'display'))[0], 'none');
    assert(await noOverflow(), `${page} history fits at 320px`);
    await screenshot(`mobile-${page}-orders`);
  }
  await click('Cancel', '.asset-order-scroll');
  await until(() => writes.length === 7, 'intercepted Spot history cancellation');
  assert.deepEqual(writes[6], [`/exchange/order/cancel/${spotOrder.orderId}`]);
  await until(() => js(() => !document.querySelector('.asset-order-scroll tbody tr')), 'Spot order removed');

  const fundingPath = '/pro/id/history/funding/depositwithdraw';
  fundingFixtureEnabled = true;
  await viewport(1440, false);
  await call('Page.navigate', { url: origin + fundingPath });
  const fundingRows = () => js(() => [...document.querySelectorAll('.asset-order-panel [role="tabpanel"]:not([hidden]) tbody tr')].map(row => row.textContent));
  await until(async () => (await fundingRows()).some(row => row.includes('25.12345678')), 'loaded funding ledger');
  assert.equal(await js(() => document.querySelector('.asset-sidebar [aria-current="page"]').pathname), fundingPath);
  assert.equal((await style(panel, 'borderRadius'))[0], '16px');
  assert.match((await fundingRows()).join('\n'), /0\.01234567/);
  await screenshot('funding-history');
  await choose(`${filters} label:first-child select`, 'USDT');
  assert.equal((await fundingRows()).length, 1);
  await choose(`${filters} label:nth-child(2) select`, '1');
  await until(() => js(() => document.querySelector('.asset-order-empty')?.innerText.includes('Tidak ada catatan yang cocok')), 'funding filters distinguish no matches');
  await click('Atur ulang filter', filters);
  assert.equal((await fundingRows()).length, 2);
  await press(`${panel} button[aria-label="Sembunyikan saldo"]`);
  assert.equal((await fundingRows()).length, 0, 'hidden funding records are removed from the DOM');
  await press(`${panel} button[aria-label="Sembunyikan saldo"]`);
  await until(async () => (await fundingRows()).length === 2, 'show funding history again');
  await js(() => document.querySelector('.asset-order-tabs [aria-selected="true"]').focus());
  await key('End', 35);
  await until(async () => (await fundingRows()).some(row => row.includes('2.12345678') && row.includes('Spot') && row.includes('Futures')), 'funding transfer records via keyboard');
  await screenshot('funding-history-transfers');
  await choose(`${filters} select`, 'SWAP');
  await until(async () => (await fundingRows()).length === 0, 'transfer direction filter');
  await click('Atur ulang filter', filters);
  assert.equal((await fundingRows()).length, 1);
  await viewport(320, true);
  fundingFixtureError = true;
  await call('Page.navigate', { url: origin + fundingPath.replace('/id/', '/en/') });
  await until(() => js(() => !!document.querySelector('.asset-order-panel [role="alert"]')), 'funding error is not an empty ledger');
  fundingFixtureError = false;
  await click('Retry', panel);
  await until(async () => (await fundingRows()).some(row => row.includes('25.12345678')), 'English funding ledger after retry');
  assert.equal((await style('.asset-sidebar', 'display'))[0], 'none');
  assert(await noOverflow());
  assert(await js(() => {
    const scroll = document.querySelector('.asset-funding-shell .asset-order-scroll');
    return scroll.scrollWidth > scroll.clientWidth && scroll.querySelector('tbody th').getBoundingClientRect().width >= 64;
  }), 'funding columns scroll without folding the asset ticker');
  await js(() => { document.documentElement.dataset.theme = 'light'; });
  await screenshot('mobile-funding-history');
  fundingFixtureEnabled = false;
  await call('Page.reload');
  await until(() => js(() => document.querySelector('.asset-order-empty')?.innerText.includes('No deposit or withdrawal records returned.')), 'empty funding ledger is not an error');

  await viewport(1440, false);
  await call('Page.navigate', { url: `${origin}/pro/id/account` });
  await until(() => js(() => document.querySelector('.asset-settings-rows')?.innerText.includes('Fixture')), 'account profile in asset shell');
  assert.equal(await js(() => document.querySelector('.asset-sidebar [aria-current="page"]').pathname), '/pro/id/account');
  assert.equal((await style('.asset-settings-panel', 'borderRadius'))[0], '16px');
  const settingsCalls = backendCalls.length;
  await press('.asset-settings-tabs a[href$="tab=security"]');
  await until(() => js(() => document.querySelectorAll('.asset-settings-status[data-configured="true"]').length === 2), 'configured security states');
  assert.deepEqual(backendCalls.slice(settingsCalls).filter(path => path === '/uc/approve/security/setting'), ['/uc/approve/security/setting']);
  assert.match(await js(() => document.querySelector('.asset-settings-rows').innerText), /Kata sandi dana\s+Belum diatur/);
  await screenshot('settings-security');
  await press('.asset-settings-tabs a[href$="tab=identity"]');
  await until(() => js(() => document.querySelector('.asset-settings-body [role="status"]')?.innerText.includes('sedang ditinjau')), 'real identity review flag');

  const securityReply = reads['/uc/approve/security/setting'];
  reads['/uc/approve/security/setting'] = { code: 5030 };
  await viewport(320, true);
  await call('Page.navigate', { url: `${origin}/pro/en/account?tab=security` });
  await until(() => js(() => document.querySelector('.asset-settings-body [role="alert"]')?.innerText.includes('could not be loaded')), 'failed security read is not unconfigured');
  assert.equal((await style('.asset-sidebar', 'display'))[0], 'none');
  assert(await noOverflow());
  reads['/uc/approve/security/setting'] = securityReply;
  await click('Retry', '.asset-settings-body');
  await until(() => js(() => document.querySelectorAll('.asset-settings-status[data-configured="true"]').length === 2), 'security retry restores values');
  assert.equal(await js(() => document.querySelector('.asset-settings-tabs [aria-current="page"]').innerText), 'Security');
  await js(() => { document.documentElement.dataset.theme = 'light'; });
  await screenshot('mobile-settings-security');
  await press('.asset-heading a[aria-label="Back to Dashboard"]');
  await until(() => js(() => location.pathname === '/pro/en/dashboard' && document.querySelector('main h1')?.textContent === 'Dashboard'), 'mobile settings back to dashboard');

  await viewport(1440, false);
  await call('Page.navigate', { url: `${origin}/pro/id/referral` });
  await until(() => js(() => document.querySelector('main input[readonly]')?.value === 'INVITE-FIXTURE'), 'real referral code in the new UI');
  assert.equal(await js(() => document.querySelector('.asset-sidebar [aria-current="page"]').pathname), '/pro/id/referral');
  assert.equal((await style('main .asset-panel', 'borderRadius'))[0], '16px');
  await js(() => { Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: async text => { window.fixtureReferralCopy = text; } } }); });
  await click('Salin kode', 'main');
  assert.equal(await js(() => window.fixtureReferralCopy), 'INVITE-FIXTURE');
  await screenshot('referral');
  await viewport(320, true);
  await call('Page.navigate', { url: `${origin}/pro/en/referral` });
  await until(() => js(() => document.documentElement.lang === 'en' && document.querySelector('main input[readonly]')?.value === 'INVITE-FIXTURE'), 'English mobile referral');
  assert(await noOverflow());
  await screenshot('mobile-referral');

  await viewport(1440, false);
  await call('Page.navigate', { url: `${origin}/pro/id/trade/futures` });
  await until(() => js(() => !!document.querySelector('.fa-position-tools')), 'position before session change');
  await press(shareButton);
  await open(shareSheet);
  await js(() => { localStorage.removeItem('muani.session'); window.dispatchEvent(new Event('muani-session')); });
  await until(() => js(() => !document.querySelector('.fa-dialog[data-sheet="share"]') && !document.querySelector('.fa-position-tools')), 'private snapshot cleared on logout');
  assert.equal(writes.length, 7);
  await checkDelayedEntry();
  assert.deepEqual(errors, []);
  console.log('Wallet, delayed MARKET Long/Short, account pages, funding history and transfer regressions passed. All writes intercepted.');
  }

  async function checkDelayedEntry() {
  // ACK only. Neither a filled position nor confirmed price exists until the wallet read changes.
  delayedEntry = true;
  pooled = true;
  for (const [direction, side] of [['BUY', 'Long'], ['SELL', 'Short']]) {
    delayedOrder = undefined; postAckWalletReads = 0; settled = false;
    Object.assign(pooledWallets[0], { usdtBuyPosition: 0, usdtFrozenBuyPosition: 0, usdtBuyPrice: 0, usdtBuyPrincipalAmount: 0,
      usdtSellPosition: 0, usdtFrozenSellPosition: 0, usdtSellPrice: 0, usdtSellPrincipalAmount: 0 });
    await call('Page.navigate', { url: `${origin}/pro/id/trade/futures?fixture=${side}` });
    await until(() => js(() => !!document.querySelector('.order-preview-submissions') && document.querySelector('.order-preview-form > .order-preview-available')?.innerText.includes('17.23 USDT') && document.querySelector('.fa-empty')?.innerText.includes('Tidak ada posisi terbuka')), `flat pooled ${side}`);
    const timeOrigin = await js(() => performance.timeOrigin);
    const before = writes.length;
    await click('Pasar', '.order-preview-tabs');
    await field('.order-preview-number[data-kind="amount"] input', '0.00004');
    await click(`Buka ${side.toLowerCase()}`);
    await open(confirmation);
    await click('Konfirmasi', confirmation);
    await until(() => writes.length === before + 1, `intercepted MARKET ${side}`);
    assert.deepEqual(writes.at(-1), ['/swap/order/open', { contractCoinId: String(coin.id), direction, type: 'MARKET_PRICE', volume: '4', entrustPrice: '0', leverage: '20' }]);
    await until(() => postAckWalletReads > 0 && js(() => document.querySelector('.fa-tabs [role="tab"]:nth-child(2)')?.innerText.includes('(1)') && document.querySelector('.fa-empty')?.innerText.includes('Tidak ada posisi terbuka')), 'pending order and one empty wallet read after ACK');
    assert.equal(await js(() => document.querySelector('.fa-position-card') === null), true);
    const prefix = direction === 'BUY' ? 'Buy' : 'Sell';
    Object.assign(pooledWallets[0], { [`usdt${prefix}Position`]: 4, [`usdt${prefix}Price`]: 58123.45, [`usdt${prefix}PrincipalAmount`]: 0.12 });
    settled = true;
    const fillAt = Date.now();
    await until(async () => {
      if (Date.now() - fillAt > 4_000) throw new Error(`Slow ${side} position refresh`);
      return js(`() => document.querySelector('.fa-position-card[data-side="${side}"]')?.textContent.includes('58,123.45') && document.querySelector('.fa-tabs [role="tab"]:nth-child(2)')?.innerText.includes('(0)')`);
    }, `${side} confirmed position and cleared order without reload`);
    assert.equal(await js(() => performance.timeOrigin), timeOrigin);
    assert.equal(writes.length, before + 1);
  }
  }
} finally {
  ws?.close();
  if (chrome.pid && chrome.exitCode === null) {
    const closed = new Promise(resolve => chrome.once('close', resolve));
    chrome.kill();
    await Promise.race([closed, wait(2000)]);
  }
  await rm(profile, { recursive: true, force: true, maxRetries: 4, retryDelay: 150 }).catch(() => {});
}
