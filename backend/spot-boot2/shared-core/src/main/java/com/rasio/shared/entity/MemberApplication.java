package com.rasio.shared.entity;

import com.rasio.shared.constant.AuditStatus;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.validator.constraints.NotBlank;

import javax.persistence.*;
import javax.validation.constraints.NotNull;
import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Informasi verifikasi anggota
 * @date 2019/12/26 14:35
 */
@Entity
@Table(name = "member_application")
@Data
public class MemberApplication {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    private String realName;
    private String idCard;
    /**
     * Bagian depan kartu identitas
     */
    @NotBlank(message = "Foto sisi depan kartu identitas wajib diunggah")
    private String identityCardImgFront;
    /**
     * Bagian belakang kartu identitas
     */
    @NotBlank(message = "Foto sisi belakang kartu identitas wajib diunggah")
    private String identityCardImgReverse;
    /**
     * Foto sambil memegang kartu identitas
     */
    @NotBlank(message = "Foto diri sambil memegang kartu identitas wajib diunggah")
    private String identityCardImgInHand;

    /**
     *  Status pemeriksaan
     */
    @NotNull
    @Enumerated(EnumType.ORDINAL)
    private AuditStatus auditStatus;

    /**
     * Pemilik informasi verifikasi
     */
    @JoinColumn(name = "member_id",nullable = false)
    @ManyToOne
    private Member member;

    /**
     * Alasan penolakan
     */
    private String rejectReason;

    /**
     * Waktu pembuatan
     */

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    /**
     * Waktu pembaruan
     */
    @UpdateTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updateTime;

}
