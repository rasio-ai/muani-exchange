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
public class PromotionCardOrder {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * Kartu yang terkait dengan catatan
     */
    @ManyToOne
    @JoinColumn(name = "card_id")
    private PromotionCard card;
    
    /**
     * ID penerima
     */
    @NotNull
    private Long memberId;
    
    /**
     * Apakah dapat diklaim gratis (0: tidak, 1: ya)
     */
    private int isFree = 0;
    
    private int isLock = 0;
    
    private int lockDays = 0;
    
    /**
     * Status klaim (0: tidak diketahui, 1: sudah diklaim tetapi belum masuk ke saldo tersedia (masih dibekukan), 2: sudah diklaim dan tidak lagi dibekukan (sudah masuk ke saldo tersedia), 3: tidak valid)
     */
    private int state = 0;
    
    @Column(columnDefinition = "decimal(18,8) comment 'Nilai penukaran'")
    private BigDecimal amount = BigDecimal.ZERO;
    
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
