package com.rasio.swap.core.entity;

import com.rasio.shared.constant.BooleanEnum;
import lombok.Data;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

@Entity
@Data
@Table
public class ContractCoin {

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id; // ID kontrak

    private String name; // Nama kontrak (misalnya: kontrak perpetual BTC/USDT)
    private String symbol;//Nama pasangan perdagangan, format: BTC/USDT
    private String coinSymbol;// Simbol aset yang diperdagangkan, misalnya BTC
    private String baseSymbol;// Simbol aset penyelesaian (aset kuotasi), misalnya USDT

    private int sort;//Urutkan dari nilai terkecil ke terbesar
    private int coinScale;//Presisi desimal aset dasar
    private int baseCoinScale;//Presisi desimal aset kuotasi

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(11) default 0 comment 'Jenis kontrak'")
    private ContractType type; // 0 kontrak berjaminan USDT; 1 kontrak berjaminan koin

    @Column(columnDefinition = "int(2) default 1 comment 'Status'")
    private int enable;//Status: 1 aktif, 2 dinonaktifkan

    @Column(columnDefinition = "int(2) default 1 comment 'Status tampilan di antarmuka'")
    private int visible;//Visibilitas di antarmuka: 1 = terlihat, 2 = tersembunyi

    @Column(columnDefinition = "int(2) default 1 comment 'Dapat diperdagangkan'")
    private int exchangeable;//Status perdagangan: 1 = dapat diperdagangkan, 2 = tidak dapat diperdagangkan

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(2) default 1 comment 'Pembukaan posisi short diizinkan'")
    private BooleanEnum enableOpenSell = BooleanEnum.IS_TRUE;

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(2) default 1 comment 'Pembukaan posisi long diizinkan'")
    private BooleanEnum  enableOpenBuy = BooleanEnum.IS_TRUE;

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(2) default 1 comment 'Aktifkan pembukaan posisi short pada harga pasar'")
    private BooleanEnum  enableMarketSell = BooleanEnum.IS_TRUE;

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(2) default 1 comment 'Aktifkan pembukaan posisi long pada harga pasar'")
    private BooleanEnum  enableMarketBuy = BooleanEnum.IS_TRUE;

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(2) default 1 comment 'Aktifkan order bersyarat untuk membuka posisi'")
    private BooleanEnum  enableTriggerEntrust = BooleanEnum.IS_TRUE;

    @Column(columnDefinition = "int(2) default 1 comment 'Jenis spread'")
    private Integer spreadType;// Jenis spread: 1 persentase, 2 nominal tetap
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Spread'")
    private BigDecimal spread;// Spread (slippage)

    @Column(columnDefinition = "int(2) default 1 comment 'Jenis spread'")
    private int leverageType;// Jenis leverage: 1 diskret (20,30,50,100), hanya nilai yang ditentukan yang dapat dipilih; 2 kontinu (20,100)
    private String leverage;// Leverage (10,20,30,50,100 / 5,100)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Ukuran per lot'")
    private BigDecimal shareNumber;// Nilai nominal kontrak (misalnya 1 lot = 100 USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 1 comment 'Jumlah lot minimum'")
    private BigDecimal minShare;// Jumlah lot minimum
    @Column(columnDefinition = "decimal(18,8) DEFAULT 1000 comment 'Jumlah lot maksimum'")
    private BigDecimal maxShare;// Jumlah lot maksimum

    @Column(columnDefinition = "int(11) default 1 comment 'Jenis spread'")
    private Integer intervalHour;// Interval penyelesaian biaya pendanaan, dalam jam
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0.001 comment 'Tarif biaya menginap'")
    private BigDecimal feePercent;// Tarif pendanaan (bawaan 1/1000)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0.005 comment 'Rasio margin pemeliharaan'")
    private BigDecimal maintenanceMarginRate;// Rasio dana jaminan pemeliharaan (di bawah rasio ini, penutupan paksa terpicu; bawaan 0.5%)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0.0001 comment 'Biaya pembukaan posisi'")
    private BigDecimal openFee;// Biaya pembukaan posisi (bawaan 1/1000)
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0.0001 comment 'Biaya penutupan posisi'")
    private BigDecimal closeFee;// Biaya penutupan posisi (bawaan 1/1000)
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0.0001 comment 'Biaya penutupan posisi short'")
    private BigDecimal takerFee;// Biaya beli (beli untuk menutup posisi short; bawaan 1/1000)
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0.0001 comment 'Biaya penutupan posisi long'")
    private BigDecimal makerFee;// Biaya jual (jual untuk menutup posisi long; bawaan 1/1000)

    @Column(columnDefinition = "decimal(26,8) DEFAULT 0 comment 'Laba platform dari kontrak'")
    private BigDecimal totalProfit;// Laba platform dari kontrak

    @Column(columnDefinition = "decimal(26,8) DEFAULT 0 comment 'Rugi platform dari kontrak'")
    private BigDecimal totalLoss;// Rugi platform dari kontrak

    @Column(columnDefinition = "decimal(26,8) DEFAULT 0 comment 'Total biaya pembukaan posisi kontrak'")
    private BigDecimal totalOpenFee;// Total biaya pembukaan posisi kontrak

    @Column(columnDefinition = "decimal(26,8) DEFAULT 0 comment 'Total biaya penutupan posisi kontrak'")
    private BigDecimal totalCloseFee;// Total biaya penutupan posisi kontrak

    // swaphours: daily swap (overnight financing) in % of the position notional per day; negative = charged,
    // positive = credited. null = no swap (crypto perps). Applied by SwapRolloverJob at the rollover.
    @Column(columnDefinition = "decimal(12,6) NULL DEFAULT NULL")
    private BigDecimal swapLong;

    @Column(columnDefinition = "decimal(12,6) NULL DEFAULT NULL")
    private BigDecimal swapShort;

    /** ISO day of week (1 = Monday .. 7 = Sunday) whose rollover charges 3 days; null = never triple. */
    @Column(columnDefinition = "int NULL DEFAULT NULL")
    private Integer swapTripleDay;

    // swaphours Part B: weekly schedule in UTC, e.g. "MON-FRI 00:05-23:55; break 21:59-22:05 UTC" (engine
    // TradingHours). null = always open (crypto perps). While closed the contract is close-only.
    @Column(columnDefinition = "varchar(255) NULL DEFAULT NULL")
    private String tradingHours;

    /** Market status at the time of the answer (filled by MarketController); null schedule = open, no times. */
    @Transient
    private Boolean isOpen;
    /** Epoch ms of the next open / close; null when the schedule never changes (or there is none). */
    @Transient
    private Long nextOpen;
    @Transient
    private Long nextClose;

    /**
     * Stempel waktu server saat ini
     */
    @Transient
    private Long currentTime;

    /**
     * Harga saat ini
     */
    @Transient
    private BigDecimal currentPrice;

    /** Rupiah per USDT untuk valuasi; null bila kurs tidak tersedia. */
    @Transient
    private BigDecimal usdtIdrRate;
}
