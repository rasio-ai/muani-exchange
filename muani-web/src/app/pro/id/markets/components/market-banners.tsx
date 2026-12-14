"use client";

import { useRef, useState } from "react";
import { useLocale } from "../../../../components/locale";

const banners = ["Muani Futures — Ambatukam 100x", "Muani Futures Cabang Ngawi — Ambatushort", "ANTX — Ambatuclaude"];

export default function MarketBanners() {
  const [active, setActive] = useState(0);
  const [mobileActive, setMobileActive] = useState(0);
  const rail = useRef<HTMLDivElement>(null);
  const english = useLocale() === "en";
  const go = (offset: number) => setActive(index => (index + offset + banners.length) % banners.length);
  const dots = (selected: number, select: (index: number) => void, visibility: string) => (
    <div className={`absolute bottom-1 left-1/2 -translate-x-1/2 items-center rounded-full bg-black/60 ${visibility}`} role="group" aria-label={english ? "Banner slides" : "Slide banner"}>
      {banners.map((label, index) => <button key={label} type="button" className="grid size-6 place-items-center" aria-label={`Banner ${index + 1}: ${label}`} aria-current={selected === index ? "true" : undefined} onClick={() => select(index)}><span aria-hidden="true" className={`size-2 rounded-full ${selected === index ? "bg-white" : "bg-white/50"}`} /></button>)}
    </div>
  );
  return (
    <section aria-label={english ? "Market banners" : "Banner Markets"} className="relative">
      <div ref={rail} tabIndex={0} aria-label={english ? "Swipe to browse banners" : "Geser untuk melihat banner"}
        className="flex aspect-[2000/889] snap-x snap-mandatory overflow-x-auto overflow-y-hidden overscroll-x-contain [scrollbar-width:none] focus-visible:outline-2 focus-visible:outline-primary lg:hidden"
        onScroll={event => {
          const { scrollLeft, clientWidth } = event.currentTarget;
          if (clientWidth) setMobileActive(Math.min(banners.length - 1, Math.max(0, Math.round(scrollLeft / clientWidth))));
        }}>
        {banners.map((label, index) => <img key={label} className="block h-full w-full shrink-0 snap-start rounded-md object-contain"
          src={`/assets/rasio/images/banner${index + 1}.png`} alt={label} width={2000} height={889} draggable={false} />)}
      </div>
      {dots(mobileActive, index => {
        const scroller = rail.current;
        if (scroller) scroller.scrollTo({ left: index * scroller.clientWidth, behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" });
      }, "flex lg:hidden")}
      <div className="hidden grid-cols-[1fr_2fr_1fr] items-center gap-4 overflow-hidden lg:grid">
        {[-1, 0, 1].map((offset) => {
          const index = (active + offset + banners.length) % banners.length;
          return <div key={offset} className={offset ? "relative hidden aspect-[2000/889] lg:block" : "relative aspect-[2000/889]"} aria-hidden={offset ? true : undefined}>
            <img src={`/assets/rasio/images/banner${index + 1}.png`} alt={offset ? "" : banners[index]} width={2000} height={889} className={`block rounded-md ${offset === 0 ? "absolute inset-0 h-full w-full object-contain" : `absolute top-1/2 h-auto w-[calc(200%+1rem)] max-w-none -translate-y-1/2 opacity-30 ${offset < 0 ? "right-0" : "left-0"}`}`} />
          </div>;
        })}
        <button type="button" aria-label={english ? "Previous banner" : "Banner sebelumnya"} onClick={() => go(-1)} className="absolute left-1 top-1/2 grid size-8 -translate-y-1/2 place-items-center rounded-sm border border-primary bg-background hover:bg-color-005 lg:left-0 lg:size-10">‹</button>
        <button type="button" aria-label={english ? "Next banner" : "Banner berikutnya"} onClick={() => go(1)} className="absolute right-1 top-1/2 grid size-8 -translate-y-1/2 place-items-center rounded-sm border border-primary bg-background hover:bg-color-005 lg:right-0 lg:size-10">›</button>
      </div>
      {dots(active, setActive, "hidden lg:flex")}
    </section>
  );
}
