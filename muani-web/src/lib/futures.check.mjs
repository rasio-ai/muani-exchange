// Node 24+: node --test src/lib/futures.check.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { accountApi, futuresUsdtAmount, futuresUsdtTotal, isPooledFuturesSymbol, legacyFuturesWallets, sharedTransferMaximum } from './api.ts';
import { HOUR_MS, isReferenceInstrument, referenceHourlyCloses, referenceMarkets } from './market-search.ts';
import {
  fillEstimate, freshMark, futuresDisplayDp, futuresEntryLines, futuresOpenPositionCount, futuresSummary, liquidationEstimate, maxOpeningVolume, openingCost,
  openingLiquidation, readFuturesPreferences, readFuturesSpec, saveFuturesPreferences, validContracts,
} from './futures.ts';

const spec = readFuturesSpec({ shareNumber: '1', minShare: '1.2', maxShare: '2147483648',
  openFee: '0.125', closeFee: '0.02', maintenanceMarginRate: '0.1', spread: '0.02', spreadType: '1' });
const empty = { pattern: 'FIXED', balance: 0, frozenBalance: 0, share: 1,
  long: 0, frozenLong: 0, longEntry: 0, longMargin: 0, longLeverage: 10,
  short: 0, frozenShort: 0, shortEntry: 0, shortMargin: 0, shortLeverage: 10 };
const cross = { ...empty, pattern: 'CROSSED', balance: 47, frozenBalance: 2,
  long: 1, frozenLong: 1, longEntry: 120, longMargin: 5, short: 1, shortEntry: 105, shortMargin: 50 };
const near = (actual, expected) => assert.ok(Number.isFinite(actual) && Math.abs(actual - expected) < 1e-7,
  `expected ${expected}, got ${actual}`);

test('Forex and Commodities are separate from each other and crypto Futures', () => {
  const listed = ['BTC/USDT', 'EUR/USDT', 'XAU/USDT', 'JPY/USDT', 'XAG/USDT', 'GBP/USDT'];
  assert.deepEqual(listed.filter(symbol => !isReferenceInstrument(symbol)), ['BTC/USDT']);
  assert.deepEqual(referenceMarkets(listed, 'forex', '').map(row => row.pair), ['EUR/USD', 'USD/JPY', 'GBP/USD']);
  assert.deepEqual(referenceMarkets(listed, 'commodities', '').map(row => row.pair), ['XAU/USDT', 'XAG/USDT']);
  for (const query of ['usd-jpy', 'JPY/USDT', 'USDJPYUSDT', 'yen']) {
    const jpy = [{ symbol: 'JPY/USDT', pair: 'USD/JPY', tab: 'forex' }];
    assert.deepEqual(referenceMarkets(listed, null, query), jpy);
    assert.deepEqual(referenceMarkets(listed, 'forex', query), jpy);
    assert.deepEqual(referenceMarkets(listed, 'commodities', query), []);
  }
  for (const [query, expected] of [['eur-usd', 'EUR/USD'], ['sterling', 'GBP/USD'], ['emas', 'XAU/USDT'], ['xauusd', 'XAU/USDT'], ['perak', 'XAG/USDT']]) {
    assert.deepEqual(referenceMarkets(listed, null, query).map(row => row.pair), [expected]);
  }
  assert.deepEqual(referenceMarkets(listed, null, ' / '), []);
  assert.deepEqual(referenceMarkets(listed, null, 'btc'), []);
  assert.deepEqual(referenceMarkets(listed, 'forex', 'JPY/USD'), []);
  assert.deepEqual(referenceMarkets(listed, 'forex', 'XAU'), []);
  assert.deepEqual(referenceMarkets([], 'commodities', ''), []);
});

test('reference sparkline requires 24 closed, consecutive traded hours', () => {
  const end = 480_000 * HOUR_MS;
  const bars = Array.from({ length: 24 }, (_, i) => [end - (24 - i) * HOUR_MS, 100, 130, 100, 101 + i, 1]);
  assert.deepEqual(referenceHourlyCloses(bars, end), bars.map(row => row[4]));
  assert.equal(referenceHourlyCloses(bars.slice(1), end), undefined);
  assert.equal(referenceHourlyCloses([...bars.slice(1), [end, 100, 130, 100, 130, 1]], end), undefined);
  assert.equal(referenceHourlyCloses(bars.map((bar, i) => i === 5 ? [...bar.slice(0, 5), 0] : bar), end), undefined);
  assert.equal(referenceHourlyCloses(bars, end + HOUR_MS), undefined);
});

