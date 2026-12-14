"use client";

import { useEffect, useId, useRef, useState, type ReactNode } from "react";
import { useSetLocale, useCopy, useLocale, type Locale } from "./locale";

export function LanguageOptions({ onSelect }: { onSelect?: () => void }) {
  const setLocale = useSetLocale();
  const locale = useLocale();
  const t = useCopy();
  return <div className="rounded-sm border border-border bg-[var(--header-panel)] shadow-lg">
    <p className="px-4 pb-2 pt-4 text-muted-foreground">{t("Bahasa")}</p>
    <ul aria-label={t("Pilihan bahasa")}>
      {([['id', 'Indonesia'], ['en', 'English']] as [Locale, string][]).map(([value, label]) => <li key={value}>
        <button type="button" lang={value} aria-pressed={locale === value} onClick={() => { setLocale(value); onSelect?.(); }} className="block w-full px-4 py-2 hover:bg-[var(--header-hover)] aria-pressed:bg-[var(--header-selected)]">{label}</button>
      </li>)}
    </ul>
  </div>;
}

export default function HeaderDropdown({ children }: { children: ReactNode }) {
  const id = useId();
  const t = useCopy();
  const root = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const [mode, setMode] = useState<"hover" | "click" | null>(null);
  const open = mode !== null;

  useEffect(() => {
    if (!open) return;
    function dismissOutside(event: PointerEvent) {
      if (root.current && !event.composedPath().includes(root.current)) setMode(null);
    }
    function dismissOnEscape(event: KeyboardEvent) {
      if (event.key !== "Escape" || event.defaultPrevented) return;
      if (root.current?.contains(document.activeElement)) {
        event.preventDefault();
        trigger.current?.focus();
      }
      setMode(null);
    }
    document.addEventListener("pointerdown", dismissOutside, true);
    document.addEventListener("keydown", dismissOnEscape);
    return () => {
      document.removeEventListener("pointerdown", dismissOutside, true);
      document.removeEventListener("keydown", dismissOnEscape);
    };
  }, [open]);

  return (
    <div
      ref={root}
      className="relative h-full"
      onPointerEnter={(event) => {
        if (event.pointerType === "mouse") setMode((previous) => previous ?? "hover");
      }}
      onPointerLeave={(event) => {
        const focusInPanel = event.currentTarget.contains(document.activeElement) && document.activeElement !== trigger.current;
        if (event.pointerType === "mouse" && !focusInPanel) setMode(null);
      }}
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) setMode(null);
      }}
    >
      <button
        ref={trigger}
        type="button"
        aria-label={t("Bahasa")}
        aria-controls={id}
        aria-expanded={open}
        onClick={() => setMode((previous) => previous === "click" ? null : "click")}
        className="flex h-14 w-12 cursor-pointer items-center justify-center hover:bg-[var(--header-hover,#18191d)] aria-expanded:bg-[var(--header-hover,#18191d)] focus-visible:outline-2 focus-visible:-outline-offset-2"
      >
        <span aria-hidden="true">{children}</span>
      </button>
      <div id={id} hidden={!open} className="absolute left-1/2 top-full z-10 w-max -translate-x-1/2 pt-1">
        <div className="w-[8.5rem]"><LanguageOptions onSelect={() => { setMode(null); trigger.current?.focus(); }} /></div>
      </div>
    </div>
  );
}
