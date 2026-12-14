package com.rasio.otc.coin;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class CoinExchangeFactory {
    private static final long MAX_CACHE_AGE = TimeUnit.SECONDS.toNanos(45);
    private final Map<String, Quote> quotes = new ConcurrentHashMap<>();

    private static final class Quote {
        private final BigDecimal rate;
        private final long fetched = System.nanoTime();

        private Quote(BigDecimal rate) {
            this.rate = rate;
        }
    }

    public BigDecimal get(String symbol) {
        Quote quote = symbol == null ? null : quotes.get(symbol);
        return quote == null || System.nanoTime() - quote.fetched >= MAX_CACHE_AGE ? null : quote.rate;
    }

    public HashMap<String, BigDecimal> getCoins() {
        HashMap<String, BigDecimal> fresh = new HashMap<>();
        for (String symbol : quotes.keySet()) {
            BigDecimal rate = get(symbol);
            if (rate != null) fresh.put(symbol, rate);
        }
        return fresh;
    }

    public void set(String symbol, BigDecimal rate) {
        if (symbol == null) return;
        if (rate == null || rate.signum() <= 0) quotes.remove(symbol);
        else quotes.put(symbol, new Quote(rate));
    }
}
