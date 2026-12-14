import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { FeatureCard2Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type FeatureCard2Data = {
  ariacontrols: string;
  ariaselected: "true" | "false";
  id: string;
  title: string;
};
/** A feature card. */
export default function FeatureCard2({ d, meta, styles }: { d: FeatureCard2Data; meta: RasioNodeMetaMap; styles: FeatureCard2Styles }) {
  return (
    <button data-rasio-id={meta[0]?.anchor} className={cn("h-9.5 border-b-2 border-solid flex py-2 justify-center items-center font-semibold text-center whitespace-nowrap text-nowrap cursor-pointer", styles.className)} data-component="button" aria-controls={d.ariacontrols} aria-selected={d.ariaselected} id={d.id} role="tab" type="button">
      <h2 data-rasio-id={meta[1]?.anchor} className="block capitalize" data-component="heading">
        <Copy text={d.title ?? ""} />
      </h2>
    </button>
  );
}
