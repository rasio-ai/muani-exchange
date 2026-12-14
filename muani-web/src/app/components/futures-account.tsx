"use client";

import { useEffect, useId, useMemo, useRef, useState, type CSSProperties, type FormEvent, type ReactNode } from "react";
import { accountApi, futuresUsdtAmount, guardAccountSession, isPooledFuturesSymbol, legacyFuturesWallets, type FuturesOrder, type FuturesTransaction, type FuturesWallet } from "../../lib/api";
import { useFuturesUsdt } from "./use-futures-usdt";
import { contractsForFuturesSize, freshMark, futuresDisplayDp, futuresSizeValue, futuresSummary, liquidationEstimate, MARK_STALE_MS, MAX_CONTRACTS, nonnegative, positionSide, validContracts, validFuturesPrice,
  type FuturesMark, type FuturesPositionSnapshot, type FuturesSide, type FuturesSpec } from "../../lib/futures";
import { marketIcon } from "../../lib/market-icon";
import { useMarketFeed } from "../../lib/market-feed";
import { LocalizedLink, useCopy, useLocale } from "./locale";
import FuturesTicketSettings from "./leverage-preview";
import PositionShare, { type PositionShareSnapshot } from "./position-share";
import PositionReplay from "./position-replay";
import type { ReplayTarget } from "../../lib/futures-replay";
import "./funding-picker.css";
import "./futures-account.css";

const sides = ["Long", "Short"] as const;
const focus = "focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-primary";
const control = `${focus} min-h-11 rounded-sm px-3 font-medium hover:bg-color-005 disabled:cursor-not-allowed disabled:text-muted-foreground md:min-h-8 pointer-coarse:min-h-11`;
const button = `${control} border border-border whitespace-nowrap`;
const field = `${focus} min-h-11 min-w-0 rounded-sm border border-border bg-color-006 px-3 md:min-h-9 aria-invalid:border-color-004`;
const cell = "h-10 px-3 py-1 first:sticky first:left-0 first:z-1 first:bg-background first:pl-4 last:pr-4 lg:first:pl-6 lg:last:pr-6";
const dash = <span className="text-muted-foreground">—</span>;
const marketKey = (symbol: string) => symbol.toUpperCase().replace(/-PERP$/, "").replace("/", "");
const positive = (value: unknown) => nonnegative(value) || null;
const finite = (value: number) => Number.isFinite(value) ? value : null;
const orderId = (id: number) => Number.isSafeInteger(id) && id > 0;
const tradableSymbol = (symbol: string) => typeof symbol === "string" && /^[A-Z0-9]{1,24}\/USDT$/.test(symbol);
const usableOrder = (o: FuturesOrder) => !!o && orderId(o.id) && typeof o.symbol === "string" && o.symbol.includes("/");
const directionOf = (side: FuturesSide, closing: boolean) => (side === "Long") !== closing ? "BUY" : "SELL";
const isCloseFill = (order: FuturesOrder) => order.entrustType === "CLOSE" && order.status === "ENTRUST_SUCCESS";
const asDecimal = (value: string) => value.replace(",", ".");
const levelFormat = new Intl.NumberFormat("en-US", { useGrouping: false, maximumFractionDigits: 12 });
const pnlIdrFormat = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 0, signDisplay: "exceptZero" });
const pnlIdrText = (value: number) => pnlIdrFormat.format(value).replace(/^[+-]?/, sign => (sign ? `${sign} ` : "") + "IDR ");
const historyPrices = Array.from({ length: 21 }, (_, maximumFractionDigits) => new Intl.NumberFormat("en-US", { maximumFractionDigits }));

function levelInput(value: FuturesWallet["longTp"]) {
  if (value === null || nonnegative(value) === 0) return "";
  if (typeof value === "string" && validFuturesPrice(value)) return asDecimal(value);
  if (typeof value !== "number" || !Number.isFinite(value)) return undefined;
  const text = levelFormat.format(value);
  return Number(text) === value && validFuturesPrice(text) ? text : undefined;
}

function epoch(value: number | string) {
  if (typeof value === "number" || /^\d+$/.test(value)) return Number(value);
  // MemberTransaction serializes its local time in GMT+8. Order timestamps are epoch milliseconds.
  return typeof value === "string" && /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(value)
    ? Date.parse(`${value.replace(" ", "T")}+08:00`) : NaN;
}

type Row = { key: string | number; cells: ReactNode[]; side?: FuturesSide };
const emptyOrderFilter = { days: "", type: "", pair: "", action: "" };
type Metric = [label: string, value: ReactNode];
type Draft = { stamp: string; market: string; kind: "market" | "limit" | "tpsl"; symbol: string; side: FuturesSide; cap: number; share: number | null; positionKey: string; tp?: string; sl?: string };
type Cancellation = { stamp: string; market: string; order: FuturesOrder };
type PositionTool = { market: string; stamp: string; key: string } & ({ kind: "leverage" } | { kind: "share"; snapshot: PositionShareSnapshot });
type Notice = "rejected" | "unknown" | "session";
type FormError = "volume" | "price" | "levels";
type Snapshot = {
  stamp: string; sameSession: () => boolean;
  wallets?: PromiseSettledResult<FuturesWallet[]>;
  orders?: PromiseSettledResult<FuturesOrder[]>;
  history?: PromiseSettledResult<FuturesOrder[]>;
};

function DataTable({ label, columns, rows, numbers, className = "" }: { label: string; columns: string[]; rows: Row[]; numbers: number[]; className?: string }) {
  return <div className={`fa-table ${focus} min-w-0 overflow-x-auto overscroll-x-contain ${className}`} role="region" aria-label={label} tabIndex={0}>
    <table aria-label={label} className="w-full border-collapse whitespace-nowrap text-left text-xs tabular-nums">
      <thead className="border-b border-border text-muted-foreground"><tr>{columns.map((column, i) => <th key={column} scope="col"
        className={`${cell} font-medium ${numbers.includes(i) ? "text-right" : ""}`}>{column}</th>)}</tr></thead>
      <tbody className="divide-y divide-border">{rows.map(row => <tr key={row.key} data-side={row.side}>{row.cells.map((value, i) => i === 0
        ? <th key={i} scope="row" className={`${cell} text-left font-semibold`}>{value}</th>
        : <td key={i} className={`${cell} ${numbers.includes(i) ? "text-right" : ""}`}>{value}</td>)}</tr>)}</tbody>
    </table>
  </div>;
}

function Metrics({ values }: { values: Metric[] }) {
  return <dl className="fa-metrics grid grid-cols-2 gap-x-4 gap-y-3 tabular-nums vp768:grid-cols-5">
    {values.map(([label, value]) => <div key={label} className="min-w-0 wrap-anywhere">
      <dt className="text-xs text-muted-foreground">{label}</dt>
      <dd className="mt-0.5 font-medium">{value}</dd>
    </div>)}
  </dl>;
}

async function loadRows<T>(route: "futures-wallets" | "futures-orders" | "futures-history" | "futures-transactions", signal: AbortSignal) {
  const rows = await accountApi<T[]>(route, undefined, signal);
  if (!Array.isArray(rows)) throw new Error("unavailable");
  return rows;
}

export function FuturesHistory() {
  const { futures, futuresSpecs, futuresPriceScales, futuresCatalogStatus, spotValuation: { fx }, retryMarkets } = useMarketFeed(true);
  const listed = futuresCatalogStatus === "ready";
  return <FuturesAccount symbol="" initialTab={1} variant="history" quotes={futures} specs={listed ? futuresSpecs : undefined}
    priceScales={listed ? futuresPriceScales : undefined} fx={fx} onRefreshMarket={retryMarkets} />;
}

