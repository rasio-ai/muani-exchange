"use client";

import { useEffect, useId, useRef, useState } from "react";
import { accountApi, type FuturesReplayOrder, type FuturesWallet } from "../../lib/api";
import { positionSide, nonnegative } from "../../lib/futures";
import { positionTimeline, withReplayCandles, type Replay, type ReplayTarget, type ReplayAnchor } from "../../lib/futures-replay";
import { loadSwapReplayCandles } from "../../lib/spot-feed";
import { useLocale } from "./locale";
import { drawReplay, hitReplay, replayEvent } from "./replay-canvas";

const millis = 8000;
const number = new Intl.NumberFormat("en-US", { maximumFractionDigits: 8 });
const money = new Intl.NumberFormat("en-US", { maximumFractionDigits: 2, signDisplay: "exceptZero" });
const time = new Intl.DateTimeFormat("en-GB", { dateStyle: "medium", timeStyle: "medium", timeZone: "Asia/Jakarta" });
const button = "min-h-11 rounded-md border border-border px-3 font-semibold hover:bg-color-005 disabled:opacity-50";
const getTheme = () => document.documentElement.dataset.theme === "light";
const videoType = () => typeof MediaRecorder !== "undefined" && typeof HTMLCanvasElement.prototype.captureStream === "function"
  ? ["video/webm;codecs=vp8", "video/webm", "video/mp4"].find(type => MediaRecorder.isTypeSupported(type)) : undefined;

