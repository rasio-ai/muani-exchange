package com.rasio.shared.entity;

import com.rasio.shared.constant.AppealStatus;
import com.rasio.shared.constant.BooleanEnum;
import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.util.Date;

/**
 * Pengaduan
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 22 Januari 2020
 */
@Entity
@Data
public class Appeal {
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Id
    private Long id;

    @JoinColumn(name = "order_id", nullable = false, unique = true)
    @OneToOne
    private Order order;

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;

    /**
     * Waktu penanganan
     */
    @Temporal(TemporalType.TIMESTAMP)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date dealWithTime;

    @Column(length = 500)
    private String remark;

    /**
     * ID pengaju pengaduan
     */
    private Long initiatorId;
    /**
     * ID pihak terkait pengaduan
     */
    private Long associateId;

    /**
     * Apakah keputusan berpihak kepada pengaju pengaduan
     */
    @Enumerated(EnumType.ORDINAL)
    @Column(nullable = true)
    private BooleanEnum isSuccess ;
    /**
     * Status penanganan
     */
    @Enumerated(EnumType.ORDINAL)
    private AppealStatus status = AppealStatus.NOT_PROCESSED;

    /**
     * Petugas yang menangani
     */
    @Column(name = "admin_id")
    private Long adminId;
}
