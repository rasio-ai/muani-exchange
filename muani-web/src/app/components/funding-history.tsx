"use client";

import { useEffect, useId, useState } from "react";
import { accountApi, guardAccountSession } from "../../lib/api";
import { BalanceVisibility, useBalanceVisibility } from "./asset-ui";
import { LocalizedLink, useLocale } from "./locale";

type LedgerRow = { id: number; amount: number | string; createTime: string; symbol: string };
type FundingRow = LedgerRow & { fee: number | string; type: number };
type Wallet = "SPOT" | "SWAP";
type TransferRow = LedgerRow & { from: Wallet; to: Wallet; symbol: "USDT" };
const tabs = ["funding", "transfers"] as const;
const emptyFilters = { asset: "", type: "", from: "" };
type Tab = typeof tabs[number];
type Result = (FundingRow | TransferRow)[] | "guest" | "error";

function isLedgerRow(value: unknown, tab: Tab): value is FundingRow | TransferRow {
  if (!value || typeof value !== "object") return false;
  const row = value as Partial<FundingRow & TransferRow>;
  const decimal = (n: unknown) => typeof n === "number" ? Number.isFinite(n) : typeof n === "string" && /^[+-]?\d+(?:\.\d+)?(?:e[+-]?\d+)?$/i.test(n);
  if (!Number.isSafeInteger(row.id) || typeof row.symbol !== "string" || !row.symbol.trim() ||
    typeof row.createTime !== "string" || !row.createTime.trim() || !decimal(row.amount)) return false;
  if (tab === "funding") return Number.isInteger(row.type) && decimal(row.fee);
  const wallet = (name: unknown) => name === "SPOT" || name === "SWAP";
  return row.symbol === "USDT" && !("type" in row) && !("fee" in row) && wallet(row.from) && wallet(row.to);
}