export default function PositionReplay({ target, sameSession, onClose }: { target: ReplayTarget; sameSession: () => boolean; onClose: () => void }) {
  const en = useLocale() === "en";
  const id = useId();
  const dialog = useRef<HTMLDialogElement>(null);
  const canvas = useRef<HTMLCanvasElement>(null);
  const abortVideo = useRef<AbortController>(null);
  const [replay, setReplay] = useState<Replay>();
  const [error, setError] = useState<string>();
  const [revision, retry] = useState(0);
  const [index, setIndex] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [speed, setSpeed] = useState(1);
  const [hover, setHover] = useState<number>();
  const [exportNote, setExportNote] = useState("");
  const [exporting, setExporting] = useState(false);
  const [canExport, setCanExport] = useState(false);

  useEffect(() => {
    const panel = dialog.current;
    if (!panel?.open && sameSession()) panel?.showModal();
    setCanExport(!!videoType());
    const stop = () => abortVideo.current?.abort();
    panel?.addEventListener("close", stop);
    return () => { panel?.removeEventListener("close", stop); stop(); };
  }, [sameSession]);

  useEffect(() => {
    if (!sameSession()) return;
    const controller = new AbortController();
    const signal = AbortSignal.any([controller.signal, AbortSignal.timeout(15000)]);
    void (async () => {
      const rows = await accountApi<FuturesReplayOrder[]>("futures-replay-history", { symbol: target.symbol }, signal);
      let anchor: ReplayAnchor;
      if ("position" in target) {
        signal.throwIfAborted();
        if (!sameSession()) return;
        const data = await accountApi<FuturesWallet[]>("futures-wallets", undefined, signal);
        const wallet = data.find(w => w.id === target.position.walletId && w.symbol === target.symbol);
        const position = wallet && positionSide(wallet, target.side);
        if (!position || !wallet || !position.volume) throw new Error("incomplete_history");
        anchor = { symbol: target.symbol, side: target.side, end: target.position.end,
          position: { lots: position.volume, share: nonnegative(wallet.share), entry: position.entry, mark: target.position.mark } };
      } else anchor = { ...target, end: Date.now() };
      signal.throwIfAborted();
      if (!sameSession()) return;
      const timeline = positionTimeline(rows, anchor);
      const bars = await loadSwapReplayCandles(timeline.symbol, timeline.resolution, timeline.start, timeline.end, signal);
      signal.throwIfAborted();
      if (sameSession()) setReplay(withReplayCandles(timeline, bars));
    })().catch(reason => { if (!controller.signal.aborted && sameSession()) setError(reason instanceof Error ? reason.message : "unavailable"); });
    return () => controller.abort();
  }, [target, sameSession, revision]);

  const end = (replay?.frames.length ?? 1) - 1;
  const interval = replay ? Math.max(20, millis / end / speed) : 0;
  useEffect(() => {
    if (!playing || !replay || index === end) return;
    const timer = setTimeout(() => {
      if (!dialog.current?.open || !sameSession()) { setPlaying(false); return; }
      setIndex(index + 1);
      if (index + 1 === end) setPlaying(false);
    }, interval);
    return () => clearTimeout(timer);
  }, [playing, replay, index, end, interval, sameSession]);

  useEffect(() => {
    const node = canvas.current;
    const ctx = node?.getContext("2d");
    if (!node || !ctx || !replay) return;
    const paint = () => {
      const { width, height } = node.getBoundingClientRect();
      if (!width || !height) return;
      const ratio = Math.min(window.devicePixelRatio || 1, 2);
      node.width = Math.ceil(width * ratio);
      node.height = Math.ceil(height * ratio);
      ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
      drawReplay(ctx, width, height, replay, index, en, getTheme(), hover);
    };
    const resize = new ResizeObserver(paint);
    const theme = new MutationObserver(paint);
    resize.observe(node);
    theme.observe(document.documentElement, { attributeFilter: ["data-theme"] });
    paint();
    return () => { resize.disconnect(); theme.disconnect(); };
  }, [replay, index, en, hover]);

  async function download() {
    const mimeType = videoType();
    if (!mimeType || !replay || abortVideo.current || !sameSession() || !dialog.current?.open) return;
    const controller = new AbortController();
    const { signal } = controller;
    const light = getTheme(), data = replay;
    abortVideo.current = controller;
    setExporting(true);
    setExportNote("");
    setPlaying(false);
    let stream: MediaStream | undefined;
    let recorder: MediaRecorder | undefined;
    let animation = 0;
    let timeout: ReturnType<typeof setTimeout> | undefined;
    try {
      const output = document.createElement("canvas");
      output.width = 960; output.height = 540;
      const ctx = output.getContext("2d");
      if (!ctx) throw new Error("canvas");
      ctx.setTransform(1.5, 0, 0, 1.5, 0, 0);
      stream = output.captureStream(30);
      recorder = new MediaRecorder(stream, { mimeType });
      const encoder = recorder;
      const video = await new Promise<Blob>((resolve, reject) => {
        const chunks: Blob[] = [];
        encoder.ondataavailable = event => { if (event.data.size) chunks.push(event.data); };
        encoder.onerror = () => reject(new Error("encoder"));
        encoder.onstop = () => resolve(new Blob(chunks, { type: encoder.mimeType || mimeType }));
        signal.addEventListener("abort", () => reject(new Error("stopped")), { once: true });
        // Leave room for long timelines and frame scheduling without dropping candles.
        timeout = setTimeout(() => reject(new Error("timeout")), 10_000 + Math.max(millis, data.frames.length * 80));
        drawReplay(ctx, 640, 360, data, 0, en, light);
        encoder.start();
        // Step through every frame; preserve each event even if browser rendering slows down.
        let frame = 0, next = performance.now() + 400;
        const interval = Math.max(42, millis / (data.frames.length - 1));
        const draw = (now: number) => {
          if (signal.aborted || !dialog.current?.open || !sameSession()) { controller.abort(); return; }
          if (now >= next) {
            if (frame === data.frames.length - 1) { encoder.stop(); return; }
            drawReplay(ctx, 640, 360, data, ++frame, en, light);
            next = now + (frame === data.frames.length - 1 ? 700 : interval);
          }
          animation = requestAnimationFrame(draw);
        };
        animation = requestAnimationFrame(draw);
      });
      if (!video.size) throw new Error("empty");
      if (signal.aborted || !dialog.current?.open || !sameSession()) return;
      const url = URL.createObjectURL(video);
      const link = document.createElement("a");
      try {
        link.href = url;
        link.download = `muani-replay-${data.symbol.replace("/", "-")}.${video.type.startsWith("video/mp4") ? "mp4" : "webm"}`;
        link.hidden = true;
        dialog.current.append(link);
        link.click();
        setExportNote(en ? "Download started." : "Unduhan dimulai.");
      } finally { link.remove(); setTimeout(() => URL.revokeObjectURL(url), 10000); }
    } catch {
      if (!signal.aborted && sameSession()) setExportNote(en ? "Video could not be made. Keep this tab in front and try again." : "Video gagal dibuat. Biarkan tab ini aktif lalu coba lagi.");
    } finally {
      cancelAnimationFrame(animation);
      clearTimeout(timeout);
      if (recorder && recorder.state !== "inactive") recorder.stop();
      stream?.getTracks().forEach(track => track.stop());
      abortVideo.current = null;
      if (!signal.aborted && sameSession()) setExporting(false);
    }
  }

  const frame = replay?.frames[hover ?? index];
  const close = () => { abortVideo.current?.abort(); dialog.current?.close(); };
  const shown = (n: number | null) => n === null ? "—" : number.format(n);
  const errorText = error === "incomplete_history" ? (en ? "Cannot verify the full position timeline. Missing fills or order times are not guessed." : "Riwayat posisi tidak bisa diverifikasi. Waktu eksekusi atau fill yang belum jelas tidak ditebak.")
    : error === "partial_close" ? (en ? "This fill only reduced the position. Select the fill that closed the entire position." : "Fill ini hanya mengurangi posisi. Pilih fill yang menutup seluruh posisi.")
    : error === "no_candles" ? (en ? "No complete candles during this position." : "Tidak ada candle lengkap selama posisi ini.")
    : error === "range_too_long" ? (en ? "Position duration exceeds this replay’s 300-day limit." : "Durasi posisi melebihi batas replay 300 hari.")
    : (en ? "Replay could not be loaded." : "Replay belum bisa dimuat.");
  return <dialog ref={dialog} className="fa-replay-dialog" data-sheet="replay" aria-labelledby={id} onClose={onClose}>
    <h2 id={id} className="font-semibold">{en ? "Position replay" : "Replay posisi"}</h2>
    <button type="button" className="fa-dismiss" aria-label={en ? "Close replay" : "Tutup replay"} onClick={close}>×</button>
    {!replay ? <div className="grid gap-3 py-6">
      <p className="text-sm text-muted-foreground" role="status">{error ? errorText : (en ? "Loading executions and candles…" : "Memuat eksekusi dan candle…")}</p>
      {error && !["no_candles", "incomplete_history", "partial_close", "range_too_long"].includes(error) && <button className={`${button} justify-self-start`} onClick={() => { setError(undefined); retry(value => value + 1); }}>{en ? "Retry" : "Coba lagi"}</button>}
    </div> : <div className="fa-replay-body">
      <p className="text-muted-foreground">{en ? "Candle playback. Times are approximate; PnL can differ from historical mark PnL. No fees or funding." : "Replay per candle. Waktu eksekusi perkiraan; PnL bisa berbeda dari mark historis. Belum termasuk biaya dan funding."}</p>
      <canvas ref={canvas} className="fa-replay-canvas" role="img" aria-label={en ? "Position replay price chart" : "Grafik harga replay posisi"}
        onPointerMove={event => {
          if (playing || event.pointerType === "touch") return;
          const box = event.currentTarget.getBoundingClientRect();
          setHover(hitReplay(event.clientX - box.left, box.width, replay, index));
        }} onPointerLeave={() => setHover(undefined)} />
      <div className="fa-replay-controls">
        <button type="button" className={button} onClick={() => { if (!playing && index === end) setIndex(0); setHover(undefined); setPlaying(!playing); }}>{playing ? (en ? "Pause" : "Jeda") : (en ? "Play" : "Putar")}</button>
        <input className="fa-replay-seek" type="range" min={0} max={end} value={index} aria-label={en ? "Replay timeline" : "Linimasa replay"}
          aria-valuetext={`${time.format(replay.frames[index].time)} WIB`} onChange={event => { setPlaying(false); setHover(undefined); setIndex(event.currentTarget.valueAsNumber); }} />
        <select className={button} value={speed} aria-label={en ? "Playback speed" : "Kecepatan replay"} onChange={event => setSpeed(Number(event.currentTarget.value))}>
          {[0.5, 1, 2].map(value => <option key={value} value={value}>{value}×</option>)}
        </select>
      </div>
      {frame && <dl className="fa-replay-readout">
        <div><dt>{replayEvent(frame.kind, en)} · {replay.resolution === "1D" ? "1D" : `${replay.resolution}m`}</dt><dd>{time.format(frame.time)} WIB</dd></div>
        {frame.bar ? ["Open", "High", "Low", "Close"].map((label, i) => <div key={label}><dt>{label}</dt><dd>{shown(frame.bar![i + 1])}</dd></div>) : <div><dt>{en ? "Price" : "Harga"}</dt><dd>{shown(frame.price)} USDT</dd></div>}
        <div><dt>{replay.closed && (hover ?? index) === end ? (en ? "Recorded realized PnL" : "PnL terealisasi tercatat")
          : (en ? "Estimated PnL" : "Estimasi PnL")}</dt><dd>{frame.pnl === null ? "—" : `${money.format(frame.pnl)} USDT`}</dd></div>
      </dl>}
      {replay.missing > 0 && <p className="text-muted-foreground">{replay.missing} {en ? "missing candles shown as gaps." : "candle tidak tersedia; bagian itu dibiarkan kosong."}</p>}
      <div className="flex flex-wrap items-center gap-3">
        {canExport && <button type="button" className={button} disabled={exporting} onClick={() => void download()}>{exporting ? (en ? "Making video…" : "Membuat video…") : (en ? "Download video" : "Unduh video")}</button>}
        <p role="status" className="text-muted-foreground">{exportNote || (!canExport ? (en ? "Video export is unavailable in this browser." : "Ekspor video tidak didukung browser ini.") : exporting ? (en ? "Keep this tab visible." : "Biarkan tab ini aktif.") : "")}</p>
      </div>
    </div>}
  </dialog>;
}
