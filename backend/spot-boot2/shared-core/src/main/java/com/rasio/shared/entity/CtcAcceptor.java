package com.rasio.shared.entity;

import java.math.BigDecimal;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

import org.hibernate.annotations.DynamicUpdate;

import lombok.Data;

@Entity
@Data
@Table
// Pembaruan status mitra tidak boleh menimpa penghitung yang ditambah transaksi lain.
@DynamicUpdate
public class CtcAcceptor {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @ManyToOne
    @JoinColumn(name = "member_id")
    private Member member;

    @Column(columnDefinition = "decimal(18,2) default 0.00")
    private BigDecimal usdtOut = BigDecimal.ZERO;

    @Column(columnDefinition = "decimal(18,2) default 0.00")
    private BigDecimal usdtIn = BigDecimal.ZERO;

    // Penghitung transaksi lama; jangan dipakai untuk transaksi IDR.
    @Column(columnDefinition = "decimal(18,2) default 0.00")
    private BigDecimal cnyOut = BigDecimal.ZERO;

    @Column(columnDefinition = "decimal(18,2) default 0.00")
    private BigDecimal cnyIn = BigDecimal.ZERO;

    @Column(name = "idr_out", precision = 18, scale = 2, nullable = false, columnDefinition = "decimal(18,2) default 0.00")
    private BigDecimal idrOut = BigDecimal.ZERO;

    @Column(name = "idr_in", precision = 18, scale = 2, nullable = false, columnDefinition = "decimal(18,2) default 0.00")
    private BigDecimal idrIn = BigDecimal.ZERO;

    // 0 nonaktif, 1 aktif.
    private int status = 1;
}
