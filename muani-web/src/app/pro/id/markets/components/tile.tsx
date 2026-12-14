import { Copy } from "../../../../components/locale";
import type { TileStyles } from "../_styles";
import { cn } from "../../../../../lib/utils";
export type TileData = {
  ariacontrols: string;
  ariaselected: string;
  id: string;
  label: string;
};
/** A content tile. */
export default function Tile({ d, styles, onClick }: { d: Omit<TileData, 'ariaselected'> & { ariaselected: boolean }; styles: TileStyles; onClick?: () => void }) {
  return (
    <button className={cn("h-9.5 border-b-2 border-solid flex p-2 justify-center items-center font-semibold text-center cursor-pointer", styles.className)} data-component="button" aria-controls={d.ariacontrols} aria-selected={d.ariaselected} id={d.id} role="tab" type="button" disabled={!onClick} onClick={onClick}>
      <Copy text={d.label ?? ""} />
    </button>
  );
}
