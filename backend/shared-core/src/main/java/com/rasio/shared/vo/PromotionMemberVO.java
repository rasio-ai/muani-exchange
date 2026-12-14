package com.rasio.shared.vo;


import lombok.Builder;
import lombok.Data;

import java.io.Serializable;
import java.util.Map;

import com.rasio.shared.annotation.Excel;

@Data
@Builder
public class PromotionMemberVO implements Serializable{

    @Excel(name="id")
    private long id ;
    @Excel(name="Nama pengguna")
    private String username ;
    @Excel(name="Nama lengkap")
    private String realName ;
    @Excel(name="Email")
    private String email ;
    @Excel(name="Nomor ponsel")
    private String mobilePhone ;
    @Excel(name="Kode undangan")
    private String promotionCode ;
    @Excel(name="Jumlah undangan")
    private int promotionNum ;
    @Excel(name="Total bonus undangan")
    private Map<String,String> reward ;

}
