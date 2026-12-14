package com.rasio.swap.trading.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

@Data
public class MemberContractWalletVo implements Serializable {
    private Long id;
    private Long memberId;
    private String coinId;

    private BigDecimal usdtBalance;// Saldo USDT (untuk kontrak berjaminan USDT)
    private BigDecimal usdtFrozenBalance; // Dana jaminan dibekukan (untuk kontrak berjaminan USDT)

    private BigDecimal usdtTotalProfitAndLoss;
    private BigDecimal usdtIdrRate;
    private BigDecimal usdtBuyPrincipalAmount;// Dana jaminan posisi long (berjaminan USDT)
    private BigDecimal usdtSellPrincipalAmount;// Dana jaminan posisi short (berjaminan USDT)
    
}