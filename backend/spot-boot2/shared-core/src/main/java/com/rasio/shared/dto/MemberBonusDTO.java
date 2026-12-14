package com.rasio.shared.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;

/**
 * @Description: Tabel dividen kepemilikan koin
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date: create in 16:13 2019/6/30
 * @Modified:
 */
@Entity
@Data
@Table(name = "member_bonus")
public class MemberBonusDTO {

    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    /**
     * ID pengguna
     */
    private Long memberId;

    /**
     * Waktu kepemilikan koin
     */
 
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private String haveTime;

    /**
     * Waktu dana masuk ke akun
     */

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private String arriveTime;

    /**
     * Total biaya pada hari tersebut
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Total biaya transaksi hari itu'")
    private BigDecimal total;

    /**
     * Jumlah dividen
     */
    @Column(columnDefinition = "decimal(18,8) comment 'Jumlah dividen'")
    private BigDecimal memBouns;

    /**
     * ID aset
     */
    private String coinId;
    
}
