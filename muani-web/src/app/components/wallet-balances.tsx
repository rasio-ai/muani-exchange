"use client";

import { useEffect, useId, useState, type ReactNode } from "react";
import { AssetCoin, BalanceVisibility, HiddenValue, useBalanceVisibility } from "./asset-ui";
import { accountApi, futuresUsdtAmount, futuresUsdtTotal, guardAccountSession, isPooledFuturesSymbol, legacyFuturesWallets, pooledFuturesSymbols, type FuturesUsdtAccount, type FuturesWallet, type Wallet } from "../../lib/api";
import { freshMark, futuresSummary, MARK_STALE_MS, nonnegative, positionSide, type FuturesMark } from "../../lib/futures";
import { useMarketFeed } from "../../lib/market-feed";
import { LocalizedLink, useCopy, useLocale } from "./locale";
import { useFuturesUsdt } from "./use-futures-usdt";
import "./futures-wallet.css";

type Balances<T> = T[] | "loading" | "error";

function quantity(value: unknown) {
  if (typeof value !== "number" && (typeof value !== "string" || !/^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(value))) return null;
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

function totalBalance({ balance, frozenBalance }: Pick<Wallet, "balance" | "frozenBalance">) {
  const available = quantity(balance);
  const locked = quantity(frozenBalance);
  return available === null || locked === null ? null : quantity(available + locked);
}

function sum(values: (number | null)[]) {
  let total = 0;
  for (const value of values) {
    if (value === null) return null;
    total += value;
  }
  return quantity(total);
}

export default function WalletBalances({ futuresView }: { futuresView: boolean }) {
  const en = useLocale() === "en";
  const t = useCopy();
  const { spotValuation, spotCatalogStatus, futures: quotes, retryMarkets } = useMarketFeed(true);
  const { quotes: spot, fx } = spotValuation;
  const [wallets, setWallets] = useState<Balances<Wallet>>("loading");
  const [futures, setFutures] = useState<Balances<FuturesWallet>>("loading");
  const [revision, setRevision] = useState(0);
  const usdtAccount = useFuturesUsdt(revision, futuresView);
  const [isCurrent, setIsCurrent] = useState<() => boolean>();
  const current = isCurrent?.() === true;
  const [search, setSearch] = useState("");
  const [hideZero, setHideZero] = useState(false);
  const { hidden, toggle } = useBalanceVisibility();
  const [ascending, setAscending] = useState(false);
  const titleId = useId();

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12000)]);
    const sameSession = guardAccountSession();
    const canSet = () => !controller.signal.aborted && sameSession();
    setIsCurrent(() => sameSession);
    const sync = () => {
      if (sameSession() || controller.signal.aborted) return;
      controller.abort();
      setWallets("loading"); setFutures("loading");
      setRevision(value => value + 1);
    };
    window.addEventListener("muani-session", sync);
    window.addEventListener("storage", sync);
    if (futuresView) {
      setFutures("loading");
      accountApi<FuturesWallet[]>("futures-wallets", undefined, signal).then(rows => {
        if (canSet()) setFutures(Array.isArray(rows) && rows.every(row => Number.isSafeInteger(row?.id) && row.id > 0 &&
          typeof row.symbol === "string" && /^[A-Z0-9]{1,24}\/USDT$/.test(row.symbol)) && new Set(rows.map(row => row.symbol)).size === rows.length ? rows : "error");
      }).catch(() => { if (canSet()) setFutures("error"); });
    } else {
      setWallets("loading");
      accountApi<Wallet[]>("wallets", undefined, signal).then(rows => {
        if (canSet()) setWallets(Array.isArray(rows) && rows.every(row =>
          typeof row?.unit === "string" && /^[a-z0-9]{1,24}$/i.test(row.unit) && totalBalance(row) !== null) ? rows : "error");
      }).catch(() => { if (canSet()) setWallets("error"); });
    }
    return () => {
      controller.abort();
      window.removeEventListener("muani-session", sync);
      window.removeEventListener("storage", sync);
    };
  }, [revision, futuresView]);

  const usdtRate = spot["USDT/IDR"]?.close ?? fx;
  const spotReady = current && Array.isArray(wallets);
  const assets = spotReady ? wallets.map(row => {
    const unit = row.unit.trim().toUpperCase();
    const total = totalBalance(row);
    const usdtPrice = spot[`${unit}/USDT`]?.close;
    const rate = unit === "IDR" ? 1 : unit === "USDT" ? usdtRate
      : spot[`${unit}/IDR`]?.close ?? (usdtPrice && usdtRate ? usdtPrice * usdtRate : null);
    return { ...row, unit, total, value: total === 0 ? 0 : total === null || rate === null ? null : quantity(total * rate) };
  }) : [];
  const query = search.trim().toUpperCase();
  const visibleAssets = assets.filter(row => row.unit.includes(query) &&
    (hidden || !hideZero || quantity(row.balance) !== 0 || quantity(row.frozenBalance) !== 0)).sort((a, b) => {
    if (hidden) return a.unit.localeCompare(b.unit);
    if (a.value === null && b.value !== null) return 1;
    if (b.value === null && a.value !== null) return -1;
    return (ascending ? 1 : -1) * ((a.value ?? 0) - (b.value ?? 0)) || a.unit.localeCompare(b.unit);
  });
  const unpriced = assets.filter(row => row.value === null);
  const priced = assets.flatMap(row => row.value === null ? [] : [row.value]);
  const spotTotal = spotReady && (!unpriced.length || priced.some(value => value !== 0)) ? sum(priced) : null;
  const spotUsdt = spotTotal !== null && usdtRate !== null && usdtRate > 0 ? quantity(spotTotal / usdtRate) : null;
  const spotBalanceLabel = !hidden && unpriced.length && spotTotal !== null
    ? (en ? "Priced Spot subtotal" : "Subtotal aset Spot dengan harga")
    : (en ? "Estimated Spot balance" : "Estimasi saldo Spot");
  const idr = new Intl.NumberFormat(en ? "en-ID" : "id-ID", { maximumFractionDigits: 2 });
  const usdt = new Intl.NumberFormat(en ? "en-ID" : "id-ID", { maximumFractionDigits: 8 });
  const totalAmount = new Intl.NumberFormat(en ? "en-ID" : "id-ID", { maximumSignificantDigits: 15 });
  const asIdr = (value: number) => value > 0 && value < .01 ? `<${idr.format(.01)}` : idr.format(value);
  const asUsdt = (value: number) => value > 0 && value < 1e-8 ? `<${usdt.format(1e-8)}` : usdt.format(value);
  const display = (value: ReactNode) => hidden && value !== "—" ? <HiddenValue en={en} /> : value;

  function refresh() {
    setWallets("loading");
    setFutures("loading");
    setRevision(value => value + 1);
    void retryMarkets();
  }

  const loading = en ? "Loading balances…" : "Memuat saldo…";
  const available = t("Tersedia");
  const locked = en ? "Locked" : "Terkunci";
  const heading = en ? "Spot account" : "Akun Spot";
  const spotLabel = en ? "Spot assets" : "Aset Spot";
  const searchLabel = en ? "Search assets" : "Cari aset";
  const estimate = en ? "Est. value" : "Estimasi nilai";
  const ready = current && wallets !== "loading";

  if (futuresView) return <FuturesWalletView en={en} wallets={current ? futures : "loading"} account={current ? usdtAccount : undefined} quotes={quotes} rate={usdtRate} refresh={refresh} />;

  return <>
    <div className="asset-heading">
      <h1>{heading}</h1>
      <div className="asset-actions">
        <LocalizedLink href="/pro/id/asset/transfer" className="asset-action asset-action-primary">Transfer</LocalizedLink>
        <LocalizedLink href="/pro/id/asset/deposit" className="asset-action">Deposit</LocalizedLink>
        <LocalizedLink href="/pro/id/asset/withdraw" className="asset-action">{en ? "Withdraw" : "Penarikan"}</LocalizedLink>
        <LocalizedLink href="/pro/id/history/funding/depositwithdraw" className="asset-action">{en ? "History" : "Riwayat"}</LocalizedLink>
        <button type="button" className="asset-action" disabled={!ready} onClick={refresh}>{en ? "Refresh" : "Muat ulang"}</button>
      </div>
    </div>
    <div className="grid min-w-0 gap-6">
        <section className="asset-panel asset-summary" aria-labelledby={`${titleId}-spot`}>
          <div className="asset-summary-label"><h2 id={`${titleId}-spot`}>{spotBalanceLabel}</h2><BalanceVisibility hidden={hidden} toggle={toggle} /></div>
          {hidden ? <p className="asset-value"><HiddenValue en={en} /> <small>IDR</small></p> : spotTotal !== null ? <>
            <p className="asset-value">{asIdr(spotTotal)} <small>IDR</small></p>
            {spotUsdt !== null && <p className="mt-1 text-muted-foreground">≈ {asUsdt(spotUsdt)} USDT</p>}
            {unpriced.length > 0 && <p className="mt-2 text-muted-foreground" role="status">{en ? "Not included because prices are unavailable:" : "Belum dihitung karena harga tidak tersedia:"} {unpriced.map(row => row.unit).join(", ")}.</p>}
          </> : <>
            <p className="asset-value">—</p>
            {!ready || (spotReady && spotCatalogStatus === "loading") ? <p role="status" className="mt-2 text-muted-foreground">{!ready ? loading : (en ? "Loading market prices…" : "Memuat harga pasar…")}</p>
              : <p className="mt-2 text-muted-foreground">{spotReady
                ? (en ? "No estimate yet. Check market prices in the asset list." : "Estimasi belum tersedia. Cek harga pasar di daftar aset.")
                : (en ? "Spot balance unavailable." : "Saldo Spot belum tersedia.")}</p>}
          </>}
        </section>
        <section className="asset-panel asset-panel-body" aria-labelledby={`${titleId}-assets`}>
          <div className="asset-controls">
            <h2 id={`${titleId}-assets`} className="text-base font-semibold">{spotLabel}</h2>
            <div className="asset-filters">
              <label className="asset-search">
                <svg width="16" height="16" viewBox="0 0 20 20" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.5"><circle cx="8.5" cy="8.5" r="5.5" /><path d="m13 13 4 4" /></svg>
                <span className="sr-only">{searchLabel}</span>
                <input type="search" placeholder={searchLabel} value={search} onChange={event => setSearch(event.currentTarget.value)} />
              </label>
              <label className="asset-check"><input type="checkbox" checked={hideZero && !hidden} disabled={hidden} onChange={event => setHideZero(event.currentTarget.checked)} />{en ? "Hide zero balances" : "Sembunyikan saldo nol"}</label>
            </div>
          </div>
          {!ready ? <p role="status" className="asset-empty">{loading}</p>
            : wallets === "error" ? <p role="alert" className="py-6 text-center text-color-004">{en ? "Spot balances unavailable. Refresh to retry." : "Saldo Spot tidak tersedia. Muat ulang untuk mencoba lagi."}</p>
            : <div className="asset-table-scroll" role="region" aria-labelledby={`${titleId}-assets`} tabIndex={0}>
              <table className="asset-table asset-spot-table">
                <thead><tr>
                  <th scope="col">{en ? "Asset" : "Aset"}</th>
                  <th scope="col">{en ? "Total balance" : "Total saldo"}</th>
                  <th scope="col">{available}</th>
                  <th scope="col">{locked}</th>
                  <th scope="col" aria-sort={hidden ? "none" : ascending ? "ascending" : "descending"}>
                    {hidden ? `${estimate} (IDR)` : <button type="button" onClick={() => setAscending(value => !value)}>{estimate} (IDR) <span aria-hidden="true">{ascending ? "↑" : "↓"}</span></button>}
                  </th>
                </tr></thead>
                <tbody>{visibleAssets.map(row => <tr key={row.unit}>
                  <th scope="row"><span className="flex items-center gap-3"><AssetCoin unit={row.unit} />{row.unit}</span></th>
                  <td>{display(row.total === null ? "—" : totalAmount.format(row.total))}</td>
                  <td>{display(row.balance)}</td>
                  <td>{display(row.frozenBalance)}</td>
                  <td>{hidden ? <HiddenValue en={en} /> : row.value === null ? "—" : asIdr(row.value)}</td>
                </tr>)}</tbody>
              </table>
            </div>}
          {spotReady && !visibleAssets.length && <p role="status" className="asset-empty">{assets.length
            ? (en ? "No matching assets." : "Tidak ada aset yang cocok.")
            : (en ? "No Spot assets." : "Tidak ada aset Spot.")}</p>}
        </section>
    </div>
  </>;
}

