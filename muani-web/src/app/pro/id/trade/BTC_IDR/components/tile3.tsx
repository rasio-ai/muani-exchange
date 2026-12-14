import { Copy } from "../../../../../components/locale";
import type { Tile3Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile3Data = {
  text: string;
  text2: string;
};
/** A content tile. */
export default function Tile3({ d, styles }: { d: Tile3Data; styles: Tile3Styles }) {
  return (
    <div className="box-content h-6 min-h-6 flex z-1 max-w-full text-[0.8125rem] leading-[0.9375rem] pointer-events-none [border-collapse:collapse] max-lg:hidden">
      <div className="box-content flex max-w-full pointer-events-none [border-collapse:collapse] max-lg:hidden">
        <div className={cn("border-t border-solid border-t-clr-1 border-b border-b-clr-1 border-l border-l-clr-1 flex relative max-w-full px-1 items-center shrink-0 overflow-hidden bg-color-003 cursor-default [border-collapse:collapse] max-lg:hidden", styles.className)}>
          <div className="box-content flex overflow-hidden [border-collapse:collapse] max-lg:hidden">
            <div className="box-content w-[1.0625rem] block min-w-[0.9375rem] shrink-[4] overflow-hidden text-color-001 whitespace-nowrap text-nowrap [border-collapse:collapse] max-lg:hidden">
              MA
            </div>
            <div className={cn("box-content block min-w-0 pl-1 overflow-hidden text-color-001 whitespace-nowrap text-nowrap [border-collapse:collapse] max-lg:hidden", styles.className2)}>
              <Copy text={d.text ?? ""} />
            </div>
          </div>
        </div>
        <div className="box-content w-0 h-6 flex relative z-2 max-w-0 pointer-events-none [border-collapse:collapse] max-lg:hidden" />
        <div className="box-content w-0 h-6 flex relative z-1 bg-color-003 cursor-default [border-collapse:collapse] max-lg:hidden" />
      </div>
      <div className="box-content border-t border-solid border-t-clr-1 border-b border-b-clr-1 flex relative flex-wrap items-center self-stretch overflow-hidden bg-color-003 cursor-default [border-collapse:collapse] max-lg:hidden">
        <div className="box-content border-l-4 border-solid border-l-clr-1 block min-w-0 flex-wrap items-baseline overflow-hidden text-color-001 whitespace-nowrap text-nowrap [border-collapse:collapse] max-lg:hidden">
          <div className="box-content inline-flex pr-1.5 items-center self-stretch [border-collapse:collapse] max-lg:hidden">
            <div className={cn("box-content flex [border-collapse:collapse] max-lg:hidden", styles.className3)} title="Plot">
              <Copy text={d.text2 ?? ""} />
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
