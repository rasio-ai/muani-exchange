'use client';

import { useEffect, useState } from 'react';
import { readPair, subscribePublic, type PublicMarket as Market } from './public-market-ws';
import { isReferenceInstrument } from './market-search';

export type SpotBar = [ts: number, open: number, high: number, low: number, close: number, volume: number];
type Level = { price: number; amount: number };
export type SpotBook = { bid: Level[]; ask: Level[] };
export type SpotTrade = Level & { time: number; direction: 'BUY' | 'SELL' };

/** Newest first. Same-price fills retain the last price move in the tape. */
export function lastTradeMove(trades: SpotTrade[]): number {
  const price = trades[0]?.price;
  const previous = trades.find(trade => trade.price !== price);
  return price !== undefined && previous ? Math.sign(price - previous.price) : 0;
}

export type HistoryStatus = 'loading' | 'empty' | 'error' | 'ready';
type SpotFeed = { bars: SpotBar[]; historyStatus: HistoryStatus; book: SpotBook | null; trades: SpotTrade[] };
const EMPTY_FEED: SpotFeed = { bars: [], historyStatus: 'loading', book: null, trades: [] };
const EMPTY_BOOK: SpotBook = { bid: [], ask: [] };
const resolutionMinutes = new Map(Object.entries({ 1: 1, 5: 5, 15: 15, 30: 30, 60: 60, 240: 240, '1D': 1440, '1W': 10080, '1M': 40320 }));
// Each page requests at most 300 real source candles through the same read-only bridge.
const derived = new Map(Object.entries({ 3: ['1', 3], 120: ['60', 2], 180: ['60', 3],
  360: ['60', 6], 720: ['240', 3], '3D': ['1D', 3], '2W': ['1W', 2] } as const));
const spotReference = { source: 'htx-spot' };
const DAY_MS = 86_400_000;

export function aggregateBars(bars: SpotBar[], step: number, count: number, now: number, anchor = 0): SpotBar[] {
  const span = step * count;
  const grouped = new Map<number, SpotBar[]>();
  for (const bar of bars) {
    const start = Math.floor((bar[0] - anchor) / span) * span + anchor;
    const group = grouped.get(start) ?? [];
    group.push(bar);
    grouped.set(start, group);
  }
  const result: SpotBar[] = [];
  for (const [start, group] of grouped) {
    // Skip gaps and partial historical buckets; a current bucket may still be forming.
    const expected = Math.min(count, Math.floor((now - start) / step) + 1);
    if (group.length !== expected || group.some((bar, i) => bar[0] !== start + i * step)) continue;
    result.push([start, group[0][1], Math.max(...group.map(bar => bar[2])), Math.min(...group.map(bar => bar[3])),
      group[group.length - 1][4], group.reduce((total, bar) => total + bar[5], 0)]);
  }
  return result;
}

function object(value: unknown): Record<string, unknown> | undefined {
  if (value && typeof value === 'object' && !Array.isArray(value)) return value as Record<string, unknown>;
}

function decimal(value: unknown): number {
  return typeof value === 'number' ? value
    : typeof value === 'string' && /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(value) ? Number(value) : NaN;
}

function isTimestamp(value: number): boolean {
  return Number.isSafeInteger(value) && value >= 1_000_000_000_000 && value < 10_000_000_000_000;
}

function readRows<T>(value: unknown, limit: number, readRow: (row: unknown) => T | null): T[] | null {
  if (!Array.isArray(value) || value.length > limit) return null;
  const rows: T[] = [];
  for (const item of value) {
    const row = readRow(item);
    if (row === null) return null;
    rows.push(row);
  }
  return rows;
}

function readBar(row: unknown): SpotBar | null {
  if (!Array.isArray(row) || row.length !== 6) return null;
  const [ts, open, high, low, close, volume] = row.map(decimal);
  return isTimestamp(ts) && [open, high, low, close, volume].every(Number.isFinite) &&
    low > 0 && low <= Math.min(open, close) && high >= Math.max(open, close) && volume >= 0
    ? [ts, open, high, low, close, volume] : null;
}

function orderedBars(bars: SpotBar[]): SpotBar[] {
  return [...new Map(bars.map(bar => [bar[0], bar])).values()].sort((a, b) => a[0] - b[0]).slice(-300);
}

