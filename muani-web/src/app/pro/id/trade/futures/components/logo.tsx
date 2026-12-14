import type { ReactNode } from "react";
export type LogoData = {
  label: string;
  fill: string;
  icon: ReactNode;
};
/** A logo. */
export default function Logo({ d }: { d: LogoData }) {
  return (
    <div className="box-content w-5.5 h-5.5 border border-solid border-color-011 flex relative ml-1 rounded-sm justify-center items-center shrink-0 overflow-hidden bg-clr-2 cursor-default [pointer-events:all] [border-collapse:collapse] max-lg:hidden" title={d.label}>
      <div className="box-content block min-w-0 text-color-001 [pointer-events:all] [border-collapse:collapse] max-lg:hidden 2xl:h-[0.9375rem]">
        <svg className="box-content w-[0.9375rem] h-[0.9375rem] inline overflow-hidden [pointer-events:all] [border-collapse:collapse] max-lg:hidden" height="15" viewBox="0 0 15 15" width="15" xmlns="http://www.w3.org/2000/svg" fill={d.fill}>{d.icon}</svg>
      </div>
    </div>
  );
}
