"use client";

import { useEffect, useId, useRef } from "react";
import { usePathname } from "next/navigation";
import { useCopy, useLocale, useSetLocale } from "./locale";
import AccountNav from "./account-nav";
import BuyCryptoNav from "./buy-crypto-nav";
import MarketNavLink from "./market-nav-link";
import ThemeToggle from "./theme-toggle";

export default function MobileNav({ links }: { links: { href: string; label: string }[] }) {
  const panel = useRef<HTMLDialogElement>(null);
  const id = useId();
  const pathname = usePathname();
  const t = useCopy();
  const en = useLocale() === "en";
  const setLocale = useSetLocale();
  const close = () => panel.current?.close();
  const row = "flex min-h-12 w-full items-center gap-3 rounded-sm px-2 text-left hover:bg-[var(--header-hover)] focus-visible:outline-2 focus-visible:outline-primary";

  useEffect(() => { panel.current?.close(); }, [pathname]);
  useEffect(() => {
    const desktop = matchMedia("(min-width: 1025px)");
    const onResize = () => { if (desktop.matches) panel.current?.close(); };
    desktop.addEventListener("change", onResize);
    return () => desktop.removeEventListener("change", onResize);
  }, []);

  return <div className="lg:hidden">
    <button type="button" className="grid size-11 cursor-pointer place-items-center rounded-sm focus-visible:outline-2 focus-visible:outline-primary"
      aria-label={t("Menu navigasi")} aria-haspopup="dialog" aria-controls={id} onClick={() => panel.current?.showModal()}>
      <svg aria-hidden="true" viewBox="0 0 24 24" className="size-6" fill="none" stroke="currentColor" strokeWidth="2">
        <path d="M4 6h16M4 12h16M4 18h16" />
      </svg>
    </button>
    <dialog ref={panel} id={id} aria-label={t("Menu navigasi")}
      className="mobile-nav-drawer fixed inset-y-0 right-0 left-auto m-0 h-dvh max-h-none w-[min(296px,85vw)] max-w-none overflow-y-auto overscroll-contain border-l border-border bg-background text-sm text-foreground backdrop:bg-black/75"
      onClick={event => { if (event.target === event.currentTarget) close(); }}>
      <div className="flex min-h-full flex-col px-3 pt-1 pb-[max(10px,env(safe-area-inset-bottom))]">
        <button type="button" onClick={close} aria-label={t("Tutup")} className="-mr-1 grid size-11 cursor-pointer place-items-center self-end rounded-sm focus-visible:outline-2 focus-visible:outline-primary">
          <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><path d="m5 5 14 14M19 5 5 19" /></svg>
        </button>
        <nav aria-label={t("Menu navigasi")}>
          <BuyCryptoNav onSelect={close} />
          {links.map(({ href, label }) => <MarketNavLink key={href} className={`${row} aria-[current=page]:text-primary`} href={href} label={label} onClick={close} />)}
        </nav>
        <div className="mt-auto pt-6">
          <button type="button" className={`${row} cursor-pointer`}
            aria-label={en ? "English — switch to Indonesian" : "Indonesia — ganti ke bahasa Inggris"}
            onClick={() => { setLocale(en ? "id" : "en"); close(); }}>
            <svg aria-hidden="true" viewBox="0 0 16 12" className="h-3 w-4 shrink-0 rounded-[2px]" fill="#fff">
              <path d="M0 0h16v12H0z" />
              {en ? <>
                <path fill="none" stroke="#b31942" d="M0 .5h16M0 2.5h16M0 4.5h16M0 6.5h16M0 8.5h16M0 10.5h16" />
                <path fill="#0a3161" d="M0 0h7v6H0z" />
                <path fill="none" stroke="#fff" strokeWidth=".6" strokeDasharray=".6 .9" d="M1 1.5h5M1.5 3h5M1 4.5h5" />
              </> : <path fill="#ce1126" d="M0 0h16v6H0z" />}
            </svg>
            {en ? "English" : "Indonesia"}
          </button>
          <ThemeToggle drawer className={row} />
          <AccountNav mobile onSelect={close} />
        </div>
      </div>
    </dialog>
  </div>;
}
