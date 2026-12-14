import type { FuturesWallet } from "./api";

export type FuturesSide = "Long" | "Short";
export type FuturesMark = { markPrice?: number; markTime?: number };
export type FuturesSpec = {
  share: number; min: number; max: number; openFee: number;
  closeFee: number | null; mmr: number | null; spread: number | null; spreadType: number | null;
};
export const MAX_CONTRACTS = 2147483647;
export const MARK_STALE_MS = 30_000;
export const FUTURES_MA_PERIODS = [5, 10, 15, 30] as const;
export type FuturesPositionSnapshot = { wallets: FuturesWallet[]; revision: number; sameSession: () => boolean };
// Display only: never use this override to round prices sent to the matcher.
export const futuresDisplayDp = (symbol: string, catalogScale?: number) => symbol === "BTC/USDT" ? 1 : catalogScale ?? 2;
const summaryFormats = [1, 2].map(maximumFractionDigits => new Intl.NumberFormat("en-US", { maximumFractionDigits }));
export function futuresSummary(value: number | null | undefined, digits: 1 | 2 = 2, signed = false) {
  if (value == null || !Number.isFinite(value)) return "—";
  const threshold = 10 ** -digits;
  const format = summaryFormats[digits - 1];
  if (value > 0 && value < threshold) return `<${format.format(threshold)}`;
  if (value < 0 && value > -threshold) return `>${format.format(-threshold)}`;
  return `${signed && value > 0 ? "+" : ""}${format.format(value || 0)}`;
}
export const validContracts = (value: string) => /^[1-9]\d{0,9}$/.test(value) && Number(value) <= MAX_CONTRACTS;
export const validFuturesPrice = (value: string, shared = false) => (shared
  ? /^(?:0|[1-9]\d{0,15})(?:[.,]\d{1,8})?$/ : /^(?:0|[1-9]\d{0,17})(?:[.,]\d{1,12})?$/).test(value) && Number(value.replace(",", ".")) > 0;

export function nonnegative(value: unknown): number | null {
  const n = typeof value === "number" ? value
    : typeof value === "string" && /^\+?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(value) ? Number(value) : NaN;
  return Number.isFinite(n) && n >= 0 ? n : null;
}
const positive = (n: number | null | undefined): n is number => typeof n === "number" && Number.isFinite(n) && n > 0;

export function readFuturesSpec(row: Record<string, unknown>): FuturesSpec | null {
  const share = nonnegative(row.shareNumber), openFee = nonnegative(row.openFee);
  const lower = nonnegative(row.minShare), upper = nonnegative(row.maxShare);
  if (!positive(share) || openFee === null || lower === null || upper === null) return null;
  const min = Math.max(1, Math.ceil(lower)), max = Math.min(MAX_CONTRACTS, Math.floor(upper));
  return min <= max ? { share, min, max, openFee, closeFee: nonnegative(row.closeFee),
    mmr: nonnegative(row.maintenanceMarginRate), spread: nonnegative(row.spread), spreadType: nonnegative(row.spreadType) } : null;
}

export function freshMark(quote?: FuturesMark, now = Date.now()): number | null {
  const time = quote?.markTime;
  // Conservative UI threshold matching the default engine TTL; no last-trade fallback for margin.
  return positive(quote?.markPrice) && positive(time) && time >= now - MARK_STALE_MS && time <= now + 5_000 ? quote.markPrice : null;
}

export function positionSide(wallet: FuturesWallet, side: FuturesSide) {
  const long = side === "Long";
  const closable = nonnegative(long ? wallet.long : wallet.short), locked = nonnegative(long ? wallet.frozenLong : wallet.frozenShort);
  if (closable === null || locked === null) return null;
  const volume = closable + locked;
  const entry = nonnegative(long ? wallet.longEntry : wallet.shortEntry);
  const leverage = nonnegative(long ? wallet.longLeverage : wallet.shortLeverage);
  return { volume, closable, locked, entry: positive(entry) ? entry : null, leverage: positive(leverage) ? leverage : null,
    margin: nonnegative(long ? wallet.longMargin : wallet.shortMargin),
    tp: nonnegative(long ? wallet.longTp : wallet.shortTp), sl: nonnegative(long ? wallet.longSl : wallet.shortSl) };
}

