import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { Tile2Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile2Data = {
  text: string;
  text2: string;
};
/** A content tile. */
export default function Tile2({ d, meta, styles }: { d: Tile2Data; meta: RasioNodeMetaMap; styles: Tile2Styles }) {
  return (
    <div data-rasio-id={meta[0]?.anchor} className="flex ml-5 flex-col max-lg:hidden">
      <span className="block mb-0.5 text-muted-foreground text-[0.625rem] leading-3.5 max-lg:hidden">
        <Copy text={d.text ?? ""} />
      </span>
      <span className={cn("block text-xs font-semibold leading-4 max-lg:hidden", styles.className)}>
        <Copy text={d.text2 ?? ""} />
      </span>
    </div>
  );
}
