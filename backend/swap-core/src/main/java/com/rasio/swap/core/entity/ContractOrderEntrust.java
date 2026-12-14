package com.rasio.swap.core.entity;

import com.alibaba.fastjson.JSON;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import javax.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;

@Entity
@Data
@Table
public class ContractOrderEntrust implements Serializable {

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    private Long contractId; // ID kontrak

    private Long memberId; // ID pengguna

    private String contractOrderEntrustId; // ID order kontrak (dibuat otomatis)

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(11) default 1 comment 'Mode posisi'")
    private ContractOrderPattern patterns; // 0 margin silang, 1 margin terisolasi

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(11) default 0 comment 'Jenis order'")
    private ContractOrderEntrustType entrustType; // 0 buka posisi, 1 tutup posisi | Digunakan bersama direction ()

    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int(11) default 1 comment 'Arah'")
    private ContractOrderDirection direction; // 0 beli, 1 jual

    @Enumerated(EnumType.ORDINAL)
    private ContractOrderType type; //Jenis order: 0 pasar, 1 limit, 2 bersyarat

    private String symbol;//Simbol pasangan perdagangan
    private String coinSymbol;//Satuan aset
    private String baseSymbol;//Satuan penyelesaian

    // f5c: decimal(24,8) on the live DB (was the Hibernate default 19,2, which cut FX fills to 2 dp). ddl-auto is off,
    // so these definitions only document the schema (plans/f5c-report.md).
    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal triggerPrice;// Harga pemicu (wajib diisi untuk order bersyarat atau limit)

    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal entrustPrice;// Harga order (wajib diisi untuk order bersyarat atau limit)

    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal tradedPrice;// Harga eksekusi rata-rata

    // f5c: take-profit / stop-loss chosen at placement of an OPEN order; attached to the position when it fills. null = none
    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal tpPrice;

    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal slPrice;

    private String principalUnit;// Satuan modal (misalnya: USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Jumlah modal'")
    private BigDecimal principalAmount;// Dana jaminan dibekukan

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Harga saat order dibuat'")
    private BigDecimal currentPrice;// Harga saat order diajukan

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Biaya pembukaan posisi'")
    private BigDecimal openFee;// Biaya pembukaan posisi

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Biaya pembukaan posisi'")
    private BigDecimal closeFee;// Biaya penutupan posisi

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Nilai nominal kontrak'")
    private BigDecimal shareNumber;// Nilai nominal kontrak

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Volume order'")
    private BigDecimal volume;// Kuantitas order (dalam kontrak)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Volume order'")
    private BigDecimal tradedVolume;// Kuantitas yang tereksekusi (dalam kontrak)

    @Column(columnDefinition = "decimal(26,8) default 0 comment 'Laba atau rugi'")
    private BigDecimal profitAndLoss;// Nilai laba/rugi

    private ContractOrderEntrustStatus status;// 0: order aktif / 1: dibatalkan / 2: order gagal / 3: order berhasil

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Long createTime;//Waktu pembuatan

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Long triggeringTime;//Waktu pemicu

    @Column(columnDefinition = "int(2) default 0 comment 'Order yang berasal dari order bersyarat'")
    private int isFromSpot;// Apakah ini order bersyarat? 0: tidak, 1: ya

    @Column(columnDefinition = "int(2) default 0 comment 'Order yang berasal dari order bersyarat'")
    private int isBlast;// Apakah ini order likuidasi? 0: tidak, 1: ya

    @Column(columnDefinition = "int(2) default 0 comment 'Komisi sudah dibayarkan'")
    private int isReward;// Apakah komisi sudah dikembalikan? 0: tidak, 1: ya

    @Override
    public String toString() {
        return JSON.toJSONString(this);
    }
}
