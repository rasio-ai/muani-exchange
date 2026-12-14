'use client';

import { useEffect, useId, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { P2PPicker } from './picker';
import { filterOffers, loadAssets, loadDetail, loadOffers, parseAmount, type Method, type Offer, type Side } from './p2p-feed';
import '../../../components/asset-view.css';

const methods: Method[] = ['BANK', 'GOPAY'];
const methodLabel = (method: Method, en: boolean) => method === 'GOPAY' ? 'GoPay' : en ? 'Bank transfer' : 'Transfer bank';
const sideLabel = (side: Side, en: boolean) => side === 'buy' ? (en ? 'Buy' : 'Beli') : (en ? 'Sell' : 'Jual');
function numbers(en: boolean) {
  const locale = en ? 'en-US' : 'id-ID';
  return {
    count: new Intl.NumberFormat(locale).format,
    money: new Intl.NumberFormat(locale, { maximumFractionDigits: 2 }).format,
    crypto: new Intl.NumberFormat(locale, { maximumFractionDigits: 8 }).format,
  };
}

type Result<T> = { status: 'ready'; data: T } | { status: 'error' };
function request<T>(load: (signal: AbortSignal) => Promise<T>, settle: (result: Result<T>) => void) {
  const abort = new AbortController();
  const finish = (result: Result<T>) => { if (!abort.signal.aborted) settle(result); };
  load(abort.signal).then(data => finish({ status: 'ready', data }), () => finish({ status: 'error' }));
  return () => abort.abort();
}

function Merchant({ row, en, count }: { row: Offer; en: boolean; count: (value: number) => string }) {
  return <div className="p2p-trade-merchant">
    <span className="p2p-trade-avatar" aria-hidden="true"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round"><path d="M4 10h16l-2-5H6l-2 5zm1 0v9h14v-9m-9 9v-5h4v5"/></svg></span>
    <div><strong>{row.merchant}</strong>{row.transactions !== null && <small>{count(row.transactions)} {en ? (row.transactions === 1 ? 'trade' : 'trades') : 'transaksi'}</small>}</div>
  </div>;
}

function Price({ row, money, en }: { row: Offer; money: (value: number) => string; en: boolean }) {
  return <p className="p2p-trade-price"><span className="sr-only">{en ? 'Price: ' : 'Harga: '}</span><strong>{money(row.price)}</strong> <span>IDR / {row.unit}</span></p>;
}

type Detail = Awaited<ReturnType<typeof loadDetail>>;
function OfferDetails({ row, side, amount, method, en, fmt }: { row: Offer; side: Side; amount: number | null; method: Method | ''; en: boolean; fmt: ReturnType<typeof numbers> }) {
  const [attempt, setAttempt] = useState(0);
  const [response, setResponse] = useState<{ attempt: number; result: Result<Detail> }>();
  useEffect(() => request(signal => loadDetail(row, side, signal), result => setResponse({ attempt, result })), [row, side, attempt]);
  const result = response?.attempt === attempt ? response.result : undefined;
  const detail = result?.status === 'ready' ? result.data : null;
  const estimate = detail && amount !== null ? amount / detail.price : null;
  const amountFits = amount === null || (detail && estimate !== null && amount >= detail.min && amount <= detail.max && estimate >= 1e-8 && estimate <= detail.available);
  const matches = detail && amountFits && (!method || detail.methods.includes(method));
  return <>
    <p className={detail ? 'sr-only' : 'p2p-dialog-state'} role="status">{detail ? (en ? 'Offer details loaded.' : 'Rincian penawaran dimuat.')
      : result ? (en ? 'Could not confirm the latest offer details.' : 'Rincian terbaru penawaran belum dapat dikonfirmasi.')
      : (en ? 'Checking offer details…' : 'Memeriksa rincian penawaran…')}</p>
    {result?.status === 'error' && <button className="p2p-trade-link" type="button" onClick={() => setAttempt(attempt + 1)}>{en ? 'Try again' : 'Coba lagi'}</button>}
    {detail && <>
      <div className="p2p-dialog-merchant"><Merchant row={detail} en={en} count={fmt.count}/><Price row={detail} money={fmt.money} en={en}/></div>
      <dl>
        <div><dt>{en ? 'Available' : 'Tersedia'}</dt><dd>{fmt.crypto(detail.available)} {detail.unit}</dd></div>
        <div><dt>{en ? 'Limits' : 'Batas'}</dt><dd>{fmt.money(detail.min)}–{fmt.money(detail.max)} IDR</dd></div>
        <div><dt>{en ? 'Payment methods' : 'Metode pembayaran'}</dt><dd>{detail.methods.map(value => methodLabel(value, en)).join(', ')}</dd></div>
        <div><dt>{en ? 'Payment window' : 'Batas waktu bayar'}</dt><dd>{fmt.count(detail.minutes)} {en ? (detail.minutes === 1 ? 'minute' : 'minutes') : 'menit'}</dd></div>
        {matches && amount !== null && estimate !== null && <>
          <div><dt>{en ? 'Amount entered' : 'Nominal yang dimasukkan'}</dt><dd>{fmt.money(amount)} IDR</dd></div>
          <div><dt>{en ? 'Estimated quantity' : 'Perkiraan jumlah'}</dt><dd>{fmt.crypto(estimate)} {detail.unit}</dd></div>
        </>}
      </dl>
      {!matches && <p>{en ? 'The current offer no longer matches your amount or payment filter.' : 'Penawaran terbaru tidak cocok dengan nominal atau filter pembayaran Anda.'}</p>}
    </>}
  </>;
}

type Scope = { side: Side; asset: string; page: number };
type Sheet = { kind: 'filters' } | { kind: 'offer'; row: Offer; side: Side };
type FeedPage = Awaited<ReturnType<typeof loadOffers>>;

export default function P2PMarket({ en }: { en: boolean }) {
  const id = useId();
  const fmt = useMemo(() => numbers(en), [en]);
  const t = (indonesian: string, english: string) => en ? english : indonesian;
  const [scope, setScope] = useState<Scope>({ side: 'buy', asset: '', page: 1 });
  const [catalogAttempt, setCatalogAttempt] = useState(0);
  const [catalog, setCatalog] = useState<{ attempt: number; result: Result<string[]> }>();
  const [response, setResponse] = useState<{ scope: Scope; unit: string; result: Result<FeedPage> }>();
  const [method, setMethod] = useState<Method | ''>('');
  const [text, setText] = useState('');
  const [sortPrice, setSortPrice] = useState(false);
  const [sheet, setSheet] = useState<Sheet | null>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const cancel = useRef<HTMLButtonElement>(null);
  const opener = useRef<HTMLButtonElement>(null);
  const market = useRef<HTMLElement>(null);
  const list = useRef<HTMLDivElement>(null);

  useEffect(() => request(loadAssets, result => setCatalog({ attempt: catalogAttempt, result })), [catalogAttempt]);
  const inventory = catalog?.attempt === catalogAttempt ? catalog.result : undefined;
  const assets = inventory?.status === 'ready' ? inventory.data : [];
  const unit = assets.includes(scope.asset) ? scope.asset : assets.includes('USDT') ? 'USDT' : assets[0] ?? '';
  useEffect(() => {
    if (unit) return request(signal => loadOffers(unit, scope.side, scope.page, signal), result => setResponse({ scope, unit, result }));
  }, [scope, unit]);
  useLayoutEffect(() => {
    if (!sheet || !dialog.current || dialog.current.open) return;
    dialog.current.showModal();
    cancel.current?.focus();
  }, [sheet]);

  const result = response?.scope === scope && response.unit === unit ? response.result : undefined;
  const feed = result?.status === 'ready' ? result.data : null;
  const amount = parseAmount(text, en);
  const invalid = !!text.trim() && amount === null;
  const filtering = !!text.trim() || !!method;
  const offers = feed && !invalid ? filterOffers(feed.offers, amount, method) : [];
  if (sortPrice) offers.sort((a, b) => scope.side === 'buy' ? a.price - b.price : b.price - a.price);
  const featured = scope.page === 1 && !filtering && !sortPrice && offers.length > 2 ? offers.slice(0, 2) : [];
  const listed = offers.slice(featured.length);
  const unavailable = feed?.withheld && !feed.offers.length;
  const retry = inventory?.status === 'error' ? () => setCatalogAttempt(catalogAttempt + 1)
    : result?.status === 'error' || unavailable ? () => setScope({ ...scope }) : null;
  const busy = !inventory || (!!unit && !result);
  const emptyText = !inventory ? t('Memuat aset P2P…', 'Loading P2P assets…')
    : inventory.status === 'error' ? t('Aset P2P tidak dapat dimuat.', 'Could not load P2P assets.')
    : !unit ? t('Belum ada aset P2P yang tersedia.', 'No P2P assets are available.')
    : !result ? t('Memuat penawaran…', 'Loading offers…')
    : result.status === 'error' ? t('Penawaran tidak dapat dimuat.', 'Could not load offers.')
    : unavailable ? t('Belum ada penawaran Rupiah yang dapat ditampilkan.', 'No Rupiah offers can be displayed yet.')
    : invalid ? t('Periksa nominal IDR.', 'Check the IDR amount.')
    : !feed?.offers.length ? t('Tidak ada penawaran di halaman ini.', 'There are no offers on this page.')
    : t('Tidak ada penawaran yang cocok dengan filter di halaman ini.', 'No offers on this page match your filters.');
  const pages = response?.unit === unit && response.scope.side === scope.side && response.result.status === 'ready' ? response.result.data.pages : 0;
  const goToPage = (page: number) => {
    if (busy || page < 1 || (page > scope.page && (!feed || page > pages))) return;
    setScope({ ...scope, page });
    list.current?.focus({ preventScroll: true });
    list.current?.scrollIntoView({ block: 'start' });
  };
  const close = () => dialog.current?.close();
  const open = (next: Sheet, button: HTMLButtonElement) => { opener.current = button; setSheet(next); };
  const reset = () => { setText(''); setMethod(''); setSortPrice(false); };
  const paymentLabel = t('Metode pembayaran', 'Payment method');
  const allMethods = t('Semua metode', 'All payment methods');
  const filterLabel = t('Filter penawaran di halaman ini', 'Filter offers on this page');
  const resetLabel = t('Atur ulang filter', 'Reset filters');
  const readOnly = t('Hanya lihat penawaran. Halaman ini tidak membuat pesanan atau menerima pembayaran.', 'Read-only. This page does not place orders or accept payments.');
  const action = (row: Offer) => <button className="p2p-trade-action" type="button" aria-haspopup="dialog"
    aria-label={`${t('Rincian', 'Details')}: ${sideLabel(scope.side, en)} ${row.unit}, ${row.merchant}`}
    onClick={event => open({ kind: 'offer', row, side: scope.side }, event.currentTarget)}>{t('Rincian', 'Details')}</button>;

  return <section className="p2p-trade-market" id="p2p-penawaran" ref={market} tabIndex={-1} aria-label={t('Penawaran P2P', 'P2P offers')} data-side={scope.side}>
    <div className="p2p-trade-controls">
      <div className="p2p-trade-side" role="group" aria-label={t('Arah perdagangan', 'Trade side')}>
        {(['buy', 'sell'] as const).map(side => <button type="button" key={side} aria-pressed={scope.side === side} onClick={() => {
          if (scope.side !== side) setScope({ ...scope, side, page: 1 });
        }}>{sideLabel(side, en)}</button>)}
      </div>
      <div className="p2p-trade-fields">
        <P2PPicker kind="asset" className="p2p-trade-coins" label={t('Aset kripto', 'Crypto asset')}
          value={unit} options={assets.map(value => ({ value, label: value }))}
          onChange={asset => { if (asset !== unit) setScope({ ...scope, asset, page: 1 }); }}/>
        <label className="p2p-trade-amount">
          <input type="text" inputMode="numeric" autoComplete="off" aria-label={t('Nominal IDR', 'IDR amount')} aria-describedby={`${id}-${invalid ? 'amount-error' : 'scope'}`}
            aria-invalid={invalid || undefined} placeholder={t('Nominal', 'Amount')} value={text} onChange={event => setText(event.currentTarget.value)}/>
          <span><i className="p2p-idr-flag" aria-hidden="true"/>IDR</span>
        </label>
        <P2PPicker kind="payment" className="p2p-trade-payment" label={paymentLabel} describedBy={`${id}-scope`}
          value={method} options={[{ value: '' as const, label: allMethods }, ...methods.map(value => ({ value, label: methodLabel(value, en) }))]}
          onChange={setMethod}/>
      </div>
      <div className="p2p-trade-tools">
        <button className="p2p-trade-tool" type="button" aria-label={filterLabel} title={filterLabel} aria-haspopup="dialog" data-filtered={!!method || sortPrice || undefined}
          onClick={event => open({ kind: 'filters' }, event.currentTarget)}><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" aria-hidden="true"><path d="M4 6h16M7 12h10m-7 6h4"/></svg></button>
        <button className="p2p-trade-tool" type="button" aria-label={resetLabel} title={resetLabel} disabled={!text && !method && !sortPrice}
          onClick={reset}><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M4 10a8 8 0 1 1 1 6M4 4v6h6"/></svg></button>
      </div>
    </div>
    <div className="p2p-trade-meta">
      <p id={`${id}-scope`}>{t('Filter hanya berlaku pada halaman ini.', 'Filters apply only to this page.')}</p>
      <p>{readOnly}</p>
    </div>
    <p className="p2p-trade-amount-error" id={`${id}-amount-error`} role="status">{invalid && t('Masukkan nominal IDR positif, misalnya 500.000.', 'Enter a positive IDR amount, for example 500,000.')}</p>
    <p className="p2p-trade-count" role="status">{offers.length > 0 && `${t(`${fmt.count(offers.length)} penawaran di halaman ini`, `${fmt.count(offers.length)} ${offers.length === 1 ? 'offer' : 'offers'} on this page`)} · ${unit}/IDR`}</p>
    {!!feed?.withheld && !unavailable && <p className="p2p-trade-withheld">{t('Sebagian penawaran disembunyikan karena data IDR belum dapat dikonfirmasi.', 'Some offers are hidden because their IDR details could not be confirmed.')}</p>}

    {featured.length > 0 && <section className="p2p-trade-feature" aria-labelledby={`${id}-feature`}>
      <div className="p2p-feature-head"><div><h2 id={`${id}-feature`}>{t('Sorotan penawaran', 'Offer highlights')}</h2><p>{t('Dari halaman ini.', 'From this page.')}</p></div><a href="#p2p-daftar">{t('Lihat daftar', 'View list')} <span aria-hidden="true">›</span></a></div>
      <div className="p2p-feature-lane" role="region" aria-labelledby={`${id}-feature`} tabIndex={0}>{featured.map(row => <article className="p2p-feature-card" key={row.id}>
        <Merchant row={row} en={en} count={fmt.count}/>
        <Price row={row} money={fmt.money} en={en}/>
        <p className="p2p-feature-limit"><span>{t('Batas', 'Limits')}</span> {fmt.money(row.min)}–{fmt.money(row.max)} IDR</p>
        {action(row)}
      </article>)}</div>
    </section>}

    <div id="p2p-daftar" ref={list} tabIndex={-1} role="region" aria-label={`${t('Daftar penawaran, halaman', 'Offer list, page')} ${fmt.count(scope.page)}`} aria-busy={busy}>
      <div className="p2p-trade-columns" aria-hidden="true"><span>{t('Pengiklan', 'Merchant')}</span><span>{t('Harga', 'Price')}</span><span>{t('Jumlah / Batas', 'Amount / Limits')}</span><span>{paymentLabel}</span><span>{t('Rincian', 'Details')}</span></div>
      {listed.length ? <ul className="p2p-trade-offers" role="list" aria-label={t('Daftar penawaran', 'Offer list')}>
        {listed.map(row => <li key={row.id} className="p2p-trade-row">
          <Merchant row={row} en={en} count={fmt.count}/>
          <Price row={row} money={fmt.money} en={en}/>
          <dl className="p2p-trade-limits"><div><dt>{t('Tersedia', 'Available')}</dt><dd>{fmt.crypto(row.available)} {row.unit}</dd></div><div><dt>{t('Batas', 'Limits')}</dt><dd>{fmt.money(row.min)}–{fmt.money(row.max)} IDR</dd></div></dl>
          <ul className="p2p-trade-methods" role="list" aria-label={paymentLabel}>{row.methods.map(value => <li key={value} data-method={value}>{methodLabel(value, en)}</li>)}</ul>
          {action(row)}
        </li>)}
      </ul> : <div className="p2p-trade-empty">
        <svg width="40" height="40" viewBox="0 0 44 44" fill="none" stroke="currentColor" strokeWidth="1.5" aria-hidden="true"><path d="M6 19l6-8h20l6 8v14H6zm0 0h11l2 4h6l2-4h11M17 6h10"/></svg>
        <p role="status">{emptyText}</p>
        {unavailable && unit !== 'USDT' && assets.includes('USDT')
          ? <button className="p2p-trade-link" type="button" onClick={() => setScope({ ...scope, asset: 'USDT', page: 1 })}>{t('Lihat penawaran USDT', 'View USDT offers')}</button>
          : retry && <button className="p2p-trade-link" type="button" onClick={retry}>{t('Coba lagi', 'Try again')}</button>}
      </div>}
    </div>
    {(pages > 1 || scope.page > 1) && <nav className="p2p-trade-pager" aria-label={t('Halaman penawaran', 'Offer pages')}>
      <button type="button" disabled={busy || scope.page <= 1} onClick={() => goToPage(scope.page - 1)}><span aria-hidden="true">‹</span> {t('Sebelumnya', 'Previous')}</button>
      <span aria-current="page">{t('Halaman', 'Page')} {fmt.count(scope.page)}</span>
      <button type="button" disabled={busy || !feed || scope.page >= pages} onClick={() => goToPage(scope.page + 1)}>{t('Berikutnya', 'Next')} <span aria-hidden="true">›</span></button>
    </nav>}

    <dialog className="asset-transfer-review p2p-trade-dialog" ref={dialog} aria-labelledby={`${id}-dialog`} closedby="any" onClose={() => {
      if (dialog.current?.open) return;
      setSheet(null);
      (opener.current?.isConnected ? opener.current : market.current)?.focus({ preventScroll: true });
    }}>
      {sheet && <>
        <h2 id={`${id}-dialog`}>{sheet.kind === 'offer' ? `${t('Rincian', 'Offer details:')} ${sideLabel(sheet.side, en)} ${sheet.row.unit}` : t('Filter penawaran', 'Filter offers')}</h2>
        {sheet.kind === 'offer' ? <>
          <OfferDetails row={sheet.row} side={sheet.side} amount={amount} method={method} en={en} fmt={fmt}/>
          <p className="p2p-dialog-note">{readOnly}</p>
        </> : <>
          <fieldset className="p2p-filter-options"><legend>{paymentLabel}</legend>{(['', ...methods] as const).map(value => <label key={value}>
            <input type="radio" name={`${id}-payment`} checked={method === value} onChange={() => setMethod(value)}/>{value ? methodLabel(value, en) : allMethods}
          </label>)}</fieldset>
          <label className="p2p-filter-sort"><input type="checkbox" checked={sortPrice} onChange={event => setSortPrice(event.currentTarget.checked)}/>
            {scope.side === 'buy' ? t('Harga terendah dulu', 'Lowest price first') : t('Harga tertinggi dulu', 'Highest price first')}
          </label>
        </>}
        <div className="asset-actions justify-end">
          <button ref={cancel} className={`asset-action${sheet.kind === 'filters' ? ' asset-action-primary' : ''}`} type="button" onClick={close}>{sheet.kind === 'offer' ? t('Tutup rincian', 'Close details') : t('Lihat hasil', 'Show results')}</button>
        </div>
      </>}
    </dialog>
  </section>;
}
