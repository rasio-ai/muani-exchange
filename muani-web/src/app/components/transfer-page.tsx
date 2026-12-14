"use client";

import { useEffect, useId, useLayoutEffect, useRef, useState } from "react";
import { accountApi, freshFuturesUsdtAccount, futuresUsdtAmount, guardAccountSession, legacyFuturesWallets, pooledFuturesSymbols, sharedTransferFits, sharedTransferMaximum, validTransferAmount, type FuturesWallet, type Wallet } from "../../lib/api";
import { AssetCoin, BalanceVisibility, HiddenValue, useBalanceVisibility } from "./asset-ui";
import { TransferRecords } from "./funding-history";
import { LocalizedLink, useLocale } from "./locale";
import { useFuturesUsdt } from "./use-futures-usdt";
import "./funding-picker.css";

const labels = { SPOT: "Spot", SWAP: "Futures USDT-M" };
const accountOptions = Object.entries(labels);
type Account = keyof typeof labels;
type Review = { from: Account; walletId?: number; target: string; amount: string; sameSession: () => boolean };
const opposite = (from: Account): Account => from === "SPOT" ? "SWAP" : "SPOT";
const decimal = (value: unknown) => typeof value === "number" || typeof value === "string" && /^\d+(?:\.\d+)?(?:e[+-]?\d+)?$/i.test(value) ? Number(value) : NaN;
const balanceOk = (row: Pick<Wallet, "balance" | "frozenBalance">) => [row.balance, row.frozenBalance].every(value => Number.isFinite(decimal(value)) && decimal(value) >= 0);

