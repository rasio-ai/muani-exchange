export const PAGE_SIZE = 10;

export type Side = 'buy' | 'sell';
export type Method = 'BANK' | 'GOPAY';
export type Offer = {
  id: number;
  merchant: string;
  transactions: number | null;
  price: number;
  available: number;
  min: number;
  max: number;
  unit: string;
  methods: Method[];
};

type Endpoint = '/otc/coin/all' | '/otc/advertise/page-by-unit' | '/otc/order/pre' | '/uc/support/country';
const unavailable = () => new Error('P2P feed unavailable');
const record = (value: unknown): value is Record<string, unknown> => !!value && typeof value === 'object' && !Array.isArray(value);
const validUnit = (value: unknown): value is string => typeof value === 'string' && /^[A-Z0-9]{1,16}$/.test(value);
const adType = (side: Side) => side === 'buy' ? 1 : side === 'sell' ? 0 : null;
const coinIds = new WeakMap<Offer, number>();
const migratedOffers = new WeakSet<Offer>();
// ponytail: only the two bank-capable fixed USDT ads documented in plans/idr-report.md:45–53.
// Delete this bridge once the OTC JAR serves explicit fiatCurrency. Never use it to create an order.
const migratedUsdt = { 1: [1, 16_618, 20_000, 4_710_000], 3: [0, 16_382, 20_000, 7_070_000] } as const;
const migratedTime = '2026-11-13 05:46:31';

async function post(path: Endpoint, form: Record<string, string>, signal: AbortSignal): Promise<unknown> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(8_000)]);
  try {
    requestSignal.throwIfAborted();
    const response = await fetch(path, {
      method: 'POST', body: new URLSearchParams(form), credentials: 'omit', cache: 'no-store', redirect: 'error', signal: requestSignal,
    });
    if (!response.ok) throw unavailable();
    const json: unknown = await response.json();
    requestSignal.throwIfAborted();
    if (!record(json) || json.code !== 0) throw unavailable();
    return json.data;
  } catch {
    if (signal.aborted) throw new DOMException('P2P request aborted', 'AbortError');
    throw unavailable();
  }
}

function integer(value: unknown): number | null {
  const number = typeof value === 'string' && /^\d+$/.test(value) ? Number(value) : value;
  return typeof number === 'number' && Number.isSafeInteger(number) && number >= 0 ? number : null;
}

function consistentId(expected: number | undefined, ...values: unknown[]): number | undefined | null {
  let id = expected;
  for (const value of values) {
    if (value === undefined) continue;
    const next = integer(value);
    if (!next || (id !== undefined && next !== id)) return null;
    id = next;
  }
  return id;
}

function positive(value: unknown): number | null {
  const number = typeof value === 'string' && /^\d+(?:\.\d+)?$/.test(value) ? Number(value) : value;
  return typeof number === 'number' && number > 0 && number <= Number.MAX_SAFE_INTEGER ? number : null;
}

function readMethods(value: unknown): Method[] | null {
  if (typeof value !== 'string') return null;
  const methods = new Set<Method>();
  for (const token of value.split(',')) {
    const name = token.trim();
    if (name === 'BANK' || name === '银联') methods.add('BANK');
    else if (name === 'GOPAY') methods.add('GOPAY');
    else return null;
  }
  return [...methods];
}

function migratedTerms(row: Record<string, unknown>, id: number, type: number, coinId: number | undefined | null) {
  const terms = id === 1 ? migratedUsdt[1] : id === 3 ? migratedUsdt[3] : undefined;
  return !!terms && row.fiatCurrency === undefined && row.unit === 'USDT' && type === terms[0] && row.advertiseType === type
    && coinId === 1 && positive(row.price) === terms[1] && positive(row.minLimit) === terms[2] && positive(row.maxLimit) === terms[3]
    && typeof row.payMode === 'string' && row.payMode.split(',').some(token => token.trim() === '银联' || token.trim() === 'BANK');
}

function readOffer(row: Record<string, unknown>, id: number, unit: string, type: number, balance: unknown): Offer | null {
  if (row.unit !== unit || row.advertiseType !== type || row.fiatCurrency !== 'IDR') return null;
  const price = positive(row.price);
  const available = positive(balance);
  const min = positive(row.minLimit);
  const max = positive(row.maxLimit);
  const methods = readMethods(row.payMode);
  if (!price || !available || !min || !max || min > max || !methods) return null;
  // The ad reference, not a member's username, supplies the masked label.
  return { id, unit, merchant: `M•••${String(id).slice(-4)}`, transactions: integer(row.transactions), price, available, min, max, methods };
}

async function idrCountries(signal: AbortSignal): Promise<Set<string>> {
  const data = await post('/uc/support/country', {}, signal);
  if (!Array.isArray(data)) throw unavailable();
  return new Set(data.flatMap(row => record(row) && row.localCurrency === 'IDR' && String(row.areaCode) === '62'
    && typeof row.zhName === 'string' && row.zhName.length <= 80 && row.zhName.length ? [row.zhName] : []));
}

