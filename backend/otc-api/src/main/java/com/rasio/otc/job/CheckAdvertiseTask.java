package com.rasio.otc.job;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.rasio.otc.coin.CoinExchangeFactory;
import com.rasio.shared.entity.OtcCoin;
import com.rasio.shared.exception.InformationExpiredException;
import com.rasio.shared.service.AdvertiseService;
import com.rasio.shared.service.OtcCoinService;
import org.springframework.dao.DataAccessException;

import lombok.extern.slf4j.Slf4j;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-02-01
 */
@Component
@Slf4j
public class CheckAdvertiseTask {
    @Autowired
    private CoinExchangeFactory coins;
    @Autowired
    private OtcCoinService otcCoinService;
    @Autowired
    private AdvertiseService advertiseService;

    @Scheduled(fixedRate = 60000 * 30)
    public void checkExpireOrder() {
        log.info("Mulai cek iklan yang perlu dinonaktifkan.");
        //Aset yang didukung.
        List<OtcCoin> list = otcCoinService.getNormalCoin();
        Map<String, BigDecimal> map = coins.getCoins();
        list.stream().forEach(
                x -> {
                    BigDecimal marketPrice = map.get(x.getUnit());
                    try {
                        List<Map<String, String>> list1 = advertiseService.selectSellAutoOffShelves(x.getId(), marketPrice, x.getJyRate());
                        List<Map<String, String>> list2 = advertiseService.selectBuyAutoOffShelves(x.getId(), marketPrice);
                        list1.addAll(list2);
                        list1.stream().forEach(
                                y -> {
                                    try {
                                        advertiseService.autoPutOffShelves(y, x);
                                    } catch (InformationExpiredException e) {
                                        e.printStackTrace();
                                        log.warn("Gagal menonaktifkan iklan {} secara otomatis.", y.get("id"));
                                    }
                                }
                        );
                    } catch (SQLException e) {
                        e.printStackTrace();
                    } catch (DataAccessException e) {
                        e.printStackTrace();
                    }
                }
        );
        log.info("Selesai cek iklan yang perlu dinonaktifkan.");
    }
}