export function futuresOpenPositionCount(wallets: readonly FuturesWallet[]): number | null {
  const symbols = new Set<string>();
  let count = 0;
  for (const wallet of wallets) {
    const symbol = wallet?.symbol;
    if (typeof symbol !== "string" || !/^[A-Z0-9]{1,24}\/USDT$/.test(symbol) || symbols.has(symbol)) return null;
    symbols.add(symbol);
    for (const side of ["Long", "Short"] as const) {
      const position = positionSide(wallet, side);
      if (!position || !Number.isFinite(position.volume)) return null;
      if (position.volume > 0) count++;
    }
  }
  return count;
}

export function futuresEntryLines(wallets: readonly FuturesWallet[], symbol: string) {
  const matching = wallets.filter(wallet => wallet?.symbol === symbol);
  if (matching.length !== 1) return [];
  return (["Long", "Short"] as const).flatMap(side => {
    const position = positionSide(matching[0], side);
    return position?.entry && Number.isFinite(position.volume) && position.volume > 0 ? [{ side, price: position.entry }] : [];
  });
}

export function fillEstimate(mark: number | null, spec: FuturesSpec | undefined, side: FuturesSide) {
  if (!positive(mark) || !spec || spec.spread === null || spec.spreadType === null) return null;
  const price = mark + (side === "Long" ? 1 : -1) * (spec.spreadType === 1 ? mark * spec.spread : spec.spread);
  return positive(price) ? price : null;
}

function decimalParts(n: number) {
  const [mantissa, exponent = "0"] = String(n).split("e");
  const [whole, fraction = ""] = mantissa.split(".");
  return [BigInt(whole + fraction), fraction.length - Number(exponent)] as const;
}

export function openingCost(volume: number, spec: FuturesSpec | undefined, mark: number | null, leverage: number | undefined) {
  if (!Number.isSafeInteger(volume) || volume < 1 || !spec || volume > spec.max || !positive(spec.share) || !positive(mark) || !positive(leverage) || !Number.isSafeInteger(leverage)) return null;
  // OrderController: truncate at 4 dp without rounding up a decimal boundary. The price is the mark, even for Limit.
  const [share, shareDp] = decimalParts(spec.share), [price, priceDp] = decimalParts(mark);
  const dp = shareDp + priceDp - 4;
  const units = BigInt(volume) * share * price;
  const margin = Number(units * 10n ** BigInt(Math.max(0, -dp)) / (BigInt(leverage) * 10n ** BigInt(Math.max(0, dp)))) / 10_000;
  const fee = margin * spec.openFee;
  const total = margin + fee;
  return Number.isFinite(total) ? { margin, fee, total } : null;
}

function spotPull(required: number, usable: number) {
  // SwapFundsService rounds a shortfall up to 8 dp. Ignore float noise from subtracting balances.
  const noise = 2 * Number.EPSILON * Math.max(required, Math.abs(usable));
  return Math.max(0, Math.ceil((required - usable - noise) * 1e8) / 1e8);
}

function usableBalance(wallet: FuturesWallet, mark: number): number | null {
  const balance = nonnegative(wallet.balance);
  if (wallet.pattern === "FIXED" || balance === null) return balance;
  const long = positionSide(wallet, "Long"), short = positionSide(wallet, "Short"), share = nonnegative(wallet.share);
  if (wallet.pattern !== "CROSSED" || !long || !short || long.margin === null) return null;
  // SwapFundsService.shortfall counts PnL on a side only while it has a free position.
  const pnl = (p: typeof long, sign: number) => !p.closable ? 0 : positive(p.entry) && positive(share) ? sign * (mark - p.entry) * p.volume * share : NaN;
  const equity = long.margin + pnl(long, 1) + pnl(short, -1);
  return Number.isFinite(equity) ? balance + Math.min(0, equity) : null;
}

