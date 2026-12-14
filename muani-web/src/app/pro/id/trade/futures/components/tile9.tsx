import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { Tile9Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile9Data = {
  text: string;
  text2: string;
};
/** A content tile. */
export default function Tile9({ d, meta, styles }: { d: Tile9Data; meta: RasioNodeMetaMap; styles: Tile9Styles }) {
  return (
    <div className="hidden max-lg:box-content max-lg:h-6 max-lg:min-h-6 max-lg:flex max-lg:z-1 max-lg:max-w-full max-lg:text-[0.8125rem] max-lg:leading-[0.9375rem] max-lg:pointer-events-none max-lg:[border-collapse:collapse]">
      <div data-rasio-id={meta[1]?.anchor} className="hidden max-lg:box-content max-lg:flex max-lg:max-w-full max-lg:pointer-events-none max-lg:[border-collapse:collapse]">
        <div data-rasio-id={meta[2]?.anchor} className={cn("hidden max-lg:border-t max-lg:border-solid max-lg:border-t-clr-1 max-lg:border-b max-lg:border-b-clr-1 max-lg:border-l max-lg:border-l-clr-1 max-lg:flex max-lg:relative max-lg:max-w-full max-lg:px-1 max-lg:items-center max-lg:shrink-0 max-lg:overflow-hidden max-lg:bg-color-003 max-lg:cursor-default max-lg:[border-collapse:collapse]", styles.className)}>
          <div data-rasio-id={meta[3]?.anchor} className="hidden max-lg:box-content max-lg:flex max-lg:overflow-hidden max-lg:[border-collapse:collapse]">
            <div className="hidden max-lg:box-content max-lg:w-[1.0625rem] max-lg:block max-lg:min-w-[0.9375rem] max-lg:shrink-[4] max-lg:overflow-hidden max-lg:text-color-001 max-lg:whitespace-nowrap max-lg:text-nowrap max-lg:[border-collapse:collapse]">
              MA
            </div>
            <div data-rasio-id={meta[5]?.anchor} className={cn("hidden max-lg:box-content max-lg:block max-lg:min-w-0 max-lg:pl-1 max-lg:overflow-hidden max-lg:text-color-001 max-lg:whitespace-nowrap max-lg:text-nowrap max-lg:[border-collapse:collapse]", styles.className2)}>
              <Copy text={d.text ?? ""} />
            </div>
          </div>
        </div>
        <div className="hidden max-lg:box-content max-lg:w-0 max-lg:h-6 max-lg:flex max-lg:relative max-lg:z-2 max-lg:max-w-0 max-lg:pointer-events-none max-lg:[border-collapse:collapse]" />
        <div className="hidden max-lg:box-content max-lg:w-0 max-lg:h-6 max-lg:flex max-lg:relative max-lg:z-1 max-lg:bg-color-003 max-lg:cursor-default max-lg:[border-collapse:collapse]" />
      </div>
      <div className="hidden max-lg:box-content max-lg:border-t max-lg:border-solid max-lg:border-t-clr-1 max-lg:border-b max-lg:border-b-clr-1 max-lg:flex max-lg:relative max-lg:flex-wrap max-lg:items-center max-lg:self-stretch max-lg:overflow-hidden max-lg:bg-color-003 max-lg:cursor-default max-lg:[border-collapse:collapse]">
        <div className="hidden max-lg:box-content max-lg:border-l-4 max-lg:border-solid max-lg:border-l-clr-1 max-lg:block max-lg:min-w-0 max-lg:flex-wrap max-lg:items-baseline max-lg:overflow-hidden max-lg:text-color-001 max-lg:whitespace-nowrap max-lg:text-nowrap max-lg:[border-collapse:collapse]">
          <div className="hidden max-lg:box-content max-lg:inline-flex max-lg:pr-1.5 max-lg:items-center max-lg:self-stretch max-lg:[border-collapse:collapse]">
            <div className={cn("hidden max-lg:box-content max-lg:flex max-lg:[border-collapse:collapse]", styles.className3)} title="Plot">
              <Copy text={d.text2 ?? ""} />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
