const normalize = (value: string) => value.toUpperCase().replace(/[\s/_-]+/g, '');

export type ReferenceTab = 'forex' | 'commodities';

// ponytail: legacy Swap aliases for discovery only. Use server-owned instrument specs before enabling orders.
const referenceInstruments: Readonly<Record<string, { tab: ReferenceTab; pair: string; aliases: string[] }>> = {
  'EUR/USDT': { tab: 'forex', pair: 'EUR/USD', aliases: ['EURO', 'EURUSDUSDT'] },
  'GBP/USDT': { tab: 'forex', pair: 'GBP/USD', aliases: ['POUND', 'STERLING', 'GBPUSDUSDT'] },
  'JPY/USDT': { tab: 'forex', pair: 'USD/JPY', aliases: ['YEN', 'USDJPYUSDT'] },
  'XAU/USDT': { tab: 'commodities', pair: 'XAU/USDT', aliases: ['EMAS', 'GOLD', 'XAUUSD'] },
  'XAG/USDT': { tab: 'commodities', pair: 'XAG/USDT', aliases: ['PERAK', 'SILVER', 'XAGUSD'] },
};

export const isReferenceInstrument = (symbol: string) => Object.hasOwn(referenceInstruments, symbol);
export const referencePair = (symbol: string) => isReferenceInstrument(symbol) ? referenceInstruments[symbol].pair : undefined;
export const referenceHref = (symbol: string) => `/pro/id/tradfi/XAUUSD${symbol === 'XAU/USDT' ? '' : `?symbol=${encodeURIComponent(symbol)}`}`;

export function referenceMarkets(symbols: string[], tab: ReferenceTab | null, query: string) {
  const needle = normalize(query);
  if (!tab && !needle) return [];
  return symbols.flatMap(symbol => {
    const instrument = isReferenceInstrument(symbol) ? referenceInstruments[symbol] : null;
    return instrument && (!tab || instrument.tab === tab) && (normalize(instrument.pair).includes(needle) || normalize(symbol) === needle ||
      instrument.aliases.includes(needle))
      ? [{ symbol, pair: instrument.pair, tab: instrument.tab }] : [];
  });
}

export const HOUR_MS = 3_600_000;

// The shared sparkline spaces points equally. Do not bridge gaps or use empty candles.
export function referenceHourlyCloses(bars: readonly (readonly number[])[], end: number) {
  const start = end - 24 * HOUR_MS;
  return bars.length === 24 && bars.every((bar, i) => bar[0] === start + i * HOUR_MS &&
    Number.isFinite(bar[4]) && bar[4] > 0 && Number.isFinite(bar[5]) && bar[5] > 0)
    ? bars.map(bar => bar[4]) : undefined;
}

// Spot and crypto Futures discovery require a price; trading routes use the full catalogue.
export function pricedMarkets(symbols: string[], quotes: Record<string, { close: number }>) {
  return symbols.filter(symbol => Number.isFinite(quotes[symbol]?.close) && quotes[symbol].close > 0);
}

export function searchMarkets(query: string, spot: string[], futures: string[]) {
  const needle = normalize(query);
  if (!needle) return [];
  const spotListings = new Set(spot);
  return [
    ...spot.flatMap(symbol => {
      const idr = symbol.replace(/\/USDT$/, '/IDR');
      return [
        ...(idr !== symbol && !spotListings.has(idr) ? [{ symbol, isFutures: false, showIdr: true, label: idr }] : []),
        { symbol, isFutures: false, showIdr: false, label: symbol },
      ];
    }),
    ...futures.map(symbol => ({ symbol, isFutures: true, showIdr: false, label: symbol })),
  ].filter(row => normalize(row.label).includes(needle));
}
