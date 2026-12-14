package com.rasio.exchange.core.entity;

import lombok.Data;
import org.bson.types.Decimal128;
import org.springframework.data.mongodb.core.mapping.Document;

import java.io.Serializable;

@Data
@Document(collection = "order_detail_aggregation")
public class OrderDetailAggregation implements Serializable{

    /**
     * Nomor order
     */
    private String orderId ;

    /**
     * Jenis order
     * Order otc atau exchange
     */
    private OrderTypeEnum type ;

    /**
     * Nama pengguna
     */
    private String username ;

    /**
     * Nama asli anggota
     */
    private String realName ;

    /**
     * ID anggota
     */
    private Long memberId ;

    /**
     * Waktu data agregat ini dibuat
     */
    private long time ;

    /**
     * Biaya transaksi
     */
    private double fee ;

    /**
     * Jumlah
     */
    private double amount ;

    /**
     * Satuan aset
     */
    private String unit ;

    /**
     * Atribut khusus order exchange
     */
    private ExchangeOrderDirection direction;

    /**
     * ID lawan transaksi
     * Atribut khusus order otc
     */
    private Long customerId;

    /**
     * Nama pengguna lawan transaksi
     * Atribut khusus order otc
     */
    private String customerName;

    private String customerRealName;

}
