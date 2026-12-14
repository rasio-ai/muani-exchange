import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { Tile8Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile8Data = {
  text: string;
  description: string;
  description2: string;
};
/** A content tile. */
export default function Tile8({ d, meta, styles }: { d: Tile8Data; meta: RasioNodeMetaMap; styles: Tile8Styles }) {
  return (
    <div className="flex max-lg:hidden">
      <div data-rasio-id={meta[1]?.anchor} className="block flex-1 max-lg:hidden">
        <div data-rasio-id={meta[2]?.anchor} className={cn("block text-[0.625rem] font-semibold leading-3.5 max-lg:hidden", styles.className)}>
          <Copy text={d.text ?? ""} />
        </div>
      </div>
      <div data-rasio-id={meta[3]?.anchor} className="block flex-1 max-lg:hidden">
        <p className="block text-[0.625rem] leading-3.5 text-end max-lg:hidden">
          <Copy text={d.description ?? ""} />
        </p>
      </div>
      <div className="block flex-1 max-lg:hidden">
        <p data-rasio-id={meta[6]?.anchor} className="block text-[0.625rem] leading-3.5 text-end max-lg:hidden">
          <Copy text={d.description2 ?? ""} />
        </p>
      </div>
    </div>
  );
}
