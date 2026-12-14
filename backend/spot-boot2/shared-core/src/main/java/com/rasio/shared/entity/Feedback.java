package com.rasio.shared.entity;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.util.Date;

/**
 * Umpan balik
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 19 Maret 2020
 */
@Entity
@Data
public class Feedback {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    private Long id;
    @CreationTimestamp
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
    private String remark;
    /**
     * Pemberi umpan balik
     */
    @JoinColumn(name = "member_id",nullable = false)
    @ManyToOne
    private Member member;
}
