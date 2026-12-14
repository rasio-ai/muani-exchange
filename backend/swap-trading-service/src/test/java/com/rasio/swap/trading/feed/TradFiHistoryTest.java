package com.rasio.swap.trading.feed;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

public class TradFiHistoryTest {
    @Test
    public void validatesReadOnlyScopeAndReturnsOnlyRealClosedCandles() throws Exception {
        long from = 1_760_000_000_000L, step = 60_000, now = from + 4 * step;
        TradFiHistory history = new TradFiHistory();
        assertEquals("XAU-USDT", TradFiHistory.contract("XAU/USDT"));
        assertEquals("XAG-USDT", TradFiHistory.contract("XAG/USDT"));
        assertEquals("EURUSD-USDT", TradFiHistory.contract("EUR/USDT"));
        assertEquals("GBPUSD-USDT", TradFiHistory.contract("GBP/USDT"));
        assertEquals("USDJPY-USDT", TradFiHistory.contract("JPY/USDT"));
        assertEquals(503, history.history("EUR/USDT", "1", from, now).getStatusCodeValue());
        assertEquals(400, history.history("BTC/USDT", "1", from, now).getStatusCodeValue());
        assertEquals(400, history.history("JPY/USDT", "0", from, now).getStatusCodeValue());
        assertFalse(TradFiHistory.validRange(from, now, from - 300_000, step));
        assertFalse(TradFiHistory.validRange(from, from + 301 * step, from + 301 * step, step));

        JSONObject data = JSON.parseObject("{\"status\":\"ok\",\"ch\":\"market.EURUSD-USDT.kline.1min\",\"data\":["
                + bar(from + 2 * step, 12) + "," + bar(from + step, 8) + "," + bar(from, 12) + "," + bar(now, 12) + "]}");
        List<List<Number>> rows = TradFiHistory.rows(TradFiHistory.historyBars(data, "EURUSD-USDT", "1min", now), from, now);
        assertEquals(2, rows.size());
        assertEquals(from, rows.get(0).get(0).longValue());
        assertEquals(from + 2 * step, rows.get(1).get(0).longValue());
        assertEquals(11.0, rows.get(1).get(4).doubleValue(), 0);
        for (String channel : Arrays.asList("market.GBPUSD-USDT.kline.1min", "market.EURUSD-USDT.kline.5min", null)) {
            if (channel == null) data.remove("ch");
            else data.put("ch", channel);
            try {
                TradFiHistory.historyBars(data, "EURUSD-USDT", "1min", now);
                fail("Accepted wrong or missing history channel: " + channel);
            } catch (IOException expected) { }
        }
        assertFalse(HtxSwapSocket.historyBars(data, "1min", now).isEmpty()); // Matcher history still accepts no ch.
    }

    @Test
    public void keepsTradFiMarkBookAndVenueStatsIndependent() {
        TradFiQuote quote = new TradFiQuote();
        assertEquals(400, quote.quote("BTC/USDT").getStatusCodeValue());
        assertEquals(503, quote.quote("XAU/USDT").getStatusCodeValue());
        String contract = "XAU-USDT";
        long start = 1_760_000_000_000L / 60_000 * 60_000, now = start + 10_000;
        String book = "{\"status\":\"ok\",\"ts\":" + now + ",\"ticks\":[{\"contract_code\":\"XAU-USDT\",\"business_type\":\"swap\",\"trade_partition\":\"USDT\",\"ts\":" + start + ",\"bid\":[3700.2,2],\"ask\":[3700.3,1]}]}";
        Map<String, Number> levels = TradFiQuote.book(JSON.parseObject(book), contract, now);
        assertEquals(3700.2, levels.get("bid").doubleValue(), 0);
        assertEquals(3700.3, levels.get("ask").doubleValue(), 0);
        assertNull(TradFiQuote.book(JSON.parseObject(book), "XAG-USDT", now));
        assertNull(TradFiQuote.book(JSON.parseObject(book), contract, now + TradFiQuote.BOOK_AGE));
        assertNull(TradFiQuote.book(JSON.parseObject(book.replace("3700.3", "3700.1")), contract, now));
        for (String ask : Arrays.asList("[]", "null")) {
            Map<String, Number> oneSide = TradFiQuote.book(JSON.parseObject(book.replace("[3700.3,1]", ask)), contract, now);
            assertEquals(3700.2, oneSide.get("bid").doubleValue(), 0);
            assertFalse(oneSide.containsKey("ask"));
        }
        assertEquals(1, TradFiQuote.book(JSON.parseObject(book.replace("[3700.2,2]", "null").replace("[3700.3,1]", "null")), contract, now).size());
        assertFalse(TradFiQuote.book(JSON.parseObject(book.replace(",\"ask\":[3700.3,1]", "")), contract, now).containsKey("ask"));
        for (String bad : Arrays.asList("{}", "[3700.3]", "[3700.3,1,2]", "[\"bad\",1]", "[3700.3,0]", "[0,1]")) {
            assertNull(bad, TradFiQuote.book(JSON.parseObject(book.replace("[3700.3,1]", bad)), contract, now));
        }

        String stats = "{\"status\":\"ok\",\"ch\":\"market.XAU-USDT.detail.merged\",\"tick\":{\"ts\":" + now + ",\"open\":\"3700\",\"close\":\"3737\",\"high\":3800,\"low\":3690,\"trade_turnover\":\"5032.9\"}}";
        Map<String, Number> session = TradFiQuote.stats(JSON.parseObject(stats), contract, now);
        assertEquals(3737, session.get("last").doubleValue(), 0);
        assertFalse(session.containsKey("change"));
        assertEquals(5032.9, session.get("turnover24h").doubleValue(), 0);
        assertNull(TradFiQuote.stats(JSON.parseObject(stats.replace("3800", "3710")), contract, now));
        assertFalse(TradFiQuote.stats(JSON.parseObject(stats.replace("5032.9", "-1")), contract, now).containsKey("turnover24h"));

        String mark = "{\"status\":\"ok\",\"ch\":\"market.XAU-USDT.mark_price.1min\",\"ts\":" + now + ",\"data\":[{\"id\":"
                + start / 1000 + ",\"close\":\"3707.123\"},{\"id\":" + (start / 1000 - 60) + ",\"close\":\"3701\"}]}";
        Map<String, Number> genuine = TradFiQuote.mark(JSON.parseObject(mark), contract, now);
        assertEquals(3707.123, genuine.get("price").doubleValue(), 0);
        assertEquals(start, genuine.get("time").longValue());
        assertNull(TradFiQuote.mark(JSON.parseObject(mark.replace("mark_price", "kline")), contract, now));
        assertNull(TradFiQuote.mark(JSON.parseObject(mark), contract, now + TradFiQuote.MARK_AGE));
    }

