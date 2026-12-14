import { Copy } from "../../../../../components/locale";
import type { Tile15Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile15Data = {
  description: string;
};
/** A content tile. */
export default function Tile15({ d, styles }: { d: Tile15Data; styles: Tile15Styles }) {
  return (
    <div className="hidden max-lg:block max-lg:flex-1">
      <p className={cn("hidden max-lg:block max-lg:text-muted-foreground max-lg:text-[0.625rem] max-lg:leading-3.5", styles.className)}>
        <Copy text={d.description ?? ""} />
      </p>
    </div>
  );
}
