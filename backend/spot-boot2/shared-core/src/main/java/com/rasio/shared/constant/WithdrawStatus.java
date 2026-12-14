package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 25 Februari 2020
 */
@AllArgsConstructor
@Getter
public enum WithdrawStatus implements BaseEnum {
    PROCESSING("Sedang ditinjau"),WAITING("Menunggu pelepasan kripto"),FAIL("Gagal"), SUCCESS("Berhasil");
    private String cnName;
    @Override
    @JsonValue
    public int getOrdinal() {
        return this.ordinal();
    }
}
