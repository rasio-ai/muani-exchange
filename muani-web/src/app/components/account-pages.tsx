"use client";

import { Suspense, useEffect, useState } from "react";
import { useRouter, useSearchParams } from "next/navigation";
import { accountApi, guardAccountSession } from "../../lib/api";
import { LocalizedLink, LocalizedTitle, useLocale } from "./locale";
import { AssetSidebar } from "./asset-ui";
import Wallet from "./wallet-balances";
import TransferPage from "./transfer-page";
import "./asset-view.css";
import { FuturesHistory } from "./futures-account";
import TradeActivity from "./trade-activity";
import AccountOverview from "./account-overview";
import FundingHistory from "./funding-history";
import AccountReferral from "./account-referral";

type View = "dashboard" | "wallet" | "transfer" | "spot" | "futures" | "funding" | "account" | "referral";
type Profile = { id: number; username: string };
type Security = { loginVerified?: number; fundsVerified?: number; googleStatus?: number; realAuditing?: number };

export default function AccountPages({ page }: { page: View }) {
  return <Suspense fallback={<p className="p-6 text-sm text-muted-foreground" role="status">Memuat akun…</p>}><AccountScreen page={page} /></Suspense>;
}

function AccountScreen({ page }: { page: View }) {
  const locale = useLocale();
  const en = locale === "en";
  const router = useRouter();
  const search = useSearchParams();
  const tab = search.get("tab");
  const futuresView = search.get("asset") === "futures";
  const [snapshot, setSnapshot] = useState<{ profile: Profile; sameSession: () => boolean }>();
  const profile = snapshot?.sameSession() ? snapshot.profile : undefined;
  const [error, setError] = useState(false);
  const [revision, refresh] = useState(0);
  const [busy, setBusy] = useState(false);
  const login = `/pro/${locale}/login`;

  useEffect(() => {
    if (page !== "wallet") return;
    const forward = () => {
      if (location.hash === "#transfer") router.replace(`/pro/${locale}/asset/transfer${futuresView ? "?from=futures" : ""}`);
    };
    forward();
    window.addEventListener("hashchange", forward);
    return () => window.removeEventListener("hashchange", forward);
  }, [page, locale, futuresView, router]);

  useEffect(() => {
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12000)]);
    const sameSession = guardAccountSession();
    const current = () => !controller.signal.aborted && sameSession();
    function sync() {
      if (current() || controller.signal.aborted) return;
      controller.abort();
      setSnapshot(undefined);
      setError(false);
      refresh(value => value + 1);
    }
    window.addEventListener("muani-session", sync);
    window.addEventListener("storage", sync);
    accountApi<Profile>("profile", undefined, signal).then(data => {
      if (!Number.isSafeInteger(data?.id) || data.id <= 0) throw new Error("profile");
      if (current()) { setSnapshot({ profile: { id: data.id, username: typeof data.username === "string" ? data.username : "" }, sameSession }); setError(false); }
    }).catch(failure => {
      if (!current()) return;
      setSnapshot(undefined);
      if (failure instanceof Error && failure.message === "session") router.replace(login);
      else setError(true);
    });
    return () => {
      controller.abort();
      window.removeEventListener("muani-session", sync);
      window.removeEventListener("storage", sync);
    };
  }, [page, revision, login, router]);

  async function logout() {
    if (busy) return;
    setBusy(true);
    try { await accountApi("logout", {}); }
    catch { /* local session is cleared even if the gateway is unavailable */ }
    finally { setBusy(false); }
    setSnapshot(undefined);
    router.replace(login);
  }

  const state = error ? <p className="mt-4 text-color-004" role="alert">{en ? "Account unavailable." : "Data akun belum tersedia."}{" "}<button type="button" className="underline" onClick={() => refresh(value => value + 1)}>{en ? "Retry" : "Coba lagi"}</button></p>
    : !profile ? <p className="mt-4 text-muted-foreground" role="status">{en ? "Loading account…" : "Memuat akun…"}</p> : null;

  if (page === "transfer") return <>
    <LocalizedTitle text="Transfer | Muani Exchange" />
    {profile ? <TransferPage fromFutures={search.get("from") === "futures"} /> : <main className="asset-transfer"><h1 className="asset-transfer-title">Transfer</h1>{state}</main>}
  </>;

  if (page === "spot" || page === "futures" || page === "funding") {
    const futures = page === "futures";
    const funding = page === "funding";
    const heading = funding ? (en ? "Funding history" : "Riwayat dana")
      : en ? (futures ? "Futures orders" : "Spot orders") : (futures ? "Order Futures" : "Order Spot");
    return <div className={`asset-shell asset-order-shell${funding ? " asset-funding-shell" : ""}`}>
      <LocalizedTitle text={`${heading} | Muani Exchange`} />
      {profile && <AssetSidebar active={funding ? "funding" : futures ? "futures-orders" : "spot-orders"} />}
      <main className="asset-main asset-order-main">
        <div className="asset-heading">
          <div className="flex items-center gap-2">
            <LocalizedLink className="asset-order-back" href={`/pro/id/wallet${futures ? "?asset=futures" : ""}`} aria-label={en ? "Back to Wallet" : "Kembali ke Wallet"}>‹</LocalizedLink>
            <h1>{heading}</h1>
          </div>
        </div>
        {profile ? (funding ? <FundingHistory /> : futures ? <FuturesHistory /> : <TradeActivity pair="" historyPage />) : state}
        {profile && !funding && <LocalizedLink className="asset-order-other" href={`/pro/id/history/${futures ? "spot" : "futures"}/openorders`}>
          {en ? (futures ? "Spot orders" : "Futures orders") : (futures ? "Order Spot" : "Order Futures")}
        </LocalizedLink>}
      </main>
    </div>;
  }

  const settings = page === "account";
  const referral = page === "referral";
  const heading = settings ? (en ? "Account & Settings" : "Akun & Pengaturan") : referral ? "Referral" : page === "dashboard" ? "Dashboard"
    : en ? (futuresView ? "Futures account" : "Spot account") : (futuresView ? "Akun Futures" : "Akun Spot");
  return <div className={`asset-shell${page === "wallet" && futuresView ? " asset-futures-wallet" : settings || referral ? " asset-order-shell" : ""}`}>
    <LocalizedTitle text={`${heading} | Muani Exchange`} />
    {profile && <AssetSidebar active={settings ? "settings" : referral ? "referral" : page === "dashboard" ? "dashboard" : futuresView ? "futures" : "spot"} />}
    <main className="asset-main">
      {settings || referral || !profile ? <>
        <div className="asset-heading">
          <div className="flex min-w-0 items-center gap-2">
            {(settings || referral) && <LocalizedLink className="asset-order-back shrink-0" href="/pro/id/dashboard" aria-label={en ? "Back to Dashboard" : "Kembali ke Dashboard"}>‹</LocalizedLink>}
            <h1>{heading}</h1>
          </div>
          {profile && settings && <button type="button" disabled={busy} className="asset-action min-h-11!" onClick={() => void logout()}>{en ? "Log out" : "Keluar"}</button>}
        </div>
        {profile ? (settings ? <AccountSettings profile={profile} tab={tab} /> : <AccountReferral />) : state}
      </> : page === "dashboard" ? <AccountOverview /> : <Wallet key={futuresView ? "futures" : "spot"} futuresView={futuresView} />}
    </main>
  </div>;
}

