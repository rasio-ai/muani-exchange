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
public enum PromotionRewardType implements BaseEnum {
    /**
     * Pendaftaran melalui rujukan
     */
    REGISTER("Pendaftaran melalui rujukan"),
    /**
     * Perdagangan fiat melalui rujukan
     */
    TRANSACTION("Transaksi fiat melalui rujukan"),
    /**
     * Perdagangan kripto ke kripto
     */
    EXCHANGE_TRANSACTION("Transaksi antarkripto melalui rujukan");
    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }
}