    @Test
    public void rollingDayExcludesOpenAndNoTradeCandlesAndRefusesGaps() throws Exception {
        long step = TradFiQuote.WINDOW_STEP, end = 1_760_000_400_000L;
        JSONObject data = new JSONObject().fluentPut("status", "ok").fluentPut("ch", "market.XAU-USDT.kline.5min");
        JSONArray rows = new JSONArray();
        for (int i = 288; i >= 0; i--) rows.add(JSON.parseObject(bar(end - i * step, 12)));
        rows.getJSONObject(0).put("count", 0);
        rows.getJSONObject(0).put("high", 99);
        rows.getJSONObject(288).put("high", 999);
        data.put("data", rows);
        Map<String, Number> window = TradFiQuote.window24h(data, "XAU-USDT", end + 30_000);
        assertEquals(end, window.get("time").longValue());
        assertEquals(0.1, window.get("change").doubleValue(), 0);
        assertEquals(12, window.get("high").doubleValue(), 0);
        assertEquals(9, window.get("low").doubleValue(), 0);
        data.put("ch", "market.XAG-USDT.kline.5min");
        assertNull(TradFiQuote.window24h(data, "XAU-USDT", end + 30_000));
        data.put("ch", "market.XAU-USDT.kline.5min");
        rows.remove(1);
        assertNull(TradFiQuote.window24h(data, "XAU-USDT", end + 30_000));
    }

    @Test(timeout = 4_000)
    public void rejectsDuplicateAndOverloadAndKeepsCompletedPartsAtDeadline() throws Exception {
        CountDownLatch release = new CountDownLatch(1), started = new CountDownLatch(3);
        TradFiUpstream.Slot<Integer> first = blocked(started, release), second = blocked(started, release);
        TradFiUpstream.Slot<Integer> fast = new TradFiUpstream.Slot<>(15_000, () -> 1, (next, previous) -> true);
        TradFiUpstream.Slot<Integer> followUp = blocked(started, release);
        TradFiUpstream.Slot<Integer> overflow = new TradFiUpstream.Slot<>(15_000, () -> 2, (next, previous) -> true);
        long deadline = TradFiUpstream.deadline();
        Future<?> one = TradFiUpstream.refresh(deadline, first);
        Future<?> two = TradFiUpstream.refresh(deadline, second);
        Future<?> partial = null;
        try {
            assertNotNull(one);
            assertNotNull(two);
            assertNull(TradFiUpstream.refresh(deadline, first)); // The third worker is still free.
            partial = TradFiUpstream.refresh(deadline, fast, followUp);
            assertNotNull(partial);
            assertTrue(started.await(1, TimeUnit.SECONDS));
            assertNull(TradFiUpstream.refresh(deadline, overflow));
            TradFiUpstream.await(System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(20), one, partial);
            assertFalse(one.isDone());
            assertNull(first.value());
            assertEquals(Integer.valueOf(1), fast.value());
            assertNull(overflow.value());
        } finally {
            release.countDown();
            TradFiUpstream.await(deadline, one, two, partial);
        }
        assertEquals(Integer.valueOf(3), followUp.value());
    }

    private static TradFiUpstream.Slot<Integer> blocked(CountDownLatch started, CountDownLatch release) {
        return new TradFiUpstream.Slot<>(15_000, () -> {
            started.countDown();
            release.await();
            return 3;
        }, (next, previous) -> true);
    }

    private String bar(long time, int high) {
        return "{\"id\":" + time / 1000 + ",\"open\":10,\"high\":" + high
                + ",\"low\":9,\"close\":11,\"amount\":1,\"trade_turnover\":11,\"count\":1}";
    }
}
