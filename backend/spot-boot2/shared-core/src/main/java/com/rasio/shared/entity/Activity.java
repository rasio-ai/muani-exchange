package com.rasio.shared.entity;

import java.math.BigDecimal;
import java.util.Date;

import javax.persistence.Basic;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.validation.constraints.NotNull;

import org.hibernate.annotations.CreationTimestamp;

import com.rasio.shared.constant.BooleanEnum;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

@Entity
@Data
@Table
public class Activity {
	@GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    
    /**
     * Aktif atau nonaktif (menentukan apakah ditampilkan di antarmuka pengguna)
     */
    @Enumerated(EnumType.ORDINAL)
    @NotNull
    private BooleanEnum status = BooleanEnum.IS_FALSE;
    
    /**
     * Progres: 0: belum dimulai; 1: sedang berlangsung; 2: sedang didistribusikan; 3: sudah berakhir
     */
    @NotNull
    private int step = 0;
    
    /**
     * Nilai progres (contoh: 98 = 98%), berlaku saat type=4 (aktivitas pemesanan aset)
     */
    private int progress = 0;
    
    /**
     * Waktu mulai aktivitas (wajib untuk penawaran berdasarkan urutan pembelian maupun penawaran dengan alokasi proporsional)
     */
    @Column(columnDefinition = "varchar(30) default '2000-01-01 01:00:00'  comment 'Waktu mulai'")
    @NotNull
    private String startTime;//Waktu mulai
    
    /**
     * Waktu berakhir aktivitas (wajib untuk penawaran berdasarkan urutan pembelian maupun penawaran dengan alokasi proporsional)
     */
    @Column(columnDefinition = "varchar(30) default '2000-01-01 01:00:00'  comment 'Waktu berakhir'")
    @NotNull
    private String endTime;//Waktu mulai
    
    /**
     * Jenis aktivitas (0: tidak diketahui; 1: penawaran perdana berdasarkan urutan pembelian; 2: penawaran perdana dengan alokasi proporsional; 3: pembagian berdasarkan kepemilikan aset; 4: pemesanan aset bebas; 5: mesin penambangan cloud; 6: pelepasan aset terkunci)
     */
    @NotNull
    private int type;
    

    /**
     * Jumlah teman rujukan tingkat 1 tidak boleh kurang dari nilai ini (0: tanpa batas minimum; >0: batas minimum berlaku)
     */
    @NotNull
    private int leveloneCount=0;
    
    /**
     * Jumlah total yang diterbitkan
     */
    @NotNull
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal totalSupply = BigDecimal.ZERO;
    
    /**
     * Jumlah yang sudah terjual
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal tradedAmount = BigDecimal.ZERO;
    
    /**
     * Jumlah aset yang dibekukan
     */
    @Column(columnDefinition = "decimal(26,8) DEFAULT 0 ")
    private BigDecimal freezeAmount = BigDecimal.ZERO;
    
    /**
     * Harga penerbitan
     */
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 ")
    private BigDecimal price = BigDecimal.ZERO;
    
    /**
     * Presisi harga
     */
    private int priceScale = 0;
    
    /**
     * Satuan aset yang ditawarkan (misalnya BTC, ETH, dan lainnya)
     */
    @NotNull
    private String unit;
    
    /**
     * Aset yang diterima (misalnya BTC, ETH, dan lainnya)
     */
    @NotNull
    private String acceptUnit;
    
    /**
     * Presisi jumlah
     */
    private int amountScale = 0;
    
    /**
     * Batas maksimum jumlah total pembelian per orang (0: tanpa batas)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal maxLimitAmout = BigDecimal.ZERO;
    
    /**
     * Batas minimum jumlah total pembelian per orang (0: tanpa batas)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal minLimitAmout = BigDecimal.ZERO;
    
    /**
     * Syarat pembelian (misalnya, harus memiliki lebih dari ZZ koin XXX untuk ikut membeli)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal holdLimit = BigDecimal.ZERO;
    
    /**
     * Satuan aset XXX yang dimiliki
     */
    private String holdUnit;
    
    /**
     * Batas berapa kali pengguna boleh membeli (0: tanpa batas)
     */
    private int limitTimes = 0;
    

