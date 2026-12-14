// Run: npm test
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { runInNewContext } = require('node:vm');
const ts = require('typescript');

let now = 1_760_000_000_000;
const Date = { now: () => now };
const document = { visibilityState: 'visible' };
const flush = () => new Promise(setImmediate);
const json = value => JSON.parse(JSON.stringify(value));

async function checkFeed() {
  const code = ts.transpileModule(readFileSync(`${__dirname}/spot-feed.ts`, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
  }).outputText;
  const exports = {};
  const states = [], effects = [], pending = [], calls = [];
  const timers = new Map();
  const listeners = new Map(), ws = {};
  runInNewContext(ts.transpileModule(readFileSync(`${__dirname}/public-market-ws.ts`, 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 },
  }).outputText, { exports: ws });
  let stateIndex, effectIndex, rendering, rerender, failed = false, id = 0, lateHistory, invalidSwapTrades = false, emptySwapTrades = false, staleReference = false, lateLocalBook, emptyHistory = false;
  const lateMarket = [];
  const bar = [now, '65000', 66000, 64000, 65500, '3.2'];
  const level = { price: '65001', amount: '0.2' };
  let pendingQuote, deferredUpdates;
  const quote = symbol => ({ source: 'htx-perpetual', symbol, book: { time: now, bid: '1.0784', ask: 1.0792 },
    mark: { time: now - 60_000, price: '1.0789' }, stats: { time: now, last: 1.08, turnover24h: 0 },
    window24h: { time: now, low: 1.06, high: 1.09, change: 0.02 } });
  runInNewContext(code, {
    exports, AbortController, DOMException, Date, URLSearchParams, document,
    require: name => name === './market-search' ? require('./market-search.ts') : name === './public-market-ws' ? {
      readPair: ws.readPair,
      subscribePublic(market, topic, listener, pair) {
        const key = `${market}/${topic}/${pair}`;
        assert.ok(!listeners.has(key));
        listeners.set(key, listener);
        return () => listeners.delete(key);
      },
    } : ({
      useState(initial) {
        const index = stateIndex++;
        if (!(index in states)) states[index] = initial;
        return [states[index], update => {
          const apply = () => {
            const next = typeof update === 'function' ? update(states[index]) : update;
            if (rendering && !Object.is(next, states[index])) rerender = true;
            states[index] = next;
          };
          if (!rendering && deferredUpdates) deferredUpdates.push(apply);
          else apply();
        }];
      },
      useEffect(effect, deps) {
        const index = effectIndex++;
        if (!effects[index] || deps.some((dep, i) => effects[index].deps[i] !== dep)) {
          pending.push(() => {
            effects[index]?.cleanup?.();
            effects[index] = { deps, cleanup: effect() };
          });
        }
      },
    }),
    setTimeout(callback, delay) { timers.set(++id, { callback, delay }); return id; },
    clearTimeout(timer) { timers.delete(timer); },
    async fetch(path, options) {
      const { pathname, searchParams } = new URL(path, 'http://localhost');
      const [, market, ...route] = pathname.split('/');
      const endpoint = route.join('/');
      const resolution = searchParams.get('resolution');
      const symbol = searchParams.get('symbol');
      calls.push({ market, endpoint, resolution, symbol, signal: options.signal });
      assert.ok(symbol === 'BTC/USDT' || symbol === 'ETH/USDT' ||
        (market === 'swap' && ((endpoint === 'reference/history' && symbol === 'EUR/USDT') ||
          (endpoint === 'reference/quote' && ['EUR/USDT', 'XAU/USDT'].includes(symbol)))));
      if (symbol === 'ETH/USDT' && endpoint !== 'history') return new Promise(resolve => { lateMarket.push(resolve); });
      assert.equal(options.credentials, 'omit');
      assert.equal(options.redirect, 'error');
      if (endpoint === 'reference/quote') {
        if (symbol === 'EUR/USDT') return new Promise(resolve => { pendingQuote = resolve; });
        return { ok: !failed, json: async () => quote(symbol) };
      }
      if (endpoint === 'reference/history') {
        return { ok: true, json: async () => ({ source: failed ? 'htx-spot' : 'htx-perpetual', bars: [[now - 900_000, 1.07, 1.09, 1.06, 1.08, 3]] }) };
      }
      if (endpoint === 'history') {
        if (failed) return { ok: true, json: async () => [bar, ['bad']] };
        if (emptyHistory) return { ok: true, json: async () => [] };
        if (market === 'market' && resolution === '5') return new Promise(resolve => { lateHistory = resolve; });
        const end = Number(searchParams.get('to'));
        if (market === 'swap' && resolution === '60' && end < now) {
          return { ok: true, json: async () => [end + 1 - 7_200_000, end + 1 - 3_600_000].map(time => [time, ...bar.slice(1)]) };
        }
        if (resolution === '1' && end < now) return { ok: true, json: async () => Array.from({ length: 3 }, (_, i) => [end + 1 - (5 - i) * 60_000, ...bar.slice(1)]) };
        const bars = resolution === '15' ? [[now - 60_000, ...bar.slice(1)]] : [bar, [now - 60_000, ...bar.slice(1)]];
        return { ok: true, json: async () => searchParams.get('source') === 'htx-spot' ? { source: 'htx-spot', bars } : bars };
      }
      if (endpoint === 'exchange-plate-mini') {
        if (lateLocalBook === true) return new Promise(resolve => { lateLocalBook = resolve; });
        return { ok: true, json: async () => ({ bid: { items: [level] }, ask: { items: failed ? [null] : [] } }) };
      }
      if (endpoint === 'htx-spot') return { ok: true, json: async () => ({
        source: 'htx-spot', bookTime: now - (staleReference ? 16_000 : 1),
        book: { bid: { items: [{ price: '65000', amount: '1.2' }] }, ask: { items: [level] } },
        trades: [{ price: '65000', amount: '0.2', direction: 'BUY', time: now }],
      }) };
      assert.equal(endpoint, 'latest-trade');
      assert.equal(searchParams.get('size'), market === 'market' ? '20' : '50');
      if (market === 'swap') return { ok: true, json: async () => emptySwapTrades ? [] : Array.from({ length: 51 }, (_, i) =>
        ({ ...level, direction: invalidSwapTrades && i === 0 ? 'bad' : 'BUY', time: now - 50 + i })) };
      return { ok: !failed, json: async () => [{ ...level, direction: 'SELL', time: now - 1 }, { ...level, direction: 'BUY', time: now }] };
    },
  });

  for (const [prices, direction] of [[[101, 101, 100], 1], [[99, 99, 100], -1], [[100, 100], 0], [[], 0]]) {
    assert.equal(exports.lastTradeMove(prices.map(price => ({ price }))), direction);
  }

  function renderHook(hook) {
    let value;
    for (let attempt = 0; attempt < 2; attempt++) {
      stateIndex = effectIndex = 0;
      pending.length = 0;
      rendering = true;
      rerender = false;
      value = hook();
      rendering = false;
      if (!rerender) {
        pending.splice(0).forEach(effect => effect());
        return value;
      }
    }
    assert.fail('Render did not settle');
  }
  const render = (resolution, symbol = 'BTC/USDT', market, reference, view) => renderHook(() => market
    ? exports.useTradeFeed(symbol, resolution, market, reference, view) : exports.useSpotFeed(symbol, resolution, reference));
  async function advance(delay) {
    const [timer, { callback }] = [...timers].find(([, entry]) => entry.delay === delay);
    timers.delete(timer);
    await callback();
  }
  const empty = { bars: [], historyStatus: 'loading', book: null, trades: [] };
  assert.deepEqual(json(render('1')), empty);
  await flush();
  const snapshot = render('1');
  assert.equal(snapshot.bars.length, 2);
  assert.equal(snapshot.historyStatus, 'ready');
  assert.deepEqual(json(snapshot.bars[0]), [now - 60_000, 65000, 66000, 64000, 65500, 3.2]);
  assert.deepEqual(json(snapshot.book), { bid: [{ price: 65001, amount: 0.2 }], ask: [] });
  assert.deepEqual(json(snapshot.trades.map(({ direction }) => direction)), ['BUY', 'SELL']);
  failed = true;
  await advance(5_000);
  await advance(15_000);
  const previous = render('1');
  for (const key of ['bars', 'book', 'trades']) assert.equal(previous[key], snapshot[key]);
  failed = false;
  assert.equal(render('5').bars.length, 0);
  const stale = calls.at(-1);
  assert.equal(stale.resolution, '5');
  assert.equal(render('15').book, previous.book);
  assert.equal(stale.signal.aborted, true);
  lateHistory({ ok: true, json: async () => [bar] });
  await flush();
  assert.equal(render('15').bars[0][0], now - 60_000);
  assert.equal(calls.filter(call => call.endpoint === 'latest-trade').length, 2);
  render('120');
  await flush();
  assert.equal(calls.at(-1).resolution, '60');
  const minute = 60_000;
  const candle = (time, open, high, low, close, volume) => [time, open, high, low, close, volume];
  const boundary = Math.floor(now / (3 * minute)) * 3 * minute;
  const older = await exports.loadSpotHistory('ETH/USDT', '3', new AbortController().signal, boundary);
  assert.equal(calls.at(-1).symbol, 'ETH/USDT');
  assert.deepEqual(json(older), [[boundary - 3 * minute, 65000, 66000, 64000, 65500, 9.600000000000001]]);
  assert.equal(previous.historyStatus, 'error', 'retained candles have an explicit refresh error');
  const source = [candle(0, 10, 12, 9, 11, 1), candle(minute, 11, 14, 10, 13, 2),
    candle(2 * minute, 13, 15, 8, 12, 3), candle(3 * minute, 12, 13, 11, 12, 4)];
  assert.deepEqual(json(exports.aggregateBars(source, minute, 3, 3 * minute)),
    [candle(0, 10, 15, 8, 12, 6), source[3]]);
  assert.deepEqual(json(exports.aggregateBars(source.slice(1, 3), minute, 3, 3 * minute)), []);
  const day = 86_400_000;
  const weeks = [candle(4 * day, 10, 12, 9, 11, 1), candle(11 * day, 11, 14, 10, 13, 2)];
  assert.deepEqual(json(exports.aggregateBars(weeks, 7 * day, 2, 12 * day, 4 * day)),
    [candle(4 * day, 10, 14, 9, 13, 3)]);
  const btc = calls.filter(call => call.symbol === 'BTC/USDT').slice(-3);
  assert.deepEqual(json(render('5', 'ETH/USDT')), empty);
  assert.ok(btc.every(call => call.signal.aborted));
  const eth = calls.slice(-3);
  assert.deepEqual(eth.map(call => [call.symbol, call.endpoint]), [
    ['ETH/USDT', 'history'], ['ETH/USDT', 'exchange-plate-mini'], ['ETH/USDT', 'latest-trade'],
  ]);
  assert.deepEqual(json(render('5', null)), empty);
  assert.ok(eth.every(call => call.signal.aborted));
  assert.equal(timers.size, 0);
  const count = calls.length;
  assert.deepEqual(json(render('1', null)), empty);
  await flush();
  assert.equal(calls.length, count);
  assert.deepEqual(json(render('15')), empty);
  lateHistory({ ok: true, json: async () => [bar] });
  lateMarket[0]({ ok: true, json: async () => ({ bid: { items: [{ ...level, price: '2000' }] }, ask: { items: [] } }) });
  lateMarket[1]({ ok: true, json: async () => [{ ...level, price: '2000', direction: 'BUY', time: now }] });
  await flush();
  const current = render('15');
  assert.equal(current.bars[0][0], now - 60_000);
  assert.equal(current.book.bid[0].price, 65001);
  assert.equal(current.trades[0].price, 65001);
  assert.deepEqual(json(render('15', 'BTC/USDT', 'swap')), empty);
  const swap = calls.slice(-3);
  assert.deepEqual(swap.map(({ market, endpoint }) => [market, endpoint]), [
    ['swap', 'history'], ['swap', 'exchange-plate-mini'], ['swap', 'latest-trade'],
  ]);
  await flush();
  const futures = render('15', 'BTC/USDT', 'swap');
  assert.equal(futures.trades.length, 20);
  assert.equal(futures.trades[19].time, now - 19);
  invalidSwapTrades = true;
  await advance(5_000);
  assert.equal(render('15', 'BTC/USDT', 'swap').trades, futures.trades);
  emptySwapTrades = true;
  await advance(5_000);
  const latestSwapPoll = calls.slice(-2);
  assert.deepEqual(json(render('15', 'BTC/USDT', 'swap').trades), []);
  const twoHours = 7_200_000;
  const swapBoundary = Math.floor(now / twoHours) * twoHours;
  const olderSwap = await exports.loadSpotHistory('ETH/USDT', '120', new AbortController().signal, swapBoundary, 'swap');
  assert.equal(calls.at(-1).resolution, '60');
  assert.equal(calls.at(-1).market, 'swap');
  assert.deepEqual(json(olderSwap), [[swapBoundary - twoHours, 65000, 66000, 64000, 65500, 6.4]]);
  assert.deepEqual(json(render('15')), empty);
  assert.ok([swap[0], ...latestSwapPoll].every(call => call.signal.aborted));
  assert.equal(render('15', 'BTC/USDT', undefined, true).book, null);
  await flush();
  const reference = render('15', 'BTC/USDT', undefined, true);
  assert.equal(reference.book.bid[0].price, 65000);
  assert.equal(reference.trades[0].price, 65000);
  assert.equal(calls.at(-1).endpoint, 'htx-spot');
  assert.equal(reference.bars.length, 1);
  staleReference = true;
  await advance(1_000);
  await advance(14_999);
  assert.equal(render('15', 'BTC/USDT', undefined, true).book, null);
  assert.equal(render('15', 'BTC/USDT', undefined, true).trades.length, 0);
  assert.equal(render('15').book, null);
  await flush();
  assert.equal(render('15').book.bid[0].price, 65001);
  render('1', null);
  assert.equal(listeners.size, 0);
  lateLocalBook = true;
  render('1');
  assert.equal(listeners.has('market/trade-plate/BTC/USDT'), false, 'Spot never uses display-only WebSocket plates');
  const realBids = Array.from({ length: 11 }, (_, i) => ({ price: 65001 - i, amount: 0.2 }));
  lateLocalBook({ ok: true, json: async () => ({ bid: { items: realBids }, ask: { items: [{ ...level, price: 65011 }] } }) });
  const trade = { symbol: 'BTC/USDT', price: '65010', amount: '0.1', time: now, direction: 'BUY', tradeId: null, buyOrderId: 'b', sellOrderId: 's' };
  const pushTrades = listeners.get('market/trade/BTC/USDT');
  pushTrades([trade, trade]);
  const kline = listeners.get('market/kline/BTC/USDT');
  const barTick = { period: '1min', time: now, openPrice: 65000, highestPrice: 66000, lowestPrice: 64000, closePrice: 65600, volume: 5 };
  kline(barTick);
  kline({ ...barTick, closePrice: 65500, volume: 4 });
  await flush();
  const local = render('1');
  assert.deepEqual(json(local.book), { bid: realBids, ask: [{ price: 65011, amount: 0.2 }] });
  lateLocalBook = true;
  const nextBookPoll = advance(5_000);
  lateLocalBook({ ok: true, json: async () => ({ bid: { items: realBids.slice(0, 2) }, ask: { items: [] } }) });
  await nextBookPoll;
  assert.deepEqual(json(render('1').book), { bid: realBids.slice(0, 2), ask: [] }, 'genuine removal from the matcher is displayed');
  assert.equal(local.trades.filter(row => row.price === 65010).length, 1);
  assert.equal(local.trades[0].price, 65010);
  assert.equal(local.bars.at(-1)[4], 65600);
  assert.equal(local.bars.length, 2);
  render('1', 'BTC/USDT', undefined, true);
  assert.equal(listeners.size, 0);
  render('bad', 'BTC/USDT\n');
  assert.equal(listeners.size, 0);
  lateLocalBook = true;
  render('1', 'BTC/USDT', 'swap');
  const plate = listeners.get('swap/trade-plate/BTC/USDT');
  plate({ symbol: 'ETH/USDT', direction: 'BUY', items: [level] });
  assert.equal(render('1', 'BTC/USDT', 'swap').book, null);
  plate({ symbol: 'BTC/USDT', direction: 'BUY', items: [{ price: '65010', amount: '0.5' }, { ...level, amount: 0 }] });
  lateLocalBook({ ok: true, json: async () => ({ bid: { items: [level] }, ask: { items: [{ ...level, price: 65011 }] } }) });
  const swapKline = listeners.get('swap/kline/BTC/USDT');
  swapKline({ ...barTick, time: now / 1000, period: '5min' });
  assert.equal(render('1', 'BTC/USDT', 'swap').bars.length, 0);
  swapKline({ ...barTick, time: now / 1000 });
  assert.equal(render('1', 'BTC/USDT', 'swap').bars[0][0], now);
  await flush();
  assert.deepEqual(json(render('1', 'BTC/USDT', 'swap').book), { bid: [{ price: 65010, amount: 0.5 }], ask: [{ price: 65011, amount: 0.2 }] });
  emptyHistory = true;
  assert.equal(render('60').historyStatus, 'loading');
  await flush();
  assert.equal(render('60').historyStatus, 'empty');
  failed = true;
  await advance(15_000);
  assert.equal(render('60').historyStatus, 'error');
  failed = emptyHistory = false;
  await advance(15_000);
  assert.equal(render('60').historyStatus, 'ready');
  assert.equal(render('60').bars.length, 2);
  render('5');
  const [deadline, { callback: timeOut }] = [...timers].find(([, entry]) => entry.delay === 8_000);
  timers.delete(deadline);
  timeOut();
  lateHistory({ ok: true, json: async () => [bar] });
  await flush();
  assert.equal(render('5').historyStatus, 'error');
  assert.equal(render('5').bars.length, 0);
  const requestCount = calls.length;
  render('1', 'BTC/USDT', 'swap', false, 'candles');
  await flush();
  assert.deepEqual(calls.slice(requestCount).map(row => row.endpoint), ['history']);
  assert.equal(render('1', 'BTC/USDT', 'swap', false, 'candles').book, null);
  assert.deepEqual([...listeners.keys()], ['swap/kline/BTC/USDT']);
  const depthRead = calls.length;
  assert.equal(render('1', 'BTC/USDT', 'swap', false, 'depth').book, null);
  await flush();
  assert.deepEqual(calls.slice(depthRead).map(row => row.endpoint), ['exchange-plate-mini']);
  assert.deepEqual([...listeners.keys()], ['swap/trade-plate/BTC/USDT']);
  assert.equal(render('1', 'BTC/USDT', 'swap', false, 'candles').book, null, 'leaving depth drops snapshot');
  const tradFi = calls.length;
  render('1', 'EUR/USDT', 'swap', false, 'candles');
  await flush();
  assert.deepEqual(calls.slice(tradFi).map(row => row.endpoint), ['reference/history']);
  assert.equal(listeners.size, 0, 'TradFi must not mix matcher WebSocket candles into the HTX reference');
  assert.equal(render('1', 'EUR/USDT', 'swap', false, 'candles').bars[0][4], 1.08);
  failed = true;
  await assert.rejects(exports.loadSpotHistory('EUR/USDT', '1', new AbortController().signal, undefined, 'swap'));
  effects.forEach(({ cleanup }) => cleanup?.());
  assert.equal(listeners.size, 0);
  assert.equal(timers.size, 0);
  states.length = effects.length = 0;
  failed = false;
  assert.deepEqual(json(exports.readTradFiQuote(quote('EUR/USDT'), 'XAU/USDT', now)), {});
  assert.deepEqual(json(exports.readTradFiQuote({ ...quote('EUR/USDT'), source: 'htx-spot' }, 'EUR/USDT', now)), {});
  const corrupt = quote('EUR/USDT');
  corrupt.book.bid = 1.081;
  corrupt.mark.time = now - 180_000;
  assert.deepEqual(json(exports.readTradFiQuote(corrupt, 'EUR/USDT', now)), { stats: corrupt.stats, window24h: corrupt.window24h });
  const renderQuote = symbol => renderHook(() => exports.useTradFiQuote(symbol));
  assert.deepEqual(json(renderQuote('EUR/USDT')), {});
  const eur = calls.at(-1);
  assert.deepEqual(json(renderQuote('XAU/USDT')), {});
  assert.ok(eur.signal.aborted);
  pendingQuote({ ok: true, json: async () => ({ ...quote('EUR/USDT'), mark: { time: now, price: 9 } }) });
  await flush();
  const xau = json(renderQuote('XAU/USDT'));
  assert.equal(xau.mark.price, 1.0789);
  assert.equal(xau.book.ask, 1.0792);
  assert.equal(xau.stats.turnover24h, 0);
  assert.equal(calls.at(-1).endpoint, 'reference/quote');
  assert.equal(listeners.size, 0);
  failed = true;
  now += 60_000;
  await advance(60_000);
  assert.deepEqual(json(renderQuote('XAU/USDT')), { mark: xau.mark, stats: xau.stats, window24h: xau.window24h });
  now += 30_000;
  await advance(30_000);
  assert.deepEqual(json(renderQuote('XAU/USDT')), { mark: xau.mark, window24h: xau.window24h });
  now += 30_000;
  await advance(30_000);
  assert.deepEqual(json(renderQuote('XAU/USDT')), { window24h: xau.window24h });
  now += 480_000;
  await advance(480_000);
  assert.deepEqual(json(renderQuote('XAU/USDT')), {});
  renderQuote(null);
  assert.equal(timers.size, 0);

  // Model React applying already queued poll and expiry updates after an A → B → A switch.
  failed = false;
  deferredUpdates = [];
  renderQuote('XAU/USDT');
  await flush();
  now += 60_000;
  await advance(60_000);
  assert.equal(deferredUpdates.length, 2);
  const [oldPoll, oldExpiry] = deferredUpdates;
  deferredUpdates = undefined;
  renderQuote('EUR/USDT');
  assert.deepEqual(json(renderQuote('XAU/USDT')), {});
  oldPoll();
  assert.deepEqual(json(renderQuote('XAU/USDT')), {}, 'queued poll cannot publish into a later visit');
  await flush();
  const currentQuote = json(renderQuote('XAU/USDT'));
  assert.equal(currentQuote.book.ask, 1.0792);
  oldExpiry();
  assert.deepEqual(json(renderQuote('XAU/USDT')), currentQuote, 'queued expiry cannot replace a later visit');
  renderQuote(null);
  assert.equal(timers.size, 0);
}

checkFeed().catch(error => { console.error(error); process.exitCode = 1; });
