package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * Jenis iklan
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 7 Desember 2020
 */
@AllArgsConstructor
@Getter
public enum AdvertiseType implements BaseEnum {

    /**
     * Pembelian
     */
    BUY("Beli"),

    /**
     * Penjualan
     */
    SELL("Jual");

    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal(){
        return this.ordinal();
    }

}
