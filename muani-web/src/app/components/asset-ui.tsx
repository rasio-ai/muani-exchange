import { useSyncExternalStore } from "react";
import { marketIcon } from "../../lib/market-icon";
import { LocalizedLink, useLocale } from "./locale";

const icons = {
  overview: "M3 6h18v13H3zM3 9h18m-5 5h2",
  accounts: "M4 3h16v18H4zM8 8h8m-8 4h8m-8 4h6",
  history: "M4 11a8 8 0 1 1 2 6M4 5v6h6m2-3v4l3 2",
  settings: "M4 6h16M4 12h16M4 18h16M8 4v4m8 2v4m-6 2v4",
  referral: "M16 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2m14-13v6m-3-3h6M14 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z",
};

function NavIcon({ name }: { name: keyof typeof icons }) {
  return <svg aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round"><path d={icons[name]} /></svg>;
}

function NavChevron() {
  return <svg aria-hidden="true" className="asset-nav-chevron" width="14" height="14" viewBox="0 0 14 14" fill="none"><path d="m4 5 3 3 3-3" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" /></svg>;
}

export function AssetSidebar({ active }: { active: "dashboard" | "spot" | "futures" | "spot-orders" | "futures-orders" | "funding" | "settings" | "referral" }) {
  const en = useLocale() === "en";
  const history = active === "spot-orders" || active === "futures-orders" || active === "funding";
  return <nav className="asset-sidebar" aria-label={en ? "Asset navigation" : "Navigasi aset"}>
    <LocalizedLink href="/pro/id/dashboard" aria-current={active === "dashboard" ? "page" : undefined}><NavIcon name="overview" />Dashboard</LocalizedLink>
    <details open={active === "spot" || active === "futures" || undefined}>
      <summary><NavIcon name="accounts" />{en ? "Accounts" : "Akun"}<NavChevron /></summary>
      <ul className="asset-nav-items" aria-label={en ? "Accounts" : "Akun"}>
        <li><LocalizedLink href="/pro/id/wallet" aria-current={active === "spot" ? "page" : undefined}>Spot</LocalizedLink></li>
        <li><LocalizedLink href="/pro/id/wallet?asset=futures" aria-current={active === "futures" ? "page" : undefined}>Futures</LocalizedLink></li>
      </ul>
    </details>
    <details open={history || undefined}>
      <summary><NavIcon name="history" />{en ? "History" : "Riwayat"}<NavChevron /></summary>
      <ul className="asset-nav-items">
        <li><LocalizedLink href="/pro/id/history/spot/openorders" aria-current={active === "spot-orders" ? "page" : undefined}>{en ? "Spot orders" : "Order Spot"}</LocalizedLink></li>
        <li><LocalizedLink href="/pro/id/history/futures/openorders" aria-current={active === "futures-orders" ? "page" : undefined}>{en ? "Futures orders" : "Order Futures"}</LocalizedLink></li>
        <li><LocalizedLink href="/pro/id/history/funding/depositwithdraw" aria-current={active === "funding" ? "page" : undefined}>{en ? "Funding history" : "Riwayat dana"}</LocalizedLink></li>
      </ul>
    </details>
    <LocalizedLink href="/pro/id/account" aria-current={active === "settings" ? "page" : undefined}><NavIcon name="settings" />{en ? "Settings" : "Pengaturan"}</LocalizedLink>
    <LocalizedLink href="/pro/id/referral" aria-current={active === "referral" ? "page" : undefined}><NavIcon name="referral" />Referral</LocalizedLink>
  </nav>;
}

// In-memory display preference only. Retain it across locale and asset routes without storing balances.
let hideBalances = false;
const subscribers = new Set<() => void>();
function subscribe(listener: () => void) {
  subscribers.add(listener);
  return () => { subscribers.delete(listener); };
}
const getHidden = () => hideBalances;
const initialHidden = () => false;
function toggleBalances() {
  hideBalances = !hideBalances;
  subscribers.forEach(listener => listener());
}
export function useBalanceVisibility() {
  return { hidden: useSyncExternalStore(subscribe, getHidden, initialHidden), toggle: toggleBalances };
}

export function BalanceVisibility({ hidden, toggle }: { hidden: boolean; toggle: () => void }) {
  const en = useLocale() === "en";
  const hide = en ? "Hide balances" : "Sembunyikan saldo";
  return <button type="button" className="asset-eye" aria-label={hide} aria-pressed={hidden} title={hidden ? (en ? "Show balances" : "Tampilkan saldo") : hide} onClick={toggle}>
    <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round">
      <path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6Z" /><circle cx="12" cy="12" r="2.5" />{hidden && <path d="M3 3l18 18" />}
    </svg>
  </button>;
}

export function HiddenValue({ en }: { en: boolean }) {
  return <><span aria-hidden="true">••••••</span><span className="sr-only">{en ? "Hidden" : "Disembunyikan"}</span></>;
}

export function AssetCoin({ unit }: { unit: string }) {
  const icon = marketIcon(unit);
  return icon === "/assets/market-coins/generic.svg"
    ? <span className="asset-coin" aria-hidden="true">{unit === "IDR" ? "Rp" : unit[0]}</span>
    : <img className="asset-coin" src={icon} alt="" width={32} height={32} loading="lazy" />;
}
