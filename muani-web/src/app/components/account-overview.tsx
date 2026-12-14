"use client";

import { useEffect, useState } from "react";
import { AssetCoin, BalanceVisibility, HiddenValue, useBalanceVisibility } from "./asset-ui";
import { accountApi, futuresUsdtTotal, guardAccountSession, legacyFuturesWallets, type FuturesUsdtAccount, type FuturesWallet } from "../../lib/api";
import { futuresOpenPositionCount } from "../../lib/futures";
import { useMarketFeed, type MarketQuote } from "../../lib/market-feed";
import { LocalizedLink, useLocale } from "./locale";

type Balance = { unit: string; amount: number };
const missing = "—";
const panel = "asset-panel";
const pad = "asset-panel-body";
const secondary = "text-sm text-muted-foreground";
const textLink = "inline-flex min-h-11 items-center gap-1 rounded-sm font-semibold hover:underline focus-visible:outline-2 focus-visible:outline-primary";
const finite = (value: number) => Number.isFinite(value) ? value : null;
const decimal = (value: unknown) => typeof value === "number" ? finite(value)
  : typeof value === "string" && /^\d+(?:\.\d+)?(?:e[+-]?\d+)?$/i.test(value) ? finite(Number(value)) : null;
const sum = (values: (number | null)[]) => values.some(value => value === null) ? null
  : finite(values.reduce<number>((total, value) => total + (value ?? 0), 0));

function pricedSubtotal(values: (number | null)[]) {
  const priced = values.filter(value => value !== null);
  // Zero balances do not establish a subtotal for funded assets without prices.
  return priced.length === values.length || priced.some(value => value > 0) ? sum(priced) : null;
}

function balance(row: Record<string, unknown>) {
  const free = decimal(row?.balance);
  const locked = decimal(row?.frozenBalance);
  if (free === null || locked === null || free < 0 || locked < 0) throw new Error("Invalid wallet balances");
  const total = finite(free + locked);
  if (total === null) throw new Error("Invalid wallet total");
  return total;
}

function spotBalances(rows: Record<string, unknown>[]): Balance[] {
  return rows.map(row => {
    if (typeof row?.unit !== "string" || !/^[a-z0-9]{1,24}$/i.test(row.unit)) throw new Error("Invalid asset");
    return { unit: row.unit.toUpperCase(), amount: balance(row) };
  }).filter(row => row.amount > 0);
}

function inIdr({ unit, amount }: Balance, prices: Record<string, MarketQuote>, usdtRate: number | null) {
  if (amount === 0 || unit === "IDR") return amount;
  const direct = prices[`${unit}/IDR`]?.close;
  const quote = unit === "USDT" ? 1 : prices[`${unit}/USDT`]?.close;
  return direct !== undefined ? finite(amount * direct)
    : quote !== undefined && usdtRate !== null ? finite(amount * quote * usdtRate) : null;
}

function futuresBalance(rows: FuturesWallet[], account: FuturesUsdtAccount) {
  const pooled = futuresUsdtTotal(account);
  if (pooled === null) throw new Error("Invalid Futures USDT balance");
  const legacy = rows.map(row => {
    if (typeof row?.symbol !== "string" || !/^[a-z0-9]{1,24}\/USDT$/i.test(row.symbol)) throw new Error("Invalid Futures symbol");
    return { ...row, symbol: row.symbol.toUpperCase() };
  });
  return sum([...legacyFuturesWallets(legacy, account).map(balance), pooled]);
}

function valueOf<T>(result?: PromiseSettledResult<T>) {
  return result?.status === "fulfilled" ? result.value : null;
}

