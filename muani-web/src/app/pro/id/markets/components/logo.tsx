import { LocalizedLink } from "../../../../components/locale";
import type { LogoStyles } from "../_styles";
import { cn } from "../../../../../lib/utils";
export type LogoData = {
  ariahidden: boolean | "true" | "false";
  kind?: string;
  href: string;
  kind2?: string;
  alt: string;
  imgSrc: string;
};
/** A logo. */
export default function Logo({ d, styles }: { d: LogoData; styles: LogoStyles }) {
  return (
    <li className={styles.className} aria-hidden={d.ariahidden}>
      <LocalizedLink className={styles.className2} data-component={d.kind} href={d.href} rel="noopener noreferrer" target="_blank">
        <div className={cn("aspect-[3/1]", styles.className3)}>
          <img className={cn("h-full", styles.className4)} data-component={d.kind2} alt={d.alt} src={d.imgSrc} />
        </div>
      </LocalizedLink>
    </li>
  );
}
