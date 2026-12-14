package com.rasio.shared.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

@Data
public class MemberDepositVO {

    private Long id ;

    private Long memberId ;

    private String username ;

    private String unit ;

    private String address ;

    private BigDecimal amount ;

    private Integer status;

    private BigDecimal walletBalance; // Saldo dompet real-time (saldo on-chain)
    
    @JsonFormat(timezone = "GMT+8",pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime ;
}
