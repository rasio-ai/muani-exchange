package com.rasio.shared.entity;

import cn.afterturn.easypoi.excel.annotation.Excel;
import lombok.Data;
import lombok.ToString;
import org.hibernate.validator.constraints.NotBlank;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CommonStatus;
import org.hibernate.validator.constraints.NotEmpty;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description
 * @date 2019/12/29 14:14
 */
@Entity
@Data
@Table(name = "coin")
@ToString
public class Coin {
    @Id
    @NotBlank(message = "Nama aset wajib diisi.")
    @Excel(name = "Aset", orderNum = "1", width = 20)
    private String name;
    /**
     * Bahasa Tionghoa
     */
    @Excel(name = "Nama Mandarin (historis)", orderNum = "1", width = 20)
    @NotBlank(message = "Nama Mandarin historis wajib diisi.")
    private String nameCn;
    /**
     * Singkatan
     */
    @Excel(name = "Simbol", orderNum = "1", width = 20)
    @NotBlank(message = "Simbol aset wajib diisi.")
    private String unit;
    /**
     * Status
     */
    @Enumerated(EnumType.ORDINAL)
    private CommonStatus status = CommonStatus.NORMAL;

    /**
     * Biaya minimum penarikan aset
     */
    @Excel(name = "Biaya minimum penarikan", orderNum = "1", width = 20)
    @NotNull(message = "Biaya minimum penarikan wajib diisi.")
    private Double minTxFee;
    /** Kurs historis CNY. Tidak dipakai untuk konversi Rupiah. */
    @Excel(name = "Kurs CNY (historis)", orderNum = "1", width = 20)
    @NotNull(message = "Kurs CNY historis wajib diisi.")
    @Column(columnDefinition = "decimal(18,2) default 0.00 comment 'Kurs CNY historis'")
    private Double cnyRate;

    @Transient
    private BigDecimal idrRate;
    /**
     * Biaya maksimum penarikan aset
     */
    @Excel(name = "Biaya maksimum penarikan", orderNum = "1", width = 20)
    @NotNull(message = "Biaya maksimum penarikan wajib diisi.")
    private Double maxTxFee;
    /**
     * Kurs terhadap dolar AS
     */
    @Excel(name = "Kurs USD", orderNum = "1", width = 20)
    @NotNull(message = "Kurs USD wajib diisi.")
    @Column(columnDefinition = "decimal(18,2) default 0.00 comment 'Kurs dolar AS'")
    private Double usdRate;
    /**
     * Apakah antarmuka RPC didukung
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum enableRpc = BooleanEnum.IS_FALSE;

    /**
     * Pengurutan
     */
    private int sort;

    /**
     * Apakah aset dapat ditarik
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum canWithdraw;

    /**
     * Apakah aset dapat disetor
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum canRecharge;


    /**
     * Apakah aset dapat ditransfer
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum canTransfer = BooleanEnum.IS_TRUE;

    /**
     * Apakah penarikan aset dapat dilakukan otomatis
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum canAutoWithdraw;

    /**
     * Ambang penarikan aset
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Ambang batas penarikan'")
    private BigDecimal withdrawThreshold;
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah minimum penarikan kripto'")
    private BigDecimal minWithdrawAmount;
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah maksimum penarikan kripto'")
    private BigDecimal maxWithdrawAmount;
    /**
     * Ambang setoran aset
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah minimum setoran'")
    private BigDecimal minRechargeAmount;

    /**
     * Apakah aset ini merupakan koin platform
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum isPlatformCoin = BooleanEnum.IS_FALSE;

    /**
     * Apakah aset ini sah
     */
    @Column(name = "has_legal", columnDefinition = "bit default 0", nullable = false)
    private Boolean hasLegal = false;

    @Transient
    private BigDecimal allBalance ;

    /**
     * Alamat dompet dingin
     */
    private String coldWalletAddress ;

    @Transient
    private BigDecimal hotAllBalance ;
    
    @Transient
    private Long blockHeight ;

    /**
     * Biaya yang dibayarkan kepada penambang saat transfer
     */
    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Biaya penambang'")
    private BigDecimal minerFee;

    @Column(columnDefinition = "int default 4 comment 'Presisi penarikan kripto'")
    private int withdrawScale;
    
    /**
     * Tautan informasi aset kripto
     */
    private String infolink;
    
    /**
     * Deskripsi singkat aset kripto
     */
    private String information ;
    
    /**
     * Jenis akun: 0: bawaan, 1: EOS
     */
    @Column(columnDefinition = "int default 0 comment 'Jenis akun aset kripto'")
    private int accountType;
    
    /**
     * Alamat setoran (hanya berlaku untuk akun jenis EOS)
     */
    private String depositAddress;
}
