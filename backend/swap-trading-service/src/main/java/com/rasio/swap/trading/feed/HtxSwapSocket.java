package com.rasio.swap.trading.feed;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.parser.Feature;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.CoinThumb;
import com.rasio.swap.core.entity.ContractOrderDirection;
import com.rasio.swap.core.entity.ContractTrade;
import com.rasio.swap.core.entity.KLine;
import com.rasio.swap.core.entity.TradePlateItem;
import com.rasio.swap.trading.job.ExchangePushJob;
import org.java_websocket.drafts.Draft_6455;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.GZIPInputStream;

/** HTX USDT perpetuals, not spot. Only the index socket's genuine mark channel can update the engine price. */
class HtxSwapSocket extends FeedSocket {
    static final URI MARKET = URI.create("wss://api.hbdm.vn/linear-swap-ws");
    static final URI MARK = URI.create("wss://api.hbdm.vn/ws_index");
    static final int MAX_FRAME_BYTES = 512 * 1024;
    static final int HISTORY_LIMIT = 1000;
    private static final ZoneOffset CANDLE_ZONE = ZoneOffset.ofHours(8);
    private static final String MARK_TOPIC = "mark_price.1min";
    private static final String KLINE_TOPIC = "kline.1min";
    private static final String[] MARKET_TOPICS = {"detail", "depth.step0", "trade.detail", KLINE_TOPIC};
    // ponytail: reviewed venue lots only; these never change the local contract's settlement lot.
    static final Map<String, BigDecimal> CONTRACT_SIZE = new java.util.HashMap<>();
    static {
        CONTRACT_SIZE.put("XAU-USDT", new BigDecimal("0.001"));
        CONTRACT_SIZE.put("XAG-USDT", new BigDecimal("0.01"));
        CONTRACT_SIZE.put("EURUSD-USDT", BigDecimal.ONE);
        CONTRACT_SIZE.put("GBPUSD-USDT", BigDecimal.ONE);
        CONTRACT_SIZE.put("USDJPY-USDT", new BigDecimal("0.01"));
        CONTRACT_SIZE.put("DOGE-USDT", new BigDecimal("100"));
        CONTRACT_SIZE.put("SUI-USDT", BigDecimal.ONE);
        CONTRACT_SIZE.put("HYPE-USDT", new BigDecimal("0.1"));
        CONTRACT_SIZE.put("ARB-USDT", BigDecimal.ONE);
    }
    private final boolean marks;
    private final Collection<String> symbols;
    private final ExchangePushJob pushJob;
    private final Map<String, TradeCursor> lastTrades;

    HtxSwapSocket(URI uri, Map<String, String> routes, ContractCoinMatchFactory factory,
                  ExchangePushJob pushJob, Map<String, TradeCursor> lastTrades) {
        super(MARK.equals(uri) ? "htx-swap-mark" : "htx-swap-market", uri, routes, factory,
                new Draft_6455(Collections.emptyList(), MAX_FRAME_BYTES));
        this.marks = MARK.equals(uri);
        this.symbols = routes.values();
        this.pushJob = pushJob;
        this.lastTrades = lastTrades;
    }

    @Override
    void subscribe() {
        String[] topics = marks ? new String[]{MARK_TOPIC} : MARKET_TOPICS;
        for (String symbol : symbols) {
            for (String topic : topics) send(JSON.toJSONString(Collections.singletonMap("sub", "market." + symbol + "." + topic)));
        }
    }

    @Override
    void heartbeat() { } // HTX initiates application heartbeats ({"ping":<epoch ms>}).

