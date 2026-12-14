package com.rasio.shared.vo;

import com.rasio.shared.entity.MemberTransaction;

import lombok.Data;

@Data
public class MemberTransactionVO extends MemberTransaction{

    private String memberUsername ;

    private String memberRealName ;

    private String phone ;

    private String email ;
    
}
