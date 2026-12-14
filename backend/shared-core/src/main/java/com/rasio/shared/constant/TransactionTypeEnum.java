package com.rasio.shared.constant;

import com.rasio.shared.core.BaseEnum;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@Getter
@AllArgsConstructor
public enum TransactionTypeEnum implements BaseEnum {
    OTC_NUM("Volume transaksi fiat"),
    OTC_MONEY("Nilai transaksi fiat"),
    EXCHANGE("Statistik biaya transaksi antarkripto"),
    EXCHANGE_COIN("Statistik volume transaksi antarkripto"),
    EXCHANGE_BASE("Statistik nilai transaksi antarkripto"),
    RECHARGE("Setoran kripto"),
    WITHDRAW("Penarikan kripto");


    @Setter
    private String cnName;

    @Override
    @JsonValue
    public int getOrdinal(){
        return this.ordinal();
    }
}
