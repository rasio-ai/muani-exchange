"use client";

import { Suspense, useRef, useState, type KeyboardEvent } from "react";
import { useSearchParams } from "next/navigation";
import { LocalizedLink, LocalizedTitle, useLocale } from "../../../../components/locale";
import MarketPicker from "../../../../components/market-picker";
import { useMarketFeed } from "../../../../../lib/market-feed";
import { isReferenceInstrument, referencePair } from "../../../../../lib/market-search";
import ChartToolbar, { ScrollRow } from "../../trade/chart-toolbar";
import { SpotChart } from "../../trade/_components/spot-chart";
import type { SpotResolution } from "../../trade/_components/spot-intervals";
import TradingViewReference, { tradingViewSymbol, type ChartMode } from "../../trade/_components/tradingview-reference";
import { useTerminalMobile } from "../../trade/futures/components/terminal-workspace";
import { useTradeFeed, useTradFiQuote } from "../../../../../lib/spot-feed";
import "../../../../components/asset-view.css";
import "./tradfi.css";

const gold = "XAU/USDT";
const instrumentNames: Record<string, [english: string, indonesian: string]> = {
  "XAU/USDT": ["Gold · Metals", "Emas · Logam"], "XAG/USDT": ["Silver · Metals", "Perak · Logam"],
  "EUR/USDT": ["Euro · Forex", "Euro · Forex"], "GBP/USDT": ["Pound · Forex", "Pound · Forex"], "JPY/USDT": ["Yen · Forex", "Yen · Forex"],
};
const maKey = "muani-cfd-chart-ma";
const phoneLinks = [
  ["/pro/id/dashboard", "Home", "Beranda", "m3 10 9-6 9 6v10H3zm7 10v-6h4v6"],
  ["/pro/id/markets", "Markets", "Market", "M4 19h16M4 14l5-5 4 4 7-7"],
  ["#tf-ticket", "Trading", "Trading", "M4 8h16m-4-4 4 4-4 4m4 4H4m4-4-4 4 4 4"],
  ["#tf-market", "TradFi", "TradFi", "M3 14h8l1 5H2zm5-8h8l1 5H7zm6 8h8l1 5H13z"],
  ["#tf-activity", "Positions", "Posisi", "M4 7h14v3M4 7v13h16V10H4zm16 9h-5v-3h5"],
] as const;

function navigateTabs(event: KeyboardEvent<HTMLButtonElement>) {
  const buttons = Array.from(event.currentTarget.parentElement?.querySelectorAll("button[role=tab]") ?? []) as HTMLButtonElement[];
  const index = buttons.indexOf(event.currentTarget), last = buttons.length - 1;
  const next = event.key === "Home" ? 0 : event.key === "End" ? last : event.key === "ArrowRight" ? (index + 1) % buttons.length : event.key === "ArrowLeft" ? (index + last) % buttons.length : -1;
  if (next < 0) return;
  event.preventDefault(); buttons[next]?.click(); buttons[next]?.focus();
}

export default function TradFi() {
  return <Suspense><ReferenceTerminal /></Suspense>;
}

