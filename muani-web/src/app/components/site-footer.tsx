"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { localizedHref, useLocale } from "./locale";
import MuaniWordmark from "./muani-wordmark";

const groups = [
  ["Pasar", "Markets", [
    ["Ringkasan pasar", "Market overview", "/pro/id/markets"],
    ["Spot", "Spot", "/pro/id/trade/BTC_IDR"],
    ["Futures", "Futures", "/pro/id/trade/futures"],
    ["CFD", "CFD", "/pro/id/tradfi/XAUUSD"],
  ]],
  ["Produk", "Products", [
    ["Beli & Jual Kripto", "Buy & Sell Crypto", "/pro/id/buy-sell-crypto"],
    ["P2P", "P2P", "/pro/id/p2p-trade"],
    ["Lab", "Lab", "/pro/id/lab"],
    ["Panduan Lab", "Lab FAQ", "/pro/id/lab#lab-faq"],
  ]],
  ["Akun", "Account", [
    ["Dashboard", "Dashboard", "/pro/id/dashboard"],
    ["Dompet", "Wallet", "/pro/id/wallet"],
    ["Transfer", "Transfer", "/pro/id/asset/transfer"],
    ["Pengaturan", "Settings", "/pro/id/account"],
  ]],
] as const;

export default function SiteFooter() {
  const locale = useLocale();
  const pathname = usePathname();
  if (/^\/pro\/(?:id|en)\/(?:trade\/(?:BTC_IDR|futures)|tradfi\/XAUUSD)\/?$/.test(pathname ?? "")) return null;
  const en = locale === "en";
  return <footer id="muani-footer" className="muani-footer" lang={locale}>
    <div className="muani-footer-inner">
      <div className="muani-footer-main">
        <Link href={localizedHref("/pro/id/markets", locale)} prefetch={false} className="muani-footer-brand" aria-label="Muani Pro">
          <MuaniWordmark />
        </Link>
        <nav aria-label={en ? "Footer navigation" : "Navigasi footer"}>
          {groups.map(([id, english, links]) => <div key={id}>
            <h2>{en ? english : id}</h2>
            <ul>{links.map(([label, translation, href]) => <li key={href}>
              <Link href={localizedHref(href, locale)} prefetch={false}>{en ? translation : label}</Link>
            </li>)}</ul>
          </div>)}
        </nav>
      </div>
      <div className="muani-footer-end"><span>Muani Exchange</span><a href="#top">{en ? "Back to top" : "Kembali ke atas"}</a></div>
    </div>
  </footer>;
}
