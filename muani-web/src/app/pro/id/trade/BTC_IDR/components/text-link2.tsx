import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
export type TextLink2Data = {
  href?: string;
  label: string;
  label2: string;
  label3: string;
};
/** A text link. */
export default function TextLink2({ d, meta, chg = 0 }: { d: TextLink2Data; meta: RasioNodeMetaMap; chg?: number }) {
  return (
    <a className="flex rounded-sm justify-center items-center text-sm font-semibold leading-5 whitespace-nowrap text-nowrap cursor-pointer" href={d.href} target="_self">
      <div data-rasio-id={meta[1]?.anchor} className="flex py-1 px-2 justify-center overflow-hidden text-xs leading-4 w-60">
        <span className="block">
          <Copy text={d.label ?? ""} />
        </span>
        <span className="block opacity-60 text-muted-foreground">
          -PERP
        </span>
        <span data-rasio-id={meta[4]?.anchor} className={`block ml-1 ${chg < 0 ? "text-color-004" : chg > 0 ? "text-accent" : "text-muted-foreground"}`}>
          <Copy text={d.label2 ?? ""} />
        </span>
        <span className="block ml-1 text-muted-foreground">
          <Copy text={d.label3 ?? ""} />
        </span>
      </div>
      <div className="block shrink-0 bg-border w-px h-2.5" role="none" />
    </a>
  );
}
