package com.rasio.shared.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 27 Februari 2020
 */
@Entity
@Data
public class TransferRecord {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    private BigDecimal amount;

    private Long memberId;
    @JoinColumn(name = "coin_id")
    @ManyToOne
    private Coin coin;
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    @Column(columnDefinition = "decimal(18,8) comment 'Biaya transaksi'")
    private BigDecimal fee;
    //Nomor order yang dikembalikan oleh antarmuka
    private String orderSn;
    //Alamat transfer
    private String address;
    private String remark;
}
