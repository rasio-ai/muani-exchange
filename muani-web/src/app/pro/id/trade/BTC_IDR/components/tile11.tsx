import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
export type Tile11Data = {
  description: string;
  description2: string;
};
/** A content tile. */
export default function Tile11({ d, meta }: { d: Tile11Data; meta: RasioNodeMetaMap }) {
  return (
    <div data-rasio-id={meta[0]?.anchor} className="flex mb-1 justify-between">
      <p data-rasio-id={meta[1]?.anchor} className="block text-color-002 text-xs leading-4">
        <Copy text={d.description ?? ""} />
      </p>
      <p data-rasio-id={meta[2]?.anchor} className="block text-xs leading-4">
        <Copy text={d.description2 ?? ""} />
      </p>
    </div>
  );
}
