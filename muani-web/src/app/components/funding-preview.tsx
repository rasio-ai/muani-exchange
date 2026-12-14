"use client";

import DepositPreviewBody from "./deposit-preview-body";
import WithdrawPreviewBody from "./withdraw-preview-body";
import { LocalizedLink, LocalizedTitle, useLocale } from "./locale";
import "./funding-preview.css";
import "./funding-picker.css";

const pages = [
  { href: "/pro/id/asset/deposit", withdraw: false, icon: "M12 3v12m-4-4 4 4 4-4M4 15v5h16v-5" },
  { href: "/pro/id/asset/withdraw", withdraw: true, icon: "M12 15V3m-4 4 4-4 4 4M4 15v5h16v-5" },
];

export default function FundingPreview({ withdraw = false }: { withdraw?: boolean }) {
  const en = useLocale() === "en";
  const withdrawal = en ? "Withdrawal" : "Penarikan";
  const title = withdraw ? withdrawal : "Deposit";
  const navLabel = en ? "Funding navigation" : "Navigasi dana";
  const nav = <nav className="funding-nav" aria-label={navLabel}>
    {pages.map(page => <LocalizedLink key={page.href} href={page.href} aria-current={page.withdraw === withdraw ? "page" : undefined}>
      <svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round"><path d={page.icon} /></svg>
      {page.withdraw ? withdrawal : "Deposit"}
    </LocalizedLink>)}
  </nav>;

  return <main className="funding-preview" data-flow={withdraw ? "withdraw" : "deposit"}>
    <LocalizedTitle text={`${title} | Muani Exchange`} />
    {nav}
    <div className="funding-mobile">
      <LocalizedLink href="/pro/id/wallet">{en ? "Assets" : "Aset"}</LocalizedLink>
      <details>
        <summary aria-label={navLabel}><svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round"><path d="M4 6h16M4 12h16M4 18h16" /></svg></summary>
        {nav}
      </details>
    </div>
    <div className="funding-body">
      <nav className="funding-crumb" aria-label={en ? "Breadcrumb" : "Jejak navigasi"}>
        <LocalizedLink href="/pro/id/wallet">{en ? "Assets" : "Aset"}</LocalizedLink>
        <span aria-hidden="true">/</span><span aria-current="page">{title}</span>
      </nav>
      {withdraw ? <WithdrawPreviewBody en={en} /> : <DepositPreviewBody en={en} />}
    </div>
  </main>;
}
