"use client";

import { useEffect, useId, useRef, useState, type CSSProperties } from "react";
import { useCopy, useLocale } from "./locale";
import type { FuturesSizeUnit } from "../../lib/futures";

export type TicketSetting = { kind: "margin"; value: "FIXED" | "CROSSED" }
  | { kind: "leverage"; value: number } | { kind: "unit"; value: FuturesSizeUnit };

export default function FuturesTicketSettings({ kind, symbol, base, pattern, leverage, levels = [], unit = "base", shared = "unknown", blocked, estimatedMax, onConfirm, onClose }: {
  kind: TicketSetting["kind"]; symbol?: string; base?: string; pattern: "FIXED" | "CROSSED" | ""; leverage?: number;
  levels?: number[]; unit?: FuturesSizeUnit; shared?: "enabled" | "unknown" | "legacy"; blocked: string; estimatedMax?: (level: number) => string;
  onConfirm?: (setting: TicketSetting) => void; onClose: () => void;
}) {
  const t = useCopy();
  const en = useLocale() === "en";
  const id = useId();
  const dialog = useRef<HTMLDialogElement>(null);
  const cancel = useRef<HTMLButtonElement>(null);
  const [mode, setMode] = useState(pattern);
  const [levelText, setLevelText] = useState(String(leverage ?? levels[0] ?? ""));
  const [size, setSize] = useState(unit);
  const level = /^[1-9]\d*$/.test(levelText) ? Number(levelText) : NaN;
  const index = levels.indexOf(level);
  const last = levels.length - 1;
  const cursor = index < 0 ? Math.max(0, levels.indexOf(leverage ?? 0)) : index;
  const setLevelAt = (i: number) => setLevelText(String(levels[i]));
  const percent = (i: number) => last > 0 ? Math.max(0, i) * 100 / last : 0;
  const ticks = Array.from({ length: Math.min(6, levels.length) }, (_, i) => Math.round(i * last / Math.max(1, Math.min(5, last))));
  const draft: TicketSetting | null = kind === "margin" ? (mode ? { kind, value: mode } : null)
    : kind === "leverage" ? (index >= 0 ? { kind, value: level } : null) : { kind, value: size };
  const unchanged = kind === "margin" ? mode === pattern : kind === "leverage" ? level === leverage : size === unit;
  const leverageIssue = kind === "leverage" && index < 0 ? (levels.length ? (en ? "Choose a leverage supported by this contract." : "Pilih leverage yang didukung kontrak ini.")
    : (en ? "Leverage options unavailable." : "Pilihan leverage belum tersedia.")) : "";
  const issue = kind === "unit" ? "" : blocked || leverageIssue;
  const pair = symbol?.replace("/", "");
  const title = kind === "margin" ? `${en ? "Margin mode" : "Mode Margin"}${pair ? ` ${pair}` : ""}`
    : kind === "leverage" ? (en ? "Adjust leverage" : "Sesuaikan leverage") : (en ? "Futures unit settings" : "Pengaturan unit Futures");
  const units: [FuturesSizeUnit, string, string][] = [
    ["contracts", en ? "Quantity · Contracts" : "Jumlah · Kontrak", en ? "Enter the number of contracts directly." : "Masukkan jumlah kontrak secara langsung."],
    ["base", `${en ? "Quantity" : "Jumlah"} · ${base}`, en ? `Position size measured in ${base}.` : `Ukuran posisi dalam ${base}.`],
    ["margin", en ? "Margin · USDT" : "Biaya · USDT", en ? "Initial margin for the order, excluding the opening fee." : "Margin awal order, belum termasuk biaya buka posisi."],
    ["notional", en ? "Position value · USDT" : "Nilai · USDT", en ? "Position value at the mark price, before dividing by leverage." : "Nilai posisi pada harga mark, sebelum dibagi leverage."],
  ];
  const margins = [
    ["CROSSED", "Cross", shared === "enabled" ? t("Risiko likuidasi Cross dihitung untuk seluruh akun bersama, bukan per kontrak.")
      : shared === "unknown" ? t("Saldo Futures bersama belum tersedia.")
      : en ? "Long and short positions on this contract share the balance in its Futures wallet. A liquidation may affect both sides." : "Posisi Long dan Short pada kontrak ini berbagi saldo dompet Futures kontrak tersebut. Likuidasi dapat berdampak pada kedua sisi."],
    ["FIXED", "Isolated", en ? "Each side is evaluated using its own position margin. Liquidation on one side does not automatically close the other." : "Risiko setiap sisi dihitung dari margin posisinya sendiri. Likuidasi pada satu sisi tidak otomatis menutup sisi lainnya."],
  ] as const;
  const selected = <span aria-hidden="true" className="order-preview-check">✓</span>;
  const close = () => dialog.current?.close();

  useEffect(() => {
    const panel = dialog.current;
    if (!panel?.open) panel?.showModal();
    cancel.current?.focus();
  }, []);

  return <dialog ref={dialog} aria-labelledby={id} onClose={onClose} className="order-preview-confirm" data-kind={kind} data-position-leverage={onConfirm ? undefined : true}>
      <button ref={kind === "margin" ? cancel : undefined} type="button" aria-label={t("Tutup")} className="order-preview-dismiss" onClick={close}>×</button>
      <h2 id={id}>{title}</h2>
      {kind === "margin" ? <>
        <div className="order-preview-margin-options" role="group" aria-label={en ? "Choose margin mode" : "Pilih mode margin"}>
          {margins.map(([value, label, detail]) => <button key={value} type="button" className="order-preview-choice" aria-label={label} aria-describedby={`${id}-${value}`} aria-pressed={mode === value} onClick={() => setMode(value)}>
            {label}<span id={`${id}-${value}`} className="order-preview-margin-detail">{detail}</span>{mode === value && selected}
          </button>)}
        </div>
        <div className="order-preview-margin-notes">
          {margins.map(([value, label, detail]) => <p key={value}><strong>{label}: </strong>{detail}</p>)}
        </div>
      </> : kind === "leverage" ? <div className="order-preview-leverage">
        <p>{en ? "One leverage setting applies to both Long and Short on this contract." : "Satu pengaturan leverage berlaku untuk Long dan Short pada kontrak ini."}</p>
        <h3>{pair}{pattern && <> · {pattern === "FIXED" ? "Isolated" : "Cross"}</>}</h3>
        {!onConfirm ? <p className="order-preview-leverage-current">{en ? "Current leverage" : "Leverage saat ini"}<strong>{leverage ? `${leverage}x` : "—"}</strong></p> : <>
        <div className="grid gap-2">
          <label htmlFor={`${id}-level`}>Leverage</label>
          <div className="order-preview-leverage-field">
            <span aria-hidden="true">Leverage</span>
            <div className="order-preview-leverage-value">
              <input id={`${id}-level`} type="text" inputMode="numeric" autoComplete="off" maxLength={3} value={levelText} disabled={!levels.length}
                aria-invalid={!!leverageIssue} onChange={event => setLevelText(event.currentTarget.value)} /><span aria-hidden="true">x</span>
            </div>
            <div className="order-preview-steppers">
              <button type="button" aria-label={t("Tambah leverage")} disabled={cursor >= last} onClick={() => setLevelAt(cursor + 1)}>▴</button>
              <button type="button" aria-label={t("Kurangi leverage")} disabled={cursor <= 0} onClick={() => setLevelAt(cursor - 1)}>▾</button>
            </div>
          </div>
        </div>
        <div className="order-preview-rail" style={{ "--order-percent": `${percent(cursor)}%` } as CSSProperties}>
          <div className="order-preview-marks" aria-hidden="true">{ticks.map(i => <span key={i} style={{ left: `${percent(i)}%` }} data-filled={i <= cursor} />)}</div>
          <input type="range" min={0} max={Math.max(1, last)} step={1} value={cursor} disabled={last < 1}
            className="order-preview-range" aria-label={en ? "Choose leverage" : "Pilih leverage"} aria-valuetext={levels[cursor] ? `${levels[cursor]}x` : "—"} onChange={event => setLevelAt(event.currentTarget.valueAsNumber)} />
        </div>
        <div className="order-preview-steps">{ticks.map(i => <button key={i} type="button" aria-pressed={i === index} onClick={() => setLevelAt(i)}>{levels[i]}x</button>)}</div>
        {estimatedMax && <dl className="order-preview-estimates tabular-nums"><div><dt>{en ? "Est. maximum opening size" : "Maksimum pembukaan setelah penyesuaian leverage"}</dt>
          <dd>{index >= 0 ? estimatedMax(level) : "—"}</dd></div></dl>}
        <p className={level > 10 ? "order-preview-warning" : undefined}>{t("Leverage lebih tinggi memungkinkan posisi lebih besar, tetapi meningkatkan risiko likuidasi.")}</p>
        </>}
      </div> : <div className="order-preview-unit-options" role="group" aria-label={en ? "Choose entry unit" : "Pilih unit entry"}>
        {units.map(([value, label, detail]) => <button key={value} type="button" className="order-preview-choice" data-unit={value} aria-pressed={size === value} onClick={() => setSize(value)}>
          <strong>{label}</strong><span className="order-preview-unit-detail">{detail}</span>{size === value && selected}
        </button>)}
        <p>{en ? "Orders use whole contracts. Changing the unit clears the amount." : "Order memakai kontrak bulat. Mengganti unit akan mengosongkan jumlah."}</p>
      </div>}
      {issue && <p className="order-preview-setting-issue" role="status">{issue}</p>}
      <div className="order-preview-dialog-buttons">
        {kind !== "margin" && <button ref={cancel} type="button" onClick={close}>{t(onConfirm ? "Batalkan" : "Tutup")}</button>}
        {onConfirm && <button type="button" disabled={!draft || unchanged || !!issue} onClick={() => {
          if (!draft || unchanged || issue) return;
          close();
          onConfirm(draft);
        }}>{t("Konfirmasi")}</button>}
      </div>
  </dialog>;
}
