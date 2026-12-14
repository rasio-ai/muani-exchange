// Run: npm test
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { runInNewContext } = require('node:vm');
const ts = require('typescript');
const compile = file => ts.transpileModule(readFileSync(file, 'utf8'), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
}).outputText;

async function check() {
  let feed, mountEffect, signal, cycle = -1, releasePoll;
  const timers = new Map();
  const calls = [], sockets = [];
  const location = { protocol: 'http:', host: 'localhost:3000', pathname: '/pro/id/account' };
  class WebSocket {
    static OPEN = 1;
    readyState = WebSocket.OPEN;
    sent = [];
    constructor(url) { this.url = url; sockets.push(this); }
    send(frame) { this.sent.push(frame); }
    close() { this.readyState = 3; this.onclose?.(); }
    emit(frame) { this.onmessage({ data: frame }); }
  }
  const quote = { symbol: 'BTC/USDT', close: '64000', chg: 0.02, high: 65000, low: 63000, volume: 1, turnover: 64000 };
  let id = 0;
  const exports = {}, ws = {}, futures = {};
  runInNewContext(compile(`${__dirname}/futures.ts`), { exports: futures });
  const clock = {
    setTimeout(callback, delay) { timers.set(++id, { callback, delay }); return id; },
    clearTimeout(timer) { timers.delete(timer); },
  };
  runInNewContext(compile(`${__dirname}/./public-market-ws.ts`), {
    exports: ws, window: { location }, WebSocket, ...clock,
    setInterval: clock.setTimeout, clearInterval: clock.clearTimeout,
  });
  runInNewContext(compile(`${__dirname}/market-feed.ts`), {
    exports, AbortController, URLSearchParams, window: { location }, ...clock,
    require: name => name === './public-market-ws' ? ws : name === './futures' ? futures : ({
      useState(initial) { feed = initial; return [feed, (update) => { feed = update(feed); }]; },
      useEffect(effect) { mountEffect = effect; },
      useRef(current) { return { current }; },
      useCallback(callback) { return callback; },
    }),
    async fetch(path, options) {
      calls.push(path);
      assert.equal(options.credentials, 'omit');
      assert.equal(options.redirect, 'error');
      assert.equal(options.method ?? 'GET', 'GET');
      signal = options.signal;
      if (cycle === -1 || cycle === 3) throw new TypeError('backend unreachable');
      if (cycle === 1 && path === '/market/symbol') return { ok: false, json: async () => [] };
      if (cycle === 4 && path === '/market/symbol') return { ok: true, json: async () => { throw new SyntaxError('not JSON'); } };
      if (cycle === 5 && path === '/market/symbol-thumb') return new Promise(resolve => { releasePoll = resolve; });
      const payload = {
        '/market/symbol': cycle === 2 ? [] : [
          { symbol: 'ETH/USDT', sort: 1 }, { symbol: 'btc/usdt', sort: 2 },
          { symbol: 'BTC/USDT', sort: 3 }, { symbol: '../USDT' }, { symbol: 'ß/USDT' },
          { symbol: 'X/USDT\n' }, null, { symbol: 123 },
        ],
        '/swap/symbol': cycle === 1 ? [{ symbol: '../USDT' }, null] : cycle === 2
          ? [{ symbol: 'ADA/USDT', baseCoinScale: -1 }] : cycle === 4 ? []
          : [{ symbol: 'SOL/USDT', sort: 1, leverage: '5,10', baseCoinScale: 2 }, { symbol: 'BTC/USDT', sort: 2, baseCoinScale: 0 }],
        '/market/symbol-thumb': cycle ? [{ ...quote, close: 0 }] : [{ ...quote, trend: [63000, '64000'] }],
        '/swap/symbol-thumb': [{ ...quote, close: [64000, 64100, 63900][cycle], markTime: 1700000000000, markPrice: cycle ? -1 : '63990.10' }],
        '/market/ctc-usdt': cycle ? { code: 500 } : { code: 0, data: { buy: '16000', sell: 15800 } },
      };
      return { ok: true, json: async () => payload[path] };
    },
  });

  const indicative = exports.readIndicativeSpot([
    { ...quote, source: 'HTX', close: 64500, chg: -0.02, turnover: 70000, exchangeable: false },
    { ...quote, symbol: 'BAD/USDT', source: 'other', exchangeable: true },
  ]);
  const local = { 'BTC/USDT': quote, 'ETH/USDT': { ...quote, close: 2000, low: 0, turnover: 0 } };
  const [bitcoin, ether, missing] = exports.spotDisplayPairs(['BTC/USDT', 'ETH/USDT', 'MISSING/USDT'], local, indicative, 16000);
  assert.equal(indicative['BAD/USDT'], undefined);
  assert.equal(bitcoin.indicative, true);
  assert.equal(bitcoin.price, '1.032.000.000');
  assert.equal(bitcoin.change, '-2,00%');
  assert.equal(bitcoin.volume, '1.120.000.000');
  assert.equal(local['BTC/USDT'].close, quote.close);
  assert.equal(ether.price, '32.000.000');
  assert.equal(ether.change, '—');
  assert.equal(missing.price, '—');
  assert.equal(exports.formatSpotIdr(64000, null), '—');

  const initial = exports.useMarketFeed(true);
  assert.equal(initial.spotCatalogStatus, 'loading');
  assert.equal(initial.futuresCatalogStatus, 'loading');
  const cleanup = mountEffect();
  const initialPoll = initial.retryMarkets();
  assert.equal(initial.retryMarkets(), initialPoll);
  await initialPoll;
  assert.equal(feed.spotCatalogStatus, 'unavailable');
  assert.equal(feed.futuresCatalogStatus, 'unavailable');
  assert.equal(feed.spotSymbols.length, 0);
  assert.equal(feed.futuresSymbols.length, 0);
  assert.deepEqual(calls, [
    '/market/symbol-thumb',
    '/swap/symbol-thumb',
    '/market/ctc-usdt',
    '/market/symbol',
    '/swap/symbol',
  ]);
  cycle++;
  const retry = initial.retryMarkets();
  assert.equal(calls.length, 10);
  assert.deepEqual(Array.from(timers.values(), timer => timer.delay), [8000]);
  assert.equal(initial.retryMarkets(), retry);
  await retry;
  assert.equal(feed.spotCatalogStatus, 'ready');
  assert.equal(feed.futuresCatalogStatus, 'ready');
  const { spot, spotSymbols, futuresSymbols, leverage } = feed;
  assert.deepEqual(Array.from(spotSymbols), ['ETH/USDT', 'BTC/USDT']);
  assert.deepEqual(Array.from(futuresSymbols), ['SOL/USDT', 'BTC/USDT']);
  assert.equal(feed.leverage['SOL/USDT'], 10);
  const scales = feed.futuresPriceScales;
  assert.deepEqual({ ...scales }, { 'SOL/USDT': 2, 'BTC/USDT': 0 });
  assert.deepEqual(Array.from(spot['BTC/USDT'].trend), [63000, 64000]);
  assert.equal(spot['BTC/USDT'].chg, 0.02);
  assert.equal(feed.futures['BTC/USDT'].markTime, 1700000000000);
  assert.equal(feed.futures['BTC/USDT'].markPrice, 63990.10);
  assert.equal(feed.fx, 16000);
  assert.equal(feed.spotValuation.quotes['BTC/USDT'].close, 64000);
  assert.equal(feed.spotValuation.fx, 16000);
  async function pollAgain() {
    const [[timer, { callback, delay }]] = timers;
    assert.equal(delay, 10000);
    timers.delete(timer);
    cycle++;
    await callback();
  }
  await pollAgain();
  assert.equal(feed.spotCatalogStatus, 'unavailable');
  assert.equal(feed.futuresCatalogStatus, 'unavailable');
  assert.equal(feed.spot, spot);
  assert.equal(feed.spotSymbols, spotSymbols);
  assert.equal(feed.futuresSymbols, futuresSymbols);
  assert.equal(feed.leverage, leverage);
  assert.equal(feed.futuresPriceScales, scales);
  assert.equal(feed.fx, 16000);
  assert.equal(feed.spotValuation.quotes['BTC/USDT'], undefined);
  assert.equal(feed.spotValuation.fx, null);
  assert.equal(feed.futures['BTC/USDT'].close, 64100);
  assert.equal(feed.futures['BTC/USDT'].markPrice, undefined);
  await pollAgain();
  assert.equal(feed.spotCatalogStatus, 'ready');
  assert.equal(feed.futuresCatalogStatus, 'ready');
  assert.deepEqual(Array.from(feed.spotSymbols), []);
  assert.deepEqual(Array.from(feed.futuresSymbols), ['ADA/USDT']);
  assert.deepEqual({ ...feed.futuresPriceScales }, {});
  assert.equal(feed.spot, spot);
  assert.equal(feed.futures['BTC/USDT'].close, 63900);
  const lastGood = feed;
  await pollAgain();
  assert.equal(feed.spotCatalogStatus, 'unavailable');
  assert.equal(feed.futuresCatalogStatus, 'unavailable');
  assert.equal(feed.spotSymbols, lastGood.spotSymbols);
  assert.equal(feed.futuresSymbols, lastGood.futuresSymbols);
  assert.equal(feed.spot, lastGood.spot);
  assert.equal(feed.futures, lastGood.futures);
  await pollAgain();
  assert.equal(feed.spotCatalogStatus, 'unavailable');
  assert.equal(feed.futuresCatalogStatus, 'ready');
  assert.equal(feed.futuresSymbols.length, 0);
  const same = exports.readQuoteSnapshot([quote], spot);
  assert.equal(same['BTC/USDT'].markPrice, undefined);
  const beforeUnmount = feed;
  const inFlight = initial.retryMarkets();
  cleanup();
  assert.equal(signal.aborted, true);
  const callsAfterUnmount = calls.length;
  await inFlight;
  await initial.retryMarkets();
  assert.equal(feed, beforeUnmount);
  assert.equal(calls.length, callsAfterUnmount);
  assert.equal(timers.size, 0);
  assert.equal(sockets.length, 0); // Account prices stay on REST.

  location.pathname = '/pro/en/trade/BTC_IDR';
  cycle = 5;
  const live = exports.useMarketFeed();
  const stop = mountEffect();
  const [market, swap] = sockets;
  assert.equal(market.url, 'ws://localhost:3000/market/market-ws/websocket');
  assert.equal(swap.url, 'ws://localhost:3000/swap/swap-ws/websocket');
  market.onopen();
  assert.match(market.sent[0], /^CONNECT\naccept-version:1\.2,1\.1\n/);
  market.emit('\nCONNECTED\nversion:1.2\nheart-beat:0,0\n\n\0');
  const [, sub] = market.sent;
  assert.match(sub, /destination:\/topic\/market\/thumb\n/);
  const subId = sub.match(/^id:(.+)$/m)[1];
  const emit = (row, dest = '/topic/market/thumb') => market.emit(
    `MESSAGE\nsubscription:${subId}\ndestination:${dest}\n\n${JSON.stringify(row)}\0`);
  emit({ ...quote, close: '64200' }); // Live while catalog + older REST snapshot are in flight.
  emit({ ...quote, symbol: 'GHOST/USDT' });
  await new Promise(setImmediate);
  assert.equal(feed.spotCatalogStatus, 'ready');
  assert.equal(feed.futuresCatalogStatus, 'ready');
  assert.equal(feed.spot['BTC/USDT'].close, 64200, 'live prices must paint before the slow REST response');
  releasePoll({ ok: true, json: async () => [{ ...quote, trend: [63800, 64000] }] });
  await live.retryMarkets();
  assert.equal(feed.spot['BTC/USDT'].close, 64200);
  assert.deepEqual(Array.from(feed.spot['BTC/USDT'].trend), [63800, 64000]);
  assert.equal(feed.spot['GHOST/USDT'], undefined);
  emit({ ...quote, close: 0 });
  emit(quote, '/topic/swap/thumb');
  assert.equal(feed.spot['BTC/USDT'].close, 64200);
  market.close();
  const retrySocket = [...timers].at(-1);
  assert.equal(retrySocket[1].delay, 10_000);
  timers.delete(retrySocket[0]);
  retrySocket[1].callback();
  const reopened = sockets.at(-1);
  assert.equal(reopened.url, market.url);
  reopened.emit('CONNECTED\nversion:1.2\n\n\0');
  assert.equal(reopened.sent[0], sub);
  const lastLive = feed;
  stop();
  assert.ok(reopened.sent.includes(`UNSUBSCRIBE\nid:${subId}\n\n\0`));
  assert.equal(reopened.readyState, 3);
  assert.equal(swap.readyState, 3);
  emit(quote);
  assert.equal(feed, lastLive);
  assert.equal(timers.size, 0);
}

void check().catch((error) => { console.error(error); process.exitCode = 1; });
