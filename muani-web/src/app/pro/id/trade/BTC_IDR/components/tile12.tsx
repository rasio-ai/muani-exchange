import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { Tile12Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile12Data = {
  description: string;
};
/** A content tile. */
export default function Tile12({ d, meta, styles }: { d: Tile12Data; meta: RasioNodeMetaMap; styles: Tile12Styles }) {
  return (
    <div data-rasio-id={meta[0]?.anchor} className={cn("hidden max-lg:flex max-lg:flex-1", styles.className)}>
      <p data-rasio-id={meta[1]?.anchor} className="hidden max-lg:block max-lg:text-muted-foreground max-lg:text-[0.625rem] max-lg:leading-3.5">
        <Copy text={d.description ?? ""} />
      </p>
    </div>
  );
}
