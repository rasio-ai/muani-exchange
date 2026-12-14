package com.rasio.shared.entity.transform;

import com.rasio.shared.constant.AdvertiseType;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 12 Januari 2020
 */
@Builder
@Data
public class ScanAdvertise {
    private String memberName;
    private String avatar;
    private long advertiseId;
    /**
     * Jumlah transaksi
     */
    private int transactions;
    /**
     * Harga saat ini
     */
    private BigDecimal price;
    private String fiatCurrency;
    private BigDecimal minLimit;
    private BigDecimal maxLimit;
    /**
     * Jumlah aset yang tersisa
     */
    private BigDecimal remainAmount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    private String payMode;
    private long coinId;
    private String unit;
    private String coinName;
    private String coinNameCn;
    /**
     * 0: pengguna tanpa verifikasi identitas, 1: pengguna dengan identitas terverifikasi, 2: pedagang terverifikasi
     */
    private int level;

    private AdvertiseType advertiseType;

    /**
     * Kolom jenis untuk pencarian iklan
     */
    private int advType;
    private BigDecimal premiseRate;

}
