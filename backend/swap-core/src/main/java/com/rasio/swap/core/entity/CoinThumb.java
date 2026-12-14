package com.rasio.swap.core.entity;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class CoinThumb {
    private String symbol;
    private BigDecimal open = BigDecimal.ZERO;
    private BigDecimal high= BigDecimal.ZERO;
    private BigDecimal low= BigDecimal.ZERO;
    private BigDecimal close=BigDecimal.ZERO;
    /** Set by Swap to separate the engine reference price from the latest venue trade. */
    private BigDecimal markPrice;
    private Long markTime;
    private BigDecimal chg = BigDecimal.ZERO.setScale(2);
    private BigDecimal change = BigDecimal.ZERO.setScale(2);
    private BigDecimal volume = BigDecimal.ZERO.setScale(2);
    private BigDecimal turnover= BigDecimal.ZERO;
    //Harga penutupan kemarin
    private BigDecimal lastDayClose = BigDecimal.ZERO;
    //Kurs aset yang diperdagangkan terhadap USD
    private BigDecimal usdRate;
    //Kurs aset dasar terhadap USD
    private BigDecimal baseUsdRate;
    // Zona perdagangan
    private int zone;
}
