package com.rasio.shared.entity;

import lombok.Data;

import javax.persistence.*;

import com.rasio.shared.constant.BooleanEnum;

@Data
@Entity
@Table(name = "member_application_config")
public class MemberApplicationConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private Long id ;

    /**
     *   0/1 (nonaktif/aktif)
     */
    private BooleanEnum withdrawCoinOn = BooleanEnum.IS_TRUE ;

    private BooleanEnum rechargeCoinOn = BooleanEnum.IS_TRUE ;

    private BooleanEnum promotionOn = BooleanEnum.IS_TRUE ;

    private BooleanEnum transactionOn = BooleanEnum.IS_TRUE ;

}
