package com.rasio.shared.vo;

import com.rasio.shared.constant.AdvertiseType;
import com.rasio.shared.constant.AppealStatus;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.OrderStatus;
import com.rasio.shared.entity.Appeal;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Date;

@Data
public class AppealVO {

    /**
     * ID pengajuan sengketa
     */
    private BigInteger appealId ;

    /**
     * Pembuat iklan
     */
    private String advertiseCreaterUserName ;

    private String advertiseCreaterName ;

    /**
     *
     */
    private String customerUserName ;

    private String customerName ;

    /**
     * Nama asli pihak yang dilaporkan
     */
    private String associateName ;
    /**
     * Nama pengguna pihak yang dilaporkan
     */
    private String associateUsername ;
    /**
     * Nama pengguna pihak yang mengajukan sengketa
     */
    private String initiatorUsername ;
    /**
     * Nama asli pihak yang mengajukan sengketa
     */
    private String initiatorName ;
    /**
     * Biaya order
     */
    private BigDecimal fee ;

    /**
     * Kuantitas order
     */
    private BigDecimal number ;

    /**
     * Nominal order
     */
    private BigDecimal money ;

    /**
     * Nomor order
     */
    private String orderSn ;

    /**
     * Waktu transaksi
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date transactionTime;

    /**
     * Waktu pengaduan
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    /**
     * Waktu penanganan
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date dealTime;

    /**
     * Metode pembayaran
     */
    private String payMode;

    /**
     * Nama aset
     */
    private String coinName ;

    /**
     * Status order
     */
 /*   @Enumerated(EnumType.STRING)*/
    private int orderStatus ;

    /**
     * Apakah menang dalam sengketa?
     */
    /*@Enumerated(EnumType.STRING)*/
    private int isSuccess;

    /**
     * Jenis order
     */
    /*@Enumerated(EnumType.STRING)*/
    private int advertiseType;

    private int status;

    private String remark;
}
