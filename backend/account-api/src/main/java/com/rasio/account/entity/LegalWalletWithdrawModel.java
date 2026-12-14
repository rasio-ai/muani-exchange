package com.rasio.account.entity;

import lombok.Data;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;

import com.rasio.shared.constant.PayMode;

import java.math.BigDecimal;

@Data
public class LegalWalletWithdrawModel {

    /**
     * Jumlah
     */
    @Min(value = 0, message = "{LegalWalletRechargeModel.amount.min}")
    private BigDecimal amount;

    /**
     * Mata uang penarikan
     */
    @NotNull(message = "{LegalWalletRechargeModel.coinName.null}")
    private String unit;

    /**
     * Metode penerimaan pembayaran
     */
    @NotNull(message = "{LegalWalletRechargeModel.payModes.null}")
    private PayMode payMode;

    /**
     * Catatan
     */
    private String remark;

}
