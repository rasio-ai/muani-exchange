package com.rasio.shared.entity;

import com.alibaba.fastjson.JSONObject;
import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;
import java.util.Map;

/**
 * Informasi pengajuan verifikasi pedagang
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 2019/5/5
 */
@Entity
@Data
@Table
@ToString
public class BusinessAuthApply {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "member_id")
    private Member member;
    /**
     * Status verifikasi pedagang
     */
    @Enumerated(EnumType.ORDINAL)
    private CertifiedBusinessStatus certifiedBusinessStatus;

    /**
     * Alasan verifikasi gagal
     */
    private String detail;
    /**
     * Waktu pengajuan
     */
    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    /**
     * Waktu peninjauan
     */
    private Date auditingTime;

    @Column(columnDefinition="TEXT")
    private String authInfo;

    @ManyToOne
    @JoinColumn(name="business_auth_deposit_id")
    private BusinessAuthDeposit businessAuthDeposit;

    private String depositRecordId;

    /**
     * Jumlah dana jaminan
     */
    private BigDecimal amount;

    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime ;

    @Transient
    private JSONObject info ;
}
