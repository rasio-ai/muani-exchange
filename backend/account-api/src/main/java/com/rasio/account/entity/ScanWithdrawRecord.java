package com.rasio.account.entity;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.WithdrawStatus;
import com.rasio.shared.entity.WithdrawRecord;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 01 Maret 2020
 */
@Builder
@Data
public class ScanWithdrawRecord {

    /**
     * Total jumlah yang diajukan
     */
    private BigDecimal totalAmount;
    /**
     * Biaya transaksi
     */
    private BigDecimal fee;
    /**
     * Perkiraan jumlah yang akan diterima
     */
    private BigDecimal arrivedAmount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date dealTime;
    /**
     * Status penarikan
     */
    private WithdrawStatus status ;
    /**
     * Apakah penarikan ini otomatis
     */
    private BooleanEnum isAuto;

    private String unit;

    /** Apakah penarikan otomatis dapat dilakukan */
    private BooleanEnum canAutoWithdraw;

    /**
     * Nomor transaksi
     */
    private String transactionNumber;
    /**
     * Alamat penarikan
     */
    private String address;

    private String remark;

    public static ScanWithdrawRecord toScanWithdrawRecord(WithdrawRecord withdrawRecord) {
        return ScanWithdrawRecord.builder().totalAmount(withdrawRecord.getTotalAmount())
                .createTime(withdrawRecord.getCreateTime())
                .unit(withdrawRecord.getCoin().getUnit())
                .dealTime(withdrawRecord.getDealTime())
                .fee(withdrawRecord.getFee())
                .arrivedAmount(withdrawRecord.getArrivedAmount())
                .status(withdrawRecord.getStatus())
                .isAuto(withdrawRecord.getIsAuto())
                .address(withdrawRecord.getAddress())
                .remark(withdrawRecord.getRemark())
                .canAutoWithdraw(withdrawRecord.getCanAutoWithdraw())
                .transactionNumber(withdrawRecord.getTransactionNumber())
                .build();
    }
}
