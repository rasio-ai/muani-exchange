import { LocalizedLink } from "./components/locale";
import "./globals.css";
import "./rasio-chrome.css";
import type { ReactNode } from "react";
import HeaderDropdown from "./components/header-dropdown";
import MobileNav from "./components/mobile-nav";
import AccountNav from "./components/account-nav";
import BuyCryptoNav from "./components/buy-crypto-nav";
import MarketNavLink from "./components/market-nav-link";
import ThemeToggle from "./components/theme-toggle";
import SiteFooter from "./components/site-footer";
import MuaniWordmark from "./components/muani-wordmark";
import { MARKET_ONLY, SITE_ORIGIN, STATIC_PREVIEW } from "../lib/site";

export const metadata = {
  "metadataBase": new URL(SITE_ORIGIN || "http://localhost:3000"),
  "title": "Muani Exchange",
  "description": "Exchange kripto self-hosted dengan data pasar live dan saldo uji.",
  "robots": "noindex, nofollow",
  "alternates": {
    "canonical": "/pro/id/markets"
  },
  "openGraph": {
    "title": "Muani Exchange",
    "description": "Exchange kripto self-hosted dengan data pasar live dan saldo uji.",
    "type": "website"
  },
  "icons": { "icon": "/assets/rasio/svg/muani-dark.svg" }
};
export const viewport = {
  "width": "device-width",
  "initialScale": 1
};


function ListRow({ d }: { d: (typeof ListRow_data)[number] }) {
  return (
    <li className="list-item text-color-002 h-full max-lg:hidden">
      <MarketNavLink href={d.href} label={d.label} className="flex px-3 items-center cursor-pointer h-full max-lg:hidden" />
    </li>
  );
}

const ListRow_data = [
    { href: "/pro/id/markets", label: "Market" },
    { href: "/pro/id/trade/BTC_IDR", label: "Spot" },
    { href: "/pro/id/trade/futures", label: "Futures" },
    { href: "/pro/id/tradfi/XAUUSD", label: "CFD" },
    { href: "/pro/id/lab", label: "Lab" },
];


export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="id" suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: "document.documentElement.lang=location.pathname.startsWith('/pro/en/')?'en':'id';try{if(localStorage.getItem('pintu-demo-theme')==='light')document.documentElement.dataset.theme='light'}catch{}" }} />
      </head>
      <body className="cn0">
        <header className="sticky top-0 z-[70] w-full bg-background">
          <nav className="h-14 flex justify-between w-full">
            <ul className="muani-header-links flex items-center [list-style-type:none] list-outside">
              <li className="list-item pr-3 text-sm font-semibold leading-5">
                <LocalizedLink className="flex items-center cursor-pointer" href="/pro/id/markets" aria-label="Muani Pro">
                  <MuaniWordmark />
                </LocalizedLink>
              </li>
              <li className="list-item text-sm font-semibold leading-5 h-full max-lg:hidden">
                <ul className="flex items-center [list-style-type:none] list-outside h-full max-lg:hidden">
                  <li className="text-color-002 h-full"><BuyCryptoNav /></li>
                  {ListRow_data.map((d, i) => <ListRow key={i} d={d} />)}
                </ul>
              </li>
            </ul>
            <ul className="flex items-center [list-style-type:none] list-outside">
              <li className="list-item px-4 text-sm font-semibold leading-5"><MobileNav links={ListRow_data} /><AccountNav /></li>
              <li className="w-px h-14 list-item text-sm font-semibold leading-5 max-lg:hidden">
                <div className="h-14 block shrink-0 bg-border w-px max-lg:hidden" role="none" />
              </li>
              <li className="relative text-color-002 text-sm font-semibold leading-5 h-full max-lg:hidden">
                <HeaderDropdown>
                    <svg aria-hidden="true" className="w-auto h-6 block overflow-hidden align-middle" data-rasio-id="style-svg-5" fill="none" height="24" viewBox="0 0 24 24" width="24" xmlns="http://www.w3.org/2000/svg">
                      <path fillRule="evenodd" clipRule="evenodd" d="M12.9703 19.9418C12.6522 19.9802 12.3284 20 12 20C11.6716 20 11.3478 19.9802 11.0297 19.9418C10.477 18.1809 10.0899 15.7582 10.0137 13H13.9863C13.9101 15.7582 13.523 18.1809 12.9703 19.9418ZM14.4621 21.6946C14.3944 21.7118 14.3265 21.7282 14.2584 21.7439C13.5497 21.9075 12.8122 21.9958 12.0549 21.9999C12.0366 22 12.0183 22 12 22C11.9817 22 11.9634 22 11.9452 21.9999C11.8772 21.9995 11.8095 21.9984 11.7419 21.9967C10.9832 21.9775 10.2456 21.8738 9.53794 21.6946C5.51851 20.677 2.4689 17.2254 2.04938 13C2.04594 12.9654 2.04269 12.9308 2.03961 12.8961C2.02981 12.7859 2.02181 12.6751 2.01563 12.5638C2.0088 12.441 2.00419 12.3176 2.00184 12.1937C2.00061 12.1293 2 12.0647 2 12C2 11.8058 2.00553 11.613 2.01645 11.4215C2.02451 11.2802 2.03551 11.1397 2.04938 11C2.5511 5.94668 6.81465 2 12 2C17.2208 2 21.5072 6.00085 21.9604 11.1039C21.9866 11.3991 22 11.698 22 12C22 12.3375 21.9833 12.6711 21.9506 13C21.5311 17.2254 18.4815 20.677 14.4621 21.6946ZM19.9381 13C19.5838 15.841 17.74 18.2193 15.2127 19.3287C15.6467 17.5328 15.9252 15.3605 15.987 13H19.9381ZM19.9381 11C19.5838 8.15905 17.74 5.78071 15.2127 4.67125C15.6467 6.46718 15.9252 8.63953 15.987 11H19.9381ZM12.9703 4.05824C13.523 5.81906 13.9101 8.24185 13.9863 11H10.0137C10.0899 8.24185 10.477 5.81906 11.0297 4.05824C11.3478 4.01979 11.6716 4 12 4C12.3284 4 12.6522 4.01979 12.9703 4.05824ZM8.78726 4.67125C6.26004 5.78071 4.41615 8.15905 4.06189 11H8.01303C8.07479 8.63953 8.35328 6.46718 8.78726 4.67125ZM4.06189 13C4.41616 15.841 6.26003 18.2193 8.78725 19.3287C8.35328 17.5328 8.07479 15.3605 8.01303 13H4.06189Z" fill="currentColor" />
                    </svg>
                </HeaderDropdown>
              </li>
              <li className="list-item text-color-002 text-sm font-semibold leading-5 h-full max-lg:hidden">
                <ThemeToggle className="h-full w-12 justify-center" />
              </li>
            </ul>
          </nav>
        </header>
        {(STATIC_PREVIEW || MARKET_ONLY) && <p lang="id" className="border-b border-border px-4 py-2 text-center text-xs text-muted-foreground">{MARKET_ONLY ? <>Data pasar live. Login dan trading belum dibuka untuk publik. <span lang="en">Live market data. Login and trading are not public yet.</span></> : <>Pratinjau UI. Data live, login, dan trading belum aktif. <span lang="en">UI preview. Live data, login and trading are not enabled.</span></>}</p>}
        {children}
        <SiteFooter />
      </body>
    </html>
  );
}
