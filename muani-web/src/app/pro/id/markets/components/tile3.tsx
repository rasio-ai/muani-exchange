import { Copy } from "../../../../components/locale";
import type { Tile3Styles } from "../_styles";
import { cn } from "../../../../../lib/utils";
export type Tile3Data = {
  label: string;
  disabled?: boolean;
  active?: boolean;
};
/** A content tile. */
export default function Tile3({ d, styles, onClick }: { d: Tile3Data; styles: Tile3Styles; onClick: () => void }) {
  return (
    <button className={cn("w-8 h-8 border border-solid flex rounded-sm justify-center items-center text-xs font-semibold leading-4 text-center whitespace-nowrap text-nowrap", styles.className)} data-component="button" type="button" disabled={d.disabled} onClick={onClick} aria-current={d.active ? 'page' : undefined}>
      <Copy text={d.label ?? ""} />
    </button>
  );
}
