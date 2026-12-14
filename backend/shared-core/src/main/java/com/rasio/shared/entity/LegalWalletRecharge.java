package com.rasio.shared.entity;

import com.rasio.shared.constant.LegalWalletState;
import com.rasio.shared.constant.PayMode;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Setoran ke dompet fiat
 */
@Entity
@Data
@Table
public class LegalWalletRecharge {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @NotNull
    @ManyToOne
    @JoinColumn(name = "member_id")
    private Member member;

    @NotNull
    @Column(columnDefinition = "decimal(18,2) comment 'Jumlah setoran'")
    private BigDecimal amount;
    /**
     * URL gambar bukti pembayaran
     */
    @NotNull
    private String paymentInstrument;
    /**
     * Mata uang setoran
     */
    @NotNull
    @ManyToOne
    @JoinColumn(name = "coin_name")
    private Coin coin;
    /**
     * Status setoran
     */
    @NotNull
    @Enumerated
    private LegalWalletState state;

    /**
     * Metode pembayaran
     */
    @NotNull
    @Enumerated
    private PayMode payMode;

    /**
     * Catatan
     */
    private String remark;

    /**
     * Waktu pembuatan
     */
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date creationTime;

    /**
     * Waktu penanganan
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date dealTime;

    @Column(name = "admin_id")
    private Long adminId;

    @UpdateTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updateTime;

}
