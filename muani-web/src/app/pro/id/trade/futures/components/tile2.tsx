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
    <div data-rasio-id={meta[0]?.anchor} className={cn("flex flex-col max-lg:hidden", styles.className)}>
      <span data-rasio-id={meta[1]?.anchor} className={cn("block max-lg:hidden", styles.className2)}>
        <Copy text={d.text ?? ""} />
      </span>
      <span data-rasio-id={meta[2]?.anchor} className={cn("block max-lg:hidden", styles.className3)}>
        <Copy text={d.text2 ?? ""} />
      </span>
    </div>
  );
}
