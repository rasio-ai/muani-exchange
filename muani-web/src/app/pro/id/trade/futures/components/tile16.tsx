import { Copy } from "../../../../../components/locale";
import type { Tile16Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile16Data = {
  description: string;
};
/** A content tile. */
export default function Tile16({ d, styles }: { d: Tile16Data; styles: Tile16Styles }) {
  return (
    <div className="hidden max-lg:block max-lg:flex-1">
      <p className={cn("hidden max-lg:block max-lg:text-muted-foreground max-lg:text-[0.625rem] max-lg:leading-3.5", styles.className)}>
        <Copy text={d.description ?? ""} />
      </p>
    </div>
  );
}
