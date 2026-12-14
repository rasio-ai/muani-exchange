"use client";
import { Copy, LocalizedLink, useCopy, useLocale } from "./locale";
import { marketIcon } from "../../lib/market-icon";
import type { TradePairQuote } from "../../lib/market-feed";
import { referenceHref, referenceMarkets, referencePair } from "../../lib/market-search";

import { useEffect, useId, useRef, useState } from "react";
import "./market-picker.css";

type Category = "Spot" | "Futures" | "CFD";
type PickerProps = { className: string; symbol: string } & (
  | { market: "Spot" | "Futures"; spotPairs: TradePairQuote[]; futuresPairs: TradePairQuote[] }
  | { market: "CFD"; referencePairs: TradePairQuote[] }
);
const columns = ["symbol", "price", "change", "volume"] as const;
const categories = ["Watchlist", "Spot", "Futures"] as const;
const referenceCategories = ["Watchlist", "CFD"] as const;
const favorites = ["BTC/USDT", "ETH/USDT", "SOL/USDT"];
const searchKey = (text: string) => text.toUpperCase().replace(/[^A-Z0-9]/g, "");
const volumeScale: Record<string, number> = { K: 1e3, M: 1e6, B: 1e9, T: 1e12 };
const numeric = (text: string, englishNumbers: boolean) => parseFloat(englishNumbers ? text.replace(/,/g, "") : text.replace(/\./g, "").replace(",", ".")) * (volumeScale[text.slice(-1)] ?? 1);

