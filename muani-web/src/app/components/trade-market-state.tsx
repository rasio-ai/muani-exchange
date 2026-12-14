"use client";

import { Suspense, useState, type ReactNode } from "react";
import { useSearchParams } from "next/navigation";
import { LocalizedLink, useLocale } from "./locale";

type TradeRender = (requested: string | null) => ReactNode;

function RequestedMarket({ children }: { children: TradeRender }) {
  return children((useSearchParams().get("symbol") ?? "BTC/USDT").toUpperCase());
}

export function TradeSelection({ children }: { children: TradeRender }) {
  // ponytail: static export has no query string. Render an unselected terminal; resolve the URL on the client.
  return <Suspense fallback={children(null)}><RequestedMarket>{children}</RequestedMarket></Suspense>;
}

type Props = {
  market: "Spot" | "Futures";
  state: "unavailable" | "unlisted";
  symbol?: string;
  retry?: () => Promise<void>;
};

const copy = {
  en: {
    unavailable: "Market data unavailable.",
    unlisted: "Pair not listed",
    hint: "Choose a listed trading pair from Markets.",
    retry: "Retry",
    retrying: "Retrying…",
    markets: "Browse Markets",
  },
  id: {
    unavailable: "Data pasar tidak tersedia.",
    unlisted: "Pair tidak terdaftar",
    hint: "Pilih pair yang terdaftar di Pasar.",
    retry: "Coba lagi",
    retrying: "Mencoba lagi…",
    markets: "Lihat Pasar",
  },
};

export default function TradeMarketState({ market, state, symbol, retry }: Props) {
  const locale = useLocale();
  const text = copy[locale];
  const [retrying, setRetrying] = useState(false);

  if (state === "unavailable") return (
    <div className="flex flex-wrap items-center justify-between gap-x-3 border-b border-border px-4 py-2 text-xs text-muted-foreground">
      <p role="status">{text.unavailable}</p>
      {retry && <button type="button" disabled={retrying}
        className="min-h-11 font-semibold underline focus-visible:outline-2 focus-visible:outline-primary disabled:opacity-70"
        onClick={async () => { setRetrying(true); try { await retry(); } finally { setRetrying(false); } }}>
        {retrying ? text.retrying : text.retry}
      </button>}
    </div>
  );

  return (
    <div className="w-full px-4 py-8 md:py-14">
      <div className="mx-auto w-full max-w-lg rounded-lg border border-border bg-color-006 p-5 text-foreground md:p-7">
        <div aria-live="polite">
          <p className="m-0 text-sm font-medium text-muted-foreground [overflow-wrap:anywhere]">
            {locale === "en" ? `${market} trading` : `Trading ${market}`}
            {symbol && <> <span aria-hidden="true">·</span> <bdi>{symbol}</bdi></>}
          </p>
          <h1 className="mt-3 mb-0 flex items-start gap-2.5 text-xl leading-7 font-semibold md:text-2xl">
            <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75"
              strokeLinecap="round" className="mt-1 size-5 shrink-0 text-muted-foreground">
              <path d="M8 12h8m5 0a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z" />
            </svg>
            {text.unlisted}
          </h1>
          <p className="mt-2 mb-0 text-sm leading-6 text-muted-foreground">{text.hint}</p>
        </div>
        <LocalizedLink href="/pro/id/markets"
          className="mt-5 inline-flex min-h-11 items-center rounded-md text-sm font-semibold text-foreground underline decoration-muted-foreground underline-offset-4 hover:decoration-current focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">
          {text.markets}
        </LocalizedLink>
      </div>
    </div>
  );
}
