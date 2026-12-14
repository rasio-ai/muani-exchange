package com.rasio.shared.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.util.Date;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @Description: Riwayat check-in anggota
 * @date 2019/5/410:12
 */
@Entity
@Data
@Table
public class MemberSignRecord {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;

    @ManyToOne
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne
    @JoinColumn(name = "sign_id")
    private Sign sign;

    /**
     * Aset yang diberikan sebagai hadiah
     */
    @OneToOne
    @JoinColumn(name = "coin_name")
    private Coin coin;

    /**
     * Jumlah yang diberikan sebagai hadiah
     */
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private BigDecimal amount;

    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date creationTime;

    public MemberSignRecord() {
    }

    public MemberSignRecord(Member member, Sign sign) {
        this.member = member;
        this.sign = sign;
        this.coin = sign.getCoin();//Mencegah perubahan informasi sign
        this.amount = sign.getAmount();//Mencegah perubahan informasi sign
    }
}
