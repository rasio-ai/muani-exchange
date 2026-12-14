package com.rasio.otc.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rasio.otc.coin.CoinExchangeFactory;
import com.rasio.shared.service.OtcCoinService;
import com.rasio.shared.util.MessageResult;

import static com.rasio.shared.util.MessageResult.success;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-06
 */
@RestController
@Slf4j
@RequestMapping(value = "/coin")
public class OtcCoinController {

    @Autowired
    private OtcCoinService coinService;
    @Autowired
    private CoinExchangeFactory coins;

    /**
     * Daftar aset OTC aktif
     *
     * @return
     */
    @RequestMapping(value = "all")
    public MessageResult allCoin() throws Exception {
        List<Map<String, String>> list = coinService.getAllNormalCoin();
        list.forEach(coin -> {
            coin.put("fiatCurrency", "IDR");
            BigDecimal rate = coins.get(coin.get("unit"));
            if (rate != null) coin.put("marketPrice", rate.toPlainString());
        });
        MessageResult result = success();
        result.setData(list);
        return result;
    }
}
