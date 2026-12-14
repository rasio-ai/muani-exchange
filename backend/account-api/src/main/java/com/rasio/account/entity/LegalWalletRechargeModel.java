package com.rasio.account.entity;

import lombok.Data;
import org.hibernate.validator.constraints.NotBlank;

import com.rasio.shared.constant.PayMode;

import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * Model objek penerima
 */
@Data
public class LegalWalletRechargeModel {
    /**
     * Jumlah
     */
    @Min(value = 0, message = "{LegalWalletRechargeModel.amount.min}")
    private BigDecimal amount;

    /**
     * URL gambar bukti pembayaran
     */
    @NotBlank(message = "{LegalWalletRechargeModel.paymentInstrument.null}")
    private String paymentInstrument;

    /**
     * Mata uang setoran
     */
    @NotNull(message = "{LegalWalletRechargeModel.coinName.null}")
    private String unit;

    /**
     * Metode pembayaran
     */
    @NotNull(message = "{LegalWalletRechargeModel.payModes.null}")
    private PayMode payMode;

    /**
     * Catatan
     */
    private String remark;
}
