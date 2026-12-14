package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 10 Januari 2020
 */
@AllArgsConstructor
@Getter
public enum AdvertiseControlStatus implements BaseEnum {
    /**
     * Ditayangkan
     */
    PUT_ON_SHELVES("Ditayangkan"),
    /**
     * Ditarik dari penayangan
     */
    PUT_OFF_SHELVES("Tidak ditayangkan"),
    /**
     * Sudah ditutup (dihapus)
     */
    TURNOFF("Ditutup");

    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal() {
        return this.ordinal();
    }
}
