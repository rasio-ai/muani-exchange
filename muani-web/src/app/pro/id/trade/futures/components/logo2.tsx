import type { ReactNode } from "react";
import type { Logo2Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Logo2Data = {
  label: string;
  fill: string;
  icon: ReactNode;
};
/** A logo. */
export default function Logo2({ d, styles }: { d: Logo2Data; styles: Logo2Styles }) {
  return (
    <div className={cn("box-content w-5.5 h-5.5 border border-solid border-color-011 flex relative rounded-sm justify-center items-center shrink-0 overflow-hidden bg-clr-2 cursor-default [pointer-events:all] [border-collapse:collapse] max-lg:hidden", styles.className)} title={d.label}>
      <div className="box-content block min-w-0 text-color-001 [pointer-events:all] [border-collapse:collapse] max-lg:hidden 2xl:h-[0.9375rem]">
        <svg className="box-content w-[0.9375rem] h-[0.9375rem] inline overflow-hidden [pointer-events:all] [border-collapse:collapse] max-lg:hidden" height="15" viewBox="0 0 15 15" width="15" xmlns="http://www.w3.org/2000/svg" fill={d.fill}>{d.icon}</svg>
      </div>
    </div>
  );
}
