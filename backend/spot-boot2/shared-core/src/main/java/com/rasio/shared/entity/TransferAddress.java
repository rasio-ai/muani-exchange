package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.*;

import com.rasio.shared.constant.CommonStatus;

import java.math.BigDecimal;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 27 Februari 2020
 */
@Entity
@Data
public class TransferAddress {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    @JoinColumn(name = "coin_id")
    @ManyToOne
    private Coin coin;
    private String address;
    @Column(columnDefinition = "decimal(18,6) comment 'Tarif biaya transfer'")
    private BigDecimal transferFee=BigDecimal.ZERO;
    @Column(columnDefinition = "decimal(18,2) comment 'Jumlah minimum transfer'")
    private BigDecimal minAmount=BigDecimal.ZERO;
    @Enumerated(EnumType.ORDINAL)
    private CommonStatus status=CommonStatus.NORMAL;
}
