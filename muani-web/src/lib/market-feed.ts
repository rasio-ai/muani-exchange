'use client';

import { useCallback, useEffect, useRef, useState } from 'react';
import { readPair, subscribePublic } from './public-market-ws';
import { readFuturesSpec, type FuturesSpec } from './futures';
import { loadSwapReplayCandles } from './spot-feed';
import { HOUR_MS, isReferenceInstrument, referenceHourlyCloses } from './market-search';

export type MarketQuote = {
  close: number;
  /** Fractional change: 0.01 means 1%. */
  chg: number;
  high: number;
  low: number;
  volume: number;
  turnover: number;
  trend?: number[];
  markTime?: number;
  markPrice?: number;
};

type Quotes = Record<string, MarketQuote>;
export type TradePairQuote = { symbol: string; price: string; change: string; volume: string; indicative?: boolean };
const idr = new Intl.NumberFormat('id-ID', { maximumFractionDigits: 0 });
const idrSmall = new Intl.NumberFormat('id-ID', { maximumFractionDigits: 6 });
const spotPercent = new Intl.NumberFormat('id-ID', { style: 'percent', signDisplay: 'exceptZero', minimumFractionDigits: 2, maximumFractionDigits: 2 });

export function formatSpotIdr(value: number | undefined, fx: number | null) {
  const converted = value === undefined || fx === null ? NaN : value * fx;
  return Number.isFinite(converted) && converted > 0 ? (converted < 1 ? idrSmall : idr).format(converted) : '—';
}

export const spot24hChange = (quote?: MarketQuote) => quote && quote.low > 0 && quote.high >= quote.low ? quote.chg : undefined;
export const formatSpotChange = (change?: number) => change === undefined ? '—' : spotPercent.format(change);

export function spotDisplayPairs(symbols: string[], local: Quotes, reference: Quotes, fx: number | null): TradePairQuote[] {
  return symbols.map(symbol => {
    const quote = reference[symbol] ?? local[symbol];
    return { symbol, price: formatSpotIdr(quote?.close, fx), change: formatSpotChange(spot24hChange(quote)),
      volume: formatSpotIdr(quote?.turnover, fx), indicative: Boolean(reference[symbol]) };
  });
}
export type CatalogStatus = 'loading' | 'ready' | 'unavailable';
type MarketFeed = {
  spot: Quotes; futures: Quotes; fx: number | null; currentFx: number | null;
  spotValuation: { quotes: Quotes; fx: number | null };
  spotSymbols: string[]; futuresSymbols: string[];
  spotCatalogStatus: CatalogStatus; futuresCatalogStatus: CatalogStatus;
  leverage: Record<string, number>; leverageOptions: Record<string, number[]>; futuresPriceScales: Record<string, number>;
  futuresSpecs: Record<string, FuturesSpec>;
  futuresTrading: Record<string, boolean>;
  spotTrading: Record<string, boolean>;
};

const emptyFeed: MarketFeed = {
  spot: {}, futures: {}, fx: null, currentFx: null, spotValuation: { quotes: {}, fx: null }, spotSymbols: [], futuresSymbols: [],
  spotCatalogStatus: 'loading', futuresCatalogStatus: 'loading', leverage: {}, leverageOptions: {}, futuresPriceScales: {}, futuresSpecs: {}, futuresTrading: {}, spotTrading: {},
};

function object(value: unknown): Record<string, unknown> | null {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
    ? value as Record<string, unknown>
    : null;
}

function decimal(value: unknown): number | null {
  const number = typeof value === 'number'
    ? value
    : typeof value === 'string' && /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(value)
      ? Number(value)
      : NaN;
  return Number.isFinite(number) ? number : null;
}

function readSymbols(payload: unknown, previous: string[]): string[] | null {
  if (!Array.isArray(payload)) return null;
  // The backend already orders visible listings by sort.
  const symbols = new Set<string>();
  for (const entry of payload) {
    const symbol = readPair(object(entry)?.symbol);
    if (symbol) symbols.add(symbol);
  }
  // An explicit empty array is valid; a list with no recognizable rows is not.
  if (payload.length > 0 && symbols.size === 0) return null;
  const next = [...symbols];
  return next.length === previous.length && next.every((symbol, index) => symbol === previous[index])
    ? previous
    : next;
}

function readContractFields<T>(payload: unknown, previous: Record<string, T>, pick: (row: Record<string, unknown>) => T | null) {
  if (!Array.isArray(payload)) return previous;
  const result: Record<string, T> = {};
  for (const item of payload) {
    const row = object(item);
    if (!row) continue;
    const symbol = readPair(row.symbol);
    if (!symbol) continue;
    const value = pick(row);
    if (value !== null) result[symbol] = value;
  }
  return Object.keys(result).length === Object.keys(previous).length && Object.entries(result).every(([key, value]) => JSON.stringify(previous[key]) === JSON.stringify(value))
    ? previous : result;
}

