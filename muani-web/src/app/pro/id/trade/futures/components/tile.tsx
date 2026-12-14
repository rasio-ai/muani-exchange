import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { TileStyles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type TileData = {
  text: string;
  text2: string;
};
/** A content tile. */
export default function Tile({ d, meta, styles }: { d: TileData; meta: RasioNodeMetaMap; styles: TileStyles }) {
  return (
    <div data-rasio-id={meta[0]?.anchor} className={cn("hidden max-lg:flex max-lg:flex-col", styles.className)}>
      <span className="hidden max-lg:block max-lg:text-muted-foreground max-lg:text-[0.625rem] max-lg:leading-3.5">
        <Copy text={d.text ?? ""} />
      </span>
      <span className={cn("hidden max-lg:block max-lg:text-xs max-lg:font-semibold max-lg:leading-4", styles.className2)}>
        <Copy text={d.text2 ?? ""} />
      </span>
    </div>
  );
}