    @Override
    public void onMessage(ByteBuffer bytes) {
        if (bytes.remaining() > MAX_FRAME_BYTES) return;
        byte[] compressed = new byte[bytes.remaining()];
        bytes.duplicate().get(compressed);
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
            onMessage(VenueFeeds.readUtf8(in, MAX_FRAME_BYTES));
        } catch (IOException e) {
            log.debug("[{}] rejected gzip message: {}", name, e.toString());
        }
    }

    @Override
    void handle(String message) {
        JSONObject m = parseObject(message);
        if (m == null) return;
        if (m.containsKey("ping")) {
            Object ping = m.get("ping");
            if (epochMillis(ping) != 0) send(JSON.toJSONString(Collections.singletonMap("pong", ping)));
            return;
        }
        if ("error".equals(m.get("status"))) {
            log.warn("[{}] HTX rejected subscription (code {})", name, m.get("err-code"));
            return;
        }
        Object ch = m.get("ch");
        if (!(ch instanceof String) || !(m.get("tick") instanceof JSONObject)) return;
        String channel = (String) ch;
        int split = channel.indexOf('.', 7);
        if (!channel.startsWith("market.") || split < 0) return;
        String symbol = channel.substring(7, split), topic = channel.substring(split + 1);
        ContractCoinMatch match = match(symbol);
        if (match == null) return;
        JSONObject tick = (JSONObject) m.get("tick");
        if (marks) {
            if (!MARK_TOPIC.equals(topic)) return;
            BigDecimal price = decimal(tick.get("close"));
            long ts = epochMillis(m.get("ts"));
            if (positive(price) && ts != 0) match.refreshPrice(price, ts);
            return;
        }
        switch (topic) {
            case "detail":
                CoinThumb thumb = new CoinThumb();
                thumb.setOpen(decimal(tick.get("open")));
                thumb.setClose(decimal(tick.get("close")));
                thumb.setHigh(decimal(tick.get("high")));
                thumb.setLow(decimal(tick.get("low")));
                thumb.setVolume(decimal(tick.get("amount")));
                thumb.setTurnover(decimal(tick.get("trade_turnover")));
                if (positive(thumb.getOpen()) && positive(thumb.getClose()) && positive(thumb.getHigh()) && positive(thumb.getLow())
                        && nonnegative(thumb.getVolume()) && nonnegative(thumb.getTurnover())) match.refreshThumb(thumb);
                break;
            case "depth.step0":
                BigDecimal size = CONTRACT_SIZE.get(symbol);
                if (size == null) return;
                List<TradePlateItem> bids = levels(tick.get("bids"), size), asks = levels(tick.get("asks"), size);
                if (bids != null && asks != null) match.refreshPlate(bids, asks);
                break;
            case "trade.detail":
                publishTrades(match, symbol, tick.get("data"));
                break;
            case KLINE_TOPIC:
                KLine bar = candle(tick, "1min");
                if (bar != null) pushJob.pushTickKline(match.getSymbol(), bar);
                break;
            default:
                break;
        }
    }

    /** Full snapshot; reject malformed snapshots without clearing or partially replacing the previous book. */
    private static List<TradePlateItem> levels(Object rows, BigDecimal contractSize) {
        if (!(rows instanceof JSONArray)) return null;
        List<TradePlateItem> levels = new ArrayList<>();
        for (Object row : (JSONArray) rows) {
            if (!(row instanceof JSONArray) || ((JSONArray) row).size() < 2) return null;
            BigDecimal price = decimal(((JSONArray) row).get(0)), amount = decimal(((JSONArray) row).get(1));
            if (!positive(price) || !positive(amount)) return null;
            TradePlateItem item = new TradePlateItem();
            item.setPrice(price);
            item.setAmount(amount.multiply(contractSize)); // venue contracts → base units (not local CFD lots)
            levels.add(item);
        }
        return levels;
    }

    private void publishTrades(ContractCoinMatch match, String symbol, Object rows) {
        BigDecimal size = CONTRACT_SIZE.get(symbol);
        if (size == null || !(rows instanceof JSONArray)) return;
        List<ContractTrade> trades = new ArrayList<>();
        for (Object row : (JSONArray) rows) {
            if (!(row instanceof JSONObject)) continue;
            JSONObject data = (JSONObject) row;
            BigDecimal price = decimal(data.get("price"));
            Object rawQuantity = data.get("quantity");
            BigDecimal contracts = rawQuantity == null ? decimal(data.get("amount")) : null;
            BigDecimal amount = contracts != null ? contracts.multiply(size) : decimal(rawQuantity);
            long ts = epochMillis(data.get("ts"));
            Object side = data.get("direction"), rawId = data.get("id");
            if (!positive(price) || !positive(amount) || ts == 0 || !(rawId instanceof Number || rawId instanceof String)
                    || !("buy".equals(side) || "sell".equals(side))) continue;
            String id = rawId.toString();
            if (id.isEmpty() || id.length() > 64) continue;
            BigDecimal turnover = decimal(data.get("trade_turnover"));
            if (!positive(turnover)) turnover = price.multiply(amount);
            ContractTrade trade = new ContractTrade();
            trade.setPrice(price);
            trade.setAmount(amount);
            trade.setTime(ts);
            if ("buy".equals(side)) {
                trade.setDirection(ContractOrderDirection.BUY);
                trade.setBuyOrderId(id);
                trade.setBuyTurnover(turnover);
            } else {
                trade.setDirection(ContractOrderDirection.SELL);
                trade.setSellOrderId(id);
                trade.setSellTurnover(turnover);
            }
            trades.add(trade);
        }
        if (trades.isEmpty()) return;
        trades.sort(Comparator.comparingLong(ContractTrade::getTime)); // engine prepends each print
        TradeCursor cursor = lastTrades.computeIfAbsent(symbol, key -> new TradeCursor());
        synchronized (cursor) {
            String contract = match.getSymbol();
            trades.removeIf(t -> !cursor.accept(t.getTime(), t.getBuyOrderId() != null ? t.getBuyOrderId() : t.getSellOrderId()));
            trades.forEach(t -> t.setSymbol(contract));
            if (!trades.isEmpty()) match.refreshLastedTrade(trades);
        }
    }

    /** Shared across reconnects. Ignore older prints; retain IDs at the high-water millisecond for same-ms trades. */
    static final class TradeCursor {
        private final Set<String> ids = new HashSet<>();
        private long time;

        private boolean accept(long ts, String id) {
            if (ts < time) return false;
            if (ts > time) {
                time = ts;
                ids.clear();
            }
            return ids.size() < 1024 && ids.add(id);
        }
    }

    static List<KLine> historyBars(String body, String period, long now) throws IOException {
        return historyBars(parseObject(body), period, now);
    }

    static List<KLine> historyBars(JSONObject response, String period, long now) throws IOException {
        if (response == null || !"ok".equals(response.get("status")) || !(response.get("data") instanceof JSONArray)) {
            throw new IOException("HTX swap history: expected status ok and data array");
        }
        JSONArray rows = (JSONArray) response.get("data");
        if (rows.size() > HISTORY_LIMIT) throw new IOException("HTX swap history exceeded " + HISTORY_LIMIT + " bars");
        List<KLine> bars = new ArrayList<>();
        for (Object row : rows) {
            if (!(row instanceof JSONObject)) continue;
            KLine bar = candle((JSONObject) row, period);
            if (bar == null) continue;
            long open = bar.getTime();
            long close = "1mon".equals(period)
                    ? Instant.ofEpochSecond(open).atOffset(CANDLE_ZONE).toLocalDate().withDayOfMonth(1)
                            .plusMonths(1).atStartOfDay().toEpochSecond(CANDLE_ZONE)
                    : open + VenueFeeds.periodMs(period) / 1000;
            if (close <= now / 1000) bars.add(bar);
        }
        bars.sort(Comparator.comparingLong(KLine::getTime));
        return bars;
    }

    private static KLine candle(JSONObject row, String period) {
        long openSec = integer(row.get("id"), 0), count = integer(row.get("count"), -1);
        if (openSec < 1_000_000_000L || openSec >= 10_000_000_000L || count < 0 || count > Integer.MAX_VALUE) return null;
        BigDecimal open = decimal(row.get("open")), high = decimal(row.get("high"));
        BigDecimal low = decimal(row.get("low")), close = decimal(row.get("close"));
        BigDecimal volume = decimal(row.get("amount")), turnover = decimal(row.get("trade_turnover"));
        if (!positive(open) || !positive(high) || !positive(low) || !positive(close)
                || !nonnegative(volume) || !nonnegative(turnover)) return null;
        return VenueFeeds.bar(period, openSec * 1000, open, high, low, close, volume, turnover, (int) count);
    }

    private static boolean nonnegative(BigDecimal v) { return v != null && v.signum() >= 0; }

    private static JSONObject parseObject(String json) {
        return JSON.parseObject(json, Feature.DisableSpecialKeyDetect, Feature.SafeMode);
    }

    private static BigDecimal decimal(Object raw) {
        if (!(raw instanceof Number || raw instanceof String) || raw.toString().length() > 64) return null;
        try {
            BigDecimal d = raw instanceof BigDecimal ? (BigDecimal) raw : new BigDecimal(raw.toString());
            return d.precision() <= 32 && Math.abs((long) d.scale()) <= 32 ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long integer(Object raw, long fallback) {
        if (!(raw instanceof Number || raw instanceof String)) return fallback;
        try {
            return Long.parseLong(raw.toString());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static long epochMillis(Object raw) {
        long ts = integer(raw, 0);
        return ts >= 1_000_000_000_000L && ts < 10_000_000_000_000L ? ts : 0;
    }
}
