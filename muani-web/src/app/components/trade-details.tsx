"use client";
import { Copy, useCopy, useLocale, type Locale } from "./locale";

import { useEffect, useId, useState, type ReactNode } from "react";

type Market = "spot" | "futures";
type DetailRow = { text: string; text2: string };
const unavailable = "—";
const formats = (locale: string) => ({
  number: new Intl.NumberFormat(locale, { maximumFractionDigits: 8 }),
  percent: new Intl.NumberFormat(locale, { style: "percent", maximumFractionDigits: 6 }),
});
const numberFormats = { id: formats("id-ID"), en: formats("en-US") };

function decimal(value: unknown): number | null {
  const n = typeof value === "number" ? value
    : typeof value === "string" && /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(value) ? Number(value) : NaN;
  return Number.isFinite(n) && n >= 0 ? n : null;
}

export function tradeDetailRows(market: Market, symbol: string, payload: unknown, locale: Locale): { specs: DetailRow[]; fees: DetailRow[] } {
  const row = payload !== null && typeof payload === "object" && !Array.isArray(payload) ? payload as Record<string, unknown> : null;
  const info = row?.symbol === symbol ? row : null;
  const [base, quote] = symbol.split("/");
  const en = locale === "en";
  const { number, percent } = numberFormats[locale];
  const limit = (field: string, unit: string) => {
    const n = decimal(info?.[field]);
    return n === null ? unavailable : n === 0 ? (en ? "No limit" : "Tanpa batas") : `${number.format(n)} ${unit}`;
  };
  const precision = (field: string) => {
    const n = decimal(info?.[field]);
    return n !== null && Number.isInteger(n) && n <= 20 ? `${n} ${en ? (n === 1 ? "decimal" : "decimals") : "desimal"}` : unavailable;
  };
  const fee = (field: string) => {
    const n = decimal(info?.[field]);
    return n === null ? unavailable : percent.format(n);
  };
  const pricePrecision = { text: en ? "Price Precision" : "Presisi Harga", text2: precision("baseCoinScale") };
  if (market === "spot") return {
    specs: [
      { text: "Jumlah Min. Order", text2: limit("minVolume", base) },
      { text: "Jumlah Maks. Order", text2: limit("maxVolume", base) },
      { text: en ? "Min. Market Buy Value" : "Nilai Min. Beli Market", text2: limit("minTurnover", quote) },
      { text: en ? "Min. Sell Price" : "Harga Jual Min.", text2: limit("minSellPrice", quote) },
      { text: en ? "Max. Buy Price" : "Harga Beli Maks.", text2: limit("maxBuyPrice", quote) },
      { text: en ? "Quantity Precision" : "Presisi Jumlah", text2: precision("coinScale") },
      pricePrecision,
    ],
    fees: [{ text: en ? "Trading Fee" : "Biaya Trading", text2: fee("fee") }],
  };
  const contracts = (field: string) => {
    const n = decimal(info?.[field]);
    return n === null || n === 0 ? unavailable : `${number.format(n)} ${en ? (n === 1 ? "contract" : "contracts") : "kontrak"}`;
  };
  const size = decimal(info?.shareNumber);
  const settlement = info?.baseSymbol;
  // Whole contracts are enforced; baseCoinScale describes price precision, not an enforced price tick.
  return {
    specs: [
      { text: en ? "Max. Opening Order" : "Jumlah Maks. Order Buka", text2: contracts("maxShare") },
      { text: en ? "Min. Opening Order" : "Jumlah Min. Order Buka", text2: contracts("minShare") },
      { text: "Jumlah Maks. Posisi", text2: unavailable },
      { text: "Min. Tick Jumlah", text2: info ? `${en ? "1 contract" : "1 kontrak"}${size ? ` = ${number.format(size)} ${base}` : ""}` : unavailable },
      pricePrecision,
      { text: "Mata Uang Settlement", text2: typeof settlement === "string" && /^[A-Z0-9]{1,24}$/.test(settlement) ? settlement : unavailable },
      { text: "Tanggal Kedaluwarsa", text2: info?.type === "PERPETUAL" ? (en ? "None" : "Tidak ada") : unavailable },
    ],
    fees: [
      { text: en ? "Opening Fee" : "Biaya Buka Posisi", text2: fee("openFee") },
      { text: en ? "Closing Fee" : "Biaya Tutup Posisi", text2: fee("closeFee") },
    ],
  };
}

