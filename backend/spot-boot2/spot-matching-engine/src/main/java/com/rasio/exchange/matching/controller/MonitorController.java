package com.rasio.exchange.matching.controller;

import com.rasio.exchange.core.entity.ExchangeOrder;
import com.rasio.exchange.core.entity.ExchangeOrderDirection;
import com.rasio.exchange.core.entity.ExchangeOrderType;
import com.rasio.exchange.core.entity.TradePlateItem;

import com.alibaba.fastjson.JSONObject;
import com.rasio.exchange.matching.Trader.CoinTrader;
import com.rasio.exchange.matching.Trader.CoinTraderFactory;
import com.rasio.exchange.matching.durability.BookDigest;
import com.rasio.exchange.matching.durability.DurableEngine;
import com.rasio.exchange.matching.durability.DurableJournal;

import com.rasio.shared.util.MessageResult;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.*;

@RestController
@RequestMapping("/monitor")
public class MonitorController {
	@Autowired
	private CoinTraderFactory factory;
    @Autowired
    private DurableEngine durableEngine;

    /** E1: durability status per symbol (WAL/snapshot position, last recovery report). */
    @RequestMapping("durability")
    public JSONObject durability() {
        return durableEngine.status();
    }

    /** E1: fingerprint of the book + plates; equal digests == identical matcher state (chaos drill / ops). */
    @RequestMapping("book-digest")
    public JSONObject bookDigest(String symbol) {
        CoinTrader trader = factory.getTrader(symbol);
        if (trader == null) {
            return null;
        }
        JSONObject d = BookDigest.describe(trader);
        d.put("ready", trader.getReady());
        return d;
    }

    /** E1: ids + traded state of every order resting in the matcher (chaos drill oracle). */
    @RequestMapping("book-orders")
    public com.alibaba.fastjson.JSONArray bookOrders(String symbol) {
        CoinTrader trader = factory.getTrader(symbol);
        return trader == null ? null : BookDigest.resting(trader);
    }

    /** E1: forces a snapshot now. */
    @RequestMapping("durability-snapshot")
    public MessageResult durabilitySnapshot(String symbol) {
        DurableJournal j = durableEngine.journal(symbol);
        if (j == null) {
            return MessageResult.error(500, "durability disabled or unknown symbol");
        }
        j.snapshot();
        return MessageResult.success("snapshot written");
    }

    @RequestMapping("overview")
    public JSONObject  traderOverview(String symbol){
        CoinTrader trader = factory.getTrader(symbol);
        if(trader == null ) {
            return null;
        }
        JSONObject result = new JSONObject();
        //Informasi order book sisi jual
        JSONObject ask = new JSONObject();
        //Informasi order book sisi beli
        JSONObject bid = new JSONObject();
        ask.put("limit_price_order_count",trader.getLimitPriceOrderCount(ExchangeOrderDirection.SELL));
        ask.put("market_price_order_count",trader.getSellMarketQueue().size());
        ask.put("depth",trader.getTradePlate(ExchangeOrderDirection.SELL).getDepth());
        bid.put("limit_price_order_count",trader.getLimitPriceOrderCount(ExchangeOrderDirection.BUY));
        bid.put("market_price_order_count",trader.getBuyMarketQueue().size());
        bid.put("depth",trader.getTradePlate(ExchangeOrderDirection.BUY).getDepth());
        result.put("ask",ask);
        result.put("bid",bid);
        return result;
    }

    @RequestMapping("trader-detail")
    public JSONObject  traderDetail(String symbol){
        CoinTrader trader = factory.getTrader(symbol);
        if(trader == null ) {
            return null;
        }
        JSONObject result = new JSONObject();
        //Informasi order book sisi jual
        JSONObject ask = new JSONObject();
        //Informasi order book sisi beli
        JSONObject bid = new JSONObject();
        ask.put("limit_price_queue",trader.getSellLimitPriceQueue());
        ask.put("market_price_queue",trader.getSellMarketQueue());
        bid.put("limit_price_queue",trader.getBuyLimitPriceQueue());
        bid.put("market_price_queue",trader.getBuyMarketQueue());
        result.put("ask",ask);
        result.put("bid",bid);
        return result;
    }

	@RequestMapping("plate")
	public Map<String, List<TradePlateItem>> traderPlate(String symbol) {
		Map<String, List<TradePlateItem>> result = new HashMap<>();
		CoinTrader trader = factory.getTrader(symbol);
		if (trader == null) {
            return null;
        }
		result.put("bid", trader.getTradePlate(ExchangeOrderDirection.BUY).getItems());
		result.put("ask", trader.getTradePlate(ExchangeOrderDirection.SELL).getItems());
		return result;
	}

	@RequestMapping("plate-mini")
	public Map<String, JSONObject> traderPlateMini(String symbol) {
		Map<String, JSONObject> result = new HashMap<>();
		CoinTrader trader = factory.getTrader(symbol);
		if (trader == null) {
            return null;
        }
		result.put("bid", trader.getTradePlate(ExchangeOrderDirection.BUY).toJSON(24));
		result.put("ask", trader.getTradePlate(ExchangeOrderDirection.SELL).toJSON(24));
		return result;
	}

	@RequestMapping("plate-full")
	public Map<String, JSONObject> traderPlateFull(String symbol) {
		Map<String, JSONObject> result = new HashMap<>();
		CoinTrader trader = factory.getTrader(symbol);
		if (trader == null) {
            return null;
        }
		result.put("bid", trader.getTradePlate(ExchangeOrderDirection.BUY).toJSON(100));
		result.put("ask", trader.getTradePlate(ExchangeOrderDirection.SELL).toJSON(100));
		return result;
	}

	@RequestMapping("symbols")
	public List<String> symbols() {
		Map<String, CoinTrader> traders = factory.getTraderMap();
		List<String> symbols = new ArrayList<>();
		traders.forEach((key, trader) -> {
			symbols.add(key);
		});
		return symbols;
	}
	
	@RequestMapping("engines")
	public Map<String, Integer> engines() {
		Map<String, CoinTrader> traders = factory.getTraderMap();
		Map<String, Integer> symbols = new HashMap<String, Integer>();
		traders.forEach((key, trader) -> {
			if(trader.isTradingHalt()) {
				symbols.put(key, 2);
			}else {
				symbols.put(key, 1);
			}
		});
		return symbols;
	}
	/**
	 * Cari order
	 *
	 * @param symbol
	 * @param orderId
	 * @param direction
	 * @param type
	 * @return
	 */
	@RequestMapping("order")
	public ExchangeOrder findOrder(String symbol, String orderId, ExchangeOrderDirection direction,
			ExchangeOrderType type) {
		CoinTrader trader = factory.getTrader(symbol);
		return trader.findOrder(orderId, type, direction);
	}
	
}
