package com.rasio.shared.entity;

import java.math.BigDecimal;
import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Embedded;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;
import javax.persistence.Temporal;
import javax.persistence.TemporalType;
import javax.persistence.Transient;
import javax.validation.constraints.DecimalMin;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.validator.constraints.NotBlank;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

@Entity
@Data
@Table
public class CtcOrder {
    public static final String FIAT_IDR = "IDR";

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @Column(unique = true, nullable = false)
    private String orderSn;

    @ManyToOne
    @JoinColumn(name = "member_id")
    private Member member;

    // Nama pemilik rekening tujuan: mitra CTC saat beli, nasabah saat jual.
    private String realName;

    @JsonIgnore
    @ManyToOne
    @JoinColumn(name = "acceptor_id")
    private Member acceptor;

    @Column(columnDefinition = "decimal(18,2)")
    private BigDecimal price;

    @Column(columnDefinition = "decimal(18,2)")
    private BigDecimal money;

    // NULL adalah transaksi lama; jangan diisi ulang dengan IDR.
    @Column(name = "fiat_currency", length = 3)
    private String fiatCurrency;

    @DecimalMin(value = "0.00000001", message = "Jumlah aset terlalu kecil.")
    private BigDecimal amount;

    @NotBlank(message = "Satuan aset wajib diisi.")
    private String unit;

    // 0 menunggu, 1 diterima, 2 dibayar, 3 selesai, 4 dibatalkan.
    private int status;

    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date confirmTime;

    private String cancelReason;
    private String remark;

    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date cancelTime;

    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date payTime;

    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date completeTime;

    // 0 beli, 1 jual.
    private int direction = 0;

    @NotBlank(message = "Metode pembayaran wajib diisi.")
    private String payMode = "bank";

    // Metode lama hanya disimpan untuk riwayat dan penyelesaian transaksi lama.
    @Embedded
    private Alipay alipay;

    @Embedded
    private BankInfo bankInfo;

    @Embedded
    private WechatPay wechatPay;

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    @Transient
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date currentTime;
}
