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
import javax.persistence.Transient;
import javax.validation.constraints.NotNull;

import org.hibernate.annotations.CreationTimestamp;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

@Entity
@Data
public class RedEnvelopeDetail {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    
    /**
     * ID penerima
     */
    private Long memberId;

    /**
     * ID angpau
     */
    private Long envelopeId;
    
    /**
     * Nominal yang diklaim
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah yang diterima'")
    private BigDecimal amount = BigDecimal.ZERO;
    
    /**
     * Apakah akun bot (0: tidak, > 1: ya)
     */
    private int cate = 0;
    
    /**
     * Waktu klaim
     */
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    
    /**
     * Kode undangan penerima; kolom ini hanya digunakan untuk menyimpan kode referral setelah pengguna mengklaim angpau
     */
    @Transient
    private String promotionCode;
    
    /**
     * Pengenal pengguna yang mengklaim (nomor ponsel atau alamat email)
     */
    private String userIdentify;
}