function migratedBankOffer(row: Record<string, unknown>, id: number, type: number, countries: Set<string>) {
  if (typeof row.country !== 'string' || !countries.has(row.country)
    || consistentId(id, row.advertiseId, row.id) === null
    || !migratedTerms(row, id, type, consistentId(undefined, row.otcCoinId, row.coinId))) return null;
  // Show only the bank method present in the actual ad, never rebrand legacy Ali/WeChat accounts.
  const offer = readOffer({ ...row, fiatCurrency: 'IDR', payMode: 'BANK' }, id, 'USDT', type, row.maxTradableAmount);
  if (offer) {
    coinIds.set(offer, 1);
    migratedOffers.add(offer);
  }
  return offer;
}

export async function loadAssets(signal: AbortSignal): Promise<string[]> {
  const data = await post('/otc/coin/all', {}, signal);
  if (!Array.isArray(data)) throw unavailable();
  // Legacy catalogs can supply units but never a price or the fiat for an ad.
  const units = new Set<string>();
  for (const row of data) {
    if (record(row) && validUnit(row.unit) && (row.fiatCurrency === undefined || row.fiatCurrency === 'IDR')) units.add(row.unit);
  }
  return [...units];
}

export async function loadOffers(unit: string, side: Side, page: number, signal: AbortSignal): Promise<{ offers: Offer[]; pages: number; withheld: boolean }> {
  const type = adType(side);
  if (!validUnit(unit) || type === null || !Number.isInteger(page) || page < 1 || page > 2_147_483_647) throw unavailable();
  const data = await post('/otc/advertise/page-by-unit', { unit, advertiseType: String(type), pageNo: String(page), pageSize: String(PAGE_SIZE) }, signal);
  if (!record(data) || data.currentPage !== page) throw unavailable();
  const pages = integer(data.totalPage);
  if (pages === null) throw unavailable();
  const rows: unknown = data.context === null && (data.totalElement === 0 || page > pages) ? [] : data.context;
  if (!Array.isArray(rows) || rows.length > PAGE_SIZE || (rows.length > 0 && page > pages)) throw unavailable();
  const byId = new Map<number, Offer | null>();
  const candidates = new Set<number>();
  for (const row of rows) {
    if (!record(row)) continue;
    const id = consistentId(undefined, row.advertiseId, row.id);
    if (!id) continue;
    if (byId.has(id)) { candidates.delete(id); byId.set(id, null); continue; }
    const coinId = consistentId(undefined, row.coinId, row.otcCoinId);
    const offer = coinId === null ? null : readOffer(row, id, unit, type, row.remainAmount);
    if (offer && coinId) coinIds.set(offer, coinId);
    if (!offer && unit === 'USDT' && row.createTime === migratedTime && migratedTerms(row, id, type, coinId)) candidates.add(id);
    byId.set(id, offer);
  }
  if (candidates.size) {
    const checks = [...candidates];
    const [countries, details] = await Promise.all([
      idrCountries(signal).catch(() => new Set<string>()),
      Promise.allSettled(checks.map(id => post('/otc/order/pre', { id: String(id) }, signal))),
    ]);
    signal.throwIfAborted();
    details.forEach((result, index) => {
      const id = checks[index];
      if (result.status === 'fulfilled' && record(result.value)) byId.set(id, migratedBankOffer(result.value, id, type, countries));
    });
  }
  const offers = [...byId.values()].filter((offer): offer is Offer => offer !== null);
  return { offers, pages, withheld: offers.length !== rows.length };
}

export async function loadDetail(offer: Offer, side: Side, signal: AbortSignal): Promise<Offer & { minutes: number }> {
  const type = adType(side);
  if (type === null || !validUnit(offer.unit) || !Number.isSafeInteger(offer.id) || offer.id <= 0) throw unavailable();
  const row = await post('/otc/order/pre', { id: String(offer.id) }, signal);
  if (!record(row) || consistentId(offer.id, row.advertiseId, row.id) === null
    || consistentId(coinIds.get(offer), row.otcCoinId, row.coinId) === null) throw unavailable();
  const detail = row.fiatCurrency === undefined && migratedOffers.has(offer)
    ? migratedBankOffer(row, offer.id, type, await idrCountries(signal))
    : readOffer(row, offer.id, offer.unit, type, row.maxTradableAmount);
  const minutes = integer(row.timeLimit);
  const remaining = row.number === undefined ? detail?.available : positive(row.number);
  if (!detail || !minutes || !remaining || detail.available > remaining) throw unavailable();
  return { ...detail, minutes };
}

export function parseAmount(text: string, en: boolean): number | null {
  const value = text.trim();
  const pattern = en ? /^(?:\d+|\d{1,3}(?:,\d{3})+)$/ : /^(?:\d+|\d{1,3}(?:\.\d{3})+)$/;
  if (!pattern.test(value)) return null;
  return integer(value.replace(/[.,]/g, '')) || null;
}

export function filterOffers(offers: Offer[], amount: number | null, method: Method | ''): Offer[] {
  return offers.filter(offer => (amount === null || (amount >= offer.min && amount <= offer.max)) && (!method || offer.methods.includes(method)));
}
