"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { LocalizedLink, LocalizedTitle, useLocale } from "../../../../components/locale";
import { spotDisplayPairs, useIndicativeSpot, useMarketFeed } from "../../../../../lib/market-feed";
import TradeTicker from "../../../../components/trade-ticker";
import { useTradeFeed } from "../../../../../lib/spot-feed";
import TerminalBook from "../terminal-book";
import { SpotChart } from "../_components/spot-chart";
import SpotDepth from "../_components/spot-depth";
import type { SpotResolution } from "../_components/spot-intervals";
import TradingViewReference, { tradingViewSymbol, type ChartMode } from "../_components/tradingview-reference";
import ChartToolbar, { ScrollRow } from "../chart-toolbar";
import FuturesMore from "../../../../components/futures-more";
import MarketPicker from "../../../../components/market-picker";
import FuturesAccount from "../../../../components/futures-account";
import TradeMarketState, { TradeSelection } from "../../../../components/trade-market-state";
import OrderPreview from "../../../../components/order-preview";
import { MARKET_ONLY } from "../../../../../lib/site";
import { futuresDisplayDp, futuresEntryLines, type FuturesPositionSnapshot } from "../../../../../lib/futures";
import TerminalWorkspace, { useTerminalMobile } from "./components/terminal-workspace";
import "./terminal.css";

const unavailable = "—";
const maKey = "muani-futures-chart-ma";
const phoneNav = [
  ["/pro/id/dashboard", "Home", "Beranda", "M4.189 9.44A.44.44 0 004 9.8v9.752c0 .248.21.448.47.448h15.06c.26 0 .47-.2.47-.448V9.8a.44.44 0 00-.189-.358l-7.53-5.352a.49.49 0 00-.563 0l-7.53 5.352zm9.222 6.979H10.5v-1.5h3v1.5h-.089z"],
  ["/pro/id/markets", "Markets", "Pasar", "M4 11.678L9.457 6.91l4.155 3.608L21 4v2.91l-7.387 6.518L9.457 9.82 4 14.413v-2.735zm.057 5.213l5.465-4.948 4.288 4.124L21 9.368v10.187a.454.454 0 01-.463.445H4.52a.454.454 0 01-.463-.445V16.89z"],
  ["#futures-terminal", "Trading", "Trading", ""],
  ["/pro/id/wallet", "Assets", "Aset", "M5.889 8.75V6.875h12.275V5H4.514A.513.513 0 004 5.512v3.665c0 .015 0 .03.002.045v10.31a.47.47 0 00.472.468h16.054a.47.47 0 00.472-.469V9.22a.47.47 0 00-.473-.469H5.888zm8.835 5.02a.466.466 0 010-.664l1.22-1.212a.475.475 0 01.668 0l1.221 1.212a.466.466 0 010 .663l-1.22 1.212a.475.475 0 01-.668 0l-1.221-1.212z"],
];
const nonCrypto = new Set(["XAU", "XAG", "EUR", "GBP", "JPY"]);
const pairPattern = /^[A-Z0-9]{1,24}\/USDT$/;
const isCryptoFuture = (symbol: string) => pairPattern.test(symbol) && !nonCrypto.has(symbol.split("/")[0]);
const amount = new Intl.NumberFormat("en-US", { maximumFractionDigits: 8 });
const compact = new Intl.NumberFormat("en-US", { notation: "compact", maximumFractionDigits: 2 });
const change = new Intl.NumberFormat("en-US", { style: "percent", signDisplay: "exceptZero", minimumFractionDigits: 2, maximumFractionDigits: 2 });
const tone = (n = 0) => n > 0 ? "text-accent" : n < 0 ? "text-color-004" : "text-muted-foreground";
const priceText = (value: number | undefined, digits: number) => value != null && Number.isFinite(value) && value > 0
  ? value.toLocaleString("en-US", { minimumFractionDigits: digits, maximumFractionDigits: digits }) : unavailable;

export default function Page() {
  return <div data-futures-route><TradeSelection>{requested => <FuturesPage requested={requested} />}</TradeSelection></div>;
}

