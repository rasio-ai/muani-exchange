'use client';

import Link from 'next/link';
import { useEffect, useId, useMemo, useRef, useState, type FormEvent } from 'react';
import { marketIcon } from '../../../../lib/market-icon';
import { assets, convertAmount, loadQuote, parseAmount, type Asset, type Mode, type Quote } from './quote-feed';
import '../../../components/asset-view.css';

export type Locale = 'id' | 'en';
const copies = {
  id: {
    title: 'Beli dan jual kripto dalam rupiah', intro: 'Perkirakan jumlah rupiah dan kripto yang Anda bayar atau terima berdasarkan harga pasar.',
    browse: 'Lihat penawaran P2P', pair: 'Mata uang dan aset', buy: 'Beli', sell: 'Jual',
    form: 'Kalkulator beli dan jual kripto', mode: 'Arah konversi', pay: 'Bayar', receive: 'Terima', asset: 'Pilih aset kripto', fiat: 'Pilih mata uang', amount: 'Jumlah',
    search: 'Cari', noMatch: 'Tidak ada hasil.',
    loading: 'Memuat harga pasar…', unavailable: 'Harga pasar terkini belum tersedia.', error: 'Harga pasar tidak dapat dimuat.',
    refresh: 'Perbarui', empty: 'Masukkan jumlah.',
    invalidIdr: 'Masukkan nominal rupiah bulat dan positif, misalnya 100.000.',
    invalidCrypto: 'Masukkan jumlah kripto positif dengan maksimal 8 desimal.',
    invalidResult: 'Hasil konversi di luar rentang tampilan.',
    review: 'Lihat estimasi', summary: 'Ringkasan estimasi', close: 'Tutup', rate: 'Kurs acuan', fxTime: 'Kurs IDR diperbarui', spotTime: 'Waktu transaksi spot',
    note: 'Hanya estimasi harga pasar. Tidak ada pesanan atau pembayaran.',
  },
  en: {
    title: 'Buy and sell crypto in rupiah', intro: 'Use market prices to estimate how much rupiah or crypto you would pay or receive.',
    browse: 'Browse P2P offers', pair: 'Currency and assets', buy: 'Buy', sell: 'Sell',
    form: 'Crypto buy and sell calculator', mode: 'Conversion direction', pay: 'Pay', receive: 'Receive', asset: 'Select crypto asset', fiat: 'Select currency', amount: 'Amount',
    search: 'Search', noMatch: 'No results.',
    loading: 'Loading market prices…', unavailable: 'No current market quote is available.', error: 'Market prices could not be loaded.',
    refresh: 'Refresh', empty: 'Enter an amount.',
    invalidIdr: 'Enter a positive, whole rupiah amount, such as 100,000.',
    invalidCrypto: 'Enter a positive crypto amount with up to 8 decimal places.',
    invalidResult: 'The converted amount is outside the display range.',
    review: 'View estimate', summary: 'Estimate summary', close: 'Close', rate: 'Reference rate', fxTime: 'IDR rate updated', spotTime: 'Spot trade time',
    note: 'Market estimate only. No order or payment is made.',
  },
};
const fields = ['pay', 'receive'] as const;
const modes = ['buy', 'sell'] as const;
const units = ['IDR', ...assets] as const;
type Unit = typeof units[number];

function CurrencyMark({ unit }: { unit: Unit }) {
  return unit === 'IDR' ? <span className="buy-crypto-mark" data-unit="IDR" aria-hidden="true"/> :
    <img className="buy-crypto-mark" src={marketIcon(unit)} alt="" width={24} height={24}/>;
}

