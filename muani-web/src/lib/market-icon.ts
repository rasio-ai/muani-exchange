import icons from './market-icons.json';

const keys = new Set(icons);
const aliases: Record<string, string> = { EUR: 'EURUSD', GBP: 'GBPUSD' };

export function marketIcon(symbol: string) {
  const base = symbol.trim().toUpperCase().split('/')[0];
  if (!/^[A-Z0-9]+$/.test(base)) return '/assets/market-coins/generic.svg';
  if (base === 'USDT') return '/assets/market-coins/usdt.svg';
  const code = `${Object.hasOwn(aliases, base) ? aliases[base] : base}USDT`;
  for (const ext of ['webp', 'png']) {
    const file = `${code}.${ext}`;
    if (keys.has(file)) return `/assets/market-icons/${file}`;
  }
  return base === 'JPY' ? '/assets/market-icons/USDJPY.svg' : '/assets/market-coins/generic.svg';
}
