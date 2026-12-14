package com.rasio.shared.vo;

import com.rasio.shared.annotation.Excel;
import com.rasio.shared.annotation.ExcelSheet;
import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.OrderStatus;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import java.math.BigDecimal;
import java.util.Date;

@Data
@ExcelSheet
public class OtcOrderVO {

    private Long id ;

    @Excel(name="Nomor pesanan")
    private String orderSn ;

    @Excel(name="Waktu transaksi")
    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime ;

    @Excel(name="Pemasang iklan")
    private String memberName ;

    @Excel(name="Pihak lawan transaksi")
    private String customerName ;

    @Excel(name="Satuan aset")
    private String unit ;

    @Excel(name="Jenis iklan")
    @Enumerated(value = EnumType.ORDINAL)
    private AdvertiseType advertiseType ;

    @Excel(name="Nilai transaksi")
    private BigDecimal money ;

    @Excel(name="Jumlah aset")
    private BigDecimal number ;

    @Excel(name="Biaya transaksi")
    private  BigDecimal fee ;

    @Excel(name="Metode pembayaran")
    private  String payMode ;

    @Excel(name="Status pesanan")
    @Enumerated(value = EnumType.ORDINAL)
    private OrderStatus status ;

    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date cancelTime ;

    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date releaseTime ;

    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date payTime ;
}
