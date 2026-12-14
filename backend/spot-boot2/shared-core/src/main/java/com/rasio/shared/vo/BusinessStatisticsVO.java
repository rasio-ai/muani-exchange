package com.rasio.shared.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class BusinessStatisticsVO {

    private Long advertisementNum ;

    private BigDecimal money ;

    private BigDecimal amount ;

    /**
     * Jumlah sengketa yang diajukan
     */
    private Long complainantNum  ;

    /**
     * Jumlah pengajuan sengketa terhadap pihak ini
     */
    private Long defendantNum ;
}
