package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @create 7 Desember 2020
 * @desc Mata uang digital
 */
@AllArgsConstructor
@Getter
public enum Currency implements BaseEnum {

    /**
     * Bitcoin
     */
    BTC("Bitcoin");

    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal(){
        return this.ordinal();
    }
}