function readBars(value: unknown): SpotBar[] | null {
  const rows = readRows(value, 300, readBar);
  return rows?.length ? orderedBars(rows) : null;
}

function readKline(value: unknown, market: Market, symbol: string): SpotBar | null {
  const row = object(value);
  if (row?.period !== '1min' || !matchesPair(row, symbol)) return null;
  const time = decimal(row.time) * (market === 'swap' ? 1000 : 1);
  return readBar([time, row.openPrice, row.highestPrice, row.lowestPrice, row.closePrice, row.volume]);
}

function newestBar(previous: SpotBar | undefined, bar: SpotBar): SpotBar {
  // In the same forming candle, cumulative volume cannot go backwards.
  return previous && (previous[0] > bar[0] || (previous[0] === bar[0] && previous[5] > bar[5])) ? previous : bar;
}

// Some public bodies omit the pair; the subscription ID and destination scope them.
function matchesPair(row: Record<string, unknown> | undefined, symbol: string): boolean {
  return !!row && (row.symbol === undefined || readPair(row.symbol) === symbol);
}

function readLevel(row: unknown, allowEmpty = false): Level | null {
  const level = object(row);
  const price = decimal(level?.price);
  const amount = decimal(level?.amount);
  return Number.isFinite(price) && price > 0 && Number.isFinite(amount) && (allowEmpty ? amount >= 0 : amount > 0)
    ? { price, amount } : null;
}

function sortedLevels(rows: Level[], side: keyof SpotBook): Level[] {
  return rows.filter(level => level.amount > 0).sort((a, b) => side === 'bid' ? b.price - a.price : a.price - b.price).slice(0, 24);
}

function readBook(value: unknown, symbol?: string): SpotBook | null {
  const book = object(value);
  const bids = object(book?.bid);
  const asks = object(book?.ask);
  if (symbol && (!matchesPair(bids, symbol) || !matchesPair(asks, symbol))) return null;
  const bid = readRows(bids?.items, 24, readLevel);
  const ask = readRows(asks?.items, 24, readLevel);
  return bid && ask ? { bid: sortedLevels(bid, 'bid'), ask: sortedLevels(ask, 'ask') } : null;
}

function readPlate(value: unknown, symbol: string): [keyof SpotBook, Level[]] | null {
  const row = object(value);
  if (!row || !matchesPair(row, symbol)) return null;
  const side = row.direction === 'BUY' ? 'bid' : row.direction === 'SELL' ? 'ask' : null;
  const levels = side && readRows(row.items, 500, item => readLevel(item, true));
  return side && levels ? [side, sortedLevels(levels, side)] : null;
}

const tradeIds = new WeakMap<SpotTrade, string>();
const referenceTapeTtl = 15_000;
function readTrades(value: unknown, limit: number, symbol?: string): SpotTrade[] | null {
  const rows = readRows(value, limit, (row): SpotTrade | null => {
    const trade = object(row);
    if (!trade || (symbol && !matchesPair(trade, symbol))) return null;
    const level = readLevel(row);
    const time = decimal(trade.time);
    const direction = trade.direction;
    if (!level || !isTimestamp(time) || (direction !== 'BUY' && direction !== 'SELL')) return null;
    const result: SpotTrade = { ...level, time, direction };
    // Public tradeId can be null; order IDs distinguish separate identical fills.
    const ids = [trade.tradeId, trade.buyOrderId, trade.sellOrderId].map(id => typeof id === 'string' ? id : '');
    tradeIds.set(result, JSON.stringify(ids));
    return result;
  });
  return rows ? rows.sort((a, b) => b.time - a.time).slice(0, 20) : null;
}

function mergeTrades(newer: SpotTrade[], older: SpotTrade[]): SpotTrade[] {
  if (!newer.length) return older;
  const unique = new Map<string, SpotTrade>();
  for (const trade of [...newer, ...older]) {
    const { time, price, amount, direction } = trade;
    const key = `${time}|${price}|${amount}|${direction}|${tradeIds.get(trade)}`;
    if (!unique.has(key)) unique.set(key, trade);
  }
  return [...unique.values()].sort((a, b) => b.time - a.time).slice(0, 20);
}