type Request = { asset: Asset };
type Result = { request: Request; quote: Quote | null; error: boolean };
function useQuote() {
  const [request, setRequest] = useState<Request>({ asset: 'USDT' });
  const [result, setResult] = useState<Result>();
  useEffect(() => {
    const controller = new AbortController();
    let poll: ReturnType<typeof setTimeout>, expiry: ReturnType<typeof setTimeout>;
    async function refresh() {
      let quote: Quote | null = null, error = false;
      try { quote = await loadQuote(request.asset, controller.signal); } catch { error = true; }
      if (controller.signal.aborted) return;
      if (quote && quote.expiresAt <= Date.now()) quote = null;
      clearTimeout(expiry);
      const next = { request, quote, error };
      setResult(next);
      if (quote) expiry = setTimeout(() => {
        setResult(previous => previous === next ? { ...next, quote: null } : previous);
      }, Math.max(0, quote.expiresAt - Date.now()));
      poll = setTimeout(refresh, request.asset === 'BTC' ? 5_000 : 20_000);
    }
    void refresh();
    return () => { controller.abort(); clearTimeout(poll); clearTimeout(expiry); };
  }, [request]);
  const current = result?.request === request ? result : undefined;
  return { asset: request.asset, current, refresh: (asset = request.asset) => setRequest({ asset }) };
}

