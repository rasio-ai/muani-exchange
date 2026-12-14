import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { Tile16Styles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type Tile16Data = {
  text: string;
  description: string;
  description2: string;
};
/** A content tile. */
export default function Tile16({ d, meta, styles }: { d: Tile16Data; meta: RasioNodeMetaMap; styles: Tile16Styles }) {
  return (
    <div data-rasio-id={meta[0]?.anchor} className="hidden max-lg:flex">
      <div data-rasio-id={meta[1]?.anchor} className="hidden max-lg:block max-lg:flex-1">
        <div data-rasio-id={meta[2]?.anchor} className={cn("hidden max-lg:block max-lg:text-[0.625rem] max-lg:font-semibold max-lg:leading-3.5", styles.className)}>
          <Copy text={d.text ?? ""} />
        </div>
      </div>
      <div data-rasio-id={meta[3]?.anchor} className="hidden max-lg:block max-lg:flex-1">
        <p data-rasio-id={meta[4]?.anchor} className="hidden max-lg:block max-lg:text-[0.625rem] max-lg:leading-3.5 max-lg:text-end">
          <Copy text={d.description ?? ""} />
        </p>
      </div>
      <div data-rasio-id={meta[5]?.anchor} className="hidden max-lg:block max-lg:flex-1">
        <p data-rasio-id={meta[6]?.anchor} className="hidden max-lg:block max-lg:text-[0.625rem] max-lg:leading-3.5 max-lg:text-end">
          <Copy text={d.description2 ?? ""} />
        </p>
      </div>
    </div>
  );
}
