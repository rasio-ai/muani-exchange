package com.rasio.swap.core.entity;

import lombok.Data;

import javax.persistence.*;
import java.math.BigDecimal;

/**
 * Tabel pasangan perdagangan kontrak pengguna
 */
@Entity
@Data
@Table(uniqueConstraints ={@UniqueConstraint(columnNames={"memberId", "contract_id"})})
public class MemberContractWallet {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    private Long memberId;

    @ManyToOne
    @JoinColumn(name = "contract_id")
    private ContractCoin contractCoin;

    /**
     * Akun kontrak berjaminan USDT
     */
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Saldo USDT'")
    private BigDecimal usdtBalance;// Saldo USDT (untuk kontrak berjaminan USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Saldo dibekukan'")
    private BigDecimal usdtFrozenBalance; // Dana jaminan dibekukan (untuk kontrak berjaminan USDT)

    @Column(columnDefinition = "int(4) default 1 comment 'Mode posisi bermargin USDT'")
    private ContractOrderPattern usdtPattern; // 1 margin terisolasi, 2 margin silang

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Leverage posisi long'")
    private BigDecimal usdtBuyLeverage;// Leverage kontrak untuk posisi long (berjaminan USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Leverage posisi short'")
    private BigDecimal usdtSellLeverage;// Leverage kontrak untuk posisi short (berjaminan USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi long terbuka'")
    private BigDecimal usdtBuyPosition;// Posisi long terbuka (berjaminan USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi long terbuka'")
    private BigDecimal usdtFrozenBuyPosition;// Posisi dibekukan (berjaminan USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Harga rata-rata posisi long'")
    private BigDecimal usdtBuyPrice;// Harga rata-rata posisi long (berjaminan USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Margin posisi long'")
    private BigDecimal usdtBuyPrincipalAmount;// Dana jaminan posisi long (berjaminan USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi short terbuka'")
    private BigDecimal usdtSellPosition;// Posisi short terbuka (berjaminan USDT, dalam jumlah kontrak)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi short terbuka'")
    private BigDecimal usdtFrozenSellPosition;// Posisi dibekukan (berjaminan USDT, dalam jumlah kontrak)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi short terbuka'")
    private BigDecimal usdtShareNumber;// Nilai nominal kontrak (berjaminan USDT, 1 kontrak = berapa USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Harga rata-rata posisi short'")
    private BigDecimal usdtSellPrice;// Harga pembukaan rata-rata posisi short (berjaminan USDT)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Margin posisi short'")
    private BigDecimal usdtSellPrincipalAmount;// Dana jaminan posisi short (berjaminan USDT)

    // Total laba/rugi pengguna = usdtProfit + usdtLoss
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Laba dalam USDT'")
    private BigDecimal usdtProfit;// Laba

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Rugi dalam USDT'")
    private BigDecimal usdtLoss;// Rugi

    // f5c: take-profit / stop-loss of the long and short position. null = not set. Written only by the guarded native
    // updates in MemberContractWalletDao (never by an entity save of a live position); cleared when a side goes flat.
    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal usdtBuyTp;

    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal usdtBuySl;

    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal usdtSellTp;

    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL")
    private BigDecimal usdtSellSl;

    // swaphours: swap applied to the open long / short so far (sum of the SWAP ledger rows of that position).
    // Written only by the guarded native updates in MemberContractWalletDao; cleared when that side goes flat.
    // Read-only for JPA: an entity save (switch-pattern, wallet creation) never writes a stale copy back.
    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL", insertable = false, updatable = false)
    private BigDecimal usdtBuySwap;

    @Column(columnDefinition = "decimal(24,8) NULL DEFAULT NULL", insertable = false, updatable = false)
    private BigDecimal usdtSellSwap;

    /**
     * Akun kontrak berjaminan koin
     */
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Saldo koin'")
    private BigDecimal coinBalance;// Saldo aset (untuk kontrak berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Saldo dibekukan'")
    private BigDecimal coinFrozenBalance;

    @Column(columnDefinition = "int(4) default 1 comment 'Mode posisi bermargin koin'")
    private ContractOrderPattern coinPattern; // 1 margin terisolasi, 2 margin silang

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Leverage posisi long'")
    private BigDecimal coinBuyLeverage;// Leverage kontrak untuk posisi long (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Leverage posisi short'")
    private BigDecimal coinSellLeverage;// Leverage kontrak untuk posisi short (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi long terbuka'")
    private BigDecimal coinBuyPosition;// Posisi long terbuka (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi long terbuka'")
    private BigDecimal coinFrozenBuyPosition;// Posisi dibekukan (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Harga rata-rata posisi long'")
    private BigDecimal coinBuyPrice;// Harga rata-rata posisi long (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Margin posisi long'")
    private BigDecimal coinBuyPrincipalAmount;// Dana jaminan posisi long (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi short terbuka'")
    private BigDecimal coinSellPosition;// Posisi short terbuka (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi short terbuka'")
    private BigDecimal coinFrozenSellPosition;// Posisi dibekukan (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Posisi short terbuka'")
    private BigDecimal coinShareNumber;// Nilai nominal kontrak (berjaminan koin, 1 kontrak = berapa Coin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Harga rata-rata posisi short'")
    private BigDecimal coinSellPrice;// Harga rata-rata posisi short (berjaminan koin)

    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 comment 'Margin posisi short'")
    private BigDecimal coinSellPrincipalAmount;// Dana jaminan posisi short (berjaminan koin)

    @Transient
    private BigDecimal usdtTotalProfitAndLoss = BigDecimal.ZERO; // Ekuitas posisi kontrak yang terbuka (short + long)

    @Transient
    private BigDecimal coinTotalProfitAndLoss = BigDecimal.ZERO; // Ekuitas posisi kontrak yang terbuka (short + long)

    @Transient
    private BigDecimal currentPrice;

    @Transient
    private BigDecimal usdtIdrRate;

}
