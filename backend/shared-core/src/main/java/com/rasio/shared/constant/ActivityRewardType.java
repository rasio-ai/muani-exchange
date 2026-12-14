package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 8 Maret 2020
 */
@AllArgsConstructor
@Getter
public enum ActivityRewardType implements BaseEnum {
    /**
     * Hadiah pendaftaran
     */
    REGISTER("Bonus pendaftaran"),
    /**
     * Hadiah perdagangan
     */
    TRANSACTION("Bonus transaksi"),
    /**
    /**
     * Hadiah setoran
     */
    RECHARGE("Bonus setoran");
    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }
}
