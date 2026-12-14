"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import type { Chart, KLineData, Period, Styles, DeepPartial } from "klinecharts";
import { FUTURES_MA_PERIODS, type futuresEntryLines } from "../../../../../lib/futures";
import type { SpotResolution } from "./spot-intervals";
import { loadSpotHistory } from "../../../../../lib/spot-feed";

export type SpotChartBar = readonly [number, number, number, number, number, number];
type EntryLines = ReturnType<typeof futuresEntryLines>;
type Props = { bars: readonly SpotChartBar[]; fx: number | null; resolution: SpotResolution; symbol: string; currency?: "IDR" | "USDT" | "USD" | "JPY"; pairLabel?: string; volumeUnit?: string; priceScale?: number; market?: "market" | "swap"; reference?: boolean;
  showMA?: boolean; entryLines?: EntryLines; showVolume?: boolean; table?: boolean; en?: boolean };
const noEntryLines: EntryLines = [];
const maColors = { light: ["#257de0", "#c9531a", "#009d86", "#994f9a"], dark: ["#338ced", "#db632b", "#00a888", "#9a4597"] };
const maId = "muani-futures-ma";
const entryGroup = "muani-futures-entry";
const entryFormat = new Intl.NumberFormat("en-US", { maximumFractionDigits: 8 });

const periods: Record<SpotResolution, Period> = {
  "1": { type: "minute", span: 1 }, "3": { type: "minute", span: 3 }, "5": { type: "minute", span: 5 },
  "15": { type: "minute", span: 15 }, "30": { type: "minute", span: 30 },
  "60": { type: "hour", span: 1 }, "120": { type: "hour", span: 2 }, "180": { type: "hour", span: 3 },
  "240": { type: "hour", span: 4 }, "360": { type: "hour", span: 6 }, "720": { type: "hour", span: 12 },
  "1D": { type: "day", span: 1 }, "3D": { type: "day", span: 3 },
  "1W": { type: "week", span: 1 }, "2W": { type: "week", span: 2 }, "1M": { type: "month", span: 1 },
};
const timezone = "Asia/Jakarta";
const price = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 0 });
const fractionalPrice = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 8 });
const volume = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 8 });
const date = new Intl.DateTimeFormat("id-ID", { timeZone: timezone, dateStyle: "medium", timeStyle: "short" });
const englishDate = new Intl.DateTimeFormat("en-GB", { timeZone: timezone, dateStyle: "medium", timeStyle: "short" });

export function chartData(bars: readonly SpotChartBar[], fx: number | null): KLineData[] {
  if (fx === null || !Number.isFinite(fx) || fx <= 0) return [];
  const byTime = new Map<number, KLineData>();
  for (const [timestamp, o, h, l, c, amount] of bars) {
    const open = o * fx, high = h * fx, low = l * fx, close = c * fx;
    if (Number.isSafeInteger(timestamp) && timestamp >= 0 && timestamp <= 8.64e15 &&
      [open, high, low, close, amount].every(Number.isFinite) && low > 0 && low <= Math.min(open, close) &&
      high >= Math.max(open, close) && amount >= 0) byTime.set(timestamp, { timestamp, open, high, low, close, volume: amount });
  }
  return [...byTime.values()].sort((a, b) => a.timestamp - b.timestamp);
}

function chartStyles(host: HTMLElement): DeepPartial<Styles> {
  const css = getComputedStyle(host);
  const token = (name: string) => css.getPropertyValue(name).trim();
  const up = token("--accent"), down = token("--color-004"), neutral = token("--muted-foreground"), border = token("--border");
  const colors = { upColor: up, downColor: down, noChangeColor: neutral };
  return {
    grid: { horizontal: { color: border }, vertical: { color: border } },
    candle: {
      bar: { ...colors, upBorderColor: up, downBorderColor: down, noChangeBorderColor: neutral,
        upWickColor: up, downWickColor: down, noChangeWickColor: neutral },
      priceMark: { high: { show: false }, low: { show: false }, last: { ...colors } },
      tooltip: { showRule: "follow_cross", title: { template: "{name} · {period}", color: neutral }, legend: { color: neutral } },
    },
    indicator: { bars: [colors], tooltip: { showRule: "follow_cross", title: { color: neutral }, legend: { color: neutral } } },
    xAxis: { axisLine: { color: border }, tickText: { color: neutral } },
    yAxis: { axisLine: { color: border }, tickText: { color: neutral } },
  };
}

