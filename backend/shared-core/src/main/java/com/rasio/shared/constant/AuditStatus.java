package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @description Status verifikasi informasi
 * @date 2019/12/26 14:42
 */
@AllArgsConstructor
@Getter
public enum AuditStatus implements BaseEnum{

    AUDIT_ING("Menunggu peninjauan"),
    AUDIT_DEFEATED("Ditolak"),
    AUDIT_SUCCESS("Disetujui");

    @Setter
    private String cnName;
    @Override
    @JsonValue
    public int getOrdinal() {
        return this.ordinal();
    }
}
