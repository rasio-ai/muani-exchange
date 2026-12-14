import assert from 'node:assert/strict';
import { spotOrderAmounts, spotWalletAmounts } from './spot-activity.ts';

const order = { symbol: 'BTC/USDT', direction: 'BUY', type: 'MARKET_PRICE', amount: '100', tradedAmount: '0.001', turnover: '62.1' };
assert.deepEqual(spotOrderAmounts(order), { asset: 'BTC', quote: 'USDT', unit: 'USDT', requested: 100, filled: 62.1 });
assert.deepEqual(spotOrderAmounts({ ...order, direction: 'SELL', amount: '0.002' }), { asset: 'BTC', quote: 'USDT', unit: 'BTC', requested: .002, filled: .001 });
const wallet = { unit: 'BTC', balance: '0.25', frozenBalance: '0.75' };
assert.deepEqual(spotWalletAmounts(wallet, { 'BTC/USDT': { close: 60000 } }, 18000), { available: .25, locked: .75, total: 1, idr: 1080000000 });
assert.equal(spotWalletAmounts(wallet, { 'BTC/USDT': { close: 60000 } }, null).idr, null);
assert.equal(spotWalletAmounts(wallet, { 'BTC/IDR': { close: 1000000000 } }, null).idr, 1000000000);
assert.equal(spotWalletAmounts({ ...wallet, unit: 'IDR' }, undefined, null).idr, 1);
assert.equal(spotWalletAmounts({ ...wallet, balance: '' }, undefined, null).total, null);
console.log('Spot activity amounts and quote units verified.');