test('BTC quote display uses one decimal without changing the catalogue scale', () => {
  for (const [symbol, scale, expected] of [['BTC/USDT', 4, '59,029.6'], ['ETH/USDT', 4, '59,029.5500']]) {
    const dp = futuresDisplayDp(symbol, scale);
    assert.equal(new Intl.NumberFormat('en-US', { minimumFractionDigits: dp, maximumFractionDigits: dp }).format(59029.55), expected);
  }
});

test('entry overlays use real average prices only for open sides of the selected contract', () => {
  const wallet = { ...cross, symbol: 'BTC/USDT', long: '0', frozenLong: '2', longEntry: '123.12345678' };
  assert.deepEqual(futuresEntryLines([wallet, { ...cross, symbol: 'ETH/USDT' }], wallet.symbol),
    [{ side: 'Long', price: 123.12345678 }, { side: 'Short', price: 105 }]);
  assert.deepEqual(futuresEntryLines([wallet], 'ETH/USDT'), []);
  assert.deepEqual(futuresEntryLines([wallet, wallet], wallet.symbol), []);
  assert.deepEqual(futuresEntryLines([{ ...wallet, frozenLong: 0, shortEntry: 'invalid' }], wallet.symbol), []);
});

test('dashboard counts open sides, including fully locked positions, independently of entry price', () => {
  const wallet = { ...empty, symbol: 'BTC/USDT', frozenLong: '2', short: '1' };
  assert.equal(futuresOpenPositionCount([]), 0);
  assert.equal(futuresOpenPositionCount([{ ...empty, symbol: 'BTC/USDT', balance: 10 }]), 0);
  assert.equal(futuresOpenPositionCount([wallet, { ...wallet, symbol: 'ETH/USDT', short: '0' }]), 3);
  assert.equal(futuresOpenPositionCount([wallet, wallet]), null);
  assert.equal(futuresOpenPositionCount([{ ...wallet, frozenLong: undefined }]), null);
  assert.equal(futuresOpenPositionCount([{ ...wallet, short: -1 }]), null);
});

test('position summaries cap decimals without turning nonzero values into zero', () => {
  assert.equal(futuresSummary(6580868.932854201), '6,580,868.93');
  assert.equal(futuresSummary(112.81117), '112.81');
  assert.equal(futuresSummary(58765.4321, 1), '58,765.4');
  assert.equal(futuresSummary(0.00023), '<0.01');
  assert.equal(futuresSummary(-0.004, 2, true), '>-0.01');
  assert.equal(futuresSummary(null), '—');
});

test('mark expires after 30 seconds; missing, invalid and future marks are rejected', () => {
  const now = 1_700_000_000_000;
  for (const [age, price, expected] of [[30_000, 100, 100], [30_001, 100, null],
    [-5_000, 100, 100], [-5_001, 100, null], [0, 0, null], [0, Infinity, null]]) {
    assert.equal(freshMark({ markTime: now - age, markPrice: price }, now), expected);
  }
  assert.equal(freshMark({ markPrice: 100 }, now), null);
});

test('integer lot bounds, mark-based margin truncation, fee on margin', () => {
  assert.deepEqual([spec.min, spec.max], [2, 2147483647]);
  assert.equal(readFuturesSpec({ shareNumber: 1, minShare: 1.2, maxShare: 1.9, openFee: 0 }), null);
  assert.equal(validContracts('2147483647'), true);
  for (const invalid of ['0', '1.5', '2147483648']) assert.equal(validContracts(invalid), false);
  assert.equal(openingCost(2147483648, spec, 100, 10), null);
  assert.equal(openingCost(2.5, spec, 100, 10), null);
  assert.equal(openingCost(2, spec, null, 10), null);
  assert.deepEqual(openingCost(3, spec, 12.34567, 10), { margin: 3.7037, fee: 0.4629625, total: 4.1666625 });
  assert.equal(openingCost(2, spec, 4.99999999995, 10).margin, 0.9999);
  assert.equal(openingCost(2, { ...spec, share: 0.00001 }, 60000, 10).margin, 0.12);
});