export default function QuoteForm({ locale }: { locale: Locale }) {
  const t = copies[locale];
  const en = locale === 'en';
  const id = useId();
  const p2p = `/pro/${locale}/p2p-trade`;
  const format = useMemo(() => {
    const tag = en ? 'en-US' : 'id-ID';
    return {
      idr: new Intl.NumberFormat(tag, { maximumFractionDigits: 0 }).format,
      crypto: new Intl.NumberFormat(tag, { maximumFractionDigits: 8, useGrouping: false }).format,
      rate: new Intl.NumberFormat(tag, { maximumFractionDigits: 2 }).format,
      time: new Intl.DateTimeFormat(tag, { timeStyle: 'medium', timeZone: 'Asia/Jakarta', hourCycle: 'h23' }).format,
    };
  }, [en]);
  const { asset, current, refresh } = useQuote();
  const [mode, setMode] = useState<Mode>('buy');
  const [entry, setEntry] = useState({ fiat: true, text: '' });
  const [checked, setChecked] = useState(false);
  const [picker, setPicker] = useState<(typeof fields)[number] | null>(null);
  const [search, setSearch] = useState('');
  const pay = useRef<HTMLInputElement>(null), receive = useRef<HTMLInputElement>(null);
  const dialog = useRef<HTMLDialogElement>(null), pickerDialog = useRef<HTMLDialogElement>(null);
  const pickerTrigger = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    const modal = pickerDialog.current;
    if (!picker || !modal || modal.open) return;
    modal.showModal();
    if (matchMedia('(min-width: 741px) and (pointer: fine)').matches) modal.querySelector('input')?.focus({ preventScroll: true });
  }, [picker]);

  const quote = current?.quote && current.quote.expiresAt > Date.now() ? current.quote : null;
  const status = !current ? t.loading : current.error ? t.error : t.unavailable;
  const rateLabel = quote ? `1 ${asset} ≈ ${format.rate(quote[mode])} IDR` : '';
  const amount = parseAmount(entry.text, entry.fiat, en);
  const converted = amount !== null && quote ? convertAmount(amount, quote[mode], entry.fiat) : null;
  let amountError = '';
  if (checked && amount === null) amountError = !entry.text.trim() ? t.empty : entry.fiat ? t.invalidIdr : t.invalidCrypto;
  else if (checked && quote && converted === null) amountError = t.invalidResult;
  const fiatPay = mode === 'buy';
  const fiatPicker = picker !== null && fiatPay === (picker === 'pay');
  const names = { IDR: en ? 'Indonesian rupiah' : 'Rupiah Indonesia', BTC: 'Bitcoin', USDT: 'Tether' };
  const choices = (fiatPicker ? ['IDR'] as const : assets).filter(unit => `${unit} ${names[unit]}`.toLowerCase().includes(search.trim().toLowerCase()));

  function display(value: number, fiat: boolean) {
    const minimum = fiat ? 1 : 1e-8;
    const fmt = fiat ? format.idr : format.crypto;
    return value < minimum ? `<${fmt(minimum)}` : fmt(value);
  }

  function review(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!quote || quote.expiresAt <= Date.now()) return;
    if (amount === null || converted === null) {
      setChecked(true);
      (entry.fiat === fiatPay ? pay : receive).current?.focus();
      return;
    }
    dialog.current?.showModal();
  }

  return <section className="buy-crypto-wrap buy-crypto-hero" aria-labelledby="buy-crypto-title">
    <div className="buy-crypto-intro">
      <h1 id="buy-crypto-title">{t.title}</h1>
      <p>{t.intro}</p>
      <ul className="buy-crypto-units" role="list" aria-label={t.pair}>{units.map(unit => <li key={unit}><CurrencyMark unit={unit}/>{unit}</li>)}</ul>
      <Link className="buy-crypto-browse" href={p2p}>{t.browse}<span aria-hidden="true">›</span></Link>
    </div>
    <form className="buy-crypto-quote" data-mode={mode} noValidate aria-label={t.form} onSubmit={review}>
      <div className="buy-crypto-modes" role="group" aria-label={t.mode}>
        {modes.map(next => <button type="button" key={next} aria-pressed={next === mode} onClick={() => {
          if (next === mode) return;
          setMode(next);
          setChecked(false);
          if (!entry.text.trim()) setEntry({ fiat: next === 'buy', text: '' });
        }}>{t[next]}</button>)}
      </div>
      <div className="buy-crypto-content">
        <div className="buy-crypto-fields">
          {fields.map(field => {
            const fiat = fiatPay === (field === 'pay');
            const editing = entry.fiat === fiat;
            const derived = !editing && converted !== null ? display(converted, fiat) : '';
            const threshold = derived.startsWith('<');
            const invalid = editing && Boolean(amountError);
            const unit = fiat ? 'IDR' : asset;
            return <div className="buy-crypto-field" data-field={field} key={field}>
              <div>
                <label htmlFor={`${id}-${field}`}>{t[field]} <span className="sr-only">{fiat ? 'IDR' : asset}</span></label>
                <input id={`${id}-${field}`} ref={field === 'pay' ? pay : receive} type="text" inputMode={fiat ? 'numeric' : 'decimal'}
                  value={editing ? entry.text : threshold ? '' : derived} placeholder={threshold ? derived : t.amount} maxLength={32} autoComplete="off"
                  aria-invalid={invalid || undefined} aria-describedby={invalid ? `${id}-error` : threshold ? `${id}-${field}-estimate` : undefined}
                  onChange={event => { setChecked(false); setEntry({ fiat, text: event.currentTarget.value }); }}/>
                {threshold && <output className="sr-only" id={`${id}-${field}-estimate`}>{derived} {fiat ? 'IDR' : asset}</output>}
              </div>
              <button type="button" className="buy-crypto-unit buy-crypto-choice" aria-label={`${fiat ? t.fiat : t.asset}: ${unit}`} aria-haspopup="dialog" aria-controls={`${id}-picker`} aria-expanded={picker === field}
                onClick={event => { pickerTrigger.current = event.currentTarget; setSearch(''); setPicker(field); }}>
                <CurrencyMark unit={unit}/>{unit}<span className="buy-crypto-chevron" aria-hidden="true" />
              </button>
            </div>;
          })}
        </div>
        <div className="buy-crypto-rate">
          {amountError ? <p id={`${id}-error`} role="alert">{amountError}</p> : <p role={quote ? undefined : 'status'}>{quote ? rateLabel : status}</p>}
          <button type="button" className="buy-crypto-refresh" aria-disabled={!current} onClick={() => { if (current) refresh(); }}>{t.refresh}</button>
        </div>
        <button type="submit" className="buy-crypto-review" aria-haspopup="dialog" aria-disabled={!quote}>{t.review}</button>
        <p className="buy-crypto-note">{t.note}</p>
      </div>
    </form>
    <dialog className="asset-transfer-review buy-crypto-dialog buy-crypto-picker" ref={pickerDialog} id={`${id}-picker`} data-picker-field={picker ?? undefined} closedby="any" aria-labelledby={`${id}-picker-title`}
      onClose={() => { setPicker(null); pickerTrigger.current?.focus({ preventScroll: true }); }}>
      <div className="buy-crypto-dialog-head"><h2 id={`${id}-picker-title`}>{fiatPicker ? t.fiat : t.asset}</h2><button type="button" className="buy-crypto-dismiss" aria-label={t.close} onClick={() => pickerDialog.current?.close()}>×</button></div>
      <label className="buy-crypto-search"><svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6"><circle cx="10.5" cy="10.5" r="6.5"/><path d="m15.5 15.5 4 4"/></svg>
        <input type="search" aria-label={t.search} placeholder={t.search} value={search} maxLength={48} autoComplete="off" onChange={event => setSearch(event.currentTarget.value)} />
      </label>
      <div className="buy-crypto-options" role="group" aria-label={fiatPicker ? t.fiat : t.asset}>{choices.map(unit => {
        const selected = unit === 'IDR' || unit === asset;
        return <button key={unit} type="button" aria-pressed={selected} onClick={() => { if (unit !== 'IDR' && unit !== asset) { setChecked(false); refresh(unit); } pickerDialog.current?.close(); }}>
          <CurrencyMark unit={unit}/><span><strong>{unit}</strong><small>{names[unit]}</small></span>{selected && <span className="buy-crypto-check" aria-hidden="true">✓</span>}
        </button>;
      })}</div>
      {!choices.length && <p className="buy-crypto-picker-empty" role="status">{t.noMatch}</p>}
    </dialog>
    <dialog className="asset-transfer-review buy-crypto-dialog buy-crypto-summary" ref={dialog} closedby="any" aria-labelledby={`${id}-summary`} aria-describedby={`${id}-note`}>
      <div className="buy-crypto-dialog-head"><h2 id={`${id}-summary`}>{t.summary}</h2><button type="button" className="buy-crypto-dismiss" aria-label={t.close} onClick={() => dialog.current?.close()}>×</button></div>
      <p id={`${id}-note`} className="buy-crypto-note">{t.note}</p>
      {quote && amount !== null && converted !== null ? <>
      <div className="buy-crypto-estimate-total"><span>{t.receive}</span><strong>{display(entry.fiat === fiatPay ? converted : amount, !fiatPay)} {fiatPay ? asset : 'IDR'}</strong></div>
      <dl>
        <div><dt>{t.mode}</dt><dd>{t[mode]}</dd></div>
        <div><dt>{t.pay}</dt><dd>{display(entry.fiat === fiatPay ? amount : converted, fiatPay)} {fiatPay ? 'IDR' : asset}</dd></div>
        <div><dt>{t.rate}</dt><dd>{rateLabel}</dd></div>
        <div><dt>{t.fxTime}</dt><dd><time dateTime={new Date(quote.fxTime).toISOString()}>{format.time(quote.fxTime)} UTC+7</time></dd></div>
        {quote.spotTime && <div><dt>{t.spotTime}</dt><dd><time dateTime={new Date(quote.spotTime).toISOString()}>{format.time(quote.spotTime)} UTC+7</time></dd></div>}
      </dl></> : <p className="buy-crypto-summary-status" role="status">{status}</p>}
      <div className="asset-actions">
        <button type="button" className="asset-action" onClick={() => dialog.current?.close()}>{t.close}</button>
        <Link className="asset-action asset-action-primary" href={p2p}>{t.browse}</Link>
      </div>
    </dialog>
  </section>;
}
