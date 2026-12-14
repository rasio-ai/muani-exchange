import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
export type Tile12Data = {
  text: string;
  text2: string;
};
/** A content tile. */
export default function Tile12({ d, meta }: { d: Tile12Data; meta: RasioNodeMetaMap }) {
  return (
    <div className="hidden max-lg:flex max-lg:mb-1.5 max-lg:justify-between max-lg:items-center">
      <span data-rasio-id={meta[1]?.anchor} className="hidden max-lg:block">
        <Copy text={d.text ?? ""} />
      </span>
      <span data-rasio-id={meta[2]?.anchor} className="hidden max-lg:block">
        <Copy text={d.text2 ?? ""} />
      </span>
    </div>
  );
}
