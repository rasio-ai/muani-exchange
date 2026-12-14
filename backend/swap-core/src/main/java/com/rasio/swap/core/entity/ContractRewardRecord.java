package com.rasio.swap.core.entity;

import com.rasio.shared.entity.Coin;
import com.rasio.shared.entity.Member;

import com.rasio.shared.constant.ContractRewardRecordType;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;

/**
 * Catatan pengembalian komisi kontrak
 */
@Data
@Entity
public class ContractRewardRecord {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    @JoinColumn(name = "coin_id", nullable = false)
    @ManyToOne
    private Coin coin;
    @Enumerated(EnumType.ORDINAL)
    private ContractRewardRecordType type;
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah imbalan'")
    private BigDecimal num;

    @JoinColumn(name = "member_id", nullable = false)
    @ManyToOne
    private Member member;

    @JoinColumn(name = "from_member_id", nullable = false)
    @ManyToOne
    private Member fromMember;
    @JoinColumn(name = "order_id", nullable = false)
    @ManyToOne
    private ContractOrderEntrust contractOrderEntrust;
    /**
     * Waktu pembuatan
     */
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
