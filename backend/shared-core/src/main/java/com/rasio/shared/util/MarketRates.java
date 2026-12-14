package com.rasio.shared.util;

import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;

/** Pembaca kurs internal. Kegagalan bukan kurs nol atau alasan memakai kurs demo. */
public final class MarketRates {
    private static final String BASE = "http://bitrade-market/market/exchange-rate/";

    private MarketRates() {}

    public static BigDecimal read(RestTemplate http, String path, Object... args) {
        try {
            MessageResult reply = http.getForObject(BASE + path, MessageResult.class, args);
            if (reply == null || reply.getCode() != 0 || !(reply.getData() instanceof String)) return null;
            String raw = (String) reply.getData();
            if (raw.length() > 64 || !raw.matches("[0-9]+(\\.[0-9]+)?")) return null;
            BigDecimal rate = new BigDecimal(raw);
            return rate.signum() > 0 ? rate : null;
        } catch (RestClientException | IllegalStateException ex) {
            return null;
        }
    }
}
