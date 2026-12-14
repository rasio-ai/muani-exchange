"use client";

import { useCopy } from "./locale";
import { useSyncExternalStore } from "react";

const storageKey = "pintu-demo-theme";

function isLight() {
  return document.documentElement.dataset.theme === "light";
}

function subscribe(notify: () => void) {
  const root = document.documentElement;
  const observer = new MutationObserver(notify);
  observer.observe(root, { attributes: true, attributeFilter: ["data-theme"] });

  function restore() {
    try {
      root.dataset.theme = localStorage.getItem(storageKey) === "light" ? "light" : "dark";
    } catch {
      // Storage can be blocked; the current page still supports toggling.
    }
  }

  function onStorage(event: StorageEvent) {
    if (event.key === storageKey || event.key === null) restore();
  }

  if (!root.dataset.theme) restore();
  window.addEventListener("storage", onStorage);
  return () => {
    observer.disconnect();
    window.removeEventListener("storage", onStorage);
  };
}

export default function ThemeToggle({ className = "", drawer = false }: { className?: string; drawer?: boolean }) {
  const t = useCopy();
  const light = useSyncExternalStore(subscribe, isLight, () => false);

  function toggle() {
    const theme = isLight() ? "dark" : "light";
    document.documentElement.dataset.theme = theme;
    try {
      localStorage.setItem(storageKey, theme);
    } catch {
      // The setting still applies for this page.
    }
  }

  if (drawer) return (
    <button type="button" className={`${className} cursor-pointer`} role="switch" aria-checked={!light} onClick={toggle}>
      <svg aria-hidden="true" viewBox="0 0 24 24" className="size-4" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round">
        <path d="M20.9 13.3A9 9 0 1 1 10.7 3.1a7 7 0 0 0 10.2 10.2Z" />
      </svg>
      {t("Mode gelap")}
      <span aria-hidden="true" className={`ml-auto flex h-4 w-6 items-center rounded-full p-0.5 ${light ? "justify-start bg-muted-foreground" : "justify-end bg-primary"}`}>
        <span className="size-3 rounded-full bg-white" />
      </span>
    </button>
  );

  return (
    <button type="button" className={`theme-toggle ${className}`} aria-label={t("Tema terang")} aria-pressed={light} onClick={toggle}>
      <svg aria-hidden="true" viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
        {light ? (
          <>
            <circle cx="12" cy="12" r="4" />
            <path d="M12 2v2m0 16v2M4.93 4.93l1.42 1.42m11.3 11.3 1.42 1.42M2 12h2m16 0h2M4.93 19.07l1.42-1.42m11.3-11.3 1.42-1.42" />
          </>
        ) : (
          <path d="M20.9 13.3A9 9 0 1 1 10.7 3.1a7 7 0 0 0 10.2 10.2Z" />
        )}
      </svg>
    </button>
  );
}
