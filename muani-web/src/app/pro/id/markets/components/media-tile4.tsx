import { Copy, LocalizedLink, useLocale } from "../../../../components/locale";
import type { ReactNode } from "react";
import { cn } from "../../../../../lib/utils";

type MediaTile4Styles = Partial<Record<"className" | `className${2 | 3 | 4 | 6 | 7 | 10}`, string>>;

const tradeClassName = "border border-solid border-primary inline-flex py-2 px-4 rounded-sm justify-center items-center text-primary font-semibold whitespace-nowrap text-nowrap bg-accent [border-collapse:collapse] [border-spacing:2px] h-7 max-lg:hidden";

function sparklinePoints(trend?: number[]) {
  // ponytail: One point per sample with equal spacing; use timestamps if the feed becomes irregular.
  if (!trend || trend.length < 2 || !trend.every(Number.isFinite)) return undefined;
  const [low, high] = trend.reduce(([min, max], value) => [Math.min(min, value), Math.max(max, value)], [trend[0], trend[0]]);
  const spread = high - low;
  if (!Number.isFinite(spread)) return undefined;
  return trend.map((value, i) => `${1 + 134 * (i / (trend.length - 1))},${spread ? 49 - 48 * ((value - low) / spread) : 25}`).join(" ");
}
export type MediaTile4Data = {
  id: string;
  icon: ReactNode;
  alt: string;
  imgSrc: string;
  text: string;
  id2: string;
  description: string;
  id3: string;
  description2: string;
  id4: string;
  description3: string;
  description4: string;
  id5: string;
  text2: string;
  fullVolume?: string;
  volumeCurrency?: string;
  id6: string;
  trend?: number[];
  chg?: number;
  quote?: string;
  market?: string;
  converted?: boolean;
  range?: number;
  id7: string;
  href?: string;
  readOnly?: boolean;
  referenceOnly?: boolean;
};
/** A media tile. */
export default function MediaTile4({ d, styles }: { d: MediaTile4Data; styles: MediaTile4Styles }) {
  const en = useLocale() === "en";
  const pair = `${d.text}/${d.quote ?? "IDR"}`;
  const action = d.referenceOnly ? (en ? "Chart" : "Grafik") : d.readOnly ? (en ? "View" : "Lihat") : "Trade";
  const points = sparklinePoints(d.trend);
  const changeColor = Number.isFinite(d.chg) && d.chg ? (d.chg > 0 ? "text-color-005" : "text-color-002") : undefined;
  const range = d.range !== undefined && Number.isFinite(d.range) ? Math.min(100, Math.max(0, d.range)) : undefined;
  const href = (!d.referenceOnly || d.readOnly) && d.href && /^\/(?!\/)[^\s\\]*$/.test(d.href) ? d.href : undefined;
  return (
    <tr className={cn("table-row align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden", href && "relative cursor-pointer", styles.className)}>
      <td className={cn("w-[11.9375rem] table-cell sticky left-0 z-1 py-3 pl-2 align-middle bg-background [border-collapse:collapse] [border-spacing:2px] max-lg:hidden", styles.className2)} id={d.id}>
        <div className="flex items-center [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
          <div className="flex items-center gap-2 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
            <svg className={cn("w-auto h-5 block overflow-hidden align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden", styles.className3)} data-component="icon" fill="none" height="20" viewBox="0 0 20 20" width="20" xmlns="http://www.w3.org/2000/svg">{d.icon}</svg>
            <div className="block [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
              <div className="w-5 h-5 flex relative justify-center items-center shrink-0 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                <div className="w-4 h-4 block absolute z-0 min-w-0 rounded-full bg-foreground [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" />
                <img className="w-5 h-5 block z-10 max-w-full overflow-clip aspect-[auto_20/20] align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" data-component="image" alt={d.alt} height="20" src={d.imgSrc} width="20" />
              </div>
            </div>
            <div className="block text-sm leading-5 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
              <span className="inline font-semibold [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                <Copy text={d.text ?? ""} />
              </span>
              <span className="inline text-muted-foreground font-semibold [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                /{d.quote ?? "IDR"}
              </span>
              {d.market && <span className="ml-1.5 whitespace-nowrap text-xs text-muted-foreground">{d.market}{d.converted ? (en ? " · Converted" : " · Konversi") : ""}</span>}
            </div>
          </div>
        </div>
      </td>
      <td className={cn("w-[11.9375rem] table-cell relative py-3 align-middle bg-background [border-collapse:collapse] [border-spacing:2px] max-lg:hidden", styles.className4)} id={d.id2}>
        <p className="block text-sm font-semibold leading-5 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
          <Copy text={d.description ?? ""} />
        </p>
      </td>
      <td className="w-[11.9375rem] table-cell relative py-3 align-middle bg-background [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" id={d.id3}>
        <p className={cn("block text-sm font-semibold leading-5 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden", changeColor)}>
          <Copy text={d.description2 ?? ""} />
        </p>
      </td>
      <td className={cn("w-[14.325rem] table-cell relative py-3 align-middle bg-background [border-collapse:collapse] [border-spacing:2px] max-lg:hidden", styles.className6)} id={d.id4}>
        <div className={cn("flex py-2 flex-col gap-1 [border-collapse:collapse] [border-spacing:2px] w-[11.25rem] max-lg:hidden", styles.className7)}>
          <div className="block mb-px [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
            <div className="flex relative flex-col justify-end [border-collapse:collapse] [border-spacing:2px] w-full h-2 max-lg:hidden">
              {range !== undefined && (
                <div className="w-[0.9375rem] h-[0.9375rem] block absolute -top-4 -translate-x-1/2 z-20 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" style={{ left: `${range}%` }} aria-hidden="true">
                  <svg className="w-auto h-[0.9375rem] block overflow-hidden align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" data-component="icon" fill="none" height="15" viewBox="0 0 15 15" width="15" xmlns="http://www.w3.org/2000/svg">
                    <path d="M4 6H11L7.5 10.5L4 6Z" fill="currentColor" />
                  </svg>
                </div>
              )}
              <div className="block rounded-full overflow-hidden bg-border [border-collapse:collapse] [border-spacing:2px] h-0.5 w-full max-lg:hidden" role={range === undefined ? undefined : "meter"} aria-hidden={range === undefined || undefined} aria-label={range === undefined ? undefined : `${pair}: ${en ? "Position in 24h range" : "Posisi dalam rentang 24 jam"}`} aria-valuemax={range === undefined ? undefined : 100} aria-valuemin={range === undefined ? undefined : 0} aria-valuenow={range}>
                {range !== undefined && <div className="block relative z-0 flex-1 bg-foreground [border-collapse:collapse] [border-spacing:2px] h-full max-lg:hidden" style={{ width: `${range}%` }} />}
              </div>
            </div>
          </div>
          <div className={cn("flex justify-between items-center text-color-001 [border-collapse:collapse] [border-spacing:2px] w-full max-lg:hidden", styles.className10)}>
            <p className="block [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
              <Copy text={d.description3 ?? ""} />
            </p>
            <p className="block [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
              <Copy text={d.description4 ?? ""} />
            </p>
          </div>
        </div>
      </td>
      <td className="w-[13rem] table-cell relative py-3 pr-4 align-middle bg-background [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" id={d.id5}>
        <div className="flex justify-end text-right [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
          <span className="block text-sm leading-5 whitespace-nowrap tabular-nums [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
            <Copy text={d.fullVolume ?? d.text2} />{d.volumeCurrency && d.text2 !== "—" ? ` ${d.volumeCurrency}` : ""}
          </span>
        </div>
      </td>
      <td className="w-[11.9375rem] table-cell relative py-3 align-middle bg-background [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" id={d.id6}>
        <div className="block [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
          <div className="w-34 h-12.5 block relative [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
            {points ? (
              <svg className={cn("w-34 h-12.5 block overflow-clip aspect-[auto_136/50] align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden", changeColor)} height="50" width="136" viewBox="0 0 136 50" role="img" aria-label={`${pair}: ${en ? "24h price trend" : "Tren harga 24 jam"}`}>
                <polyline points={points} fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
              </svg>
            ) : (
              <span className="flex h-full items-center text-muted-foreground" role="img" aria-label={`${pair}: ${en ? "24h price trend unavailable" : "Tren harga 24 jam tidak tersedia"}`}>—</span>
            )}
          </div>
        </div>
      </td>
      <td className="w-24 table-cell py-3 pr-2 align-middle bg-background [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" id={d.id7}>
        {href ? (
          <LocalizedLink className={`${tradeClassName} after:absolute after:inset-0 after:z-20 focus-visible:after:outline-2 focus-visible:after:-outline-offset-2 focus-visible:after:outline-primary`} data-component="button" href={href} aria-label={`${action} ${pair}${d.market ? ` ${d.market}` : ""}`}>{action}</LocalizedLink>
        ) : d.referenceOnly ? null : (
          <span className={cn(tradeClassName, "cursor-default")} data-component="button" role="link" aria-disabled="true">Trade</span>
        )}
      </td>
    </tr>
  );
}
