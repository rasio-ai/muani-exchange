package com.rasio.shared.entity;

import cn.afterturn.easypoi.excel.annotation.Excel;

import com.rasio.shared.constant.TransactionType;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;

/**
 * @desc Riwayat transaksi anggota, termasuk setoran, penarikan, transfer, dan lainnya
 *
 */
@Entity
@Data
public class MemberTransaction {
    @Excel(name = "ID transaksi", orderNum = "1", width = 25)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    @Excel(name = "ID anggota", orderNum = "2", width = 25)
    private Long memberId;
    /**
     * Nominal transaksi
     */
    @Excel(name = "Nilai transaksi", orderNum = "3", width = 25)
    @Column(columnDefinition = "decimal(34,16) comment 'Jumlah setoran kripto'")
    private BigDecimal amount;

    /**
     * Waktu pembuatan
     */
    @Excel(name = "Waktu pembuatan", orderNum = "4", width = 25)
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    /**
     * Jenis transaksi
     */
    @Excel(name = "Jenis transaksi", orderNum = "5", width = 25)
    @Enumerated(EnumType.ORDINAL)
    private TransactionType type;
    /**
     * Nama aset, misalnya BTC
     */
    private String symbol;
    /**
     * Alamat setoran, penarikan, atau transfer
     */
    private String address;

    /**
     * Biaya transaksi
     * Biaya hanya dikenakan pada penarikan dan transfer; setoran tidak dikenai biaya. Untuk transaksi fiat, hanya pihak yang memasang iklan yang dikenai biaya.
     */
    @Column(precision = 26,scale = 16)
    private BigDecimal fee = BigDecimal.ZERO ;

    /**
     * Penanda untuk kondisi khusus; nilai bawaan 0
     */
    @Column(nullable=false,columnDefinition="int default 0")
    private int flag = 0;
    /**
     * Biaya yang benar-benar dipungut
     */
    private String realFee ;
    /**
     * Biaya transaksi berdiskon
     */
    private String discountFee ;
}
