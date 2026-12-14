package com.rasio.market.component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rasio.shared.entity.Coin;
import com.rasio.exchange.core.entity.CoinThumb;
import com.rasio.market.processor.CoinProcessor;
import com.rasio.market.processor.CoinProcessorFactory;
import com.rasio.shared.service.CoinService;

import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/** Kurs referensi aset; kuotasi USDT/IDR tidak mengubah saldo atau mata uang aset. */
@Component
@Slf4j
public class CoinExchangeRate {
    @Value("${exchange.fiat.usdt-rate:18000}")
    private BigDecimal configuredIdrRate = new BigDecimal("18000");

    /** Jika nonaktif, gunakan kurs estimasi terkonfigurasi hanya untuk tampilan. */
    @Value("${exchange.fiat.live:true}")
    private boolean fiatLive;
    @Value("${exchange.fiat.indodax-trades-url:https://api.indodax.com/api/v2/trades?symbol=USDTIDR&limit=1}")
    private String indodaxTradesUrl;
    @Value("${exchange.fiat.erapi-url:https://open.er-api.com/v6/latest/USD}")
    private String erapiUrl;

    static final BigDecimal FIAT_MIN = new BigDecimal("10000");
    static final BigDecimal FIAT_MAX = new BigDecimal("30000");
    static final BigDecimal FIAT_MAX_JUMP = new BigDecimal("0.10");
    private static final int HTTP_TIMEOUT_MS = 5000;
    private static final int MAX_RESPONSE_BYTES = 262_144;
    private static final ObjectMapper JSON = new ObjectMapper();

    static final long MAX_RATE_AGE_MS = 180_000;
    private static final long MAX_USD_AGE_MS = 36L * 60 * 60 * 1000;
    private volatile IdrQuote indodaxQuote;
    private IdrQuote lastIndodax;
    private String fiatState = "";

    @Getter
    private volatile BigDecimal usdJpyRate = new BigDecimal("110.02");
    @Getter
    private volatile BigDecimal usdHkdRate = new BigDecimal("7.8491");
    private volatile IdrQuote usdIdr;
    private volatile BigDecimal usdCnyRate;
    @Setter
    private volatile CoinProcessorFactory coinProcessorFactory;

    @Autowired
    private CoinService coinService;


    public BigDecimal getUsdRate(String symbol) {
        if (symbol == null || !symbol.matches("[A-Za-z0-9]{1,24}")) return BigDecimal.ZERO;
        symbol = symbol.toUpperCase(Locale.ROOT);
        if ("USDT".equals(symbol) || "USD".equals(symbol)) {
            return BigDecimal.ONE;
        } else if ("IDR".equalsIgnoreCase(symbol)) {
            return reciprocal(getUsdIdrRate());
        } else if ("CNY".equalsIgnoreCase(symbol) || "BITCNY".equalsIgnoreCase(symbol) || "ET".equalsIgnoreCase(symbol)) {
            // Valuasi aset lama memakai CNY sebenarnya, bukan kurs Rupiah.
            return reciprocal(usdCnyRate);
        } else if ("JPY".equalsIgnoreCase(symbol)) {
            BigDecimal bigDecimal = BigDecimal.ONE.divide(usdJpyRate, 4,BigDecimal.ROUND_DOWN).setScale(4, BigDecimal.ROUND_DOWN);
            return bigDecimal;
        }else if ("HKD".equalsIgnoreCase(symbol)) {
            BigDecimal bigDecimal = BigDecimal.ONE.divide(usdHkdRate, 4,BigDecimal.ROUND_DOWN).setScale(4, BigDecimal.ROUND_DOWN);
            return bigDecimal;
        }
        String usdtSymbol = symbol.toUpperCase() + "/USDT";
        String btcSymbol = symbol.toUpperCase() + "/BTC";
        String ethSymbol = symbol.toUpperCase() + "/ETH";

        if (coinProcessorFactory != null) {
            if (coinProcessorFactory.containsProcessor(usdtSymbol)) {
                log.info("Support exchange coin = {}", usdtSymbol);
                CoinProcessor processor = coinProcessorFactory.getProcessor(usdtSymbol);
                if(processor == null) {
                	return BigDecimal.ZERO;
                }
                CoinThumb thumb = processor.getThumb();
                if(thumb == null) {
                	log.info("Support exchange coin thumb is null", thumb);
                	return BigDecimal.ZERO;
                }
                return thumb.getUsdRate();
            } else if (coinProcessorFactory.containsProcessor(btcSymbol)) {
                log.info("Support exchange coin = {}/BTC", btcSymbol);
                CoinProcessor processor = coinProcessorFactory.getProcessor(btcSymbol);
                if(processor == null) {
                	return BigDecimal.ZERO; 
                }
                CoinThumb thumb = processor.getThumb();
                if(thumb == null) {
                	log.info("Support exchange coin thumb is null", thumb);
                	return BigDecimal.ZERO;
                }
                return thumb.getUsdRate();
            } else if (coinProcessorFactory.containsProcessor(ethSymbol)) {
                log.info("Support exchange coin = {}/ETH", ethSymbol);
                CoinProcessor processor = coinProcessorFactory.getProcessor(ethSymbol);
                if(processor == null) {
                	return BigDecimal.ZERO; 
                }
                CoinThumb thumb = processor.getThumb();
                if(thumb == null) {
                	log.info("Support exchange coin thumb is null", thumb);
                	return BigDecimal.ZERO;
                }
                return thumb.getUsdRate();
            } else {
                return getDefaultUsdRate(symbol);
            }
        } else {
            return getDefaultUsdRate(symbol);
        }
    }

