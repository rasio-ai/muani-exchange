import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
export type Tile11Data = {
  text: string;
  text2: string;
};
/** A content tile. */
export default function Tile11({ d, meta }: { d: Tile11Data; meta: RasioNodeMetaMap }) {
  return (
    <div className="flex mb-1.5 justify-between items-center">
      <span data-rasio-id={meta[1]?.anchor} className="block">
        <Copy text={d.text ?? ""} />
      </span>
      <span className="block">
        <Copy text={d.text2 ?? ""} />
      </span>
    </div>
  );
}
