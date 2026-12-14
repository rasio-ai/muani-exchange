export type Wallet = { unit: string; balance: number | string; frozenBalance: number | string };
export type SpotOrder = {
  orderId: string; symbol: string; direction: "BUY" | "SELL";
  type: "LIMIT_PRICE" | "MARKET_PRICE"; price: number | string; amount: number | string;
  tradedAmount: number | string; turnover: number | string; time: number; status: string;
};
export type FuturesWallet = {
  id: number; symbol: string; balance: number | string; frozenBalance: number | string;
  long: number | string; short: number | string; frozenLong?: number | string; frozenShort?: number | string; pnl: number | string | null;
  longEntry: number | string; shortEntry: number | string; longLeverage: number; shortLeverage: number; pattern: string;
  share?: Decimal; longMargin?: Decimal; shortMargin?: Decimal;
  longTp?: Decimal | null; longSl?: Decimal | null; shortTp?: Decimal | null; shortSl?: Decimal | null;
};
export type FuturesUsdtAccount = { enabled: false } | {
  enabled: true; balance: string | null; available: string | null; reserved: string | null; deficit: string | null; expiresAt: number;
};
export type FuturesOrder = {
  id: number; symbol: string; direction: "BUY" | "SELL"; type: "MARKET_PRICE" | "LIMIT_PRICE" | "SPOT_LIMIT";
  entrustType: "OPEN" | "CLOSE"; entrustPrice: number | string; tradedPrice: number | string;
  volume: number | string; tradedVolume: number | string; status: string; createTime: number; profitAndLoss: number | string;
  triggerPrice?: Decimal | null; openFee?: Decimal | null; closeFee?: Decimal | null; principalAmount?: Decimal | null;
  tpPrice?: Decimal | null; slPrice?: Decimal | null; shareNumber?: Decimal | null;
};
export type FuturesReplayOrder = Omit<FuturesOrder, "createTime"> & {
  contractId: number; createTime: number | string; triggeringTime?: number | string | null; isBlast: number; isFromSpot: number;
};
export type FuturesTransaction = { id: number; amount: Decimal; createTime: string; symbol: string; type: 19 | 20 | 21 };
export type SpotFill = {
  id?: string; orderId: string; symbol: string; direction: "BUY" | "SELL"; tradeId?: string;
  price: number | string; amount: number | string; fee: number | string; turnover: number | string; time: number;
};

type Decimal = number | string;
type Envelope<T> = { code: number; message?: string; data: T };
type Page<T> = { content: T[] };
type Form = Record<string, string | number | boolean | null | undefined>;
type Contract = { id: number; symbol: string; type: string; enable: number; visible: number; baseSymbol: string; tradingHours?: string | null; shareNumber?: Decimal; currentPrice?: Decimal };
type BackendWallet = { coin: { unit: string }; balance: Decimal; frozenBalance: Decimal };
type Ledger = { id: number; amount: Decimal; fee: Decimal; createTime: string; symbol: string };
type BackendSwapWallet = {
  id: number; contractCoin: Contract; usdtBalance: Decimal; usdtFrozenBalance: Decimal; usdtBuyPosition: Decimal; usdtSellPosition: Decimal;
  usdtFrozenBuyPosition: Decimal; usdtFrozenSellPosition: Decimal; usdtShareNumber?: Decimal;
  usdtBuyPrice: Decimal; usdtSellPrice: Decimal; usdtBuyLeverage: number; usdtSellLeverage: number; usdtPattern: string;
  usdtBuyPrincipalAmount: Decimal; usdtSellPrincipalAmount: Decimal;
  usdtBuyTp?: Decimal | null; usdtBuySl?: Decimal | null; usdtSellTp?: Decimal | null; usdtSellSl?: Decimal | null;
};
export const SESSION_KEY = "muani.session";
const OK = { ok: true };
const page = { pageNo: 1, pageSize: 20 };
const contracts = new Set(["XAU/USDT", "XAG/USDT", "EUR/USDT", "GBP/USDT", "JPY/USDT"]);
const isPerpetual = (c: Contract) => c?.enable === 1 && c.visible === 1 && c.type === "PERPETUAL" && c.baseSymbol === "USDT"
  && c.tradingHours == null && !contracts.has(c.symbol);
