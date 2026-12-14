package com.rasio.shared.entity;

import lombok.Data;
import org.hibernate.validator.constraints.NotBlank;

import com.rasio.shared.constant.CommonStatus;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Jenis aset dan jumlah dana jaminan yang disetor untuk verifikasi pedagang
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2019/5/5
 */
@Entity
@Data
@Table(name = "business_auth_deposit")
public class BusinessAuthDeposit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /**
     * Jenis aset yang digunakan sebagai dana jaminan
     */
    @OneToOne
    @JoinColumn(name = "coin_id")
    private Coin coin;
    /**
     * Jumlah dana jaminan
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah jaminan'")
    private BigDecimal amount;

    private Date createTime;

    @Column(name = "admin_id")
    private Long adminId;

    /**
     * Aktif atau nonaktif
     */
    @Enumerated(EnumType.ORDINAL)
    private CommonStatus status = CommonStatus.NORMAL;
}
