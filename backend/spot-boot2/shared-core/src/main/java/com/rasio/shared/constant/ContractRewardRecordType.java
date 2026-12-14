package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@AllArgsConstructor
@Getter
public enum ContractRewardRecordType implements BaseEnum {
    /**
     * Promosi
     */
    OPEN("Rabat pembukaan posisi"),
    /**
     * Aktivitas
     */
    CLOSE("Rabat penutupan posisi"),
    LEVEL( "Bonus tingkat setara"),
    PLATFORM( "Pendapatan platform dari biaya transaksi");
    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal() {
        return ordinal();
    }

}