export default function TransferPage({ fromFutures }: { fromFutures: boolean }) {
  const en = useLocale() === "en";
  const id = useId();
  const { hidden, toggle } = useBalanceVisibility();
  const [revision, reload] = useState(0);
  const usdt = useFuturesUsdt(revision);
  const [snapshot, setSnapshot] = useState<{ revision: number; sameSession: () => boolean; spot: Wallet[] | null; futures: FuturesWallet[] | null }>();
  const current = snapshot?.revision === revision && snapshot.sameSession() ? snapshot : undefined;
  const [from, setFrom] = useState<Account>(fromFutures ? "SWAP" : "SPOT");
  const [target, setTarget] = useState<number | "shared">();
  const [amount, setAmount] = useState("");
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [ledger, refreshLedger] = useState(0);
  const [review, setReview] = useState<Review>();
  const sending = useRef(false);
  const dialog = useRef<HTMLDialogElement>(null);
  const submit = useRef<HTMLButtonElement>(null);
  const cancel = useRef<HTMLButtonElement>(null);
  useLayoutEffect(() => {
    if (!review?.sameSession() || !dialog.current || dialog.current.open) return;
    dialog.current.showModal();
    cancel.current?.focus();
  }, [review]);

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12_000)]);
    const sameSession = guardAccountSession();
    function sync() {
      if (sameSession() || controller.signal.aborted) return;
      controller.abort();
      dialog.current?.close();
      setSnapshot(undefined); setReview(undefined); setTarget(undefined); setAmount(""); setNote("");
      reload(value => value + 1);
    }
    window.addEventListener("muani-session", sync);
    window.addEventListener("storage", sync);
    Promise.all([
      accountApi<Wallet[]>("wallets", undefined, signal).then(rows => Array.isArray(rows) && rows.every(row => row && typeof row.unit === "string" && balanceOk(row)) ? rows : null).catch(() => null),
      accountApi<FuturesWallet[]>("futures-wallets", undefined, signal).then(rows => Array.isArray(rows) && rows.every(row => row && Number.isSafeInteger(row.id) && row.id > 0 && typeof row.symbol === "string" && balanceOk(row)) ? rows : null).catch(() => null),
    ]).then(([spot, futures]) => { if (!controller.signal.aborted && sameSession()) setSnapshot({ revision, sameSession, spot, futures }); });
    return () => { controller.abort(); window.removeEventListener("muani-session", sync); window.removeEventListener("storage", sync); };
  }, [revision]);

  useEffect(() => {
    setFrom(fromFutures ? "SWAP" : "SPOT");
    setAmount(""); setNote("");
    dialog.current?.close();
  }, [fromFutures]);

  const to = opposite(from);
  const wallets = current?.futures ? legacyFuturesWallets(current.futures, usdt) : [];
  const shared = usdt?.enabled === true;
  const sharedSelected = shared && (target === undefined || target === "shared");
  const wallet = wallets.find(row => row.id === target) ?? (target === undefined && usdt?.enabled === false ? wallets[0] : undefined);
  const defaultTarget = shared ? "shared" : wallet?.id;
  // Pin the initial target across refreshes. Never redirect an entered amount to a different wallet.
  useEffect(() => { if (defaultTarget !== undefined) setTarget(value => value ?? defaultTarget); }, [defaultTarget]);
  const refreshing = !current || usdt === undefined;
  const source = from === "SPOT" ? current?.spot?.find(row => row.unit === "USDT")?.balance
    : sharedSelected ? futuresUsdtAmount(usdt, "available") : wallet?.balance;
  const ready = !refreshing && current?.spot != null && usdt !== null && source != null &&
    (sharedSelected ? freshFuturesUsdtAccount(usdt) : !!wallet);
  const sourceText = source == null ? "" : String(source);
  const exact = /^\d+(?:\.\d+)?$/.test(sourceText) ? sourceText : null;
  const max = sharedTransferMaximum(exact);
  const value = amount.trim().replace(",", ".");
  const fits = (n: string) => validTransferAmount(n) && (exact !== null ? sharedTransferFits(n, exact) : Number(n) <= decimal(source));
  const targetLabel = sharedSelected ? (en ? "Shared Futures USDT" : "Futures USDT bersama") : wallet?.symbol ?? "—";
  const validAmount = ready && fits(value);
  const amountError = value && ready && !validAmount ? validTransferAmount(value)
    ? (en ? "Amount exceeds available balance." : "Jumlah melebihi saldo tersedia.")
    : (en ? "Enter a positive amount with up to 8 decimals." : "Masukkan jumlah positif, maksimal 8 desimal.") : "";

  function changeFrom(next: Account) {
    setFrom(next); setAmount(""); setNote("");
  }

  function openReview() {
    if (sending.current || !current?.sameSession() || !ready || !fits(value) || dialog.current?.open) return;
    setReview({ from, walletId: wallet?.id, amount: value, target: targetLabel, sameSession: current.sameSession });
  }

  async function confirm() {
    if (!dialog.current?.open || !review || sending.current || !review.sameSession()) return;
    if (!ready || !fits(review.amount) || review.from !== from || review.walletId !== wallet?.id || review.target !== targetLabel) {
      dialog.current.close();
      setNote(en ? "Available funds or account changed. Review the transfer again." : "Saldo tersedia atau akun berubah. Tinjau transfer lagi.");
      return;
    }
    sending.current = true;
    setBusy(true);
    setNote("");
    dialog.current.close();
    try {
      await accountApi("transfer", { from: review.from, walletId: review.walletId, amount: review.amount });
      if (!review.sameSession()) return;
      setAmount("");
      setNote(en ? "Transfer completed." : "Transfer selesai.");
      refreshLedger(value => value + 1);
    } catch (failure) {
      if (!review.sameSession()) return;
      const reason = failure instanceof Error ? failure.message : "";
      setNote(reason === "rejected" ? (en ? "Transfer rejected. Check available balance." : "Transfer ditolak. Periksa saldo tersedia.")
        : (en ? "Transfer status unknown. Check balances and history before retrying." : "Status transfer belum diketahui. Cek saldo dan riwayat sebelum mencoba lagi."));
    } finally {
      sending.current = false;
      setBusy(false);
      if (review.sameSession()) reload(value => value + 1);
    }
  }

  const history = "/pro/id/history/funding/depositwithdraw";
  const closeReview = () => {
    if (dialog.current?.open) return;
    setReview(undefined);
    if (!sending.current) submit.current?.focus({ preventScroll: true });
  };
  return <main className="asset-transfer">
    <nav className="asset-crumb" aria-label={en ? "Breadcrumb" : "Jejak navigasi"}>
      <LocalizedLink href="/pro/id/dashboard">Muani</LocalizedLink><span aria-hidden="true">/</span>
      <LocalizedLink href={`/pro/id/wallet${fromFutures ? "?asset=futures" : ""}`}>{en ? "Assets" : "Aset"}</LocalizedLink><span aria-hidden="true">/</span><span aria-current="page">Transfer</span>
    </nav>
    <h1 className="asset-transfer-title">Transfer</h1>
    <form className="asset-transfer-form" onSubmit={event => { event.preventDefault(); openReview(); }}>
      <fieldset disabled={busy || refreshing || (!shared && !wallets.length)}>
        <legend>{en ? "Select accounts" : "Pilih akun"}</legend>
        <div className="asset-transfer-accounts">
          <div>
            <label>{en ? "From" : "Dari"}<select className="funding-picker" value={from} onChange={event => changeFrom(event.currentTarget.value === "SWAP" ? "SWAP" : "SPOT")}>
              {accountOptions.map(([key, name]) => <option key={key} value={key}>{name}</option>)}
            </select></label>
            <label>{en ? "To" : "Ke"}<select className="funding-picker" value={to} onChange={event => changeFrom(event.currentTarget.value === "SPOT" ? "SWAP" : "SPOT")}>
              {accountOptions.map(([key, name]) => <option key={key} value={key}>{name}</option>)}
            </select></label>
          </div>
          <button type="button" className="asset-transfer-swap" aria-label={en ? "Swap transfer direction" : "Balik arah transfer"} onClick={() => changeFrom(to)}>
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M8 20V4m-4 4 4-4 4 4m4-4v16m-4-4 4 4 4-4"/></svg>
          </button>
        </div>
        {(!shared || wallets.length > 0) && <label className="asset-transfer-field">{shared ? (en ? "Futures wallet" : "Dompet Futures") : (en ? "Futures contract" : "Kontrak Futures")}
          <select className="funding-picker" value={sharedSelected ? "shared" : wallet?.id ?? ""} onChange={event => { setTarget(event.currentTarget.value === "shared" ? "shared" : Number(event.currentTarget.value)); setAmount(""); setNote(""); }}>
            {!sharedSelected && !wallet && <option value="" disabled>—</option>}
            {shared && <option value="shared">{en ? "Shared Futures USDT" : "Futures USDT bersama"}</option>}
            {wallets.map(row => <option key={row.id} value={row.id}>{row.symbol}</option>)}
          </select>
        </label>}
        <div className="asset-transfer-field">
          <p>{en ? "Asset" : "Koin"}</p>
          <p className="asset-transfer-coin"><AssetCoin unit="USDT" /><strong>USDT</strong></p>
        </div>
        <div className="asset-transfer-field">
          <label htmlFor={`${id}-amount`}>{en ? "Transfer amount" : "Jumlah transfer"}</label>
          <div className="asset-transfer-amount" data-invalid={!!amountError}>
            <input id={`${id}-amount`} type="text" inputMode="decimal" autoComplete="off" required maxLength={19} value={amount}
              aria-invalid={amountError ? true : undefined} aria-describedby={`${id}-available${amountError ? ` ${id}-amount-error` : ""}`}
              placeholder={en ? "Enter amount" : "Masukkan jumlah"} onChange={event => { setAmount(event.currentTarget.value); setNote(""); }} />
            <span className="asset-transfer-unit">USDT</span>
            <button type="button" disabled={hidden || !ready || !(Number(max) > 0)} onClick={() => { setAmount(max); setNote(""); }}>MAX</button>
          </div>
          <div className="asset-transfer-available" id={`${id}-available`}>
            <span>{en ? "Available" : "Tersedia"}</span>
            <output>{hidden ? <HiddenValue en={en} /> : source ?? "—"} USDT</output>
          </div>
          {amountError && <p id={`${id}-amount-error`} className="asset-transfer-amount-error" role="status">{amountError}</p>}
        </div>
        <div className="asset-transfer-note">{sharedSelected ? (en ? "One balance for" : "Satu saldo untuk") + ` ${pooledFuturesSymbols.join(", ")}.`
          : usdt?.enabled === false ? (en ? "Transfers use the selected Futures contract wallet only." : "Transfer hanya berlaku untuk dompet kontrak Futures yang dipilih.") : null}{" "}
          {en ? "Locked funds cannot be transferred." : "Dana terkunci tidak bisa ditransfer."}</div>
        <button ref={submit} type="submit" className="asset-action asset-action-primary asset-transfer-confirm" disabled={!validAmount}>{en ? "Review transfer" : "Tinjau transfer"}</button>
      </fieldset>
      <div className="mt-3 flex flex-wrap items-center gap-2 text-sm text-muted-foreground">
        <p role="status">{busy ? (en ? "Transferring…" : "Mentransfer…") : note || (refreshing ? (en ? "Loading balances…" : "Memuat saldo…")
          : !ready ? (en ? "Transfer balance unavailable." : "Saldo transfer belum tersedia.") : "")}</p>
        {!ready && !refreshing && !busy && <button type="button" className="min-h-11 underline" onClick={() => reload(value => value + 1)}>{en ? "Refresh balances" : "Muat ulang saldo"}</button>}
      </div>
    </form>
    <section className="asset-transfer-history" aria-label={en ? "Transfer history" : "Riwayat transfer"}>
      <div className="asset-transfer-history-head">
        <h2>{en ? "Transfer history" : "Riwayat transfer"}</h2>
        <BalanceVisibility hidden={hidden} toggle={toggle} />
        <LocalizedLink href={history} className="text-primary hover:underline">{en ? "Full history" : "Riwayat lengkap"}</LocalizedLink>
      </div>
      {hidden ? <p className="asset-empty">{en ? "History hidden." : "Riwayat disembunyikan."}</p> : current && <TransferRecords key={ledger} title={false} />}
    </section>
    <dialog ref={dialog} className="asset-transfer-review" aria-labelledby={`${id}-review`} onClose={closeReview}>
      <h2 id={`${id}-review`}>{en ? "Confirm transfer" : "Konfirmasi transfer"}</h2>
      {review?.sameSession() && <dl className="tabular-nums">
        <div><dt>{en ? "From" : "Dari"}</dt><dd>{labels[review.from]}</dd></div>
        <div><dt>{en ? "To" : "Ke"}</dt><dd>{labels[opposite(review.from)]}</dd></div>
        <div><dt>{en ? "Futures wallet" : "Dompet Futures"}</dt><dd>{review.target}</dd></div>
        <div><dt>{en ? "Amount" : "Jumlah"}</dt><dd>{review.amount} USDT</dd></div>
      </dl>}
      <div className="asset-actions justify-end">
        <button ref={cancel} type="button" className="asset-action" onClick={() => dialog.current?.close()}>{en ? "Cancel" : "Batalkan"}</button>
        <button type="button" className="asset-action asset-action-primary" disabled={busy || !review?.sameSession()} onClick={() => void confirm()}>{en ? "Confirm" : "Konfirmasi"}</button>
      </div>
    </dialog>
  </main>;
}
