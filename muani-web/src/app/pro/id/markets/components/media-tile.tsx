import { Copy, LocalizedLink } from "../../../../components/locale";

type CardRow = { symbol: string; base: string; quote: string; img: string; price: string; change: string; tone: string; href?: string };

export default function MediaTile({ title, rows, empty, onMore }: { title: string; rows: CardRow[]; empty: string; onMore: () => void }) {
  return (
    <div className="h-41.5 border border-solid border-border flex min-w-75 py-3 px-4 rounded-lg flex-col gap-2 w-full">
      <div className="h-6 flex justify-between items-center">
        <div className="block text-sm font-semibold leading-5"><Copy text={title} /></div>
        <button className="flex -mr-1.5 -ml-2 py-1 pr-1 pl-2 rounded-sm justify-center items-center text-color-001 text-xs leading-4 text-center whitespace-nowrap text-nowrap cursor-pointer h-6" data-component="button" type="button" onClick={onMore}>
          <Copy text="Lainnya" /><svg className="w-3 h-3 block ml-1 shrink-0 overflow-hidden align-middle pointer-events-none" data-component="icon" fill="none" height="16" viewBox="0 0 16 16" width="16" xmlns="http://www.w3.org/2000/svg">
            <path fill="currentColor" fillRule="evenodd" d="M5.811 2.904a.552.552 0 0 1 .78-.13l.066.056 4.8 4.654c.258.25.278.686.06.965l-.06.066-4.8 4.655a.553.553 0 0 1-.846-.074.747.747 0 0 1 .007-.892l.058-.065 4.268-4.14-4.268-4.138a.743.743 0 0 1-.114-.883l.049-.074Z" clipRule="evenodd" />
          </svg>
        </button>
      </div>
      <div className="flex flex-col">
        {rows.map(r => (
          <LocalizedLink key={r.symbol} href={r.href} className={`h-9 flex -mx-2 p-2 justify-between items-center gap-2 text-xs leading-4 ${r.href ? "cursor-pointer" : ""}`}>
            <div className="flex items-center gap-2 w-[6.25rem] max-lg:w-[6.08rem]">
              <div className="w-5 h-5 flex relative justify-center items-center shrink-0">
                <div className="w-4 h-4 block absolute z-0 min-w-0 rounded-full bg-foreground" />
                <img className="w-5 h-5 block z-10 max-w-full overflow-clip aspect-[auto_20/20] align-middle" alt="" height="20" src={r.img} width="20" />
              </div>
              <div className="block overflow-hidden whitespace-nowrap text-nowrap">
                <span className="inline font-semibold">{r.base}</span><span className="inline text-muted-foreground font-semibold">/{r.quote}</span>
              </div>
            </div>
            <div className="block overflow-hidden font-semibold text-left whitespace-nowrap text-nowrap w-[5.75rem] max-lg:w-[89.5px]">{r.price}</div>
            <div className={`block overflow-hidden font-semibold text-right whitespace-nowrap text-nowrap w-[4.0625rem] max-lg:w-[63.23px] ${r.tone}`}>{r.change}</div>
          </LocalizedLink>
        ))}
        {!rows.length && <div className="h-9 flex items-center text-xs text-muted-foreground">{empty}</div>}
      </div>
    </div>
  );
}
