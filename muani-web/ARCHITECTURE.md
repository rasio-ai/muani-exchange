# ARCHITECTURE.md

## Overview

Muani Pro is a static Next.js App Router frontend. The backend in this repository provides market data, authentication, balances, and orders.

## Structure

- `src/app/layout.tsx`: root App Router layout, language, metadata, viewport, JSON-LD, and shared shell.
- `src/app/pro/id/`: route implementations. `src/app/pro/en/` reuses the same screens and keeps its own route metadata where needed.
- `src/app/globals.css`: reset, font faces, design tokens, and global page base.
- `src/app/rasio-chrome.css` and route-local `rasio.css`: shared shell and route styles.
- `src/app/rasio-meta.ts`: shared layout anchor types.
- `src/app/components/`: shared account, navigation, and terminal UI. Shared chart renderers and chart controls live under `src/app/pro/id/trade/_components/`.
- `src/lib/`: account API, shared market feeds, STOMP, and other non-UI code.
- `public/assets/`: assets served by the frontend.
- `checks/`: manual smoke scripts and the P2P feed check. `npm test` (Node 24) runs only offline tests.

## Styling

The generator uses Tailwind classes for declarations that can be represented as stable utilities. Some styles remain in `rasio.css` because they are route-scoped, pseudo-element based, keyframe based, interaction-state based, or too specific to translate safely without changing the rendered result.

## Anchors

`data-rasio-id` exists in delivered apps where runtime utilities or generated CSS still need a stable DOM anchor. Validation-only capture ids are stripped from production output and should not be reintroduced.

## Routes

- `/pro/id/markets`: Markets
- `/pro/id/trade/BTC_IDR`: Spot
- `/pro/id/trade/futures`: Futures
- `/pro/id/login`, `/pro/id/dashboard`: operator-provisioned account login and authenticated overview.
- `/pro/id/wallet`: account balances and internal USDT transfers.
- `/pro/id/history/spot/openorders`, `/pro/id/history/futures/openorders`, `/pro/id/history/funding/depositwithdraw`: account order, fill, funding, and transfer history.
- `/pro/id/account`: profile, security and identity status tabs; `/pro/id/referral`: account referral code when available.
- `/pro/id/register`: registration is closed in the documented self-hosted mode. Google and Apple buttons have no OAuth integration.

English equivalents use `/pro/en/`.

## Local exchange

Run from `muani-web`. To use backend features from the loopback preview, point a local gateway at the API services and have it listen on `http://127.0.0.1:8801`:

- Development with hot reload: `node preview.mjs --dev`.
- Static export preview: run `npm run build`, then `node preview.mjs`.
- Open `http://127.0.0.1:3000/pro/id/markets`; set `PORT` if 3000 is occupied.

`preview.mjs` proxies REST and WebSocket requests on loopback. `src/lib/api.ts` uses form POST and `x-auth-token` for member requests. Sessions, wallet reads, orders, fills (`includeFills`), transfers (`/uc/asset/transfers`), and histories use the backend. Order and transfer writes never retry automatically.

The shared USDT-M pool serves BTC, ETH, LTC and SOL through `POST /swap/wallet/usdt-account`. The ticket uses risk-adjusted `available` with no Spot top-up. Shared transfers omit wallet IDs. An explicitly disabled pool or HTTP 404 keeps the legacy contract-wallet flow; failed or stale account data is not a legacy balance. Wallet totals count shared cash and holds once, not marked equity.

Markets and ticker links choose a pair with `?symbol=BASE%2FUSDT`. Muani Spot shows HTX reference candles, depth and public trades converted to IDR. The local USDT matcher owns user orders and fills. Futures uses `/swap`; TradFi uses its reference feeds without CFD order entry. Public feeds use REST and supported STOMP streams. Missing or stale data must not appear as fabricated prices or fills.

## Deployment

Use a same-origin HTTPS gateway for REST and WebSocket, as described in the [self-hosting guide](../infra/README.md). `preview.mjs` is for local use only. See the [root README](../README.md#lisensi-dan-aset) for code licensing and third-party assets.
