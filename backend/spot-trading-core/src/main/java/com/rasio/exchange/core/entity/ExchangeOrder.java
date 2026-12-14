package com.rasio.exchange.core.entity;

import com.alibaba.fastjson.JSON;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import javax.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

@Data
@Entity
@Table
public class ExchangeOrder implements Serializable {
    @Id
    private String orderId;
    private Long memberId;
    //Jenis order
    private ExchangeOrderType type;
    //Kuantitas beli atau jual; untuk order beli harga pasar, nilainya menyatakan ...
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 ")
    private BigDecimal amount = BigDecimal.ZERO;
    //Simbol pasangan perdagangan
    private String symbol;
    //Volume eksekusi
    @Column(columnDefinition = "decimal(26,16) DEFAULT 0 ")
    private BigDecimal tradedAmount = BigDecimal.ZERO;
    //Nilai transaksi, digunakan untuk order beli harga pasar
    @Column(columnDefinition = "decimal(26,16) DEFAULT 0 ")
    private BigDecimal turnover = BigDecimal.ZERO;
    //Satuan aset
    private String coinSymbol;
    //Satuan penyelesaian
    private String baseSymbol;
    //Status order
    private ExchangeOrderStatus status;
    //Arah order
    private ExchangeOrderDirection direction;
    //Harga order
    @Column(columnDefinition = "decimal(18,8) DEFAULT 0 ")
    private BigDecimal price = BigDecimal.ZERO;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    //Waktu pemasangan order
    private Long time;
    //Waktu transaksi selesai
    private Long completedTime;
    //Waktu pembatalan
    private Long canceledTime;
    //Penggunaan diskon: 0 = tidak digunakan, 1 = digunakan
    private  String useDiscount ;

    private ExchangeOrderResource orderResource = ExchangeOrderResource.CUSTOMER;

    @Transient
    private List<ExchangeOrderDetail> detail;
    @Override
    public String toString() {
        return JSON.toJSONString(this);
    }

    public boolean isCompleted(){
        if(status != ExchangeOrderStatus.TRADING) {
            return true;
        } else{
            if(type == ExchangeOrderType.MARKET_PRICE && direction == ExchangeOrderDirection.BUY){
                return amount.compareTo(turnover) <= 0;
            }
            else{
                return amount.compareTo(tradedAmount) <= 0;
            }
        }
    }
}
