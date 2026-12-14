package com.rasio.shared.entity;

import com.rasio.shared.constant.AuditStatus;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.WithdrawStatus;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import javax.security.auth.message.AuthStatus;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Pengajuan penarikan aset (kode penarikan)
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 29 Januari 2020
 */
@Entity
@Data
public class WithdrawCodeRecord {

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * ID pemohon
     */
    private Long memberId;
    
    /**
     * Jenis aset
     */
    @JoinColumn(name = "coin_id", nullable = false)
    @ManyToOne
    private Coin coin;
    
    /**
     * Total jumlah penarikan
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Total jumlah yang diajukan'")
    private BigDecimal withdrawAmount;
    
    /**
     * Biaya transaksi
     */
    // @Column(columnDefinition = "decimal(18,8) comment 'Biaya'")
    // private BigDecimal fee;
    
    /**
     * Perkiraan jumlah yang akan diterima
     */
    // @Column(columnDefinition = "decimal(18,8) comment 'Perkiraan jumlah yang diterima'")
    // private BigDecimal arrivedAmount;
    
    /**
     * Waktu pengajuan penarikan
     */
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    
    /**
     * Waktu setoran (saat seseorang menggunakan kode penarikan untuk menyetor)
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
     * Kode penarikan
     */
    private String withdrawCode;
    
    /**
     * ID anggota yang menyetor (recharge member id)
     */
    private Long rmemberId;

    private String remark;
}
