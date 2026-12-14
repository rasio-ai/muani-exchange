import assert from 'node:assert/strict';
import { PAGE_SIZE, filterOffers, loadAssets, loadDetail, loadOffers, parseAmount } from '../src/app/pro/id/p2p-trade/p2p-feed.ts';

const signal = new AbortController().signal;
const calls = [];
let reply;
globalThis.fetch = async (path, options) => {
  calls.push({ path, form: Object.fromEntries(options.body), options });
  return typeof reply === 'function' ? reply(options, path) : Response.json(reply);
};
const respond = data => { reply = { code: 0, data }; };
const page = (context, currentPage = 1, totalPage = 1) => respond({ context, currentPage, totalPage });
const lastCall = (path, form) => {
  const call = calls.at(-1);
  assert.equal(call.path, path);
  assert.deepEqual(call.form, form);
  assert.equal(call.options.method, 'POST');
  assert.equal(call.options.credentials, 'omit');
  assert.equal(call.options.cache, 'no-store');
  assert.equal(call.options.redirect, 'error');
  assert.equal(call.options.headers, undefined);
  assert.ok(call.options.signal instanceof AbortSignal);
};

respond([
  { unit: 'USDT', marketPrice: '123' }, { unit: 'USDT', fiatCurrency: 'IDR' }, { unit: 'BTC', fiatCurrency: 'IDR' },
  { unit: 'ETH', fiatCurrency: 'USD' }, { unit: 'XRP', fiatCurrency: 'idr' }, { unit: 'btc' }, { unit: 'BTC/USDT' },
]);
assert.deepEqual(await loadAssets(signal), ['USDT', 'BTC']);
lastCall('/otc/coin/all', {});

const ad = {
  advertiseId: 101, coinId: 7, unit: 'USDT', advertiseType: 1, fiatCurrency: 'IDR', payMode: '银联,GOPAY', price: '15800.25',
  minLimit: 100_000, maxLimit: 900_000, remainAmount: 65.125, memberName: 'private@example.invalid', avatar: 'https://example.invalid/photo', transactions: 0,
};
page([
  ad, { ...ad, advertiseId: 102, fiatCurrency: undefined }, { ...ad, advertiseId: 103, fiatCurrency: 'idr' },
  { ...ad, advertiseId: 104, unit: 'BTC' }, { ...ad, advertiseId: 105, advertiseType: 0 },
  { ...ad, advertiseId: 106, payMode: 'BANK,支付宝' }, { ...ad, advertiseId: 107, minLimit: 1_000_000 },
  { ...ad, advertiseId: 108, price: undefined, marketPrice: 17_000 }, { ...ad, advertiseId: '9007199254740993' },
], 2, 4);
const market = await loadOffers('USDT', 'buy', 2, signal);
lastCall('/otc/advertise/page-by-unit', { unit: 'USDT', advertiseType: '1', pageNo: '2', pageSize: String(PAGE_SIZE) });
assert.equal(PAGE_SIZE, 10);
assert.equal(market.pages, 4);
assert.equal(market.withheld, true);
const [offer] = market.offers;
assert.equal(market.offers.length, 1);
assert.deepEqual(offer, {
  id: 101, unit: 'USDT', merchant: 'M•••101', transactions: 0, price: 15800.25, available: 65.125,
  min: 100_000, max: 900_000, methods: ['BANK', 'GOPAY'],
});

page([{ ...ad, advertiseType: 0, fiatCurrency: undefined }]);
assert.deepEqual(await loadOffers('USDT', 'sell', 1, signal), { offers: [], pages: 1, withheld: true });
lastCall('/otc/advertise/page-by-unit', { unit: 'USDT', advertiseType: '0', pageNo: '1', pageSize: '10' });
page([], 1, 0);
assert.deepEqual(await loadOffers('USDT', 'sell', 1, signal), { offers: [], pages: 0, withheld: false });
respond({ currentPage: 1, totalPage: 1, totalElement: 0, context: null });
assert.deepEqual(await loadOffers('USDT', 'sell', 1, signal), { offers: [], pages: 1, withheld: false });
page([ad, ad]);
assert.deepEqual(await loadOffers('USDT', 'buy', 1, signal), { offers: [], pages: 1, withheld: true });
page([ad], 2, 2);
await assert.rejects(loadOffers('USDT', 'buy', 1, signal), /P2P feed unavailable/);