test('maximum lots respect Spot shortfall and Cross net losses', () => {
  const fixed = { ...empty, balance: 10 };
  assert.equal(maxOpeningVolume(fixed, 12.5, spec, 100, 10), 2);
  assert.equal(maxOpeningVolume(fixed, 12.49999999, spec, 100, 10), 0);
  assert.equal(maxOpeningVolume(empty, 1e12, spec, 100, 10), 2147483647);
  // Cross usable = 47 + min(0, 5 - 40 + 5) = 17. Short margin and frozen USDT do not fund the order.
  assert.equal(maxOpeningVolume(cross, 5.5, spec, 100, 10), 2);
  assert.equal(maxOpeningVolume(cross, 5.49999999, spec, 100, 10), 0);
  assert.equal(maxOpeningVolume({ ...cross, long: 0, frozenLong: 2 }, 5.5, spec, 100, 10), 4);
  assert.equal(maxOpeningVolume(cross, 5.5, spec, null, 10), null);
  const low = { ...spec, min: 1, openFee: 0.000001 };
  assert.equal(maxOpeningVolume(empty, 0.0001000001, low, 0.001, 10), 0);
  assert.equal(maxOpeningVolume(empty, 0.00010001, low, 0.001, 10), 1);
});

test('Long/Short spread and isolated liquidation after opening', () => {
  for (const [side, fill, root, fixedFill] of [['Long', 102, 92.2 / 0.99, 100.02],
    ['Short', 98, 107.8 / 1.01, 99.98]]) {
    assert.equal(fillEstimate(100, spec, side), fill);
    assert.equal(fillEstimate(100, { ...spec, spreadType: 0 }, side), fixedFill);
    near(openingLiquidation(empty, spec, side, 2, 100, fill, 10, 22.5), root);
    assert.equal(openingLiquidation(empty, spec, side, 2, 100, fill, 10, 22.49), null);
    assert.equal(openingLiquidation(empty, spec, side, 1, 100, fill, 10, 22.5), null);
  }
  assert.equal(fillEstimate(100, { ...spec, spread: 1 }, 'Short'), null);
});

test('Cross liquidation projects both sides, locked lots, and only the Spot pull', () => {
  // Projected: 4 Long at 108, 1 Short at 105; principal 75, free 30, frozen 2.
  const root = 220 / 2.85;
  near(openingLiquidation(cross, spec, 'Long', 2, 100, 102, 10, 5.5), root);
  near(openingLiquidation(cross, spec, 'Long', 2, 100, 102, 10, 500), root);
  near(openingLiquidation({ ...empty, pattern: 'CROSSED', frozenBalance: 2 }, spec, 'Short', 2, 100, 98, 10, 22.5), 218 / 2.06);
  const held = { ...cross, long: 3, longEntry: 108, longMargin: 25, balance: 30 };
  near(liquidationEstimate(held, spec, 'Short', 100), root);
  assert.equal(liquidationEstimate(held, spec, 'Long', null), null);
  assert.equal(liquidationEstimate(held, { ...spec, mmr: null }, 'Long', 100), null);
  assert.equal(liquidationEstimate({ ...held, short: 4, shortEntry: 108 }, spec, 'Long', 100), null);
  near(liquidationEstimate({ ...empty, pattern: 'CROSSED', balance: 800, long: 101, short: 100, longEntry: 100, shortEntry: 99 }, spec, 'Long', 100), 600 / 5.03);
});

test('pooled opening uses only shared available, with no per-pair Cross liquidation', () => {
  assert.equal(maxOpeningVolume(cross, 1e9, spec, 100, 10, 22.49999999), 0);
  assert.equal(maxOpeningVolume(cross, null, spec, 100, 10, 22.5), 2);
  assert.equal(maxOpeningVolume(cross, 1e9, spec, 100, 10, null), null);
  assert.equal(liquidationEstimate(cross, spec, 'Long', 100, true), null);
  assert.equal(openingLiquidation(cross, spec, 'Long', 2, 100, 102, 10, 1e9, 22.5), null);
  assert.equal(liquidationEstimate({ ...empty, long: 2, longEntry: 102, longMargin: 20 }, spec, 'Long', 100, true), null);
  assert.equal(openingLiquidation(empty, spec, 'Long', 2, 100, 102, 10, null, 22.5), null);
});

