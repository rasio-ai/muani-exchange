package com.rasio.shared.entity;

import com.rasio.shared.constant.AdvertiseControlStatus;
import com.rasio.shared.constant.AdvertiseLevel;
import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.PriceType;

import cn.afterturn.easypoi.excel.annotation.Excel;
import cn.afterturn.easypoi.excel.annotation.ExcelEntity;


import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import javax.persistence.*;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotNull;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Kelas entitas iklan
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 7 Desember 2020
 */
@Entity
@Data
public class Advertise implements Serializable {
    @Excel(name = "ID", orderNum = "1", width = 25)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * Harga transaksi (berubah secara real time)
     */
    @Excel(name = "Harga", orderNum = "1", width = 25)
    @DecimalMin(value = "0", message = "{Advertise.price.more}")
    @Column(columnDefinition = "decimal(18,2) comment 'Harga transaksi'")
    private BigDecimal price;

    /**
     * Jenis iklan: 0: beli; 1: jual
     */
    @Excel(name = "Jenis iklan", orderNum = "1", width = 25)
    @Enumerated(EnumType.ORDINAL)
    @NotNull(message = "{Advertise.advertiseType.null}")
    private AdvertiseType advertiseType;

    /**
     * Pemilik iklan
     */
    @ExcelEntity
    @JoinColumn(name = "member_id", nullable = false)
    @ManyToOne
    private Member member;

    @Excel(name = "Waktu pembuatan iklan", orderNum = "1", width = 25)
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @Excel(name = "Waktu pembaruan terakhir", orderNum = "1", width = 25)
    @UpdateTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updateTime;

    /**
     * Jenis aset
     */
    @ExcelEntity
    @JoinColumn(name = "coin_id")
    @NotNull(message = "{Advertise.coin.null}")
    @ManyToOne
    private OtcCoin coin;

    /**
     * Negara
     */
    @NotNull(message = "{Advertise.country.null}")
    @JoinColumn(name = "country")
    @ManyToOne
    private Country country;

    /**
     * Nilai minimum per transaksi
     */
    @DecimalMin(value = "0", message = "{Advertise.minLimit.min}")
    @Column(columnDefinition = "decimal(18,2) comment 'Nilai minimum per transaksi'")
    private BigDecimal minLimit;

    /**
     * Nilai maksimum per transaksi
     */
    @DecimalMin(value = "0", message = "{Advertise.maxLimit.min}")
    @Column(columnDefinition = "decimal(18,2) comment 'Nilai maksimum per transaksi'")
    private BigDecimal maxLimit;

    /**
     * Catatan
     */

    private String remark;

    /**
     * Tenggat pembayaran dalam menit
     */
    @DecimalMin(value = "1", message = "{Advertise.timeLimit.min}")
    private Integer timeLimit;

    /**
     * Persentase premi
     */
    @Column(columnDefinition = "decimal(18,6) comment 'Persentase premi'")
    private BigDecimal premiseRate = BigDecimal.ZERO;

    /**
     * Tingkat iklan
     */
    @Excel(name = "Tingkat iklan", orderNum = "1", width = 25)
    @Enumerated(EnumType.ORDINAL)
    private AdvertiseLevel level;

    /**
     * Metode pembayaran (dipisahkan dengan koma ASCII)
     */
    @Excel(name = "Metode pembayaran", orderNum = "1", width = 25)
    private String payMode;

    @Version
    private Long version;

    /**
     * Status penayangan iklan
     */
    @Excel(name = "Status iklan", orderNum = "1", width = 25)
    @Enumerated(EnumType.ORDINAL)
    private AdvertiseControlStatus status = AdvertiseControlStatus.PUT_OFF_SHELVES;

    /**
     * Jenis harga
     */
    @NotNull(message = "{Advertise.priceType.null}")
    @Enumerated(EnumType.ORDINAL)
    private PriceType priceType;

    @DecimalMin(value = "0", message = "{Advertise.number.min}")
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah yang direncanakan'")
    private BigDecimal number;

    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah dalam transaksi'")
    private BigDecimal dealAmount = BigDecimal.ZERO;

    @Column(columnDefinition = "decimal(18,8) comment 'Sisa jumlah yang direncanakan'")
    private BigDecimal remainAmount;

    /**
     * Apakah balasan otomatis diaktifkan
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum auto = BooleanEnum.IS_FALSE;

    /**
     * Harga pasar
     */
    @Transient
    private BigDecimal marketPrice;

    /**
     * Isi balasan otomatis
     */
    private String autoword;
    private String limitMoney;
    private String username;
    private String coinUnit;

}
