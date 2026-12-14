// Node 24+: node src/app/pro/id/buy-sell-crypto/quote-feed.check.mjs
import assert from 'node:assert/strict';
import { convertAmount, loadQuote, parseAmount, readQuote } from './quote-feed.ts';

const now = 1_800_000_000_000;
const data = { source: 'indodax', updatedAt: now - 20_000, buy: '18000.50', sell: 17_900 };
const fx = { code: 0, data };
const spot = { source: 'htx-spot', bookTime: now - 800, trades: [
  { price: 51_000, time: now - 5_000 }, { price: '52000', time: now - 2_000 },
  { price: 90_000, time: now - 1_000, symbol: 'BTC/USD' }, { price: 90_000, time: now + 9_000 },
] };
assert.deepEqual(readQuote('USDT', fx, null, now), { buy: 18_000.50, sell: 17_900, fxTime: data.updatedAt, expiresAt: now + 100_000 });
assert.deepEqual(readQuote('BTC', fx, spot, now), { buy: 18_000.50 * 52_000, sell: 17_900 * 52_000, fxTime: data.updatedAt,
  spotTime: now - 2_000, expiresAt: now + 13_000 });
for (const bad of [{ source: 'reserve' }, { source: 'config' }, { source: undefined }, { updatedAt: undefined },
  { updatedAt: now - 121_000 }, { updatedAt: now / 1_000 }, { updatedAt: now + 5_001 },
  { buy: '0x4600' }, { buy: true }, { sell: 0 }, { buy: 1 }]) {
  assert.equal(readQuote('USDT', { code: 0, data: { ...data, ...bad } }, null, now), null);
}
assert.equal(readQuote('USDT', { ...fx, code: '0' }, null, now), null);
assert.equal(readQuote('ETH', fx, spot, now), null);
for (const bad of [{ source: 'HTX' }, { symbol: 'BTC/USD' }, { bookTime: now - 15_001 }, { trades: [] },
  { trades: [{ price: 50_000, time: now - 15_001 }] }, { trades: [{ price: Infinity, time: now }] }]) {
  assert.equal(readQuote('BTC', fx, { ...spot, ...bad }, now), null);
}
assert.equal(parseAmount('123.456', true, false), 123_456);
assert.equal(parseAmount('123,456', true, true), 123_456);
assert.equal(parseAmount('123.456', true, true), null);
assert.equal(parseAmount('0,00000001', false, false), 1e-8);
for (const bad of ['0', '-1', '1e3', '0.000000001', '9007199254740992']) assert.equal(parseAmount(bad, false, true), null);
assert.equal(convertAmount(90_000, 18_000, true), 5);
assert.equal(convertAmount(0.125, 17_900, false), 2237.5);
assert.equal(convertAmount(Number.MAX_SAFE_INTEGER, 17_900, false), null);
assert.equal(convertAmount(-1, -2, false), null);

const calls = [];
globalThis.fetch = async (path, options) => {
  calls.push(path);
  assert.equal(options.credentials, 'omit');
  assert.equal(options.cache, 'no-store');
  assert.equal(options.redirect, 'error');
  assert.equal(options.method, undefined);
  assert.ok(options.signal instanceof AbortSignal);
  return path === '/market/ctc-usdt' ? Response.json({ ...fx, data: { ...data, updatedAt: Date.now() } }) : new Response(null, { status: 503 });
};
const signal = new AbortController().signal;
assert.ok(await loadQuote('USDT', signal));
assert.deepEqual(calls, ['/market/ctc-usdt']);
assert.equal(await loadQuote('BTC', signal), null);
assert.deepEqual(calls.slice(1), ['/market/ctc-usdt', '/market/htx-spot?symbol=BTC%2FUSDT']);
globalThis.fetch = async () => new Response(null, { status: 500 });
await assert.rejects(loadQuote('USDT', signal), /Market feed unavailable/);
console.log('Quote feed assertions passed');
