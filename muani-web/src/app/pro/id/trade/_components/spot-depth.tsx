"use client";

import { useState } from "react";
import { useLocale } from "../../../../components/locale";
import type { SpotBook } from "../../../../../lib/spot-feed";

const whole = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 0 });
const fraction = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 8 });
const amountFormat = new Intl.NumberFormat("id-ID", { maximumSignificantDigits: 5 });
const WIDTH = 1000;
const HEIGHT = 300;

export function depthPoints(levels: SpotBook["bid"], isBid: boolean, fx: number) {
  let total = 0;
  return levels.filter(({ price, amount }) => Number.isFinite(price * fx) && price > 0 && Number.isFinite(amount) && amount > 0)
    .sort((a, b) => isBid ? b.price - a.price : a.price - b.price)
    .map(({ price, amount }) => ({ price: price * fx, total: total += amount }));
}

export default function SpotDepth({ book, fx, base, currency = "IDR", priceScale = 2, source, amountUnit = base }: { book: SpotBook | null; fx: number | null; base: string; currency?: "IDR" | "USDT" | "USD" | "JPY"; priceScale?: number; source?: string; amountUnit?: string }) {
  const en = useLocale() === "en";
  const quotePrice = currency !== "IDR" ? new Intl.NumberFormat("en-US", { minimumFractionDigits: priceScale, maximumFractionDigits: priceScale }) : undefined;
  const priceText = (price: number) => (quotePrice ?? (price < 1 ? fraction : whole)).format(price);
  const [position, setPosition] = useState<number | null>(null);
  const haveFx = fx != null && Number.isFinite(fx) && fx > 0;
  const bids = haveFx ? depthPoints(book?.bid ?? [], true, fx) : [];
  const asks = haveFx ? depthPoints(book?.ask ?? [], false, fx) : [];
  const high = Math.max(bids.at(-1)?.total ?? 0, asks.at(-1)?.total ?? 0);
  const points = [...bids, ...asks];
  let min = Math.min(...points.map(p => p.price));
  let max = Math.max(...points.map(p => p.price));
  const pad = (max - min) * 0.04 || 1;
  min = Math.max(0, min - pad);
  max += pad;
  const x = (price: number) => (price - min) / (max - min) * WIDTH;
  const y = (total: number) => HEIGHT - total / high * (HEIGHT - 12);
  const path = (series: typeof bids, edge: number) => {
    if (!series.length) return "";
    const [first, ...rest] = series;
    return `M${x(first.price)},${HEIGHT}V${y(first.total)}` + rest.map(p => `H${x(p.price)}V${y(p.total)}`).join("") + `H${edge}V${HEIGHT}Z`;
  };
  const index = position === null || !points.length ? null : points.reduce((best, p) =>
    Math.abs(x(p.price) - position) < Math.abs(x(best.price) - position) ? p : best);

  if (!points.length || !Number.isFinite(high) || high <= 0) return (
    <p className="absolute inset-0 grid place-items-center p-4 text-center text-sm text-muted-foreground" role="status">
      {!haveFx ? (en ? "USDT/IDR rate unavailable." : "Kurs USDT/IDR belum tersedia.") : !book ?
        (en ? "Order book unavailable." : "Data order book belum tersedia.") :
        (en ? "No resting orders." : "Belum ada order terbuka.")}
    </p>
  );

  return (
    <section className="absolute inset-0 flex flex-col gap-2 bg-background px-3 py-2 text-xs tabular-nums" aria-label={en ? `${base} order book depth` : `Kedalaman order book ${base}`}>
      <div className="flex flex-wrap items-center gap-x-4 gap-y-1">
        <span className="font-semibold">Depth · {base}/{currency}{source ? ` · ${source}` : ""}</span>
        <span className="text-accent">Bid</span><span className="text-color-004">Ask</span>
        {index && <span className="text-muted-foreground">{priceText(index.price)} {currency} · {amountFormat.format(index.total)} {amountUnit}</span>}
      </div>
      <div className="flex min-h-0 flex-1 gap-2">
        <svg className="h-full min-w-0 flex-1 cursor-crosshair" viewBox={`0 0 ${WIDTH} ${HEIGHT}`} preserveAspectRatio="none" role="img"
          aria-label={`${en ? `Cumulative depth in ${amountUnit} by ${currency} price` : `Kedalaman kumulatif ${amountUnit} per harga ${currency}`}: Bid ${amountFormat.format(bids.at(-1)?.total ?? 0)} ${amountUnit} · Ask ${amountFormat.format(asks.at(-1)?.total ?? 0)} ${amountUnit}`}
          onPointerMove={event => { const box = event.currentTarget.getBoundingClientRect(); setPosition((event.clientX - box.left) / box.width * WIDTH); }}
          onPointerLeave={() => setPosition(null)}>
          {[0, .25, .5, .75, 1].map(fraction => <path key={fraction} d={`M0 ${y(high * fraction)}H${WIDTH}`} className="stroke-border" vectorEffect="non-scaling-stroke" />)}
          <path d={path(bids, 0)} className="fill-accent/15 stroke-accent" strokeWidth="2" vectorEffect="non-scaling-stroke" />
          <path d={path(asks, WIDTH)} className="fill-color-004/15 stroke-color-004" strokeWidth="2" vectorEffect="non-scaling-stroke" />
          {index && <path d={`M${x(index.price)} 0V${HEIGHT}`} className="stroke-muted-foreground" strokeDasharray="4 4" vectorEffect="non-scaling-stroke" />}
        </svg>
        <div className="flex shrink-0 flex-col justify-between text-right text-muted-foreground" aria-hidden="true"><span>{amountFormat.format(high)} {amountUnit}</span><span>0 {amountUnit}</span></div>
      </div>
      <div className="flex justify-between pr-12 text-muted-foreground" aria-hidden="true"><span>{priceText(min)} {currency}</span><span>{priceText(max)} {currency}</span></div>
    </section>
  );
}
