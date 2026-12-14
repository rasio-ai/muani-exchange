package com.rasio.swap.trading.feed;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.CoinThumb;
import com.rasio.swap.core.entity.ContractOrderDirection;
import com.rasio.swap.core.entity.ContractTrade;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Bitget v2 public mix stream, instType USDT-FUTURES (tradfi1): the ticker and trade channels.
 * - The ticker (about every 0.4 s) carries markPrice, which drives the engine, and lastPr, which drives the thumb.
 * - The book does NOT come from this socket. books5/books15 stay silent on the FX pairs, so VenueFeeds polls REST
 *   merge-depth instead.
 * - Heartbeat: the text "ping". The server answers "pong" and drops a connection that is silent for 2 minutes.
 */
class BitgetSocket extends FeedSocket {
    static final URI URL = URI.create("wss://ws.bitget.com/v2/ws/public");
    private final Map<String, String> routes;
    private final Map<String, Long> lastTradeTs; // per instId, shared across reconnects: each (re)subscribe replays a snapshot

    BitgetSocket(Map<String, String> routes, ContractCoinMatchFactory factory, Map<String, Long> lastTradeTs) {
        super("bitget", URL, routes, factory);
        this.routes = routes;
        this.lastTradeTs = lastTradeTs;
    }

    @Override
    void subscribe() {
        JSONArray args = new JSONArray();
        for (String inst : routes.values()) {
            for (String channel : new String[]{"ticker", "trade"}) {
                JSONObject a = new JSONObject();
                a.put("instType", "USDT-FUTURES");
                a.put("channel", channel);
                a.put("instId", inst);
                args.add(a);
            }
        }
        JSONObject sub = new JSONObject();
        sub.put("op", "subscribe");
        sub.put("args", args);
        send(sub.toJSONString());
    }

    @Override
    void heartbeat() { send("ping"); }

    @Override
    void handle(String message) {
        if ("pong".equals(message)) return;
        JSONObject m = JSON.parseObject(message);
        if (m.containsKey("event")) {
            if ("error".equals(m.getString("event"))) log.warn("[{}] {}", name, message);
            return;
        }
        JSONObject arg = m.getJSONObject("arg");
        JSONArray data = m.getJSONArray("data");
        if (arg == null || data == null || data.isEmpty()) return;
        ContractCoinMatch match = match(arg.getString("instId"));
        if (match == null) return;
        String channel = arg.getString("channel");
        if ("ticker".equals(channel)) {
            JSONObject t = data.getJSONObject(0);
            CoinThumb thumb = new CoinThumb();
            thumb.setOpen(t.getBigDecimal("open24h"));
            thumb.setClose(t.getBigDecimal("lastPr"));
            thumb.setHigh(t.getBigDecimal("high24h"));
            thumb.setLow(t.getBigDecimal("low24h"));
            thumb.setVolume(t.getBigDecimal("baseVolume"));
            thumb.setTurnover(t.getBigDecimal("quoteVolume"));
            if (positive(thumb.getClose())) match.refreshThumb(thumb);
            BigDecimal mark = t.getBigDecimal("markPrice");
            if (positive(mark)) {
                if (match.usesSharedUsdt()) match.refreshPrice(mark, t.getLongValue("ts"));
                else match.refreshPrice(mark);
            }
        } else if ("trade".equals(channel)) {
            String inst = arg.getString("instId");
            long seen = lastTradeTs.getOrDefault(inst, 0L), newest = seen;
            List<ContractTrade> trades = new ArrayList<>();
            for (int i = data.size() - 1; i >= 0; i--) { // venue sends newest first; the engine addFirst()s, so oldest first
                JSONObject d = data.getJSONObject(i);
                BigDecimal price = d.getBigDecimal("price"), amount = d.getBigDecimal("size");
                long ts = d.getLongValue("ts");
                if (!positive(price) || !positive(amount) || ts < seen) continue; // < (not <=): same-ms prints are distinct
                if (ts == seen && "snapshot".equals(m.getString("action"))) continue; // replayed on resubscribe
                newest = Math.max(newest, ts);
                ContractTrade trade = new ContractTrade();
                trade.setSymbol(match.getSymbol());
                trade.setPrice(price);
                trade.setAmount(amount);
                trade.setTime(ts);
                String id = d.getString("tradeId");
                if ("sell".equals(d.getString("side"))) {
                    trade.setDirection(ContractOrderDirection.SELL);
                    trade.setSellOrderId(id);
                    trade.setSellTurnover(amount.multiply(price));
                } else {
                    trade.setDirection(ContractOrderDirection.BUY);
                    trade.setBuyOrderId(id);
                    trade.setBuyTurnover(amount.multiply(price));
                }
                trades.add(trade);
            }
            lastTradeTs.put(inst, newest);
            if (!trades.isEmpty()) match.refreshLastedTrade(trades);
        }
    }
}
