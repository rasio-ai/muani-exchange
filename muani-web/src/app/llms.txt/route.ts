export const dynamic = "force-static";

export function GET() {
  return new Response(`# Muani Exchange

Self-hosted exchange frontend using the MUANI Backend.

- [Markets](/pro/id/markets)
- [Spot](/pro/id/trade/BTC_IDR)
- [Futures](/pro/id/trade/futures)
`, { headers: { "content-type": "text/plain; charset=utf-8" } });
}
