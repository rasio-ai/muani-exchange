import type { SpotOrder, Wallet } from './api';

export function spotQuantity(value: unknown): number | null {
  if (typeof value === 'string' && /^\d+(?:\.\d+)?(?:e[+-]?\d+)?$/i.test(value)) value = Number(value);
  return typeof value === 'number' && Number.isFinite(value) && value >= 0 ? value : null;
}

export function spotOrderAmounts(order: SpotOrder) {
  const [asset, quote] = order.symbol.split('/');
  const byQuote = order.type === 'MARKET_PRICE' && order.direction === 'BUY';
  return { asset, quote, unit: byQuote ? quote : asset, requested: spotQuantity(order.amount), filled: spotQuantity(byQuote ? order.turnover : order.tradedAmount) };
}

export function spotWalletAmounts(wallet: Wallet, prices: Record<string, { close: number }> | undefined, fx: number | null | undefined) {
  const available = spotQuantity(wallet.balance), locked = spotQuantity(wallet.frozenBalance);
  const total = available === null || locked === null ? null : spotQuantity(available + locked);
  if (total === null || total === 0 || wallet.unit === 'IDR') return { available, locked, total, idr: total };
  const direct = spotQuantity(prices?.[`${wallet.unit}/IDR`]?.close);
  const usdtIdr = spotQuantity(prices?.['USDT/IDR']?.close) || spotQuantity(fx);
  const unitUsdt = wallet.unit === 'USDT' ? 1 : spotQuantity(prices?.[`${wallet.unit}/USDT`]?.close);
  const rate = direct || (unitUsdt && usdtIdr ? unitUsdt * usdtIdr : null);
  return { available, locked, total, idr: rate ? spotQuantity(rate * total) : null };
}
