package com.rasio.swap.trading.feed;

import com.alibaba.fastjson.JSONObject;
import com.rasio.swap.core.entity.KLine;
import com.rasio.swap.trading.feed.TradFiUpstream.Slot;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Reference candles only. No matcher, mark price, order, or ledger access. */
@RestController
public class TradFiHistory {
    private static final Map<String, String> CONTRACTS;
    private static final Map<String, String> PERIODS;
    private static final long REFRESH_MS = 15_000, MIN_TIME = 1_000_000_000_000L;
    static {
        Map<String, String> contracts = new HashMap<>();
        contracts.put("XAU/USDT", "XAU-USDT");
        contracts.put("XAG/USDT", "XAG-USDT");
        contracts.put("EUR/USDT", "EURUSD-USDT");
        contracts.put("GBP/USDT", "GBPUSD-USDT");
        contracts.put("JPY/USDT", "USDJPY-USDT");
        CONTRACTS = Collections.unmodifiableMap(contracts);
        Map<String, String> periods = new HashMap<>();
        for (String min : new String[]{"1", "5", "15", "30", "60"}) periods.put(min, min + "min");
        periods.put("240", "4hour");
        periods.put("1D", "1day");
        periods.put("1W", "1week");
        periods.put("1M", "1mon");
        PERIODS = Collections.unmodifiableMap(periods);
    }

    @Value("${tm.feed.tradfi-reference.enabled:false}")
    private boolean enabled;
    // ponytail: 45 fixed in-memory tails; add paged history only if users need older candles.
    private final Map<String, Slot<List<KLine>>> tails = new ConcurrentHashMap<>();

    static String contract(String symbol) { return CONTRACTS.get(symbol); }

    @GetMapping("/reference/history")
    public ResponseEntity<?> history(@RequestParam String symbol, @RequestParam String resolution,
                                     @RequestParam long from, @RequestParam long to) {
        long deadline = TradFiUpstream.deadline(), now = System.currentTimeMillis();
        String contract = contract(symbol), period = PERIODS.get(resolution);
        if (contract == null || period == null) return ResponseEntity.badRequest().build();
        long step = VenueFeeds.periodMs(period);
        if (!validRange(from, to, now, step)) {
            return ResponseEntity.badRequest().build();
        }
        if (!enabled) return ResponseEntity.status(503).build();
        Slot<List<KLine>> tail = tails.computeIfAbsent(symbol + " " + period, key -> new Slot<>(REFRESH_MS, () -> {
            long start = System.currentTimeMillis();
            String url = VenueFeeds.htxHistoryUrl(contract, period, 0, start, step);
            return historyBars(TradFiUpstream.get(url, HtxSwapSocket.MAX_FRAME_BYTES), contract, period, start);
        }, (next, previous) -> true));
        TradFiUpstream.await(deadline, TradFiUpstream.refresh(deadline, tail));
        List<KLine> bars = tail.value();
        if (bars == null) return ResponseEntity.status(503).build();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("source", "htx-perpetual");
        payload.put("bars", rows(bars, from, to));
        return ResponseEntity.ok(payload);
    }

    static List<KLine> historyBars(JSONObject data, String contract, String period, long now) throws IOException {
        if (!TradFiUpstream.channel(data, TradFiUpstream.klineChannel(contract, period))) {
            throw new IOException("HTX reference history: unexpected channel or status");
        }
        return HtxSwapSocket.historyBars(data, period, now);
    }

    static boolean validRange(long from, long to, long now, long step) {
        return from >= MIN_TIME && to >= from && to <= now + 5 * 60_000L && to - from <= 300 * step;
    }

    static List<List<Number>> rows(List<KLine> bars, long from, long to) {
        Map<Long, List<Number>> rows = new TreeMap<>();
        for (KLine bar : bars) {
            long ts = bar.getTime() * 1000;
            if (ts < from || ts > to || bar.getLowestPrice().compareTo(bar.getOpenPrice().min(bar.getClosePrice())) > 0
                    || bar.getHighestPrice().compareTo(bar.getOpenPrice().max(bar.getClosePrice())) < 0) continue;
            rows.put(ts, Arrays.asList(ts, bar.getOpenPrice(), bar.getHighestPrice(), bar.getLowestPrice(), bar.getClosePrice(), bar.getVolume()));
        }
        List<List<Number>> sorted = new ArrayList<>(rows.values());
        return sorted.subList(Math.max(0, sorted.size() - 300), sorted.size());
    }
}
