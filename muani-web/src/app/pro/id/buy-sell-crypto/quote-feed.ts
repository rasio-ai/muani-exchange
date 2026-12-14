export const assets = ['USDT', 'BTC'] as const;
export type Asset = typeof assets[number];
export type Mode = 'buy' | 'sell';
export type Quote = Record<Mode, number> & { fxTime: number; spotTime?: number; expiresAt: number };

const FX_TTL = 120_000;
const SPOT_TTL = 15_000;
const BTC_PAIR = 'BTC/USDT';
const record = (value: unknown): Record<string, unknown> | undefined => value && typeof value === 'object' && !Array.isArray(value)
  ? value as Record<string, unknown> : undefined;

function positive(value: unknown): number | null {
  const number = typeof value === 'string' && /^\d+(?:\.\d+)?$/.test(value) ? Number(value) : value;
  return typeof number === 'number' && number > 0 && number <= Number.MAX_SAFE_INTEGER ? number : null;
}

function freshTime(value: unknown, now: number, ttl: number): number | null {
  return typeof value === 'number' && Number.isSafeInteger(value) && value >= 1_000_000_000_000 && value < 10_000_000_000_000
    && value > now - ttl && value <= now + 5_000 ? value : null;
}

export function readQuote(asset: Asset, fxBody: unknown, spotBody: unknown, now = Date.now()): Quote | null {
  const envelope = record(fxBody);
  const fx = envelope?.code === 0 && record(envelope.data);
  if (!fx || fx.source !== 'indodax') return null;
  const fxTime = freshTime(fx.updatedAt, now, FX_TTL);
  const buy = positive(fx.buy), sell = positive(fx.sell);
  if (!fxTime || !buy || !sell || buy < sell) return null;
  const expiresAt = fxTime + FX_TTL;
  if (asset === 'USDT') return { buy, sell, fxTime, expiresAt };
  if (asset !== 'BTC') return null;

  // ponytail: only the confirmed BTC/USDT HTX snapshot. Untimestamped spot tickers are not a fallback.
  const spot = record(spotBody);
  if (spot?.source !== 'htx-spot' || (spot.symbol !== undefined && spot.symbol !== BTC_PAIR)) return null;
  const bookTime = freshTime(spot.bookTime, now, SPOT_TTL);
  if (!bookTime || !Array.isArray(spot.trades) || spot.trades.length > 20) return null;
  let spotTime = 0, price = 0;
  // Legacy HTX trade rows omit the symbol; the request is scoped to BTC/USDT.
  for (const entry of spot.trades) {
    const trade = record(entry);
    if (!trade || (trade.symbol !== undefined && trade.symbol !== BTC_PAIR)) continue;
    const time = freshTime(trade.time, now, SPOT_TTL);
    const rate = positive(trade.price);
    if (time && rate && time > spotTime) { spotTime = time; price = rate; }
  }
  const buyIdr = positive(buy * price), sellIdr = positive(sell * price);
  return buyIdr && sellIdr ? { buy: buyIdr, sell: sellIdr, fxTime, spotTime,
    expiresAt: Math.min(expiresAt, bookTime + SPOT_TTL, spotTime + SPOT_TTL) } : null;
}

export async function loadQuote(asset: Asset, signal: AbortSignal): Promise<Quote | null> {
  const request = AbortSignal.any([signal, AbortSignal.timeout(6_000)]);
  request.throwIfAborted();
  async function read(path: string): Promise<unknown> {
    const response = await fetch(path, { cache: 'no-store', credentials: 'omit', redirect: 'error', signal: request });
    if (response.status === 503) return null;
    if (!response.ok) throw new Error('Market feed unavailable');
    return response.json();
  }
  const [fx, spot] = await Promise.all([read('/market/ctc-usdt'), asset === 'BTC' && read(`/market/htx-spot?symbol=${encodeURIComponent(BTC_PAIR)}`)]);
  request.throwIfAborted();
  return readQuote(asset, fx, spot);
}

export function parseAmount(text: string, fiat: boolean, en: boolean): number | null {
  const raw = text.trim();
  if (!fiat) return /^(?:\d+|\d*[.,]\d{1,8})$/.test(raw) ? positive(Number(raw.replace(',', '.'))) : null;
  const pattern = en ? /^(?:\d+|\d{1,3}(?:,\d{3})+)$/ : /^(?:\d+|\d{1,3}(?:\.\d{3})+)$/;
  return pattern.test(raw) ? positive(Number(raw.replace(/[.,]/g, ''))) : null;
}

export function convertAmount(amount: number, rate: number, fromFiat: boolean): number | null {
  if (!positive(amount) || !positive(rate)) return null;
  return positive(fromFiat ? amount / rate : amount * rate);
}
