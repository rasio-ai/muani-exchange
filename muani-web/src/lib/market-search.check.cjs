// Run: npm test
const { deepStrictEqual } = require('node:assert/strict');
const { pricedMarkets, searchMarkets } = require('./market-search.ts');
const spot = ['SOL/USDT', 'BTC/USDT'];
const futures = ['SOL/USDT'];
const labels = (q, listings = spot) => searchMarkets(q, listings, futures).map(row => [row.label, row.isFutures, row.showIdr]);
deepStrictEqual(labels(' sol '), [['SOL/IDR', false, true], ['SOL/USDT', false, false], ['SOL/USDT', true, false]]);
deepStrictEqual(labels('sol_idr'), [['SOL/IDR', false, true]]);
deepStrictEqual(labels('sol-usdt'), [['SOL/USDT', false, false], ['SOL/USDT', true, false]]);
deepStrictEqual(labels('sol/idr', [...spot, 'SOL/IDR']), [['SOL/IDR', false, false]]);
deepStrictEqual(labels('PTU'), []);
const catalog = ['BSV/USDT', 'LTC/USDT', 'EOS/USDT', 'EME/USDT'];
const visible = pricedMarkets(catalog, { 'LTC/USDT': { close: 44.07 }, 'BSV/USDT': { close: 0 }, 'EOS/USDT': { close: NaN } });
deepStrictEqual(visible, ['LTC/USDT']);
deepStrictEqual(labels('BSV', visible), []);
deepStrictEqual(catalog, ['BSV/USDT', 'LTC/USDT', 'EOS/USDT', 'EME/USDT']);
