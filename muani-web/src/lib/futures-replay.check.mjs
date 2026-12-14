// Run: node --test src/lib/futures-replay.check.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { accountApi } from './api.ts';
import { positionTimeline, withReplayCandles } from './futures-replay.ts';

const minute = 60_000;
const start = 1_800_000_000_000;
const symbol = 'BTC/USDT';
const order = (id, offset, open, qty, price, pnl = 0, short = false) => ({ id, symbol, contractId: 1, createTime: start + offset * minute,
  entrustType: open ? 'OPEN' : 'CLOSE', direction: open !== short ? 'BUY' : 'SELL', type: 'MARKET_PRICE', status: 'ENTRUST_SUCCESS',
  volume: qty, tradedVolume: qty, tradedPrice: price, profitAndLoss: pnl, shareNumber: '0.01', isBlast: 0, isFromSpot: 0 });
const bar = (offset, close) => [start + offset * minute, close, close + 2, close - 2, close, 1];
const orders = [order(1, 0, true, 5, 100), order(2, 1.5, true, 5, 110), order(3, 3.5, false, 3, 115, .3),
  { ...order(4, 5.5, false, 7, 120, 1.05), triggerPrice: 119, triggeringTime: start + 5.5 * minute + 5 }];

test('replays entry, scale-in, partial close and protection until the engine fully closes', () => {
  const anchor = { symbol, side: 'Long', end: start + 8 * minute, closeId: 4 };
  const data = withReplayCandles(positionTimeline([...orders].reverse(), anchor), [bar(-1, 90), bar(0, 101), bar(1, 102), bar(3, 117), bar(4, 118), bar(5, 120), bar(6, 119)]);
  assert.equal(data.resolution, '1');
  assert.equal(data.missing, 1);
  assert.equal(data.end, orders[3].triggeringTime);
  assert.deepEqual(data.frames.map(f => f.kind), ['entry', 'candle', 'add', 'candle', 'reduce', 'candle', 'candle', 'protection']);
  assert.equal(data.frames.at(-1).pnl, 1.35);
  assert.equal(data.frames.at(-1).realized, 1.35);
  assert.ok(data.frames[3].pnl < 0);
  assert.throws(() => positionTimeline(orders, { ...anchor, closeId: 3 }), { message: 'partial_close' });
  assert.throws(() => withReplayCandles(positionTimeline(orders, anchor), []), { message: 'no_candles' });
  assert.throws(() => withReplayCandles(positionTimeline(orders, anchor), [bar(1, 101), bar(1, 121)]), { message: 'candles_unavailable' });
});

test('uses the exact fill size and mark snapshot for an open short; missing mark stays missing', () => {
  const short = order(1, 0, true, 20, 100, 0, true);
  const target = { symbol, side: 'Short', end: start + 4.5 * minute, position: { lots: 20, share: .01, entry: 100, mark: 90 } };
  const unrelated = { ...order(2, 1, true, 1, 100), type: 'LIMIT_PRICE' };
  assert.equal(withReplayCandles(positionTimeline([short, unrelated], target), [bar(1, 93), bar(2, 92)]).frames.at(-1).pnl, 2);
  assert.equal(withReplayCandles(positionTimeline([short], { ...target, position: { ...target.position, mark: null } }), [bar(0, 100)]).frames.at(-1).pnl, null);
  for (const change of [{ lots: 19 }, { share: .1 }, { entry: 101 }]) {
    assert.throws(() => positionTimeline([short], { ...target, position: { ...target.position, ...change } }), { message: 'incomplete_history' });
  }
});

test('rejects misleading replay inputs instead of inventing fills', () => {
  const anchor = { symbol, side: 'Long', end: start + 6 * minute, closeId: 4 };
  for (const change of [{ type: 'LIMIT_PRICE' }, { isBlast: 1 }, { isFromSpot: 1 }, { volume: 8 },
    { profitAndLoss: 1 }, { shareNumber: .02 }, { triggeringTime: start }, { tradedPrice: null }, { status: 'ENTRUST_CANCEL' }]) {
    assert.throws(() => positionTimeline([...orders.slice(0, -1), { ...orders.at(-1), ...change }], anchor), { message: 'incomplete_history' });
  }
  assert.throws(() => positionTimeline(orders.slice(1), anchor), { message: 'incomplete_history' });
  const canceled = { ...orders[0], id: 9, tradedVolume: '0', status: 'ENTRUST_CANCEL' };
  assert.equal(positionTimeline([canceled, ...orders], anchor).fills.length, 4);
});

test('replay history is authenticated, contract-scoped and never joins incomplete pages', async t => {
  const previous = Object.getOwnPropertyDescriptor(globalThis, 'localStorage');
  Object.defineProperty(globalThis, 'localStorage', { value: { getItem: () => 'ui-fixture-only' }, configurable: true });
  t.after(() => { if (previous) Object.defineProperty(globalThis, 'localStorage', previous); else delete globalThis.localStorage; });
  const paths = [];
  let result = { content: orders, totalElements: orders.length, last: true };
  t.mock.method(globalThis, 'fetch', async (path, init) => {
    paths.push(path);
    if (path === '/swap/symbol') {
      assert.equal(init.method, 'GET');
      assert.equal(init.body, undefined);
      assert.equal(init.credentials, 'omit');
      assert.equal(init.headers['x-auth-token'], undefined);
      assert.equal(init.headers.lang, 'id_ID');
      return Response.json([{ id: 1, symbol, enable: 1, visible: 1, type: 'PERPETUAL', baseSymbol: 'USDT' }]);
    }
    assert.equal(path, '/swap/order/history');
    assert.equal(init.method, 'POST');
    assert.equal(init.headers['x-auth-token'], 'ui-fixture-only');
    assert.deepEqual(Object.fromEntries(init.body), { contractCoinId: '1', pageNo: '1', pageSize: '200' });
    return Response.json(result);
  });
  assert.deepEqual(await accountApi('futures-replay-history', { symbol }), orders);
  result = { ...result, last: false };
  await assert.rejects(accountApi('futures-replay-history', { symbol }), { message: 'incomplete_history' });
  result = { content: [{ ...orders[0], contractId: 2 }], last: true, totalElements: 1 };
  await assert.rejects(accountApi('futures-replay-history', { symbol }), { message: 'incomplete_history' });
  await assert.rejects(accountApi('futures-replay-history', { symbol: 'BTC/USDT/extra' }), { message: 'invalid_input' });
  assert.deepEqual(paths, ['/swap/symbol', '/swap/order/history', '/swap/symbol', '/swap/order/history', '/swap/symbol', '/swap/order/history']);
});
