package com.rasio.swap.trading.feed;


import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.KLine;
import com.rasio.swap.trading.job.ExchangePushJob;
import com.rasio.swap.trading.service.ContractMarketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PreDestroy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Perpetual feeds. Contracts listed in tm.feed.binance, tm.feed.bitget or tm.feed.htx-swap
 * ("CONTRACT:VENUESYMBOL,...") bypass legacy HTX spot, including its history requests.
 * All properties empty (the default): no socket, no thread, nothing routed, spot unchanged.
 */
@Component
public class VenueFeeds {
    private static final Logger log = LoggerFactory.getLogger(VenueFeeds.class);
    static final String BINANCE_REST = "https://fapi.binance.com/fapi/v1/klines?symbol=%s&interval=%s&startTime=%d&endTime=%d&limit=1000";
    static final String BITGET_REST = "https://api.bitget.com/api/v2/mix/market/candles?symbol=%s&productType=USDT-FUTURES&granularity=%s&startTime=%d&endTime=%d&limit=1000";
    static final String BITGET_DEPTH = "https://api.bitget.com/api/v2/mix/market/merge-depth?symbol=%s&productType=USDT-FUTURES&limit=15";
    private static final String HTX_SWAP_REST = "https://api.hbdm.vn/linear-swap-ex/market/history/kline?contract_code=%s&period=%s&size=%d";
    static final long BITGET_MAX_WINDOW_MS = 90L * 86_400_000L;
    /**
     * swap period -> {Binance interval, Bitget granularity, period length in ms (1mon: 31 d, so the open month is never
     * saved), first-sync depth in ms}. The first sync IS the history backfill: the depths of the SOL backfill
     * (81-backfill.mjs): 1min 7 d, intraday 30-90 d, 4hour and up 3 y (venue listing is later, so in practice "all").
     */
    static final Map<String, Object[]> PERIODS = new HashMap<>();
    static {
        long m = 60_000L, d = 1440 * m;
        PERIODS.put("1min", new Object[]{"1m", "1m", m, 7 * d});
        PERIODS.put("5min", new Object[]{"5m", "5m", 5 * m, 30 * d});
        PERIODS.put("15min", new Object[]{"15m", "15m", 15 * m, 30 * d});
        PERIODS.put("30min", new Object[]{"30m", "30m", 30 * m, 30 * d});
        PERIODS.put("60min", new Object[]{"1h", "1H", 60 * m, 90 * d});
        PERIODS.put("4hour", new Object[]{"4h", "4H", 240 * m, 1095 * d});
        PERIODS.put("1day", new Object[]{"1d", "1D", d, 1095 * d});
        PERIODS.put("1week", new Object[]{"1w", "1W", 7 * d, 1095 * d});
        PERIODS.put("1mon", new Object[]{"1M", "1M", 31 * d, 1095 * d});
    }

    /** Period length in ms, 0 for an unknown period. */
    public static long periodMs(String period) {
        Object[] p = PERIODS.get(period);
        return p == null ? 0 : (Long) p[2];
    }

    final Map<String, String> binance, bitget, htxSwap; // contract -> venue symbol, insertion order kept
    private final Set<String> routed;
    /** tm.feed.stale-ms: opens and market closes are refused, and liquidation is skipped, when the price is older (all contracts). */
    @Value("${tm.feed.stale-ms:30000}")
    private long staleMs = 30_000L;

    public long getStaleMs() { return staleMs; }

    @Autowired private ContractCoinMatchFactory factory;
    @Autowired private ContractMarketService marketService;
    @Autowired private ExchangePushJob pushJob;

    private final AtomicBoolean started = new AtomicBoolean();
    private final List<Slot> slots = new ArrayList<>();
    private final Map<String, Long> lastTradeTs = new java.util.concurrent.ConcurrentHashMap<>(); // Bitget snapshot dedupe
    private final Map<String, HtxSwapSocket.TradeCursor> htxTrades = new java.util.concurrent.ConcurrentHashMap<>();
    private ScheduledExecutorService timer;
    private ExecutorService klines; // REST kline jobs, one at a time, off the Spring scheduler (that thread also pushes)
    private final Set<String> inFlight = java.util.concurrent.ConcurrentHashMap.newKeySet(); // "contract period" queued/running

