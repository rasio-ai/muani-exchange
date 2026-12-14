"use client";
import { LocalizedLink, useCopy, useLocale } from "./locale";
import { accountApi, freshFuturesUsdtAccount, futuresUsdtAmount, guardAccountSession, isPooledFuturesSymbol, SESSION_KEY, walletAmount, type FuturesOrder, type FuturesWallet, type Wallet } from "../../lib/api";
import { useFuturesUsdt } from "./use-futures-usdt";
import { contractsForFuturesSize, fillEstimate, freshMark, futuresSizeValue, futuresSummary, MARK_STALE_MS, maxOpeningVolume, nonnegative, openingCost, openingLiquidation,
  readFuturesPreferences, readFuturesSizeUnit, saveFuturesPreferences, saveFuturesSizeUnit,
  validContracts as contracts, validFuturesPrice, type FuturesMark, type FuturesPositionSnapshot, type FuturesSide, type FuturesSizeUnit, type FuturesSpec } from "../../lib/futures";
import FuturesTicketSettings, { type TicketSetting } from "./leverage-preview";
import { useEffect, useId, useRef, useState, type CSSProperties, type ReactNode } from "react";
import { flushSync } from "react-dom";
import "./funding-picker.css";
import "./order-preview.css";

const orderTypes = ["Market", "Limit", "Stop"] as const;
const futuresSides = ["Long", "Short"] as const;
const futuresTypes = ["Limit", "Market", "Stop"] as const;
type OrderType = (typeof orderTypes)[number];
type SpotSide = "Beli" | "Jual";
type Account = { key: string } & ({ status: "ready"; isCurrent: () => boolean; spotWallets?: Wallet[]; futuresWallets?: FuturesWallet[] } | { status: "guest" | "error" });
type FuturesDraft = Pick<FuturesOrder, "symbol" | "direction" | "type" | "entrustPrice" | "triggerPrice" | "tpPrice" | "slPrice"> & { volume: number; leverage?: number };
type Opening = { order: FuturesDraft; side: FuturesSide; account: Account; pattern: string; reminder: boolean; canSkip: boolean };

function positiveDecimal(value: string) {
  const number = Number(value.replace(",", "."));
  return /^(?:\d+(?:[.,]\d*)?|[.,]\d+)$/.test(value) && Number.isFinite(number) && number > 0;
}

const positiveInteger = (value: number) => Number.isSafeInteger(value) && value > 0;
const decimal = (value: string) => value.replace(",", ".");

// ponytail: compare entered prices exactly; leave live pricing and liquidation checks to the matcher.
function ticks(value: string) {
  const [whole, fraction = ""] = decimal(value).split(".");
  return BigInt(whole + fraction.padEnd(12, "0"));
}

function NumberField({ label, value, onChange, placeholder, disabled, attempted, optional, integer, validate = positiveDecimal, errorText, children, kind, output }: {
  label: string;
  value: string;
  onChange?: (value: string) => void;
  placeholder?: string;
  disabled?: boolean;
  attempted?: boolean;
  optional?: boolean;
  integer?: boolean;
  validate?: (value: string) => boolean;
  errorText?: string;
  children?: ReactNode;
  kind?: "price" | "amount";
  output?: string;
}) {
  const id = useId();
  const t = useCopy();
  const en = useLocale() === "en";
  const [touched, setTouched] = useState(false);
  const invalid = !disabled && (!optional || value !== "") && (attempted || (touched && value !== "")) && !validate(value);

  return (
    <div className="order-preview-number grid gap-1" data-kind={kind}>
      <label className="text-xs leading-4 font-medium text-muted-foreground" htmlFor={id}>{t(label)}</label>
      <div className="order-preview-field flex h-10 items-center gap-2 rounded-sm border border-transparent bg-color-005 px-3" data-disabled={disabled || undefined}>
        {output ? <output id={id}>{output}</output> : <input id={id} type="text" inputMode={integer ? "numeric" : "decimal"} autoComplete="off" className="h-full min-w-0 flex-1 font-semibold"
          value={value} onChange={(event) => onChange?.(event.currentTarget.value)} onBlur={() => setTouched(true)}
          placeholder={placeholder ? t(placeholder) : undefined} disabled={disabled} aria-invalid={invalid || undefined} aria-describedby={invalid ? `${id}-error` : undefined} />}
        {children}
      </div>
      {invalid && <small id={`${id}-error`} className="text-xs text-color-004">{errorText ?? (integer ? (en ? "Enter 1–2,147,483,647 whole contracts." : "Masukkan 1–2.147.483.647 kontrak bulat.")
        : t("Masukkan angka lebih dari 0."))}</small>}
    </div>
  );
}