async function read(market: Market, endpoint: string, symbol: string, signal: AbortSignal, params: Record<string, string> = {}): Promise<unknown> {
  try {
    const query = new URLSearchParams({ symbol, ...params });
    const response = await fetch(`/${market}/${endpoint}?${query}`, {
      cache: 'no-store', credentials: 'omit', redirect: 'error', signal,
    });
    return response.ok ? await response.json() : null;
  } catch {
    return null;
  }
}

export async function loadSwapReplayCandles(symbol: string, resolution: string, start: number, end: number, signal: AbortSignal): Promise<SpotBar[]> {
  const pair = readPair(symbol);
  const minutes = resolutionMinutes.get(resolution);
  if (!pair || !minutes || !isTimestamp(start) || !isTimestamp(end) || end < start || end - start > 300 * minutes * 60_000) {
    throw new Error('candles_unavailable');
  }
  const to = end - minutes * 60_000;
  if (to < start) return [];
  const payload = await read('swap', 'history', pair, signal, { resolution, from: String(start), to: String(to) });
  if (Array.isArray(payload) && payload.length === 0) return [];
  const rows = readBars(payload);
  if (!rows || !Array.isArray(payload) || rows.length !== payload.length) throw new Error('candles_unavailable');
  return rows;
}

// Stop just before the visible left edge. Derived bars use complete source groups only (except the forming tail).
export async function loadSpotHistory(symbol: string, resolution: string, signal: AbortSignal, before?: number, market: Market = 'market', reference = false): Promise<SpotBar[]> {
  const pair = readPair(symbol);
  const local = market === 'market' && !reference;
  const [source, count] = local && (resolution === '240' || resolution === '720')
    ? ['60', Number(resolution) / 60] as const : derived.get(resolution) ?? [resolution, 1] as const;
  const minutes = resolutionMinutes.get(source);
  if (!pair || !minutes) return [];
  const step = minutes * 60_000;
  const span = step * count;
  const to = before === undefined ? Date.now() : before - 1;
  // Fetch the latest <=300 source bars without assuming a venue's day/week timezone.
  const from = to - 299 * step;
  if (from < 1_000_000_000_000) return [];
  const external = market === 'market' && reference;
  const tradFi = market === 'swap' && isReferenceInstrument(pair);
  const payload = await read(market, tradFi ? 'reference/history' : 'history', pair, signal, { ...(external ? spotReference : {}), resolution: source, from: String(from), to: String(to) });
  const envelope = object(payload);
  const sourceTag = tradFi ? 'htx-perpetual' : external ? 'htx-spot' : null;
  const data = !sourceTag ? payload : envelope?.source === sourceTag ? envelope.bars : null;
  if (Array.isArray(data) && data.length === 0) return [];
  const rows = readBars(data);
  if (!rows) throw new Error(market === 'market' ? 'Spot history unavailable' : 'Futures history unavailable');
  const inRange = rows.filter(bar => bar[0] >= from && bar[0] <= to);
  if (count === 1 || !inRange.length) return inRange;
  // Spot local stores closing times. Align calendar groups to the actual source grid.
  const origin = source === '1W' ? 4 * DAY_MS : 0;
  const first = inRange[0][0];
  const anchor = origin + ((first - origin) % step + step) % step;
  return local ? aggregateBars(inRange.map(([time, ...ohlc]) => [time - step, ...ohlc]), step, count, to - step, anchor)
      .map(([time, ...ohlc]): SpotBar => [time + span, ...ohlc]).filter(bar => bar[0] <= to)
    : aggregateBars(inRange, step, count, to, anchor).filter(bar => market !== 'swap' || bar[0] + span <= (before ?? to));
}

function poll(delay: number, refresh: (signal: AbortSignal) => Promise<void>): () => void {
  let stopped = false;
  let controller: AbortController;
  let next: ReturnType<typeof setTimeout>;
  let deadline: ReturnType<typeof setTimeout>;
  async function tick() {
    controller = new AbortController();
    deadline = setTimeout(() => controller.abort(new DOMException('Market request timed out', 'TimeoutError')), 8_000);
    try {
      await refresh(controller.signal);
    } finally {
      clearTimeout(deadline);
      if (!stopped) next = setTimeout(tick, delay);
    }
  }
  void tick();
  return () => {
    stopped = true;
    clearTimeout(next);
    clearTimeout(deadline);
    controller.abort();
  };
}