export default function FuturesAccount({ symbol, revision = 0, initialTab = 0, onChange, onRefreshMarket, onPositionSnapshot, quotes, specs, priceScales, variant, fx }: {
  symbol: string;
  variant?: "terminal" | "history";
  revision?: number;
  initialTab?: 0 | 1 | 2;
  onChange?: () => void;
  onRefreshMarket?: () => Promise<void>;
  onPositionSnapshot?: (snapshot: FuturesPositionSnapshot | undefined) => void;
  quotes?: Record<string, FuturesMark>;
  specs?: Record<string, FuturesSpec>;
  priceScales?: Record<string, number>;
  fx?: number | null;
}) {
  const terminal = variant === "terminal";
  const historyPage = variant === "history";
  const positionLayout = terminal || historyPage;
  const confirmInDialog = positionLayout;
  const t = useCopy();
  const en = useLocale() === "en";
  const id = useId();
  const dialog = useRef<HTMLDialogElement>(null);
  const cancelDialog = useRef<HTMLDialogElement>(null);
  const reviewButton = useRef<HTMLButtonElement>(null);
  const inFlight = useRef(false);
  const [tab, setTab] = useState<number>(initialTab);
  const [compact, setCompact] = useState(false);
  const [currentMarket, setCurrentMarket] = useState(false);
  const [sideFilter, setSideFilter] = useState("");
  const [sort, setSort] = useState("");
  const [orderFilter, setOrderFilter] = useState(emptyOrderFilter);
  const [selected, setSelected] = useState<{ order: FuturesOrder; sameSession: () => boolean }>();
  const [reload, setReload] = useState(0);
  const [session, setSession] = useState(0);
  const [snapshot, setSnapshot] = useState<Snapshot>();
  const [transactions, setTransactions] = useState<{ stamp: string; result: PromiseSettledResult<FuturesTransaction[]> }>();
  const [draft, setDraft] = useState<Draft>();
  const [tool, setTool] = useState<PositionTool>();
  const [replay, setReplay] = useState<{ target: ReplayTarget; market: string; stamp: string }>();
  const replayTrigger = useRef<HTMLButtonElement>(null);
  const [shareCaption, setShareCaption] = useState(0);
  const toolTrigger = useRef<HTMLButtonElement>(null);
  const [cancellation, setCancellation] = useState<Cancellation>();
  const [positionReview, setPositionReview] = useState<{ confirmation: string; send: () => Promise<unknown> }>();
  // Keep slider lots exact, while typed asset amounts go through the existing decimal conversion.
  const [closeSize, setCloseSize] = useState<string | number>("");
  const [formError, setFormError] = useState<FormError>();
  const [pending, setPending] = useState(false);
  const [notice, setNotice] = useState<Notice>();
  const [, expireMarks] = useState(0);
  const stamp = `${session}:${revision}:${reload}`;
  const historyVisible = tab >= 2 && tab <= 4;
  const usdtAccount = useFuturesUsdt(stamp);
  const current = snapshot?.stamp === stamp && snapshot.sameSession() ? snapshot : undefined;
  const ledger = transactions?.stamp === stamp ? transactions.result : undefined;
  const fetchTransactions = tab === 5 && ledger === undefined;
  const refresh = () => { if (onChange) onChange(); else setReload(value => value + 1); };

  useEffect(() => {
    let sameSession = guardAccountSession();
    function sessionChanged() {
      if (sameSession()) return;
      sameSession = guardAccountSession();
      dialog.current?.close();
      cancelDialog.current?.close();
      setDraft(undefined);
      setTool(undefined);
      toolTrigger.current = null;
      setReplay(undefined);
      replayTrigger.current = null;
      setCancellation(undefined);
      setPositionReview(undefined);
      setSelected(undefined);
      if (historyPage) setOrderFilter(emptyOrderFilter);
      setNotice(undefined);
      onPositionSnapshot?.(undefined);
      setSession(value => value + 1);
    }
    window.addEventListener("muani-session", sessionChanged);
    window.addEventListener("storage", sessionChanged);
    return () => {
      window.removeEventListener("muani-session", sessionChanged);
      window.removeEventListener("storage", sessionChanged);
    };
  }, [historyPage, onPositionSnapshot]);

  useEffect(() => {
    const controller = new AbortController();
    const sameSession = guardAccountSession();
    let walletTimer: ReturnType<typeof setTimeout>;
    let orderTimer: ReturnType<typeof setTimeout>;
    const live = () => !controller.signal.aborted && sameSession();
    const signal = () => AbortSignal.any([controller.signal, AbortSignal.timeout(15_000)]);
    function save(update: Partial<Pick<Snapshot, "wallets" | "orders">>) {
      if (live()) setSnapshot(previous => live() ? { ...(previous?.stamp === stamp ? previous : { stamp, sameSession }), ...update } : previous);
    }
    async function readWallets() {
      const [wallets] = await Promise.allSettled([loadRows<FuturesWallet>("futures-wallets", signal())]);
      if (live()) onPositionSnapshot?.(wallets.status === "fulfilled" ? { wallets: wallets.value, revision, sameSession } : undefined);
      save({ wallets });
      return wallets;
    }
    async function readOrders() {
      const [orders] = await Promise.allSettled([loadRows<FuturesOrder>("futures-orders", signal())]);
      save({ orders });
      return orders;
    }
    // ponytail: private reads only. Initial refresh can beat the matcher; use push only with an authenticated order stream.
    const fastUntil = revision > 0 ? Date.now() + 6_000 : 0;
    async function readLive(kind: "wallet" | "order", initial = false) {
      if (!live()) return;
      if (initial || document.visibilityState !== "hidden") {
        const result = await (kind === "wallet" ? readWallets() : readOrders());
        if (result.status === "rejected" && (result.reason as Error)?.message === "session") return;
      }
      if (terminal && live()) {
        const timer = setTimeout(() => void readLive(kind), Date.now() < fastUntil ? 800 : 5_000);
        if (kind === "wallet") walletTimer = timer; else orderTimer = timer;
      }
    }
    void readLive("wallet", true);
    void readLive("order", true);
    return () => { controller.abort(); clearTimeout(walletTimer); clearTimeout(orderTimer); };
  }, [stamp, revision, onPositionSnapshot, terminal]);

  useEffect(() => {
    if (!historyVisible) return;
    const controller = new AbortController();
    const sameSession = guardAccountSession();
    let timer: ReturnType<typeof setTimeout>;
    const live = () => !controller.signal.aborted && sameSession();
    async function readHistory() {
      if (!live()) return;
      if (!terminal || document.visibilityState !== "hidden") {
        const [history] = await Promise.allSettled([loadRows<FuturesOrder>("futures-history", AbortSignal.any([controller.signal, AbortSignal.timeout(15_000)]))]);
        if (!live()) return;
        setSnapshot(previous => live() ? { ...(previous?.stamp === stamp ? previous : { stamp, sameSession }), history } : previous);
        if (history.status === "rejected" && (history.reason as Error)?.message === "session") return;
      }
      if (terminal) timer = setTimeout(() => void readHistory(), 5_000);
    }
    void readHistory();
    return () => { controller.abort(); clearTimeout(timer); };
  }, [stamp, terminal, historyVisible]);

  useEffect(() => {
    if (!fetchTransactions) return;
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(15_000)]);
    const sameSession = guardAccountSession();
    void Promise.allSettled([loadRows<FuturesTransaction>("futures-transactions", signal)]).then(([result]) => {
      if (!controller.signal.aborted && sameSession()) setTransactions({ stamp, result });
    });
    return () => controller.abort();
  }, [fetchTransactions, stamp]);

  useEffect(() => {
    const panel = dialog.current;
    if (!panel) return;
    if (draft?.stamp === stamp && draft.market === symbol) {
      if (!panel.open) panel.showModal();
    } else if (panel.open) panel.close();
  }, [draft, stamp, symbol]);

  useEffect(() => {
    if (positionReview) dialog.current?.querySelector<HTMLButtonElement>("[data-dismiss]")?.focus();
  }, [positionReview]);

  useEffect(() => {
    const panel = cancelDialog.current;
    if (!panel || !cancellation) return;
    if (cancellation.stamp !== stamp || cancellation.market !== symbol || tab !== 1 || !current?.sameSession()) {
      panel.close();
      setCancellation(undefined);
    } else if (!panel.open) {
      panel.showModal();
      panel.querySelector<HTMLButtonElement>("[data-dismiss]")?.focus();
    }
  }, [cancellation, stamp, symbol, tab, current]);

  const scope = (market: string) => typeof market === "string" && (!currentMarket || !symbol || marketKey(market) === marketKey(symbol));
  const wallets = current?.wallets?.status === "fulfilled" ? current.wallets.value.filter(wallet => wallet && scope(wallet.symbol)) : [];
  const now = Date.now();
  let nextExpiry = Infinity;
  const positions = wallets.flatMap(wallet => sides.flatMap(side => {
    if (sideFilter && side !== sideFilter) return [];
    const sideData = positionSide(wallet, side);
    if (!sideData || !(sideData.volume > 0) || !Number.isFinite(sideData.volume)) return [];
    const quote = quotes?.[wallet.symbol];
    const mark = freshMark(quote, now);
    const markTime = quote?.markTime;
    if (mark !== null && markTime !== undefined) nextExpiry = Math.min(nextExpiry, markTime + MARK_STALE_MS + 1);
    const spec = specs?.[wallet.symbol];
    const share = positive(wallet.share) ?? (historyPage && wallet.share == null ? positive(spec?.share) : null);
    const size = share === null ? null : finite(sideData.volume * share);
    const pnl = mark !== null && size !== null && sideData.entry !== null
      ? finite((side === "Long" ? mark - sideData.entry : sideData.entry - mark) * size) : null;
    const cap = Math.min(MAX_CONTRACTS, Math.floor(sideData.closable));
    const shared = isPooledFuturesSymbol(wallet.symbol) && usdtAccount?.enabled !== false;
    const sharedCross = shared && wallet.pattern === "CROSSED";
    return [{ key: `${wallet.id}:${side}`, wallet, side, ...sideData, share, size, mark, pnl, sharedCross,
      markTime: mark === null ? undefined : markTime,
      roe: pnl !== null && sideData.margin ? finite(pnl / sideData.margin) : null,
      notional: size !== null && mark !== null ? finite(size * mark) : null,
      mmr: spec?.mmr ?? null, liq: liquidationEstimate(wallet.share == null && share !== null ? { ...wallet, share } : wallet, spec, side, mark, shared), cap,
      tpInput: levelInput(side === "Long" ? wallet.longTp : wallet.shortTp),
      slInput: levelInput(side === "Long" ? wallet.longSl : wallet.shortSl) }];
  }));

  useEffect(() => {
    if (tab !== 0 || !Number.isFinite(nextExpiry)) return;
    const timer = setTimeout(() => expireMarks(value => value + 1), Math.max(1, nextExpiry - Date.now()));
    return () => clearTimeout(timer);
  }, [nextExpiry, tab]);

  if (sort === "market") positions.sort((a, b) => a.wallet.symbol.localeCompare(b.wallet.symbol) || a.side.localeCompare(b.side));
  if (sort === "pnl-up" || sort === "pnl-down") positions.sort((a, b) => a.pnl === null ? (b.pnl === null ? 0 : 1)
    : b.pnl === null ? -1 : (sort === "pnl-up" ? a.pnl - b.pnl : b.pnl - a.pnl));
  const scopedOrders = current?.orders?.status === "fulfilled" ? current.orders.value.filter(o => usableOrder(o) && o.status === "ENTRUST_ING" && scope(o.symbol)) : [];
  const history = current?.history?.status === "fulfilled" ? current.history.value.filter(usableOrder) : [];
  const selectedOrder = selected?.sameSession() ? selected.order : undefined;
  const names = [en ? "Positions" : "Posisi", en ? "Open Orders" : confirmInDialog ? "Order terbuka" : "Open Order", t("Riwayat Order"), en ? "Position History" : "Riwayat Posisi",
    en ? "Order Details" : "Detail Order", en ? "Transactions" : "Transaksi", en ? "Assets" : "Aset"];
  // ponytail: counts and filters use the loaded page; add server-backed paging for the full history.
  const counts = [current?.wallets?.status === "fulfilled" ? positions.length : null, current?.orders?.status === "fulfilled" ? scopedOrders.length : null];
  const recentCount = en ? "Count reflects the recent open orders loaded." : "Jumlah hanya mencakup order terbuka terbaru yang dimuat.";

  const formats = useMemo(() => {
    const lang = en ? "en-US" : "id-ID";
    return {
      number: new Intl.NumberFormat("en-US", { maximumFractionDigits: 12 }),
      signed: new Intl.NumberFormat("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 8, signDisplay: "exceptZero" }),
      percent: new Intl.NumberFormat("en-US", { style: "percent", maximumFractionDigits: 2 }),
      roe: new Intl.NumberFormat("en-US", { style: "percent", maximumFractionDigits: 2, signDisplay: "exceptZero" }),
      date: new Intl.DateTimeFormat(lang, { dateStyle: "short", timeStyle: "medium", timeZone: "Asia/Jakarta", hourCycle: "h23" }),
      prices: Array.from({ length: 13 }, (_, digits) => new Intl.NumberFormat("en-US", { minimumFractionDigits: digits, maximumFractionDigits: 12 })),
      btcQuote: new Intl.NumberFormat("en-US", { minimumFractionDigits: 1, maximumFractionDigits: 1 }),
    };
  }, [en]);
  const number = (value: unknown) => typeof value === "number" || (typeof value === "string" && /^[-+]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(value)) ? Number(value) : NaN;
  const unitSuffix = (unit?: string) => unit && <span className="text-xs font-normal text-muted-foreground"> {unit}</span>;
  const amount = (value: unknown, unit?: string, format = formats.number) => {
    const n = number(value);
    return Number.isFinite(n) ? <>{format.format(n)}{unitSuffix(unit)}</> : dash;
  };
  const formatSummary = (value: number | null | undefined, unit?: string, digits: 1 | 2 = 2, signed = false) => {
    if (value == null || !Number.isFinite(value)) return dash;
    const summary = <>{futuresSummary(value, digits, signed)}{unitSuffix(unit)}</>;
    return historyPage && unit ? <span title={`${value} ${unit}`}>{summary}</span> : summary;
  };
  const priceSummary = (value: unknown, market: string, live = false) => formatSummary(positive(value), market.split("/")[1], live && futuresDisplayDp(market, priceScales?.[market]) === 1 ? 1 : 2);
  const price = (value: unknown, market: string, live = false) => amount(positive(value), market.split("/")[1],
    live && futuresDisplayDp(market, priceScales?.[market]) === 1 ? formats.btcQuote : formats.prices[priceScales?.[market] ?? 2] ?? formats.prices[2]);
  const historyAmount = (value: number | null, unit: string, digits: number) => {
    if (value === null || !Number.isFinite(value)) return dash;
    const minimum = 10 ** -digits, format = historyPrices[digits];
    return <span title={unit ? `${value} ${unit}` : String(value)}>{value > 0 && value < minimum ? `<${format.format(minimum)}` : format.format(value)}{unitSuffix(unit)}</span>;
  };
  const historyPrice = (value: unknown, market: string, withUnit = true) => historyAmount(positive(value), withUnit ? market.split("/")[1] : "", futuresDisplayDp(market, priceScales?.[market]));
  const summaryPrice = (value: unknown, market: string, live = false) => historyPage ? historyPrice(value, market) : priceSummary(value, market, live);
  const pnlIdrLine = (pnl: number | null) => {
    const value = historyPage && pnl !== null && fx != null && Number.isFinite(fx) && fx > 0 ? finite(pnl * fx) : null;
    return value === null ? null : <small className="fa-pnl-idr block font-normal text-muted-foreground" title={en ? "Approximate value in IDR" : "Perkiraan nilai dalam IDR"}>≈ {pnlIdrText(value)}</small>;
  };
  const date = (value: number | string) => {
    const ms = epoch(value);
    return ms > 0 && ms <= 8.64e15 ? formats.date.format(ms) : dash;
  };
  const tone = (value: number | null) => value !== null && value > 0 ? "text-accent" : value !== null && value < 0 ? "text-color-004" : "";
  const unit = en ? "contracts" : "kontrak";
  const mode = (pattern: string) => pattern === "CROSSED" ? "Cross" : pattern === "FIXED" ? "Isolated" : "—";
  const selectTab = (index: number) => {
    if (historyPage && index !== tab) setOrderFilter(emptyOrderFilter);
    setTab(index);
  };
  const activateTab = (index: number) => {
    selectTab(index);
    requestAnimationFrame(() => document.getElementById(`${id}-tab-${index}`)?.focus());
  };

  async function submit(action: () => Promise<unknown>, confirmation?: string) {
    if (inFlight.current || !current?.sameSession() || (confirmation != null && !window.confirm(confirmation)) || !current.sameSession()) return;
    inFlight.current = true;
    dialog.current?.close();
    cancelDialog.current?.close();
    document.getElementById(`${id}-tab-${tab}`)?.focus({ preventScroll: true });
    setPending(true);
    setNotice(undefined);
    let result: Notice | undefined;
    try {
      await action();
    } catch (error) {
      const reason = error instanceof Error ? error.message : "";
      result = reason === "session" ? "session" : ["rejected", "invalid_input", "unlisted"].includes(reason) ? "rejected" : "unknown";
    } finally {
      if (current.sameSession()) {
        setNotice(result);
        // Acknowledgment can precede settlement. Refresh reads only.
        refresh();
      }
      inFlight.current = false;
      setPending(false);
    }
  }

  function startEdit(position: typeof positions[number], kind: Draft["kind"]) {
    if (inFlight.current || !current?.sameSession() || !tradableSymbol(position.wallet.symbol)) return;
    if (kind === "tpsl" ? position.tpInput === undefined || position.slInput === undefined : position.cap < 1) return;
    const share = terminal ? positive(position.wallet.share) : null;
    setFormError(undefined);
    setPositionReview(undefined);
    setCloseSize(position.cap);
    setDraft({ stamp, market: symbol, kind, symbol: position.wallet.symbol, side: position.side, cap: position.cap, share, positionKey: position.key, tp: position.tpInput, sl: position.slInput });
  }

  const lotsFor = (text: string, share: number | null) => share
    ? contractsForFuturesSize(text, "base", { share }, null, undefined) : validContracts(text) ? Number(text) : null;
  const closeAmount = (count: number, share: number | null) => share
    ? levelFormat.format(futuresSizeValue(count, "base", { share }, null, undefined) ?? 0) : String(count);

  function sendPositionAction(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!draft || draft.stamp !== stamp || draft.market !== symbol || !dialog.current?.open || !current?.sameSession() || !tradableSymbol(draft.symbol)) return;
    if (terminal && positionReview) {
      if ((event.nativeEvent as SubmitEvent).submitter === reviewButton.current) void submit(positionReview.send);
      return;
    }
    const review = (send: () => Promise<unknown>, confirmation: string) => {
      if (terminal) setPositionReview({ confirmation, send });
      else void submit(send, confirmation);
    };
    const { symbol: market, side, kind, cap } = draft;
    const shared = isPooledFuturesSymbol(market) && usdtAccount?.enabled !== false;
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name) ?? "").trim();
    if (kind === "tpsl") {
      const tp = text("tp"), sl = text("sl");
      if (draft.tp === undefined || draft.sl === undefined || [tp, sl].some(level => level !== "" && !validFuturesPrice(level, shared))) {
        setFormError("levels"); return;
      }
      review(() => accountApi("futures-tpsl", { symbol: market, direction: directionOf(side, false), tp: asDecimal(tp) || "0", sl: asDecimal(sl) || "0" }),
        `${en ? "Update TP/SL for the entire position" : "Ubah TP/SL untuk seluruh posisi"} ${market} ${side}?\nTP: ${tp || (en ? "clear" : "hapus")}\nSL: ${sl || (en ? "clear" : "hapus")}`);
      return;
    }
    const raw = text("volume"), limit = text("price");
    const volume = terminal && typeof closeSize === "number" ? closeSize : lotsFor(raw, draft.share);
    if (volume === null || !Number.isSafeInteger(volume) || volume < 1 || volume > cap) { setFormError("volume"); return; }
    if (kind === "limit" && !validFuturesPrice(limit, shared)) { setFormError("price"); return; }
    const terms = kind === "market" ? (en ? "at market price" : "pada harga pasar") : `${en ? "at a limit of" : "dengan harga limit"} ${limit} USDT`;
    const size = draft.share ? `${closeAmount(volume, draft.share)} ${market.split("/")[0]}` : `${formats.number.format(volume)} ${unit}`;
    review(() => accountApi("futures-close", { symbol: market, direction: directionOf(side, true), type: kind === "market" ? "MARKET_PRICE" : "LIMIT_PRICE",
      volume, entrustPrice: kind === "market" ? "0" : asDecimal(limit) }),
    `${en ? "Close" : "Tutup"} ${market} ${side} · ${size} ${terms}?`);
  }

  const activeTool = tool?.stamp === stamp && tool.market === symbol && tab === 0 && current?.sameSession() ? tool : undefined;
  const toolPosition = activeTool && positions.find(p => p.key === activeTool.key);
  useEffect(() => {
    if (tool && !toolPosition) {
      setTool(undefined);
      toolTrigger.current = null;
    }
  }, [tool, toolPosition?.key]);

  function closeTool() {
    setTool(undefined);
    toolTrigger.current?.focus({ preventScroll: true });
    toolTrigger.current = null;
  }

  const liveReplay = replay?.stamp === stamp && replay.market === symbol && current?.sameSession() ? replay.target : undefined;
  useEffect(() => {
    if (replay && !liveReplay) { setReplay(undefined); replayTrigger.current = null; }
  }, [replay, liveReplay]);

  function replayButton(target: () => ReplayTarget, label: string) {
    return <button type="button" className={`${button} fa-replay-button`} aria-haspopup="dialog" aria-label={`Replay ${label}`} disabled={pending}
      onClick={event => {
        if (inFlight.current || !current?.sameSession()) return;
        replayTrigger.current = event.currentTarget;
        setReplay({ target: target(), market: symbol, stamp });
      }}>Replay</button>;
  }

  function positionTools(p: typeof positions[number]) {
    const pair = p.wallet.symbol;
    const leverage = p.leverage === null ? null : `${p.leverage}x`;
    const editLabel = en ? "Edit leverage" : "Sesuaikan leverage";
    const shareLabel = en ? "Share position" : "Bagikan posisi";
    function openTool(kind: PositionTool["kind"], trigger: HTMLButtonElement) {
      if (inFlight.current || !current?.sameSession() || !tradableSymbol(pair)) return;
      toolTrigger.current = trigger;
      const selection = { market: symbol, stamp, key: p.key };
      if (kind === "leverage") { setTool({ ...selection, kind }); return; }
      // Capture only the visible position metrics, never details of the account.
      const usableMark = freshMark(quotes?.[pair]);
      const pnl = usableMark === null ? null : p.pnl;
      const pnlIdr = pnl !== null && fx != null && Number.isFinite(fx) && fx > 0 ? finite(pnl * fx) : null;
      setShareCaption(index => index + 1);
      setTool({ ...selection, kind, snapshot: { pair, side: p.side, time: `${formats.date.format(Date.now())} WIB`,
        marginMode: p.wallet.pattern === "CROSSED" || p.wallet.pattern === "FIXED" ? mode(p.wallet.pattern) : null, leverage,
        roe: usableMark !== null && p.roe !== null ? formats.roe.format(p.roe) : null,
        pnl: pnl === null ? null : `${futuresSummary(pnl, 2, true)} USDT`,
        pnlIdr: pnlIdr === null ? null : `(${pnlIdrText(pnlIdr)})`,
        entry: p.entry === null ? null : `${futuresSummary(p.entry)} USDT`,
        mark: usableMark === null ? null : `${formats.number.format(usableMark)} USDT` } });
    }
    return <span className="fa-position-tools">
      <button type="button" className={focus} aria-haspopup="dialog" aria-label={`${editLabel} ${pair} ${p.side}`} title={editLabel} onClick={event => openTool("leverage", event.currentTarget)}>
        <svg width="13" height="13" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="m3 10 6.5-6.5 2 2L5 12H3v-2Zm6.5-6.5L11 2l2 2-1.5 1.5M3 14h10"/></svg>
      </button>
      <button type="button" className={focus} aria-haspopup="dialog" aria-label={`${shareLabel} ${pair} ${p.side}`} title={shareLabel} onClick={event => openTool("share", event.currentTarget)}>
        <svg width="13" height="13" viewBox="0 0 16 16" fill="none" stroke="currentColor" strokeWidth="1.5" aria-hidden="true"><path d="m5 8 6-4M5 8l6 4"/><circle cx="4" cy="8" r="1.5"/><circle cx="12" cy="3.5" r="1.5"/><circle cx="12" cy="12.5" r="1.5"/></svg>
      </button>
    </span>;
  }

  const closeMarket = en ? "Close market" : "Tutup market";
  const closeLimit = en ? "Close limit" : "Tutup limit";
  const editTpSl = en ? "Edit TP/SL" : "Ubah TP/SL";
  const unavailableLevels = en ? "TP/SL levels unavailable" : "Level TP/SL tidak tersedia";
  const actions = (position: typeof positions[number]) => {
    const { wallet, side, cap, tpInput, slInput } = position;
    const unavailable = pending || !tradableSymbol(wallet.symbol);
    const menu = [["tpsl", editTpSl, tpInput === undefined || slInput === undefined], ["market", closeMarket, cap < 1], ["limit", closeLimit, cap < 1]] as const;
    return <div className="fa-actions flex flex-wrap items-center justify-end gap-2">
      {(positionLayout ? [menu[1], menu[0], menu[2]] : menu).map(([kind, label, blocked]) =>
        <button key={kind} type="button" data-action={positionLayout ? kind : undefined} className={`${button}${positionLayout && kind === "market" ? " fa-primary" : ""}`} aria-haspopup="dialog" aria-label={`${label} ${wallet.symbol} ${side}`}
          disabled={unavailable || blocked} title={blocked ? (kind === "tpsl" ? unavailableLevels
            : en ? "No size available to close" : "Tidak ada jumlah yang bisa ditutup") : historyPage ? label : undefined}
          onClick={() => startEdit(position, kind)}>{!positionLayout ? label : kind === "tpsl" ? "TP/SL" : kind === "market" ? (en ? "Close" : "Tutup") : "Limit"}</button>)}
    </div>;
  };
  const sharedUnavailable = t("Saldo Futures bersama belum tersedia.");
  const crossRisk = usdtAccount?.enabled === true
    ? t("Risiko likuidasi Cross dihitung untuk seluruh akun bersama, bukan per kontrak.") : sharedUnavailable;
  const positionLabels = [en ? "Unrealized PnL / ROE" : "PnL belum terealisasi / ROE", en ? "Position size" : "Ukuran posisi", en ? "Notional" : "Nilai posisi",
    en ? "Position margin" : "Margin posisi", t("Harga Masuk"), t("Harga Mark"), en ? "Est. liquidation price" : "Estimasi harga likuidasi",
    "MMR", en ? "Locked / closable" : "Terkunci / bisa ditutup", "TP / SL"];
  const positionSize = (size: number | null, count: number, base: string) => historyPage
    ? size === null ? amount(count, unit) : historyAmount(size, base, size > 0 && size < 0.01 ? 8 : 2)
    : formatSummary(size, base);
  const sizeForLots = (p: typeof positions[number], lots: number) => positionSize(p.share === null ? null : finite(lots * p.share), lots, p.wallet.symbol.split("/")[0]);
  const positionValues = (p: typeof positions[number]): Metric[] => {
    const market = p.wallet.symbol;
    const base = market.split("/")[0];
    const cleanPrice = positionLayout ? summaryPrice : price;
    const pnl = positionLayout ? formatSummary(p.pnl, "USDT", 2, true) : amount(p.pnl, "USDT", formats.signed);
    const protection = historyPage && !p.tp && !p.sl ? dash : <>
      <span className={positionLayout ? "text-accent" : undefined}>{historyPage ? historyPrice(p.tp, market, false) : cleanPrice(p.tp, market)}</span> / <span className={positionLayout ? "text-color-004" : undefined}>{historyPage ? historyPrice(p.sl, market, false) : cleanPrice(p.sl, market)}</span>
      {historyPage && unitSuffix(market.split("/")[1])}
    </>;
    const mark = cleanPrice(p.mark, market, true);
    const values = [p.pnl === null ? dash : <><span className={tone(p.pnl)}>{pnl} <span className="text-xs">({amount(p.roe, undefined, formats.roe)})</span></span>{pnlIdrLine(p.pnl)}</>,
      positionLayout ? positionSize(p.size, p.volume, base) : <>{amount(p.size, base)}<span className="block text-xs text-muted-foreground">{amount(p.volume, unit)}</span></>,
      positionLayout ? formatSummary(p.notional, "USDT") : amount(p.notional, "USDT"), positionLayout ? formatSummary(p.margin, "USDT") : amount(p.margin, "USDT"), cleanPrice(p.entry, market),
      historyPage && p.markTime ? <span className="fa-mark-quote" data-mark-time={p.markTime}>{mark}<small className="fa-mark-stamp block text-muted-foreground">{formats.date.format(p.markTime)} WIB</small></span> : mark,
      cleanPrice(p.liq, market, true), amount(p.mmr, undefined, formats.percent),
      terminal ? null : historyPage ? <>{sizeForLots(p, p.locked)} / {sizeForLots(p, p.closable)}</> : <>{amount(p.locked)} / {amount(p.closable, unit)}</>,
      p.tpInput === undefined || p.slInput === undefined ? <span title={unavailableLevels}>{protection} <span className="sr-only">{unavailableLevels}</span></span> : protection];
    return positionLabels.map((label, i) => [label, values[i]]);
  };

  const typeOf = (o: FuturesOrder) => o.type === "LIMIT_PRICE" ? "Limit" : o.type === "MARKET_PRICE" ? "Market" : o.type === "SPOT_LIMIT" ? "Trigger" : o.type;
  const sideOf = (o: FuturesOrder) => ["BUY", "SELL"].includes(o.direction) && ["OPEN", "CLOSE"].includes(o.entrustType)
    ? `${o.entrustType === "OPEN" ? en ? "Open" : "Buka" : en ? "Close" : "Tutup"} ${(o.direction === "BUY") === (o.entrustType === "OPEN") ? "Long" : "Short"}` : "—";
  const statusOf = (o: FuturesOrder) => o.status === "ENTRUST_SUCCESS" ? (en ? "Filled" : "Terisi")
    : o.status === "ENTRUST_CANCEL" ? (en ? "Canceled" : "Dibatalkan") : o.status === "ENTRUST_FAILURE" ? (en ? "Failed" : "Gagal")
      : o.status === "ENTRUST_ING" ? (en ? "Open" : "Terbuka") : (o.status || "—");
  const orderPrice = (o: FuturesOrder) => o.type === "MARKET_PRICE" ? dash
    : o.type === "SPOT_LIMIT" && nonnegative(o.entrustPrice) === 0 ? "Market" : price(o.entrustPrice, o.symbol);
  const displayOrderPrice = (o: FuturesOrder) => o.type === "MARKET_PRICE" || (o.type === "SPOT_LIMIT" && nonnegative(o.entrustPrice) === 0)
    ? (en ? "Market" : "Pasar") : summaryPrice(o.entrustPrice, o.symbol);
  const orderSize = (o: FuturesOrder, value: unknown) => {
    const count = nonnegative(value);
    // A current listing cannot establish the original contract size of a historical fill.
    const share = positive(o.shareNumber) ?? (historyPage && (o.status !== "ENTRUST_ING" || o.shareNumber != null) ? null : positive(specs?.[o.symbol]?.share));
    const size = count === null || share === null ? null : finite(count * share);
    return historyPage && count !== null ? positionSize(size, count, o.symbol.split("/")[0]) : formatSummary(size, o.symbol.split("/")[0]);
  };
  const triggerPrice = (o: FuturesOrder) => price(o.triggerPrice, o.symbol);
  const filledPrice = (o: FuturesOrder) => positive(o.tradedVolume) !== null ? price(o.tradedPrice, o.symbol) : dash;
  const realizedPnl = (o: FuturesOrder, exact = !terminal) => !isCloseFill(o) ? dash : exact
    ? amount(o.profitAndLoss, o.symbol.split("/")[1], formats.signed) : formatSummary(number(o.profitAndLoss), o.symbol.split("/")[1], 2, true);
  const orderTime = `${en ? "Order time" : "Waktu order"} (WIB)`;
  const orderPriceLabel = en ? "Order price" : "Harga order";
  const fillPriceLabel = en ? "Avg. fill price" : "Harga eksekusi rata-rata";
  const detailButton = (o: FuturesOrder) => <button type="button" className={button} disabled={!orderId(o.id)} aria-label={`${names[4]} #${o.id}`}
    onClick={() => { if (current?.sameSession()) { setSelected({ order: o, sameSession: current.sameSession }); activateTab(4); } }}>{en ? "Details" : "Detail"}</button>;
  const cancelButton = (o: FuturesOrder) => <button type="button" className={button} disabled={pending || !orderId(o.id)} aria-label={`${t("Batalkan")} #${o.id} (${o.symbol})`} aria-haspopup={confirmInDialog ? "dialog" : undefined}
    onClick={() => {
      if (inFlight.current || !current?.sameSession() || !orderId(o.id) || o.status !== "ENTRUST_ING") return;
      if (confirmInDialog) setCancellation({ stamp, market: symbol, order: o });
      else void submit(() => accountApi("futures-cancel", { id: o.id }), `${en ? "Cancel order" : "Batalkan order"} #${o.id} (${o.symbol})?`);
    }}>{t("Batalkan")}</button>;
  function confirmCancellation(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!cancelDialog.current?.open || !cancellation || cancellation.stamp !== stamp || cancellation.market !== symbol || tab !== 1 || !current?.sameSession()) return;
    const { order } = cancellation;
    if (!orderId(order.id) || !scopedOrders.some(o => o.id === order.id && o.symbol === order.symbol)) return;
    void submit(() => accountApi("futures-cancel", { id: order.id }));
  }

  const orderList = tab === 1 && !terminal ? scopedOrders : tab === 2 || tab === 3 ? history.filter(o => scope(o.symbol) && (tab !== 3 || isCloseFill(o))) : [];
  const orderPairs = historyPage ? [...new Set(orderList.map(o => o.symbol))].sort() : [];
  const filterField = (key: keyof typeof orderFilter, label: string, options: readonly (readonly [string, string])[]) => <label className="asset-order-field">{label}
    <select value={orderFilter[key]} onChange={event => {
      const value = event.currentTarget.value;
      setOrderFilter(previous => ({ ...previous, [key]: value }));
    }}><option value="">{en ? "All" : "Semua"}</option>{options.map(([value, text]) => <option key={value} value={value}>{text}</option>)}</select>
  </label>;
  const cutoff = orderFilter.days ? now - Number(orderFilter.days) * 86_400_000 : 0;
  const filteredOrders = historyPage ? orderList.filter(o => (!orderFilter.pair || o.symbol === orderFilter.pair) &&
    (!orderFilter.type || o.type === orderFilter.type) && (!orderFilter.action || o.entrustType === orderFilter.action) &&
    (!cutoff || epoch(o.createTime) >= cutoff && epoch(o.createTime) <= now)) : orderList;
  const conciseOrders = terminal || historyPage;
  const orderRows = filteredOrders.map(o => ({
    key: o.id, cells: [o.symbol, sideOf(o), typeOf(o), conciseOrders ? displayOrderPrice(o) : orderPrice(o), conciseOrders ? summaryPrice(o.triggerPrice, o.symbol) : triggerPrice(o),
      conciseOrders ? <>{orderSize(o, o.tradedVolume)} / {orderSize(o, o.volume)}</> : <>{amount(o.tradedVolume)} / {amount(o.volume)}</>,
      conciseOrders && positive(o.tradedVolume) !== null ? summaryPrice(o.tradedPrice, o.symbol) : filledPrice(o),
      statusOf(o), date(o.createTime), ...(tab === 1 ? [] : [realizedPnl(o)]),
      <div className="fa-actions flex justify-end gap-2">{detailButton(o)}{tab === 1 && cancelButton(o)}
        {tab === 3 && tradableSymbol(o.symbol) && replayButton(() => ({ symbol: o.symbol, side: o.direction === "SELL" ? "Long" : "Short", closeId: o.id }), `${o.symbol} #${o.id}`)}</div>],
  }));
  const orderColumns = ["Market", en ? "Position" : "Posisi", t("Tipe"), orderPriceLabel, t("Harga Pemicu"),
    `${en ? "Filled / ordered" : "Terisi / jumlah"}${conciseOrders ? "" : ` (${unit})`}`, fillPriceLabel, "Status", orderTime, ...(tab === 1 ? [] : [t("PnL Terealisasi")]), t("Aksi")];
  const transactionRows = tab === 5 && ledger?.status === "fulfilled" ? ledger.value.filter(row => row && orderId(row.id) && typeof row.symbol === "string" && [19, 20, 21].includes(row.type)).map(row => ({ key: row.id,
    cells: [row.type === 19 ? (en ? "Contract fee" : "Biaya kontrak") : row.type === 20 ? (en ? "Contract profit" : "Laba kontrak") : (en ? "Contract loss" : "Rugi kontrak"),
      row.symbol, date(row.createTime), terminal ? formatSummary(number(row.amount), row.symbol, 2, true) : amount(row.amount, row.symbol, formats.signed)],
  })) : [];
  const assetAmount = (value: string | number | null) => terminal ? formatSummary(nonnegative(value), "USDT") : amount(value, "USDT");
  const assetRows: Row[] = legacyFuturesWallets(wallets, usdtAccount).map(w => ({ key: w.id,
    cells: [w.symbol, assetAmount(w.balance), assetAmount(w.frozenBalance), mode(w.pattern)] }));
  const showSharedAssets = usdtAccount?.enabled === true;
  const sharedAvailable = futuresUsdtAmount(usdtAccount, "available");
  if (showSharedAssets) assetRows.unshift({ key: "shared-usdt", cells: [t("Futures USDT bersama"), assetAmount(sharedAvailable),
    assetAmount(futuresUsdtAmount(usdtAccount, "reserved")), dash] });
  const orderSource = current?.history?.status === "fulfilled" ? current.history : current?.orders ?? current?.history;
  const source = [current?.wallets, current?.orders, current?.history, current?.history, orderSource, ledger, current?.wallets][tab];
  const empty = (message: ReactNode, illustration = false) => <div role="status" className={`fa-empty grid min-h-28 place-items-center px-4 py-4 text-center text-xs text-muted-foreground${historyPage ? " asset-order-empty" : ""}`}>
    {historyPage && illustration && <svg viewBox="0 0 60 60" width="60" height="60" aria-hidden="true"><path d="M13 29 20 16h20l7 13v18H13Z" fill="var(--color-005)" stroke="var(--border)" strokeWidth="2"/><path d="M13 29h10l3 6h8l3-6h10M30 9v4M19 8l3 4m19-4-3 4" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"/></svg>}
    {terminal && illustration && <svg width="88" height="86" viewBox="0 0 80 80" fill="none" aria-hidden="true">
      <path d="M34 39h35a2 2 0 0 1 1 3L61 67H31l1-26a2 2 0 0 1 2-2Z" fill="var(--color-006)" />
      <path d="m24 17 31 .4a2 2 0 0 1 2 2l-.5 43-35-.4.5-43a2 2 0 0 1 2-2Z" fill="currentColor" />
      <path d="M28 28h23m-23 7h11" stroke="var(--background)" strokeWidth="2" />
      <path d="M11 41h9l7 6h25a2 2 0 0 1 2 1l7 20H19a2 2 0 0 1-2-1L9 43a2 2 0 0 1 2-2Z" fill="var(--fa-folder)" />
    </svg>}
    {message}
  </div>;
  const noRows = (message: string) => !source ? empty(t("Memuat akun…")) : source.status === "rejected"
    ? empty("reason" in source && source.reason instanceof Error && source.reason.message === "session"
      ? <LocalizedLink href="/pro/id/login" className={`${focus} font-semibold text-primary underline`}>{en ? "Log in to view your account." : "Login untuk melihat akun."}</LocalizedLink>
      : <button type="button" className={button} disabled={pending} onClick={refresh}>{en ? "Account data unavailable. Try again." : "Data akun belum tersedia. Coba lagi."}</button>)
    : empty(message, historyPage || tab === 0 || tab === 1);

  const tabsLabel = t("Aktivitas Futures");
  const tableLabel = `${t("Tabel")} ${names[tab]}`;
  const viewLabel = en ? "Position view" : "Tampilan posisi";
  const showMarketControl = !!symbol && tab !== 4 && tab !== 5;
  const dialogTitle = draft?.kind === "tpsl" ? editTpSl : draft?.kind === "limit" ? closeLimit : closeMarket;
  const draftPosition = positionLayout && draft ? positions.find(p => p.key === draft.positionKey) : undefined;
  const closeUnit = draft?.share ? draft.symbol.split("/")[0] : unit;
  const slideLots = draft ? Math.min(draft.cap, Math.max(1, (typeof closeSize === "number" ? closeSize : lotsFor(closeSize, draft.share)) ?? 1)) : 1;
  const coinIcon = (market: string) => <img className="fa-coin" src={marketIcon(market)} width={24} height={24} alt="" />;
  const positionIdentity = (p: typeof positions[number]) => <>
    <strong>{p.wallet.symbol.replace("/", "")}</strong>
    <small>{mode(p.wallet.pattern)} · {p.side}{p.leverage !== null ? ` · ${p.leverage}x` : ""}</small>
  </>;
  const closeNote = en ? "Market prices can change before execution." : "Harga pasar dapat berubah sebelum eksekusi.";
  const limitNote = en ? "A limit may remain open until the price reaches your limit." : "Order limit dapat tetap terbuka sampai harga mencapai batas Anda.";
  const tpSlNote = en ? "Applies to the entire position. Leave a field blank to clear that level." : "Berlaku untuk seluruh posisi. Kosongkan kolom untuk menghapus level tersebut.";
  const formErrorText = formError === "volume" ? (draft?.share
    ? (en ? `Enter an amount in ${closeUnit} within the closable limit.` : `Masukkan jumlah ${closeUnit} dalam batas yang bisa ditutup.`)
    : (en ? "Enter a whole number within the closable limit." : "Masukkan jumlah kontrak bulat dalam batas yang bisa ditutup."))
    : (isPooledFuturesSymbol(draft?.symbol) && usdtAccount?.enabled !== false
      ? (en ? "Enter a positive price with up to 16 whole and 8 decimal digits." : "Masukkan harga positif dengan maksimal 16 digit bulat dan 8 digit desimal.")
      : (en ? "Enter a positive price with up to 18 whole and 12 decimal digits." : "Masukkan harga positif dengan maksimal 18 digit bulat dan 12 digit desimal."));
  const note = notice === "rejected" ? (en ? "Request rejected. Check prices and available contracts before trying again." : "Permintaan ditolak. Periksa harga dan kontrak yang tersedia sebelum mencoba lagi.")
      : notice === "session" ? (en ? "Session expired. Log in again." : "Sesi berakhir. Silakan login kembali.")
        : (en ? "Request status unknown. Check your positions and orders before trying again." : "Status permintaan belum diketahui. Periksa posisi dan order sebelum mencoba lagi.");

  return <section data-ui className={`w-full min-w-0 bg-background text-sm text-foreground ${historyPage ? "asset-order-panel futures-account-history" : "border-t-2 border-border"}${terminal ? " futures-account-terminal" : ""}`} aria-label={tabsLabel}>
    <div className="fa-nav flex min-w-0 flex-col border-b border-border lg:flex-row lg:items-stretch">
      <div role="tablist" aria-label={tabsLabel} className={`fa-tabs flex min-w-0 flex-1 gap-4 overflow-x-auto px-4 lg:gap-5 lg:px-6${historyPage ? " asset-order-tabs" : ""}`}>
        {names.map((name, i) => <button key={i} type="button" role="tab" id={`${id}-tab-${i}`} aria-controls={`${id}-panel-${i}`} aria-selected={tab === i}
          title={i === 1 && counts[1] !== null ? recentCount : undefined} aria-describedby={i === 1 ? `${id}-recent` : undefined}
          tabIndex={tab === i ? 0 : -1} className={`${focus} min-h-11 shrink-0 whitespace-nowrap border-b-2 border-transparent font-semibold text-muted-foreground hover:text-foreground aria-selected:border-foreground aria-selected:text-foreground`}
          data-history={terminal && i > 1 && i < names.length - 1 || undefined}
          onClick={() => selectTab(i)} onKeyDown={event => {
            const indices = terminal && matchMedia("(max-width: 916px)").matches ? [0, 1, ...(tab > 1 && tab < names.length - 1 ? [tab] : []), names.length - 1] : names.map((_, index) => index);
            const at = indices.indexOf(i);
            const next = event.key === "Home" ? indices[0] : event.key === "End" ? indices.at(-1) : event.key === "ArrowRight" ? indices[(at + 1) % indices.length]
              : event.key === "ArrowLeft" ? indices[(at + indices.length - 1) % indices.length] : undefined;
            if (next !== undefined) { event.preventDefault(); activateTab(next); }
          }}>{terminal ? <span className="fa-tab-label">{name}{counts[i] != null && <span className="fa-tab-count"> ({counts[i]})</span>}</span> : <>{name}{counts[i] != null ? ` (${counts[i]})` : ""}</>}</button>)}
      </div>
      {terminal && <label className="fa-phone-history" title={en ? "Futures history" : "Riwayat Futures"}>
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true"><path d="M5 3h11l3 3v6M5 3v17h7M8 8h7M8 12h3" /><circle cx="17" cy="17" r="5" /><path d="M17 14v3l2 1" /></svg>
        <select aria-label={en ? "Futures history" : "Riwayat Futures"} value={tab > 1 && tab < names.length - 1 ? tab : ""} onChange={event => { if (event.currentTarget.value) activateTab(Number(event.currentTarget.value)); }}>
          <option value="" disabled>{en ? "History" : "Riwayat"}</option>
          {names.slice(2, -1).map((name, index) => <option key={name} value={index + 2}>{name}</option>)}
        </select>
      </label>}
      <div className="fa-nav-controls flex shrink-0 flex-wrap items-center justify-end gap-x-3 border-t border-border px-4 text-xs lg:border-t-0 lg:pr-6">
        {showMarketControl && <label className="mr-auto inline-flex min-h-11 cursor-pointer items-center gap-2">
          <input type="checkbox" className={`${focus} size-4 cursor-pointer accent-primary`} checked={currentMarket} onChange={event => setCurrentMarket(event.currentTarget.checked)} />
          {en ? "Current market only" : "Hanya market ini"}
        </label>}
        <button type="button" className={`${control}${positionLayout ? " fa-refresh" : ""}`} onClick={() => { refresh(); void onRefreshMarket?.(); }} disabled={pending || (!current && !ledger)}
          aria-label={positionLayout ? (en ? "Refresh" : "Muat ulang") : undefined} title={positionLayout ? (en ? "Refresh" : "Muat ulang") : undefined}>
          {positionLayout ? <svg width="16" height="16" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.6" aria-hidden="true"><path d="M16.5 8a6.7 6.7 0 1 0 0 4.1M17 3.5V8h-4.5" /></svg> : en ? "Refresh" : "Muat ulang"}
        </button>
      </div>
    </div>
    <span id={`${id}-recent`} className="sr-only">{recentCount}</span>
    {notice && <p role="alert" className="border-b border-border px-4 py-2 text-xs text-color-004 lg:px-6">{note}</p>}
    {names.map((_, i) => <div key={i} role="tabpanel" id={`${id}-panel-${i}`} aria-labelledby={`${id}-tab-${i}`} hidden={i !== tab} tabIndex={0} className={`fa-content ${focus}`}>
      {i !== tab ? null : i === 0 ? <>
        <div className="fa-toolbar flex flex-wrap items-center justify-between gap-2 px-4 py-2 text-xs lg:px-6">
          <div role="group" aria-label={viewLabel} className="fa-view flex rounded-md border border-border bg-color-006 p-0.5">
            <button type="button" className={`${control} text-muted-foreground aria-pressed:bg-color-005 aria-pressed:text-foreground`} aria-pressed={!compact} onClick={() => setCompact(false)}>Detail</button>
            <button type="button" className={`${control} text-muted-foreground aria-pressed:bg-color-005 aria-pressed:text-foreground`} aria-pressed={compact} onClick={() => setCompact(true)}>{en ? "Lite" : "Versi Ringan"}</button>
          </div>
          <div className="fa-filters flex min-w-0 items-center gap-1">
            <select className={`funding-picker ${focus}`} aria-label={en ? "Position side" : "Sisi posisi"} value={sideFilter} onChange={e => setSideFilter(e.currentTarget.value)}>
              <option value="">{en ? "All sides" : "Semua sisi"}</option>{sides.map(side => <option key={side}>{side}</option>)}
            </select>
            <select className={`funding-picker ${focus}`} aria-label={en ? "Sort positions" : "Urutkan posisi"} value={sort} onChange={e => setSort(e.currentTarget.value)}>
              <option value="">{en ? "Sort: Default" : "Urutkan: Bawaan"}</option><option value="market">Market A–Z</option>
              <option value="pnl-down">{en ? "Highest PnL" : "PnL tertinggi"}</option><option value="pnl-up">{en ? "Lowest PnL" : "PnL terendah"}</option>
            </select>
          </div>
          {terminal && !compact && currentMarket && symbol && <span className="fa-contract">{symbol}</span>}
        </div>
        {positions.some(p => p.sharedCross) && <p className="fa-position-note px-4 pb-2 text-xs text-muted-foreground lg:px-6">{crossRisk}</p>}
        {historyPage && positions.some(p => p.mark === null) && <p role="status" className="fa-position-note fa-mark-notice text-xs text-muted-foreground">
          {en ? "Some positions do not have a fresh mark price. Market-based estimates are hidden." : "Harga mark terbaru belum tersedia untuk beberapa posisi. Estimasi terkait tidak ditampilkan."}
        </p>}
        {!positions.length ? noRows(sideFilter || (currentMarket && symbol) ? (en ? "No positions match the filter." : "Tidak ada posisi yang cocok dengan filter.") : t("Tidak ada posisi terbuka."))
          : compact && positionLayout ? <DataTable className={historyPage ? "fa-position-table" : undefined} label={tableLabel} columns={["Futures", ...positionLabels.slice(1, 4),
            `${positionLabels[4]} / ${positionLabels[5]}`, ...positionLabels.slice(6, 8), positionLabels[0], positionLabels[9], ...(historyPage ? [positionLabels[8]] : []), t("Aksi")]}
            numbers={historyPage ? [1, 2, 3, 4, 5, 6, 7, 8, 9] : [1, 2, 3, 4, 5, 6, 7, 8]} rows={positions.map(p => {
              const values = positionValues(p).map(([, value]) => value);
              return { key: p.key, side: p.side, cells: [<><span className="fa-identity">{positionIdentity(p)}</span>{terminal && positionTools(p)}</>, ...values.slice(1, 4),
                <>{values[4]}<span className="block text-muted-foreground">{values[5]}</span></>, ...values.slice(6, 8), values[0], values[9], ...(historyPage ? [values[8]] : []), actions(p)] };
            })} />
          : compact ? <DataTable label={tableLabel} columns={["Market", en ? "Side" : "Sisi", ...positionLabels, t("Aksi")]}
            numbers={[2, 3, 4, 5, 6, 7, 8, 9, 10, 11]} rows={positions.map(p => ({ key: p.key, cells: [p.wallet.symbol,
              <>{p.side}<span className="block text-muted-foreground">{mode(p.wallet.pattern)}{p.leverage !== null ? ` · ${p.leverage}×` : ""}</span></>,
              ...positionValues(p).map(([, value]) => value), actions(p)] }))} />
          : positionLayout ? <div>{positions.map(p => {
              const values = positionValues(p);
              const market = p.wallet.symbol;
              const pnl: Metric = [en ? "Unrealized PnL" : "PnL belum terealisasi", <><span className={tone(p.pnl)}>{formatSummary(p.pnl, "USDT", 2, true)}</span>{pnlIdrLine(p.pnl)}</>];
              const roe: Metric = ["ROE", <span className={tone(p.roe)}>{amount(p.roe, undefined, formats.roe)}</span>];
              const closable: Metric = [en ? "Closable size" : "Jumlah penutupan", sizeForLots(p, p.cap)];
              return <article key={p.key} className="fa-card fa-position-card" data-side={p.side}>
                <header><h3 className="fa-identity">{coinIcon(market)}<span>{positionIdentity(p)}</span></h3>{terminal && positionTools(p)}</header>
                <div className="fa-desktop-metrics"><Metrics values={[values[1], values[4], values[3], values[2], values[9], pnl, values[5], values[6], roe, values[7]]} /></div>
                <div className="fa-phone-metrics"><Metrics values={[pnl, roe, values[1], values[2], values[4], values[3], values[5], values[6], values[7], values[9], ...(historyPage ? [values[8]] : [])]} /></div>
                <footer className="fa-card-footer"><Metrics values={historyPage ? [values[8]] : [
                  [en ? "Mark price" : "Harga mark", priceSummary(p.mark, market, true)], closable,
                ]} />{actions(p)}</footer>
              </article>;
            })}</div>
            : <div className="grid gap-2 px-4 pb-3 lg:px-6">{positions.map(p => <article key={p.key} className="rounded-lg border border-border bg-color-006 p-3 sm:p-4">
              <h3 className="mb-3 flex flex-wrap items-center gap-x-2 gap-y-1 font-semibold">
                <span>{p.wallet.symbol}</span><span className={p.side === "Long" ? "text-accent" : "text-color-004"}>{p.side}</span>
                <span className="rounded-sm bg-color-005 px-1.5 py-0.5 text-xs text-muted-foreground">{mode(p.wallet.pattern)}</span>
                {p.leverage !== null && <span className="text-xs tabular-nums">{p.leverage}×</span>}
              </h3>
              <Metrics values={positionValues(p)} />
              <footer className="mt-3 flex justify-end border-t border-border pt-2 text-xs">{actions(p)}</footer>
            </article>)}</div>}
      </> : i === 4 ? selectedOrder ? <div className="px-4 py-4 lg:px-6">
        <h3 className="mb-1 text-base font-semibold">{terminal ? selectedOrder.symbol.replace("/", "") : selectedOrder.symbol} <span className="tabular-nums text-muted-foreground">#{selectedOrder.id}</span></h3>
        <p className="mb-4 text-xs text-muted-foreground">{en ? "Order data at selection time." : "Data order saat dipilih."}</p>
        <Metrics values={[[orderTime, date(selectedOrder.createTime)], [en ? "Position" : "Posisi", sideOf(selectedOrder)],
          [en ? "Trade side" : "Sisi order", selectedOrder.direction === "BUY" ? t("Beli") : selectedOrder.direction === "SELL" ? t("Jual") : dash],
          [t("Tipe Order"), typeOf(selectedOrder)], ["Status", statusOf(selectedOrder)], [orderPriceLabel, orderPrice(selectedOrder)], [t("Harga Pemicu"), triggerPrice(selectedOrder)],
          [fillPriceLabel, filledPrice(selectedOrder)], [en ? "Filled / ordered" : "Terisi / jumlah", terminal
            ? <>{orderSize(selectedOrder, selectedOrder.tradedVolume)} / {orderSize(selectedOrder, selectedOrder.volume)}</>
            : <>{amount(selectedOrder.tradedVolume)} / {amount(selectedOrder.volume, unit)}</>],
          [t("PnL Terealisasi"), realizedPnl(selectedOrder, true)], [en ? "Recorded margin" : "Margin tercatat", amount(selectedOrder.principalAmount, selectedOrder.symbol.split("/")[1])],
          [en ? "Recorded fee" : "Biaya tercatat", amount(selectedOrder.entrustType === "OPEN" ? selectedOrder.openFee : selectedOrder.closeFee, selectedOrder.symbol.split("/")[1])],
          ...(!terminal ? [[en ? "Size per contract" : "Ukuran per kontrak", amount(positive(selectedOrder.shareNumber), selectedOrder.symbol.split("/")[0])] as Metric] : []),
          ["TP", price(selectedOrder.tpPrice, selectedOrder.symbol)], ["SL", price(selectedOrder.slPrice, selectedOrder.symbol)]]} />
      </div> : noRows(en ? "Choose Details on an order to see its snapshot." : "Pilih Detail pada order untuk melihat snapshot-nya.")
        : i === 5 ? <>
          <p className="px-4 py-2 text-xs text-muted-foreground lg:px-6">{en ? "Recent Futures fees and gains/losses by settlement asset, not by market." : "Biaya serta laba/rugi Futures terbaru per aset penyelesaian, bukan per market."}</p>
          {transactionRows.length ? <DataTable label={tableLabel} columns={[t("Tipe"), en ? "Settlement asset" : "Aset penyelesaian", `${t("Waktu")} (WIB)`, t("Jumlah")]}
            rows={transactionRows} numbers={[3]} /> : noRows(en ? "No recent Futures transactions." : "Tidak ada transaksi Futures terbaru.")}
        </> : i === 6 ? <>
          {(usdtAccount === null || (showSharedAssets && sharedAvailable === null)) && <p role="status" className="px-4 py-2 text-xs text-muted-foreground lg:px-6">{sharedUnavailable}</p>}
          {assetRows.length > 0 && <DataTable label={tableLabel} columns={[showSharedAssets ? (en ? "Account / market" : "Akun / market") : "Market", en ? "Available balance" : "Saldo tersedia",
            showSharedAssets ? (en ? "Locked funds" : "Dana terkunci") : (en ? "Frozen balance" : "Saldo terkunci"), en ? "Margin mode" : "Mode margin"]}
            numbers={[1, 2]} rows={assetRows} />}
          {(!assetRows.length || source?.status === "rejected") && noRows(en ? "No Futures wallets in this view." : "Tidak ada dompet Futures dalam tampilan ini.")}
        </> : <>
            {historyPage && <div className="asset-order-filters" role="group" aria-label={en ? "Order filters" : "Filter order"}>
              {filterField("days", en ? "Time" : "Waktu", [7, 30, 90].map(days => [String(days), en ? `Last ${days} days` : `${days} hari terakhir`]))}
              {filterField("type", en ? "Order type" : "Tipe order", [["LIMIT_PRICE", "Limit"], ["MARKET_PRICE", "Market"], ["SPOT_LIMIT", en ? "Trigger" : "Pemicu"]])}
              {filterField("pair", en ? "Trading pair" : "Pasangan trading", [...new Set([...orderPairs, ...(orderFilter.pair ? [orderFilter.pair] : [])])].sort().map(pair => [pair, pair]))}
              {i !== 3 && filterField("action", en ? "Action" : "Jenis", [["OPEN", en ? "Open" : "Buka"], ["CLOSE", en ? "Close" : "Tutup"]])}
              <button type="button" className="asset-action asset-order-reset" onClick={() => setOrderFilter(emptyOrderFilter)}>{en ? "Reset filters" : "Atur ulang filter"}</button>
            </div>}
            <p className="px-4 py-2 text-xs text-muted-foreground lg:px-6">{i === 3
              ? en ? "Filled close orders from recent history, not a full position ledger." : "Order penutupan terisi dari riwayat terbaru, bukan catatan posisi lengkap."
              : en ? "Counts and filters use the most recent orders loaded." : "Jumlah dan filter memakai daftar order terbaru yang dimuat."}</p>
            {terminal && i === 1 && scopedOrders.length ? scopedOrders.map(order => {
              const side = ["BUY", "SELL"].includes(order.direction) && ["OPEN", "CLOSE"].includes(order.entrustType)
                ? (order.direction === "BUY") === (order.entrustType === "OPEN") ? "Long" : "Short" : undefined;
              return <article className="fa-card fa-open-card" data-side={side} key={order.id}>
                <h3 className="fa-identity">{coinIcon(order.symbol)}<span><strong>{order.symbol.replace("/", "")}</strong><small>{sideOf(order)}</small></span></h3>
                <Metrics values={[[t("Tipe Order"), typeOf(order)], [orderPriceLabel, displayOrderPrice(order)], [t("Jumlah"), orderSize(order, order.volume)], ["Status", statusOf(order)],
                  ...(order.type === "SPOT_LIMIT" ? [[t("Harga Pemicu"), priceSummary(order.triggerPrice, order.symbol)] as Metric] : []),
                  ...(positive(order.tradedVolume) !== null ? [[en ? "Filled" : "Terisi", orderSize(order, order.tradedVolume)] as Metric] : [])]} />
                <footer className="fa-card-footer"><div className="fa-actions flex gap-2">{detailButton(order)}{cancelButton(order)}</div></footer>
              </article>;
            }) : <>
              {(orderRows.length > 0 || historyPage && source?.status === "fulfilled") && <DataTable label={tableLabel} columns={orderColumns}
                numbers={[3, 4, 5, 6, ...(i === 1 ? [] : [9])]} rows={orderRows} />}
              {!orderRows.length && noRows(historyPage && orderList.length ? (en ? "No orders match the filters." : "Tidak ada order yang cocok dengan filter.")
                : i === 1 ? (en ? "No matching open orders in the recent list." : "Tidak ada order terbuka yang cocok dalam daftar terbaru.")
                : i === 3 ? (en ? "No matching filled close orders." : "Tidak ada order penutupan terisi yang cocok.") : t("Belum ada riwayat order."))}
            </>}
          </>}
    </div>)}
    <dialog ref={dialog} aria-labelledby={`${id}-dialog-title`} aria-describedby={`${id}-dialog-note`}
      onClose={() => { if (!dialog.current?.open) { setDraft(undefined); setPositionReview(undefined); } }} data-sheet={positionLayout ? draft?.kind : undefined}
      className="fa-dialog m-auto max-h-[calc(100dvh-2rem)] w-[min(26rem,calc(100%-2rem))] overflow-auto rounded-lg border border-border bg-background p-4 text-foreground backdrop:bg-black/70 sm:p-6">
      {draft && <form className="grid gap-3" onSubmit={sendPositionAction} onChange={() => setFormError(undefined)}>
        {positionLayout && <button type="button" className={`fa-dismiss ${focus}`} aria-label={en ? "Close dialog" : "Tutup dialog"} onClick={() => dialog.current?.close()}>
          <svg width="18" height="18" viewBox="0 0 18 18" fill="none" aria-hidden="true"><path d="m4 4 10 10M14 4 4 14" stroke="currentColor" strokeWidth="1.5" /></svg>
        </button>}
        <h2 id={`${id}-dialog-title`} className="text-base font-semibold">{dialogTitle}</h2>
        {positionReview ? <p id={`${id}-dialog-note`} className="whitespace-pre-line text-sm" role="status">{positionReview.confirmation}</p> : <>
        {positionLayout ? <div className="fa-badge" data-side={draft.side}>
          <strong>{draft.symbol}</strong><span>{draft.side}</span>
          {draftPosition && <><span>{mode(draftPosition.wallet.pattern)}</span>{draftPosition.leverage !== null && <span>{draftPosition.leverage}×</span>}</>}
        </div> : <p className="font-semibold">{draft.symbol} · {draft.side}</p>}
        {draftPosition && <Metrics values={[[t("Harga Mark"), summaryPrice(draftPosition.mark, draft.symbol, true)], [t("Harga Masuk"), summaryPrice(draftPosition.entry, draft.symbol)],
          ...(draft.kind === "tpsl" ? [[positionLabels[6], summaryPrice(draftPosition.liq, draft.symbol, true)] as Metric] : [])]} />}
        {draft.kind === "tpsl" && draftPosition?.sharedCross && <p className="text-xs text-muted-foreground">{crossRisk}</p>}
        {positionLayout && <div className="fa-dialog-mode">{draft.kind === "tpsl" ? (en ? "Entire position" : "Seluruh posisi") : draft.kind === "limit" ? "Limit" : "Market"}</div>}
        <p id={`${id}-dialog-note`} className="text-xs text-muted-foreground">{draft.kind === "tpsl" ? tpSlNote : draft.kind === "limit" ? limitNote : closeNote}</p>
        {draft.kind === "tpsl" ? ["tp", "sl"].map(name => <label key={name} className="grid gap-1.5 text-xs font-medium">
          {name === "tp" ? "Take Profit (USDT)" : "Stop Loss (USDT)"}
          <input className={`${field} text-sm`} type="text" name={name} inputMode="decimal" autoComplete="off" defaultValue={name === "tp" ? draft.tp : draft.sl} maxLength={31}
            aria-invalid={formError === "levels"} aria-describedby={formError === "levels" ? `${id}-error` : undefined} />
        </label>) : <>
          <label className={`grid gap-1.5 text-xs font-medium${terminal ? " fa-close-amount" : ""}`}>{en ? "Amount" : "Jumlah"} ({closeUnit})
            <input className={`${field} text-sm`} type="text" name="volume" inputMode={draft.share ? "decimal" : "numeric"} autoComplete="off" required
              value={terminal ? typeof closeSize === "number" ? closeAmount(closeSize, draft.share) : closeSize : undefined}
              defaultValue={terminal ? undefined : String(draft.cap)} maxLength={draft.share ? 32 : 10} onChange={terminal ? event => setCloseSize(event.currentTarget.value) : undefined}
              aria-invalid={formError === "volume"} aria-describedby={formError === "volume" ? `${id}-cap ${id}-error` : `${id}-cap`} />
            <span id={`${id}-cap`} className="text-muted-foreground">{en ? "Maximum" : "Maksimum"}: {closeAmount(draft.cap, draft.share)} {closeUnit}</span>
          </label>
          {terminal && draft.cap > 1 && <div className="fa-close-range" style={{ "--fa-range-fill": `${(slideLots - 1) * 100 / (draft.cap - 1)}%` } as CSSProperties}>
            <span aria-hidden="true"><i/><i/><i/><i/><i/></span>
            <input type="range" min={1} max={draft.cap} step={1} value={slideLots}
              aria-label={en ? "Choose close amount" : "Pilih jumlah penutupan"} aria-valuetext={`${closeAmount(slideLots, draft.share)} ${closeUnit}`}
              onChange={event => setCloseSize(event.currentTarget.valueAsNumber)} />
          </div>}
          {draft.kind === "limit" && <label className="grid gap-1.5 text-xs font-medium">{en ? "Limit price (USDT)" : "Harga limit (USDT)"}
            <input className={`${field} text-sm`} type="text" name="price" inputMode="decimal" autoComplete="off" required maxLength={31}
              aria-invalid={formError === "price"} aria-describedby={formError === "price" ? `${id}-error` : undefined} />
          </label>}
        </>}
        {formError && <p id={`${id}-error`} role="alert" className="text-xs text-color-004">{formErrorText}</p>}
        </>}
        <div className="fa-actions fa-dialog-actions flex justify-end gap-2 pt-1">
          <button type="button" className={button} data-dismiss onClick={() => dialog.current?.close()}>{t("Batalkan")}</button>
          <button key={positionReview ? "confirm" : "review"} ref={positionReview ? reviewButton : undefined} type="submit" className={`${button} fa-primary border-foreground bg-foreground text-background hover:bg-foreground/90`}
            disabled={pending || draft.stamp !== stamp}>{terminal && !positionReview ? (en ? "Review" : "Tinjau") : t("Konfirmasi")}</button>
        </div>
      </form>}
    </dialog>
    {confirmInDialog && <dialog ref={cancelDialog} className="fa-dialog" data-sheet="cancel" aria-labelledby={`${id}-cancel-title`} aria-describedby={`${id}-cancel-note`}
      onClose={event => { if (!event.currentTarget.open) setCancellation(undefined); }}>
      {cancellation && <form className="grid gap-3" onSubmit={confirmCancellation}>
        <button type="button" className={`fa-dismiss ${focus}`} aria-label={en ? "Close dialog" : "Tutup dialog"} onClick={() => cancelDialog.current?.close()}>×</button>
        <h2 id={`${id}-cancel-title`} className="font-semibold">{en ? "Cancel order" : "Batalkan order"}</h2>
        <p id={`${id}-cancel-note`}>{en ? "Cancel this open order? Already filled amounts are unaffected." : "Batalkan order terbuka ini? Jumlah yang sudah terisi tidak berubah."}</p>
        <Metrics values={[
          ["Market", cancellation.order.symbol.replace("/", "")],
          ["Order ID", `#${cancellation.order.id}`],
          [t("Jumlah"), orderSize(cancellation.order, cancellation.order.volume)],
          [t("Tipe Order"), typeOf(cancellation.order)],
          [orderPriceLabel, displayOrderPrice(cancellation.order)],
        ]} />
        <div className="fa-actions fa-dialog-actions flex justify-end gap-2">
          <button type="button" className={button} data-dismiss onClick={() => cancelDialog.current?.close()}>{en ? "Keep order" : "Kembali"}</button>
          <button type="submit" className={`${button} fa-primary`} disabled={pending || cancellation.stamp !== stamp}>{t("Konfirmasi")}</button>
        </div>
      </form>}
    </dialog>}
    {toolPosition && activeTool?.kind === "leverage" && <div className="fa-position-leverage">
      <FuturesTicketSettings kind="leverage" symbol={toolPosition.wallet.symbol}
        pattern={toolPosition.wallet.pattern === "FIXED" || toolPosition.wallet.pattern === "CROSSED" ? toolPosition.wallet.pattern : ""}
        leverage={toolPosition.leverage ?? undefined} onClose={closeTool}
        blocked={en ? "This exchange does not change leverage while a position is open. Use the order ticket’s leverage settings once the contract has no open positions or orders."
          : "Leverage tidak bisa diubah saat posisi masih terbuka. Gunakan pengaturan leverage di tiket order setelah tidak ada posisi atau order terbuka pada kontrak ini."} />
    </div>}
    {toolPosition && activeTool?.kind === "share" && current && <PositionShare key={activeTool.key} snapshot={activeTool.snapshot}
      captionIndex={shareCaption} sameSession={current.sameSession} onClose={closeTool}
      onReplay={() => {
        if (!current.sameSession() || inFlight.current) return;
        const { wallet, side } = toolPosition;
        const end = Date.now();
        replayTrigger.current = toolTrigger.current;
        toolTrigger.current = null;
        setTool(undefined);
        setReplay({ market: symbol, stamp, target: { symbol: wallet.symbol, side,
          position: { walletId: wallet.id, end, mark: freshMark(quotes?.[wallet.symbol], end) } } });
      }} />}
    {liveReplay && current && <PositionReplay target={liveReplay} sameSession={current.sameSession} onClose={() => {
      setReplay(undefined);
      replayTrigger.current?.focus({ preventScroll: true });
      replayTrigger.current = null;
    }} />}
  </section>;
}
