import type { FuturesReplayOrder } from "./api";
import type { FuturesSide } from "./futures";

export type ReplayTarget = { symbol: string; side: FuturesSide } & (
  { closeId: number } | { position: { walletId: number; end: number; mark: number | null } });
export type ReplayAnchor = { symbol: string; side: FuturesSide; end: number } & (
  { closeId: number } | { position: { lots: number; share: number | null; entry: number | null; mark: number | null } });
type Bar = readonly [number, number, number, number, number, number];
export type ReplayFrame = {
  time: number; price: number | null; pnl: number | null; realized: number;
  kind: "entry" | "add" | "reduce" | "exit" | "protection" | "snapshot" | "candle"; bar?: Bar;
};
export type Replay = {
  symbol: string; side: FuturesSide; start: number; end: number; closed: boolean;
  step: number; resolution: string; missing: number; frames: ReplayFrame[];
};

type Fill = { frame: ReplayFrame; lots: number; entry: number; share: number };
type Timeline = Omit<Replay, "frames" | "missing"> & { fills: Fill[]; mark: number | null };
const steps = [["1", 1], ["5", 5], ["15", 15], ["30", 30], ["60", 60], ["240", 240], ["1D", 1440]] as const;
const numeric = (value: unknown) => typeof value === "number" ? value : typeof value === "string" && value.length <= 64 && /^[-+]?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i.test(value) ? Number(value) : NaN;
const positive = (value: number | null): value is number => value !== null && Number.isFinite(value) && value > 0;
const validTime = (ms: number) => Number.isSafeInteger(ms) && ms >= 1e12 && ms < 1e13;
function timestamp(value: unknown) {
  return typeof value === "string" && /^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$/.test(value)
    ? Date.parse(`${value.replace(" ", "T")}+08:00`) : numeric(value);
}
const direction = (side: FuturesSide) => side === "Long" ? 1 : -1;
const incomplete = (): never => { throw new Error("incomplete_history"); };

