package com.rasio.swap.core.entity;

public enum ContractType {
    PERPETUAL(0, "Kontrak bermargin stablecoin"),
    SECOND(1, "Kontrak bermargin koin");

    ContractType(int number, String description) {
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
