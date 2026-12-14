import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { Tile13Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile13Data = {
  description: string;
  description2: string;
  description3: string;
};
/** A content tile. */
export default function Tile13({ d, meta, styles }: { d: Tile13Data; meta: RasioNodeMetaMap; styles: Tile13Styles }) {
  return (
    <button data-rasio-id={meta[0]?.anchor} className={cn("hidden h-[1.125rem] max-lg:flex max-lg:relative max-lg:px-4 max-lg:items-center max-lg:text-center max-lg:cursor-pointer", styles.className)}>
      <div data-rasio-id={meta[1]?.anchor} className="hidden max-lg:flex max-lg:flex-1">
        <p data-rasio-id={meta[2]?.anchor} className="hidden max-lg:block max-lg:text-color-004 max-lg:text-[0.625rem] max-lg:font-semibold max-lg:leading-3.5">
          <Copy text={d.description ?? ""} />
        </p>
      </div>
      <div data-rasio-id={meta[3]?.anchor} className="hidden max-lg:flex max-lg:pr-1.5 max-lg:justify-end max-lg:flex-1">
        <p data-rasio-id={meta[4]?.anchor} className="hidden max-lg:block max-lg:text-[0.625rem] max-lg:leading-3.5">
          <Copy text={d.description2 ?? ""} />
        </p>
      </div>
      <div data-rasio-id={meta[5]?.anchor} className="hidden max-lg:flex max-lg:justify-end max-lg:flex-1">
        <p className="hidden max-lg:block max-lg:text-[0.625rem] max-lg:leading-3.5">
          <Copy text={d.description3 ?? ""} />
        </p>
      </div>
      <div data-rasio-id={meta[7]?.anchor} className={cn("hidden max-md:w-[23.4375rem] max-lg:block max-lg:absolute max-lg:right-0 max-lg:-z-1 max-lg:min-w-0 max-lg:bg-color-007 md:max-lg:w-192", styles.className2)} />
    </button>
  );
}
