package com.rasio.exchange.matching.durability;

import com.alibaba.fastjson.JSONObject;
import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeTrade;

import java.math.BigDecimal;

/**
 * Hand-rolled JSON writer for the WAL hot path (about 10x cheaper than a reflective serializer; the matcher
 * itself costs ~7 us per order, so the WAL budget is tight). Output is plain JSON and is read back with fastjson
 * only during recovery. Every {@link ExchangeOrder}/{@link ExchangeTrade} field that matters for replay is written.
 */
final class Codec {

    private Codec() {
    }

    static String order(ExchangeOrder o) {
        StringBuilder sb = new StringBuilder(256);
        order(sb, o);
        return sb.toString();
    }

    static void order(StringBuilder sb, ExchangeOrder o) {
        sb.append('{');
        field(sb, "orderId", o.getOrderId(), true);
        num(sb, "memberId", o.getMemberId());
        enumField(sb, "type", o.getType());
        dec(sb, "amount", o.getAmount());
        field(sb, "symbol", o.getSymbol(), false);
        dec(sb, "tradedAmount", o.getTradedAmount());
        dec(sb, "turnover", o.getTurnover());
        field(sb, "coinSymbol", o.getCoinSymbol(), false);
        field(sb, "baseSymbol", o.getBaseSymbol(), false);
        enumField(sb, "status", o.getStatus());
        enumField(sb, "direction", o.getDirection());
        dec(sb, "price", o.getPrice());
        num(sb, "time", o.getTime());
        num(sb, "completedTime", o.getCompletedTime());
        num(sb, "canceledTime", o.getCanceledTime());
        field(sb, "useDiscount", o.getUseDiscount(), false);
        enumField(sb, "orderResource", o.getOrderResource());
        sb.append('}');
    }

    static void trade(StringBuilder sb, ExchangeTrade t) {
        sb.append('{');
        field(sb, "symbol", t.getSymbol(), true);
        dec(sb, "price", t.getPrice());
        dec(sb, "amount", t.getAmount());
        dec(sb, "buyTurnover", t.getBuyTurnover());
        dec(sb, "sellTurnover", t.getSellTurnover());
        enumField(sb, "direction", t.getDirection());
        field(sb, "buyOrderId", t.getBuyOrderId(), false);
        field(sb, "sellOrderId", t.getSellOrderId(), false);
        num(sb, "time", t.getTime());
        field(sb, "tradeId", t.getTradeId(), false);
        sb.append('}');
    }

    static ExchangeOrder parseOrder(JSONObject json) {
        return json.toJavaObject(ExchangeOrder.class);
    }

    static ExchangeTrade parseTrade(JSONObject json) {
        return json.toJavaObject(ExchangeTrade.class);
    }

    // ------------------------------------------------------------------ helpers

    /** Appends {@code value} as a quoted, escaped JSON string. */
    static void str(StringBuilder sb, String value) {
        sb.append('"');
        escape(sb, value);
        sb.append('"');
    }

    private static void escape(StringBuilder sb, String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' || c == '\\') {
                sb.append('\\').append(c);
            } else if (c < 0x20) {
                sb.append(String.format("\\u%04x", (int) c));
            } else {
                sb.append(c);
            }
        }
    }

    private static void key(StringBuilder sb, String name, boolean first) {
        if (!first) {
            sb.append(',');
        }
        sb.append('"').append(name).append("\":");
    }

    private static void field(StringBuilder sb, String name, String value, boolean first) {
        if (value == null) {
            return;
        }
        key(sb, name, first);
        sb.append('"');
        escape(sb, value);
        sb.append('"');
    }

    private static void enumField(StringBuilder sb, String name, Enum<?> value) {
        if (value != null) {
            field(sb, name, value.name(), false);
        }
    }

    private static void num(StringBuilder sb, String name, Long value) {
        if (value != null) {
            key(sb, name, false);
            sb.append(value.longValue());
        }
    }

    private static void dec(StringBuilder sb, String name, BigDecimal value) {
        if (value != null) {
            key(sb, name, false);
            sb.append(value.toPlainString());
        }
    }
}
