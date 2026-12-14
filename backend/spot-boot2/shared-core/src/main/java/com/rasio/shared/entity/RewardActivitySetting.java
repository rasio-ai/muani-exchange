package com.rasio.shared.entity;

import com.rasio.shared.constant.ActivityRewardType;
import com.rasio.shared.constant.BooleanEnum;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.UpdateTimestamp;

import javax.persistence.*;
import java.util.Date;

/**
 * Pengaturan hadiah rekomendasi
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 8 Maret 2020
 */
@Data
@Entity
public class RewardActivitySetting {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @JoinColumn(name = "coin_id", nullable = false)
    @ManyToOne
    private Coin coin;
    /**
     * Aktifkan atau nonaktifkan
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum status = BooleanEnum.IS_FALSE;

    @Enumerated(EnumType.ORDINAL)
    private ActivityRewardType type;
    /**
     * Hadiah pendaftaran: {"amount": 0.5}
     * <p>
     *
     */
    private String info;

    @UpdateTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updateTime;

    /**
     * Pengubah terakhir
     */
    @Column(name = "admin_id")
    private Long adminId;
}
