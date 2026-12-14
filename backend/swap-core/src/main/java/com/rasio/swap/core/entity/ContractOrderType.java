package com.rasio.swap.core.entity;

public enum ContractOrderType {
    MARKET_PRICE(0, "Harga pasar"),
    LIMIT_PRICE(1, "Harga limit"),
    SPOT_LIMIT(2, "Order bersyarat");

    ContractOrderType(int number, String description) {
        this.code = number;
        this.description = description;
    }
    private int code;
    private String description;
    public int getCode() {
        return code;
    }
    public String getDescription() {
        return description;
    }
}
