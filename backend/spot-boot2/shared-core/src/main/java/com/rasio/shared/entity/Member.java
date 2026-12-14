package com.rasio.shared.entity;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.CertifiedBusinessStatus;
import com.rasio.shared.constant.CommonStatus;
import com.rasio.shared.constant.MemberLevelEnum;
import com.rasio.shared.constant.RealNameStatus;

import cn.afterturn.easypoi.excel.annotation.Excel;


import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.validator.constraints.NotBlank;

import javax.persistence.*;
import java.util.Date;

/**
 * Pengguna yang terdaftar sebagai anggota
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 02 Januari 2020
 */
@Entity
@Data
@lombok.ToString(of = "id")
public class Member {

    @Excel(name = "ID anggota", orderNum = "1", width = 20)
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @JsonIgnore
    private String salt;

    @Excel(name = "Nama pengguna anggota", orderNum = "1", width = 20)
    @NotBlank(message = "Nama pengguna wajib diisi")
    @Column(unique = true)
    private String username;

    /**
     * Kata sandi untuk masuk
     */
    @JsonIgnore
    @NotBlank(message = "Kata sandi wajib diisi")
    private String password;

    @Excel(name = "Status setoran jaminan", orderNum = "1", width = 20)
    private String margin;

    @JsonIgnore
    @com.alibaba.fastjson.annotation.JSONField(serialize = false)
    private String googleKey;

    @Excel(name = "googleState", orderNum = "1", width = 20)
    private Integer googleState;

    @Excel(name = "googleDate", orderNum = "1", width = 20)
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date googleDate;
    /**
     * Kata sandi transaksi
     */
    @JsonIgnore
    private String jyPassword;

    @Excel(name = "Nama lengkap anggota", orderNum = "1", width = 20)
    private String realName;

    /**
     * Nomor kartu identitas
     */
    @Excel(name = "Nomor kartu identitas", orderNum = "1", width = 20)
    private String idNumber;

    @Excel(name = "Email", orderNum = "1", width = 20)
    @Column(unique = true)
    private String email;


    @Excel(name = "Nomor ponsel", orderNum = "1", width = 25)
    @Column(unique = true)
    private String mobilePhone;

    @Embedded
    private Location location;

    @Enumerated(EnumType.ORDINAL)
    private MemberLevelEnum memberLevel;

    @Enumerated(EnumType.ORDINAL)
    private CommonStatus status = CommonStatus.NORMAL;

    @Excel(name = "Waktu pendaftaran", orderNum = "1", width = 20)
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date registrationTime;

    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date lastLoginTime;

    @JsonIgnore
    @com.alibaba.fastjson.annotation.JSONField(serialize = false)
    private String token;

    //Penanda mitra super: 0 = anggota biasa, 1 = mitra super ...
    private String superPartner="0";


    /**
     * Jumlah transaksi
     */
    private int transactions = 0;

    @Embedded
    private BankInfo bankInfo;

    @Embedded
    private Alipay alipay;

    @Embedded
    private WechatPay wechatPay;

    /**
     * Jumlah sengketa yang diajukan
     */
    private int appealTimes = 0;
    /**
     * Jumlah sengketa yang dimenangkan
     */
    private int appealSuccessTimes = 0;

    /**
     * ID pengundang
     */
    private Long inviterId;

    /**
     * Kode referral
     */
    private String promotionCode;

    private int firstLevel = 0;
    private int secondLevel = 0;
    private int thirdLevel = 0;

    @JoinColumn(name = "local")
    @ManyToOne
    private Country country;
    /**
     * Status verifikasi identitas
     */
    @Excel(name = "Status verifikasi identitas", orderNum = "1", width = 20)
    @Enumerated(EnumType.ORDINAL)
    private RealNameStatus realNameStatus = RealNameStatus.NOT_CERTIFIED;

    /**
     * Jumlah login
     */
    private int loginCount = 0;
    /**
     * Status verifikasi pedagang
     */
    @Enumerated(EnumType.ORDINAL)
    private CertifiedBusinessStatus certifiedBusinessStatus = CertifiedBusinessStatus.NOT_CERTIFIED;

    /**
     * Waktu pengajuan menjadi pedagang terverifikasi
     */
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date certifiedBusinessApplyTime;

    /**
     * Waktu persetujuan verifikasi identitas
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date applicationTime;


    /**
     * Waktu persetujuan verifikasi pedagang
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date certifiedBusinessCheckTime;



    /**
     * Foto profil
     */
    private String avatar;
    /**
     * Perkiraan waktu kedaluwarsa token
     */
    @Temporal(TemporalType.TIMESTAMP)
    private Date tokenExpireTime;

    /**
     * Publikasi iklan: 1 berarti boleh memasang iklan
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum publishAdvertise = BooleanEnum.IS_TRUE;

    /**
     * 0 berarti tidak diizinkan berdagang
     */
    @Enumerated(EnumType.ORDINAL)
    private BooleanEnum transactionStatus = BooleanEnum.IS_TRUE;

    /**
     * Hak check-in
     */
    @Column(name = "sign_in_ability", columnDefinition = "bit default 1", nullable = false)
    private Boolean signInAbility = true;
}