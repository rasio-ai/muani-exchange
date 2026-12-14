package com.rasio.shared.entity;

import com.rasio.shared.constant.AdminModule;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.util.Date;

/**
 * Log akses dan tindakan pengguna di panel administrasi
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 19 Desember 2020
 */
@Entity
@Data
@Table
public class AdminAccessLog {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    private Long adminId;

    @Transient
    private String adminName ;

    private String uri;

    @Enumerated(EnumType.ORDINAL)
    private AdminModule module;

    private String operation;

    private String accessIp;

    private String accessMethod;

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date accessTime;

}
