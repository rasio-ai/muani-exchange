"use client";
import { Copy, LocalizedLink, useCopy, useLocale } from "./locale";
import { accountApi, guardAccountSession, type SpotFill, type SpotOrder, type Wallet } from "../../lib/api";
import { spotOrderAmounts, spotQuantity, spotWalletAmounts } from "../../lib/spot-activity";
import { useEffect, useId, useRef, useState, type ReactNode } from "react";
import { AssetCoin, BalanceVisibility, HiddenValue, useBalanceVisibility } from "./asset-ui";
import "./spot-activity.css";
const tabs = [
    { label: "Aset", columns: ["Aset", "Total", "Tersedia", "Locked", "Total (IDR)"], empty: "Tidak ada aset." },
    { label: "Open Order", columns: ["Waktu", "Market", "Posisi", "Tipe", "Harga (USDT)", "Jumlah", "Terpenuhi", "ID Order", "Aksi"], empty: "Tidak ada order terbuka." },
    { label: "Riwayat Order", columns: ["Waktu", "Market", "Posisi", "Tipe", "Harga (USDT)", "Jumlah", "Terpenuhi", "ID Order", "Status"], empty: "Belum ada riwayat order." },
    { label: "Riwayat Trading", columns: ["Waktu", "Market", "Posisi", "Harga (USDT)", "Jumlah", "Total (USDT)", "Total Biaya", "ID Order", "ID Trade"], empty: "Belum ada riwayat trading." },
] as const;
const historyLabels = [["Order terbuka", "Open Orders"], ["Riwayat order", "Order History"], ["Riwayat trade", "Trade History"]] as const;
const terminalColumns = [
  ["Aset", "Total", "Tersedia", "Terkunci", "Estimasi (IDR)"],
  ["Waktu", "Pasangan", "Sisi / Tipe", "Harga", "Jumlah", "Terisi", "Aksi"],
  ["Waktu", "Pasangan", "Sisi / Tipe", "Harga", "Jumlah", "Terisi", "Status"],
  ["Waktu", "Pasangan / Sisi", "Harga", "Jumlah", "Total", "Biaya", "ID Order"],
] as const;
const terminalColumnsEn = [
  ["Asset", "Total", "Available", "Locked", "Est. value (IDR)"],
  ["Time", "Pair", "Side / Type", "Price", "Amount", "Filled", "Action"],
  ["Time", "Pair", "Side / Type", "Price", "Amount", "Filled", "Status"],
  ["Time", "Pair / Side", "Price", "Amount", "Total", "Fee", "Order ID"],
] as const;
const states: Record<string, readonly [string, string, string]> = {
  TRADING: ["Aktif", "Open", "open"], COMPLETED: ["Selesai", "Completed", "filled"],
  CANCELED: ["Dibatalkan", "Canceled", "muted"], OVERTIMED: ["Kedaluwarsa", "Expired", "muted"],
};
const emptyFilters = { type: "", pair: "", side: "" };
const initialSearch = { draft: emptyFilters, applied: emptyFilters };

