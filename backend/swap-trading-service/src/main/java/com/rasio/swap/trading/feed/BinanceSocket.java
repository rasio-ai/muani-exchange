package com.rasio.swap.trading.feed;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.rasio.swap.trading.engine.ContractCoinMatch;
import com.rasio.swap.trading.engine.ContractCoinMatchFactory;
import com.rasio.swap.core.entity.CoinThumb;
import com.rasio.swap.core.entity.ContractOrderDirection;
import com.rasio.swap.core.entity.ContractTrade;
import com.rasio.swap.core.entity.TradePlateItem;

import java.math.BigDecimal;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Binance USDⓈ-M combined streams (tradfi1). The data only flows on the split endpoints; the classic /ws and /stream
 * paths connect and stay silent (plans/tradfi-recon.md §3.3):
 * - /market/stream carries markPrice@1s, aggTrade and ticker;
 * - /public/stream carries depth20.
 * The MARK price drives the engine (refreshPrice): fills, margin and liquidation. The engine has a single price.
 */
final class BinanceSocket extends FeedSocket {
    static final String HOST = "wss://fstream.binance.com/";

    BinanceSocket(String path, Map<String, String> routes, ContractCoinMatchFactory factory) {
        super("binance-" + path, uri(path, routes), routes, factory);
    }

    static URI uri(String path, Map<String, String> routes) {
        List<String> kinds = "public".equals(path) ? Collections.singletonList("depth20@500ms")
                : java.util.Arrays.asList("markPrice@1s", "aggTrade", "ticker");
        String streams = routes.values().stream().map(String::toLowerCase)
                .flatMap(s -> kinds.stream().map(k -> s + "@" + k)).collect(Collectors.joining("/"));
        return URI.create(HOST + path + "/stream?streams=" + streams);
    }

    @Override
    void handle(String message) {
        JSONObject data = JSON.parseObject(message).getJSONObject("data");
        if (data == null) return;
        ContractCoinMatch match = match(data.getString("s"));
        if (match == null) return;
        String event = data.getString("e");
        if ("markPriceUpdate".equals(event)) {
            BigDecimal mark = data.getBigDecimal("p");
            if (positive(mark)) {
                if (match.usesSharedUsdt()) match.refreshPrice(mark, data.getLongValue("E"));
                else match.refreshPrice(mark);
            }
        } else if ("24hrTicker".equals(event)) {
            CoinThumb thumb = new CoinThumb();
            thumb.setOpen(data.getBigDecimal("o"));
            thumb.setClose(data.getBigDecimal("c"));
            thumb.setHigh(data.getBigDecimal("h"));
            thumb.setLow(data.getBigDecimal("l"));
            thumb.setVolume(data.getBigDecimal("v"));   // base volume, as the Huobi client (no 0.13 scaling here)
            thumb.setTurnover(data.getBigDecimal("q")); // quote volume
            if (positive(thumb.getClose())) match.refreshThumb(thumb);
        } else if ("aggTrade".equals(event)) {
            BigDecimal price = data.getBigDecimal("p"), amount = data.getBigDecimal("q");
            if (!positive(price) || !positive(amount)) return;
            ContractTrade trade = new ContractTrade();
            trade.setSymbol(match.getSymbol());
            trade.setPrice(price);
            trade.setAmount(amount);
            trade.setTime(data.getLong("T"));
            String id = data.getString("a");
            if (data.getBooleanValue("m")) { // buyer is the maker: the aggressor sold
                trade.setDirection(ContractOrderDirection.SELL);
                trade.setSellOrderId(id);
                trade.setSellTurnover(amount.multiply(price));
            } else {
                trade.setDirection(ContractOrderDirection.BUY);
                trade.setBuyOrderId(id);
                trade.setBuyTurnover(amount.multiply(price));
            }
            match.refreshLastedTrade(Collections.singletonList(trade));
        } else if ("depthUpdate".equals(event)) { // depth20 = full top-20 snapshot per message
            match.refreshPlate(levels(data.getJSONArray("b")), levels(data.getJSONArray("a")));
        }
    }

    /** [[price, qty], ...] as strings or numbers -> plate items, venue order kept (bids desc, asks asc). */
    static List<TradePlateItem> levels(JSONArray rows) {
        List<TradePlateItem> items = new ArrayList<>();
        if (rows == null) return items;
        for (int i = 0; i < rows.size(); i++) {
            JSONArray row = rows.getJSONArray(i);
            TradePlateItem item = new TradePlateItem();
            item.setPrice(row.getBigDecimal(0));
            item.setAmount(row.getBigDecimal(1));
            items.add(item);
        }
        return items;
    }
}
