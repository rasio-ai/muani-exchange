import { Copy } from "../../../../../components/locale";
import type { RasioNodeMetaMap } from "../../../../../rasio-meta";
import type { MediaTileStyles } from "../_styles";
import { cn } from "../../../../../../lib/utils";
export type MediaTileData = {
  label: string;
};
/** A media tile. */
export default function MediaTile({ d, meta, styles }: { d: MediaTileData; meta: RasioNodeMetaMap; styles: MediaTileStyles }) {
  return (
    <th className={cn("table-cell relative py-3 align-middle text-muted-foreground font-medium text-left bg-color-006 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden", styles.className)} colSpan={1}>
      <button data-rasio-id={meta[1]?.anchor} className="flex items-center gap-1.5 text-center cursor-pointer [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" data-component="button" aria-label="sort">
        <div className="block [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
          <Copy text={d.label ?? ""} />
        </div>
        <div className="flex [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
          <svg data-rasio-id={meta[4]?.anchor} className="w-auto h-4 block overflow-hidden align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" data-component="icon" fill="none" height="16" viewBox="0 0 24 24" width="16" xmlns="http://www.w3.org/2000/svg">
            <path fillRule="evenodd" clipRule="evenodd" d="M7.29821 14.298C7.69583 13.9007 8.33813 13.9007 8.73575 14.298L11.9949 17.5318L15.2642 14.3082C15.6619 13.9109 16.3042 13.9109 16.7018 14.3082C17.0994 14.7056 17.0994 15.3474 16.7018 15.7448L12.7188 19.702C12.3212 20.0993 11.6788 20.0993 11.2812 19.702L7.29821 15.7346C6.9006 15.3372 6.9006 14.6954 7.29821 14.298ZM12.7188 4.29801L16.7018 8.25522C17.0994 8.65257 17.0994 9.29445 16.7018 9.6918C16.3042 10.0891 15.6619 10.0891 15.2642 9.6918L11.9949 6.46817L8.73575 9.70199C8.33813 10.0993 7.69583 10.0993 7.29821 9.70199C6.9006 9.30463 6.9006 8.66276 7.29821 8.2654L11.2812 4.29801C11.6788 3.90066 12.3212 3.90066 12.7188 4.29801Z" fill="currentColor" />
          </svg>
        </div>
      </button>
    </th>
  );
}
