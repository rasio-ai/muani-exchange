package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * Status order over-the-counter (OTC)
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 11 Desember 2020
 */
@AllArgsConstructor
@Getter
public enum OrderStatus implements BaseEnum {

    /**
     * Sudah dibatalkan
     */
    CANCELLED("Dibatalkan"),
    /**
     * Belum dibayar
     */
    NONPAYMENT("Belum dibayar"),
    /**
     * Sudah dibayar
     */
    PAID("Sudah dibayar"),
    /**
     * Sudah selesai
     */
    COMPLETED("Selesai"),
    /**
     * Pengaduan sedang diproses
     */
    APPEAL("Dalam sengketa");

    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal(){
        return this.ordinal();
    }
}
