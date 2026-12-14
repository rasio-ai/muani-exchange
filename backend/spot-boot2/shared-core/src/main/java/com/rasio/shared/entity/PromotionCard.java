package com.rasio.shared.entity;

import java.math.BigDecimal;
import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.validation.constraints.NotNull;

import org.hibernate.annotations.CreationTimestamp;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

@Entity
@Data
public class PromotionCard {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    
    /**
     * ID pembuat
     */
    @NotNull
    private Long memberId;
    
    /**
     * Apakah valid (0: tidak valid, 1: valid)
     */
    private int isEnabled = 1;
    
    /**
     * Nama kartu
     */
    @NotNull
    private String cardName;
    
    /**
     * Nomor voucer
     */
    @Column(unique = true, nullable = false)
    private String cardNo;
    
    /**
     * Deskripsi singkat kartu
     */
    private String cardDesc;
    
    /**
     * Aset yang terkait dengan kartu
     */
    @ManyToOne
    @JoinColumn(name = "coin_id")
    private Coin coin;
    
    /**
     * Jumlah kartu
     */
    private int count = 0;
    
    /**
     * Jumlah yang sudah ditukarkan
     */
    private int exchangeCount = 0;
    
    /**
     * Nominal per voucer
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Nilai per voucer'")
    private BigDecimal amount = BigDecimal.ZERO;
    
    /**
     * Total nominal semua voucer (acuan pembayaran pengguna)
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Nilai total semua voucer'")
    private BigDecimal totalAmount = BigDecimal.ZERO;
    
    /**
     * Apakah dapat diklaim gratis (0: tidak, 1: ya)
     */
    private int isFree = 0;
    
    /**
     * Apakah terkunci (0: tidak terkunci, 1: terkunci)
     * 0: voucer tidak terkunci; setelah ditukarkan, nilainya langsung masuk ke saldo tersedia pengguna
     * 1: voucer terkunci; setelah ditukarkan, nilainya masuk ke saldo dibekukan hingga masa pembekuan berakhir
     */
    private int isLock = 0;
    
    /**
     * Jumlah hari pembekuan saat pengguna mengklaim kartu sendiri
     */
    private int lockDays = 0;
    
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
