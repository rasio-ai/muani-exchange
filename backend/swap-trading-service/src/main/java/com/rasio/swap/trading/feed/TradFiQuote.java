package com.rasio.swap.trading.feed;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.rasio.swap.core.entity.KLine;
import com.rasio.swap.trading.feed.TradFiUpstream.Slot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Future;

/** Public HTX reference quotes. Never route these prices or sizes through the matcher. */
@RestController
public class TradFiQuote {
    private static final String ORIGIN = "https://api.hbdm.vn";
    static final long BOOK_AGE = 60_000, MARK_AGE = 180_000, STATS_AGE = 90_000;
    static final long WINDOW_STEP = 300_000, WINDOW_AGE = 2 * WINDOW_STEP;
    private static final int WINDOW_BARS = 288;
    @Value("${tm.feed.tradfi-reference.enabled:false}")
    private boolean enabled;
    // ponytail: fixed slots per listed contract; rolling OHLC ends at the most recent closed 5min candle.
    private final Map<String, Slot<Map<String, Number>>> cache = new ConcurrentHashMap<>();

    @GetMapping("/reference/quote")
    public ResponseEntity<?> quote(@RequestParam String symbol) {
        long deadline = TradFiUpstream.deadline();
        String contract = TradFiHistory.contract(symbol);
        if (contract == null) return ResponseEntity.badRequest().build();
        if (!enabled) return ResponseEntity.status(503).build();
        Slot<Map<String, Number>> book = slot(contract, "book", 3_000,
                () -> book(get("/linear-swap-ex/market/bbo", contract, ""), contract, System.currentTimeMillis()));
        Slot<Map<String, Number>> stats = slot(contract, "stats", 15_000,
                () -> stats(get("/linear-swap-ex/market/detail/merged", contract, ""), contract, System.currentTimeMillis()));
        Slot<Map<String, Number>> mark = slot(contract, "mark", 10_000,
                () -> mark(get("/index/market/history/linear_swap_mark_price_kline", contract, "&period=1min&size=2"), contract, System.currentTimeMillis()));
        Slot<Map<String, Number>> window = slot(contract, "window24h", 20_000, () -> {
            long now = System.currentTimeMillis();
            return window24h(get("/linear-swap-ex/market/history/kline", contract, "&period=5min&size=290", 128 * 1024), contract, now);
        });
        Future<?> bookRead = TradFiUpstream.refresh(deadline, book, window);
        Future<?> statsRead = TradFiUpstream.refresh(deadline, stats, window);
        Future<?> markRead = TradFiUpstream.refresh(deadline, mark, window);
        Future<?> windowRead = bookRead == null || statsRead == null || markRead == null
                ? TradFiUpstream.refresh(deadline, window) : null;
        TradFiUpstream.await(deadline, bookRead, statsRead, markRead, windowRead);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "htx-perpetual");
        body.put("symbol", symbol);
        long now = System.currentTimeMillis();
        part(body, "book", book, now, BOOK_AGE);
        part(body, "stats", stats, now, STATS_AGE);
        part(body, "mark", mark, now, MARK_AGE);
        part(body, "window24h", window, now, WINDOW_AGE);
        return body.size() == 2 ? ResponseEntity.status(503).cacheControl(CacheControl.noStore()).build()
                : ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }

    private Slot<Map<String, Number>> slot(String contract, String key, long refresh, Callable<Map<String, Number>> loader) {
        return cache.computeIfAbsent(contract + ":" + key,
                ignored -> new Slot<>(refresh, loader, (next, previous) -> time(next) >= time(previous)));
    }

    private static void part(Map<String, Object> out, String key, Slot<Map<String, Number>> slot, long now, long age) {
        Map<String, Number> saved = slot.value();
        if (saved != null && fresh(time(saved), now, age)) out.put(key, saved);
    }

    private static long time(Map<String, Number> row) { return row.get("time").longValue(); }

    private static JSONObject get(String path, String contract, String query) throws IOException {
        return get(path, contract, query, 32 * 1024);
    }

    private static JSONObject get(String path, String contract, String query, int maxBytes) throws IOException {
        return TradFiUpstream.get(ORIGIN + path + "?contract_code=" + contract + query, maxBytes);
    }

    private static boolean fresh(long time, long now, long age) {
        return time >= 1_000_000_000_000L && time >= now - age && time <= now + 5_000;
    }

    static Map<String, Number> book(JSONObject data, String contract, long now) {
        JSONArray rows = array(data, null, "ticks");
        if (rows == null || rows.size() != 1 || !(rows.get(0) instanceof JSONObject)) return null;
        JSONObject row = (JSONObject) rows.get(0);
        if (!contract.equals(row.get("contract_code")) || !"USDT".equals(row.get("trade_partition")) || !"swap".equals(row.get("business_type"))) return null;
        long time = epoch(row.get("ts"));
        if (!fresh(time, now, BOOK_AGE)) return null;
        BigDecimal bid = top(row.get("bid")), ask = top(row.get("ask"));
        if (bid == null || ask == null || (bid.signum() > 0 && ask.signum() > 0 && bid.compareTo(ask) >= 0)) return null;
        Map<String, Number> result = snapshot(time);
        if (bid.signum() > 0) result.put("bid", bid);
        if (ask.signum() > 0) result.put("ask", ask);
        return result;
    }

    static Map<String, Number> stats(JSONObject data, String contract, long now) {
        if (!TradFiUpstream.channel(data, "market." + contract + ".detail.merged") || !(data.get("tick") instanceof JSONObject)) return null;
        JSONObject tick = (JSONObject) data.get("tick");
        long time = epoch(tick.get("ts"));
        if (!fresh(time, now, STATS_AGE)) return null;
        BigDecimal last = positive(tick.get("close")), open = positive(tick.get("open"));
        BigDecimal low = positive(tick.get("low")), high = positive(tick.get("high"));
        if (last == null || open == null || low == null || high == null
                || low.compareTo(open.min(last)) > 0 || high.compareTo(open.max(last)) < 0) return null;
        Map<String, Number> result = snapshot(time);
        // Merged OHLC is session-based, not rolling. The tick still carries last and true USDT turnover.
        result.put("last", last);
        BigDecimal turnover = decimal(tick.get("trade_turnover"));
        if (turnover != null && turnover.signum() >= 0) result.put("turnover24h", turnover);
        return result;
    }

    static Map<String, Number> window24h(JSONObject data, String contract, long now) throws IOException {
        JSONArray source = array(data, TradFiUpstream.klineChannel(contract, "5min"), "data");
        if (source == null || source.size() < WINDOW_BARS || source.size() > WINDOW_BARS + 2) return null;
        List<KLine> closed = HtxSwapSocket.historyBars(data, "5min", now);
        if (closed.size() < WINDOW_BARS) return null;
        long end = (closed.get(closed.size() - 1).getTime() * 1000) + WINDOW_STEP;
        if (end % WINDOW_STEP != 0 || end > now || !fresh(end, now, WINDOW_AGE)) return null;
        KLine first = null, last = null;
        BigDecimal low = null, high = null;
        long expected = end - WINDOW_BARS * WINDOW_STEP;
        for (KLine bar : closed) {
            long start = bar.getTime() * 1000;
            if (start < end - WINDOW_BARS * WINDOW_STEP) continue;
            if (start != expected || bar.getLowestPrice().compareTo(bar.getOpenPrice().min(bar.getClosePrice())) > 0
                    || bar.getHighestPrice().compareTo(bar.getOpenPrice().max(bar.getClosePrice())) < 0) return null;
            if (first == null) first = bar;
            // Provider zero-trade bars carry a previous price; do not count those as new highs or lows.
            if (bar.getCount() > 0) {
                low = low == null ? bar.getLowestPrice() : low.min(bar.getLowestPrice());
                high = high == null ? bar.getHighestPrice() : high.max(bar.getHighestPrice());
            }
            last = bar;
            expected += WINDOW_STEP;
        }
        if (first == null || expected != end || low == null) return null;
        Map<String, Number> result = snapshot(end);
        BigDecimal open = first.getOpenPrice();
        result.put("change", last.getClosePrice().subtract(open).divide(open, MathContext.DECIMAL64));
        result.put("low", low);
        result.put("high", high);
        return result;
    }

    static Map<String, Number> mark(JSONObject data, String contract, long now) {
        JSONArray rows = array(data, "market." + contract + ".mark_price.1min", "data");
        if (rows == null || rows.size() > 2) return null;
        long latest = 0;
        BigDecimal price = null;
        for (Object value : rows) {
            if (!(value instanceof JSONObject)) continue;
            JSONObject row = (JSONObject) value;
            long id = epoch(row.get("id"));
            BigDecimal candidate = positive(row.get("close"));
            if (id >= 1_000_000_000L && id < 10_000_000_000L && id % 60 == 0 && candidate != null
                    && fresh(id * 1000, now, MARK_AGE) && id * 1000 > latest) {
                latest = id * 1000;
                price = candidate;
            }
        }
        if (price == null) return null;
        // This timestamp is the provider's mark candle start, not the HTTP response time.
        Map<String, Number> result = snapshot(latest);
        result.put("price", price);
        return result;
    }

    private static JSONArray array(JSONObject data, String name, String field) {
        return TradFiUpstream.channel(data, name) && data.get(field) instanceof JSONArray ? (JSONArray) data.get(field) : null;
    }

    private static Map<String, Number> snapshot(long time) {
        Map<String, Number> result = new LinkedHashMap<>();
        result.put("time", time);
        return result;
    }

    // HTX BBO emits null for an absent side. Accept [] as empty too; null return means malformed.
    private static BigDecimal top(Object raw) {
        if (raw == null) return BigDecimal.ZERO;
        if (!(raw instanceof JSONArray)) return null;
        JSONArray level = (JSONArray) raw;
        if (level.isEmpty()) return BigDecimal.ZERO;
        return level.size() == 2 && positive(level.get(1)) != null ? positive(level.get(0)) : null;
    }

    private static BigDecimal positive(Object raw) {
        BigDecimal value = decimal(raw);
        return value != null && value.signum() > 0 ? value : null;
    }

    private static BigDecimal decimal(Object raw) {
        if (!(raw instanceof Number || raw instanceof String) || raw.toString().length() > 64) return null;
        try {
            BigDecimal value = new BigDecimal(raw.toString());
            return value.precision() <= 32 && Math.abs((long) value.scale()) <= 32 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long epoch(Object raw) {
        if (!(raw instanceof Number || raw instanceof String) || raw.toString().length() > 13) return 0;
        try { return Long.parseLong(raw.toString()); }
        catch (NumberFormatException e) { return 0; }
    }
}
