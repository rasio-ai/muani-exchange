package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Lokasi penempatan iklan sistem
 * @date 2019/1/6 15:59
 */
@AllArgsConstructor
@Getter
public enum SysAdvertiseLocation implements BaseEnum {
    //Korsel beranda aplikasi
    APP_SHUFFLING("Korsel beranda aplikasi"),
    //Korsel beranda PC
    PC_SHUFFLING("Korsel beranda PC"),
    //Iklan baris di PC
    PC_CLASSIFICATION("Iklan baris di PC");
    @Setter
    private String cnName;
    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }
}
