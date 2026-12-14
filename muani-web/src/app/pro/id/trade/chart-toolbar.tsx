"use client";

import { useEffect, useId, useRef, useState, type ReactNode } from "react";
import { useLocale } from "../../../components/locale";
import { FUTURES_MA_PERIODS } from "../../../../lib/futures";
import SpotIntervals, { type SpotResolution } from "./_components/spot-intervals";
import { ChartViews, type ChartMode } from "./_components/tradingview-reference";
import "./chart-toolbar.css";

export function ScrollRow({ label, children }: { label: string; children: ReactNode }) {
  const en = useLocale() === "en";
  const id = useId();
  const rail = useRef<HTMLDivElement>(null);
  const [edges, setEdges] = useState({ left: false, right: false });
  const update = () => {
    const row = rail.current;
    const left = Boolean(row?.clientWidth && row.scrollLeft > 1);
    const right = Boolean(row?.clientWidth && row.scrollWidth - row.clientWidth - row.scrollLeft > 1);
    setEdges(previous => previous.left === left && previous.right === right ? previous : { left, right });
  };
  useEffect(() => {
    const row = rail.current;
    if (!row?.firstElementChild) return;
    const observer = new ResizeObserver(update);
    observer.observe(row);
    observer.observe(row.firstElementChild);
    return () => observer.disconnect();
  }, []);
  return <div className="terminal-scroll-row">
    {(["left", "right"] as const).map(side => {
      const enabled = edges[side];
      return <button key={side} type="button" aria-controls={id} aria-disabled={!enabled} tabIndex={enabled ? 0 : -1}
        className={`${side === "left" ? "order-first" : "order-last"} w-5 shrink-0 text-center text-muted-foreground hover:text-foreground ${enabled ? "cursor-pointer" : "pointer-events-none opacity-0 focus-visible:opacity-100"}`}
        aria-label={en ? `Scroll ${label} ${side}` : `Geser ${label} ke ${side === "left" ? "kiri" : "kanan"}`}
        onClick={() => { if (enabled && rail.current) rail.current.scrollBy({ left: (side === "left" ? -1 : 1) * rail.current.clientWidth }); }}>
        <span aria-hidden="true">{side === "left" ? "‹" : "›"}</span>
      </button>;
    })}
    <div ref={rail} id={id} role="group" aria-label={label} tabIndex={0} onScroll={update} dir="ltr" className="min-w-0 flex-1 overflow-x-auto whitespace-nowrap [scrollbar-width:none]">
      <div className="w-max">{children}</div>
    </div>
  </div>;
}

export default function ChartToolbar({ resolution, onInterval, mode, onMode, tvSymbol, showMA, onToggleMA, tools }: {
  resolution: SpotResolution; onInterval: (value: SpotResolution) => void;
  mode: ChartMode; onMode: (mode: ChartMode) => void; tvSymbol?: string;
  showMA: boolean; onToggleMA: () => void; tools?: ReactNode;
}) {
  const en = useLocale() === "en";
  return <div className="terminal-chart-bar">
    <ScrollRow label={en ? "chart intervals" : "interval grafik"}>
      <SpotIntervals resolution={resolution} onChange={onInterval} terminal />
    </ScrollRow>
    {mode !== "depth" && <button type="button" className="terminal-ma-toggle" aria-pressed={showMA}
      aria-label={en ? "Moving averages (5, 10, 15, 30)" : "Moving average (5, 10, 15, 30)"}
      title={`MA ${FUTURES_MA_PERIODS.join(" / ")} · Close · Offset 0`} onClick={onToggleMA}>MA</button>}
    <ChartViews mode={mode} onChange={onMode} tvSymbol={tvSymbol} en={en} />
    {tools}
  </div>;
}