function positionPnl(wallet: FuturesWallet, quote: FuturesMark | undefined, now: number) {
  const long = positionSide(wallet, "Long"), short = positionSide(wallet, "Short");
  if (!long || !short) return null;
  if (!long.volume && !short.volume) return 0;
  const mark = freshMark(quote, now), share = nonnegative(wallet.share);
  if (mark === null || !share || (long.volume > 0 && long.entry === null) || (short.volume > 0 && short.entry === null)) return null;
  return quantity(((mark - (long.entry ?? mark)) * long.volume + ((short.entry ?? mark) - mark) * short.volume) * share);
}

function FuturesWalletView({ en, wallets, account, quotes, rate, refresh }: {
  en: boolean;
  wallets: Balances<FuturesWallet>;
  account: FuturesUsdtAccount | null | undefined;
  quotes: Record<string, FuturesMark>;
  rate: number | null;
  refresh: () => void;
}) {
  const id = useId();
  const { hidden, toggle } = useBalanceVisibility();
  const [query, setQuery] = useState("");
  const [hideZero, setHideZero] = useState(false);
  const [, expireMarks] = useState(0);
  useEffect(() => {
    const phone = matchMedia("(max-width: 916px)");
    const clearDesktopSearch = () => { if (!phone.matches) setQuery(""); };
    phone.addEventListener("change", clearDesktopSearch);
    return () => phone.removeEventListener("change", clearDesktopSearch);
  }, []);
  const now = Date.now();
  const ready = Array.isArray(wallets) && account !== undefined;
  const shared = account?.enabled === true;
  const pooledWallets = ready && shared ? wallets.filter(row => isPooledFuturesSymbol(row.symbol)) : [];
  const legacy = ready ? legacyFuturesWallets(wallets, account) : [];
  const markExpires = Array.isArray(wallets) ? wallets.reduce((expires, wallet) => {
    const quote = quotes[wallet.symbol];
    return freshMark(quote, now) === null || quote.markTime === undefined ? expires : Math.min(expires, quote.markTime + MARK_STALE_MS + 1);
  }, Infinity) : Infinity;
  useEffect(() => {
    if (!Number.isFinite(markExpires)) return;
    const timer = setTimeout(() => expireMarks(value => value + 1), Math.max(1, markExpires - Date.now()));
    return () => clearTimeout(timer);
  }, [markExpires]);

  const margin = (row: FuturesWallet) => sum([nonnegative(row.longMargin), nonnegative(row.shortMargin)]);
  const rows = legacy.map(row => ({
    name: row.symbol, unit: row.symbol.split("/")[0], symbol: row.symbol,
    balance: sum([quantity(row.balance), nonnegative(row.frozenBalance)]), available: quantity(row.balance),
    position: margin(row), locked: nonnegative(row.frozenBalance), pnl: positionPnl(row, quotes[row.symbol], now),
  }));
  const total = ready ? sum([...rows.map(row => row.balance), futuresUsdtTotal(account)]) : null;
  const locked = futuresUsdtAmount(account, "reserved");
  const available = futuresUsdtAmount(account, "available");
  const deficit = nonnegative(futuresUsdtAmount(account, "deficit"));
  if (ready && shared) {
    const complete = pooledWallets.length === pooledFuturesSymbols.length;
    const position = complete ? sum(pooledWallets.map(margin)) : null;
    rows.unshift({ name: en ? "Shared balance" : "Saldo bersama", unit: "USDT", symbol: "",
      balance: futuresUsdtTotal(account), available: nonnegative(available), position,
      // ponytail: the pool publishes a combined reserve. Don't subtract a position snapshot taken at a different time.
      locked: nonnegative(locked),
      pnl: complete ? sum(pooledWallets.map(row => positionPnl(row, quotes[row.symbol], now))) : null,
    });
  }
  const pnl = ready && account !== null ? sum(rows.map(row => row.pnl)) : null;
  const search = query.trim().toUpperCase();
  const filtered = rows.filter(row => `${row.name} ${row.unit} USDT ${row.symbol ? "" : pooledFuturesSymbols.join(" ")}`.toUpperCase().includes(search) &&
    (hidden || !hideZero || [row.balance, row.available, row.position, row.locked, row.pnl].some(value => value !== 0)));
  const busy = wallets === "loading" || account === undefined;
  const status = busy ? (en ? "Loading balances…" : "Memuat saldo…") : total === null
    ? (en ? "Futures balances unavailable. Refresh to retry." : "Saldo Futures belum tersedia. Muat ulang untuk mencoba lagi.")
    : shared && available === null ? (en ? "The shared amount available to use is unknown." : "Saldo USDT yang bisa dipakai belum tersedia.") : null;
  const locale = en ? "en-US" : "id-ID";
  const format = new Intl.NumberFormat(locale, { maximumFractionDigits: 8 });
  const idr = new Intl.NumberFormat(locale, { style: "currency", currency: "IDR", maximumFractionDigits: 2 });
  const mask = <HiddenValue en={en} />;
  const amount = (value: number | null, signed = false) => hidden ? mask : value === null ? "—" : signed ? futuresSummary(value, 2, true)
    : value > 0 && value < 1e-8 ? `<${format.format(1e-8)}` : value < 0 && value > -1e-8 ? `>${format.format(-1e-8)}` : format.format(value);
  const estimate = (value: number | null) => {
    if (hidden || value === null || rate === null) return null;
    const converted = quantity(value * rate);
    if (converted === null) return null;
    const text = converted && Math.abs(converted) < .01
      ? `${converted > 0 ? "<" : ">"}${idr.format(Math.sign(converted) * .01)}` : idr.format(converted);
    return <small className="fw-estimate">≈ {text}</small>;
  };
  const transfer = "/pro/id/asset/transfer?from=futures";
  const trade = "/pro/id/trade/futures";
  const label = en ? "Assets" : "Aset";
  const totalLabel = en ? "Total balance" : "Total saldo";
  const pnlLabel = en ? "Unrealized PnL" : "PnL belum terealisasi";
  const columns = [en ? "Wallet balance" : "Saldo dompet", en ? "Available" : "Tersedia", en ? "Position margin" : "Margin posisi",
    account?.enabled === false ? (en ? "Order margin" : "Margin order") : (en ? "Locked funds" : "Dana terkunci"), pnlLabel];
  const pnlAmount = (value: number | null) => <span className={!hidden && value ? (value > 0 ? "text-accent" : "text-color-004") : undefined}>{amount(value, true)}</span>;
  const cells = (row: typeof rows[number]) => [<>{amount(row.balance)}{estimate(row.balance)}</>, amount(row.available), amount(row.position), amount(row.locked), pnlAmount(row.pnl)];
  const identity = (row: typeof rows[number]) => <span className="fw-coin">
    {row.unit === "USDT" ? <span className="asset-coin fw-usdt" aria-hidden="true">₮</span> : <AssetCoin unit={row.unit} />}
    <span><strong>{row.symbol || "USDT"}</strong>{!row.symbol && <small>{row.name} · {pooledFuturesSymbols.map(pair => pair.split("/")[0]).join(" / ")}</small>}</span>
  </span>;

  return <div className="fw-wallet">
    <div className="fw-mobile-head">
      <LocalizedLink href="/pro/id/wallet" aria-label={en ? "Back to Spot account" : "Kembali ke Akun Spot"}>‹</LocalizedLink>
      <strong>{label}</strong>
      <label className="asset-search fw-search">
        <svg aria-hidden="true" width="16" height="16" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5"><circle cx="8.5" cy="8.5" r="5.5" /><path d="m13 13 4 4" /></svg>
        <span className="sr-only">{en ? "Search Futures assets" : "Cari aset Futures"}</span>
        <input type="search" placeholder={en ? "Search" : "Cari"} value={query} onChange={event => setQuery(event.currentTarget.value)} />
      </label>
    </div>
    <div className="fw-title">
      <p aria-hidden="true">Futures</p>
      <h1 className="fw-heading">Futures USDT-M</h1>
    </div>
    <section className="fw-summary asset-panel" aria-labelledby={`${id}-total`}>
      <div className="asset-summary-label"><h2 id={`${id}-total`}>{totalLabel}</h2><BalanceVisibility hidden={hidden} toggle={toggle} /></div>
      <p className="fw-value asset-value">{amount(total)} <small>USDT</small></p>
      {estimate(total)}
      <p className="fw-mode">{account?.enabled === false ? (en ? "Balances are held per contract, excluding position margin and PnL." : "Saldo terpisah per kontrak, belum termasuk margin posisi dan PnL.")
        : shared ? (en ? "One USDT balance for the supported Futures contracts. Does not include CFD." : "Satu saldo USDT untuk kontrak Futures yang didukung. Tidak termasuk CFD.") : null}</p>
      {deficit !== null && deficit > 0 && !hidden && <p className="fw-notice">{en ? "Cross balance deficit:" : "Defisit saldo Cross:"} {amount(deficit)} USDT</p>}
      {status && <p className="fw-notice" role="status">{status}</p>}
      <dl className="fw-stats">
        <div><dt>{columns[0]}</dt><dd>{amount(total)} USDT{estimate(total)}</dd></div>
        <div><dt>{pnlLabel}</dt><dd>{pnlAmount(pnl)} USDT{estimate(pnl)}</dd></div>
      </dl>
    </section>
    <div className="fw-actions asset-actions">
      <LocalizedLink href={trade} className="asset-action">Trading</LocalizedLink>
      <LocalizedLink href={transfer} className="asset-action">Transfer</LocalizedLink>
    </div>
    <section className="fw-assets asset-panel" aria-labelledby={`${id}-assets`}>
      <div className="fw-assets-head">
        <h2 id={`${id}-assets`}>{label} <small>USDT</small></h2>
        <label className="asset-check"><input type="checkbox" checked={hideZero && !hidden} disabled={hidden} onChange={event => setHideZero(event.currentTarget.checked)} />{en ? "Hide zero balances" : "Sembunyikan saldo nol"}</label>
      </div>
      {filtered.length ? <>
        <div className="fw-table-scroll" role="region" aria-labelledby={`${id}-assets`} tabIndex={0}>
          <table className="fw-table">
            <thead><tr><th scope="col">{en ? "Coin / contract" : "Koin / kontrak"}</th>{columns.map(name => <th key={name} scope="col">{name} <small>(USDT)</small></th>)}<th scope="col">{en ? "Action" : "Tindakan"}</th></tr></thead>
            <tbody>{filtered.map(row => <tr key={row.name}><th scope="row">{identity(row)}</th>
              {cells(row).map((cell, index) => <td key={columns[index]}>{cell}</td>)}
              <td>{!row.symbol && <LocalizedLink href={transfer}>Transfer</LocalizedLink>}
                <LocalizedLink href={row.symbol ? `${trade}?symbol=${encodeURIComponent(row.symbol)}` : trade} aria-label={`Trading ${row.symbol || "USDT-M"}`}>Trading</LocalizedLink></td>
            </tr>)}</tbody>
          </table>
        </div>
        <ul className="fw-mobile-assets" role="list">{filtered.map(row => <li key={row.name}>
          <h3>{identity(row)}</h3><dl>{cells(row).map((cell, index) => <div key={columns[index]}><dt>{columns[index]}</dt><dd>{cell}</dd></div>)}</dl>
        </li>)}</ul>
      </> : !status && <p className="asset-empty" role="status">{rows.length ? (en ? "No matching assets." : "Tidak ada aset yang cocok.")
        : (en ? "No active Futures wallets." : "Tidak ada dompet Futures aktif.")}</p>}
      <div className="fw-secondary asset-actions">
        <LocalizedLink href="/pro/id/asset/deposit" className="asset-action">Deposit</LocalizedLink>
        <LocalizedLink href="/pro/id/asset/withdraw" className="asset-action">{en ? "Withdraw" : "Penarikan"}</LocalizedLink>
        <LocalizedLink href="/pro/id/history/funding/depositwithdraw" className="asset-action">{en ? "History" : "Riwayat"}</LocalizedLink>
        <button type="button" className="asset-action" disabled={busy} onClick={refresh}>{en ? "Refresh" : "Muat ulang"}</button>
      </div>
    </section>
  </div>;
}
