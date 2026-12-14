package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * Tingkat iklan
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 13 Desember 2020
 */
@AllArgsConstructor
@Getter
public enum AdvertiseLevel implements BaseEnum {

    /**
     * Biasa
     */
    ORDINARY("Reguler"),
    /**
     * Berkualitas tinggi
     */
    EXCELLENT("Berkualitas tinggi");


    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }
}