function readQuote(payload: unknown): [string, MarketQuote] | null {
  const row = object(payload);
  const symbol = readPair(row?.symbol);
  const close = decimal(row?.close);
  const chg = decimal(row?.chg);
  const high = decimal(row?.high);
  const low = decimal(row?.low);
  const volume = decimal(row?.volume);
  const turnover = decimal(row?.turnover);
  if (!symbol || close === null || close <= 0 || chg === null ||
      high === null || high < 0 || low === null || low < 0 ||
      volume === null || volume < 0 || turnover === null || turnover < 0) return null;
  const quote: MarketQuote = { close, chg, high, low, volume, turnover };
  const trend = Array.isArray(row?.trend) ? row.trend.map(decimal) : undefined;
  if (trend?.every((point): point is number => point !== null && point > 0)) quote.trend = trend;
  const markTime = decimal(row?.markTime);
  if (markTime !== null && Number.isSafeInteger(markTime) && markTime > 0) {
    quote.markTime = markTime;
    const markPrice = decimal(row?.markPrice);
    if (markPrice !== null && markPrice > 0) quote.markPrice = markPrice;
  }
  return [symbol, quote];
}

function keepNewerMark(quote: MarketQuote, previous?: MarketQuote): MarketQuote {
  return previous?.markTime && previous.markTime > (quote.markTime ?? 0)
    ? { ...quote, markTime: previous.markTime, markPrice: previous.markPrice }
    : quote;
}

export function readIndicativeSpot(payload: unknown): Record<string, MarketQuote & { exchangeable: boolean }> {
  const result: Record<string, MarketQuote & { exchangeable: boolean }> = {};
  if (Array.isArray(payload)) for (const entry of payload) {
    const raw = object(entry);
    if (raw?.source !== 'HTX' || typeof raw.exchangeable !== 'boolean') continue;
    const parsed = readQuote(raw);
    if (parsed) result[parsed[0]] = { ...parsed[1], exchangeable: raw.exchangeable };
  }
  return result;
}

// Display-only reference. Never merge into the quotes consumed by execution or account views.
export function useIndicativeSpot() {
  const [reference, setReference] = useState<ReturnType<typeof readIndicativeSpot>>({});
  useEffect(() => {
    const abort = new AbortController();
    let timer: ReturnType<typeof setTimeout>;
    async function refresh() {
      let next: ReturnType<typeof readIndicativeSpot> = {};
      try {
        const response = await fetch('/market/indicative-spot', { cache: 'no-store', credentials: 'omit', redirect: 'error',
          signal: AbortSignal.any([abort.signal, AbortSignal.timeout(5000)]) });
        if (response.ok) next = readIndicativeSpot(await response.json());
      } catch { /* No reference data; never substitute fabricated 24h stats. */ }
      if (!abort.signal.aborted) {
        setReference(next);
        timer = setTimeout(refresh, 15_000);
      }
    }
    void refresh();
    return () => { abort.abort(); clearTimeout(timer); };
  }, []);
  return reference;
}

export function readQuoteSnapshot(payload: unknown, previous: Quotes): Quotes {
  if (!Array.isArray(payload) || payload.length === 0) return previous;
  const quotes: Quotes = {};
  let partial = false;
  for (const entry of payload) {
    const row = readQuote(entry);
    if (!row) { partial = true; continue; }
    const [symbol, quote] = row;
    quotes[symbol] = quote.markTime === undefined ? quote : keepNewerMark(quote, previous[symbol]);
  }
  if (Object.keys(quotes).length === 0) return previous;
  // An uninitialized thumb (zero close) or malformed row must not erase a prior quote.
  return partial ? { ...previous, ...quotes } : quotes;
}

function mergeLiveQuotes(body: unknown, previous: Quotes, newer: ReadonlyMap<string, MarketQuote>, listed: string[]): Quotes {
  const snapshot = readQuoteSnapshot(body, previous);
  let quotes = snapshot;
  for (const [symbol, quote] of newer) {
    if (!listed.includes(symbol)) continue;
    const seed = snapshot[symbol];
    if (quotes === snapshot) quotes = { ...snapshot };
    quotes[symbol] = keepNewerMark({ ...quote, trend: quote.trend ?? seed?.trend ?? previous[symbol]?.trend }, seed?.markTime ? seed : previous[symbol]);
  }
  return quotes;
}

