// Run: node src/app/components/trade-details.check.cjs
const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { runInNewContext } = require('node:vm');
const ts = require('typescript');

const context = { exports: {}, require: () => ({}) };
const source = readFileSync(`${__dirname}/trade-details.tsx`, 'utf8');
runInNewContext(ts.transpileModule(source, {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX },
}).outputText, context);
const rows = (market, symbol, payload, locale, panel) =>
  Array.from(context.exports.tradeDetailRows(market, symbol, payload, locale)[panel], row => row.text2);

const symbol = 'ETH/USDT';
const spot = { symbol, minVolume: '0', maxVolume: '0.5', minTurnover: 100, minSellPrice: ' ', maxBuyPrice: '0x10', coinScale: 8, baseCoinScale: 0, fee: 0 };
assert.deepEqual(rows('spot', symbol, spot, 'id', 'specs'), ['Tanpa batas', '0,5 ETH', '100 USDT', '—', '—', '8 desimal', '0 desimal']);
assert.deepEqual(rows('spot', symbol, spot, 'id', 'fees'), ['0%']);
assert.deepEqual(rows('spot', 'BTC/USDT', spot, 'id', 'fees'), ['—']);
assert.deepEqual(rows('spot', symbol, null, 'id', 'specs'), Array(7).fill('—'));

const futures = { symbol, minShare: 1, maxShare: '100000', shareNumber: 0.0001, baseCoinScale: 4, baseSymbol: 'USDT', type: 'PERPETUAL', openFee: '1e-3', closeFee: 0.00000001 };
assert.deepEqual(rows('futures', symbol, futures, 'en', 'specs'), ['100,000 contracts', '1 contract', '—', '1 contract = 0.0001 ETH', '4 decimals', 'USDT', 'None']);
assert.deepEqual(rows('futures', symbol, futures, 'en', 'fees'), ['0.1%', '0.000001%']);
assert.deepEqual(rows('futures', symbol, { symbol, closeFee: false, openFee: '-1' }, 'id', 'fees'), ['—', '—']);