const detail = {
  unit: 'USDT', advertiseType: 1, fiatCurrency: 'IDR', otcCoinId: 7, payMode: 'BANK,GOPAY', price: 15900,
  minLimit: 100_000, maxLimit: 800_000, number: 50, maxTradableAmount: 49.5, timeLimit: 15,
  transactions: 4, username: 'private-phone', remark: 'private payment data',
};
respond(detail);
assert.deepEqual(await loadDetail(offer, 'buy', signal), {
  ...offer, price: 15900, max: 800_000, available: 49.5, minutes: 15, transactions: 4,
});
lastCall('/otc/order/pre', { id: '101' });
for (const invalid of [
  { unit: 'BTC' }, { advertiseType: undefined }, { advertiseType: 0 }, { fiatCurrency: undefined }, { fiatCurrency: 'idr' },
  { otcCoinId: 8 }, { advertiseId: 102 }, { advertiseId: 101, id: 102 }, { payMode: 'BANK,' }, { payMode: '微信' },
  { price: 0 }, { minLimit: undefined }, { maxTradableAmount: undefined }, { maxTradableAmount: 51 }, { timeLimit: 0 },
]) {
  respond({ ...detail, ...invalid });
  await assert.rejects(loadDetail(offer, 'buy', signal), /P2P feed unavailable/);
}

assert.equal(parseAmount(' 500.000 ', false), 500_000);
assert.equal(parseAmount('500,000', true), 500_000);
assert.equal(parseAmount('500000', false), 500_000);
for (const text of ['', '0', '1e3', '01,00', '500,000', '10.50', '9007199254740992']) assert.equal(parseAmount(text, false), null, text);
assert.equal(parseAmount('500.000', true), null);
assert.deepEqual(filterOffers([offer], 100_000, 'BANK'), [offer]);
assert.deepEqual(filterOffers([offer], 900_000, 'GOPAY'), [offer]);
assert.deepEqual(filterOffers([offer], 900_001, ''), []);
assert.deepEqual(filterOffers([offer], null, 'GOPAY'), [offer]);
assert.deepEqual(filterOffers([{ ...offer, methods: ['BANK'] }], null, 'GOPAY'), []);

const oldFixed = { ...ad, advertiseId: 1, coinId: 1, fiatCurrency: undefined, createTime: '2026-11-13 05:46:31',
  price: 16618, minLimit: 20000, maxLimit: 4710000, payMode: '支付宝,银联,微信' };
const oldBuy = { ...oldFixed, advertiseId: 3, advertiseType: 0, price: 16382, maxLimit: 7070000 };
function legacy(listing, detail = {}, localCurrency = 'IDR') {
  reply = (_, path) => Response.json({ code: 0, data: path === '/uc/support/country' ? [{ zhName: 'Indonesia fixture', areaCode: '62', localCurrency }]
    : path === '/otc/order/pre' ? { ...listing, otcCoinId: 1, country: 'Indonesia fixture', number: 3, maxTradableAmount: 2.5, timeLimit: 15, ...detail }
    : { context: [listing], currentPage: 1, totalPage: 1 } });
}
legacy(oldFixed);
const migrated = (await loadOffers('USDT', 'buy', 1, signal)).offers[0];
assert.deepEqual(migrated.methods, ['BANK']);
assert.equal(migrated.price, oldFixed.price);
assert.equal((await loadDetail(migrated, 'buy', signal)).available, 2.5);
legacy(oldBuy);
assert.equal((await loadOffers('USDT', 'sell', 1, signal)).offers[0].price, oldBuy.price);
for (const [listing, detail, ccy] of [
  [{ ...oldFixed, advertiseId: 2 }, {}, 'IDR'],
  [{ ...oldFixed, createTime: '2026-11-20 10:00:00' }, {}, 'IDR'],
  [{ ...oldFixed, price: 7 }, {}, 'IDR'],
  [{ ...oldFixed, fiatCurrency: 'CNY' }, {}, 'IDR'],
  [oldFixed, { price: 7 }, 'IDR'],
  [oldFixed, { payMode: '支付宝' }, 'IDR'],
  [oldFixed, { otcCoinId: 2 }, 'IDR'],
  [oldFixed, {}, 'CNY'],
]) {
  legacy(listing, detail, ccy);
  assert.deepEqual(await loadOffers('USDT', 'buy', 1, signal), { offers: [], pages: 1, withheld: true });
}
legacy(oldFixed, { maxLimit: 999 });
await assert.rejects(loadDetail(migrated, 'buy', signal), /P2P feed unavailable/);

reply = { code: 500, message: 'private backend error' };
await assert.rejects(loadAssets(signal), { message: 'P2P feed unavailable' });
const controller = new AbortController();
reply = options => {
  controller.abort('private abort reason');
  assert.equal(options.signal.aborted, true);
  return Response.json({ code: 0, data: [{ unit: 'USDT' }] });
};
await assert.rejects(loadAssets(controller.signal), { name: 'AbortError', message: 'P2P request aborted' });
const count = calls.length;
await assert.rejects(loadAssets(controller.signal), { name: 'AbortError' });
assert.equal(calls.length, count);
console.log('P2P feed assertions passed');
