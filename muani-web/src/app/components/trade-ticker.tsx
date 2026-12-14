"use client";

import { useState } from "react";
import { marketIcon } from "../../lib/market-icon";
import type { TradePairQuote } from "../../lib/market-feed";
import { localizedHref, useLocale } from "./locale";
import "./trade-ticker.css";

export default function TradeTicker({ spot, futures }: { spot: TradePairQuote[]; futures: TradePairQuote[] }) {
  const locale = useLocale();
  const en = locale === "en";
  const [paused, setPaused] = useState(false);
  const rows = [
    ...spot.map(row => ({ ...row, future: false })),
    ...futures.map(row => ({ ...row, future: true })),
  ].filter(row => row.price !== "—");
  if (!rows.length) return null;
  return <div className="trade-ticker" data-paused={paused || undefined} role="region" aria-label={en ? "Market prices" : "Harga pasar"}>
    <div className="trade-ticker-scroll">
      <div className="trade-ticker-track">
        {[false, true].map(copy => <div key={Number(copy)} className="trade-ticker-cycle" aria-hidden={copy || undefined}>
          {rows.map(({ symbol, price, change, future, indicative }) => <a key={`${future}:${symbol}`}
            href={localizedHref(`/pro/id/trade/${future ? "futures" : "BTC_IDR"}?symbol=${encodeURIComponent(symbol)}`, locale)}
            tabIndex={copy ? -1 : undefined} title={indicative ? (en ? "Indicative price" : "Harga acuan") : undefined}>
            <img src={marketIcon(symbol)} width={14} height={14} alt="" />
            <strong>{future ? `${symbol.replace("/", "")}-PERP` : symbol.replace(/\/USDT$/, "/IDR")}</strong>
            <span className={change.startsWith("+") ? "text-accent" : change.startsWith("-") ? "text-color-004" : "text-muted-foreground"}>{change}</span>
            <span className="text-muted-foreground">{price}</span>
          </a>)}
        </div>)}
      </div>
    </div>
    <button type="button" aria-label={paused ? (en ? "Resume ticker" : "Lanjutkan ticker") : (en ? "Pause ticker" : "Jeda ticker")} onClick={() => setPaused(!paused)}>
      <svg aria-hidden="true" width="12" height="12" viewBox="0 0 12 12" fill="currentColor"><path d={paused ? "M4 2l6 4-6 4z" : "M3 2h2v8H3zm4 0h2v8H7z"} /></svg>
    </button>
  </div>;
}
