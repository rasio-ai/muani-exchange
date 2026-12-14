"use client";

import { useEffect, useState } from "react";
import { Copy, LocalizedInput, LocalizedLink, LocalizedTitle, useLocale } from "../../../components/locale";
import { useIndicativeSpot, useMarketFeed, useReferenceTrends } from "../../../../lib/market-feed";
import { isReferenceInstrument, pricedMarkets, referenceHref, referenceMarkets, searchMarkets, type ReferenceTab } from "../../../../lib/market-search";
import { freshMark, futuresDisplayDp, MARK_STALE_MS } from "../../../../lib/futures";
import { marketIcon } from "../../../../lib/market-icon";
import { STATIC_PREVIEW } from "../../../../lib/site";
import "./rasio.css";
import TextLink from "./components/text-link";
import TextLink2 from "./components/text-link2";
import MarketBanners from "./components/market-banners";
import MediaTile from "./components/media-tile";
import Tile from "./components/tile";
import Tile2 from "./components/tile2";
import MediaTile2 from "./components/media-tile2";
import MediaTile3 from "./components/media-tile3";
import MediaTile4 from "./components/media-tile4";
import Tile3 from "./components/tile3";
const Tile_data = [
    { ariacontrols: "markets-tabs-content-watchlist", ariaselected: "false", id: "markets-tabs-trigger-watchlist", label: "Watchlist" },
    { ariacontrols: "markets-tabs-content-spot", ariaselected: "true", id: "markets-tabs-trigger-spot", label: "Spot" },
    { ariacontrols: "markets-tabs-content-tokenized", ariaselected: "false", id: "markets-tabs-trigger-tokenized", label: "Tokenized Stocks" }
];
const Tile2_data = [
    { ariacontrols: "markets-tabs-content-spot-all", ariaselected: "true", id: "markets-tabs-trigger-spot-all", label: "Semua" },
    { ariacontrols: "markets-tabs-content-spot-trending", ariaselected: "false", id: "markets-tabs-trigger-spot-trending", label: "Trending" },
    { ariacontrols: "markets-tabs-content-spot-top-gainers", ariaselected: "false", id: "markets-tabs-trigger-spot-top-gainers", label: "Gainers" },
    { ariacontrols: "markets-tabs-content-spot-top-losers", ariaselected: "false", id: "markets-tabs-trigger-spot-top-losers", label: "Losers" },
    { ariacontrols: "markets-tabs-content-spot-new-listing", ariaselected: "false", id: "markets-tabs-trigger-spot-new-listing", label: "Listing Baru" }
];
const star = <path fillRule="evenodd" clipRule="evenodd" d="M11.5042 8.52196L10.0002 3.89323L8.49627 8.52196L3.62933 8.52196L7.56676 11.3827L6.0628 16.0114L10.0002 13.1507L13.9377 16.0114L12.4337 11.3827L16.3711 8.52196H11.5042ZM7.28536 6.85529H3.62933C2.0148 6.85529 1.3435 8.92132 2.64969 9.87032L5.60748 12.0193L4.47771 15.4964C3.97879 17.0319 5.73625 18.3088 7.04244 17.3598L10.0002 15.2108L12.958 17.3598C14.2642 18.3088 16.0217 17.0319 15.5228 15.4964L14.393 12.0193L17.3508 9.87032C18.657 8.92132 17.9857 6.85529 16.3711 6.85529H12.7151L11.5853 3.3782C11.0864 1.84268 8.91405 1.84268 8.41514 3.3782L7.28536 6.85529Z" fill="currentColor" />;
const MediaTile3_data = [
    { label: "Aset" },
    { label: "Harga (IDR)" },
    { label: "24H Change" }
];
const Tile_styles = [
    { className: "border-b-clr-0" },
    { className: "border-b-foreground text-foreground" },
    { className: "border-b-clr-0" }
];
const Tile2_styles = [
    { className: "text-foreground bg-color-004" },
    { className: "text-color-001" },
    { className: "text-color-001" },
    { className: "text-color-001" },
    { className: "text-color-001" }
];
const compactStyle = { className: "max-lg:border-b max-lg:border-solid max-lg:border-b-border", className2: "max-lg:h-[4.0625rem]", className3: "max-lg:text-muted-foreground", className4: "max-lg:whitespace-nowrap" };
const MediaTile3_styles = [
    { className: "h-[40.5px] sticky left-0 z-1 pl-2" },
    { className: "relative" },
    { className: "relative" }
];
const wideStyle = { className: "border-b border-solid border-b-border", className2: "h-[4.6875rem]", className3: "text-muted-foreground" };
// Local listing batch; this is not the token's launch date on other exchanges.
const newSpotCoins = new Set(["SOL", "SUI", "HYPE", "ARB", "WIF", "LINK", "ZEC", "AERO", "FARTCOIN", "MOODENG",
  "TRX", "JST", "PIEVERSE", "BAN", "SKYAI", "XAN", "LISTA", "KITE", "XMR", "GRASS", "XTZ", "VVV"]);