export function maxOpeningVolume(wallet: FuturesWallet | undefined, spot: number | null, spec: FuturesSpec | undefined, mark: number | null, leverage: number | undefined,
  sharedAvailable?: number | null) {
  if (!wallet || !spec || !positive(mark) || !positive(leverage)) return null;
  const usable = sharedAvailable === undefined ? usableBalance(wallet, mark) : sharedAvailable;
  if (usable === null || (sharedAvailable === undefined && spot === null)) return null;
  let lo = 0, hi = spec.max;
  while (lo < hi) {
    const mid = Math.ceil((lo + hi) / 2);
    const cost = openingCost(mid, spec, mark, leverage);
    if (cost && (sharedAvailable === undefined ? spotPull(cost.total, usable) <= (spot ?? 0) : cost.total <= usable)) lo = mid;
    else hi = mid - 1;
  }
  // Do not size an opening with zero margin after truncation, even if the controller allows it.
  if (!openingCost(lo, spec, mark, leverage)?.margin) return 0;
  return lo >= spec.min ? lo : 0;
}

export function liquidationEstimate(wallet: FuturesWallet, spec: FuturesSpec | undefined, side: FuturesSide, mark: number | null, shared = false): number | null {
  if (shared) return null; // ponytail: show pooled liquidation only when a matching engine estimate is available.
  const share = nonnegative(wallet.share), me = positionSide(wallet, side);
  if (!positive(mark) || !positive(share) || !spec || !me?.volume || !me.entry || !me.leverage || me.margin === null) return null;
  const { closeFee: fee, mmr } = spec;
  if (fee === null || fee >= 1 || mmr === null || mmr >= 1) return null;
  if (wallet.pattern === "FIXED") {
    const sign = side === "Long" ? 1 : -1;
    const price = (me.entry - sign * me.margin * (1 - fee) / (me.volume * share)) / (1 - sign * mmr / me.leverage);
    return positive(price) && sign * (price - me.entry) < 0 ? price : null;
  }
  const long = positionSide(wallet, "Long"), short = positionSide(wallet, "Short");
  const balance = nonnegative(wallet.balance), frozen = nonnegative(wallet.frozenBalance);
  if (wallet.pattern !== "CROSSED" || !long?.leverage || !short?.leverage || long.margin === null || short.margin === null || balance === null || frozen === null
    || (long.volume > 0 && !long.entry) || (short.volume > 0 && !short.entry)) return null;
  const b = long.volume * share, s = short.volume * share;
  const slope = b - s, entryPnl = s * (short.entry ?? 0) - b * (long.entry ?? 0);
  const k = slope - (b + s) * fee - mmr * (b / long.leverage + s / short.leverage);
  const equity = long.margin + short.margin + balance + frozen + entryPnl;
  // Cross requires both negative aggregate PnL and a failed maintenance test. Intersect those price bands.
  if (!slope || !k) return null; // ponytail: no single directional estimate for a fully hedged or flat maintenance curve.
  const breakEven = -entryPnl / slope, maintenance = -equity / k;
  const low = Math.max(0, slope < 0 ? breakEven : 0, k < 0 ? maintenance : 0);
  const high = Math.min(slope > 0 ? breakEven : Infinity, k > 0 ? maintenance : Infinity);
  if (low >= high) return null;
  if (mark < low) return positive(low) ? low : null;
  if (mark >= high) return positive(high) ? high : null;
  // Already at risk: report the maintenance boundary if it is inside the loss band.
  return positive(maintenance) && maintenance >= low && maintenance <= high ? maintenance : null;
}

export function openingLiquidation(wallet: FuturesWallet | undefined, spec: FuturesSpec | undefined, side: FuturesSide, volume: number,
  mark: number | null, fill: number | null, leverage: number | undefined, spot: number | null, sharedAvailable?: number | null) {
  if (sharedAvailable !== undefined) return null;
  const cost = openingCost(volume, spec, mark, leverage);
  if (!wallet || !spec || volume < spec.min || !cost || !positive(fill) || !positive(mark) || !positive(leverage)) return null;
  const me = positionSide(wallet, side);
  if (!me || me.margin === null || (me.closable && !me.entry)) return null;
  const usable = usableBalance(wallet, mark), free = nonnegative(wallet.balance);
  if (usable === null || free === null) return null;
  const gap = spotPull(cost.total, usable);
  if (gap > (spot ?? 0)) return null;
  const balance = Math.max(0, free + gap - cost.total);
  const entry = Math.trunc(((me.entry ?? 0) * me.closable + volume * fill) / (me.closable + volume) * 1e8) / 1e8;
  const margin = me.margin + cost.margin;
  const projected = { ...wallet, share: spec.share, balance, ...(side === "Long"
    ? { long: me.closable + volume, longEntry: entry, longMargin: margin, longLeverage: leverage }
    : { short: me.closable + volume, shortEntry: entry, shortMargin: margin, shortLeverage: leverage }) };
  return liquidationEstimate(projected, spec, side, mark);
}

