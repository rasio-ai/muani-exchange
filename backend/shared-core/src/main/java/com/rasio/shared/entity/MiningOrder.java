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
public class MiningOrder {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * Jenis perangkat penambangan (0: perangkat biasa, 1: perangkat dengan bahan bakar dari undangan)
     */
    private int type = 0;
    /**
     * Gambar perangkat penambangan
     */
    private String image;
    
    /**
     * Nama perangkat penambangan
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
     * Siklus hasil penambangan (0: hari, 1: minggu, 2: bulan, 3: tahun)
     */
    private int period = 0;
    
    /**
     * Status penambangan (0: menunggu dimulai, 1: sedang menambang, 2: selesai)
     */
    private int miningStatus = 0;
    
    /**
     * Durasi dalam hari
     */
    private int miningDays;

    /**
     * Jumlah hari penambangan yang telah berjalan
     */
    private int miningedDays;
    
    /**
     * Jenis aset yang dihasilkan perangkat penambangan
     */
    private String miningUnit;
    
    /**
     * Hasil harian awal
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Hasil harian awal mesin penambangan'")
    private BigDecimal miningDaysprofit = BigDecimal.ZERO;
    
    /**
     * Hasil harian saat ini (hasil bertambah jika teman yang diundang membeli perangkat penambangan)
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Hasil harian mesin penambangan saat ini'")
    private BigDecimal currentDaysprofit = BigDecimal.ZERO;
    
    /**
     * Total hasil penambangan
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Total hasil mesin penambangan'")
    private BigDecimal totalProfit = BigDecimal.ZERO;


    /**
     * Persentase peningkatan kapasitas produksi jika teman yang diundang membeli perangkat penambangan (0 berarti tidak ada peningkatan)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal miningInvite = BigDecimal.ZERO;
    
    /**
     * Batas persentase kenaikan kapasitas produksi (0: tanpa batas)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal miningInvitelimit = BigDecimal.ZERO;
    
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
