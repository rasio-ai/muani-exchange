package com.rasio.shared.entity;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;

import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import java.math.BigDecimal;
import java.util.Date;

@Data
public class BusinessAuthApplyDetailVO {

    private Long id ;

    /**
     * Informasi verifikasi
     */
    private JSONObject info ;

    /**
     * Status verifikasi
     */
    @Enumerated(value = EnumType.ORDINAL)
    private CertifiedBusinessStatus status ;

    /**
     * Waktu verifikasi
     */
    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date checkTime ;

    /**
     * Nama asli
     */
    private String realName ;

    /**
     * Alasan verifikasi gagal
     */
    private String detail ;

    private BigDecimal amount ;

    @JsonIgnore
    private String authInfo ;
}