const quoteAges = { book: 60_000, stats: 90_000, mark: 180_000, window24h: 600_000 };
const quoteFresh = (time: number, age: number, now: number) => isTimestamp(time) && time > now - age && time <= now + 5_000;
const positivePrice = (n: number) => Number.isFinite(n) && n > 0;

type TradFiQuote = {
  book?: { time: number; bid?: number; ask?: number };
  mark?: { time: number; price: number };
  stats?: { time: number; last: number; turnover24h?: number };
  window24h?: { time: number; change: number; low: number; high: number };
};

export function readTradFiQuote(value: unknown, symbol: string, now: number): TradFiQuote {
  const raw = object(value);
  if (!isReferenceInstrument(symbol) || raw?.source !== 'htx-perpetual' || raw.symbol !== symbol) return {};
  const quote: TradFiQuote = {};
  const book = object(raw.book), mark = object(raw.mark), stats = object(raw.stats), window24h = object(raw.window24h);
  const bookTime = decimal(book?.time), markTime = decimal(mark?.time), statsTime = decimal(stats?.time), windowEnd = decimal(window24h?.time);
  const bid = decimal(book?.bid), ask = decimal(book?.ask), price = decimal(mark?.price);
  if (quoteFresh(bookTime, quoteAges.book, now) && (!positivePrice(ask) || !positivePrice(bid) || bid < ask)) {
    quote.book = { time: bookTime, bid: positivePrice(bid) ? bid : undefined, ask: positivePrice(ask) ? ask : undefined };
  }
  if (quoteFresh(markTime, quoteAges.mark, now) && positivePrice(price)) quote.mark = { time: markTime, price };
  const last = decimal(stats?.last), turnover24h = decimal(stats?.turnover24h);
  if (quoteFresh(statsTime, quoteAges.stats, now) && positivePrice(last)) {
    quote.stats = { time: statsTime, last, turnover24h: Number.isFinite(turnover24h) && turnover24h >= 0 ? turnover24h : undefined };
  }
  const low = decimal(window24h?.low), high = decimal(window24h?.high), change = decimal(window24h?.change);
  if (quoteFresh(windowEnd, quoteAges.window24h, now) && positivePrice(low) && positivePrice(high) && low <= high && Number.isFinite(change) && change >= -1) {
    quote.window24h = { time: windowEnd, low, high, change };
  }
  return quote;
}

function freshQuote(quote: TradFiQuote, now: number): TradFiQuote {
  return {
    book: quote.book && quoteFresh(quote.book.time, quoteAges.book, now) ? quote.book : undefined,
    mark: quote.mark && quoteFresh(quote.mark.time, quoteAges.mark, now) ? quote.mark : undefined,
    stats: quote.stats && quoteFresh(quote.stats.time, quoteAges.stats, now) ? quote.stats : undefined,
    window24h: quote.window24h && quoteFresh(quote.window24h.time, quoteAges.window24h, now) ? quote.window24h : undefined,
  };
}

export function useTradFiQuote(symbol: string | null): TradFiQuote {
  const [state, setState] = useState({ key: { symbol }, quote: {} as TradFiQuote });
  // Each visit gets a new key, even when returning to the same symbol.
  const key = state.key;
  if (key.symbol !== symbol) setState({ key: { symbol }, quote: {} });
  useEffect(() => {
    const { symbol } = key;
    if (!symbol || !isReferenceInstrument(symbol)) return;
    let stopped = false;
    let quote: TradFiQuote = {};
    let expires: ReturnType<typeof setTimeout>;
    const publish = () => {
      if (stopped) return;
      const now = Date.now();
      const snapshot = freshQuote(quote, now);
      quote = snapshot;
      setState(previous => previous.key === key ? { key, quote: snapshot } : previous);
      clearTimeout(expires);
      const deadline = Math.min((quote.book?.time ?? Infinity) + quoteAges.book,
        (quote.stats?.time ?? Infinity) + quoteAges.stats, (quote.mark?.time ?? Infinity) + quoteAges.mark,
        (quote.window24h?.time ?? Infinity) + quoteAges.window24h);
      if (Number.isFinite(deadline)) expires = setTimeout(publish, Math.max(1, deadline - now));
    };
    const stop = poll(4_000, async signal => {
      if (document.visibilityState === 'hidden') return;
      const raw = await read('swap', 'reference/quote', symbol, signal);
      if (stopped || signal.aborted) return;
      const next = readTradFiQuote(raw, symbol, Date.now());
      quote = {
        book: next.book && next.book.time >= (quote.book?.time ?? 0) ? next.book : quote.book,
        stats: next.stats && next.stats.time >= (quote.stats?.time ?? 0) ? next.stats : quote.stats,
        mark: next.mark && next.mark.time >= (quote.mark?.time ?? 0) ? next.mark : quote.mark,
        window24h: next.window24h && next.window24h.time >= (quote.window24h?.time ?? 0) ? next.window24h : quote.window24h,
      };
      publish();
    });
    return () => { stopped = true; stop(); clearTimeout(expires); };
  }, [key]);
  return key.symbol === symbol ? freshQuote(state.quote, Date.now()) : {};
}

