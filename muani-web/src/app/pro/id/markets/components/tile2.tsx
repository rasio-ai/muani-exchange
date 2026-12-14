import { Copy } from "../../../../components/locale";
import type { Tile2Styles } from "../_styles";
import { cn } from "../../../../../lib/utils";
export type Tile2Data = {
  ariacontrols: string;
  ariaselected: string;
  id: string;
  label: string;
};
/** A content tile. */
export default function Tile2({ d, styles, onClick }: { d: Omit<Tile2Data, 'ariaselected'> & { ariaselected: boolean }; styles: Tile2Styles; onClick: () => void }) {
  return (
    <button className={cn("flex py-1 px-4 rounded-sm justify-center items-center text-xs font-semibold leading-4 text-center cursor-pointer h-7", styles.className)} data-component="button" aria-controls={d.ariacontrols} aria-selected={d.ariaselected} id={d.id} role="tab" type="button" onClick={onClick}>
      <Copy text={d.label ?? ""} />
    </button>
  );
}
