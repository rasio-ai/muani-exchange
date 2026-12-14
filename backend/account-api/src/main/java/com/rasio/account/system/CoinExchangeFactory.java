package com.rasio.account.system;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class CoinExchangeFactory {
    public static final class ExchangeRate {
        private final BigDecimal usdRate;
        private final BigDecimal idrRate;
        private final long fetched = System.nanoTime();

        private ExchangeRate(BigDecimal usdRate, BigDecimal idrRate) {
            this.usdRate = usdRate;
            this.idrRate = idrRate;
        }

        public BigDecimal getUsdRate() { return usdRate; }

        public BigDecimal getIdrRate() {
            return System.nanoTime() - fetched >= TimeUnit.SECONDS.toNanos(120) ? null : idrRate;
        }
    }

    private final Map<String, ExchangeRate> coins = new ConcurrentHashMap<>();

    public Map<String, ExchangeRate> getCoins() { return coins; }

    public ExchangeRate get(String symbol) { return coins.get(symbol); }

    public void set(String symbol, BigDecimal usdRate, BigDecimal idrRate) {
        coins.put(symbol, new ExchangeRate(usdRate, idrRate));
    }
}