export function useSpotFeed(symbol: string | null, resolution: string, reference = false): SpotFeed {
  return useTradeFeed(symbol, resolution, 'market', reference);
}

export function useTradeFeed(symbol: string | null, resolution: string, market: Market, reference = false, view: 'all' | 'candles' | 'depth' = 'all'): SpotFeed {
  const pair = readPair(symbol);
  const external = market === 'market' && reference;
  // ponytail: only the confirmed 1min stream; higher intervals use source candles from REST.
  // The isolated TradFi reference has no matcher WebSocket; keep its candles on the same REST source.
  const realtime = !external && !(market === 'swap' && pair && isReferenceInstrument(pair)) && resolution === '1';
  const [chart, setChart] = useState({ key: { pair, resolution, market, realtime, external, view }, bars: EMPTY_FEED.bars, historyStatus: EMPTY_FEED.historyStatus });
  const [snapshot, setSnapshot] = useState({ key: { pair, market, external, view }, book: EMPTY_FEED.book, trades: EMPTY_FEED.trades });
  const samePair = snapshot.key.pair === pair && snapshot.key.market === market && snapshot.key.external === external && snapshot.key.view === view;
  const sameChart = chart.key.pair === pair && chart.key.resolution === resolution && chart.key.market === market && chart.key.realtime === realtime && chart.key.external === external && chart.key.view === view;
  if (!samePair) setSnapshot({ key: { pair, market, external, view }, book: null, trades: EMPTY_FEED.trades });
  if (!sameChart) setChart({ key: { pair, resolution, market, realtime, external, view }, bars: EMPTY_FEED.bars, historyStatus: EMPTY_FEED.historyStatus });

  // Key identity excludes old responses even when switching away and back to the same pair.
  const chartKey = chart.key;
  const snapshotKey = snapshot.key;
  useEffect(() => {
    const { pair, resolution, market, realtime, external, view } = chartKey;
    if (!pair || view === 'depth') return;
    const stopPoll = poll(external ? 5_000 : 15_000, async signal => {
      if (external && document.visibilityState === 'hidden') return;
      const bars = await loadSpotHistory(pair, resolution, signal, undefined, market, external).catch(() => null);
      if (signal.aborted && signal.reason?.name !== 'TimeoutError') return;
      setChart(previous => {
        if (previous.key !== chartKey) return previous;
        if (signal.aborted || !bars?.length) {
          const historyStatus = !signal.aborted && bars && !previous.bars.length ? 'empty' : 'error';
          return previous.historyStatus === historyStatus ? previous : { ...previous, historyStatus };
        }
        const tail = previous.bars[previous.bars.length - 1];
        const seed = bars[bars.length - 1];
        const next = { ...previous, bars, historyStatus: 'ready' as const };
        if (!tail || seed[0] > tail[0]) return next;
        if (!realtime) return seed[0] === tail[0] ? next : previous;
        const previousSeed = previous.bars.find(bar => bar[0] === seed[0]);
        const merged = previous.bars.filter(bar => bar[0] > seed[0]);
        return { ...next, bars: [...bars.slice(0, -1), newestBar(seed, previousSeed ?? seed), ...merged].slice(-300) };
      });
    });
    const unsubscribe = realtime ? subscribePublic(market, 'kline', value => {
      const bar = readKline(value, market, pair);
      if (!bar || bar[0] > Date.now()) return;
      setChart(previous => {
        const tail = previous.bars[previous.bars.length - 1];
        if (previous.key !== chartKey || newestBar(tail, bar) !== bar) return previous;
        const prefix = tail?.[0] === bar[0] ? previous.bars.slice(0, -1) : previous.bars.slice(-299);
        return { ...previous, bars: [...prefix, bar], historyStatus: 'ready' };
      });
    }, pair) : undefined;
    return () => { unsubscribe?.(); stopPoll(); };
  }, [chartKey]);

  useEffect(() => {
    const { pair, market, external, view } = snapshotKey;
    if (!pair || view === 'candles') return;
    if (external) {
      let expires: ReturnType<typeof setTimeout>;
      let seen = 0;
      const stop = poll(1_000, async signal => {
        if (document.visibilityState === 'hidden') return;
        const data = object(await read(market, 'htx-spot', pair, signal));
        if (signal.aborted) return;
        const time = decimal(data?.bookTime);
        const age = Date.now() - time;
        if (data?.source !== 'htx-spot' || !isTimestamp(time) || time < seen || age < -5000 || age > referenceTapeTtl) return;
        const book = readBook(data.book);
        const trades = readTrades(data.trades, 20);
        if (!book || !trades) return;
        seen = time;
        clearTimeout(expires);
        setSnapshot(previous => previous.key === snapshotKey ? { ...previous, book, trades } : previous);
        expires = setTimeout(() => setSnapshot(previous => previous.key === snapshotKey
          ? { ...previous, book: null, trades: EMPTY_FEED.trades } : previous), referenceTapeTtl - age);
      });
      return () => { stop(); clearTimeout(expires); };
    }
    const liveSides = { bid: 0, ask: 0 };
    let pendingTrades: SpotTrade[] = [];
    const stopPoll = poll(5_000, async signal => {
      const { bid, ask } = liveSides;
      pendingTrades = [];
      await Promise.all([
        read(market, 'exchange-plate-mini', pair, signal).then(value => {
          const book = readBook(value, pair);
          if (signal.aborted || !book) return;
          const keepBid = bid !== liveSides.bid;
          const keepAsk = ask !== liveSides.ask;
          setSnapshot(previous => previous.key === snapshotKey ? { ...previous, book: market === 'market' ? book : {
            bid: keepBid ? previous.book?.bid ?? book.bid : book.bid,
            ask: keepAsk ? previous.book?.ask ?? book.ask : book.ask,
          } } : previous);
        }),
        view !== 'depth' && read(market, 'latest-trade', pair, signal, { size: market === 'market' ? '20' : '50' }).then(value => {
          // Swap's 50-trade buffer can temporarily return 51 rows.
          const trades = readTrades(value, market === 'market' ? 20 : 51, pair);
          if (signal.aborted || !trades) return;
          const newer = pendingTrades;
          setSnapshot(previous => previous.key === snapshotKey ? { ...previous, trades: mergeTrades(newer, trades) } : previous);
        }),
      ]);
    });
    // ponytail: read Spot depth from the matcher. Re-enable push only with authoritative sequenced plates.
    const stopPlate = market === 'swap' ? subscribePublic(market, 'trade-plate', value => {
      const plate = readPlate(value, pair);
      if (!plate) return;
      const [side, levels] = plate;
      liveSides[side]++;
      setSnapshot(previous => previous.key === snapshotKey ? {
        ...previous, book: { ...(previous.book ?? EMPTY_BOOK), [side]: levels },
      } : previous);
    }, pair) : undefined;
    const stopTrades = view !== 'depth' ? subscribePublic(market, 'trade', value => {
      const trades = readTrades(Array.isArray(value) ? value : [value], 100, pair);
      if (!trades?.length) return;
      pendingTrades = mergeTrades(trades, pendingTrades);
      setSnapshot(previous => previous.key === snapshotKey ? { ...previous, trades: mergeTrades(trades, previous.trades) } : previous);
    }, pair) : undefined;
    return () => { stopPlate?.(); stopTrades?.(); stopPoll(); };
  }, [snapshotKey]);

  return {
    bars: sameChart ? chart.bars : EMPTY_FEED.bars,
    historyStatus: sameChart ? chart.historyStatus : EMPTY_FEED.historyStatus,
    book: samePair ? snapshot.book : null,
    trades: samePair ? snapshot.trades : EMPTY_FEED.trades,
  };
}