function HistoryTable({ tab, label, labelledBy, historyPage = false }: { tab: Tab; label: string; labelledBy: string; historyPage?: boolean }) {
  const en = useLocale() === "en";
  const [snapshot, setSnapshot] = useState<{ result: Result; sameSession: () => boolean }>();
  const [retry, setRetry] = useState(0);
  const [selection, setSelection] = useState(emptyFilters);
  const { asset, type, from } = selection;

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12_000)]);
    const sameSession = guardAccountSession();
    const current = () => !controller.signal.aborted && sameSession();
    function sync() {
      if (controller.signal.aborted || sameSession()) return;
      controller.abort();
      setSnapshot(undefined);
      setSelection(emptyFilters);
      setRetry(value => value + 1);
    }
    window.addEventListener("muani-session", sync);
    window.addEventListener("storage", sync);
    accountApi<unknown>(tab, undefined, signal).then(data => {
      signal.throwIfAborted();
      if (!Array.isArray(data) || !data.every(row => isLedgerRow(row, tab))) throw new Error("invalid history");
      if (current()) setSnapshot({ result: data, sameSession });
    }).catch(error => {
      if (current()) setSnapshot({ result: error instanceof Error && error.message === "session" ? "guest" : "error", sameSession });
    }).finally(sync);
    return () => {
      controller.abort();
      window.removeEventListener("muani-session", sync);
      window.removeEventListener("storage", sync);
    };
  }, [tab, retry]);

  const result = snapshot?.sameSession() ? snapshot.result : undefined;
  const rows = Array.isArray(result) ? result : undefined;
  const assets = [...new Set(rows?.map(row => row.symbol))].sort();
  const visible = rows?.filter(row => (!asset || row.symbol === asset) &&
    (!type || ("type" in row && String(row.type) === type)) && (!from || ("from" in row && row.from === from)));
  const typeLabel = (kind: number) => {
    if (kind === 0) return "Deposit";
    if (kind === 1) return en ? "Withdrawal" : "Penarikan";
    if (kind === 2) return "Transfer";
    return en ? `Type ${kind}` : `Tipe ${kind}`;
  };
  const columns = {
    asset: en ? "Asset" : "Aset", type: en ? "Type" : "Tipe", from: en ? "From" : "Dari", to: en ? "To" : "Ke",
    time: `${en ? "Time" : "Waktu"}${tab === "funding" ? " (UTC+8)" : ""}`,
    amount: en ? "Amount" : "Jumlah", fee: en ? "Fee" : "Biaya", id: "ID",
  };
  const order: (keyof typeof columns)[] = tab === "funding" ? ["asset", "amount", "type", "fee", "time", "id"]
    : historyPage ? ["asset", "amount", "from", "to", "time", "id"] : ["asset", "from", "to", "time", "amount", "id"];
  const sticky = "first:sticky first:left-0 first:bg-background";
  const cell = historyPage ? `px-2 first:pl-0 last:pr-0 ${sticky}` : `px-3 py-3 ${sticky} sm:px-4`;
  const identity = historyPage ? " min-w-[4rem] max-w-32 whitespace-normal wrap-anywhere" : "";
  const right = (column: typeof order[number]) => column === "amount" || column === "fee" || column === "time" || column === "id" ? " text-right" : "";
  const walletLabel = (wallet: Wallet) => wallet === "SPOT" ? "Spot" : "Futures";
  const stateClass = "asset-order-empty grid px-4 py-4 text-center text-xs text-muted-foreground";
  const field = (key: keyof typeof emptyFilters, name: string, all: string, options: [string, string][]) => <label className="asset-order-field">{name}
    <select value={selection[key]} disabled={!rows?.length} onChange={event => setSelection({ ...selection, [key]: event.currentTarget.value })}>
      <option value="">{all}</option>
      {options.map(([value, text]) => <option key={value} value={value}>{text}</option>)}
    </select>
  </label>;
  const error = result === "error" || (!historyPage && result === "guest");
  const scope = `${labelledBy}-scope`;
  const note = en ? "Shows only the records returned by the server." : "Hanya menampilkan catatan yang dikirim oleh server.";
  const loading = en ? "Loading transaction history…" : "Memuat riwayat transaksi…";
  const empty = en ? "No transactions returned." : "Tidak ada transaksi yang diterima.";
  const message = !rows ? loading : rows.length ? (en ? "No records match these filters." : "Tidak ada catatan yang cocok dengan filter.")
    : tab === "funding" ? (en ? "No deposit or withdrawal records returned." : "Tidak ada riwayat deposit atau penarikan yang diterima.")
      : (en ? "No transfer records returned." : "Tidak ada catatan transfer yang diterima.");

  return <div className={historyPage ? undefined : "mt-4"}>
    {historyPage ? <>
      {/* ponytail: filter only the returned batch; add server-backed paging if the full ledger is needed. */}
      <div className="asset-order-filters" role="group" aria-label={en ? "Transaction filters" : "Filter transaksi"} aria-describedby={scope}>
        {tab === "funding" ? <>
          {field("asset", en ? "Asset" : "Aset", en ? "All assets" : "Semua aset", assets.map(symbol => [symbol, symbol]))}
          {field("type", en ? "Type" : "Tipe", en ? "All types" : "Semua tipe", [0, 1].map(kind => [String(kind), typeLabel(kind)]))}
        </> : field("from", en ? "From" : "Dari", en ? "All accounts" : "Semua akun", [["SPOT", "Spot"], ["SWAP", "Futures"]])}
        <button type="button" className="asset-action asset-order-reset max-[916px]:justify-self-start" onClick={() => setSelection(emptyFilters)} disabled={!rows?.length}>{en ? "Reset filters" : "Atur ulang filter"}</button>
      </div>
      <p id={scope} className="py-2 text-xs text-muted-foreground">{note}</p>
    </> : <div className="mb-3 flex flex-wrap items-center gap-x-3 gap-y-2">
      {rows && <p className="text-sm text-muted-foreground">{note}</p>}
    </div>}
    <div className={historyPage ? undefined : "rounded-sm border border-border"}>
      <div className={historyPage ? "asset-order-scroll" : "overflow-x-auto"} role="region" aria-labelledby={labelledBy} tabIndex={0}>
        <table aria-label={label} className="w-full border-collapse whitespace-nowrap text-left text-sm tabular-nums">
          <thead className="border-b border-border text-muted-foreground"><tr>
            {order.map(key => <th key={key} scope="col" className={`${cell} text-xs font-medium${key === "asset" ? identity : right(key)}`}>{columns[key]}</th>)}
          </tr></thead>
          <tbody>{visible?.map(row => {
            const values = { amount: row.amount, time: row.createTime, id: row.id,
              ...("type" in row ? { type: typeLabel(row.type), fee: row.fee } : { from: walletLabel(row.from), to: walletLabel(row.to) }) };
            return <tr key={row.id} className="border-b border-border last:border-b-0">
              {order.map(key => key === "asset" ? <th key={key} scope="row" className={`${cell} text-left font-medium${identity}`}>{row.symbol}</th>
                : <td key={key} className={`${cell}${right(key)}${historyPage && key === "amount" ? " font-semibold" : ""}`}>{values[key]}</td>)}
            </tr>;
          })}</tbody>
        </table>
      </div>
      {error ? <div className={historyPage ? stateClass : "px-4 py-4"} role="alert">
        {en ? "Could not load transaction history." : "Riwayat transaksi tidak dapat dimuat."}{" "}
        <button type="button" className={`min-h-11 px-2 underline${historyPage ? "" : " sm:min-h-9"}`} onClick={() => { setSnapshot(undefined); setRetry(value => value + 1); }}>{en ? "Retry" : "Coba lagi"}</button>
      </div> : historyPage ? !visible?.length && <div className={stateClass} role="status">
        {result === "guest" ? <LocalizedLink href="/pro/id/login" className="text-primary underline">{en ? "Log in to view your history." : "Login untuk melihat riwayat."}</LocalizedLink> : <>
          {rows && <svg viewBox="0 0 60 60" width="60" height="60" aria-hidden="true"><path d="M13 29 20 16h20l7 13v18H13Z" fill="var(--color-005)" stroke="var(--border)" strokeWidth="2" /><path d="M13 29h10l3 6h8l3-6h10M30 9v4M19 8l3 4m19-4-3 4" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" /></svg>}
          <p>{message}</p>
        </>}
      </div> : !visible?.length && <p className="px-4 py-6 text-muted-foreground" role="status">
        {rows ? empty : loading}
      </p>}
    </div>
  </div>;
}