export function SpotChart({ bars, fx, resolution, symbol, currency = "IDR", pairLabel, volumeUnit, priceScale, market = "market", reference = false, showMA = false, entryLines = noEntryLines, showVolume = true, table = false, en = false }: Props) {
  const base = symbol.split("/")[0];
  const pair = pairLabel ?? `${base}/${currency}`;
  const lastClose = bars.at(-1)?.[4];
  const pricePrecision = currency !== "IDR" ? priceScale ?? 2 : lastClose !== undefined && fx !== null && lastClose * fx < 1 ? 8 : 0;
  const quotePrice = currency !== "IDR" ? new Intl.NumberFormat("en-US", { minimumFractionDigits: pricePrecision, maximumFractionDigits: pricePrecision }) : undefined;
  const host = useRef<HTMLDivElement>(null);
  const sync = useRef<((data: KLineData[], rate: number | null) => void) | null>(null);
  const data = useMemo(() => chartData(bars, fx), [bars, fx]);
  const latest = data.at(-1);
  const hasCandles = Boolean(latest);
  const snapshot = useRef({ data, fx });
  const decorations = useRef({ showMA, entries: hasCandles ? entryLines : noEntryLines });
  const syncDecorations = useRef<(restyle?: boolean) => void>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    decorations.current = { showMA, entries: hasCandles ? entryLines : noEntryLines };
    syncDecorations.current?.();
  }, [showMA, entryLines, hasCandles]);

  useEffect(() => {
    snapshot.current = { data, fx };
    sync.current?.(data, fx);
  }, [data, fx]);

  useEffect(() => {
    const node = host.current;
    if (!node || table) return;
    let stopped = false;
    let chart: Chart | null = null;
    let dispose: (() => void) | undefined;
    let update: ((bar: KLineData) => void) | undefined;
    let historyRequest: AbortController | undefined;
    let history: SpotChartBar[] = [];
    let exhausted = false;
    let last = snapshot.current;
    const resize = () => {
      if (node.clientWidth && node.clientHeight) chart?.resize();
    };
    const sizes = new ResizeObserver(resize);
    let watermark: HTMLImageElement | undefined;
    let rasio: HTMLImageElement | undefined;
    const updateWatermark = () => {
      const light = document.documentElement.dataset.theme === "light";
      if (watermark) watermark.src = light ? "/assets/rasio/svg/muani-dark.svg" : "/assets/rasio/svg/muani-light.svg";
      if (rasio) rasio.style.filter = light ? "none" : "brightness(0) invert(1)";
    };
    const theme = new MutationObserver(() => {
      chart?.setStyles(chartStyles(node));
      syncDecorations.current?.(true);
      updateWatermark();
    });

    void import("klinecharts").then(lib => {
      if (stopped) return;
      chart = lib.init(node, { timezone, styles: chartStyles(node), thousandsSeparator: { sign: currency !== "IDR" ? "," : "." },
        layout: { yAxis: { scrollZoomEnabled: true } }, hotkey: { enabled: true } });
      if (!chart) { setFailed(true); return; }
      setFailed(false);
      dispose = () => lib.dispose(node);
      const root = chart.getDom();
      if (root) { root.tabIndex = 0; root.setAttribute("aria-label", en ? `Interactive candlestick chart ${pair}` : `Grafik candle interaktif ${pair}`); }
      // KLineCharts sizes this widget to the candle plot, excluding the axes and volume pane.
      const plot = chart.getDom("candle_pane", "main");
      if (plot) {
        watermark = document.createElement("img");
        watermark.alt = "";
        watermark.width = 640;
        watermark.height = 160;
        Object.assign(watermark.style, { display: "block", width: "100%", height: "auto" });
        rasio = document.createElement("img");
        rasio.src = "/assets/rasio/svg/rasio.svg";
        rasio.alt = "";
        rasio.width = 122;
        rasio.height = 32;
        Object.assign(rasio.style, { width: "min(76px, 65%)", height: "auto" });
        const credit = document.createElement("div");
        credit.textContent = "By";
        Object.assign(credit.style, { display: "flex", alignItems: "center", justifyContent: "center", gap: "5px",
          width: "100%", fontSize: "11px", fontWeight: "600", color: "var(--foreground)" });
        credit.append(rasio);
        const brand = document.createElement("div");
        brand.setAttribute("aria-hidden", "true");
        Object.assign(brand.style, { position: "absolute", inset: "0", margin: "auto", width: "min(40%, 240px)",
          height: "fit-content", display: "grid", gap: "4px", opacity: "0.08", pointerEvents: "none" });
        brand.append(watermark, credit);
        updateWatermark();
        plot.prepend(brand);
      }
      chart.setScrollEnabled(true);
      chart.setZoomEnabled(true);
      chart.setSymbol({ ticker: symbol, name: pair, pricePrecision, volumePrecision: 6 });
      chart.setPeriod(periods[resolution]);
      last = snapshot.current;
      chart.setDataLoader({
        getBars: async ({ type, timestamp, callback }) => {
          if (type === "init") {
            const first = last.data[0]?.timestamp ?? 0;
            callback([...chartData(history, last.fx).filter(bar => bar.timestamp < first), ...last.data],
              { forward: last.data.length > 0 && !exhausted, backward: false });
            return;
          }
          if (type !== "forward" || timestamp === null || exhausted) { callback([], false); return; }
          const request = new AbortController();
          historyRequest = request;
          const timeout = setTimeout(() => request.abort(), 8_000);
          try {
            const rows = await loadSpotHistory(symbol, resolution, request.signal, timestamp, market, reference);
            if (stopped || historyRequest !== request) return;
            if (request.signal.aborted) { callback([], { forward: true, backward: false }); return; }
            const older = rows.filter(bar => bar[0] < timestamp);
            exhausted = !older.length;
            history = [...older, ...history];
            callback(chartData(older, last.fx), { forward: !exhausted, backward: false });
          } catch {
            if (!stopped && historyRequest === request) callback([], { forward: true, backward: false });
          } finally {
            clearTimeout(timeout);
            if (historyRequest === request) historyRequest = undefined;
          }
        },
        subscribeBar: ({ callback }) => { update = callback; },
        unsubscribeBar: () => { update = undefined; },
      });
      if (showVolume) chart.createIndicator("VOL");
      if (market === "swap") {
        const chartInstance = chart;
        const lineStyles = () => ({ lines: maColors[document.documentElement.dataset.theme === "light" ? "light" : "dark"].map((color, i) => ({
          color, size: 2, style: i % 2 ? "dashed" as const : "solid" as const, dashedValue: i === 1 ? [4, 3] : [8, 4],
        })) });
        const addMA = () => chartInstance.createIndicator({ id: maId, name: "MA", paneId: "candle_pane", calcParams: [...FUTURES_MA_PERIODS], styles: lineStyles() }, true);
        const entryOverlay = "muaniAverageEntry";
        lib.registerOverlay<{ label: string; color: string; ink: string; background: string; side: "Long" | "Short" }>({
          name: entryOverlay, totalStep: 2, lock: true,
          createPointFigures: ({ overlay, coordinates, bounding, yAxis }) => {
            const y = coordinates[0]?.y;
            if (y === undefined || !Number.isFinite(y)) return [];
            const { label, color, ink, background, side } = overlay.extendData;
            // ponytail: handle two entry labels; stack more only if additional levels are shown.
            const clampY = (value: number) => Math.min(bounding.height - 12, Math.max(32, value));
            let labelY = clampY(y);
            const longPrice = side === "Short" ? chartInstance.getOverlays({ id: `${entryGroup}-Long` })[0]?.points[0]?.value : undefined;
            if (longPrice !== undefined && yAxis) {
              const longY = clampY(yAxis.convertToPixel(longPrice));
              if (Math.abs(labelY - longY) < 18) labelY = longY + (longY + 18 < bounding.height - 12 ? 18 : -18);
            }
            const prefix = y < 0 ? "↑ " : y > bounding.height ? "↓ " : "";
            const tag = { type: "text", attrs: { x: 8, y: labelY, text: prefix + label, baseline: "middle" },
              styles: { style: "stroke_fill", color: ink, backgroundColor: background, family: "Inter, sans-serif", size: 11, weight: 600,
                paddingLeft: 5, paddingRight: 5, borderSize: 1, borderColor: color, borderRadius: 4 }, ignoreEvent: true };
            return y >= 0 && y <= bounding.height ? [{ type: "line", attrs: { coordinates: [{ x: 0, y }, { x: bounding.width, y }] },
              styles: { color, size: 1, style: "dashed", dashedValue: side === "Long" ? [6, 4] : [3, 3] }, ignoreEvent: true }, tag] : tag;
          },
        });
        let shown = false;
        let drawn = "";
        syncDecorations.current = (restyle = false) => {
          const { showMA: visible, entries } = decorations.current;
          if (visible && !shown) shown = Boolean(addMA());
          else if (!visible && shown) { chartInstance.removeIndicator({ id: maId }); shown = false; }
          else if (shown && restyle) chartInstance.overrideIndicator({ id: maId, name: "MA", styles: lineStyles() });
          const signature = entries.map(({ side, price }) => `${side}:${price}`).join("|");
          if (drawn === signature && !restyle) return;
          drawn = signature;
          chartInstance.removeOverlay({ groupId: entryGroup });
          const css = getComputedStyle(node);
          const ink = css.getPropertyValue("--foreground").trim(), background = css.getPropertyValue("--background").trim();
          for (const { side, price } of entries) chartInstance.createOverlay({ id: `${entryGroup}-${side}`, groupId: entryGroup, name: entryOverlay, paneId: "candle_pane", lock: true,
            points: [{ value: price }], extendData: { side, label: `${side} · Avg Entry ${entryFormat.format(price)} USDT`, ink, background,
              color: css.getPropertyValue(side === "Long" ? "--accent" : "--color-004").trim() } });
        };
        syncDecorations.current();
      }
      sync.current = (next, rate) => {
        const tail = last.data.at(-1);
        const newTail = next.at(-1);
        if (tail && newTail && newTail.timestamp < tail.timestamp) return;
        const rateChanged = rate !== last.fx;
        last = { data: next, fx: rate };
        if (!newTail && !tail) return;
        if (!tail || !update || !newTail || rateChanged || next[0].timestamp > tail.timestamp) {
          historyRequest?.abort();
          historyRequest = undefined;
          const anchor = chart && tail && newTail && chart.getVisibleRange().to < chart.getDataList().length
            ? chart.getDataList()[chart.getVisibleRange().from]?.timestamp : undefined;
          const x = anchor === undefined ? undefined : (chart?.convertToPixel({ timestamp: anchor }) as { x?: number })?.x;
          chart?.resetData();
          if (x !== undefined && chart && chart.getDataList().some(bar => bar.timestamp === anchor)) {
            const after = (chart.convertToPixel({ timestamp: anchor }) as { x?: number }).x;
            if (after !== undefined) chart.scrollByDistance(x - after);
          }
          return;
        }
        // Update only the forming candle/new bars so polling does not reset pan or zoom.
        for (const bar of next) if (bar.timestamp > tail.timestamp || bar.timestamp === tail.timestamp &&
          (bar.open !== tail.open || bar.high !== tail.high || bar.low !== tail.low || bar.close !== tail.close || bar.volume !== tail.volume)) update(bar);
      };
      sizes.observe(node);
      theme.observe(document.documentElement, { attributes: true, attributeFilter: ["data-theme"] });
      resize();
    }).catch(() => { if (!stopped) setFailed(true); });

    return () => {
      stopped = true;
      historyRequest?.abort();
      sync.current = null;
      syncDecorations.current = null;
      sizes.disconnect();
      theme.disconnect();
      dispose?.();
    };
  }, [resolution, symbol, pair, pricePrecision, market, reference, currency, showVolume, table, en]);

  const rows = latest && <table className="whitespace-nowrap text-left tabular-nums">
    <caption className="sr-only">{en ? `OHLC data for ${pair}` : `Data OHLC ${pair}`}</caption>
    <thead><tr>{[en ? "Time (WIB)" : "Waktu (WIB)", ...(en ? ["Open", "High", "Low", "Close"] : ["Buka", "Tertinggi", "Terendah", "Tutup"]).map(name => `${name} (${currency})`),
      ...(showVolume ? [`Volume (${volumeUnit ?? base})`] : [])].map(label => <th key={label} scope="col" className="px-2 py-1">{label}</th>)}</tr></thead>
    <tbody>{data.slice().reverse().map(bar => <tr key={bar.timestamp}>
      <td className="px-2 py-1"><time dateTime={new Date(bar.timestamp).toISOString()}>{(en ? englishDate : date).format(bar.timestamp)}</time></td>
      {[bar.open, bar.high, bar.low, bar.close].map((value, i) => <td key={i} className="px-2 py-1">{(quotePrice ?? (value < 1 ? fractionalPrice : price)).format(value)}</td>)}
      {showVolume && <td className="px-2 py-1">{volume.format(bar.volume ?? 0)}</td>}
    </tr>)}</tbody>
  </table>;
  if (table) return <div className="absolute inset-0 overflow-auto border-t border-border p-2 text-xs" role="region" aria-label={en ? `OHLC table ${pair}` : `Tabel OHLC ${pair}`} tabIndex={0}>{rows}</div>;
  return (
    <section className="absolute inset-0 overflow-hidden border-t border-border bg-background" aria-label={en ? `Chart ${pair}` : `Grafik ${pair}`}>
      {latest && <time className="sr-only" data-candle-time dateTime={new Date(latest.timestamp).toISOString()}>{(en ? englishDate : date).format(latest.timestamp)}</time>}
      <div ref={host} className="absolute inset-0" data-spot-kline />
      {latest && !failed && entryLines.length > 0 && <ul className="sr-only" aria-label="Futures entry prices">
        {entryLines.map(({ side, price }) => <li key={side}>{side} · Avg Entry {entryFormat.format(price)} USDT</li>)}
      </ul>}
      {latest && !failed && showMA && <div className="pointer-events-none absolute start-2 top-2 flex max-w-[90%] flex-wrap gap-x-3 gap-y-1 text-[11px] text-foreground" aria-label="Moving averages: Close, offset 0">
        {FUTURES_MA_PERIODS.map((period, index) => <span key={period} className="flex items-center gap-1.5 bg-background px-1">
          <span aria-hidden="true" className="ma-line w-3 border-t-2" style={{ borderTopStyle: index % 2 ? "dashed" : "solid",
            borderColor: `light-dark(${maColors.light[index]}, ${maColors.dark[index]})` }} />MA {period}
        </span>)}
      </div>}
      {(failed || !latest) && <p role="status" className="pointer-events-none absolute inset-0 grid place-items-center p-4 text-sm text-muted-foreground">
        {failed ? (en ? "Chart unavailable." : "Grafik gagal dimuat.") : fx ? (en ? "No chart data." : "Data grafik belum tersedia.") : (en ? "USDT/IDR rate unavailable." : "Kurs USDT/IDR belum tersedia.")}
      </p>}
      {latest && <details className="sr-only focus-within:not-sr-only focus-within:absolute focus-within:inset-x-0 focus-within:top-0 focus-within:z-10 focus-within:max-h-full focus-within:overflow-auto focus-within:bg-background focus-within:p-2 focus-within:text-xs">
        <summary>{en ? "Data table" : "Tabel data"} {pair}</summary>
        {rows}
      </details>}
    </section>
  );
}