function AccountSettings({ profile, tab }: { profile: Profile; tab: string | null }) {
  const en = useLocale() === "en";
  const selected = tab === "security" || tab === "identity" ? tab : "";
  const sections = [["", en ? "Profile" : "Profil"], ["security", en ? "Security" : "Keamanan"], ["identity", en ? "Identity" : "Identitas"]] as const;
  const [result, setResult] = useState<{ data: Security | "error"; sameSession: () => boolean }>();
  const [revision, retry] = useState(0);
  const security = result?.sameSession() ? result.data : undefined;
  const needsSecurity = selected !== "";

  useEffect(() => {
    if (!needsSecurity) return;
    const controller = new AbortController();
    const sameSession = guardAccountSession();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(12000)]);
    accountApi<Security>("security", undefined, signal).then(data => {
      if (!data || ![data.loginVerified, data.fundsVerified, data.googleStatus, data.realAuditing].some(flag => flag === 0 || flag === 1)) throw new Error("security");
      if (!controller.signal.aborted && sameSession()) setResult({ data: { loginVerified: data.loginVerified, fundsVerified: data.fundsVerified,
        googleStatus: data.googleStatus, realAuditing: data.realAuditing }, sameSession });
    }).catch(() => { if (!controller.signal.aborted && sameSession()) setResult({ data: "error", sameSession }); });
    return () => controller.abort();
  }, [needsSecurity, revision]);

  const fields = security && security !== "error" ? [
    [en ? "Login password" : "Kata sandi login", security.loginVerified],
    [en ? "Funds password" : "Kata sandi dana", security.fundsVerified],
    [en ? "Two-factor authentication (2FA)" : "Autentikasi dua faktor (2FA)", security.googleStatus],
  ] as const : [];

  return <section className="asset-order-panel asset-settings-panel" aria-label={en ? "Account details" : "Detail akun"}>
    <nav aria-label={en ? "Settings sections" : "Bagian pengaturan"} className="asset-order-tabs asset-settings-tabs">
      {sections.map(([key, label]) => <LocalizedLink key={key} href={`/pro/id/account${key ? `?tab=${key}` : ""}`} aria-current={selected === key ? "page" : undefined}>{label}</LocalizedLink>)}
    </nav>
    <div className="asset-settings-body">
      <h2>{sections.find(([key]) => key === selected)?.[1]}</h2>
      {selected === "" ? <dl className="asset-settings-rows">
        <div><dt>{en ? "Username" : "Nama pengguna"}</dt><dd>{profile.username || "—"}</dd></div>
        <div><dt>{en ? "Account ID" : "ID akun"}</dt><dd className="tabular-nums">{profile.id}</dd></div>
      </dl> : !security ? <p className="asset-settings-note" role="status">{en ? "Loading account details…" : "Memuat detail akun…"}</p>
        : security === "error" ? <div className="asset-settings-note" role="alert">
          <p>{en ? "Account details could not be loaded." : "Detail akun gagal dimuat."}</p>
          <button type="button" className="asset-action" onClick={() => { setResult(undefined); retry(value => value + 1); }}>{en ? "Retry" : "Coba lagi"}</button>
        </div> : selected === "identity" ? <p className="asset-settings-note" role="status">{security.realAuditing === 1
          ? (en ? "Identity review pending." : "Verifikasi identitas sedang ditinjau.")
          : (en ? "Identity verification is not available here." : "Verifikasi identitas belum tersedia di sini.")}</p>
        : <dl className="asset-settings-rows">{fields.map(([label, flag]) => <div key={label}>
          <dt>{label}</dt><dd><span className="asset-settings-status" data-configured={flag === 1 || undefined}>{flag === 1 ? (en ? "Configured" : "Sudah diatur")
            : flag === 0 ? (en ? "Not configured" : "Belum diatur") : (en ? "Unknown" : "Belum diketahui")}</span></dd>
        </div>)}</dl>}
    </div>
  </section>;
}