function ReferenceTerminal() {
  const en = useLocale() === "en";
  const reference = useSearchParams().get("symbol") ?? gold;
  const instrument = referencePair(reference);
  const display = instrument ?? "—";
  const contractLabel = `${display} · Perp`;
  const [base, currency] = (instrument ?? "/USDT").split("/") as [string, "JPY" | "USD" | "USDT"];
  const volumeUnit = base === "XAU" || base === "XAG" ? "oz t" : base;
  const referenceVolumeUnit = reference === "JPY/USDT" ? "JPY" : volumeUnit;
  const labelName = reference === gold ? "XAUUSD" : display;
  const [view, setView] = useState<"trade" | "chart">("chart");
  const mobile = useTerminalMobile();
  const [resolution, setResolution] = useState<SpotResolution>("15");
  const [mode, setMode] = useState<ChartMode>("standard");
  const [showMA, setShowMA] = useState(() => { try { return localStorage.getItem(maKey) !== "off"; } catch { return true; } });
  const [kind, setKind] = useState<"market" | "limit">("market");
  const [side, setSide] = useState<"buy" | "sell">("buy");
  const [tab, setTab] = useState(0);
  const [pane, setPane] = useState(0);
  const [table, setTable] = useState(false);
  const [expanded, setExpanded] = useState(false);
  const [left, setLeft] = useState(false);
  const details = useRef<HTMLDialogElement>(null);
  const ticket = useRef<HTMLElement>(null);
  const { futuresSymbols, futuresCatalogStatus, futuresPriceScales, retryMarkets } = useMarketFeed();
  const listed = !!instrument && futuresSymbols.includes(reference);
  const { mark, book: quoteBook, stats, window24h } = useTradFiQuote(listed && futuresCatalogStatus === "ready" ? reference : null);
  const instruments = futuresSymbols.filter(isReferenceInstrument);
  const tvSymbol = tradingViewSymbol(reference, "tradfi");
  const tv = mode === "tradingview" && !!tvSymbol;
  const depth = mode === "depth";
  const chartVisible = pane === 0 && (!mobile || view === "chart");
  const { bars, historyStatus } = useTradeFeed(listed && chartVisible && !tv && !depth ? reference : null, resolution, "swap", false, "candles");
  const locale = en ? "en-US" : "id-ID";
  const minDigits = currency === "JPY" ? 3 : currency === "USD" ? 5 : reference === "XAG/USDT" ? 3 : 2;
  const digits = Math.max(minDigits, futuresPriceScales[reference] ?? 0);
  const label = (value?: number | null, scale = digits) => value == null ? "—" : value.toLocaleString(locale, { minimumFractionDigits: scale, maximumFractionDigits: scale });
  const percent = new Intl.NumberFormat(locale, { style: "percent", signDisplay: "exceptZero", minimumFractionDigits: 2, maximumFractionDigits: 2 });
  const amount = new Intl.NumberFormat(locale, { maximumFractionDigits: 2 });
  const turnover = stats?.turnover24h == null ? "—" : amount.format(stats.turnover24h);
  const referencePairs = instruments.map(symbol => ({ symbol, price: label(symbol === reference ? mark?.price : undefined),
    change: symbol === reference && window24h ? percent.format(window24h.change) : "—", volume: symbol === reference ? turnover : "—" }));
  const markLabel = en ? "Reference mark" : "Mark acuan";
  const windowEnd = window24h && new Date(window24h.time);
  const windowTime = windowEnd?.toLocaleString(locale, { timeZone: "Asia/Jakarta", day: "numeric", month: "short", hour: "2-digit", minute: "2-digit", hourCycle: "h23" });
  const windowTitle = en ? "24 hours through the last closed 5-minute candle" : "24 jam hingga penutupan candle 5 menit terakhir";
  const metrics = [
    ["24H Change", window24h ? percent.format(window24h.change) : "—", window24h && (window24h.change > 0 ? "text-accent" : window24h.change < 0 ? "text-color-004" : "text-muted-foreground"), windowTitle],
    ["24H High", label(window24h?.high), undefined, windowTitle],
    ["24H Low", label(window24h?.low), undefined, windowTitle],
    ["Vol 24H (USDT)", turnover],
  ];
  const marketPrice = side === "buy" ? quoteBook?.ask : quoteBook?.bid;
  const previewPrice = kind === "market" ? marketPrice : stats?.last;
  const note = en ? "The CFD trading engine is not available in the open-source version." : "Mesin trading CFD tidak tersedia di versi open source.";
  const chartTabs = en ? ["Chart", "Overview", "Market info"] : ["Grafik", "Ringkasan", "Info pasar"];
  const activityTabs = en ? ["Positions", "Open Orders", "Closed", "Copy"] : ["Posisi", "Order terbuka", "Selesai", "Copy"];
  const buy = en ? "Buy" : "Beli", sell = en ? "Sell" : "Jual";
  const marketUnavailable = futuresCatalogStatus === "unavailable";
  const loading = futuresCatalogStatus === "loading" || (listed && historyStatus === "loading");
  const chartStatus = marketUnavailable || historyStatus === "error" ? (en ? "Standard reference feed unavailable." : "Feed grafik Standard belum tersedia.")
    : loading ? (en ? "Loading reference chart…" : "Memuat grafik referensi…")
      : !listed ? (en ? "Instrument not listed in the reference feed." : "Instrumen tidak terdaftar di feed referensi.")
        : (en ? `No ${display} candles for this interval.` : `Belum ada candle ${display} untuk interval ini.`);
  const contractDetails = en ? "Contract details" : "Detail kontrak";
  const close = () => details.current?.close();
  const showDetails = () => details.current?.showModal();

  function showTicket() {
    setView("trade");
    requestAnimationFrame(() => { ticket.current?.focus({ preventScroll: true }); ticket.current?.scrollIntoView({ block: "start" }); });
  }

  return <main className="muani-tradfi" data-view={view} data-expanded={expanded || undefined} data-rail={left ? "left" : undefined}>
    <LocalizedTitle text={`${labelName} · Muani TradFi`} />
    <section id="tf-market" className="tf-market" aria-label={en ? "CFD market reference" : "Referensi pasar CFD"}>
      <nav className="tf-market-types" aria-label={en ? "Markets" : "Jenis pasar"}>
        <LocalizedLink href="/pro/id/markets">Market</LocalizedLink><LocalizedLink href="/pro/id/trade/futures">Futures</LocalizedLink>
        <span aria-current="page">CFD</span><span className="tf-badge">{en ? "Read-only" : "Baca-saja"}</span>
      </nav>
      <div className="terminal-market">
        <div className="terminal-pair">
          <h1 className="sr-only">{display} CFD</h1>
          <MarketPicker market="CFD" symbol={instrument ? reference : ""} referencePairs={referencePairs} className="terminal-pair-trigger" />
          <span className="tf-badge">CFD</span>
        </div>
        <div className="tf-views" role="group" aria-label={en ? "Mobile view" : "Tampilan seluler"}>
          <button type="button" aria-pressed={view === "trade"} onClick={() => setView("trade")}>{en ? "Trading" : "Perdagangan"}</button>
          <button type="button" aria-pressed={view === "chart"} onClick={() => setView("chart")}>{chartTabs[0]}</button>
        </div>
        <div className="terminal-quote">
          <ScrollRow label={en ? "reference market statistics" : "statistik pasar referensi"}>
            <div className="terminal-stats">
              <div className="terminal-stat tf-reference"><small>{markLabel} · {currency}</small><strong className="terminal-last tf-mark">{label(mark?.price)}</strong></div>
              {metrics.map(([name, value, color, title]) => <div key={name} className="terminal-stat" title={title}><small>{name}</small><span className={color}>{value}</span></div>)}
              <div className="terminal-stat" title={windowTitle}><small>{en ? "24H window end" : "Akhir periode 24J"}</small><span>{windowEnd ? <time dateTime={windowEnd.toISOString()}>{windowTime} WIB</time> : "—"}</span></div>
            </div>
          </ScrollRow>
        </div>
      </div>
    </section>
    <section className="tf-chart" aria-label={en ? `${display} reference chart` : `Grafik referensi ${display}`} onKeyDown={event => { if (event.key === "Escape" && expanded) setExpanded(false); }}>
      <div className="tf-chart-tabs tf-tabs" role="tablist" aria-label={en ? "Chart and instrument information" : "Grafik dan informasi instrumen"}>
        {chartTabs.map((name, index) => <button key={name} type="button" role="tab" id={`tf-chart-tab-${index}`} aria-selected={pane === index} aria-controls="tf-chart-panel" tabIndex={pane === index ? 0 : -1}
          onClick={() => { setPane(index); if (index !== 0) setExpanded(false); }} onKeyDown={navigateTabs}>{name}</button>)}
      </div>
      <div id="tf-chart-panel" className="tf-chart-panel" role="tabpanel" aria-labelledby={`tf-chart-tab-${pane}`} tabIndex={pane === 0 ? undefined : 0}>
        {pane === 0 ? <>
          <ChartToolbar resolution={resolution} onInterval={setResolution} mode={mode} onMode={setMode} tvSymbol={tvSymbol}
            showMA={showMA} onToggleMA={() => {
              setShowMA(!showMA);
              try { localStorage.setItem(maKey, showMA ? "off" : "on"); } catch { /* Storage is optional. */ }
            }} tools={<div className="tf-chart-tools">
              {!tv && !depth && <button type="button" aria-pressed={table} aria-label={en ? "OHLC table" : "Tabel OHLC"} onClick={() => setTable(!table)}>OHLC</button>}
              <button type="button" aria-pressed={expanded} aria-label={expanded ? (en ? "Shrink chart" : "Kecilkan grafik") : (en ? "Expand chart" : "Perbesar grafik")} onClick={() => setExpanded(!expanded)}>
                <svg aria-hidden="true" width={16} height={16} viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="1.5"><path d={expanded ? "M2 6h4V2m4 0v4h4M2 10h4v4m4 0v-4h4" : "M6 2H2v4m8-4h4v4M2 10v4h4m8-4v4h-4"} /></svg>
              </button>
            </div>} />
          <div className="tf-frame terminal-chart-frame" id="terminal-chart-panel">
            {chartVisible && (tv ? <TradingViewReference key={tvSymbol} pair={contractLabel} symbol={tvSymbol} resolution={resolution} en={en} showMA={showMA} />
              : depth && listed ? <div className="tf-empty"><p role="status">{en ? "Full reference depth is not available." : "Data kedalaman penuh belum tersedia."}</p></div>
              : listed && bars.length ? <SpotChart key={reference} bars={bars} fx={1} resolution={resolution} symbol={reference} market="swap" currency={currency}
                pairLabel={contractLabel} volumeUnit={referenceVolumeUnit} priceScale={digits} showMA={showMA} table={table} en={en} />
              : <div className="tf-empty"><p role="status">{chartStatus}</p>
                  {!depth && !loading && tvSymbol && <button type="button" onClick={() => setMode("tradingview")}>{en ? "View on TradingView" : "Lihat di TradingView"}</button>}
                  {marketUnavailable && <button type="button" onClick={() => void retryMarkets()}>{en ? "Retry" : "Coba lagi"}</button>}
                </div>)}
          </div>
          {depth ? <p className="tf-chart-note">{en ? "Reference depth only, not an executable CFD book." : "Depth referensi, bukan buku order CFD untuk eksekusi."}</p>
            : !tv && historyStatus === "error" && bars.length > 0 && <p className="tf-chart-note" role="status">{en ? "Showing the last loaded candles." : "Menampilkan candle terakhir yang dimuat."}</p>}
        </> : <div className="tf-chart-info"><h2>{chartTabs[pane]}</h2>
          <dl><div><dt>{en ? "Reference contract" : "Kontrak acuan"}</dt><dd>{listed ? reference : "—"}</dd></div>
            <div><dt>{en ? "Session and quote source" : "Sumber sesi dan kuotasi"}</dt><dd>{instrument ? "HTX Perpetual" : "—"}</dd></div>
            <div><dt>{pane === 1 ? (en ? "Instrument" : "Instrumen") : (en ? "Market session" : "Sesi pasar")}</dt><dd>{pane === 1 && instrument ? instrumentNames[reference]?.[en ? 0 : 1] : "—"}</dd></div></dl>
          <p>{note}</p>
        </div>}
      </div>
      <button type="button" className="tf-chart-trade" onClick={showTicket}>{en ? "Open trade panel" : "Buka panel perdagangan"}</button>
    </section>
    <aside className="tf-ticket" id="tf-ticket" ref={ticket} tabIndex={-1} aria-label={en ? "Read-only trading panel" : "Panel perdagangan baca-saja"}>
      <div className="tf-ticket-head"><h2>{en ? "Trading" : "Perdagangan"}</h2><span className="tf-badge">{en ? "Read-only" : "Baca-saja"}</span></div>
      <div className="tf-ticket-fields">
        <div className="tf-sides" role="group" aria-label={en ? "Preview order side" : "Pratinjau sisi order"}>
          <button type="button" aria-pressed={side === "buy"} onClick={() => setSide("buy")}><span>{buy}</span><strong>{label(quoteBook?.ask)}</strong></button>
          <button type="button" aria-pressed={side === "sell"} onClick={() => setSide("sell")}><span>{sell}</span><strong>{label(quoteBook?.bid)}</strong></button>
        </div>
        <div className="tf-kind-row"><div className="tf-kinds" role="group" aria-label={en ? "Preview order type" : "Pratinjau jenis order"}>
          <button type="button" aria-pressed={kind === "market"} onClick={() => setKind("market")}>{en ? "Market" : "Pasar"}</button>
          <button type="button" aria-pressed={kind === "limit"} onClick={() => setKind("limit")}>Limit</button>
        </div><button type="button" className="tf-swap" aria-haspopup="dialog" onClick={showDetails}>Swap (L/S)<strong>— / —</strong></button></div>
        <div className="tf-price-row"><label className="tf-field"><span>{kind === "limit" ? (en ? "Limit reference (last price)" : "Acuan limit (harga terakhir)") : (en ? "Market reference" : "Harga pasar acuan")} · {currency}</span>
          <input type="text" value={previewPrice == null ? "" : label(previewPrice)} placeholder={en ? "Quote unavailable" : "Kuotasi belum tersedia"} aria-describedby={previewPrice == null ? "tf-price-status" : undefined} readOnly /></label>
          <p className="sr-only" id="tf-price-status" role="status">{previewPrice == null && (kind === "limit"
            ? (en ? "Last price unavailable." : "Harga terakhir belum tersedia.")
            : side === "buy" ? (en ? "Market buy price unavailable." : "Harga beli pasar belum tersedia.")
              : (en ? "Market sell price unavailable." : "Harga jual pasar belum tersedia."))}</p>
        </div>
        <label className="tf-field tf-lot"><span>Lot</span><input type="text" placeholder={en ? "Amount unavailable" : "Jumlah belum tersedia"} disabled /><small aria-hidden="true">Lot</small></label>
        <div className="tf-lot-controls"><button type="button" disabled>{en ? "Lot preset" : "Preset lot"} ⌄</button><span><button type="button" className="tf-tiny" disabled>{en ? "Max" : "Maks."}</button> —</span></div>
        <dl className="tf-specs"><div><dt>{en ? "Value" : "Nilai"}</dt><dd>—</dd></div></dl>
        <label className="tf-protection"><input type="checkbox" disabled /> TP/SL</label>
        <div className="tf-actions"><button type="button" className="tf-disabled" aria-describedby="tf-ticket-note" disabled>{side === "buy" ? buy : sell}</button>
          <button type="button" className="tf-info" aria-haspopup="dialog" onClick={showDetails}>{contractDetails}</button></div>
        <p className="tf-ticket-note" id="tf-ticket-note">{en ? "Reference quotes only. " : "Harga hanya acuan. "}{note}</p>
      </div>
    </aside>
    <section id="tf-activity" className="tf-activity" aria-label={en ? "CFD activity" : "Aktivitas CFD"}>
      <div className="tf-tabs" role="tablist" aria-label={en ? "CFD activity sections" : "Bagian aktivitas CFD"}>
        {activityTabs.map((name, index) => <button key={name} type="button" id={`tf-tab-${index}`} role="tab" aria-selected={tab === index} aria-controls="tf-activity-panel" tabIndex={tab === index ? 0 : -1} onClick={() => setTab(index)} onKeyDown={navigateTabs}>{name}</button>)}
      </div>
      <div id="tf-activity-panel" className="tf-empty" role="tabpanel" aria-labelledby={`tf-tab-${tab}`} tabIndex={0}><strong>{en ? "CFD reference mode" : "Mode referensi CFD"}</strong><p>{note}</p></div>
    </section>
    <div className="tf-footer"><span>{mark || quoteBook?.bid || quoteBook?.ask || stats ? (en ? "Reference quotes · Read-only" : "Kuotasi acuan · Baca-saja")
      : (en ? "Live mark unavailable · Read-only" : "Mark live belum tersedia · Baca-saja")}</span>
      <label>{en ? "Layout" : "Tata letak"} <select value={left ? "left" : "right"} onChange={event => setLeft(event.target.value === "left")}><option value="right">{en ? "Ticket on right" : "Tiket di kanan"}</option><option value="left">{en ? "Ticket on left" : "Tiket di kiri"}</option></select></label>
    </div>
    <nav className="tf-phone-nav" aria-label={en ? "TradFi navigation" : "Navigasi TradFi"}>
      {phoneLinks.map(([href, english, indonesian, path]) => <LocalizedLink key={href} href={href} aria-current={href === "#tf-market" ? "page" : undefined}
        onClick={href === "#tf-ticket" ? event => { event.preventDefault(); showTicket(); } : undefined}>
        <svg width={21} height={21} viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.55" strokeLinecap="round" strokeLinejoin="round"><path d={path} /></svg>{en ? english : indonesian}
      </LocalizedLink>)}
    </nav>
    <dialog className="asset-transfer-review tf-details" ref={details} closedby="any" aria-labelledby="tf-detail-title">
      <div className="tf-dialog-head"><h2 id="tf-detail-title">{contractDetails} {labelName}</h2><button type="button" aria-label={en ? "Close details" : "Tutup detail"} onClick={close}>×</button></div>
      <dl><div><dt>{en ? "Reference contract" : "Kontrak acuan"}</dt><dd>{listed ? reference : "—"}</dd></div><div><dt>{en ? "Chart data source" : "Sumber data grafik"}</dt><dd>{instrument ? "HTX Perpetual" : "—"}</dd></div><div><dt>{en ? "Lot size / Leverage" : "Ukuran lot / Leverage"}</dt><dd>—</dd></div><div><dt>{en ? "Market session" : "Sesi pasar"}</dt><dd>—</dd></div><div><dt>Swap (L/S)</dt><dd>— / —</dd></div></dl>
      <p>{note}</p><button className="tf-dialog-close" type="button" onClick={close}>{en ? "Close" : "Tutup"}</button>
    </dialog>
  </main>;
}
