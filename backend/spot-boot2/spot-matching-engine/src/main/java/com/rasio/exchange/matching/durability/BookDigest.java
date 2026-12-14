package com.rasio.exchange.matching.durability;

import com.alibaba.fastjson.JSONObject;
import com.rasio.exchange.matching.Trader.CoinTrader;
import com.rasio.exchange.matching.Trader.TradeJournal;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeOrderDirection;
import com.rasio.exchange.core.entity.TradePlate;
import com.rasio.exchange.core.entity.TradePlateItem;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Canonical, scale-insensitive fingerprint of a matcher's state (resting orders in restore order with their
 * traded amounts, plus both depth plates). Equal digests == identical books. Used by the property tests and by the
 * chaos drill ({@code /monitor/book-digest}) to prove "state after crash+recovery == state before the crash".
 */
public final class BookDigest {

    private BookDigest() {
    }

    public static String canonical(CoinTrader trader) {
        TradeJournal j = trader.getJournal();
        if (j == null) {
            return canonicalLocked(trader);
        }
        synchronized (j.lock()) {
            return canonicalLocked(trader);
        }
    }

    private static String canonicalLocked(CoinTrader trader) {
        StringBuilder sb = new StringBuilder(4096);
        List<ExchangeOrder> book = trader.bookInRestoreOrder();
        for (ExchangeOrder o : book) {
            sb.append(o.getOrderId()).append('|').append(o.getDirection()).append('|').append(o.getType())
                    .append('|').append(n(o.getPrice())).append('|').append(n(o.getAmount()))
                    .append('|').append(n(o.getTradedAmount())).append('|').append(n(o.getTurnover())).append('\n');
        }
        plate(sb, "BID", trader.getTradePlate(ExchangeOrderDirection.BUY));
        plate(sb, "ASK", trader.getTradePlate(ExchangeOrderDirection.SELL));
        return sb.toString();
    }

    private static void plate(StringBuilder sb, String name, TradePlate plate) {
        sb.append(name);
        synchronized (plate.getItems()) {
            for (TradePlateItem item : plate.getItems()) {
                sb.append(';').append(n(item.getPrice())).append('@').append(n(item.getAmount()));
            }
        }
        sb.append('\n');
    }

    private static String n(BigDecimal v) {
        if (v == null) {
            return "null";
        }
        return v.signum() == 0 ? "0" : v.stripTrailingZeros().toPlainString();
    }

    public static String sha256(String text) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : h) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Every order resting in the matcher (limit book + market queues) with its traded state: the chaos-drill oracle. */
    public static com.alibaba.fastjson.JSONArray resting(CoinTrader trader) {
        TradeJournal j = trader.getJournal();
        if (j == null) {
            return restingLocked(trader);
        }
        synchronized (j.lock()) {
            return restingLocked(trader);
        }
    }

    private static com.alibaba.fastjson.JSONArray restingLocked(CoinTrader trader) {
        com.alibaba.fastjson.JSONArray out = new com.alibaba.fastjson.JSONArray();
        for (ExchangeOrder o : trader.bookInRestoreOrder()) {
            JSONObject e = new JSONObject(true);
            e.put("orderId", o.getOrderId());
            e.put("direction", String.valueOf(o.getDirection()));
            e.put("type", String.valueOf(o.getType()));
            e.put("price", o.getPrice());
            e.put("amount", o.getAmount());
            e.put("tradedAmount", o.getTradedAmount());
            e.put("turnover", o.getTurnover());
            out.add(e);
        }
        return out;
    }

    public static JSONObject describe(CoinTrader trader) {
        String canon = canonical(trader);
        JSONObject j = new JSONObject(true);
        j.put("symbol", trader.getSymbol());
        j.put("sha256", sha256(canon));
        j.put("buyLimitOrders", trader.getLimitPriceOrderCount(ExchangeOrderDirection.BUY));
        j.put("sellLimitOrders", trader.getLimitPriceOrderCount(ExchangeOrderDirection.SELL));
        j.put("buyMarketOrders", trader.getBuyMarketQueue().size());
        j.put("sellMarketOrders", trader.getSellMarketQueue().size());
        return j;
    }
}
