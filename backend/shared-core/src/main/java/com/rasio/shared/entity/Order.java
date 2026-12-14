package com.rasio.shared.entity;

import cn.afterturn.easypoi.excel.annotation.Excel;

import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.OrderStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.validator.constraints.NotBlank;

import javax.persistence.*;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Order perdagangan OTC
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 11 Desember 2020
 */
@Entity
@Data
@Table(name = "otc_order")
public class Order {
    @Excel(name = "ID pesanan", orderNum = "1", width = 20)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * Nomor order
     */
    @Excel(name = "Nomor pesanan", orderNum = "1", width = 20)
    @Column(unique = true, nullable = false)
    private String orderSn;

    /**
     * Jenis iklan: 0: beli; 1: jual
     */
    @Excel(name = "Jenis pesanan", orderNum = "1", width = 20)
    @Enumerated(EnumType.ORDINAL)
    @NotNull(message = "Jenis iklan wajib dipilih")
    private AdvertiseType advertiseType;

    /**
     * Waktu pembuatan
     */
    @Excel(name = "Waktu pembuatan", orderNum = "1", width = 20)
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    /**
     * ID pemilik iklan
     */
    @NotNull
    private Long memberId;
    /**
     * Nama pemilik iklan
     */
    private String memberName;
    private String memberRealName;

    /**
     * ID lawan transaksi
     */
    @NotNull
    private Long customerId;

    /**
     * Nama pengguna lawan transaksi
     */
    private String customerName;
    private String customerRealName;

    /**
     * Jenis aset
     */
    @JoinColumn(name = "coin_id", nullable = false)
    @ManyToOne
    private OtcCoin coin;

    /**
     * Harga
     */
    @DecimalMin(value = "0", message = "Harga minimal 0")
    @Column(columnDefinition = "decimal(18,2) comment 'Harga'")
    private BigDecimal price;

    /**
     * Nilai maksimum per transaksi
     */
    @DecimalMin(value = "0", message = "Batas maksimum nilai transaksi harus 0 atau lebih")
    @Column(columnDefinition = "decimal(18,2) comment 'Nilai transaksi maksimum'")
    private BigDecimal maxLimit;

    /**
     * Negara
     */
    @NotBlank
    private String country;

    /**
     * Nilai minimum per transaksi
     */
    @DecimalMin(value = "0", message = "Batas minimum nilai transaksi harus 0 atau lebih")
    @Column(columnDefinition = "decimal(18,2) comment 'Nilai transaksi minimum'")
    private BigDecimal minLimit;

    /**
     * Kebutuhan pelanggan
     */
    private String remark;

    /**
     * Tenggat pembayaran dalam menit
     */
    @DecimalMin(value = "1", message = "Batas waktu pembayaran minimal 1 menit")
    private Integer timeLimit;

    /**
     * Nominal transaksi
     */
    @DecimalMin(value = "0.01", message = "Nilai transaksi minimal 0.01")
    @Column(columnDefinition = "decimal(18,2) comment 'Nilai transaksi'")
    private BigDecimal money;

    /**
     * Jumlah aset yang diperdagangkan
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah yang diperdagangkan'")
    @DecimalMin(value = "0.00000001", message = "Jumlah aset yang diperdagangkan tidak valid")
    private BigDecimal number;

    /**
     * Biaya transaksi
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Biaya transaksi'")
    private BigDecimal commission;

    /**
     * Status
     */
    @Enumerated(EnumType.ORDINAL)
    private OrderStatus status;

    /**
     * Waktu pembayaran
     */
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date payTime;

    /**
     * Metode pembayaran (dipisahkan dengan koma ASCII)
     */
    @NotBlank(message = "Metode pembayaran wajib diisi")
    private String payMode;

    @NotNull
    private Long advertiseId;

    /**
     * Waktu pembatalan order
     */
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date cancelTime;
    /**
     * Waktu pelepasan aset
     */
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date releaseTime;
    @Embedded
    private Alipay alipay;
    @Embedded
    private BankInfo bankInfo;
    @Embedded
    private WechatPay wechatPay;

    @JsonIgnore
    @Version
    private Long version;
}