const wholeId = (value: unknown): value is number => typeof value === "number" && Number.isSafeInteger(value) && value > 0;
const futuresUsdtPath = "/swap/wallet/usdt-account";
export const pooledFuturesSymbols: readonly string[] = ["BTC/USDT", "ETH/USDT", "LTC/USDT", "SOL/USDT"];
export const isPooledFuturesSymbol = (symbol?: string) => symbol !== undefined && pooledFuturesSymbols.includes(symbol);
export function legacyFuturesWallets<T extends Pick<FuturesWallet, "symbol">>(rows: T[], account: FuturesUsdtAccount | null | undefined) {
  return account?.enabled === false ? rows : rows.filter(row => !isPooledFuturesSymbol(row.symbol));
}
export function freshFuturesUsdtAccount(account: FuturesUsdtAccount | null | undefined): account is Extract<FuturesUsdtAccount, { enabled: true }> {
  return account?.enabled === true && Date.now() < account.expiresAt;
}
export function futuresUsdtAmount(account: FuturesUsdtAccount | null | undefined, field: "balance" | "available" | "reserved" | "deficit") {
  return freshFuturesUsdtAccount(account) ? account[field] : null;
}
export function futuresUsdtTotal(account: FuturesUsdtAccount | null | undefined) {
  if (account?.enabled === false) return 0;
  if (!freshFuturesUsdtAccount(account) || account.balance === null || account.reserved === null || account.deficit === null) return null;
  // Wire balance is clamped at zero; the separate deficit carries signed cash below zero.
  const total = Number(account.balance) + Number(account.reserved) - Number(account.deficit);
  return Number.isFinite(total) ? total : null;
}
function sharedDecimal(value: unknown) {
  return typeof value === "string" && value.length <= 128 && /^\d+(?:\.\d+)?$/.test(value) && Number.isFinite(Number(value)) ? value : null;
}
export const validTransferAmount = (value: unknown): value is string => typeof value === "string" && /^(?:0|[1-9]\d{0,9})(?:\.\d{1,8})?$/.test(value) && Number(value) > 0;

// Transfer precision is eight decimals. Floor the source, never round it up through Number.
function transferTicks(value: string) {
  const [whole, fraction = ""] = value.split(".");
  return BigInt(whole + fraction.slice(0, 8).padEnd(8, "0"));
}
export function sharedTransferMaximum(value: string | null) {
  if (value === null) return "";
  const ticks = transferTicks(value), cap = 10n ** 18n - 1n;
  const digits = String(ticks > cap ? cap : ticks).padStart(9, "0");
  return `${digits.slice(0, -8)}.${digits.slice(-8)}`.replace(/\.?0+$/, "");
}
export const sharedTransferFits = (amount: string, available: string) => transferTicks(amount) <= transferTicks(available);

// Match exchange-web and the engine: price difference × contracts × units per contract.
function walletPnl(w: BackendSwapWallet): number | null {
  const mark = Number(w.contractCoin.currentPrice);
  const share = Number(w.usdtShareNumber) || Number(w.contractCoin.shareNumber);
  const long = Number(w.usdtBuyPosition ?? 0) + Number(w.usdtFrozenBuyPosition ?? 0);
  const short = Number(w.usdtSellPosition ?? 0) + Number(w.usdtFrozenSellPosition ?? 0);
  if (!(mark > 0 && share > 0) || ![mark, share, long, short].every(Number.isFinite) || long < 0 || short < 0) return null;
  const longEntry = Number(w.usdtBuyPrice), shortEntry = Number(w.usdtSellPrice);
  if ((long && !(longEntry > 0)) || (short && !(shortEntry > 0))) return null;
  const pnl = (long ? (mark - longEntry) * long * share : 0) + (short ? (shortEntry - mark) * short * share : 0);
  return Number.isFinite(pnl) ? pnl : null;
}
const tokenPattern = /^[A-Za-z0-9_-]{1,256}$/;
const indonesiaMobile = /^(?:\+62|62|0)?8[1-9][0-9]{7,11}$/;

function normalizeAccount(account: string): string {
  const compact = account.replace(/[\s-]/g, "");
  if (indonesiaMobile.test(compact)) return `0${compact.replace(/^(?:\+62|62|0)/, "")}`;
  return /^1[3-9]\d{9}$/.test(compact) ? compact : account.trim();
}

export async function registerPhone(phone: string, name: string, password: string, signal = AbortSignal.timeout(15_000)) {
  if (!indonesiaMobile.test(phone.replace(/[\s-]/g, "")) || name.trim().length < 3 || name.trim().length > 20 || password.length < 6 || password.length > 20) {
    throw new Error("invalid_input");
  }
  // Same phone registration contract as exchange-web. This backend has no SMS check.
  await unwrap("/uc/register/phone", { phone: normalizeAccount(phone), username: name.trim(), password, country: "Indonesia", code: "000000", promotion: "" }, signal, true);
}