function FuturesPage({ requested }: { requested: string | null }) {
  const en = useLocale() === "en";
  const [resolution, setResolution] = useState<SpotResolution>("15");
  const [chartMode, setChartMode] = useState<ChartMode>("standard");
  const [showMA, setShowMA] = useState(true);
  useEffect(() => { try { setShowMA(localStorage.getItem(maKey) !== "off"); } catch { /* Storage is optional. */ } }, []);
  const [positionSnapshot, setPositionSnapshot] = useState<FuturesPositionSnapshot>();
  const [mobileView, setMobileView] = useState<"trade" | "chart">("trade");
  const mobile = useTerminalMobile();
  const marketRef = useRef<HTMLDivElement>(null);
  const [revision, setRevision] = useState(0);
  const [picked, setPicked] = useState<{ symbol: string; price: number; key: number }>();
  const { spot, futures, fx, spotSymbols, futuresSymbols, leverageOptions, futuresPriceScales, futuresSpecs, futuresCatalogStatus, retryMarkets } = useMarketFeed();
  const reference = useIndicativeSpot();
  const listed = futuresSymbols.filter(isCryptoFuture);
  const active = requested !== null && listed.includes(requested) ? requested : null;
  const currentPositions = positionSnapshot?.revision === revision && positionSnapshot.sameSession() ? positionSnapshot : undefined;
  const entryLines = useMemo(() => active && currentPositions ? futuresEntryLines(currentPositions.wallets, active) : [], [active, currentPositions]);
  const { bars, book, trades, historyStatus } = useTradeFeed(active, resolution, "swap");
  if (picked && picked.symbol !== active) setPicked(undefined);
  if (requested !== null && (!isCryptoFuture(requested) || (!active && futuresCatalogStatus === "ready"))) {
    return <TradeMarketState market="Futures" symbol={pairPattern.test(requested) ? requested : undefined} state="unlisted" />;
  }

  const base = active?.split("/")[0] ?? "";
  const tvSymbol = active ? tradingViewSymbol(active, "futures") : undefined;
  const showTradingView = chartMode === "tradingview" && tvSymbol !== undefined;
  const quote = active ? futures[active] : undefined;
  const digits = active ? futuresDisplayDp(active, futuresPriceScales[active]) : 2;
  const last = priceText(quote?.close || trades[0]?.price, digits);
  const mark = priceText(quote?.markPrice, digits);
  const refresh = () => setRevision(n => n + 1);
  const signed = (n?: number) => n === undefined ? unavailable : change.format(n);
  const spotPairs = spotDisplayPairs(spotSymbols.filter(s => pairPattern.test(s)), spot, reference, fx);
  const futuresPairs = listed.map(symbol => ({ symbol, price: priceText(futures[symbol]?.close, futuresDisplayDp(symbol, futuresPriceScales[symbol])),
    change: signed(futures[symbol]?.chg), volume: futures[symbol] ? amount.format(futures[symbol].turnover) : unavailable }));
  const stats = [
    ["24H Change", signed(quote?.chg), tone(quote?.chg)],
    ["24H High", priceText(quote?.high, digits)],
    ["24H Low", priceText(quote?.low, digits)],
    ["Vol 24H (USDT)", quote ? compact.format(quote.turnover) : unavailable],
    [base ? `Vol 24H (${base})` : "Vol 24H", quote ? compact.format(quote.volume) : unavailable],
  ];
  return <>
    <LocalizedTitle text={active ? `${active} | Muani Futures` : "Muani Futures"} prefix={last === unavailable ? undefined : last} />
    <TradeTicker spot={spotPairs} futures={futuresPairs} />
    <main className="muani-futures-terminal" id="futures-terminal">
    {futuresCatalogStatus === "unavailable" && <TradeMarketState market="Futures" state="unavailable" retry={retryMarkets} />}
    <TerminalWorkspace view={mobileView} onView={setMobileView}
      market={<>
        <nav className="terminal-phone-top" aria-label={en ? "Market type" : "Jenis pasar"}>
          <strong>Futures</strong><LocalizedLink href="/pro/id/trade/BTC_IDR">Spot</LocalizedLink>
        </nav>
        <div className="terminal-market" ref={marketRef} tabIndex={-1}>
          <div className="terminal-pair">
            <MarketPicker market="Futures" symbol={active ?? ""} futuresPairs={futuresPairs} spotPairs={spotPairs} className="terminal-pair-trigger" />
            <small>Perpetual <em className={tone(quote?.chg)}>{signed(quote?.chg)}</em></small>
          </div>
          <div className="terminal-quote">
            <ScrollRow label={en ? "market statistics" : "statistik market"}>
              <div className="terminal-stats"><strong className="terminal-last">{last}</strong>
                {stats.map(([label, value, color]) => <div key={label} className="terminal-stat"><small>{label}</small><span className={color}>{value}</span></div>)}
              </div>
            </ScrollRow>
          </div>
          <FuturesMore />
        </div>
      </>}
      chart={<section className="terminal-chart" aria-label={en ? "Price chart" : "Grafik harga"}>
        <ChartToolbar resolution={resolution} onInterval={setResolution} mode={chartMode} onMode={setChartMode} tvSymbol={tvSymbol}
          showMA={showMA} onToggleMA={() => {
            setShowMA(!showMA);
            try { localStorage.setItem(maKey, showMA ? "off" : "on"); } catch { /* Storage is optional. */ }
          }} />
        <div className="terminal-chart-frame" id="terminal-chart-panel">{!active || (chartMode !== "depth" && !showTradingView && historyStatus === "loading")
          ? <p className="absolute inset-0 grid place-items-center text-muted-foreground" aria-hidden="true">—</p>
          : chartMode === "depth" ? <SpotDepth key={active} book={book} fx={1} base={base} currency="USDT" priceScale={digits} />
          : showTradingView ? (!mobile || mobileView === "chart") && <TradingViewReference key={tvSymbol} pair={active} symbol={tvSymbol} resolution={resolution} en={en} showMA={showMA} />
          : <SpotChart key={active} bars={bars} fx={1} resolution={resolution} symbol={active} market="swap" currency="USDT" priceScale={digits} showMA={showMA} entryLines={entryLines} en={en} />}</div>
      </section>}
      book={<TerminalBook key={active} book={book} trades={trades} base={base} currency="USDT" price={value => priceText(value, digits)} last={last} mark={mark}
        pending={!active}
        pick={active ? price => setPicked(previous => ({ symbol: active, price, key: (previous?.key ?? 0) + 1 })) : undefined} />}
      order={MARKET_ONLY ? <p className="p-4 text-sm text-muted-foreground">{en ? "Trading is not public yet." : "Trading belum dibuka untuk publik."}</p>
        : <OrderPreview key={active} market="futures" symbol={active ?? undefined} base={base || "—"} accountRevision={revision} positions={active ? currentPositions : undefined}
          leverageOptions={active ? leverageOptions[active] : undefined} engineQuote={quote} spec={active ? futuresSpecs[active] : undefined} priceScale={digits}
          pickedPrice={picked?.symbol === active ? picked : undefined} onOrder={refresh} />}
      positions={!MARKET_ONLY && active && <FuturesAccount variant="terminal" symbol={active} revision={revision} quotes={futures} specs={futuresSpecs} priceScales={futuresPriceScales} fx={fx}
        onChange={refresh} onPositionSnapshot={setPositionSnapshot} />}
    />
    <nav className="terminal-phone-nav" aria-label={en ? "Terminal navigation" : "Navigasi terminal"}>
      {phoneNav.map(([href, english, indonesian, path]) => <LocalizedLink key={href} href={href} aria-current={href.startsWith("#") ? "page" : undefined}
        onClick={href.startsWith("#") ? event => { event.preventDefault(); setMobileView("trade"); marketRef.current?.focus({ preventScroll: true }); window.scrollTo({ top: 0 }); } : undefined}>
        {path ? <svg width="24" height="24" viewBox="0 0 24 24" aria-hidden="true" fill="currentColor"><path d={path} /></svg>
          : <img src="/assets/rasio/svg/muani-n.svg" width={24} height={24} alt="" />}
        {en ? english : indonesian}
      </LocalizedLink>)}
    </nav>
    </main>
  </>;
}
