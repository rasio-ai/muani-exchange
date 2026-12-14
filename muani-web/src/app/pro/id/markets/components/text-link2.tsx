import { Copy, LocalizedLink } from "../../../../components/locale";
export type TextLink2Data = {
  href?: string;
  chg?: number;
  label: string;
  label2: string;
  label3: string;
};
/** A text link. */
export default function TextLink2({ d }: { d: TextLink2Data }) {
  return (
    <LocalizedLink className="flex rounded-sm justify-center items-center text-sm font-semibold leading-5 whitespace-nowrap text-nowrap cursor-pointer" href={d.href} target="_self">
      <div className="flex py-1 px-2 justify-center overflow-hidden text-xs leading-4 w-60">
        <span className="block">
          <Copy text={d.label ?? ""} />
        </span>
        <span className="block opacity-60 text-muted-foreground">
          -PERP
        </span>
        <span className={`block ml-1 ${(d.chg ?? 0) > 0 ? "text-color-005" : (d.chg ?? 0) < 0 ? "text-color-002" : "text-muted-foreground"}`}>
          <Copy text={d.label2 ?? ""} />
        </span>
        <span className="block ml-1 text-muted-foreground">
          <Copy text={d.label3 ?? ""} />
        </span>
      </div>
      <div className="block shrink-0 bg-border w-px h-2.5" role="none" />
    </LocalizedLink>
  );
}