let memoryToken: string | null = null;

function token() {
  try { return localStorage.getItem(SESSION_KEY) ?? memoryToken; } catch { return memoryToken; }
}
export function guardAccountSession() {
  const auth = token();
  return () => token() === auth;
}
function setToken(value: string | null) {
  try {
    if (value) localStorage.setItem(SESSION_KEY, value); else localStorage.removeItem(SESSION_KEY);
    memoryToken = null;
  } catch { memoryToken = value; }
  window.dispatchEvent(new Event("muani-session"));
}

// Match exchange-web form POSTs except for the public contract catalogue. No mock, alternate ledger, or write retries.
async function request<T>(path: string, form: Form, signal: AbortSignal, anonymous = false): Promise<T> {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(form)) if (value != null) params.set(key, String(value));
  const headers: Record<string, string> = { lang: globalThis.location?.pathname.startsWith("/pro/en/") ? "en_US" : "id_ID" };
  const catalogue = path === "/swap/symbol";
  const auth = !catalogue && !anonymous && token();
  if (auth) headers["x-auth-token"] = auth;
  const response = await fetch(path, {
    ...(catalogue ? { method: "GET", credentials: "omit" as const } : { method: "POST", body: params }),
    headers, signal, cache: "no-store", redirect: "error",
  });
  if (response.status === 429 && path === "/uc/login") throw new Error("rate_limited");
  if (response.status === 401 && path === "/uc/login") throw new Error("credentials");
  if (response.status === 401 || response.status === 403) {
    if (auth && token() === auth) setToken(null);
    throw new Error("session");
  }
  if (response.status === 404 && path === futuresUsdtPath) throw new Error("not_found");
  if (!response.ok) throw new Error("unavailable");
  const data = await response.json();
  if (data?.code === 4000 || data?.code === 3000) {
    if (auth && token() === auth) setToken(null);
    throw new Error("session");
  }
  return data as T;
}

async function unwrap<T>(path: string, form: Form, signal: AbortSignal, anonymous = false): Promise<T> {
  const data = await request<Envelope<T>>(path, form, signal, anonymous);
  if (typeof data?.code !== "number") throw new Error("unavailable");
  if (data.code !== 0) {
    if (path !== "/uc/login") throw new Error("rejected");
    // ponytail: legacy login has no distinct credential code; match known ID/EN messages until one is available.
    const message = typeof data.message === "string" ? data.message.trim().replace(/\.$/, "").toLowerCase() : "";
    const invalid = ["incorrect username or password", "nama pengguna atau kata sandi salah", "account_activation_disabled"];
    throw new Error(invalid.includes(message) ? "credentials" : "unavailable");
  }
  return data.data;
}

type Route = "login" | "logout" | "session" | "profile" | "security" | "funding" | "transfers" | "wallets" | "orders" | "history" | "fills" | "place" | "cancel" | "futures-wallets" | "futures-usdt" | "transfer" | "futures-open" | "futures-close" | "futures-cancel" | "futures-orders" | "futures-history" | "futures-replay-history" | "futures-margin" | "futures-leverage" | "futures-tpsl" | "futures-transactions";