test('shared USDT uses authenticated form POST, exact withdrawal caps, legacy IDs, and real 404 fallback', async t => {
  let response = Response.json({ code: 0, data: { enabled: true, balance: '99', reserved: '22', available: '1.234567899' } });
  const forms = [];
  let language = 'id_ID';
  t.mock.method(globalThis, 'fetch', async (path, options) => {
    assert.equal(options.headers.lang, language);
    assert.equal(options.method, 'POST');
    assert.equal(options.headers['x-auth-token'], 'fixture-token');
    assert.equal(options.cache, 'no-store');
    if (path === '/swap/wallet/usdt-account') {
      assert.equal(String(options.body), '');
      return response.clone();
    }
    assert.equal(path, '/swap/wallet/trans');
    forms.push(Object.fromEntries(options.body));
    return Response.json({ code: 0 });
  });
  const previous = Object.getOwnPropertyDescriptor(globalThis, 'localStorage');
  Object.defineProperty(globalThis, 'localStorage', { configurable: true, value: { getItem: () => 'fixture-token' } });
  try {
    const pooled = await accountApi('futures-usdt');
    assert.equal(futuresUsdtAmount(pooled, 'available'), '1.234567899');
    assert.equal(futuresUsdtTotal(pooled), 121);
    assert.equal(pooled.deficit, '0');
    response = Response.json({ code: 0, data: { enabled: true, balance: '0', reserved: '22', available: '0', deficit: '5.25' } });
    const inDeficit = await accountApi('futures-usdt');
    assert.equal(futuresUsdtAmount(inDeficit, 'deficit'), '5.25');
    assert.equal(futuresUsdtTotal(inDeficit), 16.75);
    response = Response.json({ code: 0, data: { enabled: true, balance: '0', reserved: '22', available: '0', deficit: '-5.25' } });
    assert.equal(futuresUsdtTotal(await accountApi('futures-usdt')), null);
    response = Response.json({ code: 0, data: { enabled: true, balance: '99', reserved: '22', available: '1.234567899' } });
    assert.equal(futuresUsdtAmount({ ...pooled, expiresAt: 0 }, 'available'), null);
    assert.equal(futuresUsdtTotal({ ...pooled, expiresAt: 0 }), null);
    assert.equal(sharedTransferMaximum('1.234567899'), '1.23456789');
    assert.equal(sharedTransferMaximum('0.000001234567899'), '0.00000123');
    assert.equal(sharedTransferMaximum('10000000000'), '9999999999.99999999');
    for (const symbol of ['BTC/USDT', 'ETH/USDT', 'LTC/USDT', 'SOL/USDT']) assert.equal(isPooledFuturesSymbol(symbol), true);
    const rows = ['BTC/USDT', 'ADA/USDT', 'XAU/USDT'].map(symbol => ({ symbol }));
    assert.deepEqual(legacyFuturesWallets(rows, pooled), rows.slice(1));
    assert.deepEqual(legacyFuturesWallets(rows, { enabled: false }), rows);
    const transfer = (from, amount, walletId) => accountApi('transfer', { from, amount, walletId });
    await assert.rejects(transfer('SWAP', '1.23456790'), { message: 'rejected' });
    await transfer('SWAP', '1.23456789');
    await transfer('SPOT', '1');
    await transfer('SWAP', '1', 19);
    assert.deepEqual(forms, [
      { unit: 'USDT', from: 'SWAP', to: 'SPOT', amount: '1.23456789' },
      { unit: 'USDT', from: 'SPOT', to: 'SWAP', amount: '1' },
      { unit: 'USDT', from: 'SWAP', to: 'SPOT', amount: '1', fromWalletId: '19' },
    ]);
    response = Response.json({ code: 0, data: { enabled: true, balance: '99', reserved: '22', available: null } });
    const riskUnavailable = await accountApi('futures-usdt');
    assert.equal(futuresUsdtAmount(riskUnavailable, 'available'), null);
    assert.equal(futuresUsdtTotal(riskUnavailable), 121);
    await assert.rejects(transfer('SWAP', '1'), { message: 'rejected' });
    response = Response.json({ code: 0, data: { enabled: 'false' } });
    await assert.rejects(accountApi('futures-usdt'), { message: 'unavailable' });
    response = Response.json({ code: 404 });
    await assert.rejects(accountApi('futures-usdt'), { message: 'rejected' });
    response = new Response(null, { status: 404 });
    assert.deepEqual(await accountApi('futures-usdt'), { enabled: false });
    assert.equal(forms.length, 3);
    const location = Object.getOwnPropertyDescriptor(globalThis, 'location');
    Object.defineProperty(globalThis, 'location', { configurable: true, value: { pathname: '/pro/en/markets' } });
    language = 'en_US';
    try {
      assert.deepEqual(await accountApi('futures-usdt'), { enabled: false });
    } finally {
      if (location) Object.defineProperty(globalThis, 'location', location);
      else delete globalThis.location;
    }
  } finally {
    if (previous) Object.defineProperty(globalThis, 'localStorage', previous);
    else delete globalThis.localStorage;
  }
});