export function TransferRecords({ title = true }: { title?: boolean }) {
  const id = useId();
  const en = useLocale() === "en";
  const label = en ? "Transfer records" : "Catatan transfer";
  return <section><h3 id={id} className={title ? "text-base font-semibold" : "sr-only"}>{label}</h3><HistoryTable tab="transfers" label={label} labelledBy={id} /></section>;
}

export default function FundingHistory() {
  const en = useLocale() === "en";
  const id = useId();
  const { hidden, toggle } = useBalanceVisibility();
  const [active, setActive] = useState<Tab>("funding");
  const labels = { funding: en ? "Deposits & withdrawals" : "Deposit & Penarikan", transfers: "Transfer" };

  return <section data-ui className="asset-order-panel w-full min-w-0 bg-background text-sm text-foreground" aria-label={en ? "Funding history" : "Riwayat dana"}>
    <div className="flex min-w-0 items-center justify-between gap-3 border-b border-border [&>.asset-eye]:size-11!">
      <div role="tablist" aria-label={en ? "Transaction history" : "Riwayat transaksi"} className="asset-order-tabs min-w-0 text-muted-foreground">
        {tabs.map(tab => <button key={tab} id={`${id}-${tab}`} type="button" role="tab" aria-selected={active === tab} aria-controls={`${id}-${tab}-panel`} tabIndex={active === tab ? 0 : -1}
          className="hover:text-foreground focus-visible:-outline-offset-2!" onClick={() => setActive(tab)} onKeyDown={event => {
            const next = event.key === "Home" ? "funding" : event.key === "End" ? "transfers"
              : event.key === "ArrowLeft" || event.key === "ArrowRight" ? (tab === "funding" ? "transfers" : "funding") : null;
            if (!next) return;
            event.preventDefault();
            setActive(next);
            document.getElementById(`${id}-${next}`)?.focus();
          }}>{labels[tab]}</button>)}
      </div>
      <BalanceVisibility hidden={hidden} toggle={toggle} />
    </div>
    {tabs.map(tab => <div key={tab} id={`${id}-${tab}-panel`} role="tabpanel" aria-labelledby={`${id}-${tab}`} hidden={active !== tab} tabIndex={hidden ? 0 : undefined}>
      {active === tab && (hidden ? <p className="asset-order-empty grid px-4 py-4 text-center text-xs text-muted-foreground" role="status">{en ? "History hidden." : "Riwayat disembunyikan."}</p>
        : <HistoryTable tab={tab} label={labels[tab]} labelledBy={`${id}-${tab}`} historyPage />)}
    </div>)}
  </section>;
}
