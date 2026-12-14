import { Copy } from "../../../../../components/locale";
import type { Tile7Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile7Data = {
  description: string;
};
/** A content tile. */
export default function Tile7({ d, styles }: { d: Tile7Data; styles: Tile7Styles }) {
  return (
    <div className="block flex-1 max-lg:hidden">
      <p className={cn("block text-muted-foreground text-[0.625rem] leading-3.5 max-lg:hidden", styles.className)}>
        <Copy text={d.description ?? ""} />
      </p>
    </div>
  );
}
