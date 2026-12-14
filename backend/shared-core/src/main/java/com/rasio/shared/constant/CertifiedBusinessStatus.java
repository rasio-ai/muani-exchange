package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 26 Februari 2020
 */
@AllArgsConstructor
@Getter
public enum CertifiedBusinessStatus implements BaseEnum {

    NOT_CERTIFIED("Belum terverifikasi"),

    AUDITING("Verifikasi - menunggu peninjauan"), //1

    VERIFIED("Verifikasi - disetujui"),//2

    FAILED("Verifikasi - ditolak"),  //3

    DEPOSIT_LESS("Dana jaminan tidak mencukupi"), //4

    CANCEL_AUTH("Pembatalan verifikasi - menunggu peninjauan"), //5

    RETURN_FAILED("Pembatalan verifikasi - ditolak"), //6

    RETURN_SUCCESS("Pembatalan verifikasi - disetujui") //7
    ;

    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal() {
        return this.ordinal();
    }
}
