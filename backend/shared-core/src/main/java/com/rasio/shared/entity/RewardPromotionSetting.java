package com.rasio.shared.entity;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.PromotionRewardType;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.UpdateTimestamp;

import javax.persistence.*;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Pengaturan hadiah referral
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 8 Maret 2020
 */
@Data
@Entity
public class RewardPromotionSetting {

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * Untuk referral perdagangan antar aset kripto, jenis aset tidak perlu ditetapkan.
     */
    @JoinColumn(name = "coin_id", nullable = true)
    @ManyToOne
    private Coin coin;
    /**
     * Aktifkan atau nonaktifkan
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum status = BooleanEnum.IS_FALSE;
    @Enumerated(EnumType.ORDINAL)
    private PromotionRewardType type;
    /**
     * Pendaftaran melalui referral: {"one": 1,"two": 0.1}
     * <p>
     * Transaksi fiat pertama dari referral (ketentuan sementara): {"one":  10,"two": 5} berdasarkan proporsi jumlah transaksi; semua jumlah transaksi dikonversi ke USDT untuk perhitungan.
     * <p>
     * Transaksi antar aset kripto dari referral: {"one":  10,"two": 5} berdasarkan proporsi biaya transaksi
     */
    private String info;

    /**
     * Masa berlaku dihitung dalam hari sejak tanggal pendaftaran. Terutama digunakan untuk transaksi dari referral.
     */
    private int effectiveTime = 0;

    @UpdateTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updateTime;

    /**
     * Pengubah terakhir
     */
    @Column(name = "admin_id")
    private Long adminId;

    @Max(value = 100)
    @Min(value = 0)
    @Transient
    private BigDecimal one ;

    @Max(value = 100)
    @Min(value = 0)
    @Transient
    private BigDecimal two ;

}