    /** Harga default historis pada katalog aset. */
    public BigDecimal getDefaultUsdRate(String symbol) {
        Coin coin = coinService.findByUnit(symbol);
        if (coin == null || coin.getUsdRate() == null || !Double.isFinite(coin.getUsdRate())) return BigDecimal.ZERO;
        return BigDecimal.valueOf(coin.getUsdRate());
    }

    private static BigDecimal reciprocal(BigDecimal value) {
        return value == null || value.signum() <= 0 ? BigDecimal.ZERO : BigDecimal.ONE.divide(value, 12, RoundingMode.DOWN);
    }

    /** Rupiah per aset. Null berarti tidak tersedia, bukan kurs nol. */
    public BigDecimal getIdrRate(String symbol) {
        if ("IDR".equalsIgnoreCase(symbol)) return BigDecimal.ONE;
        if ("USD".equalsIgnoreCase(symbol)) return getUsdIdrRate();
        IdrQuote quote = idrQuote();
        if ("USDT".equalsIgnoreCase(symbol)) return quote == null ? null : quote.rate;
        return assetInIdr(symbol, quote);
    }

    /** Harga acuan OTC memakai fill lokal dan kurs USDT/IDR terbaru, bukan kurs USD. */
    public BigDecimal getOtcIdrRate(String symbol) {
        IdrQuote quote = executableIdrQuote();
        if ("USDT".equalsIgnoreCase(symbol)) return quote == null ? null : quote.rate;
        return assetInIdr(symbol, quote);
    }

    private BigDecimal assetInIdr(String symbol, IdrQuote quote) {
        if (symbol == null || !symbol.matches("[A-Za-z0-9]{1,24}") || coinProcessorFactory == null) return null;
        String asset = symbol.toUpperCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        CoinProcessor idr = coinProcessorFactory.getProcessor(asset + "/IDR");
        BigDecimal direct = idr == null ? null : idr.recentTradePrice(now - MAX_RATE_AGE_MS, now);
        if (direct != null || quote == null) return direct;
        CoinProcessor usdt = coinProcessorFactory.getProcessor(asset + "/USDT");
        BigDecimal price = usdt == null ? null : usdt.recentTradePrice(now - MAX_RATE_AGE_MS, now);
        return price == null ? null : price.multiply(quote.rate);
    }

    public BigDecimal getUsdIdrRate() {
        IdrQuote quote = usdIdr;
        return quote != null && quote.isFresh(System.currentTimeMillis(), MAX_USD_AGE_MS) ? quote.rate : null;
    }

    public IdrQuote idrQuote() {
        if (!fiatLive) return sane(configuredIdrRate, null) ? new IdrQuote(configuredIdrRate, "config", null) : null;
        IdrQuote direct = executableIdrQuote();
        if (direct != null) return direct;
        IdrQuote fallback = usdIdr;
        return fallback != null && fallback.isFresh(System.currentTimeMillis(), MAX_USD_AGE_MS) ? fallback : null;
    }

    /** Hanya fill Indodax segar; estimasi USD atau kurs tetap bukan harga transaksi. */
    public IdrQuote executableIdrQuote() {
        IdrQuote quote = indodaxQuote;
        return fiatLive && quote != null && quote.isFresh(System.currentTimeMillis(), MAX_RATE_AGE_MS) ? quote : null;
    }

    public static final class IdrQuote {
        public final BigDecimal rate;
        public final String source;
        public final Long updatedAt;

        IdrQuote(BigDecimal rate, String source, Long updatedAt) {
            this.rate = rate;
            this.source = source;
            this.updatedAt = updatedAt;
        }

        boolean isFresh(long now, long maxAge) {
            return updatedAt != null && updatedAt >= now - maxAge && updatedAt <= now;
        }
    }

    public BigDecimal getJpyRate(String symbol) {
        if ("JPY".equalsIgnoreCase(symbol)) {
            return BigDecimal.ONE;
        }
        return getUsdRate(symbol).multiply(usdJpyRate).setScale(2, RoundingMode.DOWN);
    }

    public BigDecimal getHkdRate(String symbol) {
        if ("HKD".equalsIgnoreCase(symbol)) {
            return BigDecimal.ONE;
        }
        return getUsdRate(symbol).multiply(usdHkdRate).setScale(2, RoundingMode.DOWN);
    }