const newFuturesCoins = new Set(["DOGE", "SUI", "HYPE", "ARB"]);
type MarketTab = "spot" | "perps" | ReferenceTab;
const referenceTabs = ["forex", "commodities"] as const;
const split = (symbol: string) => symbol.split("/");
const baseOf = (symbol: string) => split(symbol)[0];
const tradeHref = (symbol: string, isFutures: boolean) => /^[A-Z0-9]{1,24}\/USDT$/.test(symbol)
  ? `/pro/id/trade/${isFutures ? "futures" : "BTC_IDR"}?symbol=${encodeURIComponent(symbol)}` : undefined;
const tone = (chg = 0) => chg > 0 ? "text-color-005" : chg < 0 ? "text-color-002" : "text-muted-foreground";

const unavailable = "—";
const priceFormat = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 6 });
const idrPriceFormat = new Intl.NumberFormat("id-ID", { maximumFractionDigits: 0 });
const futuresFormat = new Intl.NumberFormat("id-ID", { minimumFractionDigits: 2, maximumFractionDigits: 6 });
const changeFormat = new Intl.NumberFormat("id-ID", { style: "percent", signDisplay: "exceptZero", minimumFractionDigits: 2, maximumFractionDigits: 2 });
const volumeFormat = new Intl.NumberFormat("id-ID", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const volumeUnits = [[1e12, "T"], [1e9, "B"], [1e6, "M"], [1e3, "K"]] as const;
const volumeText = (turnover: number) => {
  if (!Number.isFinite(turnover)) return unavailable;
  const [scale, suffix] = volumeUnits.find(([threshold]) => turnover >= threshold) ?? [1, ""];
  return `${volumeFormat.format(turnover / scale)}${suffix}`;
};

export default function Page() {
  const en = useLocale() === "en";
  const { spot, futures, fx, currentFx, spotSymbols, futuresSymbols, leverage, futuresPriceScales, futuresTrading, spotTrading,
    spotCatalogStatus, futuresCatalogStatus, retryMarkets } = useMarketFeed();
  const reference = useIndicativeSpot();
  const [tab, setTab] = useState<MarketTab>("spot");
  const perps = tab === "perps";
  const referenceTab = tab === "forex" || tab === "commodities" ? tab : null;
  const [category, setCategory] = useState(0);
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const select = (index: number, next = tab) => {
    setCategory(index);
    setTab(next);
    setPage(0);
  };
  const spotQuotes = { ...spot, ...reference };
  // Show verified listings and icons as soon as the catalogue arrives. Rankings still require prices.
  const listedSpot = spotSymbols.filter(symbol => symbol !== "YFI/USDT");
  const listedFutures = futuresSymbols.filter(symbol => !isReferenceInstrument(symbol));
  const quotedSpot = pricedMarkets(listedSpot, spotQuotes);
  const rowLink = (symbol: string, isFutures: boolean) =>
    !isFutures || futuresTrading[symbol] === true ? tradeHref(symbol, isFutures) : undefined;
  const cryptoFutures = pricedMarkets(listedFutures, futures);
  const searching = search.trim().length > 0;
  const referenceMatches = referenceMarkets(futuresSymbols, referenceTab, search);
  const [, expireReferencePrices] = useState(0);
  const now = Date.now();
  const referenceTrends = useReferenceTrends(futuresSymbols, referenceMatches.length > 0 && futuresCatalogStatus === "ready");
  const referenceRows = referenceMatches.map(({ symbol, pair, tab: kind }, i) => {
    const snapshot = futures[symbol];
    const mark = futuresCatalogStatus === "ready" ? freshMark(snapshot, now) : null;
    const stats = mark !== null && snapshot.low > 0 && snapshot.high >= snapshot.low ? snapshot : undefined;
    const [base, quote] = split(pair);
    // USD and JPY price units are not USDT. Turnover is for the venue's USDT contract, not spot FX.
    const priceFx = quote === "USDT" ? currentFx : null;
    const digits = futuresDisplayDp(symbol, futuresPriceScales[symbol]);
    const format = (price?: number | null) => {
      const value = (price ?? NaN) * (priceFx ?? 1);
      if (!Number.isFinite(value) || value <= 0) return unavailable;
      if (priceFx !== null) return `${idrPriceFormat.format(value)}${referenceTab ? "" : " IDR"}`;
      return `${value.toLocaleString("en-US", { minimumFractionDigits: digits, maximumFractionDigits: digits })} ${quote}`;
    };
    const range = stats && stats.high > stats.low ? (stats.close - stats.low) / (stats.high - stats.low) * 100 : undefined;
    const rowId = `reference_${i}`;
    return { key: `${kind}:${symbol}`, id: `${rowId}_symbol`, icon: star, alt: "", imgSrc: marketIcon(symbol), text: base, quote,
      market: referenceTab ? undefined : kind === "forex" ? "Forex" : en ? "Commodities" : "Komoditas",
      volumeCurrency: referenceTab ? undefined : currentFx === null ? "USDT" : "IDR",
      referenceOnly: true, readOnly: true, href: referenceHref(symbol), id2: `${rowId}_price`, description: format(mark),
      id3: `${rowId}_changes`, description2: stats ? changeFormat.format(stats.chg) : unavailable, chg: stats?.chg,
      id4: `${rowId}_24H Low/High`, description3: format(stats?.low), description4: format(stats?.high), range,
      id5: `${rowId}_volumeIDR`, text2: volumeText(stats?.turnover * (currentFx ?? 1)),
      id6: `${rowId}_24H Chart`, trend: futuresCatalogStatus === "ready" ? referenceTrends?.[symbol] : undefined, id7: `${rowId}_action`,
      expires: mark === null ? Infinity : snapshot.markTime + MARK_STALE_MS + 1 };
  });
  const nextReferenceExpiry = Math.min(...referenceRows.map(row => row.expires));
  useEffect(() => {
    if (!Number.isFinite(nextReferenceExpiry)) return;
    const timer = setTimeout(() => expireReferencePrices(value => value + 1), Math.max(1, nextReferenceExpiry - Date.now()));
    return () => clearTimeout(timer);
  }, [nextReferenceExpiry]);
  const maxLeverage = Math.max(0, ...cryptoFutures.map(symbol => leverage[symbol] ?? 0));
  const tradable = (symbols: string[], quotes: typeof spot, latest: Set<string>) => {
    const ranked = (metric: "turnover" | "chg", sign = 1) =>
      [...symbols].sort((a, b) => sign * (quotes[b][metric] - quotes[a][metric]));
    return [symbols, ranked("turnover"), ranked("chg").filter(symbol => quotes[symbol].chg > 0),
      ranked("chg", -1).filter(symbol => quotes[symbol].chg < 0), symbols.filter(symbol => latest.has(baseOf(symbol)))];
  };
  const categoriesForSpot = tradable(quotedSpot, spotQuotes, newSpotCoins);
  const categories = perps ? tradable(cryptoFutures, futures, newFuturesCoins) : categoriesForSpot;
  const cards = [["Sedang Tren 🚀", 1], ["Top Gainers 🔥", 2], ["Top Losers 📉", 3], ["Listing Baru 🌱", 4]] as const;
  const matches = referenceTab ? [] : searching ? searchMarkets(search, listedSpot, listedFutures)
    : (category === 0 ? (perps ? listedFutures : listedSpot) : categories[category])
      .map(symbol => ({ symbol, isFutures: perps, showIdr: !perps }));
  const pages = Math.max(1, Math.ceil((matches.length + referenceRows.length) / 10));
  const activePage = Math.min(page, pages - 1);
  const start = activePage * 10;
  const values = (symbol: string, isFutures: boolean, showIdr = !isFutures) => {
    const [base, quote] = split(symbol);
    const row = (isFutures ? futures : spotQuotes)[symbol];
    const incomplete = !isFutures && !reference[symbol] && !(row?.low > 0 && row?.high >= row.low);
    const conversion = showIdr && quote === "USDT" && fx !== null;
    const rate = conversion ? fx : 1;
    const scaleDigits = futuresDisplayDp(symbol, futuresPriceScales[symbol]);
    const quoteFormat = isFutures ? new Intl.NumberFormat("en-US", { minimumFractionDigits: scaleDigits, maximumFractionDigits: scaleDigits }) : futuresFormat;
    const format = (v?: number) => {
      const n = v != null && rate != null ? v * rate : NaN;
      return Number.isFinite(n) && n > 0
        ? (conversion ? n < 1 ? priceFormat : idrPriceFormat : quoteFormat).format(n) : unavailable;
    };
    const turnover = row && rate != null ? row.turnover * rate : NaN;
    const range = row && row.low > 0 && row.high > row.low ? (row.close - row.low) / (row.high - row.low) * 100 : undefined;
    return {
      base, quote: conversion ? "IDR" : quote, price: format(row?.close), low: format(row?.low), high: format(row?.high),
      chg: incomplete ? undefined : row?.chg, change: row && !incomplete ? changeFormat.format(row.chg) : unavailable,
      trend: reference[symbol]?.trend?.length >= 2 && !isFutures ? reference[symbol].trend : (isFutures ? futures : spot)[symbol]?.trend, range,
      volume: volumeText(turnover),
      fullVolume: Number.isFinite(turnover) && !isFutures && (conversion || quote === "IDR") ? idrPriceFormat.format(turnover) : undefined,
    };
  };

  const rows = [...matches.slice(start, start + 10).map(({ symbol, isFutures, showIdr }, i) => {
    const v = values(symbol, isFutures, showIdr);
    const market = isFutures ? "Futures" : "Spot";
    return { key: `${market}:${symbol}:${showIdr}`, id: `${i}_symbol`, icon: star, alt: v.base, imgSrc: marketIcon(v.base), text: v.base, quote: v.quote,
      market: searching ? market : undefined, converted: searching && showIdr && fx !== null,
      href: rowLink(symbol, isFutures),
      readOnly: !isFutures && (spotCatalogStatus !== "ready" || spotTrading[symbol] !== true),
      id2: `${i}_price`, description: v.price, id3: `${i}_changes`, description2: v.change,
      id4: `${i}_24H Low/High`, description3: v.low, description4: v.high, id5: `${i}_volumeIDR`,
      text2: v.volume, fullVolume: v.fullVolume, id6: `${i}_24H Chart`, trend: v.trend, range: v.range, chg: v.chg, id7: `${i}_action`,
      volumeCurrency: searching ? v.quote : undefined };
  }), ...referenceRows.slice(Math.max(0, start - matches.length), Math.max(0, start + 10 - matches.length))];
  const currency = referenceTab ? (currentFx === null ? "USDT" : "IDR") : perps || fx === null ? "USDT" : "IDR";
  const catalog = perps || referenceTab ? futuresCatalogStatus : spotCatalogStatus;
  const loading = !referenceTab && searching ? [spotCatalogStatus, futuresCatalogStatus].includes("loading") : catalog === "loading";
  const mixedCurrencies = referenceTab ? referenceTab === "forex" : searching;
  const priceLabel = mixedCurrencies ? (en ? "Price" : "Harga") : `Harga (${currency})`;
  const volumeUnit = !referenceTab && searching ? "" : ` (${currency})`;
  const emptyCategory = (index: number, priced: number) => {
    if (!priced) return en ? "No prices available yet" : "Harga belum tersedia";
    if (index === 2) return en ? "No pair up in 24h" : "Tidak ada pair yang naik dalam 24 jam";
    if (index === 3) return en ? "No pair down in 24h" : "Tidak ada pair yang turun dalam 24 jam";
    if (index === 4) return en ? "No new listing with prices yet" : "Belum ada harga listing baru";
    return en ? "No market data available" : "Data market belum tersedia";
  };
  const referenceUnavailable = referenceTab && catalog === "unavailable";
  const noResults = rows.length && !referenceUnavailable ? null : <span role="status">{loading ? (en ? "Loading prices…" : "Memuat harga…")
    : referenceUnavailable ? (en ? "Market data unavailable." : "Data pasar belum tersedia.")
    : referenceTab && searching ? (en ? "No matching instruments." : "Tidak ada instrumen yang cocok.")
    : searching ? (en ? "No matching pairs" : "Tidak ada pair yang cocok")
    : emptyCategory(category, referenceTab ? referenceRows.length : categories[0].length)}
    {!loading && (!searching || referenceUnavailable) && <button type="button" className="ml-3 text-primary underline" onClick={() => void retryMarkets()}>{en ? "Retry" : "Coba lagi"}</button>}
  </span>;

  return (
    <>
      <LocalizedTitle text={en ? "Markets | Muani Exchange" : "Pasar | Muani Exchange"} />
      <div className="markets-page flex min-h-[calc(100dvh-3.5rem)] w-full flex-col">
        <div className="flex w-full flex-1 flex-col">
          <div className="h-6 flex relative overflow-hidden bg-color-003">
            <div className="w-[221.5125rem] h-6 flex z-1 min-w-full items-center shrink-0 [animation-name:scroll] [animation-duration:202.527s] [animation-timing-function:linear] [animation-iteration-count:infinite]">
              <div className="w-[221.5125rem] h-6 flex items-center shrink-0">
                <div className="h-6 block">
                  <div className="h-6 flex">
                    <div className="flex items-center text-muted-foreground h-full">
                      <div className="flex py-1 px-4 text-[0.625rem] font-semibold leading-3.5">
                        SPOT
                      </div>
                      <div className="h-6 block shrink-0 bg-border w-px" role="none" />
                    </div>
                    {quotedSpot.map(symbol => {
                      const { base, quote, price, change, chg } = values(symbol, false);
                      return <TextLink key={symbol} d={{ href: rowLink(symbol, false), label: `${base}/${quote}`, label2: change, label3: price }} styles={{ className2: tone(chg) }} />;
                    })}
                    <div className="flex items-center text-muted-foreground h-full">
                      <div className="h-6 block shrink-0 bg-border w-px" role="none" />
                      <div className="flex py-1 px-4 text-[0.625rem] font-semibold leading-3.5">
                        FUTURES
                      </div>
                      <div className="h-6 block shrink-0 bg-border w-px" role="none" />
                    </div>
                    {cryptoFutures.map(symbol => {
                      const { price, change, chg } = values(symbol, true);
                      return <TextLink2 key={symbol} d={{ href: rowLink(symbol, true), label: symbol.replace("/", ""), label2: change, label3: price, chg }} />;
                    })}
                  </div>
                </div>
              </div>
            </div>
          </div>
          <main className="flex flex-col w-full">
            {!STATIC_PREVIEW && <div className="flex mt-10 justify-center max-lg:mt-6">
              <div className="flex flex-col justify-center w-full max-w-[88rem] lg:px-6 max-lg:px-4 max-lg:max-w-full">
                <MarketBanners />
              </div>
            </div>}
            <div className="flex mt-4 flex-col items-center">
              <div className="flex flex-col gap-4 w-full max-w-[88rem] lg:px-6 max-lg:max-w-full">
                <div className="flex flex-col gap-4 max-lg:px-4">
                  <div className="flex justify-between items-center max-md:flex-col max-md:[align-items:initial]">
                    <h2 className="block [font-family:var(--font-body),sans-serif] text-[1.75rem] font-medium leading-10.5 max-md:mb-4 max-md:text-xl max-md:leading-7" data-component="heading">
                      <Copy text={"Market"} /></h2>
                  </div>
                  {Object.keys(reference).length > 0 && <p className="text-xs text-muted-foreground">{en
                    ? "Spot prices and 24h statistics may use indicative data. Orders match only on Muani."
                    : "Harga dan statistik 24 jam Spot dapat memakai data acuan. Order hanya dicocokkan di Muani."}</p>}
                  <div className="h-41.5 flex gap-4 overflow-x-auto overflow-y-hidden [scrollbar-width:none]" tabIndex={0} aria-label="Ringkasan pasar">
                    {cards.map(([title, index]) => (
                      <MediaTile key={title} title={title} empty={emptyCategory(index, quotedSpot.length)} rows={categoriesForSpot[index].slice(0, 3).map(symbol => {
                        const item = values(symbol, false);
                        return { symbol, href: rowLink(symbol, false), base: item.base, quote: item.quote, img: marketIcon(item.base), price: item.price, change: item.change, tone: tone(item.chg) };
                      })} onMore={() => select(index, "spot")} />
                    ))}
                  </div>
                  <div className="block text-sm leading-5 w-full" dir="ltr">
                    <div className="h-[3.0625rem] flex pb-2 items-center max-lg:h-[6.5625rem] max-lg:flex-col max-lg:items-start max-lg:gap-4">
                      <div className="h-[2.5625rem] border-b border-solid border-b-border block mr-6 flex-1 w-full">
                        <div className="block">
                          <div className="h-10 flex relative w-full">
                            <div className="h-10 block overflow-x-auto overflow-y-hidden [scrollbar-width:none] whitespace-nowrap text-nowrap w-full max-md:pr-12 max-md:scroll-pr-12">
                              <div className="flex items-center text-muted-foreground w-max min-w-full h-10 [&>button]:shrink-0" aria-orientation="horizontal" role="tablist">
                                {Tile_data.map(d => {
                                  const isSpot = d.label === "Spot";
                                  return <Tile key={d.id} d={{ ...d, ariaselected: isSpot && tab === "spot" }} styles={Tile_styles[isSpot && tab === "spot" ? 1 : 0]} onClick={isSpot ? () => select(0, "spot") : undefined} />;
                                })}
                                <button className={`h-9.5 border-b-2 border-solid flex p-2 justify-center items-center gap-2 font-semibold text-center cursor-pointer ${Tile_styles[perps ? 1 : 0].className}`} data-component="button" aria-controls="markets-tabs-content-perps" aria-selected={perps} id="markets-tabs-trigger-perps" role="tab" type="button" onClick={() => select(0, "perps")}>
                                  <span className="block">
                                    Futures
                                  </span>
                                  <div className="block py-0.5 px-2 rounded-sm text-primary text-xs leading-4 bg-accent">
                                    {maxLeverage ? `${maxLeverage}x` : unavailable}
                                  </div>
                                </button>
                                {referenceTabs.map(kind => <Tile key={kind} d={{ id: `markets-tabs-trigger-${kind}`, ariacontrols: `markets-tabs-content-${kind}`,
                                  ariaselected: tab === kind, label: kind === "forex" ? "Forex" : en ? "Commodities" : "Komoditas" }}
                                  styles={Tile_styles[tab === kind ? 1 : 0]} onClick={() => select(0, kind)} />)}
                              </div>
                            </div>
                            <div className="hidden h-full w-12 max-md:flex max-md:absolute max-md:top-0 max-md:-right-px max-md:z-10 max-md:min-w-0 max-md:justify-end max-md:items-center max-md:text-muted-foreground max-md:cursor-pointer" data-rasio-id="style-div">
                              <svg className="hidden max-md:w-5 max-md:h-5 max-md:block max-md:overflow-hidden max-md:align-middle" fill="none" height="16" viewBox="0 0 16 16" width="16" xmlns="http://www.w3.org/2000/svg">
                                <path fill="currentColor" fillRule="evenodd" d="M5.811 2.904a.552.552 0 0 1 .78-.13l.066.056 4.8 4.654c.258.25.278.686.06.965l-.06.066-4.8 4.655a.553.553 0 0 1-.846-.074.747.747 0 0 1 .007-.892l.058-.065 4.268-4.14-4.268-4.138a.743.743 0 0 1-.114-.883l.049-.074Z" clipRule="evenodd" />
                              </svg>
                            </div>
                          </div>
                        </div>
                      </div>
                      <label className="markets-search flex h-10 w-full min-w-0 cursor-text items-center gap-2 rounded-sm border border-transparent bg-color-004 px-3 text-muted-foreground lg:w-[23.5%] lg:min-w-75">
                        <span className="flex shrink-0 items-center" aria-hidden="true">
                          <svg className="w-auto h-4.5 block overflow-hidden align-middle" data-component="icon" fill="none" height="18" viewBox="0 0 18 18" width="18" xmlns="http://www.w3.org/2000/svg">
                            <path fillRule="evenodd" clipRule="evenodd" d="M8.16675 0.666992C12.3089 0.666992 15.6667 4.02486 15.6667 8.16699C15.6667 9.93764 15.0532 11.565 14.027 12.848L17.0893 15.9111C17.4148 16.2365 17.4148 16.7641 17.0893 17.0896C16.7889 17.39 16.3162 17.4131 15.9893 17.1589L15.9108 17.0896L12.8477 14.0272C11.5647 15.0534 9.9374 15.667 8.16675 15.667C4.02461 15.667 0.666748 12.3091 0.666748 8.16699C0.666748 4.02486 4.02461 0.666992 8.16675 0.666992ZM8.16675 2.33366C4.94509 2.33366 2.33341 4.94533 2.33341 8.16699C2.33341 11.3887 4.94509 14.0003 8.16675 14.0003C9.74214 14.0003 11.1717 13.3758 12.2213 12.3609C12.2406 12.334 12.2624 12.3095 12.2858 12.2861L12.3606 12.2215C13.3756 11.1719 14.0001 9.74239 14.0001 8.16699C14.0001 4.94533 11.3884 2.33366 8.16675 2.33366Z" fill="currentColor" />
                          </svg>
                        </span>
                        <LocalizedInput className="h-full w-full min-w-0 flex-1 font-medium text-foreground" aria-label="Cari aset" placeholder="Cari aset" type="search" autoComplete="off" value={search} onChange={e => { setSearch(e.target.value); setPage(0); }} />
                      </label>
                    </div>
                    <div className="block mt-2" aria-labelledby={`markets-tabs-trigger-${tab}`} id={`markets-tabs-content-${tab}`} role="tabpanel">
                      {(referenceTab || rows.some(row => "referenceOnly" in row)) && <p className="mb-3 px-2 text-xs text-muted-foreground max-lg:px-4">{en
                        ? "Forex and commodity prices and volumes are for reference only. Trading and transfers are unavailable for these instruments."
                        : "Harga dan volume Forex serta Komoditas hanya acuan. Trading dan transfer instrumen ini belum tersedia."}
                      </p>}
                      <div className="flex flex-col gap-3 w-full" dir="ltr">
                        <div className="flex flex-col gap-3 w-full">
                          {!referenceTab && <div className="block min-w-0 px-2">
                            <div className="flex relative w-full">
                              <div className="block overflow-x-auto overflow-y-hidden [scrollbar-width:none] whitespace-nowrap text-nowrap w-full">
                                <div className="flex items-center gap-2 text-muted-foreground h-9 w-full" aria-orientation="horizontal" role="tablist">
                                  {Tile2_data.map((d, i) => <Tile2 key={d.id} d={{ ...d, ariaselected: category === i }} styles={Tile2_styles[category === i ? 0 : 1]} onClick={() => select(i)} />)}
                                </div>
                              </div>
                              <div className="hidden h-full w-12 max-md:flex max-md:absolute max-md:top-0 max-md:-right-px max-md:z-10 max-md:min-w-0 max-md:justify-end max-md:items-center max-md:text-muted-foreground max-md:cursor-pointer" data-rasio-id="style-div-2">
                                <svg className="hidden max-md:w-5 max-md:h-5 max-md:block max-md:overflow-hidden max-md:align-middle" fill="none" height="16" viewBox="0 0 16 16" width="16" xmlns="http://www.w3.org/2000/svg">
                                  <path fill="currentColor" fillRule="evenodd" d="M5.811 2.904a.552.552 0 0 1 .78-.13l.066.056 4.8 4.654c.258.25.278.686.06.965l-.06.066-4.8 4.655a.553.553 0 0 1-.846-.074.747.747 0 0 1 .007-.892l.058-.065 4.268-4.14-4.268-4.138a.743.743 0 0 1-.114-.883l.049-.074Z" clipRule="evenodd" />
                                </svg>
                              </div>
                            </div>
                          </div>}
                          <div className="block mt-2" aria-labelledby={referenceTab ? undefined : Tile2_data[category].id} id={referenceTab ? undefined : Tile2_data[category].ariacontrols} role={referenceTab ? undefined : "tabpanel"}>
                            <div className="block relative overflow-x-auto overflow-y-hidden w-full" tabIndex={0} aria-label="Daftar harga aset">
                              <table className="hidden max-md:w-[22.1875rem] max-lg:table max-lg:text-xs max-lg:leading-4 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px] md:max-lg:w-184" id="market-compact">
                                <thead className="hidden max-lg:h-[40.5px] max-lg:table-header-group max-lg:align-middle max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                                  <tr className="hidden max-lg:h-[40.5px] max-lg:border-b max-lg:border-solid max-lg:border-b-border max-lg:table-row max-lg:align-middle max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                                    <th className="hidden max-md:w-[10.3125rem] max-lg:h-[40.5px] max-lg:table-cell max-lg:sticky max-lg:left-0 max-lg:z-1 max-lg:py-3 max-lg:pl-2 max-lg:align-middle max-lg:text-muted-foreground max-lg:font-medium max-lg:text-left max-lg:bg-color-003 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px] md:max-lg:w-[21.375rem]" colSpan={1}>
                                      <button className="hidden max-lg:h-4 max-lg:flex max-lg:items-center max-lg:text-center max-lg:cursor-pointer max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px] md:max-lg:gap-1" aria-label="sort">
                                        <div className="hidden max-lg:block max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                                          <Copy text={en ? `Asset / 24H Volume${volumeUnit}` : `Aset / Vol 24H${volumeUnit}`} /></div>
                                        <div className="hidden max-lg:flex max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                                          <svg className="hidden max-lg:w-auto max-lg:h-4 max-lg:block max-lg:overflow-hidden max-lg:align-middle max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]" fill="none" height="16" viewBox="0 0 24 24" width="16" xmlns="http://www.w3.org/2000/svg">
                                            <path fillRule="evenodd" clipRule="evenodd" d="M7.29821 14.298C7.69583 13.9007 8.33813 13.9007 8.73575 14.298L11.9949 17.5318L15.2642 14.3082C15.6619 13.9109 16.3042 13.9109 16.7018 14.3082C17.0994 14.7056 17.0994 15.3474 16.7018 15.7448L12.7188 19.702C12.3212 20.0993 11.6788 20.0993 11.2812 19.702L7.29821 15.7346C6.9006 15.3372 6.9006 14.6954 7.29821 14.298ZM12.7188 4.29801L16.7018 8.25522C17.0994 8.65257 17.0994 9.29445 16.7018 9.6918C16.3042 10.0891 15.6619 10.0891 15.2642 9.6918L11.9949 6.46817L8.73575 9.70199C8.33813 10.0993 7.69583 10.0993 7.29821 9.70199C6.9006 9.30463 6.9006 8.66276 7.29821 8.2654L11.2812 4.29801C11.6788 3.90066 12.3212 3.90066 12.7188 4.29801Z" fill="currentColor" />
                                          </svg>
                                        </div>
                                      </button>
                                    </th>
                                    <th className="hidden max-md:w-47.5 max-lg:h-[40.5px] max-lg:table-cell max-lg:relative max-lg:py-3 max-lg:pr-2 max-lg:align-middle max-lg:text-muted-foreground max-lg:font-medium max-lg:text-left max-lg:bg-color-003 max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px] md:max-lg:w-[24.625rem]" colSpan={1}>
                                      <div className="hidden max-lg:h-4 max-lg:flex max-lg:justify-end max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                                        <button className="hidden max-lg:h-4 max-lg:flex max-lg:items-center max-lg:text-center max-lg:cursor-pointer max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px] md:max-lg:gap-1" aria-label="sort">
                                          <div className="hidden max-lg:block max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                                            <Copy text={`${en && !mixedCurrencies ? `Price (${currency})` : priceLabel} / 24H Change`} /></div>
                                          <div className="hidden max-lg:flex max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                                            <svg className="hidden max-lg:w-auto max-lg:h-4 max-lg:block max-lg:overflow-hidden max-lg:align-middle max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]" fill="none" height="16" viewBox="0 0 24 24" width="16" xmlns="http://www.w3.org/2000/svg">
                                              <path fillRule="evenodd" clipRule="evenodd" d="M7.29821 14.298C7.69583 13.9007 8.33813 13.9007 8.73575 14.298L11.9949 17.5318L15.2642 14.3082C15.6619 13.9109 16.3042 13.9109 16.7018 14.3082C17.0994 14.7056 17.0994 15.3474 16.7018 15.7448L12.7188 19.702C12.3212 20.0993 11.6788 20.0993 11.2812 19.702L7.29821 15.7346C6.9006 15.3372 6.9006 14.6954 7.29821 14.298ZM12.7188 4.29801L16.7018 8.25522C17.0994 8.65257 17.0994 9.29445 16.7018 9.6918C16.3042 10.0891 15.6619 10.0891 15.2642 9.6918L11.9949 6.46817L8.73575 9.70199C8.33813 10.0993 7.69583 10.0993 7.29821 9.70199C6.9006 9.30463 6.9006 8.66276 7.29821 8.2654L11.2812 4.29801C11.6788 3.90066 12.3212 3.90066 12.7188 4.29801Z" fill="currentColor" />
                                            </svg>
                                          </div>
                                        </button>
                                      </div>
                                    </th>
                                  </tr>
                                </thead>
                                <tbody className="hidden max-lg:table-row-group max-lg:align-middle max-lg:[border-collapse:collapse] max-lg:[border-spacing:2px]">
                                  {rows.map(d => <MediaTile2 key={d.key} d={{ ...d, text2: `Vol. ${d.text2}${d.volumeCurrency && d.text2 !== unavailable ? ` ${d.volumeCurrency}` : ""}` }} styles={{ ...compactStyle, className8: tone(d.chg) }} />)}
                                  {noResults && <tr><td colSpan={2} className="p-4 text-muted-foreground">{noResults}</td></tr>}
                                </tbody>
                              </table>
                              <table className="table text-xs leading-4 [border-collapse:collapse] [border-spacing:2px] w-full max-lg:hidden" id="market-wide">
                                <thead className="h-[40.5px] table-header-group align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                                  <tr className="h-[40.5px] border-b border-solid border-b-border table-row align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                                    {MediaTile3_data.map((d, i) => <MediaTile3 key={i} d={i === 1 ? { label: priceLabel } : d} styles={MediaTile3_styles[i]} />)}
                                    <th className="w-[14.325rem] table-cell relative py-3 align-middle text-muted-foreground font-medium text-left bg-color-003 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" colSpan={1}>
                                      24H Low/High
                                    </th>
                                    <th className="w-[13rem] h-[40.5px] table-cell relative py-3 pr-4 align-middle text-muted-foreground font-medium text-right bg-color-003 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" colSpan={1}>
                                      <div className="h-4 flex justify-end [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                                        <button className="h-4 flex items-center gap-1.5 text-center cursor-pointer [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" data-component="button" aria-label="sort">
                                          <div className="block [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                                            Volume 24H{volumeUnit}
                                          </div>
                                          <div className="flex [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                                            <svg className="w-auto h-4 block overflow-hidden align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" data-component="icon" fill="none" height="16" viewBox="0 0 24 24" width="16" xmlns="http://www.w3.org/2000/svg">
                                              <path fillRule="evenodd" clipRule="evenodd" d="M7.29821 14.298C7.69583 13.9007 8.33813 13.9007 8.73575 14.298L11.9949 17.5318L15.2642 14.3082C15.6619 13.9109 16.3042 13.9109 16.7018 14.3082C17.0994 14.7056 17.0994 15.3474 16.7018 15.7448L12.7188 19.702C12.3212 20.0993 11.6788 20.0993 11.2812 19.702L7.29821 15.7346C6.9006 15.3372 6.9006 14.6954 7.29821 14.298ZM12.7188 4.29801L16.7018 8.25522C17.0994 8.65257 17.0994 9.29445 16.7018 9.6918C16.3042 10.0891 15.6619 10.0891 15.2642 9.6918L11.9949 6.46817L8.73575 9.70199C8.33813 10.0993 7.69583 10.0993 7.29821 9.70199C6.9006 9.30463 6.9006 8.66276 7.29821 8.2654L11.2812 4.29801C11.6788 3.90066 12.3212 3.90066 12.7188 4.29801Z" fill="currentColor" />
                                            </svg>
                                          </div>
                                        </button>
                                      </div>
                                    </th>
                                    <th className="w-[11.9375rem] table-cell relative py-3 align-middle text-muted-foreground font-medium text-left bg-color-003 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" colSpan={1}>
                                      24H Chart
                                    </th>
                                    <th className="w-24 table-cell relative py-3 pr-2 align-middle text-muted-foreground font-medium text-left bg-color-003 [border-collapse:collapse] [border-spacing:2px] max-lg:hidden" colSpan={1} />
                                  </tr>
                                </thead>
                                <tbody className="table-row-group align-middle [border-collapse:collapse] [border-spacing:2px] max-lg:hidden">
                                  {rows.map(d => <MediaTile4 key={d.key} d={d} styles={wideStyle} />)}
                                  {noResults && <tr><td colSpan={7} className="p-4 text-muted-foreground">{noResults}</td></tr>}
                                </tbody>
                              </table>
                            </div>
                            {!referenceTab && <nav aria-label="Pagination" className="my-2 flex flex-wrap items-center gap-1.5 sm:gap-2">
                              <button className="w-8 h-8 border border-solid border-border flex rounded-sm justify-center items-center text-xs font-semibold leading-4 text-center whitespace-nowrap text-nowrap cursor-pointer disabled:opacity-50 disabled:cursor-default" data-component="button" aria-label="Previous page" disabled={activePage === 0} type="button" onClick={() => setPage(activePage - 1)}>
                                <svg className="w-4 h-4 block shrink-0 overflow-hidden align-middle pointer-events-none" data-component="icon" fill="none" height="20" viewBox="0 0 20 20" width="20" xmlns="http://www.w3.org/2000/svg">
                                  <path fill="currentColor" fillRule="evenodd" clipRule="evenodd" d="M12.7354 16.3704C12.4883 16.6966 12.0699 16.7584 11.7596 16.5315L11.6779 16.4625L5.67792 10.6443C5.35558 10.3317 5.33078 9.78691 5.60353 9.4386L5.67792 9.35587L11.6779 3.5377C11.9924 3.23273 12.4659 3.27394 12.7354 3.62973C12.9825 3.95587 12.9725 4.43314 12.7269 4.74532L12.6541 4.82613L7.31887 10.0001L12.6541 15.174C12.9424 15.4536 12.997 15.927 12.7965 16.278L12.7354 16.3704Z" />
                                </svg>
                              </button>
                              {Array.from({ length: pages }, (_, i) => <Tile3 key={i} d={{ label: String(i + 1), active: i === activePage }} styles={{ className: i === activePage ? "border-primary text-primary cursor-pointer" : "border-border cursor-pointer" }} onClick={() => setPage(i)} />)}
                              <button className="w-8 h-8 border border-solid border-border flex rounded-sm justify-center items-center text-xs font-semibold leading-4 text-center whitespace-nowrap text-nowrap cursor-pointer disabled:opacity-50 disabled:cursor-default" data-component="button" aria-label="Next page" disabled={activePage >= pages - 1} type="button" onClick={() => setPage(activePage + 1)}>
                                <svg className="w-4 h-4 block shrink-0 overflow-hidden align-middle pointer-events-none" data-component="icon" fill="none" height="16" viewBox="0 0 16 16" width="16" xmlns="http://www.w3.org/2000/svg">
                                  <path fill="currentColor" fillRule="evenodd" d="M5.811 2.904a.552.552 0 0 1 .78-.13l.066.056 4.8 4.654c.258.25.278.686.06.965l-.06.066-4.8 4.655a.553.553 0 0 1-.846-.074.747.747 0 0 1 .007-.892l.058-.065 4.268-4.14-4.268-4.138a.743.743 0 0 1-.114-.883l.049-.074Z" clipRule="evenodd" />
                                </svg>
                              </button>
                            </nav>}
                          </div>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </main>
        </div>
      </div>
      <div className="block pointer-events-none" aria-label="Notifications (F8)" role="region">
        <ol className="h-4 flex fixed right-0 bottom-8 left-215 z-100 max-w-105 p-2 flex-col gap-2 [list-style-type:none] list-outside pointer-events-none max-h-screen max-md:left-0 md:max-lg:left-87 2xl:left-375" />
      </div>
    </>
  );
}
