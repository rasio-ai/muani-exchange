import { Copy } from "../../../../../components/locale";
import type { Tile4Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile4Data = {
  description: string;
};
/** A content tile. */
export default function Tile4({ d, styles }: { d: Tile4Data; styles: Tile4Styles }) {
  return (
    <div className={cn("flex flex-1 max-lg:hidden", styles.className)}>
      <p className="block text-muted-foreground text-[0.625rem] leading-3.5 max-lg:hidden">
        <Copy text={d.description ?? ""} />
      </p>
    </div>
  );
}
