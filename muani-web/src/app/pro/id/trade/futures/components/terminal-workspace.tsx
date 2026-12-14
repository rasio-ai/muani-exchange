"use client";

import { useEffect, useRef, useState, useSyncExternalStore, type CSSProperties, type ReactNode } from "react";
import { useLocale } from "../../../../../components/locale";

// Ported from the provided Bitget demo-workspace. The slots contain Muani components only.
const desktopDefault = ["chart", "book", "order"] as const;
const mobileDefault = ["order", "book"] as const;
const mobileQuery = "(max-width: 916px)";
type Panel = (typeof desktopDefault)[number];

function subscribeMobile(update: () => void) {
  const query = window.matchMedia(mobileQuery);
  query.addEventListener("change", update);
  return () => query.removeEventListener("change", update);
}

export function useTerminalMobile() {
  return useSyncExternalStore(subscribeMobile, () => window.matchMedia(mobileQuery).matches, () => false);
}

type MobileView = "trade" | "chart";

export default function TerminalWorkspace({ market, chart, book, order, positions, view, onView }: Record<Panel | "market" | "positions", ReactNode> & {
  view: MobileView; onView: (view: MobileView) => void;
}) {
  const en = useLocale() === "en";
  const labels = { market: en ? "Market" : "Pasar", chart: en ? "Chart" : "Grafik", book: en ? "Order book" : "Buku order", order: "Order", positions: en ? "Positions" : "Posisi" };
  const mobile = useTerminalMobile();
  const [editing, setEditing] = useState(false);
  const [desktopOrder, setDesktopOrder] = useState<readonly Panel[]>(desktopDefault);
  const [mobileOrder, setMobileOrder] = useState<readonly Panel[]>(mobileDefault);
  const [width, setWidth] = useState({ book: 100, order: 100 });
  const [status, setStatus] = useState("");
  const [dropTarget, setDropTarget] = useState<Panel | null>(null);
  const dragged = useRef<Panel | null>(null);
  const restoreFocus = useRef<HTMLButtonElement | null>(null);
  const slots: readonly Panel[] = mobile ? mobileDefault : desktopDefault;
  const panelOrder = mobile ? mobileOrder : desktopOrder;
  const content = { chart, book, order };

  useEffect(() => {
    restoreFocus.current?.focus();
    restoreFocus.current = null;
  }, [desktopOrder, mobileOrder]);

  function swap(from: Panel, to: Panel) {
    if (!editing || from === to || !panelOrder.includes(from) || !panelOrder.includes(to)) return;
    (mobile ? setMobileOrder : setDesktopOrder)(panelOrder.map(panel => panel === from ? to : panel === to ? from : panel));
    setStatus(en ? `${labels[from]} and ${labels[to]} swapped.` : `${labels[from]} bertukar tempat dengan ${labels[to]}.`);
  }

  return <div className="demo-workspace" data-view={view} data-editing={editing || undefined} style={{
    "--demo-book-scale": width.book / 100, "--demo-order-scale": width.order / 100,
  } as CSSProperties}>
    <div className="demo-workspace__grid">
      <section className="demo-workspace__panel" data-panel="market" data-slot="market" aria-label={labels.market}>{market}</section>
      <div className="demo-workspace__toolbar">
        <div className="demo-workspace__views" role="group" aria-label={en ? "Mobile view" : "Tampilan seluler"}>
          <button type="button" aria-pressed={view === "trade"} onClick={() => onView("trade")}>Trading</button>
          <button type="button" aria-pressed={view === "chart"} onClick={() => onView("chart")}>{labels.chart}</button>
        </div>
        <button type="button" className="demo-workspace__edit" aria-expanded={editing} onClick={() => { setEditing(!editing); if (!editing) onView("trade"); }}>
          <span>{editing ? en ? "Done" : "Selesai" : en ? "Edit layout" : "Atur tata letak"}</span>
          {!editing && <><svg className="demo-workspace__edit-mobile" aria-hidden="true" width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M10 9.999h4v4h-4v-4zm7 0h4v4h-4v-4zm-14 0h4v4H3v-4z" /></svg>
            <svg className="demo-workspace__edit-desktop" aria-hidden="true" width="16" height="16" viewBox="0 0 16 16" fill="none" stroke="currentColor"><rect x="2" y="3" width="12" height="10" rx="1"/><path d="M9 3v10M2 9h7"/></svg></>}
        </button>
        {editing && <>
          <button type="button" onClick={() => { setDesktopOrder(desktopDefault); setMobileOrder(mobileDefault); setWidth({ book: 100, order: 100 }); setStatus(en ? "Layout reset." : "Tata letak dikembalikan."); }}>{en ? "Reset layout" : "Reset tata letak"}</button>
          <div className="demo-workspace__sizes">{(["book", "order"] as const).map((column, index) => <label key={column}>
            {en ? `${index ? "Right" : "Middle"} column width` : `Lebar kolom ${index ? "kanan" : "tengah"}`}
            <input type="range" min={75} max={135} step={5} value={width[column]} aria-valuetext={`${width[column]}%`} onChange={event => setWidth({ ...width, [column]: event.currentTarget.valueAsNumber })} />
            <span aria-hidden="true">{width[column]}%</span>
          </label>)}</div>
        </>}
      </div>
      {(mobile ? [...panelOrder, "chart" as const] : panelOrder).map((panel, index) => <section key={panel} className="demo-workspace__panel" aria-label={labels[panel]}
        data-panel={panel} data-slot={slots[index] ?? "chart"} data-drop-target={dropTarget === panel || undefined}
        onDragOver={event => { if (!editing || !dragged.current || dragged.current === panel || !panelOrder.includes(panel)) return; event.preventDefault(); event.dataTransfer.dropEffect = "move"; setDropTarget(panel); }}
        onDragLeave={event => { if (event.relatedTarget instanceof Node && event.currentTarget.contains(event.relatedTarget)) return; setDropTarget(current => current === panel ? null : current); }}
        onDrop={event => { if (!dragged.current) return; event.preventDefault(); swap(dragged.current, panel); dragged.current = null; setDropTarget(null); }}>
        {editing && panelOrder.includes(panel) && <div className="demo-workspace__moves">
          <span className="demo-workspace__grab" draggable onDragStart={event => { dragged.current = panel; event.dataTransfer.effectAllowed = "move"; event.dataTransfer.setData("text/plain", labels[panel]); }}
            onDragEnd={() => { dragged.current = null; setDropTarget(null); }}>{labels[panel]}</span>
          {([-1, 1] as const).map(direction => {
            const target = panelOrder[index + direction];
            return <button key={direction} type="button" aria-disabled={!target} aria-label={`${en ? "Move" : "Pindah"} ${labels[panel]} ${direction < 0 ? en ? "left" : "ke kiri" : en ? "right" : "ke kanan"}`}
              onClick={event => { if (!target) return; restoreFocus.current = event.currentTarget; swap(panel, target); }}>{direction < 0 ? "←" : "→"}</button>;
          })}
        </div>}
        <div className="demo-workspace__content">{content[panel]}</div>
      </section>)}
      <section className="demo-workspace__panel" data-panel="positions" data-slot="positions" aria-label={labels.positions}>{positions}</section>
    </div>
    <p className="sr-only" role="status">{status}</p>
  </div>;
}
