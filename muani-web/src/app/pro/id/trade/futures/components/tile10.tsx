import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { Tile10Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile10Data = {
  label: string;
};
/** A content tile. */
export default function Tile10({ d, meta, styles }: { d: Tile10Data; meta: RasioNodeMetaMap; styles: Tile10Styles }) {
  return (
    <button data-rasio-id={meta[0]?.anchor} className={cn("border-2 border-solid border-border block absolute top-1 z-10 rounded-full text-center bg-background transform-[matrix(1,0,0,1,-4,0)] cursor-pointer h-2 w-2", styles.className)} data-component="button" type="button">
      <span className={cn("flex relative top-3 -bottom-3 justify-center items-center text-muted-foreground text-xs leading-4", styles.className2)}>
        <Copy text={d.label ?? ""} />
      </span>
    </button>
  );
}
