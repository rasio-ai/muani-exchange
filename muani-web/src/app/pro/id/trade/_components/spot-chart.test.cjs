// Run: npm test
const assert = require("node:assert/strict");
const { readFileSync } = require("node:fs");
const { test } = require("node:test");
const { renderToStaticMarkup } = require("react-dom/server");
const { createElement } = require("react");
const ts = require("typescript");
const moduleExports = {};
const { outputText } = ts.transpileModule(readFileSync(require.resolve("./spot-chart.tsx"), "utf8"), {
  compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX, target: ts.ScriptTarget.ES2022 },
});
const load = name => name.endsWith("/lib/spot-feed") ? {} : name.endsWith("/lib/futures") ? require("../../../../../lib/futures.ts") : require(name);
new Function("require", "exports", outputText)(load, moduleExports);
const render = (bars, fx, symbol = "BTC/USDT") => renderToStaticMarkup(createElement(moduleExports.SpotChart, { bars, fx, resolution: "15", symbol }));

test("selects latest valid OHLCV by timestamp and converts only prices", () => {
  const bars = [[1_800_000, 10, 12, 9, 11, 7.5], [900_000, 2, 4, 1, 3, 2], [2_700_000, 500, 400, 1, 50, 1]];
  const chart = render(bars, 15000);
  for (const value of ["150.000", "180.000", "135.000", "165.000", "7,5"]) assert.match(chart, new RegExp(`>${value.replace(".", "\\.")}<`));
  assert.match(chart, /1970-01-01T00:30:00\.000Z/);
  assert.match(render(bars, null), /Kurs USDT\/IDR belum tersedia/);
  assert.match(render([], 15000), /Data grafik belum tersedia/);
  assert.match(render(bars, 15000, "SOL/USDT"), /Grafik SOL\/IDR/);
});

test("TradFi OHLC table keeps USDT quote units and omits the optional volume pane", () => {
  const chart = renderToStaticMarkup(createElement(moduleExports.SpotChart, { bars: [[1_800_000, 3762, 3770, 3755, 3765, 7]], fx: 1, resolution: "60", symbol: "XAU/USDT", market: "swap", currency: "USDT", showVolume: false, table: true, en: true }));
  assert.match(chart, /OHLC table XAU\/USDT/);
  assert.match(chart, /Close \(USDT\)/);
  assert.match(chart, />3,765\.00</);
  assert.doesNotMatch(chart, /Volume|data-spot-kline|XAU\/USD"/);
});

test("mounts a decorative watermark in the candle plot and follows the app theme", async () => {
  const effects = [], brands = [], exports = {};
  const documentElement = { dataset: {} };
  let onThemeChange;
  const chart = {
    getDom(pane, position) {
      if (pane === undefined) return null;
      assert.deepEqual([pane, position], ["candle_pane", "main"]);
      return { prepend: brand => brands.push(brand) };
    },
    setScrollEnabled() {}, setZoomEnabled() {}, setSymbol() {}, setPeriod() {}, setDataLoader() {}, createIndicator() {}, setStyles() {},
  };
  let refCount = 0;
  const react = {
    useEffect: effect => effects.push(effect), useMemo: fn => fn(), useState: value => [value, () => {}],
    useRef: value => ({ current: refCount++ === 0 ? {} : value }),
  };
  const mocked = name => ({ react, klinecharts: { init: () => chart, dispose() {} } })[name] ?? load(name);
  new Function("require", "exports", "document", "ResizeObserver", "MutationObserver", "getComputedStyle", outputText)(
    mocked, exports, { documentElement, createElement: tag => ({
      tag, style: {}, attributes: {}, children: [],
      append(...nodes) { this.children.push(...nodes); },
      setAttribute(key, value) { this.attributes[key] = value; },
    }) },
    class { observe() {} disconnect() {} },
    class { constructor(callback) { onThemeChange = callback; } observe() {} disconnect() {} },
    () => ({ getPropertyValue: () => "" }),
  );
  exports.SpotChart({ bars: [], fx: 1, resolution: "15", symbol: "BTC/USDT" });
  const cleanup = effects[2]();
  try {
    await new Promise(resolve => setImmediate(resolve));
    assert.equal(brands.length, 1);
    const [brand] = brands;
    const [muani, credit] = brand.children;
    const [rasio] = credit.children;
    assert.equal(brand.attributes["aria-hidden"], "true");
    assert.equal(brand.style.pointerEvents, "none");
    assert.equal(credit.textContent, "By");
    assert.equal(muani.alt, "");
    assert.equal(rasio.alt, "");
    assert.equal(rasio.src, "/assets/rasio/svg/rasio.svg");
    assert.equal(muani.src, "/assets/rasio/svg/muani-light.svg");
    assert.equal(rasio.style.filter, "brightness(0) invert(1)");
    documentElement.dataset.theme = "light";
    onThemeChange();
    assert.equal(muani.src, "/assets/rasio/svg/muani-dark.svg");
    assert.equal(rasio.style.filter, "none");
    documentElement.dataset.theme = "dark";
    onThemeChange();
    assert.equal(muani.src, "/assets/rasio/svg/muani-light.svg");
    assert.equal(rasio.style.filter, "brightness(0) invert(1)");
  } finally {
    cleanup();
  }
});

test("depth uses cumulative BTC, converts prices, and never invents orders", () => {
  const depth = {};
  const { outputText } = ts.transpileModule(readFileSync(require.resolve("./spot-depth.tsx"), "utf8"), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, jsx: ts.JsxEmit.ReactJSX },
  });
  new Function("require", "exports", outputText)((name) => name.endsWith("/locale") ? { useLocale: () => "id" } : require(name), depth);
  const book = { bid: [{ price: 8, amount: 2 }, { price: 9, amount: 1 }], ask: [{ price: 11, amount: 4 }] };
  assert.deepEqual(depth.depthPoints(book.bid, true, 15000), [{ price: 135000, total: 1 }, { price: 120000, total: 3 }]);
  assert.match(renderToStaticMarkup(createElement(depth.default, { book, fx: 15000, base: "SOL" })), /Bid 3 SOL · Ask 4 SOL/);
  assert.match(renderToStaticMarkup(createElement(depth.default, { book: { bid: [], ask: [] }, fx: 15000, base: "SOL" })), /Belum ada order terbuka/);
});