export function readIdrRate(payload: unknown): number | null {
  const envelope = object(payload);
  if (envelope?.code !== 0) return null;
  const buy = decimal(object(envelope.data)?.buy);
  return buy !== null && buy > 0 ? buy : null;
}

async function read(path: string, signal: AbortSignal): Promise<unknown> {
  try {
    const response = await fetch(`/${path}`, {
      signal,
      cache: 'no-store',
      redirect: 'error',
      credentials: 'omit',
    });
    return response.ok ? await response.json() : null;
  } catch {
    return null;
  }
}

export function useReferenceTrends(listed: string[], active: boolean) {
  const [snapshot, setSnapshot] = useState<{ end: number; trends: Record<string, number[]> }>();
  const end = Math.floor(Date.now() / HOUR_MS) * HOUR_MS;
  useEffect(() => {
    if (!active) return;
    const symbols = listed.filter(isReferenceInstrument);
    if (!symbols.length) return;
    const abort = new AbortController();
    let timer: ReturnType<typeof setTimeout>;
    // ponytail: five known listings only; use a batch endpoint if this catalogue grows.
    async function refresh() {
      const signal = AbortSignal.any([abort.signal, AbortSignal.timeout(5_000)]);
      const rows = await Promise.all(symbols.map(async symbol => {
        const bars = await loadSwapReplayCandles(symbol, '60', end - 24 * HOUR_MS, end, signal).catch(() => []);
        return [symbol, referenceHourlyCloses(bars, end)] as const;
      }));
      if (abort.signal.aborted) return;
      setSnapshot({ end, trends: Object.fromEntries(rows) });
      // Hourly storage can lag the boundary. Retry incomplete series, not every tick.
      const remaining = end + HOUR_MS - Date.now();
      if (rows.some(([, trend]) => !trend) && remaining > 60_000) {
        timer = setTimeout(() => void refresh(), 60_000);
      } else {
        timer = setTimeout(() => setSnapshot(undefined), Math.max(0, remaining));
      }
    }
    void refresh();
    return () => { abort.abort(); clearTimeout(timer); };
  }, [listed, active, end]);
  return snapshot?.end === end ? snapshot.trends : undefined;
}