export default function OrderPreview({ market, base = "BTC", symbol, onOrder, leverageOptions, spec, engineQuote, priceScale, accountRevision = 0, positions, pickedPrice }: {
  market: "spot" | "futures"; base?: string; symbol?: string; onOrder?: () => void; leverageOptions?: number[];
  spec?: FuturesSpec; engineQuote?: FuturesMark; priceScale?: number; accountRevision?: number; positions?: FuturesPositionSnapshot;
  pickedPrice?: { price: number; key: number };
}) {
  const t = useCopy();
  const en = useLocale() === "en";
  const spot = market === "spot";
  const quote = "USDT";
  const [snapshot, setSnapshot] = useState<Account>();
  const [revision, refresh] = useState(0);
  const poolSymbol = !spot && isPooledFuturesSymbol(symbol);
  const usdtAccount = useFuturesUsdt(`${revision}:${accountRevision}`, poolSymbol);
  const shared = poolSymbol && usdtAccount?.enabled !== false;
  const futuresPrice = (value: string) => validFuturesPrice(value, shared);
  const priceError = en ? `Enter a positive price with up to ${shared ? "16 whole and 8" : "18 whole and 12"} decimal digits.`
    : `Masukkan harga positif dengan maksimal ${shared ? "16 digit bulat dan 8" : "18 digit bulat dan 12"} digit desimal.`;
  const sharedAvailable = () => shared ? nonnegative(futuresUsdtAmount(usdtAccount, "available")) : undefined;
  const sharedCurrent = freshFuturesUsdtAccount(usdtAccount);
  const [sending, setSending] = useState(false);
  const disabled = !symbol || sending;
  const inFlight = useRef(false);
  const [result, setResult] = useState("");
  const id = useId();
  const [side, setSide] = useState<"Beli" | "Jual">("Beli");
  const [type, setType] = useState<OrderType>(spot ? "Market" : "Limit");
  const [amount, setAmount] = useState("");
  const [price, setPrice] = useState("");
  const [trigger, setTrigger] = useState("");
  const [preview, setPreview] = useState<SpotSide | null>(null);
  const [tpSl, setTpSl] = useState(false);
  const [takeProfit, setTakeProfit] = useState("");
  const [stopLoss, setStopLoss] = useState("");
  const [closing, setClosing] = useState(false);
  const [attemptedSide, setAttemptedSide] = useState<FuturesSide | null>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const [opening, setOpening] = useState<Opening | null>(null);
  const [skip, setSkip] = useState(false);
  const [setting, setSetting] = useState<{ kind: TicketSetting["kind"]; account: Account | undefined }>();
  const [sizeUnit, setSizeUnit] = useState<FuturesSizeUnit>("base");
  const [sized, setSized] = useState<{ percent: number; volume: number } | null>(null);
  const [dragging, setDragging] = useState(false);
  const pickScope = `${market}:${symbol}`;
  const lastPick = useRef<{ scope: string; key?: number }>({ scope: pickScope });
  const pickedKey = pickedPrice?.key;
  const pickedValue = pickedPrice?.price;
  useEffect(() => { if (!spot) setSizeUnit(readFuturesSizeUnit()); }, [spot]);
  const [, setClock] = useState(0);
  const needsSpot = !poolSymbol || usdtAccount?.enabled === false;
  const key = `${market}:${symbol}:${revision}:${accountRevision}:${needsSpot}`;
  const account = snapshot?.key === key && (snapshot.status !== "ready" || snapshot.isCurrent()) ? snapshot : undefined;
  const wallet = account?.status === "ready" ? (positions?.revision === accountRevision && positions.sameSession() ? positions.wallets : account.futuresWallets)
    ?.find(row => row.symbol === symbol) : undefined;
  const options = [...new Set(leverageOptions?.filter(positiveInteger))].sort((a, b) => a - b);
  const positionSizes = [wallet?.long, wallet?.short, wallet?.frozenLong, wallet?.frozenShort].map(nonnegative);
  // ponytail: open the dialogs, but do not change existing exposure until the engine validates both sides atomically.
  const settingIssue = account?.status === "guest" ? (en ? "Log in to change Futures settings." : "Login untuk mengubah pengaturan Futures.")
    : !wallet || positionSizes.some(value => value === null) ? (en ? "Contract wallet data unavailable." : "Data dompet kontrak belum tersedia.")
    : positionSizes.some(value => value > 0) ? (en ? "Close all positions on this contract before applying changes." : "Tutup semua posisi pada kontrak ini sebelum menerapkan perubahan.") : "";
  const longLeverage = Number(wallet?.longLeverage);
  const shortLeverage = Number(wallet?.shortLeverage);
  const leverage = longLeverage === shortLeverage && positiveInteger(longLeverage) &&
    (leverageOptions === undefined || options.includes(longLeverage)) ? longLeverage : undefined;
  const pattern = wallet?.pattern === "CROSSED" || wallet?.pattern === "FIXED" ? wallet.pattern : "";
  const marginMode = pattern === "CROSSED" ? "Cross" : pattern === "FIXED" ? "Isolated" : "";
  const closeable = (item: FuturesSide) => Number(item === "Long" ? wallet?.long : wallet?.short);
  const validTpSl = !tpSl || ((takeProfit !== "" || stopLoss !== "") && [takeProfit, stopLoss].every(value => value === "" || futuresPrice(value)));
  const contractUnit = en ? "contracts" : "kontrak";
  const closeShare = nonnegative(wallet?.share) || null;
  const entryUnit = spot ? "contracts" : closing ? (closeShare ? "base" : "contracts") : sizeUnit;
  const sizeSpec = closing && closeShare ? { share: closeShare } : spec;
  const amountUnit = spot ? (side === "Beli" && type === "Market" ? quote : base)
    : entryUnit === "contracts" ? contractUnit : entryUnit === "base" ? base : quote;
  const amountLabel = entryUnit === "margin" ? (en ? "Margin" : "Biaya") : entryUnit === "notional" ? (en ? "Position value" : "Nilai posisi") : "Jumlah";
  const availableUnit = spot && side === "Jual" ? base : quote;
  const available = spot && account?.status === "ready" && account.spotWallets ? walletAmount(account.spotWallets, availableUnit) : undefined;
  const spotUsdt = account?.status === "ready" && account.spotWallets ? nonnegative(walletAmount(account.spotWallets, quote) ?? 0) : null;
  const mark = freshMark(engineQuote);
  const availableUsdt = shared ? sharedAvailable() ?? null : nonnegative(wallet?.balance);
  const reservedUsdt = shared ? nonnegative(futuresUsdtAmount(usdtAccount, "reserved")) : nonnegative(wallet?.frozenBalance);
  const collateralPrice = (kind: FuturesOrder["type"], limit: string | number, stop: string | number | null | undefined, reference = mark, side: FuturesSide = "Long") => {
    if (!shared || reference === null) return reference;
    const price = Number(decimal(String(limit)));
    const estimate = price > 0 && kind !== "MARKET_PRICE" ? price
      : fillEstimate(kind === "SPOT_LIMIT" ? Number(decimal(String(stop ?? 0))) : reference, spec, side);
    return Math.max(reference, estimate ?? 0);
  };
  const openKind = type === "Market" ? "MARKET_PRICE" : type === "Limit" ? "LIMIT_PRICE" : "SPOT_LIMIT";
  const estimatePrice = collateralPrice(openKind, price, trigger);
  const maxVolume = !spot && !closing ? maxOpeningVolume(wallet, spotUsdt, spec, estimatePrice, leverage, sharedAvailable()) : null;
  const crossRisk = pattern === "CROSSED" && shared
    ? t(sharedCurrent ? "Risiko likuidasi Cross dihitung untuk seluruh akun bersama, bukan per kontrak." : "Saldo Futures bersama belum tersedia.") : "";
  const sizeToContracts = (value: string, at = mark) => entryUnit === "contracts" ? (contracts(value) ? Number(value) : null)
    : contractsForFuturesSize(value, entryUnit, sizeSpec, at, leverage);
  // Keep the exact lot count picked by the slider; a rounded display value must not be reinterpreted as an order.
  const volume = sized?.volume ?? sizeToContracts(amount) ?? 0;
  const sizeText = (count: number) => {
    const value = futuresSizeValue(count, entryUnit, spec, mark, leverage);
    return value === null ? "" : value.toLocaleString("en-US", { useGrouping: false, maximumFractionDigits: entryUnit === "base" ? 12 : 8 });
  };
  const amountText = sized && sized.volume > 0 ? sizeText(sized.volume) : amount;
  const percent = maxVolume ? sized?.percent ?? Math.min(100, Math.round(volume * 100 / maxVolume)) : 0;
  const cost = openingCost(volume, spec, estimatePrice, leverage);
  const sizeError = entryUnit === "contracts" ? undefined : (entryUnit !== "base" && mark === null)
    ? (en ? "Wait for a fresh mark price." : "Tunggu harga mark terbaru.")
    : closing && closeShare ? (en ? `Minimum size: ${closeShare} ${base}.` : `Jumlah minimum: ${closeShare} ${base}.`)
    : (en ? "Enter a valid amount worth at least one contract." : "Masukkan jumlah yang setara dengan minimal satu kontrak.");
  const canFillNow = (item: FuturesSide, type: FuturesOrder["type"], entrustPrice: number | string) => {
    const limit = Number(decimal(String(entrustPrice)));
    return type === "MARKET_PRICE" || (type === "LIMIT_PRICE" && mark !== null && limit > 0 && (item === "Long" ? limit >= mark : limit <= mark));
  };
  const estimateLiq = (item: FuturesSide, count: number, lev: number | undefined, kind: FuturesOrder["type"], limit: number | string) =>
    canFillNow(item, kind, limit) ? openingLiquidation(wallet, spec, item, count, mark, fillEstimate(mark, spec, item), lev, spotUsdt, sharedAvailable()) : null;
  const format = (value: number | null | undefined, unit: string, digits = 8, fixed = false) => value != null && Number.isFinite(value)
    ? `${value.toLocaleString(spot && !en ? "id-ID" : "en-US", { maximumFractionDigits: digits, minimumFractionDigits: fixed ? digits : 0 })} ${unit}` : "—";
  const quotePrice = (value: number | null) => format(value, quote, priceScale ?? 2, true);
  const summary = (value: number | null | undefined, unit: string) => value != null && Number.isFinite(value)
    ? `${futuresSummary(value)} ${unit}` : "—";
  const assetSize = (count: number | null, share = spec?.share) => summary(count === null || share == null || share <= 0 ? null : count * share, base);
  const nudgePrice = (delta: 1 | -1) => {
    const scale = Math.min(shared ? 8 : 12, priceScale ?? 2);
    const value = price || (mark == null ? "" : mark.toFixed(scale));
    if (!futuresPrice(value)) return;
    const adjusted = ticks(value) + BigInt(delta) * 10n ** BigInt(12 - scale);
    if (adjusted <= 0n) return;
    const exact = String(adjusted).padStart(13, "0");
    const next = `${exact.slice(0, -12)}.${exact.slice(-12)}`.replace(/\.?0+$/, "");
    if (futuresPrice(next)) { setPrice(next); clearPreview(); }
  };
  // Confirmation must show the exact price being sent, including digits beyond display precision.
  const enteredPrice = (value: string | number) => {
    const [whole, fraction] = String(value).split(".");
    return `${whole.replace(/\B(?=(\d{3})+$)/g, ",")}${fraction ? `.${fraction}` : ""} ${quote}`;
  };
  const priced = type === "Limit" || (!spot && type === "Stop" && price !== "");
  const validPrice = !priced || (spot ? positiveDecimal(price) : futuresPrice(price));
  const validTrigger = type !== "Stop" || (!spot && futuresPrice(trigger));
  const entry = priced ? price : type === "Stop" ? trigger : "";
  const wrongTpSlSide = (item: FuturesSide) => tpSl && validTpSl && (futuresPrice(entry) ? (
    (takeProfit !== "" && !(item === "Long" ? ticks(takeProfit) > ticks(entry) : ticks(takeProfit) < ticks(entry))) ||
    (stopLoss !== "" && !(item === "Long" ? ticks(stopLoss) < ticks(entry) : ticks(stopLoss) > ticks(entry)))
  ) : takeProfit !== "" && stopLoss !== "" && !(item === "Long" ? ticks(takeProfit) > ticks(stopLoss) : ticks(takeProfit) < ticks(stopLoss)));
  const valid = positiveDecimal(amount) && validPrice && validTrigger;
  const clearPreview = () => { setPreview(null); setAttemptedSide(null); setResult(""); };
  const attempted = preview !== null || attemptedSide !== null;
  const historyHref = `/pro/id/history/${market}/openorders`;

  useEffect(() => {
    if (lastPick.current.scope !== pickScope) {
      lastPick.current = { scope: pickScope, key: pickedKey };
      if (!spot) setPrice("");
      return;
    }
    if (spot || pickedKey === undefined || lastPick.current.key === pickedKey) return;
    lastPick.current.key = pickedKey;
    if (!symbol || pickedValue === undefined || !Number.isFinite(pickedValue) || type === "Stop" || setting || opening || dialog.current?.open || inFlight.current) return;
    const value = pickedValue.toLocaleString("en-US", { useGrouping: false, maximumFractionDigits: shared ? 8 : 12 });
    if (!futuresPrice(value)) return;
    setPrice(value);
    setType("Limit");
    setAttemptedSide(null);
    setResult("");
  }, [spot, shared, symbol, pickScope, pickedKey, pickedValue, type, setting, opening]);

  useEffect(() => {
    if (!symbol) return;
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12000)]);
    const isCurrent = guardAccountSession();
    const loadSpot = () => accountApi<Wallet[]>("wallets", undefined, signal).then(rows => {
      if (!Array.isArray(rows)) throw new Error("unavailable");
      return rows;
    });
    const request = spot ? loadSpot().then(spotWallets => ({ spotWallets })) : Promise.all([
      accountApi<FuturesWallet[]>("futures-wallets", undefined, signal),
      needsSpot ? loadSpot().catch(() => undefined) : undefined,
    ]).then(([futuresWallets, spotWallets]) => {
      if (!Array.isArray(futuresWallets)) throw new Error("unavailable");
      return { futuresWallets, spotWallets };
    });
    request.then(wallets => {
      if (!controller.signal.aborted && isCurrent()) setSnapshot({ key, status: "ready", isCurrent, ...wallets });
    }).catch((failure: Error) => {
      if (!controller.signal.aborted) setSnapshot({ key, status: failure.message === "session" ? "guest" : "error" });
    });
    return () => controller.abort();
  }, [spot, symbol, key, needsSpot]);

  useEffect(() => {
    const sync = () => {
      dialog.current?.close();
      setSetting(undefined);
      setSnapshot(undefined);
      if (!spot) { setAmount(""); setSized(null); }
      refresh(value => value + 1);
    };
    const storage = (event: StorageEvent) => { if (event.key === null || event.key === SESSION_KEY) sync(); };
    window.addEventListener("muani-session", sync);
    window.addEventListener("storage", storage);
    return () => { window.removeEventListener("muani-session", sync); window.removeEventListener("storage", storage); };
  }, [spot]);

  useEffect(() => {
    if (!engineQuote?.markTime) return;
    const now = Date.now();
    const expires = engineQuote.markTime + MARK_STALE_MS + 1;
    if (expires > now) {
      const timer = setTimeout(() => setClock(Date.now()), expires - now);
      return () => clearTimeout(timer);
    }
  }, [engineQuote?.markTime]);

  function openingIssue(order: FuturesDraft) {
    const currentMark = freshMark(engineQuote);
    if (currentMark === null) return en ? "Wait for a fresh mark price." : "Tunggu harga mark terbaru.";
    if (!spec) return en ? "Contract specifications unavailable." : "Spesifikasi kontrak belum tersedia.";
    if (!pattern) return en ? "Margin mode unavailable." : "Mode margin belum tersedia.";
    if (order.type === "SPOT_LIMIT" && Number(order.triggerPrice) === currentMark) return en ? "Trigger price must differ from the mark." : "Harga pemicu harus berbeda dari harga mark.";
    if (order.volume < spec.min || order.volume > spec.max) return en ? `Order size: ${spec.min}–${spec.max} contracts.` : `Ukuran order: ${spec.min}–${spec.max} kontrak.`;
    const at = collateralPrice(order.type, order.entrustPrice, order.triggerPrice, currentMark, order.direction === "BUY" ? "Long" : "Short");
    const limit = maxOpeningVolume(wallet, spotUsdt, spec, at, order.leverage, sharedAvailable());
    if (shared && limit === null) return t("Saldo Futures bersama belum tersedia.");
    if (limit !== null && order.volume > limit) return en ? "Insufficient available USDT for this size." : "Saldo USDT tersedia tidak cukup untuk jumlah ini.";
    if (!openingCost(order.volume, spec, at, order.leverage)?.margin) return en ? "Margin is too small." : "Margin terlalu kecil.";
    return "";
  }

  function place(item?: FuturesSide) {
    if (!symbol || account?.status !== "ready" || !account.isCurrent() || inFlight.current || setting || dialog.current?.open) return;
    if (spot) {
      if (!item && valid && preview === side && type !== "Stop") void send();
      return;
    }
    if (!item) return;
    setAttemptedSide(item);
    setResult("");
    const orderVolume = sized?.volume ?? sizeToContracts(amount, freshMark(engineQuote));
    if (!orderVolume || !validPrice || !validTrigger || (closing && type === "Stop")) {
      setResult(t("Periksa kolom yang ditandai.")); return;
    }
    if (closing && !(orderVolume <= closeable(item))) {
      setResult(en ? `Not enough ${item} contracts to close.` : `Kontrak ${item} yang bisa ditutup tidak cukup.`); return;
    }
    if (!closing && (!leverage || !validTpSl || wrongTpSlSide(item))) {
      setResult(!leverage ? (en ? "Set a shared leverage before opening a position." : "Atur satu leverage untuk kedua sisi sebelum membuka posisi.")
        : (en ? `Check TP/SL for ${item}.` : `Periksa TP/SL untuk ${item}.`)); return;
    }
    const order: FuturesDraft = {
      symbol, direction: (item === "Long") !== closing ? "BUY" : "SELL",
      type: type === "Stop" ? "SPOT_LIMIT" : type === "Limit" ? "LIMIT_PRICE" : "MARKET_PRICE",
      volume: orderVolume, entrustPrice: priced ? decimal(price) : "0",
      ...(!closing ? { leverage } : {}),
      ...(type === "Stop" ? { triggerPrice: decimal(trigger) } : {}),
      ...(!closing && tpSl && takeProfit ? { tpPrice: decimal(takeProfit) } : {}),
      ...(!closing && tpSl && stopLoss ? { slPrice: decimal(stopLoss) } : {}),
    };
    const preferences = readFuturesPreferences();
    if (closing) {
      const closeSize = closeShare ? format(futuresSizeValue(orderVolume, "base", { share: closeShare }, null, undefined), base, 12) : format(orderVolume, contractUnit, 0);
      if (preferences[0] === "0" || window.confirm(`${en ? "Close" : "Tutup"} ${item} ${symbol} · ${closeSize}?`)) void send(order, true);
      return;
    }
    const issue = openingIssue(order);
    if (issue) { setResult(issue); return; }
    const reminder = !order.slPrice && preferences[2] === "1";
    const required = Boolean((order.tpPrice || order.slPrice) && preferences[1] === "1");
    const canSkip = preferences[3] === "1";
    if (!canSkip && !required && !reminder) { void send(order); return; }
    flushSync(() => { setSkip(false); setOpening({ order, side: item, account, pattern, reminder, canSkip }); });
    dialog.current?.showModal();
    dialog.current?.querySelector<HTMLButtonElement>("[data-cancel]")?.focus();
  }

  function confirmOpening() {
    if (!opening || !dialog.current?.open || inFlight.current) return;
    dialog.current.close();
    if (opening.account !== account || account?.status !== "ready" || !account.isCurrent()) {
      setResult(en ? "Account changed. Check your order again." : "Akun berubah. Periksa kembali order."); return;
    }
    const issue = openingIssue(opening.order);
    if (issue) { setResult(issue); return; }
    if (opening.canSkip && skip) saveFuturesPreferences(`${readFuturesPreferences().slice(0, 3)}0`);
    void send(opening.order);
  }

  async function send(order?: FuturesDraft, close = false) {
    if (!symbol || account?.status !== "ready" || !account.isCurrent() || inFlight.current || (!spot && !order)) return;
    inFlight.current = true;
    setSending(true);
    let refreshPanel = false;
    try {
      if (spot) {
        const { orderId } = await accountApi<{ orderId: string }>("place", {
          symbol, direction: side === "Beli" ? "BUY" : "SELL", type: type === "Limit" ? "LIMIT_PRICE" : "MARKET_PRICE",
          amount: decimal(amount), price: priced ? decimal(price) : "0",
        });
        setResult(`${en ? "Order accepted" : "Order diterima"}: ${orderId}`);
      } else {
        await accountApi(close ? "futures-close" : "futures-open", order);
        setResult(en ? "Futures order accepted. Positions update after execution." : "Order Futures diterima. Posisi diperbarui otomatis setelah eksekusi.");
        setTpSl(false);
        setTakeProfit("");
        setStopLoss("");
      }
      setAmount("");
      setSized(null);
      setAttemptedSide(null);
      refreshPanel = true;
    } catch (failure) {
      const code = (failure as Error).message;
      const rejected = code === "rejected" || code === "invalid_input" || code === "unlisted";
      refreshPanel = !spot && !rejected && code !== "session";
      setResult(rejected
        ? (en ? "Order rejected. Check the order details and balance." : "Order ditolak. Periksa detail order dan saldo.")
        : code === "session" ? (en ? "Session expired. Log in again." : "Sesi berakhir. Silakan login kembali.")
        : (en ? "Order status unknown. Check your orders before retrying." : "Status order belum diketahui. Periksa order sebelum mencoba lagi."));
    } finally {
      setPreview(null);
      setSending(false);
      inFlight.current = false;
      refresh(value => value + 1);
    }
    if (refreshPanel && account.isCurrent()) onOrder?.();
  }

  function openSetting(kind: TicketSetting["kind"]) {
    if (inFlight.current || setting || dialog.current?.open) return;
    setSetting({ kind, account });
  }

  async function changeSetting(draft: TicketSetting) {
    if (!setting || setting.kind !== draft.kind || inFlight.current) return;
    if (draft.kind === "unit") {
      saveFuturesSizeUnit(draft.value);
      setSizeUnit(draft.value);
      setAmount("");
      setSized(null);
      clearPreview();
      return;
    }
    if (!symbol || account?.status !== "ready" || setting.account !== account || !account.isCurrent() || settingIssue) return;
    if (draft.kind === "leverage" ? draft.value === leverage || !options.includes(draft.value) : draft.value === pattern) return;
    inFlight.current = true;
    setSending(true);
    clearPreview();
    try {
      if (draft.kind === "margin") await accountApi("futures-margin", { symbol, targetPattern: draft.value });
      else await accountApi("futures-leverage", { symbol, leverage: draft.value });
      if (!account.isCurrent()) return;
      setAmount("");
      setSized(null);
      setResult(en ? "Settings saved." : "Pengaturan disimpan.");
      onOrder?.();
    } catch (error) {
      const reason = error instanceof Error ? error.message : "";
      if (account.isCurrent()) setResult(reason === "position_open"
        ? (en ? "A position is open or could not be verified. Refresh before changing settings." : "Posisi masih terbuka atau belum bisa diverifikasi. Muat ulang sebelum mengubah pengaturan.")
        : reason === "rejected" ? (en ? "Change rejected. Check open orders on this contract." : "Perubahan ditolak. Periksa order terbuka pada kontrak ini.")
        : (en ? "Change not confirmed. Check your settings before retrying." : "Perubahan belum terkonfirmasi. Periksa pengaturan sebelum mencoba lagi."));
    } finally {
      refresh(value => value + 1);
      setSending(false);
      inFlight.current = false;
    }
  }
  const types = spot ? orderTypes : closing ? futuresTypes.filter(item => item !== "Stop") : futuresTypes;
  const typeLabel = (item: OrderType) => spot ? t(item) : item === "Stop" ? (en ? "Trigger" : "Pemicu") : item === "Market" && !en ? "Pasar" : item;
  const changeType = (next: OrderType) => {
    setType(next);
    if (spot) setAmount("");
    else if (type !== next) setPrice("");
    clearPreview();
  };
  const liqLabel = en ? "Est. liquidation price" : "Estimasi harga likuidasi";
  const openingOrder = opening?.order;
  const openingType = openingOrder?.type === "MARKET_PRICE" ? "Market" : openingOrder?.type === "LIMIT_PRICE" ? "Limit" : "Stop";
  const reviewCost = openingOrder && opening && openingCost(openingOrder.volume, spec,
    collateralPrice(openingOrder.type, openingOrder.entrustPrice, openingOrder.triggerPrice, mark, opening.side), openingOrder.leverage);
  const openingRows = opening && openingOrder ? [
    [openingType === "Market" ? (en ? "Est. entry price" : "Estimasi harga entri") : (en ? "Limit price" : "Harga limit"),
      openingType === "Market" ? quotePrice(fillEstimate(mark, spec, opening.side)) : Number(openingOrder.entrustPrice) > 0 ? enteredPrice(openingOrder.entrustPrice) : t("Harga Market")],
    ...(openingOrder.triggerPrice ? [[t("Harga Pemicu"), enteredPrice(openingOrder.triggerPrice)]] : []),
    [en ? "Current mark price" : "Harga mark saat ini", quotePrice(mark)],
    [t("Jumlah"), spec ? format(futuresSizeValue(openingOrder.volume, "base", spec, mark, openingOrder.leverage), base, 12) : format(openingOrder.volume, contractUnit, 0)],
    [en ? "Est. margin" : "Estimasi margin", summary(reviewCost?.margin, quote)],
    [en ? "Opening fee" : "Biaya buka posisi", summary(reviewCost?.fee, quote)],
    [liqLabel, quotePrice(estimateLiq(opening.side, openingOrder.volume, openingOrder.leverage, openingOrder.type, openingOrder.entrustPrice))],
    ...(openingType === "Market" ? [] : [[en ? "Time in force" : "Masa berlaku", en ? "Until filled or canceled" : "Sampai terisi atau dibatalkan"]]),
    ...(openingOrder.tpPrice ? [["Take Profit", enteredPrice(openingOrder.tpPrice)]] : []),
    ...(openingOrder.slPrice ? [["Stop Loss", enteredPrice(openingOrder.slPrice)]] : []),
  ] : [];

  return (
    <section className="order-preview border-b border-border text-sm max-lg:border-t" data-market={market} aria-label={spot ? "Spot" : "Futures"} onChange={clearPreview}>
      {spot ? (
        <div className="px-4 pt-4 pb-2">
          <div className="order-preview-sides grid grid-cols-2 rounded-sm" role="group" aria-label={t("Sisi order")} data-side={side}>
            {(["Beli", "Jual"] as const).map((item) => (
              <button key={item} type="button" disabled={disabled} aria-pressed={side === item} onClick={() => { setSide(item); setAmount(""); clearPreview(); }}
                className="order-preview-side h-[2.125rem] font-semibold">{t(item)}</button>
            ))}
          </div>
        </div>
      ) : (
        <>
          <div className="order-preview-heading"><strong>Trading</strong></div>
          <div className="order-preview-toolbar">
            <div className="order-preview-settings">
              <button type="button" aria-haspopup="dialog" aria-label={en ? "Margin mode" : "Mode margin"} disabled={disabled} onClick={() => openSetting("margin")}>
                {marginMode || (en ? "Margin mode" : "Mode margin")}
              </button>
              <button type="button" aria-haspopup="dialog" aria-label={leverage ? `Leverage ${leverage}×` : "Leverage"} disabled={disabled} onClick={() => openSetting("leverage")}>
                {pattern === "FIXED" && leverage ? <><span className="order-preview-up">{leverage}x</span>{" "}<span className="order-preview-down">{leverage}x</span></> : leverage ? `${leverage}x` : "Leverage"}
              </button>
              <button type="button" aria-haspopup="dialog" aria-label={en ? "Change Futures unit" : "Ubah unit Futures"} disabled={disabled} onClick={() => openSetting("unit")}>
                <span aria-hidden="true">T</span>
              </button>
            </div>
            <div role="group" aria-label={en ? "Position action" : "Aksi posisi"} className="order-preview-position">
              {([false, true] as const).map(close => <button key={String(close)} type="button" disabled={disabled} aria-pressed={closing === close}
                onClick={() => { if (close === closing) return; setClosing(close); setAmount(""); setSized(null); if (close && type === "Stop") setType("Market"); clearPreview(); }}>
                {close ? (en ? "Close" : "Tutup") : (en ? "Open" : "Buka")}
              </button>)}
            </div>
          </div>
        </>
      )}
      <div className="order-preview-tabs flex h-10 items-stretch gap-4 border-b border-border px-4" role="tablist" aria-label={t("Jenis order")}>
        {types.map((item, index) => (
          <button key={item} id={`${id}-${item}`} type="button" role="tab" aria-selected={type === item} aria-controls={`${id}-fields`}
            disabled={disabled} tabIndex={type === item ? 0 : -1} onClick={() => changeType(item)}
            onKeyDown={(event) => {
              const shift = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
              if (!shift && event.key !== "Home" && event.key !== "End") return;
              event.preventDefault();
              const next = types[event.key === "Home" ? 0 : event.key === "End" ? types.length - 1 : (index + shift + types.length) % types.length];
              const tab = document.getElementById(`${id}-${next}`);
              tab?.focus();
              tab?.click();
            }}
            className="order-preview-tab border-b-2 border-transparent font-semibold text-muted-foreground">{typeLabel(item)}</button>
        ))}
      </div>
      {!spot && <div className="order-preview-select">
        <svg className="order-preview-kind-info" width="14" height="14" viewBox="0 0 16 16" aria-hidden="true"><circle cx="8" cy="8" r="7" fill="currentColor"/><path d="M8 7v4m0-6v.5" stroke="var(--ticket-field)" strokeWidth="1.5" strokeLinecap="round"/></svg>
        <select id={`${id}-select`} className="funding-picker" aria-label={t("Jenis order")} value={type} disabled={disabled} onChange={event => {
          const next = types.find(item => item === event.currentTarget.value);
          if (next) changeType(next);
        }}>
          {types.map(item => <option key={item} value={item}>{en ? `${typeLabel(item)} order` : `Order ${typeLabel(item).toLowerCase()}`}</option>)}
        </select>
      </div>}
      <div id={`${id}-fields`} role={spot ? "tabpanel" : "group"} aria-label={!spot ? t("Jenis order") : undefined} aria-labelledby={spot ? `${id}-${type}` : undefined} className="order-preview-form grid gap-3 px-4 pt-4 pb-4">
        {!spot && <div className="order-preview-available">
          <span>{t("Tersedia")} {sharedCurrent ? t("Futures USDT bersama") : shared ? "USDT" : base}</span>
          <span>{summary(availableUsdt, quote)}</span>
        </div>}
        {!spot && type === "Stop" && <NumberField label="Harga Pemicu" value={trigger} onChange={setTrigger} placeholder={quote} disabled={disabled} attempted={attempted} validate={futuresPrice} errorText={priceError} />}
        <NumberField kind={spot ? undefined : "price"} label={type === "Stop" && !spot ? (en ? "Limit price (optional)" : "Harga limit (opsional)") : !spot && type === "Market" ? (en ? "Mark price" : "Harga mark") : "Harga"}
          value={type === "Market" || (spot && type === "Stop") ? "" : price} onChange={setPrice}
          output={!spot && type === "Market" ? quotePrice(mark) : undefined}
          disabled={type === "Market" || (spot && type === "Stop") || disabled} optional={!spot && type === "Stop"}
          placeholder={type === "Limit" ? quote : !spot && type === "Stop" ? (en ? "Leave blank for market" : "Kosongkan untuk harga pasar") : !spot ? (en ? "Fill at market price" : "Isi pada harga pasar") : "Harga Market"}
          attempted={attempted} validate={spot ? positiveDecimal : futuresPrice} errorText={spot ? undefined : priceError}>
          {!spot && type === "Limit" && <div className="order-preview-steppers" role="group" aria-label={en ? "Adjust limit price" : "Sesuaikan harga limit"}>
            <button type="button" aria-label={en ? "Increase price" : "Naikkan harga"} disabled={disabled || (!price && !mark)} onClick={() => nudgePrice(1)}>▴</button>
            <button type="button" aria-label={en ? "Decrease price" : "Turunkan harga"} disabled={disabled || (!price && !mark)} onClick={() => nudgePrice(-1)}>▾</button>
          </div>}
        </NumberField>
        <NumberField kind="amount" label={amountLabel} value={amountText} onChange={value => { setAmount(value); setSized(null); }} disabled={disabled} attempted={attempted}
          placeholder={spot ? `${t(amountLabel)} ${amountUnit}` : amountLabel} integer={!spot && entryUnit === "contracts"}
          validate={spot ? positiveDecimal : value => sized ? sized.volume > 0 : (sizeToContracts(value) ?? 0) > 0} errorText={sizeError}>
          {spot || closing ? <span className="shrink-0 text-xs font-semibold text-muted-foreground">{amountUnit}</span>
            : <button type="button" aria-haspopup="dialog" aria-label={`${en ? "Change Futures unit" : "Ubah unit Futures"}: ${amountUnit}`} disabled={disabled}
              className="flex h-full shrink-0 items-center gap-1 whitespace-nowrap rounded-sm text-xs text-muted-foreground hover:text-foreground"
              onClick={() => openSetting("unit")}>{amountUnit}<span aria-hidden="true">▾</span></button>}
        </NumberField>
        {!spot && !closing && <div className="order-preview-size">
          <div className="order-preview-rail" data-dragging={dragging || undefined} style={{ "--order-percent": `${percent}%` } as CSSProperties}>
            <div className="order-preview-marks" aria-hidden="true">{[0, 25, 50, 75, 100].map(value => <span key={value} style={{ left: `${value}%` }} data-filled={value <= percent} />)}</div>
            <span className="order-preview-slider-tip" aria-hidden="true">{percent}%</span>
            <input type="range" min={0} max={100} step={1} value={percent} disabled={disabled || !maxVolume}
              aria-label={en ? "Percent of maximum opening size" : "Persentase ukuran maksimum pembukaan"} aria-valuetext={`${percent}% · ${assetSize(volume)}`}
              className="order-preview-range" onPointerDown={() => setDragging(true)} onPointerUp={() => setDragging(false)} onPointerCancel={() => setDragging(false)} onLostPointerCapture={() => setDragging(false)} onBlur={() => setDragging(false)} onChange={event => {
                if (!maxVolume || !spec) return;
                const next = event.currentTarget.valueAsNumber;
                const count = Math.floor(maxVolume * next / 100);
                setAmount("");
                setSized({ percent: next, volume: count >= spec.min ? count : 0 });
              }} />
          </div>
        </div>}
        {spot && <div className="flex items-center justify-between gap-2 text-xs leading-4">
          <span className="text-muted-foreground">{t("Tersedia")}</span>
          <span className="tabular-nums">{available ?? "—"} {availableUnit}</span>
        </div>}
        {!spot && !closing && (
          <>
            <dl className="order-preview-estimates order-preview-entry-estimates grid gap-1 leading-4 tabular-nums" data-has-size={volume > 0} aria-label={en ? "Order estimates" : "Estimasi order"}>
              <div><dt>{en ? "Position size" : "Ukuran posisi"}</dt><dd>{assetSize(volume || null)}</dd></div>
              <div><dt title={en ? "Margin plus opening fee" : "Margin ditambah biaya buka"}>{en ? "Est. cost" : "Estimasi biaya"}</dt><dd>{summary(cost?.total, quote)}</dd></div>
              <div><dt>{liqLabel}</dt><dd>{shared ? "—" : <>
                <span className="order-preview-up"><span className="sr-only">Long: </span>{quotePrice(estimateLiq("Long", volume, leverage, openKind, price))}</span>
                <span aria-hidden="true"> / </span>
                <span className="order-preview-down"><span className="sr-only">Short: </span>{quotePrice(estimateLiq("Short", volume, leverage, openKind, price))}</span>
              </>}</dd></div>
            </dl>
            {crossRisk && <p className="text-xs text-muted-foreground">{crossRisk}</p>}
            <div className="order-preview-options grid gap-2 text-xs" role="group" aria-label={t("Opsi Futures")}>
              <label className="order-preview-protection"><input type="checkbox" checked={tpSl} disabled={disabled} onChange={event => setTpSl(event.currentTarget.checked)} /><span>TP/SL</span></label>
              {tpSl && <>
                <p className="text-muted-foreground">{en ? "Updates that side’s TP/SL when the order fills. Leave a field blank to keep the existing level." : "Memperbarui TP/SL sisi tersebut saat order terisi. Biarkan kolom kosong untuk mempertahankan level yang ada."}</p>
                <NumberField label="Take Profit" value={takeProfit} onChange={setTakeProfit} placeholder={quote} disabled={disabled} optional attempted={attempted} validate={futuresPrice} errorText={priceError} />
                <NumberField label="Stop Loss" value={stopLoss} onChange={setStopLoss} placeholder={quote} disabled={disabled} optional attempted={attempted} validate={futuresPrice} errorText={priceError} />
              </>}
            </div>
          </>
        )}
        {!symbol ? <button type="button" disabled className="order-preview-access min-h-10 rounded-sm border border-border font-semibold opacity-60">{en ? "Trading unavailable" : "Trading belum tersedia"}</button>
          : account?.status === "guest" ? <LocalizedLink href="/pro/id/login" className="order-preview-access grid min-h-10 place-items-center rounded-sm bg-primary font-semibold text-white">{t("Login")}</LocalizedLink>
          : account?.status !== "ready" ? <button type="button" disabled={!account} onClick={() => refresh(value => value + 1)} className="order-preview-access min-h-10 rounded-sm border border-border font-semibold">{!account ? (en ? "Loading balance…" : "Memuat saldo…") : (en ? "Retry balance" : "Coba muat saldo")}</button>
          : spot ? <button type="button" data-side={side} disabled={disabled || type === "Stop"} onClick={() => { setResult(""); setPreview(side); }}
            className="order-preview-action h-10 rounded-sm font-semibold disabled:opacity-60">{type === "Stop" ? (en ? "Stop orders unavailable" : "Order Stop belum tersedia") : `${t("Pratinjau")} ${t(side)}`}</button>
          : <div className="order-preview-submissions">
            {futuresSides.map(item => <div key={item}>
              <button type="button" data-side={item} disabled={disabled || (closing ? !(closeable(item) > 0) : shared && availableUsdt === null)} onClick={() => void place(item)}
                className="order-preview-action">{`${closing ? (en ? "Close" : "Tutup") : (en ? "Open" : "Buka")} ${item.toLowerCase()}`}</button>
              <div><span>{closing ? (en ? "Max" : "Maks") : (en ? "Est. max" : "Est. maks")}:</span><span>{closing ? assetSize(closeable(item), nonnegative(wallet?.share) ?? undefined) : assetSize(maxVolume)}</span></div>
            </div>)}
          </div>}
        <p className="order-preview-result text-xs leading-4 text-muted-foreground" role="status">
          {result || (spot && preview ? (valid
            ? `${t("Pratinjau")} ${t(preview)} ${typeLabel(type)}: ${amount} ${amountUnit}${priced ? ` · ${t("pada")} ${price} ${quote}` : ""}.`
            : t("Periksa kolom yang ditandai.")) : shared && !closing && availableUsdt === null && !crossRisk && account?.status === "ready"
              ? t("Saldo Futures bersama belum tersedia.") : "")}
        </p>
        {spot && account?.status === "ready" && preview && valid && <button type="button" disabled={disabled} onClick={() => void place()}
          className="min-h-10 rounded-sm bg-primary font-semibold text-white disabled:opacity-60">{sending ? (en ? "Sending…" : "Mengirim…") : (en ? "Confirm local order" : "Konfirmasi order lokal")}</button>}
        {spot && <p className="text-xs leading-4 text-muted-foreground">{en ? "Spot orders match in the local USDT book." : "Order Spot dicocokkan di buku USDT lokal."}{" "}
          <LocalizedLink href="/pro/id/wallet" className="text-primary underline">{en ? "Wallet" : "Dompet"}</LocalizedLink>{" · "}
          <LocalizedLink href={historyHref} className="text-primary underline">{en ? "Orders" : "Order"}</LocalizedLink>
        </p>}
      </div>
      {!spot && <aside className="order-preview-account" aria-label={en ? "Futures account" : "Akun Futures"}>
        <div className="order-preview-account-heading"><h2>{en ? "Account" : "Akun"}</h2><LocalizedLink href={historyHref}>{en ? "Orders" : "Order"}</LocalizedLink></div>
        <h3>Margin</h3>
        <dl>
          <div><dt>{en ? "Margin mode" : "Mode margin"}</dt><dd>{marginMode || "—"}</dd></div>
          <div><dt>{en ? "Maintenance margin rate" : "Tingkat margin pemeliharaan"}</dt><dd>{spec?.mmr != null ? `${(spec.mmr * 100).toLocaleString("en-US", { maximumFractionDigits: 6 })}%` : "—"}</dd></div>
        </dl>
        <h3>{shared ? t("Futures USDT bersama") : en ? "USDT assets" : "Aset USDT"}</h3>
        <dl>
          <div><dt>{en ? "Available Futures balance" : "Saldo Futures tersedia"}</dt><dd>{summary(availableUsdt, quote)}</dd></div>
          <div><dt>{shared ? t("Margin Terkunci") : en ? "Frozen Futures balance" : "Saldo Futures terkunci"}</dt><dd>{summary(reservedUsdt, quote)}</dd></div>
        </dl>
        {symbol && !closing && (shared ? usdtAccount?.enabled === true && <p>{en ? "Shared Futures orders cannot use Spot USDT to cover a shortfall." : "Order Futures bersama tidak dapat mengambil saldo USDT Spot untuk menutup kekurangan."}</p>
          : <p>{en ? "Opening a position may use Spot USDT to cover a Futures margin shortfall." : "Saat membuka posisi, kekurangan margin Futures bisa diambil dari saldo USDT Spot."}</p>)}
        <div className="order-preview-account-actions">
          <LocalizedLink href="/pro/id/wallet">{en ? "Wallet" : "Dompet"}</LocalizedLink>
          <LocalizedLink href="/pro/id/asset/transfer">Transfer USDT</LocalizedLink>
        </div>
      </aside>}
      {setting && <FuturesTicketSettings key={setting.kind} kind={setting.kind} symbol={symbol} base={base} pattern={pattern} leverage={leverage}
        levels={options} unit={sizeUnit} shared={shared ? usdtAccount?.enabled === true ? "enabled" : "unknown" : "legacy"}
        blocked={setting.account === account ? settingIssue : (en ? "Account changed. Reopen this dialog." : "Data akun berubah. Buka ulang dialog ini.")}
        estimatedMax={level => summary(futuresSizeValue(maxOpeningVolume(wallet, spotUsdt, spec, mark, level, sharedAvailable()) ?? NaN, "notional", spec, mark, level), quote)}
        onClose={() => setSetting(undefined)} onConfirm={draft => void changeSetting(draft)} />}
      {!spot && <dialog ref={dialog} aria-labelledby={`${id}-confirm`} className="order-preview-confirm" data-kind="confirm" onClose={event => { if (!event.currentTarget.open) { setOpening(null); setSkip(false); } }}>
        {opening && <>
          <button type="button" aria-label={t("Tutup")} className="order-preview-dismiss" onClick={() => dialog.current?.close()}>×</button>
          <h2 id={`${id}-confirm`}>{en ? "Confirm order" : "Konfirmasi order"}</h2>
          <p className="order-preview-confirm-heading">
            {opening.order.symbol.replace("/", "")} · {opening.pattern === "CROSSED" ? "Cross" : "Isolated"} ·{" "}
            <span className={opening.side === "Long" ? "order-preview-up" : "order-preview-down"}>{en ? "Open" : "Buka"} {opening.side.toLowerCase()} · {opening.order.leverage}x</span> · {typeLabel(openingType)}
          </p>
          <dl className="order-preview-estimates tabular-nums">
            {openingRows.map(([label, value]) => <div key={label}><dt>{label}</dt><dd className={label === liqLabel ? "order-preview-warning" : undefined}>{value}</dd></div>)}
          </dl>
          {crossRisk && <p className="text-xs text-muted-foreground">{crossRisk}</p>}
          <p className="text-xs text-muted-foreground">{openingType === "Stop" ? (en ? "Margin and fee are recalculated when the trigger fires." : "Margin dan biaya dihitung ulang saat order terpicu.")
            : (en ? "Prices and costs are estimates. The engine calculates the final amounts." : "Harga dan biaya hanya estimasi. Nilai akhir dihitung oleh mesin order.")}</p>
          {opening.reminder && <p className="order-preview-warning text-xs">{en ? "No stop loss specified for this order." : "Stop loss tidak diisi pada order ini."}</p>}
          {opening.canSkip && <label className="order-preview-remember">
            <input type="checkbox" checked={skip} onChange={event => setSkip(event.currentTarget.checked)} />
            <span>{en ? "Skip opening order confirmation (edit in Preferences)" : "Jangan tampilkan konfirmasi pembukaan lagi (edit di Preferensi)"}</span>
          </label>}
          <div className="order-preview-dialog-buttons">
            <button type="button" data-cancel onClick={() => dialog.current?.close()}>{t("Batalkan")}</button>
            <button type="button" disabled={disabled} onClick={confirmOpening}>{t("Konfirmasi")}</button>
          </div>
        </>}
      </dialog>}
    </section>
  );
}
