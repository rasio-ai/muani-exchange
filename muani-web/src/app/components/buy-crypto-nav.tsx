"use client";

import { useEffect, useRef } from "react";
import { useLocale } from "./locale";
import MarketNavLink from "./market-nav-link";

export default function BuyCryptoNav({ onSelect }: { onSelect?: () => void }) {
  const disclosure = useRef<HTMLDetailsElement>(null);
  const trigger = useRef<HTMLElement>(null);
  const label = useLocale() === "en" ? "Buy Crypto" : "Beli Crypto";
  const item = "flex min-h-11 items-center rounded-sm px-2 aria-[current=page]:text-primary";

  useEffect(() => {
    const menu = disclosure.current;
    if (!menu) return;
    const dismissOutside = (event: PointerEvent) => {
      if (menu.open && !event.composedPath().includes(menu)) menu.open = false;
    };
    document.addEventListener("pointerdown", dismissOutside, true);
    return () => document.removeEventListener("pointerdown", dismissOutside, true);
  }, []);

  const close = () => {
    trigger.current?.focus({ preventScroll: true });
    if (disclosure.current) disclosure.current.open = false;
  };
  const select = () => { close(); onSelect?.(); };

  return <details ref={disclosure} className="group relative lg:h-full"
    onBlur={event => {
      if (event.relatedTarget && !event.currentTarget.contains(event.relatedTarget)) event.currentTarget.open = false;
    }}
    onKeyDown={event => {
      if (event.key !== "Escape" || !event.currentTarget.open) return;
      event.preventDefault();
      close();
    }}>
    <summary ref={trigger} className="flex min-h-12 cursor-pointer list-none items-center justify-between gap-1.5 rounded-sm px-2 whitespace-nowrap hover:bg-[var(--header-hover)] group-open:bg-[var(--header-hover)] [&::-webkit-details-marker]:hidden lg:h-full lg:px-3"
      onClick={event => event.currentTarget.focus({ preventScroll: true })}>
      {label}
      <svg aria-hidden="true" viewBox="0 0 16 16" className="size-4 shrink-0 group-open:rotate-180" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round"><path d="m4 6 4 4 4-4" /></svg>
    </summary>
    <ul className="pl-4 lg:absolute lg:left-0 lg:top-full lg:z-10 lg:mt-1 lg:w-44 lg:rounded-sm lg:border lg:border-border lg:bg-[var(--header-panel)] lg:p-1 lg:shadow-lg">
      <li><MarketNavLink href="/pro/id/buy-sell-crypto" label={label} className={item} onClick={select} /></li>
      <li><MarketNavLink href="/pro/id/p2p-trade" label="P2P" className={item} onClick={select} /></li>
    </ul>
  </details>;
}