const preferenceKey = "muani-futures-preferences";
// Close, attached TP/SL, stop-loss reminder, open. Keep old three-bit choices on upgrade.
export function readFuturesPreferences() {
  try {
    const value = localStorage.getItem(preferenceKey) ?? "";
    if (/^[01]{4}$/.test(value)) return value;
    if (/^[01]{3}$/.test(value)) return value + value[0];
  } catch { /* Confirm by default. */ }
  return "1111";
}
export function saveFuturesPreferences(value: string) {
  try { localStorage.setItem(preferenceKey, value); } catch { /* Private mode. */ }
}

export type FuturesSizeUnit = "contracts" | "base" | "margin" | "notional";
const futuresSizeUnitKey = "muani-futures-size-unit";

export function readFuturesSizeUnit(): FuturesSizeUnit {
  try {
    const unit = localStorage.getItem(futuresSizeUnitKey);
    if (unit === "contracts" || unit === "base" || unit === "margin" || unit === "notional") return unit;
  } catch { /* Storage unavailable. */ }
  return "base";
}

export function saveFuturesSizeUnit(unit: FuturesSizeUnit) {
  try { localStorage.setItem(futuresSizeUnitKey, unit); } catch { /* Storage unavailable. */ }
}

// One contract is units × 10^-dp / divisor in the selected unit. Margin excludes the opening fee.
function futuresSizeFactor(unit: FuturesSizeUnit, spec: Pick<FuturesSpec, "share"> | undefined, mark: number | null, leverage: number | undefined) {
  if (unit === "contracts") return [1n, 0, 1n] as const;
  if (!positive(spec?.share)) return null;
  const [share, shareDp] = decimalParts(spec.share);
  if (unit === "base") return [share, shareDp, 1n] as const;
  if (!positive(mark)) return null;
  const [price, priceDp] = decimalParts(mark);
  if (unit === "notional") return [share * price, shareDp + priceDp, 1n] as const;
  if (!positive(leverage)) return null;
  const [lev, levDp] = decimalParts(leverage);
  return [share * price, shareDp + priceDp - levDp, lev] as const;
}

export function contractsForFuturesSize(value: string, unit: FuturesSizeUnit, spec: Pick<FuturesSpec, "share"> | undefined, mark: number | null, leverage: number | undefined): number | null {
  const input = value.trim();
  // ponytail: bound pasted decimals and exponents; expand only for arbitrary-precision input.
  const decimal = input.length <= 128 && /^(\d*)(?:[.,](\d*))?(?:e([+-]?\d{1,3}))?$/i.exec(input);
  if (!decimal) return null;
  const [, whole, fraction = "", exponent = "0"] = decimal;
  if (!whole && !fraction) return null;
  const factor = futuresSizeFactor(unit, spec, mark, leverage);
  if (!factor) return null;
  const [units, dp, divisor] = factor;
  const scale = dp + Number(exponent) - fraction.length;
  const numerator = BigInt(whole + fraction) * divisor * 10n ** BigInt(Math.max(0, scale));
  const denominator = units * 10n ** BigInt(Math.max(0, -scale));
  return numerator > BigInt(MAX_CONTRACTS) * denominator ? null : Number(numerator / denominator);
}

export function futuresSizeValue(volume: number, unit: FuturesSizeUnit, spec: Pick<FuturesSpec, "share"> | undefined, mark: number | null, leverage: number | undefined): number | null {
  if (!Number.isSafeInteger(volume) || volume < 0 || volume > MAX_CONTRACTS) return null;
  const factor = futuresSizeFactor(unit, spec, mark, leverage);
  if (!factor) return null;
  const [units, dp, divisor] = factor;
  // Divide before converting to Number so intermediate float rounding cannot shift exact decimals.
  const scaled = BigInt(volume) * units * 10n ** 40n / divisor;
  const value = Number(`${scaled}e${-dp - 40}`);
  return Number.isFinite(value) ? value : null;
}
