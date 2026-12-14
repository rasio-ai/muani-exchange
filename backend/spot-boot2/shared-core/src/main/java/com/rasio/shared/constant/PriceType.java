package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 23 Desember 2020
 */
@AllArgsConstructor
@Getter
public enum PriceType implements BaseEnum {
    /**
     * Tetap
     */
    REGULAR("Tetap"),
    /**
     * Berubah-ubah
     */
    MUTATIVE("Mengambang");
    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }
}
