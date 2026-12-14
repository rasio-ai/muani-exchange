package com.rasio.shared.entity;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import javax.persistence.Basic;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.validation.constraints.NotNull;

import org.hibernate.annotations.CreationTimestamp;
import org.springframework.data.annotation.Transient;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

@Entity
@Data
public class RedEnvelope {
	
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    
    /**
     * Nomor angpau
     */
    @Column(unique = true, nullable = false)
    private String envelopeNo;
    
    /**
     * ID pembuat
     * 
     */
    private Long memberId;
    
    /**
     * Jenis angpau (0: nominal acak, 1: nominal tetap)
     */
    private int type = 0;
    
    /**
     * Apakah angpau dapat dibagi lewat undangan (0: tidak, 1: ya)
     * Untuk jenis angpau ini, pengguna mendapat satu kesempatan tambahan untuk mengambil bagian jika mengundang satu teman tingkat pertama untuk mendaftar.
     */
    private int invite = 0;
    
    /**
     * Apakah dikirim oleh platform (0: tidak, 1: ya)
     * Dikirim oleh platform (biasanya untuk angpau pencatatan aset baru, hari raya, dan lainnya)
     */
    private int plateform = 0;
    
    /**
     * Nominal maksimum yang dapat diklaim untuk angpau tipe acak
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah maksimum yang bisa diterima secara acak'")
    private BigDecimal maxRand = BigDecimal.ZERO;
    
    /**
     * Total nominal angpau
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah total angpau'")
    private BigDecimal totalAmount = BigDecimal.ZERO;
    
    /**
     * Total nominal yang sudah diklaim
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah total yang diterima'")
    private BigDecimal receiveAmount = BigDecimal.ZERO;
    
    /**
     * Jumlah angpau
     */
    private int count = 0;
    
    /**
     * Gambar logo angpau
     * Angpau yang dikirim pengguna memakai foto profil sebagai logo bawaan
     * Angpau yang dikirim oleh platform dapat disesuaikan
     */
    private String logoImage;

    /**
     * Gambar latar angpau
     * Angpau yang dikirim pengguna memakai gambar bawaan
     * Angpau yang dikirim oleh platform dapat disesuaikan
     */
    private String bgImage;
    
    /**
     * Nama angpau (bawaan: Angpau dari 133****3829)
     * Angpau yang dikirim oleh platform dapat disesuaikan
     */
    private String name;
    
    /**
     * Deskripsi angpau
     */
    @Column(columnDefinition="TEXT")
    @Basic(fetch=FetchType.LAZY)
    private String detail;

    /**
     * Satuan aset angpau
     */
    private String unit;
    
    /**
     * Jumlah yang sudah diklaim
     */
    private int receiveCount = 0;
    
    /**
     * Status klaim (0: masih dapat diklaim, 1: sudah habis diklaim, 2: berakhir karena kedaluwarsa)
     */
    private int state = 0;
    
    /**
     * Waktu kedaluwarsa (bawaan: 24 jam)
     * Dapat disesuaikan jika dikirim oleh platform
     */
    private int expiredHours = 24;
    
    /**
     * Waktu pembuatan
     */
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    
    /**
     * Pengundang (nomor telepon/alamat email)
     */
    @Transient
    private String inviteUser;
    
    /**
     * Pengundang (nomor telepon/alamat email)
     */
    @Transient
    private String inviteUserAvatar;
}
