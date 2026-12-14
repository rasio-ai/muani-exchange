package com.rasio.market.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rasio.market.component.CoinExchangeRate;
import com.rasio.shared.util.MessageResult;

import java.math.BigDecimal;

@RestController
@RequestMapping("/exchange-rate")
public class ExchangeRateController {
    @Autowired
    private CoinExchangeRate coinExchangeRate;

    @RequestMapping("usd/{coin}")
    public MessageResult getUsdExchangeRate(@PathVariable String coin){
        MessageResult mr = new MessageResult(0,"success");
        BigDecimal latestPrice = coinExchangeRate.getUsdRate(coin);
        mr.setData(latestPrice.toString());
        return mr;
    }
    
    @RequestMapping({"usdt-idr", "usdtidr"})
    public MessageResult getUsdtIdrRate() {
        CoinExchangeRate.IdrQuote quote = coinExchangeRate.idrQuote();
        return quotedRate(quote == null ? null : quote.rate);
    }

    @RequestMapping("idr/{coin}")
    public MessageResult getIdrExchangeRate(@PathVariable String coin) {
        return quotedRate(coinExchangeRate.getIdrRate(coin));
    }

    @RequestMapping("otc-idr/{coin}")
    public MessageResult getOtcIdrRate(@PathVariable String coin) {
        return quotedRate(coinExchangeRate.getOtcIdrRate(coin));
    }

    @RequestMapping("ctc-usdt-idr")
    public MessageResult getCtcUsdtIdrRate() {
        CoinExchangeRate.IdrQuote quote = coinExchangeRate.executableIdrQuote();
        return quotedRate(quote == null ? null : quote.rate);
    }

    // Jangan pernah mengembalikan Rupiah melalui URL yang menjanjikan CNY.
    @RequestMapping({"usdtcny", "cny/{coin}"})
    public MessageResult retiredCnyRate() {
        return MessageResult.error(410, "Kurs lama dinonaktifkan. Gunakan /market/exchange-rate/idr/{coin} untuk Rupiah.");
    }

    private MessageResult quotedRate(BigDecimal rate) {
        return rate == null || rate.signum() <= 0 ? MessageResult.error(503, "Kurs belum tersedia.")
                : MessageResult.getSuccessInstance("Berhasil", rate.toPlainString());
    }

    @RequestMapping("jpy/{coin}")
    public MessageResult getJpyExchangeRate(@PathVariable String coin){
        MessageResult mr = new MessageResult(0,"success");
        BigDecimal latestPrice = coinExchangeRate.getJpyRate(coin);
        mr.setData(latestPrice.toString());
        return mr;
    }

    @RequestMapping("hkd/{coin}")
    public MessageResult getHkdExchangeRate(@PathVariable String coin){
        MessageResult mr = new MessageResult(0,"success");
        BigDecimal latestPrice = coinExchangeRate.getHkdRate(coin);
        mr.setData(latestPrice.toString());
        return mr;
    }

    @RequestMapping("usd-{unit}")
    public MessageResult getUsdFiatRate(@PathVariable String unit) {
        if ("CNY".equalsIgnoreCase(unit)) return retiredCnyRate();
        if ("IDR".equalsIgnoreCase(unit)) return quotedRate(coinExchangeRate.getUsdIdrRate());
        if ("JPY".equalsIgnoreCase(unit)) return MessageResult.getSuccessInstance("Berhasil", coinExchangeRate.getUsdJpyRate());
        if ("HKD".equalsIgnoreCase(unit)) return MessageResult.getSuccessInstance("Berhasil", coinExchangeRate.getUsdHkdRate());
        return MessageResult.error(400, "Mata uang tidak didukung.");
    }
}
