"use client";

import { useEffect, useId, useRef, useState } from "react";
import { accountApi } from "../../lib/api";
import { useLocale } from "./locale";

const cardTitle = "Muani Futures";
const muted = "#a5aab0";
const surface = "#070808";
const dash = "—";
const captions = {
  id: ["Yuk, trading bareng di Muani.", "Gabung dan jelajahi market di Muani.", "Temukan peluangmu di Muani.", "Mulai perjalanan tradingmu di Muani."],
  en: ["Come trade with us on Muani.", "Join us and explore markets on Muani.", "Find your next opportunity on Muani.", "Start your trading journey on Muani."],
};

export type PositionShareSnapshot = {
  pair: string; side: "Long" | "Short"; time: string; marginMode: string | null;
  leverage: string | null; roe: string | null; pnl: string | null; pnlIdr: string | null; entry: string | null; mark: string | null;
};

export default function PositionShare({ snapshot, captionIndex, sameSession, onClose, onReplay }: {
  snapshot: PositionShareSnapshot; captionIndex: number; sameSession: () => boolean; onClose: () => void; onReplay: () => void;
}) {
  const locale = useLocale();
  const en = locale === "en";
  const id = useId();
  const dialog = useRef<HTMLDialogElement>(null);
  const logo = useRef<HTMLImageElement>(null);
  const art = useRef<HTMLImageElement>(null);
  const transfer = useRef(0);
  const [username, setUsername] = useState<string | null>();
  const [show, setShow] = useState({ leverage: true, pnl: true, prices: true, username: true });
  const [status, setStatus] = useState<"copied" | "manual" | "download" | "failed">();
  const { pair, side, time, marginMode, leverage, roe, pnl, entry, mark } = snapshot;
  const title = en ? "Share position" : "Bagikan posisi";
  const caption = captions[locale][captionIndex % captions[locale].length];
  const name = (show.username ? username : null) || (en ? "Futures position" : "Posisi Futures");
  const nameLoading = show.username && username === undefined;
  const details = [marginMode, side, show.leverage ? leverage : null].filter(Boolean).join(" · ");
  const rate = show.leverage ? roe ?? dash : null;
  const pnlLabel = en ? "Unrealized PnL" : "PnL belum terealisasi";
  const amount = show.pnl ? pnl ?? dash : null;
  const idr = show.pnl ? snapshot.pnlIdr : null;
  const prices = show.prices ? [[en ? "Entry price" : "Harga entri", entry ?? dash],
    [en ? "Current price (Mark)" : "Harga sekarang (Mark)", mark ?? dash]] : [];
  const options = [["leverage", "Leverage & ROE"], ["pnl", en ? "PnL amount" : "Jumlah PnL"],
    ["prices", en ? "Prices" : "Harga"], ["username", en ? "Username" : "Nama pengguna"]] as const;
  const text = [cardTitle, name, `${pair} · ${details}`, time,
    ...(rate ? [`ROE: ${rate}`] : []), ...(amount ? [`${pnlLabel}: ${amount}`, ...(idr ? [idr] : [])] : []),
    ...prices.map(([label, value]) => `${label}: ${value}`), caption].join("\n");

  useEffect(() => {
    if (!sameSession()) return;
    if (!dialog.current?.open) dialog.current?.showModal();
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(8000)]);
    // Use only the username, once per dialog; never export the profile response.
    void accountApi<{ username?: unknown }>("profile", {}, signal).then(profile =>
      typeof profile?.username === "string" ? profile.username.replace(/[\p{Cc}\p{Bidi_Control}]/gu, " ").trim() : ""
    ).catch(() => "").then(value => {
      if (!controller.signal.aborted && sameSession() && dialog.current?.open) setUsername(value && value.length <= 193 ? value : null);
    });
    return () => controller.abort();
  }, [sameSession]);

  const canExport = () => !!dialog.current?.open && sameSession() && !nameLoading;
  async function copy() {
    if (!canExport()) return;
    const request = ++transfer.current;
    let result: "copied" | "manual" = "copied";
    try { await navigator.clipboard.writeText(text); } catch { result = "manual"; }
    if (request === transfer.current && canExport()) setStatus(result);
  }

  async function download() {
    if (!canExport()) return;
    const request = ++transfer.current;
    await Promise.allSettled([logo.current?.decode(), art.current?.decode()]);
    if (request !== transfer.current || !canExport()) return;
    const link = document.createElement("a");
    try {
      const canvas = document.createElement("canvas");
      canvas.width = 960;
      canvas.height = 520;
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("Canvas unavailable");
      // ponytail: fixed 2× card; keep the export local and share the preview's text, not its DOM.
      ctx.scale(2, 2);
      ctx.roundRect(0, 0, 480, 260, 12);
      ctx.clip();
      ctx.fillStyle = surface;
      ctx.fillRect(0, 0, 480, 260);
      if (art.current?.naturalWidth) ctx.drawImage(art.current, 306, 68, 162, 169);
      if (logo.current?.naturalWidth) ctx.drawImage(logo.current, 356, 16, 104, 26);
      const line = (value: string, x: number, y: number, font: string, color = "#f4f5f7", width = 206) => {
        ctx.font = `${font} Arial, sans-serif`;
        ctx.textBaseline = "top";
        ctx.fillStyle = color;
        ctx.fillText(value, x, y, width);
      };
      if (!logo.current?.naturalWidth) line(cardTitle, 356, 23, "700 14px", "#f4f5f7", 104);
      line(name, 20, 16, "600 14px", "#f4f5f7", 320);
      line(time, 20, 35, "11px", muted);
      line(`${pair} · ${details}`, 20, 77, "600 12px", side === "Long" ? "#43d9ad" : "#ff7871", 440);
      if (rate) {
        line("ROE", 20, 101, "11px", muted);
        line(rate, 20, 115, "700 40px");
      }
      if (amount) {
        const y = rate ? 164 : 101;
        line(pnlLabel, 20, y, "11px", muted);
        line(amount, 20, y + 15, "600 14px");
        if (idr) line(idr, 20, y + 33, "11px", muted);
      }
      prices.forEach(([label, value], i) => {
        line(label, 242, 102 + i * 42, "11px", muted);
        line(value, 242, 117 + i * 42, "600 14px");
      });
      ctx.fillStyle = "#ffffff33";
      ctx.fillRect(20, 216, 440, 1);
      line(caption, 20, 230, "600 11px", muted, 440);
      link.href = canvas.toDataURL("image/png");
      link.download = "muani-ringkasan-posisi.png";
      link.hidden = true;
      dialog.current?.append(link);
      link.click();
      setStatus("download");
    } catch { setStatus("failed"); }
    finally { link.remove(); }
  }

  return <dialog ref={dialog} className="fa-dialog" data-sheet="share" closedby="any" aria-labelledby={`${id}-title`} onClose={onClose}>
    <header className="fa-share-header">
      <h2 id={`${id}-title`} className="sr-only">{title}</h2>
      <button type="button" className="fa-dismiss" aria-label={en ? "Close dialog" : "Tutup dialog"} onClick={() => dialog.current?.close()}>
        <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" aria-hidden="true"><path d="m6 6 12 12M18 6 6 18" /></svg>
      </button>
    </header>
    <div className="fa-share">
      <article className="fa-share-preview" data-side={side} aria-label={en ? "Card preview" : "Pratinjau kartu"}>
        <img ref={art} className="fa-share-art" src="/assets/rasio/svg/position-share-arrow.svg" width={162} height={169} alt="" />
        <div className="fa-share-brand">
          <div className="min-w-0"><p className="fa-share-name" title={nameLoading ? undefined : name}>{nameLoading ? (en ? "Loading username…" : "Memuat nama pengguna…") : name}</p><p className="fa-share-muted">{time}</p></div>
          <img ref={logo} src="/assets/rasio/svg/muani-light.svg" width={104} height={26} alt="Muani" />
        </div>
        <p className="fa-share-pair"><span>{pair}</span><strong>{details}</strong></p>
        <div className="fa-share-values">
          <dl>
            {rate && <div><dt>ROE</dt><dd className="fa-share-roe" data-wide={rate.length > 8 || undefined}>{rate}</dd></div>}
            {amount && <div><dt>{pnlLabel}</dt><dd>{amount}{idr && <small className="fa-share-muted block font-normal">{idr}</small>}</dd></div>}
          </dl>
          {!!prices.length && <dl>{prices.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}</dl>}
        </div>
        <footer>{caption}</footer>
      </article>
      <fieldset className="fa-share-options">
        <legend>{en ? "Choose what to share" : "Pilih informasi yang ingin dibagikan"}</legend>
        <div>{options.map(([key, label]) => <label key={key}>
          <input type="checkbox" checked={show[key]} onChange={event => {
            const checked = event.currentTarget.checked;
            transfer.current++;
            setShow(previous => ({ ...previous, [key]: checked }));
            setStatus(undefined);
          }} />{label}
        </label>)}</div>
      </fieldset>
      <div>
        <div className="fa-share-actions" role="group" aria-label={en ? "Sharing options" : "Opsi berbagi"}>
          <button type="button" disabled={nameLoading} aria-label={en ? "Copy summary" : "Salin ringkasan"} onClick={() => void copy()}>
            <span aria-hidden="true"><svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round"><rect x="8" y="8" width="12" height="12" rx="2"/><path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2"/></svg></span>
            {en ? "Copy" : "Salin"}
          </button>
          <button type="button" disabled={nameLoading} aria-label={en ? "Download PNG" : "Unduh PNG"} onClick={() => void download()}>
            <span aria-hidden="true"><svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round"><path d="M12 3v13m-5-5 5 5 5-5M3 17v2a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-2"/></svg></span>
            {en ? "Download" : "Unduh"}
          </button>
          <button type="button" aria-haspopup="dialog" aria-label={en ? "Replay position" : "Replay posisi"} onClick={() => { if (sameSession()) onReplay(); }}>
            <span aria-hidden="true"><svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round"><path d="M4 3v6h6M4 9a8 8 0 1 1-.3 6M11 9l4 3-4 3Z"/></svg></span>
            Replay
          </button>
        </div>
        <p role="status" className="fa-share-status">{status === "copied" ? (en ? "Summary copied." : "Ringkasan disalin.")
          : status === "manual" ? (en ? "Copy the text below manually." : "Salin teks di bawah secara manual.")
          : status === "download" ? (en ? "Download requested." : "Unduhan diminta.")
          : status === "failed" ? (en ? "Could not download the card." : "Kartu tidak dapat diunduh.") : ""}</p>
        {status === "manual" && <textarea className="fa-share-text" rows={4} aria-label={en ? "Position summary" : "Ringkasan posisi"} value={text} readOnly onFocus={event => event.currentTarget.select()} />}
      </div>
    </div>
  </dialog>;
}
