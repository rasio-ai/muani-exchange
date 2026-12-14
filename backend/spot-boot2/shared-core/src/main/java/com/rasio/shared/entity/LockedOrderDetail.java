package com.rasio.shared.entity;

import java.math.BigDecimal;
import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.validation.constraints.NotNull;

import org.hibernate.annotations.CreationTimestamp;

import com.fasterxml.jackson.annotation.JsonFormat;

import lombok.Data;

@Entity
@Data
public class LockedOrderDetail {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    
    @NotNull
    private Long memberId;
    
    /**
     * ID penguncian aset
     */
    private Long lockedOrderId;
    
    /**
     * Hasil penguncian aset
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Hasil mesin penambangan periode ini'")
    private BigDecimal output = BigDecimal.ZERO;

    /**
     * Jenis aset yang dihasilkan dari penguncian
     */
    private String releaseUnit;
    
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