export function useMarketFeed(forValuation = false): MarketFeed & { retryMarkets: () => Promise<void> } {
  const [feed, setFeed] = useState(emptyFeed);
  const retry = useRef<(() => Promise<void>) | null>(null);
  const retryMarkets = useCallback(() => retry.current?.() ?? Promise.resolve(), []);

  useEffect(() => {
    let stopped = false;
    let request: AbortController;
    let nextPoll: ReturnType<typeof setTimeout> | undefined;
    let deadline: ReturnType<typeof setTimeout>;
    let active: Promise<void> | undefined;
    let inFlight: Record<'spot' | 'futures', Map<string, MarketQuote>> | undefined;

    function updateQuote(key: 'spot' | 'futures', body: unknown) {
      const row = readQuote(body);
      if (!row || stopped) return;
      const [symbol, quote] = row;
      const pending = inFlight?.[key];
      if (pending && (pending.has(symbol) || pending.size < 1024)) pending.set(symbol, keepNewerMark(quote, pending.get(symbol)));
      const catalog = key === 'spot' ? 'spotSymbols' : 'futuresSymbols';
      setFeed(previous => {
        if (!previous[catalog].includes(symbol)) return previous;
        const seed = previous[key][symbol];
        const next = keepNewerMark({ ...quote, trend: quote.trend ?? seed?.trend }, seed);
        return { ...previous, [key]: { ...previous[key], [symbol]: next } };
      });
    }

    // ponytail: keep existing REST cadence for catalog, trend and fallback; slow it only with a liveness signal.
    async function refresh() {
      const newer = { spot: new Map<string, MarketQuote>(), futures: new Map<string, MarketQuote>() };
      inFlight = newer;
      const controller = new AbortController();
      request = controller;
      deadline = setTimeout(() => controller.abort(), 8_000);
      const signal = controller.signal;
      const exchangeable = (row: Record<string, unknown>) => row.exchangeable === undefined ? null : decimal(row.exchangeable) === 1;
      // Spot sparklines use HTX's reference feed. Local wallet valuation only needs the fast thumb, not Mongo history.
      const spot = read('market/symbol-thumb', signal).then(body => {
        if (!stopped) {
          const ticks = new Map(newer.spot);
          setFeed(previous => {
            const spot = mergeLiveQuotes(body, previous.spot, ticks, previous.spotSymbols);
            return spot === previous.spot ? previous : { ...previous, spot };
          });
        }
        return body;
      });
      const futures = read('swap/symbol-thumb', signal).then(body => {
        if (!stopped) {
          const ticks = new Map(newer.futures);
          setFeed(previous => {
            const futures = mergeLiveQuotes(body, previous.futures, ticks, previous.futuresSymbols);
            return futures === previous.futures ? previous : { ...previous, futures };
          });
        }
      });
      const fx = read('market/ctc-usdt', signal).then(readIdrRate).then(currentFx => {
        if (!stopped) setFeed(previous => previous.currentFx === currentFx ? previous : { ...previous, currentFx, fx: currentFx ?? previous.fx });
        return currentFx;
      });
      const spotListings = read('market/symbol', signal).then(body => {
        if (stopped) return;
        const ticks = new Map(newer.spot);
        setFeed(previous => {
          const symbols = readSymbols(body, previous.spotSymbols);
          if (symbols === null) return previous.spotCatalogStatus === 'unavailable' ? previous : { ...previous, spotCatalogStatus: 'unavailable' };
          return { ...previous, spotSymbols: symbols, spotCatalogStatus: 'ready',
            spotTrading: readContractFields(body, previous.spotTrading, exchangeable),
            spot: mergeLiveQuotes(null, previous.spot, ticks, symbols) };
        });
      });
      const futuresListings = read('swap/symbol', signal).then(body => {
        if (stopped) return;
        const ticks = new Map(newer.futures);
        setFeed(previous => {
        const symbols = readSymbols(body, previous.futuresSymbols);
        if (symbols === null) return previous.futuresCatalogStatus === 'unavailable' ? previous : { ...previous, futuresCatalogStatus: 'unavailable' };
        const validFuturesListings = body;
        const leverage = readContractFields(validFuturesListings, previous.leverage, ({ leverage }) =>
          typeof leverage === 'string' ? Math.max(0, ...leverage.split(',').map(Number).filter(v => Number.isFinite(v) && v > 0)) || null : null);
        const leverageOptions = readContractFields(validFuturesListings, previous.leverageOptions, ({ leverage, leverageType }) => {
          if (typeof leverage !== 'string') return null;
          const levels = leverage.split(',').map(Number);
          if (!levels.every(v => Number.isSafeInteger(v) && v > 0)) return null;
          if (leverageType === 1) return [...new Set(levels)].sort((a, b) => a - b);
          return levels.length === 2 && levels[1] >= levels[0] && levels[1] - levels[0] <= 500
            ? Array.from({ length: levels[1] - levels[0] + 1 }, (_, i) => levels[0] + i) : null;
        });
        const futuresPriceScales = readContractFields(validFuturesListings, previous.futuresPriceScales, ({ baseCoinScale }) => {
          const scale = decimal(baseCoinScale);
          return scale !== null && Number.isInteger(scale) && scale >= 0 && scale <= 20 ? scale : null;
        });
        const futuresSpecs = readContractFields(validFuturesListings, previous.futuresSpecs, readFuturesSpec);
        const futuresTrading = readContractFields(validFuturesListings, previous.futuresTrading, exchangeable);
        return { ...previous, futuresSymbols: symbols, futuresCatalogStatus: 'ready', leverage, leverageOptions,
          futuresPriceScales, futuresSpecs, futuresTrading,
          futures: mergeLiveQuotes(null, previous.futures, ticks, symbols) };
        });
      });
      try {
        const [spotBody, latestFx] = await Promise.all([spot, fx, futures, spotListings, futuresListings]);
        // Wallet valuation continues to use local quotes and the rate from the same request cycle.
        if (!stopped && forValuation) setFeed(previous => ({ ...previous,
          spotValuation: { quotes: readQuoteSnapshot(spotBody, {}), fx: latestFx } }));
      } finally {
        clearTimeout(deadline);
        inFlight = undefined;
      }
    }

    function poll() {
      if (active) return active;
      clearTimeout(nextPoll);
      active = refresh().finally(() => {
        active = undefined;
        if (!stopped) nextPoll = setTimeout(poll, 10_000);
      });
      return active;
    }

    retry.current = poll;
    void poll();
    // Account views also consume this REST hook; only public market/trade routes opt into the socket.
    const live = typeof window !== 'undefined' && /^\/pro\/(id|en)\/(markets|trade\/(BTC_IDR|futures)|tradfi\/XAUUSD)\/?$/.test(window.location.pathname);
    const release = live ? [
      subscribePublic('market', 'thumb', body => updateQuote('spot', body)),
      subscribePublic('swap', 'thumb', body => updateQuote('futures', body)),
    ] : [];
    return () => {
      stopped = true;
      release.forEach(unsubscribe => unsubscribe());
      retry.current = null;
      clearTimeout(nextPoll);
      clearTimeout(deadline);
      request.abort();
    };
  }, [forValuation]);

  return { ...feed, retryMarkets };
}