/** Build a display-only timeline. Legacy order timestamps are approximations, not an execution log. */
export function positionTimeline(rows: readonly FuturesReplayOrder[], target: ReplayAnchor): Timeline {
  if (!validTime(target.end) || !/^[A-Z0-9]{1,24}\/USDT$/.test(target.symbol) || !["Long", "Short"].includes(target.side)) return incomplete();
  const executions = rows.flatMap(order => {
    if (!order || order.symbol !== target.symbol || !["OPEN", "CLOSE"].includes(order.entrustType) || !["BUY", "SELL"].includes(order.direction)) return incomplete();
    const open = order.entrustType === "OPEN";
    if (((order.direction === "BUY") === open ? "Long" : "Short") !== target.side) return [];
    const quantity = numeric(order.tradedVolume);
    if ((order.status === "ENTRUST_CANCEL" || order.status === "ENTRUST_FAILURE") && quantity === 0) return [];
    const price = numeric(order.tradedPrice), share = numeric(order.shareNumber), reported = numeric(order.profitAndLoss);
    const placed = timestamp(order.createTime), trigger = timestamp(order.triggeringTime);
    const protection = !open && numeric(order.triggerPrice) > 0;
    // A resting/conditional order can fill long after submission; do not infer its fill from the candle touching a price.
    if (order.status !== "ENTRUST_SUCCESS" || order.type !== "MARKET_PRICE" || order.isBlast !== 0 || order.isFromSpot !== 0 ||
        !Number.isSafeInteger(quantity) || quantity <= 0 || quantity !== numeric(order.volume) || !positive(price) || !positive(share) ||
        (!open && !Number.isFinite(reported)) || !validTime(placed) || (protection && (!validTime(trigger) || trigger < placed || trigger - placed > 1000))) return incomplete();
    const time = protection ? trigger : placed;
    if (time > target.end) return incomplete();
    return [{ id: order.id, time, open, protection, quantity, price, share, reported }];
  }).sort((a, b) => a.time - b.time);
  if (executions.some((fill, i) => fill.time === executions[i - 1]?.time)) return incomplete();

  let fills: Fill[] = [], lots = 0, entry = 0, realized = 0, selected = false;
  const closed = "closeId" in target;
  for (const event of executions) {
    if (lots && fills[0].share !== event.share) return incomplete();
    let kind: ReplayFrame["kind"];
    if (event.open) {
      kind = lots ? "add" : "entry";
      entry = lots ? (entry * lots + event.price * event.quantity) / (lots + event.quantity) : event.price;
      lots += event.quantity;
    } else {
      if (event.quantity > lots) return incomplete();
      const size = event.quantity * event.share;
      const expected = direction(target.side) * (event.price - entry) * size;
      // Allow persisted price/principal rounding, not a different entry basis or a clipped settlement.
      const tolerance = 1e-8 + size * (1e-8 * (fills.length + 2) + Math.max(entry, event.price) * 1e-13);
      if (!Number.isFinite(expected) || !Number.isFinite(tolerance) || Math.abs(expected - event.reported) > tolerance) return incomplete();
      lots -= event.quantity;
      realized += event.reported;
      kind = event.protection ? "protection" : lots ? "reduce" : "exit";
      if (closed && event.id === target.closeId) {
        if (lots !== 0) throw new Error("partial_close");
        selected = true;
      }
    }
    const pnl = realized + direction(target.side) * (event.price - entry) * (lots * event.share);
    if (!Number.isSafeInteger(lots) || ![entry, realized, pnl].every(Number.isFinite)) return incomplete();
    fills.push({ frame: { time: event.time, price: event.price, pnl, realized, kind }, lots, entry, share: event.share });
    if (!lots) {
      if (selected) break;
      fills = []; entry = 0; realized = 0;
    }
  }
  const last = fills.at(-1);
  if (!last || (closed ? !selected || lots !== 0 : !lots)) return incomplete();
  if (!closed) {
    const now = target.position;
    if (now.lots !== lots || now.share !== last.share || !positive(now.entry) ||
        Math.abs(now.entry - last.entry) > 1e-8 * (fills.length + 2) + last.entry * 1e-13) return incomplete();
  }
  const start = fills[0].frame.time, end = closed ? last.frame.time : target.end;
  // ponytail: at most 300 complete candles; add server pagination for longer trades.
  const period = steps.find(([, minutes]) => end - start <= 300 * minutes * 60_000);
  if (!period) throw new Error("range_too_long");
  return { symbol: target.symbol, side: target.side, start, end, closed, step: period[1] * 60_000, resolution: period[0], fills, mark: closed ? null : target.position.mark };
}

export function withReplayCandles({ fills, mark, ...timeline }: Timeline, bars: readonly Bar[]): Replay {
  const { start, end, step, side, closed } = timeline;
  // A boundary candle may include moves outside the holding interval. Never reveal it as a full candle.
  const complete = bars.filter(bar => bar[0] >= start && bar[0] + step <= end);
  if (!complete.length) throw new Error("no_candles");
  const offset = complete[0] ? complete[0][0] % step : 0;
  if (complete.some((bar, i) => bar[0] % step !== offset || (i > 0 && bar[0] <= complete[i - 1][0]))) throw new Error("candles_unavailable");
  const expected = Math.max(0, Math.floor((end - offset) / step) - Math.ceil((start - offset) / step));
  const frames: ReplayFrame[] = [];
  let cursor = 0;
  for (const bar of complete) {
    const time = bar[0] + step;
    while (cursor < fills.length && fills[cursor].frame.time < time) frames.push(fills[cursor++].frame);
    const state = fills[cursor - 1];
    const pnl = state.frame.realized + direction(side) * (bar[4] - state.entry) * (state.lots * state.share);
    frames.push({ bar, time, price: bar[4], pnl: Number.isFinite(pnl) ? pnl : null, realized: state.frame.realized, kind: "candle" });
  }
  frames.push(...fills.slice(cursor).map(fill => fill.frame));
  if (!closed) {
    const state = fills[fills.length - 1];
    const pnl = positive(mark) ? state.frame.realized + direction(side) * (mark - state.entry) * (state.lots * state.share) : NaN;
    frames.push({ time: end, price: mark, pnl: Number.isFinite(pnl) ? pnl : null, realized: state.frame.realized, kind: "snapshot" });
  }
  return { ...timeline, missing: Math.max(0, expected - complete.length), frames };
}
