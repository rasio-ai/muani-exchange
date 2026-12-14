package com.rasio.exchange.core.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
@Builder
public class ExchangeTradeVO {

    private String buyOrderId;

    private String sellOrderId ;

    private String symbol ;

    /**
     * Harga eksekusi
     */
    private BigDecimal realPrice;

    /**
     * Volume eksekusi
     */
    private BigDecimal amount ;

    private BigDecimal buyerFee ;

    private BigDecimal sellerFee ;

    private String buyerUsername;

    private String sellerUsername ;

    /**
     * Waktu eksekusi
     */
    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date transactionTime ;
}
