# AGENTS.md

Muani Pro is a static Next.js App Router frontend for the parent Excv22 exchange. Preserve the existing layout unless the request calls for a UI change.

## Run

- `node preview.mjs --dev`: local development with the parent exchange gateway at `127.0.0.1:8801`.
- `npm run build`, then `node preview.mjs`: static preview.
- `npm test` (Node 24): offline source checks. `checks/` also has manual smoke scripts; do not run browser checks against a signed-in profile or production.

## Layout and market data

- `src/app/components/`: shared UI. Routes live under `src/app/pro/`.
- `src/app/rasio-chrome.css` and route-local `rasio.css`: layout and interaction CSS.
- `src/app/rasio-meta.ts`: shared anchor types. Update CSS selectors and `data-rasio-id` together.
- `public/assets/rasio/`: fonts, images, and SVGs used by the UI.
- `preview.mjs` binds loopback and forwards same-origin `/market`, `/swap`, `/uc`, and `/exchange` traffic to the parent gateway. P2P forwards only the three read-only `/otc` form endpoints; it sends no session token. The backend owns auth and orders; the preview only forwards requests. Keep provider feeds on the backend. Do not use the preview for public hosting.
- Spot `BTC_IDR`: the live reference uses public HTX candles and trades converted to IDR. The local USDT matcher, executable book, and private fills stay separate. Never import reference trades as local fills.
- `/pro/{id,en}/tradfi/XAUUSD`: read-only HTX perpetual charts and reference quotes for the five listed Forex/commodity aliases. No CFD execution or direct FX/metals spot quotes.
- `/pro/{id,en}/p2p-trade`: read-only. Prefer explicit `fiatCurrency: "IDR"`. The legacy bridge checks only the two documented fixed USDT migrations against live listing, detail, and country metadata; remove it after updating the OTC JAR. Run `npm test` for parser and request checks.
