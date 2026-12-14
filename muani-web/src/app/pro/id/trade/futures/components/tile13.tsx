import { Copy } from "../../../../../components/locale";
import type { Tile13Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile13Data = {
  description: string;
};
/** A content tile. */
export default function Tile13({ d, styles }: { d: Tile13Data; styles: Tile13Styles }) {
  return (
    <div className={cn("hidden max-lg:flex max-lg:flex-1", styles.className)}>
      <p className="hidden max-lg:block max-lg:text-muted-foreground max-lg:text-[0.625rem] max-lg:leading-3.5">
        <Copy text={d.description ?? ""} />
      </p>
    </div>
  );
}
