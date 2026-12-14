package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Status transaksi
 * @date 2019/1/8 15:04
 */
@AllArgsConstructor
@Getter
public enum BusinessStatus implements BaseEnum {

    ZERO("Belum terisi"),
    /**
     * Terisi sebagian
     */
    PORTION("Terisi sebagian"),
    /**
     * Terisi penuh
     */
    ALL("Terisi penuh");

    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal(){
        return this.ordinal();
    }
}
