"use client";

import { useId, useRef, useState } from "react";
import { flushSync } from "react-dom";
import { useCopy, useLocale } from "./locale";
import { readFuturesPreferences, saveFuturesPreferences } from "../../lib/futures";

type Panel = "funding" | "settings" | "tutorial";

export default function FuturesMore() {
  const t = useCopy();
  const en = useLocale() === "en";
  const id = useId();
  const menu = useRef<HTMLDivElement>(null);
  const dialog = useRef<HTMLDialogElement>(null);
  const [panel, setPanel] = useState<Panel>("funding");
  const [insurance, setInsurance] = useState(false);
  const [draft, setDraft] = useState([true, true, true, true]);
  const labels = en ? ["Confirm Closing Orders", "Confirm TP/SL", "Show Stop Loss Reminder", "Confirm Opening Orders"]
    : ["Konfirmasi Order Penutupan", "Konfirmasi TP/SL", "Tampilkan Pengingat Stop Loss", "Konfirmasi Order Pembukaan"];
  const title = panel === "funding" ? en ? "Funding & Insurance History" : "Riwayat Funding & Asuransi" : panel === "settings" ? en ? "Preferences" : "Preferensi" : en ? "Introduction & Tutorial" : "Pengenalan & Tutorial";
  const item = "block w-full rounded-sm px-3 py-2 text-left font-semibold hover:bg-color-005";
  function show(next: Panel) {
    flushSync(() => {
      setPanel(next);
      setInsurance(false);
      setDraft(Array.from(readFuturesPreferences(), value => value === "1"));
    });
    menu.current?.hidePopover();
    dialog.current?.showModal();
  }

  return (
    <>
      <button type="button" aria-label={en ? "Futures chart options" : "Opsi grafik Futures"} popoverTarget={`${id}-menu`} className="terminal-preferences grid size-7 place-items-center rounded-sm text-muted-foreground hover:bg-color-005" onClick={(event) => {
        const box = event.currentTarget.getBoundingClientRect();
        if (menu.current) Object.assign(menu.current.style, {
          top: `${Math.min(box.bottom + 4, Math.max(8, document.documentElement.clientHeight - 200))}px`,
          right: `${Math.max(8, document.documentElement.clientWidth - box.right)}px`,
        });
      }}>
        <svg aria-hidden="true" viewBox="0 0 24 24" className="size-5" fill="currentColor"><circle cx="12" cy="6" r="1.8" /><circle cx="12" cy="12" r="1.8" /><circle cx="12" cy="18" r="1.8" /></svg>
      </button>
      <div ref={menu} id={`${id}-menu`} popover="auto" className="fixed inset-auto m-0 max-h-[min(192px,calc(100dvh-16px))] w-54 overflow-auto rounded-sm border border-border bg-background p-1.5 text-sm text-muted-foreground shadow-lg">
        <button type="button" className={item} onClick={() => show("funding")}>{en ? "Funding & Insurance" : "Funding & Asuransi"}</button>
        <button type="button" className={item} onClick={() => show("settings")}>{en ? "Preferences" : "Preferensi"}</button>
        <button type="button" className={item} onClick={() => show("tutorial")}>{en ? "Introduction & Tutorial" : "Pengenalan & Tutorial"}</button>
      </div>
      <dialog ref={dialog} aria-labelledby={`${id}-title`} className="mx-auto my-auto max-h-[calc(100dvh-24px)] w-[min(480px,calc(100%-24px))] overflow-auto rounded-lg border border-border bg-background text-foreground shadow-xl backdrop:bg-black/80">
        <div className="flex items-center justify-between px-6 py-4">
          <h2 id={`${id}-title`} className="font-semibold">{title}</h2>
          <button type="button" aria-label={t("Tutup")} className="grid size-8 place-items-center rounded-sm text-2xl hover:bg-color-005" onClick={() => dialog.current?.close()}>×</button>
        </div>
        {panel === "funding" ? (
          <>
            <div role="group" aria-label={en ? "History type" : "Jenis riwayat"} className="flex gap-4 border-b border-border px-6 text-sm font-medium">
              {([false, true] as const).map((value) => <button key={String(value)} type="button" aria-pressed={insurance === value} onClick={() => setInsurance(value)} className="border-b-2 border-transparent py-2 text-muted-foreground aria-pressed:border-foreground aria-pressed:text-foreground">{value ? en ? "Insurance" : "Asuransi" : "Funding"}</button>)}
            </div>
            <div className="grid gap-4 px-6 pb-6 pt-4 text-xs leading-4">
              <div>
                <h3 className="mb-2 font-semibold">{insurance ? en ? "What is the Insurance Fund?" : "Apa Itu Dana Asuransi?" : en ? "What is the Funding Rate?" : "Apa Itu Nilai Funding?"}</h3>
                <p>{insurance ? en ? "A shared fund that covers losses when a position defaults." : "Dana bersama untuk menutup kerugian posisi gagal bayar." : en ? "Periodic payments between long and short traders keep Futures prices close to Spot prices. At a positive rate, longs pay shorts." : "Pembayaran berkala antara trader long dan short untuk menjaga harga Futures mendekati Spot. Jika nilai positif, posisi long membayar posisi short."}</p>
              </div>
              <div className="max-h-60 overflow-auto">
                <table className="w-full tabular-nums"><thead className="sticky top-0 bg-background"><tr><th scope="col" className="py-2 text-left">{en ? "TIME" : "WAKTU"}</th><th scope="col" className="py-2 text-right">{insurance ? en ? "USDT BALANCE" : "SALDO USDT" : en ? "FUNDING RATE" : "NILAI FUNDING"}</th></tr></thead><tbody className="text-muted-foreground">
                  <tr><td colSpan={2} className="py-3">{insurance ? (en ? "Insurance history is unavailable." : "Riwayat asuransi belum tersedia.") : (en ? "Funding history is unavailable." : "Riwayat funding belum tersedia.")}</td></tr>
                </tbody></table>
              </div>
            </div>
          </>
        ) : panel === "settings" ? (
          <div className="grid gap-4 px-6 pb-6 pt-2 text-sm">
            {labels.map((label, i) => <label key={label} className="flex items-center justify-between gap-3">{label}<input type="checkbox" className="accent-primary" checked={draft[i]} onChange={(event) => { const checked = event.currentTarget.checked; setDraft(draft.map((value, index) => index === i ? checked : value)); }} /></label>)}
            <p className="text-xs text-muted-foreground">{en ? "Preferences are saved in this browser." : "Preferensi disimpan di browser ini."}</p>
            <button type="button" className="h-10 rounded-sm bg-primary font-semibold text-white" onClick={() => { saveFuturesPreferences(draft.map(Number).join("")); dialog.current?.close(); }}>{t("Konfirmasi")}</button>
          </div>
        ) : (
          <div className="px-6 pb-6 text-sm">
            <p>{en ? "Futures let you take long or short positions. Leverage magnifies gains and losses; a position can be liquidated if its margin falls too low." : "Futures memungkinkan posisi long atau short. Leverage memperbesar laba dan rugi; posisi bisa dilikuidasi jika marginnya terlalu rendah."}</p>
          </div>
        )}
      </dialog>
    </>
  );
}
