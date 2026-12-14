package com.rasio.shared.entity;

import com.rasio.shared.constant.BooleanEnum;
import com.rasio.shared.constant.WalletType;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;

@Entity
@Data
public class WalletTransRecord {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    private Long memberId;

    private String unit;

    /**
     * Nominal pemindahan saldo
     */
    @Column(columnDefinition = "decimal(26,16) comment 'Jumlah transfer antardompet'")
    private BigDecimal amount;

    /**
     * Sumber pemindahan saldo
     */
    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int default 0 comment 'Dompet asal transfer'")
    private WalletType source;

    /**
     * Tujuan pemindahan saldo
     */
    @Enumerated(EnumType.ORDINAL)
    @Column(columnDefinition = "int default 0 comment 'Dompet tujuan transfer'")
    private WalletType target;

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
