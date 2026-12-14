"use client";

import { useState } from "react";
import { useLocale } from "../../../components/locale";
import PriceTick from "../../../components/price-tick";
import "../../../components/funding-picker.css";
import { lastTradeMove, type SpotBook, type SpotTrade } from "../../../../lib/spot-feed";
import "./terminal-book.css";

const amounts = {
  IDR: new Intl.NumberFormat("id-ID", { minimumFractionDigits: 6, maximumFractionDigits: 8 }),
  USDT: new Intl.NumberFormat("en-US", { maximumFractionDigits: 8 }),
};
const time = new Intl.DateTimeFormat("en-GB", { hour: "2-digit", minute: "2-digit", second: "2-digit", timeZone: "Asia/Jakarta" });

export default function TerminalBook({ book, trades, base, currency, price, last, mark, pick, reference = false, pending = false }: {
  book: SpotBook | null;
  reference?: boolean;
  pending?: boolean;
  trades: SpotTrade[];
  base: string;
  currency: "IDR" | "USDT";
  price: (value: number) => string;
  last: string;
  mark?: string;
  pick?: (price: number) => void;
}) {
  const en = useLocale() === "en";
  const orderBook = reference ? (en ? "Reference book" : "Buku order acuan") : en ? "Order book" : "Buku order";
  const tapeLabel = reference ? (en ? "Reference trades" : "Transaksi acuan") : en ? "Trades" : "Transaksi";
  const marketData = en ? "Market data" : "Data pasar";
  const labels = { both: en ? "All levels" : "Semua level", bid: en ? "Bids" : "Beli", ask: en ? "Asks" : "Jual" };
  const [tape, setTape] = useState(false);
  const [mode, setMode] = useState<keyof typeof labels>("both");
  const limit = mode === "both" ? 13 : 24;
  const asks = book?.ask.slice(0, limit) ?? [];
  const bids = book?.bid.slice(0, limit) ?? [];
  const showAsks = mode !== "bid" && asks.length > 0;
  const showBids = mode !== "ask" && bids.length > 0;
  const sum = (rows: typeof asks) => rows.reduce((total, row) => total + row.amount, 0);
  const max = Math.max(sum(asks), sum(bids));
  const amount = amounts[currency].format;
  const Level = pick ? "button" : "div";
  const local = currency === "IDR";
  const empty = !local ? (en ? "No order book levels available." : "Level buku order belum tersedia.")
    : !book ? reference ? (en ? "Reference book unavailable." : "Buku order acuan belum tersedia.") : (en ? "Local order book unavailable." : "Order book lokal belum tersedia.")
    : mode === "bid" ? (en ? "No bids." : "Belum ada antrean beli.")
    : mode === "ask" ? (en ? "No asks." : "Belum ada antrean jual.")
    : (en ? "No resting orders." : "Belum ada order terbuka.");

  function levels(data: typeof asks, side: "ask" | "bid") {
    let total = 0;
    const rows = data.map(row => ({ ...row, total: total += row.amount }));
    return <div className={`terminal-levels ${side}`}>{(side === "ask" ? rows.reverse() : rows).map(row => {
      const shown = price(row.price);
      return <Level key={row.price} className="terminal-level"
        {...(pick ? { type: "button" as const, onClick: () => pick(row.price), "aria-label": `${en ? "Prefill limit price" : "Isi harga limit"} ${amount(row.price)} ${currency}` } : {})}
        style={{ backgroundSize: `${Number.isFinite(max) && max > 0 ? row.total / max * 100 : 0}% 100%` }}>
        <span className={side === "ask" ? "text-color-004" : "text-accent"} title={shown}>{shown}</span>
        <span title={amount(row.amount)}>{amount(row.amount)}</span><span title={amount(row.total)}>{amount(row.total)}</span>
      </Level>;
    })}</div>;
  }

  return <section className="terminal-book" data-currency={currency} data-tape={tape} data-side={mode} aria-label={en ? "Order book and trades" : "Buku order dan transaksi"}>
    <div className="terminal-tabs" role="group" aria-label={marketData}>
      <button type="button" aria-pressed={!tape} onClick={() => setTape(false)}>{orderBook}</button>
      <button type="button" aria-pressed={tape} onClick={() => setTape(true)}>{reference ? tapeLabel : en ? "Market trades" : "Perdagangan pasar"}</button>
    </div>
    <select className="terminal-book-view funding-picker" aria-label={marketData} value={tape ? "trades" : mode} onChange={event => {
      const view = event.currentTarget.value;
      setTape(view === "trades");
      if (view === "both" || view === "bid" || view === "ask") setMode(view);
    }}>
      <option value="both">{orderBook}</option>
      <option value="bid">{labels.bid}</option>
      <option value="ask">{labels.ask}</option>
      <option value="trades">{tapeLabel}</option>
    </select>
    {!tape && <div className="terminal-book-tools"><div role="group" aria-label={en ? "Book side" : "Sisi buku order"}>
      {(["both", "bid", "ask"] as const).map(side => <button key={side} type="button" aria-label={labels[side]} title={labels[side]} aria-pressed={side === mode} onClick={() => setMode(side)}>
        <svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true">
          <rect x="2" y="2" width="5" height="5" rx="1" fill={side === "bid" ? "var(--muted-foreground)" : "var(--color-004)"}/>
          <rect x="2" y="9" width="5" height="5" rx="1" fill={side === "ask" ? "var(--muted-foreground)" : "var(--accent)"}/>
          <path d="M9 4.5h5m-5 7h5" stroke="currentColor" strokeWidth="2"/>
        </svg>
      </button>)}
    </div></div>}
    <div className="terminal-book-head"><span>{en ? "Price" : "Harga"} <i>({currency})</i></span><span>{en ? "Size" : "Jumlah"} {base && <i>({base})</i>}</span><span>{tape ? en ? "Time" : "Waktu" : base ? `Total (${base})` : "Total"}</span></div>
    {tape ? trades.length ? <div className="terminal-trades" role="region" aria-label={en ? "Recent trades" : "Transaksi terbaru"} tabIndex={0}>{trades.map((row, index) => <div key={`${row.time}:${row.price}:${index}`} className="terminal-level">
      <span className={row.direction === "BUY" ? "text-accent" : "text-color-004"}>{price(row.price)}</span><span>{amount(row.amount)}</span><span>{time.format(row.time)}</span>
    </div>)}</div> : <p className="terminal-empty">{pending ? "—" : en ? "No recent trades." : "Belum ada transaksi terbaru."}</p> : <>
      {showAsks && levels(asks, "ask")}
      <div className="terminal-mark"><strong><span className="sr-only">{en ? "Last price: " : "Harga terakhir: "}</span><PriceTick text={last} direction={lastTradeMove(trades)} /></strong>
        {reference ? <small>{en ? "Reference" : "Acuan"}</small> : mark !== undefined && <small title={en ? "Mark price" : "Harga mark"}>Mark {mark}</small>}</div>
      {showBids && levels(bids, "bid")}
      {!showAsks && !showBids && <p className="terminal-empty" role="status">{pending ? "—" : empty}</p>}
    </>}
  </section>;
}
