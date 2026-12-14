import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { FeatureCardStyles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type FeatureCardData = {
  ariacontrols: string;
  ariaselected: "true" | "false";
  id: string;
  title: string;
};
/** A feature card. */
export default function FeatureCard({ d, meta, styles }: { d: FeatureCardData; meta: RasioNodeMetaMap; styles: FeatureCardStyles }) {
  return (
    <button data-rasio-id={meta[0]?.anchor} className={cn("h-9.5 border-b-2 border-solid flex py-2 justify-center items-center font-semibold text-center whitespace-nowrap text-nowrap cursor-pointer max-lg:hidden", styles.className)} data-component="button" aria-controls={d.ariacontrols} aria-selected={d.ariaselected} id={d.id} role="tab" type="button">
      <h2 data-rasio-id={meta[1]?.anchor} className="block max-lg:hidden" data-component="heading">
        <Copy text={d.title ?? ""} />
      </h2>
    </button>
  );
}