export async function accountApi<T>(route: Route, body: Form = {}, signal = AbortSignal.timeout(15_000)): Promise<T> {
  const auth = token();
  if (!auth && route !== "login") throw new Error("session");
  const read = <D>(path: string, form: Form = {}) => request<D>(path, form, signal);
  const get = <D>(path: string, form: Form = {}) => unwrap<D>(path, form, signal);
  const write = async (path: string, form: Form = {}) => {
    if (token() !== auth) throw new Error("session");
    await get(path, form);
    return OK;
  };
  let result: unknown;
  switch (route) {
    case "login": {
      if (typeof body.username !== "string" || !body.username.trim() || typeof body.password !== "string" || !body.password) throw new Error("invalid_input");
      const info = await unwrap<{ token: string }>("/uc/login", { username: normalizeAccount(body.username), password: body.password }, signal, true);
      if (typeof info?.token !== "string" || !tokenPattern.test(info.token)) throw new Error("unavailable");
      signal.throwIfAborted();
      setToken(info.token);
      result = OK;
      break;
    }
    case "logout":
      try { result = await write("/uc/loginout"); } finally { if (token() === auth) setToken(null); }
      break;
    case "session":
      if (await get<boolean>("/uc/check/login") !== true) {
        if (token() === auth) setToken(null);
        throw new Error("session");
      }
      result = OK;
      break;
    case "profile": result = await get("/uc/member/my-info"); break;
    case "security": result = await get("/uc/approve/security/setting"); break;
    case "wallets":
      result = (await get<BackendWallet[]>("/uc/asset/wallet")).map(w => ({ unit: w.coin?.unit, balance: w.balance, frozenBalance: w.frozenBalance }));
      break;
    case "funding":
    case "futures-transactions": {
      const types = route === "funding" ? [0, 1] : [19, 20, 21]; // TransactionType ordinals: deposit/withdraw or contract fee/profit/loss.
      const rows = await Promise.all(types.map(async type => (await get<Page<Ledger>>("/uc/asset/transaction/all", { ...page, type })).content
        .map(({ id, amount, fee, createTime, symbol }) => ({ id, amount, fee, createTime, symbol, type }))));
      result = rows.flat().sort((a, b) => String(b.createTime).localeCompare(String(a.createTime))).slice(0, page.pageSize);
      break;
    }
    case "transfers": result = await get("/uc/asset/transfers"); break;
    case "orders":
    case "history": result = (await read<Page<SpotOrder>>(`/exchange/order/personal/${route === "orders" ? "current" : "history"}`, page)).content; break;
    case "fills": {
      const orders = (await read<Page<SpotOrder & { detail?: SpotFill[] }>>("/exchange/order/personal/history", { ...page, includeFills: true })).content;
      result = orders.flatMap(({ orderId, symbol, direction, detail }) => (detail ?? []).map(f => ({ ...f, orderId, symbol, direction })))
        .sort((a, b) => b.time - a.time);
      break;
    }
    case "place": {
      const { symbol, direction, type, amount, price } = body;
      const orderId = await get<string>("/exchange/order/add", { symbol, direction, type, amount, price });
      if (typeof orderId !== "string" || !orderId) throw new Error("unavailable");
      result = { orderId };
      break;
    }
    case "cancel":
      if (typeof body.orderId !== "string" || !/^[A-Za-z0-9_-]{1,64}$/.test(body.orderId)) throw new Error("invalid_input");
      result = await write(`/exchange/order/cancel/${encodeURIComponent(body.orderId)}`);
      break;
    case "futures-wallets":
      result = (await get<BackendSwapWallet[]>("/swap/wallet/list")).filter(w => isPerpetual(w.contractCoin)).map(w => ({
        id: w.id, symbol: w.contractCoin.symbol, balance: w.usdtBalance, frozenBalance: w.usdtFrozenBalance,
        long: w.usdtBuyPosition, short: w.usdtSellPosition, frozenLong: w.usdtFrozenBuyPosition, frozenShort: w.usdtFrozenSellPosition,
        pnl: walletPnl(w), longEntry: w.usdtBuyPrice, shortEntry: w.usdtSellPrice,
        longLeverage: w.usdtBuyLeverage, shortLeverage: w.usdtSellLeverage, pattern: w.usdtPattern,
        share: w.usdtShareNumber, longMargin: w.usdtBuyPrincipalAmount, shortMargin: w.usdtSellPrincipalAmount,
        longTp: w.usdtBuyTp, longSl: w.usdtBuySl, shortTp: w.usdtSellTp, shortSl: w.usdtSellSl,
      }));
      break;
    case "futures-usdt": {
      const checkedAt = Date.now();
      const info = await get<Record<string, unknown> | null>(futuresUsdtPath).catch((error: Error): Record<string, unknown> => {
        if (error.message !== "not_found") throw error;
        return { enabled: false };
      });
      if (token() !== auth) throw new Error("session");
      if (typeof info?.enabled !== "boolean") throw new Error("unavailable");
      // ponytail: the API has no snapshot timestamp; expire estimates after 30 s, recheck withdrawals before writing.
      result = info.enabled ? {
        enabled: true, balance: sharedDecimal(info.balance), available: sharedDecimal(info.available), reserved: sharedDecimal(info.reserved),
        deficit: Object.hasOwn(info, "deficit") ? sharedDecimal(info.deficit) : "0", expiresAt: checkedAt + 30_000,
      } : { enabled: false };
      break;
    }
    case "transfer": {
      const { from, walletId, amount } = body;
      if ((from !== "SPOT" && from !== "SWAP") || !validTransferAmount(amount) ||
        (walletId !== undefined && (typeof walletId !== "number" || !Number.isSafeInteger(walletId) || walletId <= 0))) throw new Error("invalid_input");
      if (walletId === undefined) {
        const account = await accountApi<FuturesUsdtAccount>("futures-usdt", undefined, signal);
        if (!freshFuturesUsdtAccount(account) || (from === "SWAP" && (account.available === null || !sharedTransferFits(amount, account.available)))) throw new Error("rejected");
      }
      result = await write("/swap/wallet/trans", { unit: "USDT", from, to: from === "SPOT" ? "SWAP" : "SPOT", amount,
        [from === "SPOT" ? "toWalletId" : "fromWalletId"]: walletId });
      break;
    }
    case "futures-orders":
    case "futures-history": result = (await read<Page<FuturesOrder>>(`/swap/order/${route === "futures-orders" ? "current" : "history"}`, page)).content; break;
    case "futures-replay-history": {
      if (typeof body.symbol !== "string" || !/^[A-Z0-9]{1,24}\/USDT$/.test(body.symbol)) throw new Error("invalid_input");
      const chosen = (await read<Contract[]>("/swap/symbol")).find(c => c.symbol === body.symbol && isPerpetual(c));
      if (!chosen || !wholeId(chosen.id)) throw new Error("unlisted");
      // ponytail: accept one complete, bounded page only; add a server cursor before spanning multiple pages.
      const pageSize = 200;
      signal.throwIfAborted();
      if (token() !== auth) throw new Error("session");
      const history = await read<Page<FuturesReplayOrder> & { totalElements: number; last: boolean }>("/swap/order/history", { contractCoinId: chosen.id, pageNo: 1, pageSize });
      signal.throwIfAborted();
      if (token() !== auth) throw new Error("session");
      if (!Array.isArray(history?.content) || history.content.length > pageSize || history.totalElements !== history.content.length || history.last !== true ||
        !history.content.every(row => row?.symbol === chosen.symbol && row.contractId === chosen.id && wholeId(row.id)) ||
        new Set(history.content.map(row => row.id)).size !== history.content.length) throw new Error("incomplete_history");
      result = history.content;
      break;
    }
    case "futures-cancel": result = await write("/swap/order/cancel", { entrustId: body.id }); break;
    case "futures-open":
    case "futures-close":
    case "futures-margin":
    case "futures-leverage":
    case "futures-tpsl": {
      const chosen = (await read<Contract[]>("/swap/symbol")).find(c => c.symbol === body.symbol && isPerpetual(c));
      if (!chosen || !Number.isSafeInteger(chosen.id) || chosen.id <= 0) throw new Error("unlisted");
      const contractCoinId = chosen.id;
      if (route === "futures-margin" || route === "futures-leverage") {
        if (route === "futures-margin" ? !["FIXED", "CROSSED"].includes(String(body.targetPattern))
          : typeof body.leverage !== "number" || !Number.isSafeInteger(body.leverage) || body.leverage < 1) throw new Error("invalid_input");
        if (token() !== auth) throw new Error("session");
        // Recheck both sides before applying the shared setting. The parent write still checks pending orders.
        const wallet = await get<BackendSwapWallet>("/swap/wallet/detail", { contractCoinId });
        if (wallet?.contractCoin?.id !== contractCoinId || ![wallet.usdtBuyPosition, wallet.usdtSellPosition,
          wallet.usdtFrozenBuyPosition, wallet.usdtFrozenSellPosition].every(value => value === 0 || typeof value === "string" && /^0(?:\.0+)?$/.test(value))) throw new Error("position_open");
        if (route === "futures-margin") result = await write("/swap/order/switch-pattern", { contractCoinId, targetPattern: body.targetPattern });
        else result = await write("/swap/order/modify-leverage", { contractCoinId, leverage: body.leverage, direction: "BUY" });
      } else if (route === "futures-tpsl") result = await write("/swap/order/tpsl", { contractCoinId, direction: body.direction, tp: body.tp, sl: body.sl });
      else {
        const { direction, type, volume, entrustPrice, triggerPrice, tpPrice, slPrice, leverage } = body;
        const opening = route === "futures-open";
        result = await write(`/swap/order/${opening ? "open" : "close"}`, { contractCoinId, direction, type, volume, entrustPrice, triggerPrice,
          ...(opening ? { leverage, tpPrice, slPrice } : {}) });
      }
      break;
    }
  }
  return result as T;
}

export function walletAmount(wallets: Wallet[], unit: string) {
  return wallets.find(wallet => wallet.unit === unit)?.balance;
}
