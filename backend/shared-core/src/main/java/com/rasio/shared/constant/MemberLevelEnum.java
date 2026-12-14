package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Tingkat keanggotaan
 * @date 2019/12/25 17:03
 */
@AllArgsConstructor
@Getter
public enum MemberLevelEnum implements BaseEnum{
    GENERAL( "Reguler"),
    REALNAME("Identitas terverifikasi"),
    IDENTIFICATION("Pedagang terverifikasi");

    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal(){
        return this.ordinal();
    }


}