    @Autowired
    public VenueFeeds(@Value("${tm.feed.binance:}") String binance, @Value("${tm.feed.bitget:}") String bitget,
                      @Value("${tm.feed.htx-swap:}") String htxSwap) {
        this.binance = Collections.unmodifiableMap(parse(binance));
        this.bitget = Collections.unmodifiableMap(parse(bitget));
        this.htxSwap = Collections.unmodifiableMap(parse(htxSwap));
        Set<String> swapSymbols = new HashSet<>();
        for (String symbol : this.htxSwap.values()) {
            if (!HtxSwapSocket.CONTRACT_SIZE.containsKey(symbol) || !swapSymbols.add(symbol)) {
                throw new IllegalArgumentException("tm.feed.htx-swap: invalid or repeated USDT contract code " + symbol);
            }
        }
        Set<String> contracts = new HashSet<>();
        for (Map<String, String> venue : Arrays.asList(this.binance, this.bitget, this.htxSwap)) {
            for (String contract : venue.keySet()) {
                if (!contracts.add(contract)) throw new IllegalArgumentException("tm.feed: contract routed to two venues " + contract);
            }
        }
        this.routed = Collections.unmodifiableSet(contracts);
    }

    VenueFeeds(String binance, String bitget) { this(binance, bitget, ""); }

    /** "XAU/USDT:XAUUSDT, XAG/USDT:XAGUSDT" -> {XAU/USDT=XAUUSDT, XAG/USDT=XAGUSDT}; blank -> empty. */
    static Map<String, String> parse(String spec) {
        Map<String, String> out = new LinkedHashMap<>();
        if (spec == null || spec.trim().isEmpty()) return out;
        Set<String> instruments = new HashSet<>();
        for (String pair : spec.split(",", -1)) {
            String[] kv = pair.split(":", -1);
            if (kv.length != 2 || kv[1].trim().isEmpty() || !kv[0].contains("/")) {
                throw new IllegalArgumentException("tm.feed entry must be CONTRACT:VENUESYMBOL, got '" + pair + "'");
            }
            String contract = kv[0].trim().toUpperCase(Locale.ROOT);
            String instrument = kv[1].trim().toUpperCase(Locale.ROOT);
            if (out.putIfAbsent(contract, instrument) != null) {
                throw new IllegalArgumentException("tm.feed: repeated contract " + contract);
            }
            if (!instruments.add(instrument)) throw new IllegalArgumentException("tm.feed: repeated venue symbol " + instrument);
        }
        return out;
    }

    public boolean isRouted(String contract) { return routed.contains(contract); }

    public void requirePooledMarkRoute(String contract) {
        // A pooled crypto override must point at the same USDT instrument. Default is the HTX spot detail stream.
        String expected = contract.replace("/", "");
        if (htxSwap.containsKey(contract) || !expected.equalsIgnoreCase(binance.getOrDefault(contract, expected))
                || !expected.equalsIgnoreCase(bitget.getOrDefault(contract, expected))) {
            throw new IllegalStateException("USDT Futures cutover: wrong mark instrument for " + contract);
        }
    }

    /** Contracts the Huobi client must leave alone. */
    public Set<String> routedContracts() { return routed; }

    /** Idempotent: ContextRefreshedEvent fires more than once in this app (child contexts). */
    public void start() {
        if (routed.isEmpty() || !started.compareAndSet(false, true)) return;
        if (!binance.isEmpty()) {
            slots.add(new Slot(() -> new BinanceSocket("market", binance, factory)));
            slots.add(new Slot(() -> new BinanceSocket("public", binance, factory)));
        }
        if (!bitget.isEmpty()) slots.add(new Slot(() -> new BitgetSocket(bitget, factory, lastTradeTs)));
        if (!htxSwap.isEmpty()) {
            slots.add(new Slot(() -> new HtxSwapSocket(HtxSwapSocket.MARK, htxSwap, factory, pushJob, htxTrades)));
            slots.add(new Slot(() -> new HtxSwapSocket(HtxSwapSocket.MARKET, htxSwap, factory, pushJob, htxTrades)));
        }
        timer = Executors.newScheduledThreadPool(1, daemon("venue-feed"));
        klines = Executors.newSingleThreadExecutor(daemon("venue-kline"));
        timer.scheduleWithFixedDelay(this::tickSlots, 0, 2, TimeUnit.SECONDS);
        if (!bitget.isEmpty()) timer.scheduleWithFixedDelay(this::pollBitgetDepth, 3, 2, TimeUnit.SECONDS);
        log.info("venue feeds started: binance={} bitget={} htx-swap={}", binance, bitget, htxSwap);
    }

    @PreDestroy
    public void stop() {
        if (timer != null) timer.shutdownNow();
        if (klines != null) klines.shutdownNow();
        for (Slot s : slots) if (s.cur != null) s.cur.kill();
    }

    private void tickSlots() {
        long now = System.currentTimeMillis();
        for (Slot s : slots) {
            try {
                s.tick(now);
            } catch (Throwable t) { // never let one socket end the scheduled task
                log.warn("venue feed tick failed: {}", t.toString());
            }
        }
    }