export default function TradeDetails({ market, symbol, children }: {
  market: Market; symbol: string; children: (rows: DetailRow[]) => ReactNode;
}) {
  const locale = useLocale();
  const t = useCopy();
  const id = useId();
  const spot = market === "spot";
  const labels = spot ? ["Limit", "Biaya", "Info"] : ["Kontrak", "Biaya"];
  const [active, setActive] = useState(0);
  const [expanded, setExpanded] = useState(false);
  const [result, setResult] = useState<{ path: string; data: unknown } | null>(null);
  const path = `/${spot ? "market" : "swap"}/symbol-info?symbol=${encodeURIComponent(symbol)}`;
  // ponytail: one request per selection; refresh only if specs need to update during a session.
  useEffect(() => {
    const controller = new AbortController();
    void fetch(path, { method: "GET", mode: "same-origin", credentials: "omit", redirect: "error", cache: "no-store", signal: controller.signal })
      .then<unknown>(response => response.ok ? response.json() : null)
      .catch(() => null)
      .then(data => { if (!controller.signal.aborted) setResult({ path, data }); });
    return () => controller.abort();
  }, [path]);
  const { specs, fees } = tradeDetailRows(market, symbol, result?.path === path ? result.data : null, locale);
  const base = symbol.split("/")[0];
  const bitcoin = base === "BTC";
  const en = locale === "en";
  return (
    <>
      {spot && <button type="button" className="hidden w-full border-t border-border px-4 py-3 text-xs font-semibold max-lg:block" aria-expanded={expanded} aria-controls={`${id}-details`} onClick={() => setExpanded(!expanded)}><Copy text={"Limit, Biaya & Info"} /><span aria-hidden="true">{expanded ? "▴" : "▾"}</span></button>}
      <section id={`${id}-details`} className={`border-t border-border text-sm ${spot && !expanded ? "max-lg:hidden" : ""}`}>
      <div className="flex gap-4 border-b border-border px-4" role="tablist" aria-label={t(spot ? "Detail Spot" : "Detail Futures")}>
        {labels.map((label, index) => <button key={label} type="button" role="tab" id={`${id}-tab-${index}`} aria-controls={`${id}-panel-${index}`} aria-selected={active === index} tabIndex={active === index ? 0 : -1} onClick={() => setActive(index)} onKeyDown={(event) => {
          const target = event.key === "Home" ? 0 : event.key === "End" ? labels.length - 1 : event.key === "ArrowRight" ? (index + 1) % labels.length : event.key === "ArrowLeft" ? (index + labels.length - 1) % labels.length : -1;
          if (target < 0) return;
          event.preventDefault();
          setActive(target);
          document.getElementById(`${id}-tab-${target}`)?.focus();
        }} className="h-9 border-b-2 border-transparent font-semibold text-muted-foreground aria-selected:border-foreground aria-selected:text-foreground">{t(label)}</button>)}
      </div>
      {labels.map((label, index) => (
        <div key={label} role="tabpanel" id={`${id}-panel-${index}`} aria-labelledby={`${id}-tab-${index}`} hidden={active !== index} tabIndex={0}>
          {index === 0 ? children(specs) : index === 1 ? (
            <div className="space-y-2 p-4 text-xs leading-4">
              {fees.map(({ text, text2 }) => <p key={text} className="text-muted-foreground">{text}: {text2}</p>)}
            </div>
          ) : (
            <div className="space-y-3 p-4 text-xs leading-4">
              <h3 className="font-semibold">{bitcoin ? t("Tentang Bitcoin") : en ? `About ${base}` : `Tentang ${base}`}</h3>
              <p>{bitcoin ? t("Bitcoin (BTC) adalah aset kripto yang diperkenalkan pada 2009. Transaksi dicatat di blockchain Bitcoin. Satu BTC dapat dibagi menjadi 100 juta satoshi.") : symbol}</p>
              {bitcoin ? <a className="inline-block font-semibold text-primary hover:underline" href="https://bitcoin.org/id/"><Copy text={"Website resmi ↗"} /></a>
                : <span className="inline-block font-semibold">{en ? "Official website" : "Website resmi"}: {unavailable}</span>}
              <h3 className="font-semibold"><Copy text={"Statistik Aset"} /></h3>
              <dl className="space-y-1">{["Kapitalisasi Pasar", "Nilai Terdilusi Penuh", "Suplai yang Beredar", "Suplai Maksimum", "Volume Global (24 Jam)", "Total Nilai Terkunci"].map(label => <div key={label} className="flex justify-between gap-2"><dt>{t(label)}</dt><dd>{bitcoin && label === "Suplai Maksimum" ? t("21 juta BTC") : unavailable}</dd></div>)}</dl>
              <p className="text-muted-foreground">{en ? "Live asset statistics are unavailable. Trading crypto assets involves significant risk." : "Statistik aset live belum tersedia. Perdagangan aset kripto berisiko tinggi."}</p>
            </div>
          )}
        </div>
      ))}
      </section>
    </>
  );
}
