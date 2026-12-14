package com.rasio.shared.entity;

import java.math.BigDecimal;
import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.validation.constraints.NotNull;

import org.hibernate.annotations.CreationTimestamp;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

@Entity
@Data
public class LockedOrder {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * Gambar kegiatan
     */
    private String image;
    
    /**
     * Nama kegiatan
     */
    private String title;
    
    /**
     * ID penerima
     */
    @NotNull
    private Long memberId;
    
    /**
     * ID aktivitas
     */
    private Long activityId;

    /**
     * Siklus pelepasan aset terkunci (0: hari, 1: minggu, 2: bulan, 3: tahun)
     */
    private int period = 0;
    
    /**
     * Status penguncian aset (0: menunggu pelepasan, 1: sedang dilepas, 2: selesai)
     */
    private int lockedStatus = 0;
    
    /**
     * Jumlah siklus (nama variabel Days tidak selalu berarti hari; satuannya bisa juga minggu, bulan, atau tahun)
     */
    private int lockedDays;

    /**
     * Jumlah siklus yang pelepasannya sudah dilakukan (nama variabel Days tidak selalu berarti hari; satuannya bisa juga minggu, bulan, atau tahun)
     */
    private int releasedDays;
    
    /**
     * Aset yang dilepas
     */
    private String releaseUnit;
    
    /**
     * Total aset terkunci
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Total aset terkunci'")
    private BigDecimal totalLocked = BigDecimal.ZERO;
    
    /**
     * Pelepasan aset terkunci: jenis pelepasan (0: jumlah tetap; 1: rasio tetap)
     */
    private int releaseType = 0;
    
    /**
     * Pelepasan aset terkunci: rasio pelepasan awal
     */
    private BigDecimal releasePercent = BigDecimal.ZERO;
    
    /**
     * Pelepasan aset terkunci: rasio pelepasan saat ini
     */
    private BigDecimal releaseCurrentpercent = BigDecimal.ZERO;
    
    /**
     * Pelepasan aset terkunci: faktor pengali pelepasan
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal releaseTimes = BigDecimal.ZERO;
    
    /**
     * Total aset yang dilepas per siklus berdasarkan nilai awal
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah yang dilepas pada siklus awal'")
    private BigDecimal originReleaseamount = BigDecimal.ZERO;
    
    /**
     * Pelepasan aset per siklus saat ini (hasil bertambah jika teman yang diundang membeli paket penguncian aset)
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah yang dilepas pada siklus berjalan'")
    private BigDecimal currentReleaseamount = BigDecimal.ZERO;
    
    /**
     * Total pelepasan (jumlah yang sudah dilepas)
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Total jumlah yang dilepas'")
    private BigDecimal totalRelease = BigDecimal.ZERO;


    /**
     * Persentase kenaikan hasil jika teman yang diundang membeli paket penguncian aset (0 berarti tidak ada kenaikan)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal lockedInvite = BigDecimal.ZERO;
    
    /**
     * Batas persentase kenaikan kapasitas produksi (0: tanpa batas)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal lockedInvitelimit = BigDecimal.ZERO;
    
    /**
     * Tanggal berakhir
     */
    @Column(columnDefinition = "varchar(30) default '2000-01-01 01:00:00'  comment 'Waktu berakhir'")
    @NotNull
    private Date endTime;
    
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