    /**
     * One logical connection. Every 2 s on the venue-feed thread it does one of three things, and never blocks:
     * - (re)connects with exponential backoff (2 s .. 60 s), using a fresh FeedSocket each time;
     * - sends the heartbeat every 25 s;
     * - replaces a socket that is stuck connecting (20 s) or open but silent (60 s). Binance's legacy /ws path
     *   connects and then never sends a message.
     */
    static final class Slot {
        static final long CONNECT_MS = 20_000, SILENT_MS = 60_000, HEARTBEAT_MS = 25_000, MAX_BACKOFF_MS = 60_000;
        private final java.util.function.Supplier<FeedSocket> make;
        FeedSocket cur;
        private long startedAt, nextAttemptAt, lastHeartbeatAt;
        private int failures;

        Slot(java.util.function.Supplier<FeedSocket> make) { this.make = make; }

        void tick(long now) {
            FeedSocket s = cur;
            if (s != null && s.isOpen()) {
                failures = 0;
                if (now - s.lastMessageAt > SILENT_MS) {
                    log.warn("[{}] no message for {} ms, replacing the connection", s.name, now - s.lastMessageAt);
                    s.kill();
                } else if (now - lastHeartbeatAt >= HEARTBEAT_MS) {
                    lastHeartbeatAt = now;
                    s.heartbeat();
                }
                return;
            }
            boolean connecting = s != null && !s.opened && !s.isClosed() && now - startedAt < CONNECT_MS;
            if (connecting || now < nextAttemptAt) return;
            if (s != null) s.kill();
            nextAttemptAt = now + Math.min(MAX_BACKOFF_MS, 2_000L << Math.min(failures, 5));
            if (s != null) log.info("[{}] reconnecting (attempt {})", s.name, failures + 1);
            failures++;
            cur = make.get();
            startedAt = lastHeartbeatAt = now;
            cur.connect(); // non-blocking: the handshake runs on the socket's own thread
        }
    }

    /** Bitget books5/books15 stay silent on the thin FX pairs; REST merge-depth answers every time. */
    private void pollBitgetDepth() {
        for (Map.Entry<String, String> e : bitget.entrySet()) {
            ContractCoinMatch match = factory.getContractCoinMatch(e.getKey());
            if (match == null) continue;
            try {
                JSONObject data = JSON.parseObject(get(String.format(BITGET_DEPTH, e.getValue()))).getJSONObject("data");
                if (data != null) match.refreshPlate(BinanceSocket.levels(data.getJSONArray("bids")), BinanceSocket.levels(data.getJSONArray("asks")));
            } catch (Exception ex) {
                log.debug("[bitget] depth {} failed: {}", e.getValue(), ex.toString());
            }
        }
    }

    /**
     * Async KLineSyncJob entry. Saves closed bars after the stored open time in seconds. HTX only fetches the
     * recent tail. A contract+period that is already queued or running is not queued twice.
     */
    public void reqKLines(String contract, String period, long maxSec) {
        Object[] p = PERIODS.get(period);
        if (klines == null || p == null || !isRouted(contract) || !inFlight.add(contract + " " + period)) return;
        klines.submit(() -> {
            try {
                long now = System.currentTimeMillis();
                long fromMs = maxSec == 0 ? (htxSwap.containsKey(contract) ? 0 : now - (Long) p[3]) : (maxSec + 1) * 1000;
                syncKLines(contract, period, fromMs, now);
            } catch (Throwable t) {
                log.warn("kline {} {} failed: {}", contract, period, t.toString());
            } finally {
                inFlight.remove(contract + " " + period);
            }
        });
    }

    void syncKLines(String contract, String period, long fromMs, long now) throws IOException {
        Object[] p = PERIODS.get(period);
        long step = (Long) p[2];
        String htx = htxSwap.get(contract);
        if (htx != null) {
            if (fromMs >= now) return;
            // ponytail: one recent page; no multi-page backfill. Add older history only with an explicit migration.
            String url = htxHistoryUrl(htx, period, fromMs, now, step);
            List<KLine> bars = HtxSwapSocket.historyBars(get(url, HtxSwapSocket.MAX_FRAME_BYTES), period, now);
            saveNewBars(contract, period, bars);
            return; // Only WebSocket candles are published; an older REST tail must not rewind a live chart.
        }
        boolean isBinance = binance.containsKey(contract);
        String venue = isBinance ? binance.get(contract) : bitget.get(contract);
        KLine last = null;
        // pages of <= 1000 bars, at most 30 per call (the next minute continues); bars are saved strictly after the
        // stored max. Bitget refuses a window over 90 days ("startTime and endTime interval cannot be greater than 90 days").
        long window = isBinance ? 1000 * step : Math.min(1000 * step, BITGET_MAX_WINDOW_MS);
        for (int page = 0; page < 30 && fromMs < now; page++) {
            long to = Math.min(now, fromMs + window);
            String url = isBinance ? String.format(BINANCE_REST, venue, p[0], fromMs, to) : String.format(BITGET_REST, venue, p[1], fromMs, to);
            String body = get(url);
            List<KLine> bars = isBinance ? binanceBars(body, period, now) : bitgetBars(body, period, step, now);
            KLine saved = saveNewBars(contract, period, bars);
            if (saved != null) last = saved;
            fromMs = to;
        }
        if (last != null) pushJob.pushTickKline(contract, last);
    }

