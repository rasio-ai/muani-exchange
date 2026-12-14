package com.rasio.account.entity;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.rasio.shared.constant.BooleanEnum;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 29 Januari 2020
 */
@Builder
@Data
public class WithdrawWalletInfo {
    private String unit;
    /**
     * Ambang batas
     */
    private BigDecimal threshold;
    /**
     * Jumlah minimum penarikan aset
     */
    private BigDecimal minAmount;
    /**
     * Jumlah maksimum penarikan aset
     */
    private BigDecimal maxAmount;
    private double minTxFee;
    private double maxTxFee;
    private String nameCn;
    private String name;
    private BigDecimal balance;
    private BooleanEnum canAutoWithdraw;
    private int withdrawScale;
    private int accountType;
    /**
     * Alamat
     */
    private List<Map<String,String>> addresses;
}
