import { Copy, LocalizedLink, useLocale } from "../../../../components/locale";
import type { ReactNode } from "react";
import type { MediaTile2Styles } from "../_styles";
import { cn } from "../../../../../lib/utils";
export type MediaTile2Data = {
  id: string;
  icon: ReactNode;
  alt: string;
  imgSrc: string;
  text: string;
  quote?: string;
  market?: string;
  converted?: boolean;
  text2: string;
  id2: string;
  description: string;
  description2: string;
  href?: string;
  readOnly?: boolean;
  referenceOnly?: boolean;
};
/** A media tile. */
export default function MediaTile2({ d, styles }: { d: MediaTile2Data; styles: MediaTile2Styles }) {
  const en = useLocale() === "en";
  const href = (!d.referenceOnly || d.readOnly) && d.href && /^\/(?!\/)[^\s\\]*$/.test(d.href) ? d.href : undefined;
  return (
    <tr className={cn("hidden max-lg:table-row max-lg:align-middle max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]", href && "relative cursor-pointer", styles.className)}>
      <td className={cn("hidden max-md:w-[10.3125rem] max-lg:table-cell max-lg:sticky max-lg:left-0 max-lg:z-1 max-lg:py-3 max-lg:pl-2 max-lg:align-middle max-lg:bg-background max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px] md:max-lg:w-[21.375rem]", styles.className2)} id={d.id}>
        <div className="hidden max-lg:flex max-lg:items-center max-lg:gap-2 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
          <svg className={cn("hidden max-lg:w-auto max-lg:h-5 max-lg:block max-lg:overflow-hidden max-lg:align-middle max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]", styles.className3)} fill="none" height="20" viewBox="0 0 20 20" width="20" xmlns="http://www.w3.org/2000/svg">{d.icon}</svg>
          <div className="hidden max-lg:block max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
            <div className="hidden max-lg:w-6 max-lg:h-6 max-lg:flex max-lg:relative max-lg:justify-center max-lg:items-center max-lg:shrink-0 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
              <div className="hidden max-lg:w-5 max-lg:h-5 max-lg:block max-lg:absolute max-lg:z-0 max-lg:min-w-0 max-lg:rounded-full max-lg:bg-foreground max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]" />
              <img className="hidden max-lg:w-6 max-lg:h-6 max-lg:block max-lg:z-10 max-lg:max-w-full max-lg:overflow-clip max-lg:aspect-[auto_24/24] max-lg:align-middle max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]" alt={d.alt} height="24" src={d.imgSrc} width="24" />
            </div>
          </div>
          <div className="hidden max-lg:flex max-lg:flex-col max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
            <div className="hidden max-lg:flex max-lg:items-center max-lg:text-sm max-lg:leading-5 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
              <span className="hidden max-lg:block max-lg:font-semibold max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                <Copy text={d.text ?? ""} />
              </span>
              <span className="hidden max-lg:block max-lg:text-muted-foreground max-lg:font-semibold max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                /{d.quote ?? "IDR"}
              </span>
              {d.market && <span className="ml-1 text-[0.625rem] text-muted-foreground" title={d.converted ? (en ? "Converted from USDT" : "Konversi dari USDT") : undefined}>{d.market}</span>}
            </div>
            <div className="hidden max-lg:flex max-lg:items-center max-lg:gap-0.5 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
              <span className={cn("hidden max-lg:block max-lg:text-color-001 max-lg:text-[0.625rem] max-lg:leading-3.5 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]", styles.className4)}>
                <Copy text={d.text2 ?? ""} />
              </span>
            </div>
          </div>
        </div>
      </td>
      <td className={cn("hidden max-md:w-47.5 max-lg:table-cell max-lg:py-3 max-lg:pr-2 max-lg:align-middle max-lg:bg-background max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px] md:max-lg:w-[24.625rem]", !href && "max-lg:relative", styles.className5)} id={d.id2}>
        {href && <LocalizedLink href={href} aria-label={`${d.readOnly ? (en ? "View" : "Lihat") : "Trade"} ${d.text}/${d.quote ?? "IDR"}${d.market ? ` ${d.market}` : ""}`} className="absolute inset-0 z-20 focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-primary" />}
        <div className={cn("hidden max-lg:flex max-lg:justify-end max-lg:text-right max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]", styles.className6)}>
          <div className={cn("hidden max-lg:flex max-lg:flex-col max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]", styles.className7)}>
            <p className="hidden max-lg:block max-lg:text-sm max-lg:font-semibold max-lg:leading-5 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
              <Copy text={d.description ?? ""} />
            </p>
            <p className={cn("hidden max-lg:block max-lg:text-sm max-lg:font-semibold max-lg:leading-5 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]", styles.className8)}>
              <Copy text={d.description2 ?? ""} />
            </p>
          </div>
        </div>
      </td>
    </tr>
  );
}