    static String htxHistoryUrl(String symbol, String period, long fromMs, long now, long step) {
        long barsNeeded = fromMs == 0 || "1mon".equals(period) ? HtxSwapSocket.HISTORY_LIMIT : (now - fromMs) / step + 2;
        return String.format(Locale.ROOT, HTX_SWAP_REST, symbol, period, Math.min(barsNeeded, HtxSwapSocket.HISTORY_LIMIT));
    }

    private KLine saveNewBars(String contract, String period, List<KLine> bars) {
        long max = marketService.findMaxTimestamp(contract, period);
        KLine last = null;
        for (KLine k : bars) {
            if (k.getTime() > max) {
                marketService.saveKLine(contract, k);
                max = k.getTime();
                last = k;
            }
        }
        return last;
    }

    /** Binance [[openMs,o,h,l,c,v,closeMs,q,n,...]]: closed bars only, time = open in seconds (Huobi `id` convention). */
    static List<KLine> binanceBars(String body, String period, long now) {
        List<KLine> out = new ArrayList<>();
        JSONArray rows = JSON.parseArray(body);
        for (int i = 0; i < rows.size(); i++) {
            JSONArray r = rows.getJSONArray(i);
            if (r.getLongValue(6) >= now) continue; // still open
            out.add(bar(period, r.getLongValue(0), r.getBigDecimal(1), r.getBigDecimal(2), r.getBigDecimal(3), r.getBigDecimal(4),
                    r.getBigDecimal(5), r.getBigDecimal(7), r.getIntValue(8)));
        }
        return out;
    }

    /** Bitget {code,data:[[openMs,o,h,l,c,baseVol,quoteVol]]}: closed bars only. A non-"00000" code is an error. */
    static List<KLine> bitgetBars(String body, String period, long step, long now) throws IOException {
        JSONObject j = JSON.parseObject(body);
        if (!"00000".equals(j.getString("code"))) throw new IOException("bitget " + j.getString("code") + " " + j.getString("msg"));
        List<KLine> out = new ArrayList<>();
        JSONArray rows = j.getJSONArray("data");
        for (int i = 0; rows != null && i < rows.size(); i++) {
            JSONArray r = rows.getJSONArray(i);
            long open = r.getLongValue(0);
            if (open + step > now) continue;
            out.add(bar(period, open, r.getBigDecimal(1), r.getBigDecimal(2), r.getBigDecimal(3), r.getBigDecimal(4),
                    r.getBigDecimal(5), r.getBigDecimal(6), 0));
        }
        out.sort(Comparator.comparingLong(KLine::getTime));
        return out;
    }

    static KLine bar(String period, long openMs, BigDecimal o, BigDecimal h, BigDecimal l, BigDecimal c, BigDecimal v, BigDecimal q, int n) {
        KLine k = new KLine(period);
        k.setTime(openMs / 1000);
        k.setOpenPrice(o);
        k.setHighestPrice(h);
        k.setLowestPrice(l);
        k.setClosePrice(c);
        k.setVolume(v);
        k.setTurnover(q);
        k.setCount(n);
        return k;
    }

    static String get(String url) throws IOException { return get(url, Integer.MAX_VALUE); }

    private static String get(String url, int maxBytes) throws IOException {
        return get(url, maxBytes, HttpURLConnection.getFollowRedirects());
    }

    static String get(String url, int maxBytes, boolean followRedirects) throws IOException {
        return get(url, maxBytes, followRedirects, 5_000, 10_000);
    }

    static String get(String url, int maxBytes, boolean followRedirects, int connectTimeout, int readTimeout) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setInstanceFollowRedirects(followRedirects);
        c.setConnectTimeout(connectTimeout);
        c.setReadTimeout(readTimeout);
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code + " " + url);
            try (InputStream in = c.getInputStream()) {
                return readUtf8(in, maxBytes);
            }
        } finally {
            c.disconnect();
        }
    }

    static String readUtf8(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] block = new byte[8192];
        for (int n; (n = in.read(block)) > 0; ) {
            if (n > maxBytes - buf.size()) throw new IOException("feed payload exceeds " + maxBytes + " bytes");
            buf.write(block, 0, n);
        }
        return new String(buf.toByteArray(), StandardCharsets.UTF_8);
    }

    private static java.util.concurrent.ThreadFactory daemon(String name) {
        return r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        };
    }
}