test('legacy preference bits preserved; new open bit follows close', () => {
  const key = 'muani-futures-preferences';
  const storage = new Map();
  const previous = Object.getOwnPropertyDescriptor(globalThis, 'localStorage');
  Object.defineProperty(globalThis, 'localStorage', { configurable: true,
    value: { getItem: (name) => storage.get(name), setItem: (name, value) => storage.set(name, value) } });
  try {
    for (const [saved, expected] of [['010', '0100'], ['101', '1011'], ['0101', '0101'], ['01x', '1111']]) {
      storage.set(key, saved);
      assert.equal(readFuturesPreferences(), expected);
    }
    saveFuturesPreferences('0010');
    assert.equal(storage.get(key), '0010');
  } finally {
    if (previous) Object.defineProperty(globalThis, 'localStorage', previous);
    else delete globalThis.localStorage;
  }
});

import { contractsForFuturesSize, futuresSizeValue, readFuturesSizeUnit, saveFuturesSizeUnit } from './futures.ts';

test('opening size units floor exact decimal boundaries without capping orders', () => {
  const asset = { ...spec, share: 0.00001, max: 10 };
  for (const [unit, value, mark, lev] of [
    ['contracts', 29, null, undefined], ['base', 0.00029, null, undefined],
    ['notional', 17.4, 60000, undefined], ['margin', 1.74, 60000, 10],
  ]) {
    assert.equal(contractsForFuturesSize(String(value), unit, asset, mark, lev), 29);
    assert.equal(futuresSizeValue(29, unit, asset, mark, lev), value);
  }
  assert.equal(contractsForFuturesSize('0.000289999999999999999999', 'base', asset, null, undefined), 28);
  assert.equal(contractsForFuturesSize('0.000009', 'base', asset, null, undefined), 0);
  assert.equal(contractsForFuturesSize('1', 'margin', asset, 60000, undefined), null);
  assert.equal(contractsForFuturesSize('1', 'notional', asset, null, 10), null);
  assert.equal(contractsForFuturesSize('', 'contracts', undefined, null, undefined), null);
  assert.equal(contractsForFuturesSize('2147483647', 'contracts', undefined, null, undefined), 2147483647);
  assert.equal(contractsForFuturesSize('21474.836471', 'base', asset, null, undefined), null);
});

test('opening size unit preference keeps explicit choices and defaults to the base asset', () => {
  const previous = Object.getOwnPropertyDescriptor(globalThis, 'localStorage');
  let saved = 'invalid';
  Object.defineProperty(globalThis, 'localStorage', { configurable: true,
    value: { getItem: () => saved, setItem: (_name, value) => { saved = value; } } });
  try {
    assert.equal(readFuturesSizeUnit(), 'base');
    saveFuturesSizeUnit('contracts');
    assert.equal(readFuturesSizeUnit(), 'contracts');
    saveFuturesSizeUnit('margin');
    assert.equal(readFuturesSizeUnit(), 'margin');
    Object.defineProperty(globalThis, 'localStorage', { configurable: true, get() { throw new Error('blocked'); } });
    saveFuturesSizeUnit('base');
    assert.equal(readFuturesSizeUnit(), 'base');
  } finally {
    if (previous) Object.defineProperty(globalThis, 'localStorage', previous);
    else delete globalThis.localStorage;
  }
});
