package com.rasio.exchange.core.entity;


import lombok.Data;

import javax.persistence.*;
import javax.validation.constraints.NotNull;

import com.rasio.shared.constant.BooleanEnum;

import java.math.BigDecimal;

@Entity
@Data
public class ExchangeCoin {
    //Nama pasangan perdagangan, format: BTC/USDT
    @NotNull(message = "Pasangan perdagangan wajib diisi")
    @Id
    private String symbol;
    //Simbol aset dasar
    private String coinSymbol;
    //Simbol aset penyelesaian (aset kuotasi), misalnya USDT
    private String baseSymbol;
    //Status: 1 = aktif, 2 = dinonaktifkan
    private int enable;
    
    //Biaya transaksi
    @Column(columnDefinition = "decimal(8,4) comment 'Biaya perdagangan'")
    private BigDecimal fee;
    //Urutkan dari nilai terkecil ke terbesar
    private int sort;
    //Presisi desimal aset dasar
    private int coinScale;
    //Presisi desimal aset kuotasi
    private int baseCoinScale;
    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Harga minimum order jual'")
    private BigDecimal minSellPrice;
    
    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Harga maksimum order beli'")
    private BigDecimal maxBuyPrice;

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(11) default 1 comment 'Aktifkan order jual harga pasar'")
    private BooleanEnum  enableMarketSell = BooleanEnum.IS_TRUE;

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(11) default 1 comment 'Aktifkan order beli harga pasar'")
    private BooleanEnum  enableMarketBuy = BooleanEnum.IS_TRUE;

    /**
     * Batas waktu maksimum perdagangan
     */
    @Column(columnDefinition = "int(11) default 0 comment 'Batas waktu pembatalan otomatis order dalam detik, 0 berarti tidak kedaluwarsa'")
    private int maxTradingTime;

    /**
     * Jumlah maksimum order aktif
     */
    @Column(columnDefinition = "int(11) default 0 comment 'Jumlah maksimum order aktif sekaligus, 0 berarti tanpa batas'")
    private int maxTradingOrder;

    /**
     * Jenis bot perdagangan
     * 0: Bot standar, cocok jika tersedia harga acuan dari pasar eksternal
     * 1: Bot pengendali pasar, cocok untuk bot yang hanya menggunakan satu harga
     */
    @Column(columnDefinition = "int(11) default 0 comment 'Jenis robot'")
    private int robotType;
    
    /**
     * Penanda untuk rekomendasi, pengurutan, dan lain-lain. Nilai default 0; 1 menandakan direkomendasikan
     */
    @Column(columnDefinition = "int(11) default 0 ")
    private int flag;

    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Nilai minimum transaksi'")
    private BigDecimal minTurnover;

    /**
     * Zona perdagangan
     */
    @Column(columnDefinition = "int(11) default 0 ")
    private int zone = 0;

    /**
     * Kuantitas minimum order; 0 berarti tanpa batas
     */
    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Volume minimum order'")
    private BigDecimal minVolume =BigDecimal.ZERO;
    /**
     * Kuantitas maksimum order; 0 berarti tanpa batas
     */
    @Column(columnDefinition = "decimal(18,8) default 0 comment 'Volume maksimum order'")
    private BigDecimal maxVolume =BigDecimal.ZERO;
    
    /**
     * Jenis program penerbitan: 1 = tanpa program, 2 = penerbitan dengan penjualan kilat, 3 = penerbitan dengan alokasi proporsional
     */
    @Column(columnDefinition = "int(11) default 1  comment 'Jenis kegiatan penerbitan 1:tanpa kegiatan,2:penerbitan dengan penjualan cepat,3:penerbitan dengan alokasi proporsional'")
    private ExchangeCoinPublishType publishType = ExchangeCoinPublishType.NONE;
    
    /**
     * Waktu mulai aktivitas (wajib untuk penawaran berdasarkan urutan pembelian maupun penawaran dengan alokasi proporsional)
     */
    @Column(columnDefinition = "varchar(30) default '2000-01-01 01:00:00'  comment 'Waktu mulai'")
    private String startTime;//Waktu mulai
    
    /**
     * Waktu berakhir aktivitas (wajib untuk penawaran berdasarkan urutan pembelian maupun penawaran dengan alokasi proporsional)
     */
    @Column(columnDefinition = "varchar(30) default '2000-01-01 01:00:00'  comment 'Waktu berakhir'")
    private String endTime;//Waktu mulai
    
    /**
     * Waktu penyelesaian program (wajib diatur untuk penerbitan dengan penjualan kilat maupun alokasi proporsional)
     */
    @Column(columnDefinition = "varchar(30) default '2000-01-01 01:00:00'  comment 'Waktu penyelesaian penerbitan'")
    private String clearTime;//Waktu penyelesaian program
    
    /**
     * Harga penerbitan dengan alokasi proporsional (wajib diatur untuk penerbitan dengan penjualan kilat maupun alokasi proporsional)
     */
    @Column(columnDefinition = "decimal(18,8) default 0 comment ' Harga penerbitan dengan alokasi proporsional'")
    private BigDecimal publishPrice;
    
    /**
     * Kuantitas penerbitan program (wajib diatur untuk penerbitan dengan penjualan kilat maupun alokasi proporsional)
     */
    @Column(columnDefinition = "decimal(18,8) default 0 comment ' Jumlah aset yang diterbitkan dalam kegiatan'")
    private BigDecimal publishAmount;
    
    //Visibilitas di antarmuka: 1 = terlihat, 2 = tersembunyi
    @Column(columnDefinition = "int(11) default 1 comment ' Status tampilan di antarmuka'")
    private int visible;
    
    //Status perdagangan: 1 = dapat diperdagangkan, 2 = tidak dapat diperdagangkan
    @Column(columnDefinition = "int(11) default 1 comment ' Dapat diperdagangkan'")
    private int exchangeable;
    // Perbedaan tiga status: enable/visible/exchangeable
    // enable: Menentukan apakah aset masuk ke pusat pencocokan dan pusat pembuatan candlestick. Aset dengan enable=2 tidak ada di pusat pencocokan
    // visible: Hanya menentukan apakah aset ditampilkan di panel perdagangan pada antarmuka
    // exchangeable: Menentukan apakah aset dapat diperdagangkan. Status enable yang aktif tidak otomatis membuat aset dapat diperdagangkan
    /**
     * Stempel waktu server saat ini
     */
    @Transient
    private Long currentTime;
    
    /**
     * Status mesin perdagangan (0: tidak tersedia, 1: tersedia)
     */
    @Transient
    private int engineStatus = 0;
    
    /**
     * Status mesin data pasar (0: tidak tersedia, 1: tersedia)
     */
    @Transient
    private int marketEngineStatus = 0;
    
    /**
     * Status bot perdagangan (0: tidak berjalan, 1: berjalan)
     */
    @Transient
    private int exEngineStatus = 0;

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(11) default 1 comment 'Penjualan diizinkan'")
    private BooleanEnum  enableSell = BooleanEnum.IS_TRUE;

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(11) default 1 comment 'Pembelian diizinkan'")
    private BooleanEnum  enableBuy = BooleanEnum.IS_TRUE;
}
