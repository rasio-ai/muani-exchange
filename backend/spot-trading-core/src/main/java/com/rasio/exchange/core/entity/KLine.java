package com.rasio.exchange.core.entity;


import lombok.Data;

import java.math.BigDecimal;

@Data
public class KLine {
    public KLine(){

    }
    public KLine(String period){
        this.period = period;
    }
    private BigDecimal openPrice = BigDecimal.ZERO;
    private BigDecimal highestPrice  = BigDecimal.ZERO;
    private BigDecimal lowestPrice  = BigDecimal.ZERO;
    private BigDecimal closePrice  = BigDecimal.ZERO;
    private long time;
    private String period;

    /**
     * Jumlah transaksi yang tereksekusi
     */
    private int count;
    /**
     * Volume eksekusi
     */
    private BigDecimal volume = BigDecimal.ZERO;
    /**
     * Nilai transaksi
     */
    private BigDecimal turnover = BigDecimal.ZERO;
}
