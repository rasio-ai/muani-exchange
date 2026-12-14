package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * Dapat digunakan untuk semua entitas yang hanya memiliki dua status: ordinal 0 berarti normal atau aktif; ordinal 1 berarti dihapus tanpa penghapusan permanen (soft delete), dinonaktifkan, atau dibatalkan.<br>
 *
 * @author tg@usdtvps666  E-mail:ovouvogh@gmail.com
 * @date 7 Desember 2020
 */
@AllArgsConstructor
@Getter
public enum CommonStatus implements BaseEnum {
    /**
     * Menunjukkan status normal
     */
    NORMAL("Normal"),
    /**
     * Menunjukkan status tidak sah
     */
    ILLEGAL("Tidak sah");

    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal(){
        return this.ordinal();
    }
}