export default function TradeActivity({ children, pair, revision = 0, fx, prices, historyPage = false, className = "" }: {
  children?: ReactNode; pair: string; revision?: number; fx?: number | null; historyPage?: boolean; className?: string;
  prices?: Record<string, { close: number }>;
}) {
  const t = useCopy();
  const en = useLocale() === "en";
  const id = useId();
  const firstTab = historyPage ? 1 : 0;
  const [active, setActive] = useState(firstTab);
  const [allMarkets, setAllMarkets] = useState(true);
  const [hideCanceled, setHideCanceled] = useState(false);
  const [hideZero, setHideZero] = useState(false);
  const { hidden: hideBalances, toggle: toggleBalances } = useBalanceVisibility();
  const [search, setSearch] = useState(initialSearch);
  const [snapshot, setSnapshot] = useState<{ tab: number; revision: number; reload: number; state: "ready" | "guest" | "error"; data: (Wallet | SpotOrder | SpotFill)[]; sameSession: () => boolean }>();
  const [reload, setReload] = useState(0);
  const [canceling, setCanceling] = useState<string | null>(null);
  const cancelPendingReload = useRef<number | null>(null);
  const [cancelError, setCancelError] = useState(false);
  const tabLabel = (index: number) => historyPage ? historyLabels[index - 1][en ? 1 : 0]
    : en ? ["Assets", "Open Orders", "Order History", "Trade History"][index] : tabs[index].label;
  const terminalHeaders = en ? terminalColumnsEn[active] : terminalColumns[active];
  const selectTab = (index: number) => {
    if (historyPage && active !== index) setSearch(initialSearch);
    setActive(index);
    setCancelError(false);
  };
  useEffect(() => {
    const controller = new AbortController();
    const sameSession = guardAccountSession();
    const isCurrent = () => !controller.signal.aborted && sameSession();
    const endpoint = (["wallets", "orders", "history", "fills"] as const)[active];
    let timer: ReturnType<typeof setTimeout>;
    function stop() { controller.abort(); clearTimeout(timer); }
    function sessionChanged() {
      if (controller.signal.aborted || sameSession()) return;
      stop();
      setSnapshot(undefined);
      setSearch(initialSearch);
      setCancelError(false);
      setReload(value => value + 1);
    }
    async function load() {
      try {
        const data = await accountApi<(Wallet | SpotOrder | SpotFill)[]>(endpoint, undefined, AbortSignal.any([controller.signal, AbortSignal.timeout(10_000)]));
        if (!Array.isArray(data)) throw new Error("unavailable");
        if (isCurrent()) setSnapshot({ tab: active, revision, reload, state: "ready", data, sameSession });
      } catch (error) {
        if (isCurrent()) setSnapshot({ tab: active, revision, reload, state: (error as Error).message === "session" ? "guest" : "error", data: [], sameSession });
      } finally {
        if (isCurrent()) timer = setTimeout(load, 5000);
        else sessionChanged();
      }
    }
    window.addEventListener("muani-session", sessionChanged);
    window.addEventListener("storage", sessionChanged);
    void load();
    return () => {
      stop();
      window.removeEventListener("muani-session", sessionChanged);
      window.removeEventListener("storage", sessionChanged);
    };
  }, [active, revision, reload, historyPage]);
  const current = snapshot?.tab === active && snapshot.sameSession?.() !== false ? snapshot : undefined;
  const data = current?.data ?? [];
  const { applied, draft } = search;
  // Keep the selected pair if it leaves the latest loaded page during polling.
  const pairs = historyPage ? [...new Set([draft.pair, ...data.flatMap(row => "symbol" in row ? [row.symbol] : [])])].filter(Boolean).sort() : [];
  const rows = data.filter(row => {
    if (!("symbol" in row)) return !hideZero || hideBalances || spotQuantity(row.balance) !== 0 || spotQuantity(row.frozenBalance) !== 0;
    if (!allMarkets && row.symbol !== pair) return false;
    if (hideCanceled && active === 2 && "status" in row && row.status === "CANCELED") return false;
    return !historyPage || ((!applied.type || ("type" in row && row.type === applied.type)) &&
      (!applied.pair || row.symbol === applied.pair) && (!applied.side || row.direction === applied.side));
  });
  const noMatches = current?.state === "ready" && data.length > 0 && rows.length === 0;
  const hasRows = current?.state === "ready" && rows.length > 0;
  const fullView = active === 0 ? "/pro/id/wallet" : "/pro/id/history/spot/openorders";
  const cancelReady = current?.state === "ready" && current.reload === reload && current.revision === revision && cancelPendingReload.current !== reload;
  const cellPadding = "px-3 first:pl-0 last:pr-0";
  const locale = !historyPage && en ? "en-GB" : "id-ID";
  const localized = new Intl.NumberFormat(locale, { maximumFractionDigits: 8 });
  const rupiah = new Intl.NumberFormat(locale, { maximumFractionDigits: 2 });
  const amount = (value: unknown) => (typeof value === "number" || typeof value === "string") && Number.isFinite(Number(value)) ? localized.format(Number(value)) : "—";
  const quantity = (value: unknown, unit?: string, idr = false) => {
    const digit = spotQuantity(value);
    if (digit === null) return "—";
    const format = idr ? rupiah : localized;
    const min = idr ? 0.01 : 1e-8;
    const text = digit > 0 && digit < min ? `<${format.format(min)}` : format.format(digit);
    return unit ? `${text} ${unit}` : text;
  };
  const privateValue = (text: string) => hideBalances ? <HiddenValue en={en} /> : text;
  const at = (time: number) => Number.isFinite(time) && time > 0 && time < 8.64e15 ? new Date(time).toLocaleString(locale, { timeZone: "Asia/Jakarta" }) : "—";
  async function cancel(orderId: string) {
    const sameSession = current?.sameSession;
    if (canceling || active !== 1 || !cancelReady || !sameSession?.() || cancelPendingReload.current === reload) return;
    cancelPendingReload.current = reload;
    setCanceling(orderId);
    setCancelError(false);
    try { await accountApi("cancel", { orderId }); }
    catch { if (sameSession?.() !== false) setCancelError(true); }
    finally {
      setCanceling(null);
      if (sameSession?.() !== false) setReload(value => value + 1);
    }
  }
  function cancelButton(row: SpotOrder) {
    return <button type="button" disabled={canceling !== null || !cancelReady || (!historyPage && row.status !== "TRADING")} className={historyPage ? "text-primary underline disabled:opacity-50" : "spot-activity-cancel"}
      onClick={() => void cancel(row.orderId)}>{canceling === row.orderId && !historyPage ? (en ? "Canceling…" : "Membatalkan…") : t("Batalkan")}</button>;
  }
  function historyCells(row: SpotOrder | SpotFill) {
    const side = t(row.direction === "BUY" ? "Beli" : "Jual");
    if ("fee" in row) return [at(row.time), row.symbol, side, amount(row.price), amount(row.amount), amount(row.turnover), amount(row.fee), row.orderId, row.tradeId ?? "—"];
    const marketOrder = row.type === "MARKET_PRICE";
    return [at(row.time), row.symbol, side, marketOrder ? "Market" : "Limit", marketOrder ? "—" : amount(row.price),
      `${amount(row.amount)} ${marketOrder && row.direction === "BUY" ? "USDT" : row.symbol.split("/")[0]}`, amount(row.tradedAmount), row.orderId,
      active === 1 ? cancelButton(row) : row.status];
  }
  function terminalCells(row: Wallet | SpotOrder | SpotFill) {
    if ("unit" in row) {
      const { total, available, locked, idr } = spotWalletAmounts(row, prices, fx);
      return [<div className="spot-activity-asset"><AssetCoin unit={row.unit} /><strong>{row.unit}</strong></div>,
        privateValue(quantity(total)), privateValue(quantity(available)), privateValue(quantity(locked)), privateValue(quantity(idr, "IDR", true))];
    }
    const buy = row.direction === "BUY";
    const side = <span className="spot-activity-side" data-buy={buy}>{t(buy ? "Beli" : "Jual")}</span>;
    const idCell = (value: string, label: string) => <span className="spot-activity-id" title={`${label}: ${value}`}>{value || "—"}</span>;
    if ("fee" in row) {
      const [asset, quote] = row.symbol.split("/");
      return [at(row.time), <div className="spot-activity-stack"><strong>{row.symbol}</strong>{side}</div>, quantity(row.price, quote),
        quantity(row.amount, asset), quantity(row.turnover, quote), quantity(row.fee, buy ? asset : quote),
        <div className="spot-activity-stack">{idCell(row.orderId, "Order ID")}{row.tradeId && idCell(row.tradeId, "Trade ID")}</div>];
    }
    const { quote, unit, requested, filled } = spotOrderAmounts(row);
    const state = states[row.status];
    return [at(row.time), <div className="spot-activity-stack"><strong>{row.symbol}</strong>{idCell(row.orderId, "Order ID")}</div>,
      <div className="spot-activity-stack">{side}<small>{row.type === "MARKET_PRICE" ? "Market" : "Limit"}</small></div>,
      row.type === "MARKET_PRICE" ? "—" : quantity(row.price, quote), quantity(requested, unit), quantity(filled, unit),
      active === 1 ? cancelButton(row) : <span className="spot-activity-badge" data-status={state?.[2]}>{state?.[en ? 1 : 0] ?? row.status ?? "—"}</span>];
  }
  function filterField(key: keyof typeof emptyFilters, label: string, options: readonly (readonly [string, string])[]) {
    return <label className="asset-order-field">
      <span>{label}</span>
      <select value={draft[key]} onChange={(event) => {
        const value = event.currentTarget.value;
        setSearch(state => ({ ...state, draft: { ...state.draft, [key]: value } }));
      }}>
        <option value="">{t("Semua")}</option>
        {options.map(([value, text]) => <option key={value} value={value}>{text}</option>)}
      </select>
    </label>;
  }
  return (
    <section className={historyPage ? "asset-order-panel w-full min-w-0" : `spot-activity ${className}`} aria-label={t("Aktivitas Spot")} data-tab={historyPage ? undefined : active}>
      <div className={historyPage ? undefined : "spot-activity-bar"}>
        <div role="tablist" aria-label={t("Aktivitas Spot")} className={historyPage ? "asset-order-tabs text-muted-foreground" : "spot-activity-tabs"}>
          {tabs.map(({ label }, index) => index >= firstTab && <button key={label} type="button" role="tab" id={`${id}-tab-${index}`} aria-controls={`${id}-panel-${index}`} aria-selected={active === index} tabIndex={active === index ? 0 : -1} onClick={() => selectTab(index)} onKeyDown={(event) => {
            const next = event.key === "Home" ? firstTab : event.key === "End" ? tabs.length - 1
              : event.key === "ArrowRight" ? (index === tabs.length - 1 ? firstTab : index + 1)
              : event.key === "ArrowLeft" ? (index === firstTab ? tabs.length - 1 : index - 1) : -1;
            if (next === -1) return;
            event.preventDefault();
            selectTab(next);
            document.getElementById(`${id}-tab-${next}`)?.focus();
          }}>{tabLabel(index)}</button>)}
        </div>
        {!historyPage && active === 0 && <div className="spot-activity-controls">
          <BalanceVisibility hidden={hideBalances} toggle={toggleBalances} />
          <label className="spot-activity-check"><input type="checkbox" checked={hideZero} disabled={hideBalances} onChange={(event) => setHideZero(event.currentTarget.checked)} />{en ? "Hide zero balances" : "Sembunyikan saldo nol"}</label>
        </div>}
        {active !== 0 && (!historyPage || pair || active === 2) && <div className={historyPage ? "flex flex-wrap items-center gap-x-3 py-1 text-xs font-semibold" : "spot-activity-controls"}>
          {pair && <button type="button" role="switch" aria-checked={allMarkets} className="flex items-center gap-2" onClick={() => setAllMarkets(!allMarkets)}>
            <span aria-hidden="true" className={`flex h-4 w-6 rounded-full p-0.5 ${allMarkets ? "justify-end bg-primary" : "bg-muted"}`}><span className="size-3 rounded-full bg-white" /></span><Copy text={"Lihat Semua Market"} /></button>}
          {active === 2 && <label className={historyPage ? "asset-check" : "spot-activity-check"}><input type="checkbox" checked={hideCanceled} onChange={(event) => setHideCanceled(event.currentTarget.checked)} /><Copy text={"Sembunyikan Order Batal"} /></label>}
        </div>}
      </div>
      {tabs.map(({ label, columns, empty }, index) => index >= firstTab && <div key={label} role="tabpanel" id={`${id}-panel-${index}`} aria-labelledby={`${id}-tab-${index}`} hidden={active !== index} tabIndex={0}>
        {active === index && <>
          {historyPage && <>
            <form className="asset-order-filters" aria-label={en ? "Order filters" : "Filter order"} aria-describedby={`${id}-filter-scope`} onSubmit={(event) => {
              event.preventDefault();
              setSearch(state => ({ ...state, applied: state.draft }));
            }} onReset={(event) => {
              event.preventDefault();
              setSearch(initialSearch);
              setAllMarkets(true);
              setHideCanceled(false);
            }}>
              {active !== 3 && filterField("type", t("Jenis order"), [["LIMIT_PRICE", "Limit"], ["MARKET_PRICE", "Market"]])}
              {filterField("pair", en ? "Trading pair" : "Pasangan trading", pairs.map(symbol => [symbol, symbol]))}
              {filterField("side", en ? "Side" : "Sisi", [["BUY", t("Beli")], ["SELL", t("Jual")]])}
              <button type="submit" className="asset-action asset-action-primary">{t("Cari")}</button>
              <button type="reset" className="asset-action">{en ? "Reset filters" : "Atur ulang filter"}</button>
            </form>
            <p id={`${id}-filter-scope`} className="py-2 text-xs text-muted-foreground">{en ? "Filters only use records loaded for this tab." : "Filter hanya berlaku untuk data yang dimuat di tab ini."}</p>
          </>}
          {cancelError && <p role="alert" className="px-6 py-3 text-xs text-color-004">{t("Status pembatalan belum diketahui. Periksa order aktif sebelum mencoba lagi.")}</p>}
          {historyPage || hasRows ? <div className={historyPage ? "asset-order-scroll" : "spot-activity-scroll"} role="region" aria-label={`${t("Tabel")} ${tabLabel(index)}`} tabIndex={0}>
            <table className={historyPage ? "w-full border-collapse whitespace-nowrap text-left text-xs leading-4" : "spot-activity-table"} role={historyPage ? undefined : "table"}>
              <thead className={historyPage ? "border-b border-border bg-color-006 text-muted-foreground" : undefined} role={historyPage ? undefined : "rowgroup"}><tr role={historyPage ? undefined : "row"}>{(historyPage ? columns : terminalHeaders).map((name) =>
                <th key={name} scope="col" role={historyPage ? undefined : "columnheader"} className={historyPage ? `py-3 font-medium ${cellPadding}` : undefined}>{historyPage ? t(name) : name}</th>)}</tr></thead>
              <tbody role={historyPage ? undefined : "rowgroup"}>{rows.map((row, i) => <tr key={"unit" in row ? row.unit : "fee" in row ? row.id ?? `${row.orderId}-${i}` : row.orderId}
                role={historyPage ? undefined : "row"} className={historyPage ? "border-b border-border tabular-nums" : undefined}>
                {(historyPage ? historyCells(row as SpotOrder | SpotFill) : terminalCells(row)).map((cell, column) => <td key={column} role={historyPage ? undefined : "cell"}
                  className={historyPage ? `py-2 ${cellPadding}` : undefined}>
                  {!historyPage && <span className="spot-activity-mobile-label" aria-hidden="true">{terminalHeaders[column]}</span>}{cell}
                </td>)}
              </tr>)}</tbody>
            </table>
          </div> : null}
          {historyPage ? (!rows.length && <div className="asset-order-empty grid text-center text-xs text-muted-foreground" role="status">
            {current?.state === "guest" ? <LocalizedLink href="/pro/id/login" className="text-primary underline">{t("Login untuk melihat akun.")}</LocalizedLink>
              : current?.state === "error" ? <button type="button" className="underline" onClick={() => setReload(value => value + 1)}>{t("Data akun belum tersedia. Coba lagi.")}</button>
              : noMatches ? (en ? "No matching results." : "Tidak ada hasil yang cocok.") : t(!current ? "Memuat akun…" : empty)}
          </div>) : hasRows ? <div className="spot-activity-footer">
            <span>{active === 0 ? (en ? "IDR values are estimates." : "Nilai IDR merupakan estimasi.")
              : active === 3 ? (en ? "Fills from recently loaded orders · WIB" : "Eksekusi dari order terbaru · WIB")
              : (en ? "Recently loaded orders · WIB" : "Order terbaru yang dimuat · WIB")}</span>
            <LocalizedLink href={fullView}>{active === 0 ? (en ? "Open Wallet" : "Buka Wallet") : (en ? "Spot order center" : "Pusat order Spot")} <span aria-hidden="true">›</span></LocalizedLink>
          </div> : <div className="spot-activity-empty">
            <span className="spot-activity-state-icon" aria-hidden="true"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
              <path d={active === 0 ? "M4 6h16v13H4zM4 9h16m-5 5h2" : "M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6m-6 4h6"} />
            </svg></span>
            <p role="status">{!current ? (en ? "Loading Spot activity…" : "Memuat aktivitas Spot…")
              : current.state === "guest" ? (en ? "Log in to view your Spot activity." : "Login untuk melihat aktivitas Spot.")
              : current.state === "error" ? (en ? "Could not load Spot activity." : "Aktivitas Spot belum dapat dimuat.")
              : noMatches ? (en ? "No results match the filters." : "Tidak ada hasil yang cocok dengan filter.") : t(empty)}</p>
            {current?.state === "guest" ? <LocalizedLink href="/pro/id/login" className="spot-activity-cta">{t("Login")}</LocalizedLink>
              : current?.state === "error" ? <button type="button" className="spot-activity-cta" onClick={() => setReload(value => value + 1)}>{en ? "Try again" : "Coba lagi"}</button>
              : noMatches ? <button type="button" className="spot-activity-cta" onClick={() => { setAllMarkets(true); setHideCanceled(false); setHideZero(false); }}>{en ? "Reset filters" : "Atur ulang filter"}</button> : null}
          </div>}
        </>}
      </div>)}
      {children}
    </section>
  );
}