    // ponytail: satu sumber transaksi; lonjakan perlu konfirmasi sumber kedua sebelum melonggarkan batas.
    @Scheduled(initialDelay = 0, fixedDelay = 60_000)
    public void syncLiveFiatRate() {
        if (!fiatLive) return;
        JsonNode response = fetch(indodaxTradesUrl, "indodax");
        long now = System.currentTimeMillis();
        IdrQuote trade = indodaxTrade(response, now);
        if (trade != null && sane(trade.rate, lastIndodax == null ? null : lastIndodax.rate)
                && (lastIndodax == null || trade.updatedAt >= lastIndodax.updatedAt)) {
            lastIndodax = trade;
            indodaxQuote = trade;
        } else {
            indodaxQuote = null;
        }
        syncUsdRates();
        IdrQuote display = idrQuote();
        String state = display == null ? "tidak tersedia" : display.source;
        if (!state.equals(fiatState)) {
            log.info("Sumber kurs Rupiah: {}", state);
            fiatState = state;
        }
    }

    private void syncUsdRates() {
        JsonNode response = fetch(erapiUrl, "erapi");
        long now = System.currentTimeMillis();
        if (response == null || !"success".equals(response.path("result").asText()) || !"USD".equals(response.path("base_code").asText())) return;
        long sourceTime = response.path("time_last_update_unix").asLong(0L);
        if (sourceTime < now / 1000 - MAX_USD_AGE_MS / 1000 || sourceTime > now / 1000) return;
        JsonNode rates = response.path("rates");
        BigDecimal idr = checkedRate(rates, "IDR", FIAT_MIN, FIAT_MAX);
        if (idr != null) usdIdr = new IdrQuote(idr, "erapi", Math.min(now, sourceTime * 1000));
        usdCnyRate = checkedRate(rates, "CNY", new BigDecimal("3"), new BigDecimal("20"));
        BigDecimal jpy = checkedRate(rates, "JPY", new BigDecimal("40"), new BigDecimal("400"));
        BigDecimal hkd = checkedRate(rates, "HKD", new BigDecimal("6"), new BigDecimal("10"));
        if (jpy != null) usdJpyRate = jpy;
        if (hkd != null) usdHkdRate = hkd;
    }

    static IdrQuote indodaxTrade(JsonNode trades, long now) {
        if (trades == null || !trades.isArray() || trades.size() != 1) return null;
        JsonNode trade = trades.get(0);
        JsonNode timestamp = trade.path("time");
        if (!timestamp.isIntegralNumber() || !timestamp.canConvertToLong()) return null;
        BigDecimal price = checkedRate(trade, "price", FIAT_MIN, FIAT_MAX);
        IdrQuote quote = new IdrQuote(price, "indodax", timestamp.longValue());
        return price != null && quote.isFresh(now, MAX_RATE_AGE_MS) ? quote : null;
    }

    private static BigDecimal checkedRate(JsonNode values, String key, BigDecimal low, BigDecimal high) {
        String raw = values.path(key).asText();
        if (raw.length() > 32 || !raw.matches("[0-9]+(\\.[0-9]+)?")) return null;
        BigDecimal rate = new BigDecimal(raw);
        return rate.compareTo(low) >= 0 && rate.compareTo(high) <= 0 ? rate : null;
    }

    private JsonNode fetch(String url, String source) {
        HttpURLConnection http = null;
        try {
            URL endpoint = new URL(url);
            if (!"https".equals(endpoint.getProtocol())) return null;
            http = (HttpURLConnection) endpoint.openConnection();
            http.setConnectTimeout(HTTP_TIMEOUT_MS);
            http.setReadTimeout(HTTP_TIMEOUT_MS);
            http.setInstanceFollowRedirects(false);
            http.setRequestProperty("Accept", "application/json");
            int status = http.getResponseCode();
            if (status != 200) {
                log.debug("Kurs {} tidak tersedia (HTTP {})", source, status);
                return null;
            }
            try (InputStream in = http.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[4096];
                long started = System.nanoTime();
                for (int size; (size = in.read(chunk)) != -1;) {
                    if (out.size() + size > MAX_RESPONSE_BYTES || System.nanoTime() - started > HTTP_TIMEOUT_MS * 1_000_000L) return null;
                    out.write(chunk, 0, size);
                }
                return JSON.readTree(out.toByteArray());
            }
        } catch (Exception e) {
            log.debug("Kurs {} gagal: {}", source, e.getClass().getSimpleName());
            return null;
        } finally {
            if (http != null) http.disconnect();
        }
    }

    /** Rentang 10.000–30.000 IDR/USDT; perubahan maksimum 10% sejak kuotasi langsung terakhir. */
    static boolean sane(BigDecimal v, BigDecimal last) {
        if (v == null || v.compareTo(FIAT_MIN) < 0 || v.compareTo(FIAT_MAX) > 0) {
            return false;
        }
        return last == null || v.subtract(last).abs().compareTo(last.multiply(FIAT_MAX_JUMP)) <= 0;
    }

}