    /**
     * Mesin penambangan cloud/pelepasan aset terkunci: periode hasil penambangan (0: harian; 1: mingguan; 2: bulanan; 3: tahunan)
     */
    private int miningPeriod = 0;
    
    /**
     * Mesin penambangan cloud: jumlah periode penambangan (hanya berlaku jika type = 5, misalnya 30 hari/minggu/bulan/tahun, 60 hari, dan seterusnya)
     * Perhatikan bahwa nama parameter berbeda dari makna sebenarnya
     */
    private int miningDays = 0;
    
    /**
     * Mesin penambangan cloud: jumlah hasil penambangan per hari/minggu/bulan
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal miningDaysprofit = BigDecimal.ZERO;

    /**
     * Mesin penambangan cloud: jenis aset yang ditambang
     */
    @NotNull
    private String miningUnit;

    /**
     * Pelepasan aset terkunci: jenis aset yang dikunci
     */
    private String lockedUnit;
    
    /**
     * Pelepasan aset terkunci: periode pelepasan (0: harian; 1: mingguan; 2: bulanan; 3: tahunan)
     */
    private int lockedPeriod;

    /**
     * Pelepasan aset terkunci: jumlah periode pelepasan. Perhatikan bahwa Days pada nama variabel ini tidak selalu berarti hari; satuannya juga bisa berupa minggu, bulan, atau tahun.
     */
    private int lockedDays;

    /**
     * Pelepasan aset terkunci: jenis pelepasan (0: jumlah tetap; 1: rasio tetap)
     */
    private int releaseType = 0;
    
    /**
     * Pelepasan aset terkunci: rasio pelepasan (untuk rasio tetap, nilai 0.2 berarti 20% dilepas setiap periode)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal releasePercent = BigDecimal.ZERO;
    
    /**
     * Pelepasan aset terkunci: biaya untuk ikut serta
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal lockedFee = BigDecimal.ZERO;
    
    /**
     * Pelepasan aset terkunci: jumlah yang dilepas (pelepasan dengan jumlah tetap)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal releaseAmount = BigDecimal.ZERO;
    
    /**
     * Pelepasan aset terkunci: faktor pengali pelepasan
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal releaseTimes = BigDecimal.ZERO;
    
    /**
     * Persentase kenaikan kapasitas produksi jika undangan teman disertai pembelian mesin penambangan atau penguncian aset (0: tidak ada kenaikan)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal miningInvite = BigDecimal.ZERO;
    
    /**
     * Batas persentase kenaikan kapasitas produksi (0: tanpa batas)
     */
    @Column(columnDefinition = "decimal(24,8) DEFAULT 0 ")
    private BigDecimal miningInvitelimit = BigDecimal.ZERO;
    
    /**
     * Informasi konfigurasi aktivitas lainnya (JSON)
     */
    private String settings;

    /**
     * Judul aktivitas
     */
    @NotNull
    private String title;
    
    /**
     * Judul aktivitas (bahasa Inggris, opsional)
     */
    private String titleEN;
    
    /**
     * Ringkasan aktivitas
     */
    @NotNull
    private String detail;
    
    /**
     * Ringkasan aktivitas (bahasa Inggris, opsional)
     */
    private String detailEN;
    
    /**
     * Detail aktivitas
     */
    @Column(columnDefinition="TEXT")
    @Basic(fetch=FetchType.LAZY)
    private String content = "";
    
    /**
     * Detail aktivitas (bahasa Inggris, opsional)
     */
    @Column(columnDefinition="TEXT")
    @Basic(fetch=FetchType.LAZY)
    private String contentEN = "";
    
    /**
     * Gambar untuk tampilan daftar (Small)
     */
    private String smallImageUrl;
    
    /**
     * Gambar banner aktivitas (Banner)
     */
    private String bannerImageUrl;
    
    /**
     * Tautan pengumuman (tautan detail aktivitas)
     */
    private String noticeLink;

    /**
     * Tautan aktivitas (tautan ke halaman untuk ikut serta)
     */
    private String activityLink;
    
    /**
     * Waktu pembuatan (untuk pengurutan)
     */
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
