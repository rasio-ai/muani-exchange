package com.rasio.shared.entity;

import com.rasio.shared.constant.PayMode;
import com.rasio.shared.constant.WithdrawStatus;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Penarikan dari dompet fiat
 */
@Data
@Entity
@Table
public class LegalWalletWithdraw {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * Pemohon
     */
    @ManyToOne
    @JoinColumn(name = "member_id")
    private Member member;

    /**
     * Jumlah yang diajukan
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Total jumlah yang diajukan'")
    private BigDecimal amount;


    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    /**
     * Waktu penanganan
     */
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date dealTime;

    /**
     * Status penarikan
     */
    @Enumerated(EnumType.ORDINAL)
    private WithdrawStatus status = WithdrawStatus.PROCESSING;

    /**
     * Pemeriksa
     */
    @Column(name = "admin_id")
    private Long adminId;
    /**
     * Catatan
     */
    private String remark;

    /**
     * Metode penerimaan pembayaran
     */
    @NotNull
    @Enumerated
    private PayMode payMode;

    /**
     * Mata uang penarikan
     */
    @NotNull
    @ManyToOne
    @JoinColumn(name = "coin_name")
    private Coin coin;

    /**
     * URL gambar bukti pembayaran
     */
    private String paymentInstrument;

    /**
     * Waktu pengiriman dana
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date remitTime;

}
