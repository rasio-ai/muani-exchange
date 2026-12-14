import { Copy } from "../../../../../components/locale";
import type { TileStyles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type TileData = {
  text: string;
  text2: string;
};
/** A content tile. */
export default function Tile({ d, styles }: { d: TileData; styles: TileStyles }) {
  return (
    <div className="hidden max-lg:flex max-lg:flex-col max-lg:flex-1">
      <span className="hidden max-lg:block max-lg:text-muted-foreground max-lg:text-[0.625rem] max-lg:leading-3.5">
        <Copy text={d.text ?? ""} />
      </span>
      <span className={cn("hidden max-lg:block max-lg:text-xs max-lg:font-semibold max-lg:leading-4", styles.className)}>
        <Copy text={d.text2 ?? ""} />
      </span>
    </div>
  );
}
