// Run after next build: node checks/trade-first-paint.check.mjs
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

for (const locale of ['id', 'en']) for (const market of ['BTC_IDR', 'futures']) {
  const route = `/pro/${locale}/trade/${market}`;
  const html = readFileSync(new URL(`../out${route}.html`, import.meta.url), 'utf8')
    .split('<body')[1].replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, '');
  assert.doesNotMatch(html, /Memuat data pasar|Loading market data/i, route);
  for (const panel of ['id="terminal-chart-panel"', 'class="terminal-book"', 'class="order-preview ']) {
    assert(html.includes(panel), `${route}: missing ${panel} in initial HTML`);
  }
  const ticket = html.match(/<section class="order-preview [\s\S]*?<\/section>/)?.[0];
  const controls = ticket?.match(/<(?:button|input|select)\b[^>]*>/gi) ?? [];
  assert(controls.length > 0 && controls.every(tag => /\sdisabled(?:[\s=>]|\/)/.test(tag)), `${route}: order controls must be disabled before catalogue verification`);
}
console.log('Spot/Futures ID/EN: first-paint HTML renders terminal panels with order controls disabled.');
