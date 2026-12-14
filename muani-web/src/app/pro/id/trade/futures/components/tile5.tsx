import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { Tile5Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile5Data = {
  description: string;
  description2: string;
  description3: string;
};
/** A content tile. */
export default function Tile5({ d, meta, styles }: { d: Tile5Data; meta: RasioNodeMetaMap; styles: Tile5Styles }) {
  return (
    <button data-rasio-id={meta[0]?.anchor} className={cn("flex relative px-4 items-center text-center cursor-pointer max-lg:hidden", styles.className)} data-component="button">
      <div className="flex flex-1 max-lg:hidden">
        <p data-rasio-id={meta[2]?.anchor} className="block text-color-004 text-[0.625rem] font-semibold leading-3.5 max-lg:hidden">
          <Copy text={d.description ?? ""} />
        </p>
      </div>
      <div className="flex pr-1.5 justify-end flex-1 max-lg:hidden">
        <p data-rasio-id={meta[4]?.anchor} className="block text-[0.625rem] leading-3.5 max-lg:hidden">
          <Copy text={d.description2 ?? ""} />
        </p>
      </div>
      <div className="flex justify-end flex-1 max-lg:hidden">
        <p data-rasio-id={meta[6]?.anchor} className="block text-[0.625rem] leading-3.5 max-lg:hidden">
          <Copy text={d.description3 ?? ""} />
        </p>
      </div>
      <div data-rasio-id={meta[7]?.anchor} className={cn("w-69.5 block absolute right-0 -z-1 min-w-0 bg-color-007 max-lg:hidden", styles.className2)} />
    </button>
  );
}
