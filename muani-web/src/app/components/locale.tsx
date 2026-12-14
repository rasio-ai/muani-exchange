"use client";

import { useEffect, type ComponentPropsWithoutRef } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { copy } from "./translations";

export type Locale = "id" | "en";
const prefix = /^\/pro\/(?:id|en)(?=\/|$)/;
export const useLocale = (): Locale => /^\/pro\/en(?:\/|$)/.test(usePathname() ?? "") ? "en" : "id";
export const localizedHref = (href: string, locale: Locale) => href.replace(prefix, `/pro/${locale}`);

export function useSetLocale() {
  const router = useRouter();
  return (locale: Locale) => {
    const { pathname, search, hash } = window.location;
    const next = prefix.test(pathname) ? localizedHref(pathname, locale) : `/pro/${locale}/markets`;
    if (next !== pathname) router.push(next + search + hash, { scroll: false });
  };
}

export function useCopy() {
  const locale = useLocale();
  return (text: string) => copy(text, locale);
}

export function LocalizedLink({ href, ...props }: ComponentPropsWithoutRef<"a">) {
  const locale = useLocale();
  const target = href ? localizedHref(href, locale) : undefined;
  return target && prefix.test(target)
    ? <Link {...props} href={target} />
    : <a {...props} href={target} />;
}

export function LocalizedInput({ placeholder, "aria-label": label, ...props }: ComponentPropsWithoutRef<"input">) {
  const t = useCopy();
  return <input {...props} placeholder={placeholder ? t(placeholder) : undefined} aria-label={label ? t(label) : undefined} />;
}

export function LocalizedTitle({ text, prefix }: { text: string; prefix?: string }) {
  const copy = useCopy()(text);
  const title = prefix ? `${prefix} | ${copy}` : copy;
  const locale = useLocale();
  useEffect(() => {
    document.title = title;
    document.documentElement.lang = locale;
  }, [title, locale]);
  return null;
}

export function Copy({ text }: { text: string }) {
  return useCopy()(text);
}