export default function MarketPicker(props: PickerProps) {
  const { market, className, symbol } = props;
  const spot = market === "Spot", cfd = market === "CFD";
  const en = useLocale() === "en";
  const label = (code: string, type = market) => !code ? type : type === "CFD" ? referencePair(code) ?? "—" : type === "Spot" ? code.replace(/\/USDT$/, "/IDR") : code.replace("/", "") + "-PERP";
  const t = useCopy();
  const id = useId();
  const trigger = useRef<HTMLButtonElement>(null);
  const panel = useRef<HTMLDivElement>(null);
  const [open, setOpen] = useState(false);
  const [category, setCategory] = useState<Category | "Watchlist">(market);
  const [watchCategory, setWatchCategory] = useState<"Spot" | "Futures">(spot ? "Spot" : "Futures");
  const [starred, setStarred] = useState(favorites);
  const [query, setQuery] = useState("");
  const [sort, setSort] = useState({ column: 3, descending: true });
  const selected = symbol;
  const tab = cfd ? "CFD" : category === "Watchlist" ? watchCategory : category;
  const futures = tab === "Futures";
  const quote = futures || cfd ? "USDT" : "IDR";
  const search = searchKey(query);
  const pairs = props.market === "CFD" ? props.referencePairs : futures ? props.futuresPairs : props.spotPairs;
  const matching = cfd && search ? new Set(referenceMarkets(pairs.map(row => row.symbol), null, query).map(row => row.symbol)) : null;
  const rowLabel = (code: string) => futures ? code.replace("/", "") : label(code, tab);
  const rows = pairs.filter(({ symbol: code }) =>
    (!cfd || referencePair(code)) && (searchKey(label(code, tab)).includes(search) || searchKey(code).includes(search) || matching?.has(code)) &&
    (category !== "Watchlist" || starred.includes(code))).sort((a, b) => {
    const column = columns[sort.column];
    if (column === "symbol") return (sort.descending ? -1 : 1) * (cfd ? rowLabel(a.symbol).localeCompare(rowLabel(b.symbol)) : a.symbol.localeCompare(b.symbol));
    const left = numeric(a[column], futures || cfd && en), right = numeric(b[column], futures || cfd && en);
    if (!Number.isFinite(left) || !Number.isFinite(right)) return Number(Number.isFinite(right)) - Number(Number.isFinite(left));
    return sort.descending ? right - left : left - right;
  });
  const href = (code: string) => cfd ? referenceHref(code) : `/pro/id/trade/${futures ? "futures" : "BTC_IDR"}?symbol=${encodeURIComponent(code)}`;
  const sortButton = (column: number, name: string) => <button type="button" aria-pressed={sort.column === column}
    onClick={() => setSort({ column, descending: sort.column === column ? !sort.descending : column !== 0 })}>{name} <span aria-hidden="true">{sort.column === column ? sort.descending ? "↓" : "↑" : "↕"}</span></button>;

  function positionPanel() {
    if (!trigger.current || !panel.current) return;
    const anchor = trigger.current.getBoundingClientRect();
    const view = document.documentElement;
    if (matchMedia("(max-width: 916px)").matches) {
      Object.assign(panel.current.style, { left: "", top: "", maxHeight: "" });
      return;
    }
    const margin = 10;
    const width = Math.min(550, view.clientWidth - 2 * margin);
    const left = Math.max(margin, Math.min(anchor.left + margin, view.clientWidth - width - margin));
    const top = Math.max(margin, Math.min(anchor.bottom + 4, view.clientHeight - 260));
    Object.assign(panel.current.style, { left: `${left}px`, top: `${top}px`, maxHeight: `${view.clientHeight - top - margin}px` });
  }

  useEffect(() => {
    if (!open) return;
    window.addEventListener("resize", positionPanel);
    window.addEventListener("scroll", positionPanel, true);
    return () => {
      window.removeEventListener("resize", positionPanel);
      window.removeEventListener("scroll", positionPanel, true);
    };
  }, [open]);

  return (
    <>
      <button ref={trigger} type="button" popoverTarget={id} onClick={positionPanel} aria-label={`${t("Pilih market")}: ${label(selected)}`} className={`market-picker-trigger ${className}`}>
        {(spot || starred.includes(selected)) && <span aria-hidden="true" className="market-picker-trigger-star text-color-013">★</span>}
        <img src={marketIcon(selected)} width="16" height="16" alt="" />
        <strong className="font-semibold">{spot || cfd ? label(selected) : selected}</strong>
        <svg className="market-picker-chevron" width="14" height="14" viewBox="0 0 16 16" fill="none" aria-hidden="true"><path d="m4 6 4 4 4-4" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" /></svg>
      </button>
      <div ref={panel} popover="auto" id={id} className="market-picker-panel" role="region" aria-label={t("Daftar market")} onToggle={(event) => { setOpen(event.newState === "open"); if (event.newState === "closed") setQuery(""); }}>
        <div className="market-picker-heading"><h2>{en ? "Markets" : "Pasar"}</h2><button type="button" aria-label={en ? "Close market picker" : "Tutup pemilih pasar"} popoverTarget={id} popoverTargetAction="hide">×</button></div>
        <label className="market-picker-search">
          <svg width="16" height="16" viewBox="0 0 20 20" fill="none" aria-hidden="true"><circle cx="8.5" cy="8.5" r="5.5" stroke="currentColor" strokeWidth="1.5" /><path d="m13 13 4 4" stroke="currentColor" strokeWidth="1.5" /></svg>
          <input type="search" autoFocus placeholder={t("Cari market")} aria-label={t("Cari market")} value={query} onChange={(event) => setQuery(event.currentTarget.value)} />
        </label>
        <div role="group" aria-label={t("Kategori market")} className="market-picker-categories">
          {(cfd ? referenceCategories : categories).map(item => <button key={item} type="button" aria-pressed={category === item} onClick={() => setCategory(item)}>{item === "Watchlist" && !en ? "Favorit" : item}</button>)}
        </div>
        {!cfd && category === "Watchlist" && <div role="group" aria-label={t("Kategori Watchlist")} className="market-picker-categories">
          {(["Spot", "Futures"] as const).map(item => <button key={item} type="button" aria-pressed={watchCategory === item} onClick={() => setWatchCategory(item)}>{item}</button>)}
        </div>}
        {futures && <div className="market-picker-settlement">Futures USDT-M</div>}
        <div className="market-picker-columns" role="group" aria-label={en ? "Sort markets" : "Urutkan pasar"}>
          <div>{sortButton(0, en ? "Coin" : "Koin")} / {sortButton(3, "volume")}</div>
          {sortButton(1, cfd ? (en ? "Reference mark" : "Mark acuan") : en ? "Last price" : "Harga terakhir")}{sortButton(2, "24h %")}
        </div>
        <ul className="market-picker-rows" aria-label={t("Daftar market")}>{rows.map(({ symbol: code, price, change, volume, indicative }) => <li key={code} data-current={code === selected && tab === market || undefined}>
          <button className="market-picker-star" type="button" aria-label={`${en ? "Favorite" : "Favorit"} ${label(code, tab)}`} aria-pressed={starred.includes(code)} onClick={() => setStarred(starred.includes(code) ? starred.filter(item => item !== code) : [...starred, code])}>{starred.includes(code) ? "★" : "☆"}</button>
          <LocalizedLink href={href(code)} aria-current={code === selected && tab === market ? "page" : undefined} onClick={() => panel.current?.hidePopover()}>
            <img src={marketIcon(code)} width={24} height={24} alt="" />
            <span className="market-picker-name"><strong>{rowLabel(code)} {futures ? <small>Perpetual</small> : indicative ? <small>{en ? "Indicative" : "Acuan"}</small> : null}</strong><span>{volume === "—" ? volume : `${volume} ${quote}`}</span></span>
            <span className="market-picker-price">{price}</span><span className={`market-picker-change ${change.startsWith("-") ? "text-color-004" : change.startsWith("+") ? "text-accent" : "text-muted-foreground"}`}>{change}</span>
          </LocalizedLink>
        </li>)}</ul>
        {!rows.length && <p className="p-4 text-center text-xs text-muted-foreground" role="status"><Copy text={"Tidak ada market yang cocok."} /></p>}
      </div>
    </>
  );
}
