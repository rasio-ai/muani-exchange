import type { Replay, ReplayFrame } from "../../lib/futures-replay";

const palette = {
  light: { surface: "#ffffff", ink: "#111827", muted: "#475569", grid: "#e2e8f0", up: "#00836b", down: "#bf2929" },
  dark: { surface: "#151517", ink: "#f4f5f7", muted: "#a5aab0", grid: "#38393d", up: "#16b391", down: "#fa554b" },
};
const money = new Intl.NumberFormat("en-US", { maximumFractionDigits: 2, signDisplay: "exceptZero" });
const axis = new Intl.NumberFormat("en-US", { maximumSignificantDigits: 5 });
const clock = new Intl.DateTimeFormat("en-GB", { day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit", timeZone: "Asia/Jakarta" });
const left = 16, right = 70;
const span = (replay: Replay) => Math.max(1, replay.end - replay.start);
const xAt = (time: number, width: number, replay: Replay) => left + (time - replay.start) / span(replay) * (width - left - right);
const chartTime = (frame: ReplayFrame) => frame.bar ? (frame.bar[0] + frame.time) / 2 : frame.time;

export function replayEvent(kind: ReplayFrame["kind"], en: boolean) {
  return (en ? { entry: "Entry", add: "Add", reduce: "Reduce", exit: "Exit", protection: "TP/SL", snapshot: "Snapshot", candle: "Candle" }
    : { entry: "Entri", add: "Tambah", reduce: "Kurangi", exit: "Tutup", protection: "TP/SL", snapshot: "Snapshot", candle: "Candle" })[kind];
}

export function hitReplay(clientX: number, width: number, replay: Replay, index: number) {
  if (clientX < left || clientX > width - right || index < 0) return undefined;
  let nearest = 0;
  for (let i = 1; i <= index; i++) {
    if (Math.abs(xAt(chartTime(replay.frames[i]), width, replay) - clientX) < Math.abs(xAt(chartTime(replay.frames[nearest]), width, replay) - clientX)) nearest = i;
  }
  return nearest;
}

export function drawReplay(ctx: CanvasRenderingContext2D, width: number, height: number, replay: Replay, index: number, en: boolean, light: boolean, hoverIndex?: number) {
  const { surface, ink, muted, grid, up, down } = palette[light ? "light" : "dark"];
  const frame = replay.frames[index];
  ctx.fillStyle = surface;
  ctx.fillRect(0, 0, width, height);
  if (!frame || width <= left + right || height < 220) return;
  ctx.lineWidth = 1;
  const text = (value: string, x: number, y: number, font: string, color = ink, limit = width - 32) => {
    ctx.font = `${font} Inter, Arial, sans-serif`;
    ctx.fillStyle = color;
    ctx.textBaseline = "top";
    ctx.fillText(value, x, y, limit);
  };
  const line = (x: number, y: number, x2: number, y2: number, color: string) => {
    ctx.strokeStyle = color;
    ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x2, y2); ctx.stroke();
  };
  const final = replay.closed && index === replay.frames.length - 1;
  text("Muani Futures", left, 13, "600 13px");
  text(`${replay.symbol} · ${replay.side} · ${final ? en ? "Closed" : "Ditutup" : en ? "Open" : "Terbuka"}`, left, 35, "600 14px");
  text(final ? en ? "Recorded realized PnL" : "PnL terealisasi tercatat" : en ? "Estimated PnL" : "Estimasi PnL", left, 57, "12px", muted);
  text(frame.pnl === null ? "—" : `${money.format(frame.pnl)} USDT`, left, 74, "700 30px");

  const top = 124, bottom = height - 66, edge = width - right;
  const visible = replay.frames.slice(0, index + 1);
  const prices = visible.flatMap(f => f.bar ? [f.bar[2], f.bar[3]] : f.price !== null ? [f.price] : []);
  const low = Math.min(...prices), high = Math.max(...prices);
  const margin = high > low ? (high - low) * 0.12 : Math.max(high * 0.002, Number.MIN_VALUE);
  const min = Math.max(0, low - margin), max = high + margin;
  text(en ? "Market candles · USDT" : "Candle pasar · USDT", left, 108, "11px", muted);
  if (max > min && Number.isFinite(max) && bottom > top) {
    const y = (price: number) => bottom - (price - min) / (max - min) * (bottom - top);
    for (let i = 0; i <= 3; i++) {
      const level = min + (max - min) * i / 3, pos = Math.round(y(level)) + 0.5;
      line(left, pos, edge, pos, grid);
      text(axis.format(level), edge + 6, pos - 5, "10px", muted, right - 10);
    }
    const bodyWidth = Math.min(16, Math.max(1, (edge - left) * replay.step / span(replay) * 0.65));
    for (const f of visible) {
      if (!f.bar) continue;
      const [, open, high, low, close] = f.bar;
      const x = xAt(chartTime(f), width, replay), rise = close >= open, color = rise ? up : down;
      line(x, y(high), x, y(low), color);
      const barTop = y(Math.max(open, close)), height = Math.max(1, Math.abs(y(close) - y(open)));
      // Hollow rises, solid falls; shape carries direction in addition to color.
      ctx.fillStyle = rise && bodyWidth >= 3 ? surface : color;
      ctx.fillRect(x - bodyWidth / 2, barTop, bodyWidth, height);
      if (rise && bodyWidth >= 3) { ctx.strokeStyle = color; ctx.strokeRect(x - bodyWidth / 2, barTop, bodyWidth, height); }
    }
    for (const f of visible) {
      if (f.kind === "candle" || f.kind === "snapshot" || f.price === null) continue;
      const x = xAt(f.time, width, replay), at = y(f.price);
      ctx.beginPath();
      ctx.arc(x, at, 4, 0, 2 * Math.PI);
      ctx.fillStyle = f.kind === "entry" || f.kind === "add" ? ink : surface;
      ctx.fill(); ctx.strokeStyle = ink; ctx.stroke();
      if (f === frame || f.kind === "entry") text(replayEvent(f.kind, en), x - Math.min(32, Math.max(0, x - edge + 35)), Math.max(top, at - 19), "600 10px", ink, 44);
    }
    if (hoverIndex !== undefined && hoverIndex <= index) {
      const hover = replay.frames[hoverIndex];
      const x = xAt(chartTime(hover), width, replay);
      line(x, top, x, bottom, muted);
      text(clock.format(hover.time), left, bottom + 4, "10px", muted);
    } else {
      const from = clock.format(replay.start), current = clock.format(frame.time);
      text(from, left, bottom + 4, "10px", muted);
      if (current !== from && edge - left >= 160) {
        ctx.textAlign = "right";
        text(current, edge, bottom + 4, "10px", muted);
        ctx.textAlign = "left";
      }
    }
  }
  text(en ? "Approx. fill times · Before fees and funding" : "Jam fill perkiraan · Sebelum biaya dan funding", left, height - 38, "11px", muted);
  text(replay.missing ? (en ? `${replay.missing} market candles missing` : `${replay.missing} candle pasar tidak tersedia`) : (en ? "Position replay · Not a trade receipt" : "Replay posisi · Bukan bukti transaksi"), left, height - 22, "10px", muted);
}
