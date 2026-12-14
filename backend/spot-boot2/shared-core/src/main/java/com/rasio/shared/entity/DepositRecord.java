package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.*;

import com.rasio.shared.constant.DepositStatusEnum;

import java.math.BigDecimal;

/**
 * Riwayat dana jaminan (termasuk penyetoran dan pengambilan kembali dana jaminan)
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2019/5/5
 */
@Entity
@Data
@Table(name = "deposit_record")
public class DepositRecord {
    @Id
    private String id;

    @ManyToOne
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne
    @JoinColumn(name = "coin_id")
    private Coin coin;

    private BigDecimal amount;

    /**
     * Tindakan: menyetor atau mengambil kembali dana jaminan
     */
    @Enumerated(EnumType.ORDINAL)
    private DepositStatusEnum status;
}
