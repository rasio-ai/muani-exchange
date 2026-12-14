package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 25 Februari 2020
 */
@AllArgsConstructor
@Getter
public enum RealNameStatus implements BaseEnum {
    /**
     * Belum terverifikasi
     */
    NOT_CERTIFIED("Belum terverifikasi"),
    /**
     * Sedang ditinjau
     */
    AUDITING("Sedang ditinjau"),
    /**
     * Sudah terverifikasi
     */
    VERIFIED("Terverifikasi");
    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }
}
