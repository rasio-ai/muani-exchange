import { Copy, LocalizedLink } from "../../../../components/locale";
import type { TextLinkStyles } from "../_styles";
import { cn } from "../../../../../lib/utils";
export type TextLinkData = {
  href?: string;
  label: string;
  label2: string;
  label3: string;
};
/** A text link. */
export default function TextLink({ d, styles }: { d: TextLinkData; styles: TextLinkStyles }) {
  return (
    <LocalizedLink className="h-6 flex rounded-sm justify-center items-center text-sm font-semibold leading-5 whitespace-nowrap text-nowrap cursor-pointer" data-component="link" href={d.href} target="_self">
      <div className={cn("flex py-1 px-2 justify-center overflow-hidden text-xs leading-4 w-[13.125rem]", styles.className)}>
        <div className="block">
          <Copy text={d.label ?? ""} />
        </div>
        <span className={cn("block ml-1", styles.className2)}>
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
