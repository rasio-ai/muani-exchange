package com.rasio.shared.entity;

import com.rasio.shared.constant.BooleanEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

import javax.persistence.*;
import java.math.BigDecimal;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Dompet anggota
 * @date 2019/1/2 15:28
 */
@Entity
@Data
@Table(uniqueConstraints ={@UniqueConstraint(columnNames={"memberId", "coin_id"})})
public class MemberWallet {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    private Long memberId;

    @ManyToOne
    @JoinColumn(name = "coin_id")
    private Coin coin;
    /**
     * Saldo tersedia
     */
    @Column(columnDefinition = "decimal(26,16) comment 'Saldo tersedia'")
    private BigDecimal balance;
    /**
     * Saldo dibekukan
     */
    @Column(columnDefinition = "decimal(26,16) comment 'Saldo dibekukan'")
    private BigDecimal frozenBalance;

    /**
     * Total jumlah yang menunggu pelepasan
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Total jumlah yang akan dilepas'")
    private BigDecimal toReleased = BigDecimal.ZERO;

    /**
     * Alamat setoran
     */
    private String address;

    
    @JsonIgnore
    @Version
    private int version;

    /**
     * Apakah dompet terkunci (0: tidak, 1: ya). Setelah dikunci
     */
    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int default 0 comment 'Dompet tidak terkunci'")
    private BooleanEnum isLock = BooleanEnum.IS_FALSE;
    
    /**
     * Dibuat saat Memo wajib diisi untuk aset seperti EOS dan XRP
     */
    @Transient
    private String memo;
}