export default function AccountOverview() {
  const en = useLocale() === "en";
  const { hidden, toggle } = useBalanceVisibility();
  const { spotSymbols, spotCatalogStatus, retryMarkets, spotValuation } = useMarketFeed(true);
  const { quotes: spot, fx } = spotValuation;
  const [revision, reload] = useState(0);
  const [refreshingMarkets, setRefreshingMarkets] = useState(false);
  const [snapshot, setSnapshot] = useState<{
    revision: number;
    sameSession: () => boolean;
    wallets: PromiseSettledResult<Balance[]>;
    futures: PromiseSettledResult<{ margin: number | null; shared: boolean }>;
    futuresPositions: PromiseSettledResult<number | null>;
    spotOrders: PromiseSettledResult<number>;
    futuresOrders: PromiseSettledResult<number>;
  }>();

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12_000)]);
    const sameSession = guardAccountSession();
    function sync() {
      if (!sameSession() && !controller.signal.aborted) {
        controller.abort();
        setSnapshot(undefined);
        reload(value => value + 1);
      }
    }
    window.addEventListener("muani-session", sync);
    window.addEventListener("storage", sync);
    async function load<T = Record<string, unknown>>(route: "wallets" | "orders" | "futures-wallets" | "futures-orders") {
      const rows = await accountApi<T[]>(route, undefined, signal);
      if (!Array.isArray(rows)) throw new Error("Invalid account data");
      return rows;
    }
    function orderCount(rows: Record<string, unknown>[], key: "id" | "orderId") {
      if (rows.some(row => key === "id" ? !Number.isSafeInteger(row?.id) : typeof row?.orderId !== "string" || !row.orderId)) {
        throw new Error("Invalid orders");
      }
      return rows.length;
    }
    // ponytail: one balance refresh for both accounts; an atomic backend snapshot would eliminate transfers racing the reads.
    const futuresWallets = load<FuturesWallet>("futures-wallets");
    void Promise.allSettled([
      load("wallets").then(spotBalances),
      Promise.all([futuresWallets, accountApi<FuturesUsdtAccount>("futures-usdt", undefined, signal)])
        .then(([rows, account]) => ({ margin: futuresBalance(rows, account), shared: account.enabled })),
      futuresWallets.then(futuresOpenPositionCount),
      load("orders").then(rows => orderCount(rows, "orderId")),
      load("futures-orders").then(rows => orderCount(rows, "id")),
    ]).then(([wallets, futures, futuresPositions, spotOrders, futuresOrders]) => {
      if (!controller.signal.aborted && sameSession()) setSnapshot({ revision, sameSession, wallets, futures, futuresPositions, spotOrders, futuresOrders });
    });
    return () => {
      controller.abort();
      window.removeEventListener("muani-session", sync);
      window.removeEventListener("storage", sync);
    };
  }, [revision]);

  const current = snapshot?.revision === revision && snapshot.sameSession() ? snapshot : undefined;
  const loading = !current;
  const refreshing = loading || refreshingMarkets;
  const wallets = valueOf(current?.wallets);
  const futures = valueOf(current?.futures);
  const margin = futures?.margin ?? null;
  const usdtRate = spot["USDT/IDR"]?.close ?? fx;
  const allocation = wallets?.map(row => ({ ...row, idr: inIdr(row, spot, usdtRate) }))
    .sort((a, b) => (b.idr ?? -1) - (a.idr ?? -1) || a.unit.localeCompare(b.unit));
  const spotPrices = allocation?.map(asset => asset.idr);
  const spotValue = spotPrices ? pricedSubtotal(spotPrices) : null;
  const futuresValue = margin === null ? null : inIdr({ unit: "USDT", amount: margin }, spot, usdtRate);
  // Missing prices permit a subtotal. Failed balance reads do not.
  const total = spotPrices && margin !== null ? pricedSubtotal([...spotPrices, futuresValue]) : null;
  const unpricedSpot = allocation?.flatMap(asset => asset.idr === null ? [asset.unit] : []) ?? [];
  const omitted = margin !== null && futuresValue === null ? [...unpricedSpot, "Futures USDT"] : unpricedSpot;
  const allocationTotal = unpricedSpot.length ? null : spotValue;
  const equivalentUsdt = total !== null && usdtRate !== null ? finite(total / usdtRate) : null;
  const balancesUnavailable = !loading && (wallets === null || margin === null);
  const positions = valueOf(current?.futuresPositions);
  const unavailable = !loading && (balancesUnavailable || positions === null || current?.spotOrders.status === "rejected" || current?.futuresOrders.status === "rejected");
  const format = new Intl.NumberFormat(en ? "en-US" : "id-ID", { maximumFractionDigits: 8 });
  const rupiah = new Intl.NumberFormat(en ? "en-US" : "id-ID", { style: "currency", currency: "IDR", maximumFractionDigits: 2 });
  const percent = new Intl.NumberFormat(en ? "en-US" : "id-ID", { style: "percent", maximumFractionDigits: 2 });
  const mask = <HiddenValue en={en} />;
  const idr = (number: number | null) => hidden ? mask : number === null ? missing
    : number > 0 && number < .01 ? `<${rupiah.format(.01)}` : rupiah.format(number);
  // ponytail: current orders are limited to the first 20. Add exact totals if the API exposes them.
  const count = (number: number | null) => number === null ? missing : number < 20 ? format.format(number) : `${format.format(number)}+`;
  const loadingBalances = en ? "Loading balances…" : "Memuat saldo…";
  const loadingPrices = en ? "Loading market prices…" : "Memuat harga pasar…";
  const subtotal = !hidden && total !== null && omitted.length > 0;
  const totalLabel = subtotal ? (en ? "Priced wallet subtotal" : "Subtotal nilai dompet dengan harga")
    : (en ? "Total wallet value" : "Total nilai dompet");
  const totalStatus = loading ? loadingBalances
    : balancesUnavailable ? (en ? "Estimate unavailable: account balances are unavailable." : "Estimasi tidak tersedia: saldo akun tidak tersedia.")
    : hidden ? null
    : omitted.length > 0 && spotCatalogStatus === "loading" ? loadingPrices
    : total === null ? (en ? "Market value estimate unavailable." : "Estimasi nilai pasar belum tersedia.")
    : subtotal ? null
    : futures?.shared ? (en ? "Includes Spot balances and Futures cash and locked margin, excluding unrealized PnL." : "Mencakup saldo Spot, kas Futures, dan margin terkunci, tidak termasuk PnL belum terealisasi.")
    : (en ? "Estimated Spot and Futures wallet balances, excluding open positions." : "Estimasi saldo dompet Spot dan Futures, tidak termasuk posisi terbuka.");
  const showOmitted = !hidden && omitted.length > 0 && (subtotal || spotCatalogStatus !== "loading");
  const markets = spotSymbols.filter(symbol => spot[symbol]).slice(0, 5);
  const accounts = [
    { name: "Spot", route: "spot", trade: "BTC_IDR", value: spotValue, orders: valueOf(current?.spotOrders),
      detail: !hidden && spotValue !== null && unpricedSpot.length > 0
        ? (en ? "Priced Spot subtotal" : "Subtotal aset Spot dengan harga")
        : (en ? "Available and locked assets" : "Aset tersedia dan terkunci") },
    { name: "Futures", route: "futures", trade: "futures", value: futuresValue, orders: valueOf(current?.futuresOrders),
      detail: margin === null ? (en ? "Wallet margin balance" : "Saldo margin dompet") : <>{hidden ? mask : format.format(margin)} USDT</> },
  ];

  function refresh() {
    if (refreshing) return;
    reload(previous => previous + 1);
    setRefreshingMarkets(true);
    void retryMarkets().finally(() => setRefreshingMarkets(false));
  }

  return <>
    <div className="asset-heading">
      <h1>Dashboard</h1>
      <div className="asset-actions">
        <LocalizedLink href="/pro/id/asset/transfer" className="asset-action asset-action-primary">Transfer</LocalizedLink>
        <LocalizedLink href="/pro/id/wallet" className="asset-action">{en ? "Wallet" : "Dompet"}</LocalizedLink>
        <button type="button" onClick={refresh} disabled={refreshing} aria-busy={refreshing} className="asset-action">
          <svg aria-hidden="true" className={`size-4 shrink-0 ${snapshot && refreshing ? "motion-safe:animate-spin" : ""}`} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round"><path d="M20 10a8 8 0 1 0-2.1 7.4M20 4v6h-6" /></svg>
          {en ? "Refresh" : "Perbarui"}
        </button>
      </div>
    </div>
    <div className="@container grid min-w-0 gap-6">
    <section className={panel} aria-labelledby="overview-total">
      <div className="asset-summary">
        <div className="asset-summary-label"><h2 id="overview-total">{totalLabel}</h2><BalanceVisibility hidden={hidden} toggle={toggle} /></div>
        <p className="asset-value">{idr(total)}</p>
        {!hidden && equivalentUsdt !== null && <p className={`mt-1 ${secondary}`}>≈ {format.format(equivalentUsdt)} USDT</p>}
        <p className={`mt-2 ${secondary}`} role="status">
          {totalStatus}
          {totalStatus && showOmitted ? " " : null}
          {showOmitted && <>{en ? "Not included because prices are unavailable:" : "Belum dihitung karena harga tidak tersedia:"} {omitted.join(", ")}.</>}
        </p>
      </div>
      <div className="grid divide-y divide-border border-t border-border @min-[36rem]:grid-cols-2 @min-[36rem]:divide-x @min-[36rem]:divide-y-0">
        {accounts.map(account => <section key={account.route} className={pad} aria-labelledby={`overview-${account.route}`}>
          <h3 id={`overview-${account.route}`} className="text-base font-semibold">
            <LocalizedLink href={`/pro/id/wallet${account.route === "futures" ? "?asset=futures" : ""}`} className="rounded-sm hover:underline">{account.name} <span className="text-muted-foreground" aria-hidden="true">›</span></LocalizedLink>
          </h3>
          <p className={`mt-1 text-xl font-semibold tabular-nums wrap-anywhere ${!hidden && account.value === null ? "text-muted-foreground" : ""}`}>{idr(account.value)}</p>
          <p className={`mt-1 tabular-nums wrap-anywhere ${secondary}`}>{account.detail}</p>
          <div className="mt-2 flex flex-wrap items-center gap-x-4">
            <LocalizedLink href={`/pro/id/history/${account.route}/openorders`} className={textLink}>
              {en ? "Open orders" : "Order aktif"} <span className="sr-only">{account.name}</span> <span className="rounded-sm bg-color-005 px-1.5 py-0.5 tabular-nums">{hidden && account.orders !== null ? mask : count(account.orders)}</span>
            </LocalizedLink>
            {account.route === "futures" && <span className="inline-flex items-center gap-1 font-semibold" data-futures-position-count>
              {en ? "Open positions" : "Posisi terbuka"} <span className="rounded-sm bg-color-005 px-1.5 py-0.5 tabular-nums">{positions === null ? missing : hidden ? mask : format.format(positions)}</span>
            </span>}
            <LocalizedLink href={`/pro/id/trade/${account.trade}`} className={`${textLink} text-muted-foreground`}>
              {en ? "Trade" : "Trading"} {account.name} <span aria-hidden="true">↗</span>
            </LocalizedLink>
          </div>
        </section>)}
      </div>
      {unavailable && <p className={`border-t border-border px-4 py-3 sm:px-5 ${secondary}`} role="status">
        {en ? "Some account data is unavailable. Refresh to try again." : "Sebagian data akun tidak tersedia. Perbarui untuk mencoba lagi."}
      </p>}
    </section>

    <div className="grid min-w-0 items-start gap-4 @min-[48rem]:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
      <section className={`${panel} ${pad}`} aria-labelledby="overview-allocation">
        <div className="flex flex-wrap items-center justify-between gap-x-4">
          <h2 id="overview-allocation" className="text-base font-semibold">{en ? "Spot asset allocation" : "Alokasi aset Spot"}</h2>
          <LocalizedLink className={textLink} href="/pro/id/wallet">{en ? "View wallet" : "Lihat dompet"} <span aria-hidden="true">↗</span></LocalizedLink>
        </div>
        {hidden ? <p className={`py-4 ${secondary}`}>{mask}</p>
          : !allocation?.length ? <p className={`mt-2 ${secondary}`} role="status">
            {allocation ? (en ? "No Spot holdings." : "Belum ada aset Spot.")
              : current ? (en ? "Balances unavailable." : "Saldo tidak tersedia.") : loadingBalances}
          </p> : <>
            <p className={secondary}>{allocationTotal === null
              ? (en ? "Allocation shares require a price for every Spot asset." : "Persentase alokasi memerlukan harga untuk semua aset Spot.")
              : (en ? "Share of estimated Spot value" : "Porsi dari estimasi nilai Spot")}</p>
            <ul className="mt-2 divide-y divide-border">
              {allocation.slice(0, 5).map(asset => {
                const share = asset.idr !== null && allocationTotal !== null && allocationTotal > 0 ? asset.idr / allocationTotal : null;
                const shareLabel = share === null ? missing : share > 0 && share < 0.0001 ? `<${percent.format(0.0001)}` : percent.format(share);
                return <li key={asset.unit} className="grid grid-cols-2 items-center gap-x-3 py-3 tabular-nums wrap-anywhere">
                  <div className="flex min-w-0 items-center gap-3"><AssetCoin unit={asset.unit} /><div className="min-w-0"><p className="font-semibold">{asset.unit}</p><p className={secondary}>{format.format(asset.amount)} {asset.unit}</p></div></div>
                  <div className="min-w-0 text-right"><p className={asset.idr === null ? secondary : "font-semibold"}>{idr(asset.idr)}</p><p className={secondary}>{shareLabel}</p></div>
                </li>;
              })}
            </ul>
            {allocation.length > 5 && <p className={`border-t border-border pt-3 ${secondary}`}>
              {en ? `Showing 5 of ${format.format(allocation.length)} assets` : `Menampilkan 5 dari ${format.format(allocation.length)} aset`}
            </p>}
          </>}
      </section>

      <section className={`${panel} ${pad}`} aria-labelledby="overview-markets">
        <div className="flex flex-wrap items-center justify-between gap-x-4">
          <h2 id="overview-markets" className="text-base font-semibold">{en ? "Markets" : "Pasar"}</h2>
          <LocalizedLink className={textLink} href="/pro/id/markets">{en ? "View markets" : "Lihat pasar"} <span aria-hidden="true">↗</span></LocalizedLink>
        </div>
        {markets.length ? <ul className="divide-y divide-border">
          {markets.map(symbol => {
            const [base, unit] = symbol.split("/");
            return <li key={symbol} className="grid grid-cols-2 items-baseline gap-x-3 py-3 tabular-nums wrap-anywhere">
              <span className="flex min-w-0 items-center gap-3 font-semibold"><AssetCoin unit={base} /><span>{base}<span className={secondary}>/{unit}</span></span></span>
              <span className="min-w-0 text-right">{format.format(spot[symbol].close)}</span>
            </li>;
          })}
        </ul> : <p className={`mt-2 ${secondary}`}>{spotCatalogStatus === "loading"
          ? (en ? "Loading market prices…" : "Memuat harga pasar…")
          : (en ? "No market prices available." : "Harga pasar tidak tersedia.")}</p>}
      </section>
    </div>
    </div>
  </>;
}
