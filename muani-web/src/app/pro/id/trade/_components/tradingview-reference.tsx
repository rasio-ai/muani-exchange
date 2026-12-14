"use client";

import { useEffect, useState } from "react";
import type { SpotResolution } from "./spot-intervals";
import { FUTURES_MA_PERIODS } from "../../../../../lib/futures";
import "./tradingview-reference.css";

const symbols = {
  spot: new Map([["BTC/USDT", "HTX:BTCUSDT"], ["ETH/USDT", "HTX:ETHUSDT"], ["SOL/USDT", "HTX:SOLUSDT"]]),
  futures: new Map([["BTC/USDT", "BINANCE:BTCUSDT.P"], ["ETH/USDT", "BINANCE:ETHUSDT.P"], ["SOL/USDT", "BINANCE:SOLUSDT.P"], ["LTC/USDT", "BINANCE:LTCUSDT.P"]]),
  tradfi: new Map([["XAU/USDT", "HTX:XAUUSDT.P"], ["XAG/USDT", "HTX:XAGUSDT.P"], ["EUR/USDT", "HTX:EURUSDUSDT.P"], ["GBP/USDT", "HTX:GBPUSDUSDT.P"], ["JPY/USDT", "HTX:USDJPYUSDT.P"]]),
};
export type ChartMode = "standard" | "tradingview" | "depth";

export function tradingViewSymbol(pair: string, market: keyof typeof symbols) {
  return symbols[market].get(pair);
}

export function ChartViews({ mode, onChange, tvSymbol, en }: {
  mode: ChartMode; onChange: (mode: ChartMode) => void; tvSymbol: string | undefined; en: boolean;
}) {
  return <div className="spot-chart-views" role="group" aria-label={en ? "Chart view" : "Tampilan grafik"}>
    <select aria-label={en ? "Chart source" : "Sumber grafik"} value={mode === "depth" ? "depth" : mode === "tradingview" && tvSymbol ? mode : "standard"}
      data-active={mode !== "depth"} aria-controls="terminal-chart-panel"
      onChange={event => onChange(event.currentTarget.value === "tradingview" && tvSymbol ? "tradingview" : "standard")}>
      {mode === "depth" && <option value="depth" disabled>{en ? "Chart" : "Grafik"}</option>}
      <option value="standard">Standard</option>
      <option value="tradingview" disabled={!tvSymbol}>{tvSymbol ? "TradingView" : en ? "TradingView (unavailable)" : "TradingView (tidak tersedia)"}</option>
    </select>
    <button type="button" aria-pressed={mode === "depth"} aria-controls="terminal-chart-panel" onClick={() => onChange(mode === "depth" ? "standard" : "depth")}>Depth</button>
  </div>;
}

function widgetUrl(symbol: string, resolution: SpotResolution, en: boolean, light: boolean, showMA: boolean) {
  const locale = en ? "en" : "id";
  const interval = resolution === "1D" ? "D" : resolution === "1W" ? "W" : resolution === "1M" ? "M" : resolution;
  const config = { autosize: true, symbol, interval, timezone: "Asia/Jakarta", theme: light ? "light" : "dark",
    style: "1", locale, allow_symbol_change: false, save_image: false, hide_top_toolbar: false, withdateranges: false,
    hide_side_toolbar: false, show_popup_button: false, calendar: false,
    studies: showMA ? FUTURES_MA_PERIODS.map(length => ({ id: "MASimple@tv-basicstudies", overlay: true, inputs: { length, source: "close", offset: 0 } })) : [] };
  // Use the hosted chart frame directly; do not execute a vendor loader in the account page.
  return `https://www.tradingview-widget.com/embed-widget/advanced-chart/?locale=${locale}#${encodeURIComponent(JSON.stringify(config))}`;
}

export default function TradingViewReference({ pair, symbol, resolution, en, showMA = false }: {
  pair: string; symbol: string; resolution: SpotResolution; en: boolean; showMA?: boolean;
}) {
  const [light, setLight] = useState(() => typeof document !== "undefined" && document.documentElement.dataset.theme === "light");
  useEffect(() => {
    const root = document.documentElement;
    const observer = new MutationObserver(() => setLight(root.dataset.theme === "light"));
    observer.observe(root, { attributes: true, attributeFilter: ["data-theme"] });
    return () => observer.disconnect();
  }, []);
  const venue = symbol.startsWith("BINANCE:") ? "Binance Perpetual" : symbol.endsWith(".P") ? "HTX Perpetual" : "HTX Spot";
  const src = widgetUrl(symbol, resolution, en, light, showMA);
  return <div className="spot-tv-reference">
    <iframe key={src} title={`TradingView · ${venue} · ${pair}`} sandbox="allow-scripts allow-same-origin" referrerPolicy="no-referrer" src={src} />
  </div>;
}
