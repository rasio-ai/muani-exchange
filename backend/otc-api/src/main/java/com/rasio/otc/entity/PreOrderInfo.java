package com.rasio.otc.entity;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.BooleanEnum;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2020-01-16
 */
@Builder
@Data
public class PreOrderInfo {
    private String username;
    private BooleanEnum emailVerified;
    private BooleanEnum phoneVerified;
    private BooleanEnum idCardVerified;
    private int transactions;
    private long otcCoinId;
    private String unit;
    private BigDecimal price;
    private String fiatCurrency;
    private BigDecimal number;
    private String payMode;
    private BigDecimal minLimit;
    private BigDecimal maxLimit;
    private int timeLimit;
    private String country;
    private AdvertiseType advertiseType;
    private String remark;

    //Jumlah maksimum aset yang dapat diperdagangkan.
    private BigDecimal maxTradableAmount;
}
