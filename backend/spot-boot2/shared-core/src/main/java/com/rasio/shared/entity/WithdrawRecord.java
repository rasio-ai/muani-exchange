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
 * Pengajuan penarikan aset
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 29 Januari 2020
 */
@Entity
@Data
public class WithdrawRecord {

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
     * Total jumlah yang diajukan
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Total jumlah yang diajukan'")
    private BigDecimal totalAmount;
    /**
     * Biaya transaksi
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Biaya transaksi'")
    private BigDecimal fee;
    /**
     * Perkiraan jumlah yang akan diterima
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Perkiraan jumlah yang diterima'")
    private BigDecimal arrivedAmount;
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date dealTime;
    /**
     * Status penarikan
     */
    @Enumerated(EnumType.ORDINAL)
    private WithdrawStatus status = WithdrawStatus.PROCESSING;
    /**
     * Apakah penarikan ini otomatis
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum isAuto;
    /**
     * Pemeriksa
     */
    @Column(name = "admin_id")
    private Long adminId;
    @Enumerated(EnumType.ORDINAL)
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
}
