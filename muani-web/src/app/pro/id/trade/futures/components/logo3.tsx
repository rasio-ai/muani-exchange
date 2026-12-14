import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { ReactNode } from "react";
export type Logo3Data = {
  label: string;
  fill: string;
  icon: ReactNode;
};
/** A logo. */
export default function Logo3({ d, meta }: { d: Logo3Data; meta: RasioNodeMetaMap }) {
  return (
    <div data-rasio-id={meta[0]?.anchor} className="hidden md:max-lg:box-content md:max-lg:w-5.5 md:max-lg:h-5.5 md:max-lg:border md:max-lg:border-solid md:max-lg:border-color-011 md:max-lg:flex md:max-lg:relative md:max-lg:ml-1 md:max-lg:rounded-sm md:max-lg:justify-center md:max-lg:items-center md:max-lg:shrink-0 md:max-lg:overflow-hidden md:max-lg:bg-clr-2 md:max-lg:cursor-default md:max-lg:[pointer-events:all] md:max-lg:[border-collapse:collapse]" title={d.label}>
      <div data-rasio-id={meta[1]?.anchor} className="hidden md:max-lg:box-content md:max-lg:h-[0.9375rem] md:max-lg:block md:max-lg:text-color-001 md:max-lg:[pointer-events:all] md:max-lg:[border-collapse:collapse]">
        <svg className="hidden md:max-lg:box-content md:max-lg:w-[0.9375rem] md:max-lg:h-[0.9375rem] md:max-lg:inline md:max-lg:overflow-hidden md:max-lg:[pointer-events:all] md:max-lg:[border-collapse:collapse]" height="15" viewBox="0 0 15 15" width="15" xmlns="http://www.w3.org/2000/svg" fill={d.fill}>{d.icon}</svg>
      </div>
    </div>
  );
}
