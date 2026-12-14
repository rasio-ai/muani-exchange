"use client";

import Link from "next/link";
import { Copy, localizedHref, useLocale } from "./locale";
import { usePathname } from "next/navigation";

export default function MarketNavLink({ href, label, className, onClick }: { href: string; label: string; className: string; onClick?: () => void }) {
  const target = localizedHref(href, useLocale());
  const active = usePathname()?.replace(/\/$/, "") === target;
  return <Link href={target} aria-current={active ? "page" : undefined} className={`${className} hover:bg-[var(--header-hover)]`} onClick={onClick}><Copy text={label} /></Link>;
}
